"""本机 Compose 入口。直接用 Docker CLI，不通过远程上下文。"""
from pathlib import Path
import os,subprocess as sp,sys,time,webbrowser,urllib.request as http,json,hashlib,shutil
here=Path(__file__).resolve().parent
os.chdir(here/'package')
desktop=Path(os.environ['LOCALAPPDATA'])/'Programs/DockerDesktop'
docker=desktop/'resources/bin/docker.exe'
secret=Path(os.environ['LOCALAPPDATA'])/'PixelCourseCompose'
os.environ.update(COURSE_DB_USER='pixel_demo_app',COURSE_APP_SECRET_PATH=str(secret/'app.secret'),COURSE_ROOT_SECRET_PATH=str(secret/'root.secret'))
def run(*args,quiet=False,timeout=300):
 return sp.run([str(docker),*args],timeout=timeout,check=True,stdout=sp.PIPE if quiet else None,text=True).stdout
def comp(*args,quiet=False):
 return sp.run([str(desktop/'resources/cli-plugins/docker-compose.exe'),'-f',str(here/'compose.local.yaml'),*args],check=True,stdout=sp.PIPE if quiet else None,text=True).stdout
def check():
 if os.getenv('DOCKER_HOST') or os.getenv('DOCKER_CONTEXT'):sys.exit('请先核对本机 Docker 上下文。')
 for name in ['app.secret','root.secret']:
  if not (secret/name).is_file():sys.exit('缺少独立数据库凭据。')
 if not docker.is_file():sys.exit('未找到本机 Docker Desktop。')
 endpoint=run('context','inspect','--format','{{.Endpoints.docker.Host}}',quiet=True).strip()
 if not endpoint.startswith('npipe:////./pipe/'):sys.exit('只允许本机 Docker 管道。')
 for line in Path('SHA256SUMS').read_text('ascii').splitlines():
  digest,name=line.split('  ',1)
  if hashlib.sha256(Path(name).read_bytes()).hexdigest()!=digest:sys.exit('文件校验失败 '+name)
 comp('config','--quiet')
 print('PASS Compose CLI 配置、独立凭据路径与文件校验',flush=True)
def ready():
 try:r=sp.run([str(docker),'info','--format','{{.OSType}}'],capture_output=True,text=True,timeout=6)
 except sp.TimeoutExpired:return False
 return r.returncode==0 and r.stdout.strip()=='linux'
def start():
 check()
 if '--check' in sys.argv:return
 if not ready():
  sp.Popen([str(desktop/'Docker Desktop.exe')])
  print('正在等待 Docker Linux 引擎，最长等待三分钟。',flush=True)
  until=time.monotonic()+180
  while time.monotonic()<until:
   time.sleep(3)
   if ready():break
 if not ready():sys.exit('Linux 引擎未就绪，请查看 Docker Desktop。')
 for image in ['nginx:alpine','eclipse-temurin:21-jdk','mysql:8.4']:
  if sp.run([str(docker),'image','inspect',image],capture_output=True).returncode:
   if '--prepare' not in sys.argv:sys.exit('缺少本地镜像 '+image+'，请先完成首次准备。')
   run('pull',image)
 try:
  run('run','--rm','--pull=never','--network','none','--entrypoint','/bin/true','nginx:alpine',timeout=45)
 except sp.TimeoutExpired:
  sys.exit('Docker 引擎能响应，但容器启动超时。若 Windows 正在等待重启，请保存工作后重启再试。')
 from provision import provision
 provision(docker,secret,here)
 comp('up','-d','--wait','--wait-timeout','300','--pull','never','--no-build')
 comp('ps')
 if set(comp('ps','--status','running','--services',quiet=True).split())!={'backend','db','frontend'}:sys.exit('三服务没有全部运行。')
 url='http://127.0.0.1:18769/'
 with http.build_opener(http.ProxyHandler({})).open(url+'api/health',timeout=10) as resp:
  if json.load(resp)['data']['status']!='UP':sys.exit('后端未就绪')
 print('PASS 三服务和反向代理',url)
 if '--test' in sys.argv:
  sp.run([sys.executable,'-X','utf8',str(here/'verify-local.py')],check=True)
 else:webbrowser.open(url)
if __name__=='__main__':start()
