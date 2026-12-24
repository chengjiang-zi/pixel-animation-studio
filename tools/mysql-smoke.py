"""Disposable MySQL 8.4 + real HTTP smoke. No existing DB/server is used.
Requires MYSQL_HOME (official extracted MySQL binary distribution), Java 21,
compiled direct-test classes and Connector/J in .local-deps. MYSQL_LIB_PATH
may point to runtime libraries needed by the local distribution.
"""
import contextlib, http.cookiejar, json, os, secrets, socket, struct, subprocess, tempfile, time, urllib.request as u, zlib
from pathlib import Path
from urllib.parse import urlencode
root = Path(__file__).resolve().parent.parent
mysql = Path(os.environ["MYSQL_HOME"]).resolve()
env = dict(os.environ)
if env.get("MYSQL_LIB_PATH"):
    env["LD_LIBRARY_PATH"] = env["MYSQL_LIB_PATH"] + ":" + env.get("LD_LIBRARY_PATH", "")
def port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]
mysql_port, app_port = port(), port()
base = f"http://127.0.0.1:{app_port}/api"
def client(): return u.build_opener(u.ProxyHandler({}), u.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def req(c, path, method="GET", data=None, content="application/json", expect=200):
    headers = {}
    if method != "GET":
        with c.open(base+"/csrf", timeout=5) as r: csrf = json.load(r)["data"]
        headers[csrf["headerName"]] = csrf["token"]
        if data is not None: headers["Content-Type"] = content
    with c.open(u.Request(base+path, method=method, data=data, headers=headers), timeout=15) as r:
        assert r.status == expect, (path, r.status)
        return r.read()
def j(c, path, method="GET", data=None, expect=200):
    b = req(c,path,method,None if data is None else json.dumps(data).encode(),expect=expect)
    return json.loads(b)["data"] if b else None
def login(c, name, password):
    req(c,"/login","POST",urlencode({"username":name,"password":password}).encode(),"application/x-www-form-urlencoded",204)
def chunk(tag, body): return struct.pack(">I",len(body))+tag+body+struct.pack(">I",zlib.crc32(tag+body)&0xffffffff)
png = b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",2,1,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(b"\x00\x12\x34\x56\xff\x12\x34\x56\x80"))+chunk(b"IEND",b"")
def upload(c, route):
    boundary = "PixelMySQLSmoke"; parts = []
    for k,v in {"width":"2","height":"1","durations":"80"}.items():
        parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode())
    parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"fixture.png\"\r\nContent-Type: image/png\r\n\r\n".encode()+png+b"\r\n")
    req(c,route+"/asset","POST",b"".join(parts)+f"--{boundary}--\r\n".encode(),"multipart/form-data; boundary="+boundary)
def stop(p):
    if p.poll() is None:
        p.terminate()
        try: p.wait(timeout=20)
        except subprocess.TimeoutExpired: p.kill(); p.wait()
