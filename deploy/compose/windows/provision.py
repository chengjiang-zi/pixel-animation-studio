"""只在首次使用时填充本项目专用只读卷。临时凭据不进入镜像、命令行和源码。"""
import io,subprocess as sp,tarfile,hashlib
def provision(docker,secret,here):
 def cli(*args,**kw):
  return sp.run([str(docker),*args],check=True,**kw)
 runtime=here/'package/runtime'
 groups={'application':[(secret/'app.secret','spring.datasource.password')],
  'admin':[(secret/'root.secret','root.secret')],
  'server':[(runtime/'pixel.jar','pixel.jar'),(here/'package/Ready.java','Ready.java')],
  'web':[(p,p.relative_to(runtime/'www').as_posix()) for p in (runtime/'www').rglob('*') if p.is_file()],
  'proxy':[(here/'package/default.conf','default.conf')]}
 for name,entries in groups.items():
  vol='pixel-defense-c-'+name
  checksum=hashlib.sha256()
  for p,entry in entries:
   checksum.update(entry.encode());checksum.update(p.read_bytes())
  label='pixel.stage='+checksum.hexdigest()
  if sp.run([str(docker),'volume','inspect',vol],capture_output=True).returncode==0:
   import json
   meta=json.loads(cli('volume','inspect',vol,capture_output=True).stdout)[0]
   if (meta.get('Labels') or {}).get('pixel.stage')!=checksum.hexdigest():
    raise RuntimeError('本地卷与当前运行包不一致，保留原数据并停止 '+name)
   # 中断时卷可能已经创建，但尚未写入。完整标记写在 tar 的最后。
   probe=sp.run([str(docker),'run','--pull=never','--rm','--network','none','-v',vol+':/stage:ro','--entrypoint','test','nginx:alpine','-f','/stage/.pixel-ready'],timeout=50)
   if probe.returncode==0:continue
   if probe.returncode!=1:raise RuntimeError('卷探测失败 '+name)
  else:
   cli('volume','create','--label',label,vol)
  buf=io.BytesIO()
  with tarfile.open(fileobj=buf,mode='w') as tar:
   for p,entry in entries:
    item=tarfile.TarInfo(entry);item.size=p.stat().st_size;item.mode=0o444
    with p.open('rb') as f:tar.addfile(item,f)
   marker=tarfile.TarInfo('.pixel-ready')
   marker.mode=0o444
   tar.addfile(marker)
  cli('run','--pull=never','--rm','-i','--network','none','-v',vol+':/stage','--entrypoint','tar','nginx:alpine','-xf','-','-C','/stage',input=buf.getvalue(),timeout=120)
