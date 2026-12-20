"""Run against a disposable local backend; no production data or credentials."""
import urllib.request as u, urllib.error as e, http.cookiejar, json, time, os
base=os.getenv("PIXEL_SMOKE_URL","http://127.0.0.1:18081/api")
def client():
    return u.build_opener(u.ProxyHandler({}),u.HTTPCookieProcessor(http.cookiejar.CookieJar()))
def req(c,path,method='GET',body=None,expected=200,form=False):
    h={}
    if method!='GET':
        with c.open(base+'/csrf',timeout=4) as r: token=json.load(r)["data"]
        h[token['headerName']]=token['token']
        if body is not None:
            if form:
                from urllib.parse import urlencode
                body=urlencode(body).encode();h['Content-Type']='application/x-www-form-urlencoded'
            else:
                body=json.dumps(body).encode();h['Content-Type']='application/json'
    try:
        with c.open(u.Request(base+path,data=body,headers=h,method=method),timeout=5) as r: status=r.status;data=r.read()
    except e.HTTPError as ex: status=ex.code;data=ex.read()
    assert status==expected,(path,status,data[:300])
    if not data:
        assert status < 300, (path,status)
        return None
    result=json.loads(data)
    if status>=400:
        assert result["code"]!="OK" and "message" in result and result["data"] is None,path
        return result
    assert result["code"]=="OK" and result["message"]=="",path
    return result["data"]
a=client();b=client();admin=client()
for _ in range(20):
    try:
        assert req(a,'/health')['status']=='UP';break
    except OSError:time.sleep(.5)
else:raise RuntimeError('Server did not start')
req(a,'/projects',expected=401)
invalid=req(a,'/register','POST',{'username':'ab','password':'abcdef'},400)
assert {'username','password'} <= invalid['fields'].keys()
req(a,'/register','POST',{'username':'alice','password':'test1234'},201)
req(a,'/login','POST',{'username':'alice','password':'test1234'},204,True)
req(b,'/register','POST',{'username':'bob','password':'test1234'},201)
req(b,'/login','POST',{'username':'bob','password':'test1234'},204,True)
assert {'PROJECT_WRITE','PROJECT_DELETE'} <= set(req(a,'/me')['authorities'])
p=req(a,'/projects','POST',{'name':'Sprite','description':'test'},201)
pid=p['id'];path=f'/projects/{pid}/animations'
x=req(a,path,'POST',{'name':'Idle','frameCount':8,'fps':12},201);aid=x['id']
assert req(a,path)[0]['id']==aid
req(b,path,expected=404)
req(a,path+'/'+str(aid),'PUT',{'name':'Run','frameCount':10,'fps':15})
req(a,'/projects/'+str(pid),'DELETE',expected=409)
req(a,path+'/'+str(aid),'DELETE',expected=204)
req(a,'/projects/'+str(pid),'DELETE',expected=204)
req(a,'/admin/roles',expected=403)
req(admin,'/login','POST',{'username':os.environ["PIXEL_ADMIN_USERNAME"],'password':os.environ["PIXEL_ADMIN_PASSWORD"]},204,True)
req(admin,'/admin/users','POST',{'username':'managed','password':'test1234'},201)
users=req(admin,'/admin/users');managed=next(x for x in users if x['username']=='managed')
req(admin,'/admin/users/'+str(managed['id'])+'/password','PUT',{'password':'newpass123'},204)
req(admin,'/admin/users/'+str(managed['id']),'DELETE',expected=204)
users=req(admin,'/admin/users');alice=next(x for x in users if x['username']=='alice')
req(admin,'/admin/users/'+str(alice['id'])+'/enabled','PUT',{'enabled':False},204)
req(a,'/me',expected=401)
req(b,'/logout','POST',expected=204)
req(b,'/me',expected=401)
print('PASS: real Spring Boot HTTP authentication, project + animation CRUD, ownership, RBAC, dependent-delete and disabled-session checks')