with tempfile.TemporaryDirectory(prefix="pixel-mysql-") as tmp:
    tmp = Path(tmp)
    data = tmp/"db"; data.mkdir()
    sock = tmp/"mysql.sock"
    args = [str(mysql/"bin/mysqld"),"--no-defaults",f"--basedir={mysql}",f"--datadir={data}"]
    subprocess.run(args+["--initialize-insecure"],env=env,check=True,stdout=subprocess.DEVNULL,stderr=subprocess.PIPE)
    def sql(query):
        return subprocess.run([str(mysql/"bin/mysql"),"--no-defaults","--protocol=socket",f"--socket={sock}","-uroot","-N","-B","--default-character-set=utf8mb4","-e",query],env=env,check=True,capture_output=True,text=True).stdout.strip()
    with open(tmp/"mysql.log","wb") as log:
        server = subprocess.Popen(args+[f"--socket={sock}",f"--port={mysql_port}","--bind-address=127.0.0.1","--mysqlx=0","--max-allowed-packet=32M",f"--pid-file={tmp/'mysql.pid'}"],env=env,stdout=log,stderr=log)
    try:
        for _ in range(100):
            try: version = sql("SELECT VERSION()"); break
            except subprocess.CalledProcessError:
                if server.poll() is not None: raise RuntimeError((tmp/"mysql.log").read_text())
                time.sleep(.2)
        else: raise RuntimeError("MySQL startup timeout")
        db_password = secrets.token_hex(20)
        admin_password = "Admin"+secrets.token_hex(12)+"9"
        sql(f"CREATE DATABASE pixel_test CHARACTER SET utf8mb4; CREATE USER 'pixel'@'127.0.0.1' IDENTIFIED BY '{db_password}'; GRANT ALL ON pixel_test.* TO 'pixel'@'127.0.0.1';")
        app_env = dict(env,DB_URL=f"jdbc:mysql://127.0.0.1:{mysql_port}/pixel_test?allowPublicKeyRetrieval=true&sslMode=DISABLED",DB_USER="pixel",DB_PASSWORD=db_password,PIXEL_ADMIN_USERNAME="mysqladmin",PIXEL_ADMIN_PASSWORD=admin_password)
        def start():
            with open(tmp/"app.log","ab") as log:
                p = subprocess.Popen(["java","-cp","backend/target/direct-test/main:backend/src/main/resources:.local-deps/*","cn.pixelstudio.PixelStudioApplication",f"--server.port={app_port}","--server.address=127.0.0.1"],cwd=root,env=app_env,stdout=log,stderr=log)
            for _ in range(100):
                if p.poll() is not None: break
                try: j(client(),"/health"); return p
                except OSError: time.sleep(.2)
            stop(p)
            raise RuntimeError((tmp/"app.log").read_text()[-5000:])
        p = start()
        try:
            assert sql("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='pixel_test'") == "12"
            assert sql("SELECT COUNT(*) FROM pixel_test.role_permissions") == "4"
            admin = client(); login(admin,"mysqladmin",admin_password)
            c = client(); j(c,"/register","POST",{"username":"mysqlcreator","password":"test1234"},201); login(c,"mysqlcreator","test1234")
            pid = j(c,"/projects","POST",{"name":"余因动画","description":"透明像素"},201)["id"]
            route = f"/projects/{pid}/animations"
            aid = j(c,route,"POST",{"name":"待机","frameCount":1,"fps":12},201)["id"]; route += f"/{aid}"
            upload(c,route); assert req(c,route+"/asset.png")==png
            jobs=route+"/jobs"
            jid=j(c,jobs,"POST",{"step":16},201)["id"]
            assert j(c,f"{jobs}/{jid}/run","POST")["status"]=="SUCCEEDED"
            result=req(c,f"{jobs}/{jid}/result.png")
            roles=j(admin,"/admin/roles"); reviewer=next(r for r in roles if r["code"]=="REVIEWER")
            j(admin,f"/admin/roles/{reviewer['id']}/permissions","PUT",{"ids":[]},204)
        finally: stop(p)
        p = start()
        try:
            c=client();login(c,"mysqlcreator","test1234")
            assert j(c,f"/projects/{pid}")["name"]=="余因动画"
            assert req(c,route+"/asset.png")==png
            assert req(c,f"{jobs}/{jid}/result.png")==result
            admin=client();login(admin,"mysqladmin",admin_password)
            assert next(r for r in j(admin,"/admin/roles") if r["code"]=="REVIEWER")["permissionIds"]==[]
            assert sql("SELECT COUNT(*) FROM pixel_test.roles")=="3"
            assert sql("SELECT COUNT(*) FROM pixel_test.users")=="2"
            assert sql("SELECT COUNT(*) FROM pixel_test.app_seed")=="2"
            print(f"PASS: MySQL {version}: cold boot, 12 tables, Chinese text, PNG and job bytes, admin permission changes, second app boot")
        finally: stop(p)
    finally: stop(server)
