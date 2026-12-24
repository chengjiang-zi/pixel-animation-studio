"""Real two-process H2 file-database restart, disposable local data only."""
import os, tempfile, subprocess, time, urllib.request as u, urllib.error, http.cookiejar, json, struct, zlib
from pathlib import Path
from urllib.parse import urlencode
root=Path(__file__).resolve().parent.parent
base="http://127.0.0.1:18082/api"
def client(): return u.build_opener(u.ProxyHandler({}),u.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def req(c,path,method="GET",data=None,content="application/json",expect=200):
    headers={}
    if method!="GET":
        with c.open(base+"/csrf",timeout=5) as r: csrf=json.load(r)["data"]
        headers[csrf["headerName"]]=csrf["token"]
        if data is not None: headers["Content-Type"]=content
    with c.open(u.Request(base+path,method=method,data=data,headers=headers),timeout=10) as r:
        assert r.status==expect,(path,r.status)
        return r.read()
def j(c,path,method="GET",data=None,expect=200):
    b=req(c,path,method,None if data is None else json.dumps(data).encode(),expect=expect)
    return json.loads(b)["data"] if b else None
def login(c):
    req(c,"/login","POST",urlencode({"username":"restartuser","password":"test1234"}).encode(),"application/x-www-form-urlencoded",204)
def chunk(tag,body): return struct.pack(">I",len(body))+tag+body+struct.pack(">I",zlib.crc32(tag+body)&0xffffffff)
png=b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",2,1,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(b"\x00\x12\x34\x56\xff\x12\x34\x56\x80"))+chunk(b"IEND",b"")
def upload(c,route):
    boundary="PixelSmokeBoundary"; parts=[]
    for k,v in {"width":"2","height":"1","durations":"80"}.items():
        parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode())
    parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"fixture.png\"\r\nContent-Type: image/png\r\n\r\n".encode()+png+b"\r\n")
    req(c,route+"/asset","POST",b"".join(parts)+f"--{boundary}--\r\n".encode(),"multipart/form-data; boundary="+boundary)
with tempfile.TemporaryDirectory(prefix="pixel-job-restart-") as tmp:
    db="jdbc:h2:file:"+tmp+"/pixel;MODE=MySQL;DATABASE_TO_LOWER=TRUE"
    env=dict(os.environ,DB_URL=db,DB_USER="sa",DB_PASSWORD="")
    def start():
        log=open(Path(tmp)/"server.log","ab")
        p=subprocess.Popen(["java","-cp","backend/target/direct-test/main:backend/src/main/resources:.local-deps/*","cn.pixelstudio.PixelStudioApplication","--server.port=18082","--server.address=127.0.0.1"],cwd=root,env=env,stdout=log,stderr=log)
        log.close()
        for _ in range(60):
            if p.poll() is not None:break
            try: j(client(),"/health");return p
            except OSError:time.sleep(.3)
        p.terminate();p.wait(timeout=15)
        raise RuntimeError((Path(tmp)/"server.log").read_text()[-3000:])
    def stop(p):
        p.terminate();p.wait(timeout=15)
    p=start()
    try:
        c=client();j(c,"/register","POST",{"username":"restartuser","password":"test1234"},201);login(c)
        pid=j(c,"/projects","POST",{"name":"Restart","description":"Test"},201)["id"]
        route=f"/projects/{pid}/animations"
        aid=j(c,route,"POST",{"name":"Idle","frameCount":1,"fps":12},201)["id"];route+=f"/{aid}"
        upload(c,route);jobs=route+"/jobs"
        queued=j(c,jobs,"POST",{"step":16},201)["id"]
        interrupted=j(c,jobs,"POST",{"step":32},201)["id"]
        done=j(c,jobs,"POST",{"step":8},201)["id"]
        assert j(c,f"{jobs}/{done}/run","POST")["status"]=="SUCCEEDED"
        original=req(c,f"{jobs}/{done}/result.png")
    finally:stop(p)
    # Simulate a persisted RUNNING row from an interrupted process while the database is offline.
    subprocess.run(["java","-cp",".local-deps/h2-2.3.232.jar","org.h2.tools.Shell","-url",db,"-user","sa","-password","","-sql",f"UPDATE generation_jobs SET status='RUNNING' WHERE id={interrupted}"],cwd=root,check=True)
    p=start()
    try:
        c=client();login(c)
        rows={x["id"]:x["status"] for x in j(c,jobs)}
        assert rows=={queued:"QUEUED",interrupted:"FAILED",done:"SUCCEEDED"},rows
        assert req(c,f"{jobs}/{done}/result.png")==original
        assert j(c,f"{jobs}/{queued}/run","POST")["status"]=="SUCCEEDED"
        assert req(c,route+"/asset.png")==png
        print("PASS: real two-process restart, queued task persisted, simulated interrupted row recovered, completed output preserved, draft unchanged")
    finally:stop(p)
