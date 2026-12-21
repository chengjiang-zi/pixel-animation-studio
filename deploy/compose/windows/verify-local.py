# 仅对独立 Compose 进行业务验证，不访问课堂演示库。
from local import comp,check
import secrets,http.cookiejar,json,urllib.request as u,urllib.error
from urllib.parse import urlencode
from pathlib import Path
check()
base='http://127.0.0.1:18769/api'
if not __debug__:raise RuntimeError('请启用 Python 断言')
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
png=Path('runtime/www/assets/flying-cat.png').read_bytes()
def upload(c, route):
    boundary = "PixelMySQLSmoke"; parts = []
    for k,v in {"width":"24","height":"24","durations":"80,160,100,60"}.items():
        parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode())
    parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"fixture.png\"\r\nContent-Type: image/png\r\n\r\n".encode()+png+b"\r\n")
    req(c,route+"/asset","POST",b"".join(parts)+f"--{boundary}--\r\n".encode(),"multipart/form-data; boundary="+boundary)

def expect_error(action,status):
 try: action()
 except urllib.error.HTTPError as e:
  if e.code!=status: raise
  return
 raise AssertionError('expected HTTP '+str(status))
def healthy():
 assert set(comp('ps','--status','running','--services',quiet=True).split())=={'frontend','backend','db'}
 assert j(client(),'/health')['status']=='UP'
 assert b'id="app"' in client().open(base[:-3],timeout=8).read()
healthy()
c=client()
name='test_'+secrets.token_hex(6)
pw=secrets.token_hex(16)+'Ab2'
data={'username':name,'password':pw}
j(c,'/register','POST',data,201)
expect_error(lambda:j(c,'/register','POST',data),409)
login(c,name,pw)
assert j(c,'/me')['roles']==['CREATOR']
expect_error(lambda:j(c,'/admin/roles'),403)
print('PASS register 201, duplicate 409, login 204, admin forbidden 403',flush=True)
pid=j(c,'/projects','POST',{'name':'四帧测试','description':'Compose'},201)['id']
route=f'/projects/{pid}/animations'
aid=j(c,route,'POST',{'name':'飞行猫','frameCount':4,'fps':10},201)['id']
route+=f'/{aid}'
upload(c,route)
assert req(c,route+'/asset.png')==png
j(c,'/logout','POST',expect=204)
expect_error(lambda:j(c,'/me'),401)
print('PASS Chinese text, 4-frame PNG, logout 204 and 401',flush=True)
comp('stop','--timeout','30')
comp('up','-d','--wait','--wait-timeout','300','--pull','never','--no-build')
healthy()
c=client();login(c,name,pw)
assert j(c,f'/projects/{pid}')['name']=='四帧测试'
assert req(c,route+'/asset.png')==png
print('PASS MySQL restart: account, project and PNG retained',flush=True)
j(c,route,'DELETE',expect=204)
j(c,f'/projects/{pid}','DELETE',expect=204)
j(c,'/logout','POST',expect=204)
