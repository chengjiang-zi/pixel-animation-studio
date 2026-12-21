<script setup>
import {ref,onMounted,computed,watch,onBeforeUnmount,nextTick} from 'vue';
import AuditPanel from './AuditPanel.vue';
import AdminPanel from './AdminPanel.vue';
import AssetPreview from './AssetPreview.vue';
const user=ref(null), projects=ref([]), username=ref(''), password=ref(''), name=ref(''), description=ref(''), editId=ref(null), notice=ref(''), busy=ref(false);
// 窗口标识只负责填写账号，不参与授权。真实角色始终以 /api/me 为准。
const demos = {
  demo_admin: ['管理员','第一','分配角色、配置权限、查看审核日志'],
  demo_creator: ['创作者','第二','新建项目、上传精灵表、提审和导出'],
  demo_reviewer: ['审核员','第三','查看分配的动画，决定通过或驳回']
}
const demoId = Object.hasOwn(demos,location.hash.slice(1)) ? location.hash.slice(1) : ''
if(demoId){
  username.value=demoId
  document.title=demos[demoId][0]+' · 像素动画工作室'
}
const demoHint=computed(()=>Object.hasOwn(demos,username.value)?demos[username.value]:null)

const restored=ref(false)
const profileOpen=ref(false)
const roleNames={CREATOR:'创作者',REVIEWER:'审核员',ADMIN:'管理员'}
const statusNames={DRAFT:'草稿',IN_REVIEW:'待审核',APPROVED:'已通过',REJECTED:'已驳回'}
const operationNames={
 PROJECT_READ:'阅读与导出',PROJECT_WRITE:'创作与提审',PROJECT_DELETE:'删除草稿',
 ANIMATION_REVIEW:'审批分配的版本',RBAC_ADMIN:'用户、角色与审计'
}
const serviceErrors={
 'Cell dimensions must divide image':'单帧宽、高需要分别整除图片的宽、高。',
 'Invalid frame durations':'时长数量超出了精灵表的可用帧数，或单帧不在 1 至 60000 毫秒内。',
 'Invalid PNG':'图片无法解码，请使用有效的 PNG 文件。',
 'Image exceeds pixel limit':'图片边长不得超过 4096 像素，像素总数不得超过 4194304。',
 'Only drafts can be edited':'这个版本已经提交。请在审核结束后创建下一版本。',
 'Only draft material can change':'只有草稿可以替换素材。',
 'Animation has generation records':'动画已有处理记录，不能直接删除。',
 'User owns projects or review records':'这个账号仍有关联项目或审核记录，不能删除。',
 'Role assigned to users':'请先解除该角色与用户的关联。',
 'Role already exists':'角色代码已经存在。',
 'Username already exists':'用户名已经存在。'
}
async function api(path, options={}) {
 const method=options.method||'GET', headers={...options.headers};
 if(method!=='GET') {
   const csrf=await api('/csrf'); headers[csrf.headerName]=csrf.token;
 }
 let res
 try{res=await fetch('/api'+path,{...options,headers})}
 catch{throw new Error(method==='GET'?'无法连接服务，请确认服务已启动并检查网络。':'无法确认操作结果，请先刷新核对数据，再决定是否重试。')}
 if (!res.ok) {
   const detail=await res.json().catch(()=>null);
   if(res.status===401 && user.value && path!=='/login'){
     clearWorkspace()
     notice.value='登录已失效，请重新登录。'
     throw new Error(notice.value)
   }
   if(path==='/register' && res.status===409)throw new Error('该用户名已被注册，请更换用户名或直接登录。');
   const messages={VALIDATION_ERROR:'请检查输入字段',INVALID_REQUEST:'请求格式或参数无效',FILE_TOO_LARGE:'文件超过允许的大小',INVALID_CREDENTIALS:'用户名或密码有误',AUTH_REQUIRED:'请先登录',ACCESS_DENIED:'没有操作权限',NOT_FOUND:'资源不存在或不可访问'};
   const fields=detail?.fields?Object.keys(detail.fields):[];
   const message=messages[detail?.code]||serviceErrors[detail?.message]||detail?.message||('操作失败（HTTP '+res.status+'）');
   const err=new Error(message+(fields.length?'：'+fields.join('、'):''))
   err.status=res.status
   throw err
 }
 return res.status===204||res.headers.get('content-length')==='0'?null:await res.text().then(t=>t?JSON.parse(t).data:null);
}
const searchDraft=ref(''),searchQuery=ref(''),projectPage=ref(0),projectTotal=ref(0),projectSize=12;
const pageCount=computed(()=>Math.max(1,Math.ceil(projectTotal.value/projectSize)));
async function loadProjects(){
 if(!canRead.value){projects.value=[];projectTotal.value=0;return}
 const account=user.value
 const load=()=>api('/projects/page?'+new URLSearchParams({q:searchQuery.value,page:projectPage.value,size:projectSize}));
 let result=await load();
 if(user.value!==account)return
 const last=Math.max(0,Math.ceil(result.total/projectSize)-1);
 if(projectPage.value>last){projectPage.value=last;result=await load()}
 if(user.value!==account)return
 projects.value=result.items;projectTotal.value=result.total;
}
async function filterProjects(){searchQuery.value=searchDraft.value.trim();projectPage.value=0;await loadProjects()}
async function goPage(page){projectPage.value=page;await loadProjects()}
const canAdmin=computed(()=>user.value?.authorities?.includes('RBAC_ADMIN'));
const canRead=computed(()=>user.value?.authorities?.includes('PROJECT_READ'));
const canReview=computed(()=>user.value?.authorities?.includes('ANIMATION_REVIEW'));
const reviewQueue=ref([]), reviewerOptions=ref([]), selectedReviewer=ref({}), reviewNotes=ref({});
const reviewPage=ref(0), reviewFilter=ref(''), moreReviews=ref(false)
let reviewRequest=0
async function loadReviews(){
  const request=++reviewRequest
  const params=new URLSearchParams({page:reviewPage.value,size:10,status:reviewFilter.value})
  const rows=canReview.value?await api('/reviews?'+params):[]
  if(request!==reviewRequest)return
  if(!rows.length && reviewPage.value>0){
    reviewPage.value--
    return loadReviews()
  }
  reviewQueue.value=rows
  moreReviews.value=rows.length===10
}
async function reviewAt(page){
  reviewPage.value=page
  await loadReviews()
}
async function submitReview(a){const reviewerId=selectedReviewer.value[a.id];if(!reviewerId)throw new Error('请选择审核员');await api('/projects/'+activeProject.value.id+'/animations/'+a.id+'/submit',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({reviewerId})});await refreshAnimations()}
async function revise(a){await api('/projects/'+activeProject.value.id+'/animations/'+a.id+'/revision',{method:'POST'});await refreshAnimations()}
async function decide(r,approved){const note=reviewNotes.value[r.id]||'';if(!approved&&!note.trim())throw new Error('驳回必须填写原因');await api('/reviews/'+r.id+'/decision',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({approved,note})});await loadReviews()}
const canWrite=computed(()=>user.value?.authorities?.includes('PROJECT_WRITE'));
const canDelete=computed(()=>user.value?.authorities?.includes('PROJECT_DELETE'));
const activeProject=ref(null), animations=ref([]), animationName=ref(''), frameCount=ref(0), fps=ref(12), animationId=ref(null);
function animationReset(){animationName.value='';frameCount.value=0;fps.value=12;animationId.value=null}
const animDraft=ref(''),animQuery=ref(''),animPage=ref(0),animTotal=ref(0)
const animPages=computed(()=>Math.max(1,Math.ceil(animTotal.value/12)))
let animRequest=0
const animationTitle=ref(null)
async function openProject(p){
 activeProject.value=p;animations.value=[];animationReset()
 animDraft.value='';animQuery.value='';animPage.value=0;animTotal.value=0
 await refreshAnimations()
 reviewerOptions.value=canWrite.value?await api('/projects/reviewers'):[]
 await nextTick()
 animationTitle.value?.focus()
}
async function findAnimations(){
 animQuery.value=animDraft.value.trim();await refreshAnimations(0)
}
async function refreshAnimations(page=animPage.value){
 const id=activeProject.value?.id
 if(!id)return
 const request=++animRequest
 const params=new URLSearchParams({q:animQuery.value,page,size:12})
 const result=await api('/projects/'+id+'/animations/page?'+params)
 if(request!==animRequest||activeProject.value?.id!==id)return
 const last=Math.max(0,Math.ceil(result.total/12)-1)
 if(page>last)return refreshAnimations(last)
 animPage.value=page;animTotal.value=result.total;animations.value=result.items
}
function editAnimation(a){animationId.value=a.id;animationName.value=a.name;frameCount.value=a.frameCount;fps.value=a.fps}
async function saveAnimation(){await api('/projects/'+activeProject.value.id+'/animations'+(animationId.value===null?'':'/'+animationId.value),{method:animationId.value===null?'POST':'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:animationName.value,frameCount:frameCount.value,fps:fps.value})});if(animationId.value===null){animDraft.value='';animQuery.value='';animPage.value=0}animationReset();await refreshAnimations()}
async function removeAnimation(a){if(!confirm('删除草稿动画 '+a.name+'？'))return;await api('/projects/'+activeProject.value.id+'/animations/'+a.id,{method:'DELETE'});if(animationId.value===null){animDraft.value='';animQuery.value='';animPage.value=0}animationReset();await refreshAnimations()}
async function refresh(){user.value=await api('/me');await loadReviews();await loadProjects();if(activeProject.value&&!canRead.value){activeProject.value=null;animations.value=[]}}
async function run(fn){if(busy.value)return;busy.value=true;notice.value='';try{await fn()}catch(e){notice.value=e.message}finally{busy.value=false}}
async function login(){await api('/login',{method:'POST',body:new URLSearchParams({username:username.value,password:password.value})});password.value='';await refresh()}
const usernameRule='用户名须为 3–50 位，只能使用英文字母、数字或下划线。';
const passwordRule='密码须为 6–60 位，包含英文字母和数字，可用半角符号，不能含空格。';
async function register(){
 if(!/^[A-Za-z0-9_]{3,50}$/.test(username.value))throw new Error(usernameRule);
 if(!/^(?=.*[A-Za-z])(?=.*[0-9])[!-~]{6,60}$/.test(password.value))throw new Error(passwordRule);
 await api('/register',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:username.value,password:password.value})});
 try{await login()}catch(e){throw new Error('注册成功，自动登录未完成。'+e.message)}
}
async function save(){const saved=await api('/projects'+(editId.value===null?'':'/'+editId.value),{method:editId.value===null?'POST':'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:name.value,description:description.value})});if(activeProject.value?.id===saved.id)activeProject.value=saved;if(editId.value===null){projectPage.value=0;searchQuery.value='';searchDraft.value=''}reset();await refresh()}
function reset(){editId.value=null;name.value='';description.value=''}
function edit(p){editId.value=p.id;name.value=p.name;description.value=p.description}
async function remove(p){if(!confirm('删除项目 '+p.name+'？'))return;await api('/projects/'+p.id,{method:'DELETE'});if(activeProject.value?.id===p.id){activeProject.value=null;animations.value=[]}reset();await refresh()}
function clearWorkspace(){
 user.value=null
 ++reviewRequest
 ++animRequest
 reviewFilter.value=''
 reviewPage.value=0
 moreReviews.value=false
 reviewQueue.value=[]
 reviewNotes.value={}
 reviewerOptions.value=[]
 selectedReviewer.value={}
 projects.value=[]
 projectTotal.value=0
 projectPage.value=0
 searchDraft.value=''
 searchQuery.value=''
 activeProject.value=null
 animations.value=[]
 profileOpen.value=false
 password.value=''
 animationReset()
 reset()
}
async function logout(){
 await api('/logout',{method:'POST'})
 clearWorkspace()
}
const live=ref(''), liveNote=ref('')
let channel,retryTimer,attempt=0
function closeLive(){
 clearTimeout(retryTimer)
 const old=channel;channel=null;old?.close()
 live.value='';liveNote.value=''
}
function connectLive(){
 if(!user.value||(!canReview.value&&!canRead.value))return
 const socket=new WebSocket((location.protocol==='https:'?'wss://':'ws://')+location.host+'/api/live')
 channel=socket
 socket.onopen=()=>{if(channel===socket){live.value='实时通知已连接';attempt=0}}
 socket.onmessage=async e=>{
   if(channel!==socket)return
   try{
     const {type}=JSON.parse(e.data)
     if(type==='review'&&canReview.value){await loadReviews();liveNote.value='审核列表已更新'}
     if(type==='animation'&&canRead.value){await refreshAnimations();liveNote.value='审核结果已更新，请查看对应项目'}
   }catch{liveNote.value='同步失败，请刷新页面'}
 }
 socket.onclose=()=>{
   if(channel!==socket)return
   channel=null;live.value='通知离线，可手动刷新'
   if(attempt<3)retryTimer=setTimeout(connectLive,3000*++attempt)
 }
}
watch(user,()=>{closeLive();attempt=0;connectLive()})
onBeforeUnmount(closeLive)
onMounted(async()=>{
 try{await refresh()}
 catch(e){
   if(e.status!==401)notice.value=e.message
 }finally{restored.value=true}
})
</script>
<template>
<main><header><div class="logo" aria-hidden="true"></div><div><p class="eyebrow">PIXEL STUDIO</p><h1>像素动画工作室</h1></div><span class="tag" v-if="live">{{live}}</span></header>
<p v-if="notice && user" class="jump-error"><a href="#problem">查看操作提示</a></p><p role="status" v-if="user && liveNote">{{liveNote}}</p><p v-if="notice" id="problem" role="alert" class="notice">{{notice}}</p>
<p v-if="!restored" role="status">正在读取会话…</p>
<section v-else-if="!user" class="welcome">
<div class="intro"><p class="eyebrow">FLYING CAT　 /　 04 FRAMES</p><h2>四帧飞行猫，<br>一次完整的交付。</h2>
<div class="study"><div class="strip" role="img" aria-label="四帧样图，飞行猫在四帧中起伏"></div><div class="beats"><span>80 ms</span><span>160 ms</span><span>100 ms</span><span>60 ms</span></div></div>
<p>从一张 PNG 开始，逐帧调整节奏。提交给审核员后，保留版本和意见，导出帧包或 Godot 资源。</p></div>
<div class="panel auth"><h2>{{demoHint ? demoHint[0]+'登录' : '开始创作'}}</h2>
<p v-if="demoHint" class="hint">使用演示账号密码直接登录，无需注册。手动设置时对应第{{demoHint[1]}}个密码。<br>{{demoHint[2]}}</p>
<p v-else>已有账号请登录。首次使用请填写新用户名和密码，点击「注册」后自动登录为创作者。</p>
<p v-if="demoId && username!==demoId"><button class="secondary" @click="username=demoId;password=''">恢复本窗口演示账号</button></p>
<form aria-describedby="register-rules" :aria-busy="busy" @submit.prevent="run($event.submitter?.value==='register'?register:login)"><label>用户名<input v-model.trim="username" placeholder="3–50 位字母、数字或下划线" autocomplete="username" autocapitalize="off" spellcheck="false" required></label>
<label>密码<input type="password" v-model="password" autocomplete="current-password" placeholder="请输入密码" required></label>
<p id="register-rules" class="rules" v-if="!demoHint">{{usernameRule}} {{passwordRule}}</p>
<p id="register-rules" v-else class="rules">要演示注册，请先把用户名换成新名字。</p>
<div class="actions"><button type="submit" :disabled="busy">登录</button><button type="submit" value="register" class="register" :disabled="busy">注册</button></div></form></div></section>
<template v-else>
<div class="bar signed-in">
  <p><strong>{{user.username}}</strong>　{{user.roles.map(r=>roleNames[r]||r).join(" / ")||'暂无角色'}}</p>
  <div class="actions">
    <button type="button" class="secondary" aria-controls="current-profile" :aria-expanded="profileOpen" @click="profileOpen=!profileOpen">我的权限</button>
    <button class="secondary" @click="run(logout)" :disabled="busy">退出</button>
  </div>
</div>
<section v-show="profileOpen" id="current-profile" class="panel" aria-label="当前会话权限">
  <p class="eyebrow">GET /api/me</p>
  <h2>当前会话</h2>
  <p>角色　{{user.roles.join(' / ')||'未分配'}}</p>
  <ul v-if="user.permissions.length" class="claims"><li v-for="op in user.permissions" :key="op"><code>{{op}}</code> {{operationNames[op]}}</li></ul>
  <p v-else>此账号尚未分配任何操作权限。</p>
  <p>管理员修改权限后，请退出并重新登录。</p>
</section>
<nav v-if="canRead||canReview" class="route-links" aria-label="工作区">
<a v-if="canRead" href="#projects">我的项目 · {{projectTotal}}</a>
<a v-if="activeProject && canRead" href="#animations">当前动画 · {{animTotal}}</a>
<a v-if="canReview" href="#reviews">审核工作台</a>
</nav>
<nav v-if="canAdmin"  aria-label="管理快捷入口"><a href="#audit-log">跳到审核日志</a></nav><AdminPanel v-if="canAdmin" :api="api" :username="user.username"/><AuditPanel v-if="canAdmin" :api="api"/><section v-if="canReview" aria-label="分配给我的审核" class="panel"><div class="bar"><h2 id="reviews">审核工作台</h2><button class="secondary" @click="run(loadReviews)">刷新</button></div><div class="actions">
<label>审核状态<select v-model="reviewFilter" @change="run(()=>reviewAt(0))"><option value="">全部</option><option value="IN_REVIEW">待处理</option><option value="APPROVED">通过</option><option value="REJECTED">驳回</option></select></label>
<button :disabled="busy||!reviewPage" @click="run(()=>reviewAt(reviewPage-1))">上一页审核</button>
<span role="status">第 {{reviewPage+1}} 页</span>
<button :disabled="busy||!moreReviews" @click="run(()=>reviewAt(reviewPage+1))">下一页审核</button></div>
<p v-if="!reviewQueue.length">本页暂无审核任务。请确认创作者已选择你的账号并提交，也可以切换筛选条件。</p><article v-for="r in reviewQueue" :key="r.id" class="panel"><p class="eyebrow"><span class="state" :data-status="r.status">{{statusNames[r.status]}}</span> {{r.status}} · REV {{r.revision}}</p><h3>{{r.projectName}} / {{r.name}}</h3><p>{{r.frameCount}} 帧 · 参考 {{r.fps}} FPS</p><AssetPreview :api="api" :route="'/reviews/'+r.id" :editable="false"/><p v-if="r.reviewNote">{{r.reviewNote}}</p><template v-if="r.status==='IN_REVIEW'"><label>审核意见<textarea placeholder="驳回时请说明需要修改的帧和原因" v-model="reviewNotes[r.id]" maxlength="500"></textarea></label><div class="actions"><button :disabled="busy" @click="run(()=>decide(r,true))">通过</button><button :disabled="busy" class="secondary danger" @click="run(()=>decide(r,false))">驳回</button></div></template></article></section><template v-if="canRead"><div class="bar"><div><h2 id="projects">我的项目</h2><p>{{canWrite?'保存项目 → 点击「动画」 → 新建动画 → 上传素材 → 提交审核':'当前为只读模式，可查看和导出已有素材。'}}</p></div></div>
<section v-if="canWrite" class="panel"><h2>{{editId===null?'新建项目':'编辑项目'}}</h2><form @submit.prevent="run(save)"><label>项目名称<input v-model.trim="name" maxlength="120" required></label><label>项目描述<textarea v-model="description" maxlength="500" rows="3"></textarea></label><div class="actions"><button :disabled="busy">保存</button><button v-if="editId!==null" type="button" class="secondary" @click="reset">取消</button></div></form></section>
<form class="panel search-panel" @submit.prevent="run(filterProjects)"><label>搜索项目<input v-model="searchDraft" placeholder="名称或描述" maxlength="120"></label><div class="actions"><button :disabled="busy">搜索</button><button type="button" class="secondary" :disabled="busy" @click="searchDraft='';run(filterProjects)">清空</button></div></form><div class="grid"><article v-for="p in projects" :key="p.id" class="panel project"><span class="eyebrow">PROJECT #{{p.id}}</span><h3>{{p.name}}</h3><p>{{p.description||'暂无描述'}}</p><div class="actions"><button @click="run(()=>openProject(p))" :disabled="busy">动画</button><button v-if="canWrite" class="secondary" @click="edit(p)">编辑</button><button v-if="canDelete" class="secondary" @click="run(()=>remove(p))" :disabled="busy">删除</button></div></article><p v-if="!projects.length">{{searchQuery?'没有匹配的项目':canWrite?'还没有项目，先创建一个。':'还没有可查看的项目。'}}</p></div>
<div class="bar pagination"><button class="secondary" :disabled="busy||projectPage===0" @click="run(()=>goPage(projectPage-1))">上一页</button><p>第 {{projectPage+1}} / {{pageCount}} 页</p><button class="secondary" :disabled="busy||projectPage+1>=pageCount" @click="run(()=>goPage(projectPage+1))">下一页</button></div>
<section v-if="activeProject" class="panel"><div class="bar"><div><p class="eyebrow">ANIMATIONS</p><h2 id="animations" ref="animationTitle" tabindex="-1">{{activeProject.name}} · 动画</h2></div><button class="secondary" @click="activeProject=null">关闭</button></div>
<form v-if="canWrite" @submit.prevent="run(saveAnimation)"><label>动画名称<input v-model.trim="animationName" required maxlength="120"></label><label>帧数<input v-model.number="frameCount" type="number" min="0" max="4096" required></label><label>帧率 FPS<input v-model.number="fps" type="number" min="1" max="60" required></label><div class="actions"><button :disabled="busy">保存动画</button><button v-if="animationId!==null" type="button" class="secondary" @click="animationReset">取消</button></div></form>
<form class="search-panel" @submit.prevent="run(findAnimations)">
<label>搜索动画<input type="search" maxlength="120" v-model="animDraft" placeholder="动画名称"></label>
<div class="actions"><button class="secondary" :disabled="busy">查找动画</button>
<button type="button" class="secondary" @click="animDraft='';run(findAnimations)">全部动画</button></div></form>
<nav aria-label="动画分页" class="bar pagination" v-if="animTotal>12">
<button :disabled="busy||!animPage" @click="run(()=>refreshAnimations(animPage-1))">上一页动画</button>
<span>{{animPage+1}} / {{animPages}}</span><button :disabled="busy||animPage+1>=animPages" @click="run(()=>refreshAnimations(animPage+1))">下一页动画</button></nav>
<div class="animation-list"><article v-for="a in animations" :key="a.id" class="panel"><p class="eyebrow"><span class="state" :data-status="a.status">{{statusNames[a.status]}}</span> {{a.status}} / REV {{a.revision}}</p><h3>{{a.name}}</h3><p>{{a.frameCount}} 帧 · 参考 {{a.fps}} FPS</p><AssetPreview :api="api" :route="'/projects/'+activeProject.id+'/animations/'+a.id" :editable="canWrite && a.status==='DRAFT'" @saved="refreshAnimations()"/><div v-if="(canWrite || canDelete) && a.status==='DRAFT'" class="actions"><button v-if="canWrite" class="secondary" @click="editAnimation(a)">编辑</button><button v-if="canDelete" class="secondary" :disabled="busy" @click="run(()=>removeAnimation(a))">删除</button></div><template v-if="canWrite && a.status==='DRAFT'"><p v-if="!reviewerOptions.length">暂无可选审核员。请由管理员为另一位启用的用户分配审核角色，再重新打开项目。</p><label>审核员<select v-model.number="selectedReviewer[a.id]"><option disabled :value="undefined">请选择</option><option v-for="r in reviewerOptions" :key="r.id" :value="r.id">{{r.username}}</option></select></label><button :disabled="busy || !selectedReviewer[a.id] || a.frameCount<1" @click="run(()=>submitReview(a))">提交审核</button></template><p v-if="a.status==='IN_REVIEW'" class="hint">已提交，等待指定审核员处理。此版本暂时锁定。</p><p v-if="a.reviewNote">审核意见：{{a.reviewNote}}</p><button v-if="canWrite && ['APPROVED','REJECTED'].includes(a.status)" :disabled="busy" @click="run(()=>revise(a))">创建下一版本</button></article><p v-if="!animations.length">{{animQuery?'没有符合条件的动画。':'暂无动画。'}}</p></div></section>
</template></template></main>
</template>
<style>
*{box-sizing:border-box}body{margin:0;background:#10121b;color:#e8edf9;font:15px system-ui,sans-serif}main{max-width:960px;margin:0 auto;padding:40px 24px}header,.bar,.actions{display:flex;align-items:center;gap:14px}header{padding-bottom:30px;border-bottom:1px solid #303747;margin-bottom:28px}.logo{display:grid;place-items:center;width:64px;height:64px;background:#7aefc0;color:#10231f;font-size:36px;border-radius:16px}h1,h2,h3,p{margin:0 0 12px}.eyebrow{font:12px monospace;letter-spacing:.12em;color:#7aefc0}.tag{margin-left:auto;color:#aab3c2;border:1px solid #445063;padding:6px 12px;border-radius:6px}.bar{justify-content:space-between}.panel{background:#1b2030;border:1px solid #303747;border-radius:14px;padding:24px;margin-bottom:20px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(250px,1fr));gap:16px}.project{overflow-wrap:anywhere}label{display:block;margin-bottom:16px;color:#bac8d9}input,textarea,select{display:block;width:100%;margin-top:6px;background:#10121b;color:#fff;border:1px solid #45516b;border-radius:7px;padding:12px;font:inherit}button{cursor:pointer;border:0;border-radius:7px;padding:10px 20px;background:#7aefc0;color:#10231f;font-weight:bold}.secondary{background:#303747;color:#e8edf9}button:disabled{background:#333c50;color:#cbd7ec;cursor:not-allowed}.pagination{margin-bottom:20px}.pagination p{margin:0}.search-panel label{margin-bottom:10px}.notice{background:#502c37;padding:14px;border-radius:8px}p{color:#bac8d9}
:focus-visible{outline:3px solid #ffd881;outline-offset:4px}input,select,textarea{border-color:#8293aa}a{color:#8ef2d1}nav{margin-bottom:18px}button.secondary{border:1px solid #94a6c1}button:focus-visible,a:focus-visible{scroll-margin:24px}.bar,.actions,header{flex-wrap:wrap}.panel{min-width:0;overflow-wrap:anywhere}.search-panel{margin:14px 0}input::placeholder{color:#adbdcc}
@media(max-width:560px){main{padding:18px 12px}.panel{padding:14px}.grid{grid-template-columns:1fr}h1{font-size:23px}}
body{background:radial-gradient(ellipse at 20% 0%,#172941,transparent 54%),#10121b;min-height:100vh}
.welcome{display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:50px;margin-top:7vh}
.intro h2{font-size:clamp(32px,4vw,46px);line-height:1.28;letter-spacing:.02em}
.intro>p,.welcome .panel p{line-height:1.75}
.study{margin:32px 0}.strip{aspect-ratio:4;background:url(/assets/flying-cat.png) center/100% 100% no-repeat,repeating-conic-gradient(#222d42 0 25%,#303b53 0 50%) 0/24px 24px;image-rendering:pixelated}
.beats{display:grid;grid-template-columns:repeat(4,1fr);text-align:center;margin-top:10px;color:#a7f9df;font:15px monospace}
.welcome .panel{padding:32px}.welcome .actions button{flex:1}
button:not(:disabled):hover{filter:brightness(1.1)}
@media(max-width:760px){.welcome{display:flex;flex-direction:column-reverse;gap:18px;margin-top:0}.welcome>*{width:100%}.intro{padding:16px}}
.signed-in{margin-bottom:24px}.signed-in p{margin:0;overflow-wrap:anywhere}
.asset-preview input[type=file]{min-width:0;max-width:100%}input,textarea,select{min-width:0}.grid{grid-template-columns:repeat(auto-fit,minmax(min(250px,100%),1fr))}
.register{background:#d5e6fb;color:#12283e}
.claims{display:flex;gap:10px;flex-wrap:wrap;padding:0;list-style:none}
.claims li{border:1px solid #788eaa;border-radius:8px;padding:10px 12px}
.claims code{color:#7aefc0}
.state{padding:5px 8px;display:inline-block;border-radius:5px;background:#364868;color:#fff;font:600 14px system-ui;letter-spacing:0}
.state[data-status="APPROVED"]{background:#134639;color:#90f5ce}
.state[data-status="REJECTED"]{background:#572f40;color:#ffe3e4}
.state[data-status="IN_REVIEW"]{background:#514025;color:#ffe6a0}
h2:focus{scroll-margin:28px}
@media(max-width:480px){.welcome .panel{padding:20px}.welcome .actions button{min-width:78px}.signed-in{gap:12px}}
/* 工作台与登录共用同一套字号、焦点和状态色。 */
:root{color-scheme:dark;--mint:#84f1cb;--ink:#0b1320;--edge:#36475f;--paper:#152235}
body{font:16px/1.6 "Microsoft YaHei UI","Microsoft YaHei",system-ui,sans-serif;background:radial-gradient(ellipse at 12% 4%,#15304a,transparent 55vh),#0a121e;color:#f2f6fc}
main{max-width:1140px;padding:26px 34px 70px}
header{gap:16px;padding-bottom:20px;margin-bottom:22px;flex-wrap:wrap}
h1,h2,h3,h4{line-height:1.35;overflow-wrap:anywhere}
h1{font-size:24px;margin:0}h2{font-size:22px}h3{font-size:19px}
h2,h3,h4{scroll-margin-top:32px}
header .eyebrow{margin:0 0 4px}
.logo{width:54px;height:54px;image-rendering:pixelated;background:#123f44 url(/assets/flying-cat.png) left center/400% 100% no-repeat;border:1px solid #387373;border-radius:12px}
.eyebrow{color:var(--mint);font:600 13px/1.5 Consolas,monospace;letter-spacing:.12em}
.panel{border:1px solid var(--edge);background:var(--paper);border-radius:16px;box-shadow:0 9px 28px #02081125}
.panel .panel{background:#101c2c;box-shadow:none}
button,.secondary,.register{font-weight:600;font-family:inherit;font-size:15px;line-height:1.5;min-height:43px;border:1px solid transparent;padding:10px 18px;border-radius:9px}
button{background:var(--mint)}.secondary,.register{background:#20344c;color:#e8f3ff;border-color:#536b86}
button.danger{color:#ffd5da;border-color:#97596b;background:#412631}
input:not([type=checkbox]):not([type=range]),textarea,select{background:#0b1525;border:1px solid #657c96;border-radius:9px;padding:11px 13px;min-height:45px;max-width:100%}
input::placeholder,textarea::placeholder{color:#91a6bf}input[type=checkbox],input[type=range]{accent-color:#76efc6}
p,label{color:#c9d7ea}a{color:var(--mint);text-underline-offset:4px}.bar,.actions,.route-links,.sample-row{display:flex;flex-wrap:wrap;align-items:center;gap:12px}
.route-links{margin-bottom:20px}.route-links a{padding:6px 0;margin-right:15px}
.hint,.access{background:#103337;color:#baf6dd;border-left:3px solid #70e3bf;padding:12px 16px;line-height:1.75;border-radius:4px;overflow-wrap:anywhere}
.welcome{margin:clamp(28px,7vh,100px) auto;gap:7%;grid-template-columns:1.08fr 1fr}
.welcome h2{margin-bottom:16px}.intro h2{font-size:clamp(32px,3.3vw,48px)}
.strip{border-radius:12px;box-shadow:0 0 0 1px #4b6279}
.welcome .panel{padding:clamp(22px,3vw,40px)}.auth p{font-size:15px}.auth .rules{font-size:14px;color:#b4c7dc;margin-bottom:18px}
.auth .actions button{min-height:48px}.auth form{margin-top:20px}.auth .hint{margin-bottom:16px}
.project{display:flex;flex-direction:column}.project .actions{margin-top:auto}.project h3{font-size:21px}
.project:hover{border-color:#79cbb9}.signed-in{padding:14px 0;border-bottom:1px solid var(--edge)}
.notice{color:#ffecf1;border:1px solid #ae6773;overflow-wrap:anywhere}
.jump-error{position:fixed;bottom:18px;right:18px;z-index:4;background:#352133;padding:10px;border-radius:9px}
.tag{color:#b5ffdf;border-color:#428575}
.sample-row{margin:12px 0;color:#c0d5e7;font-size:14px}.rhythm{display:flex;gap:3px;margin:10px 0}
.rhythm span{min-width:0;background:#60e3bd;color:#072132;font:bold 14px/30px monospace;text-align:center;overflow:hidden}
.rhythm span:nth-child(even){background:#9abefa}
.state[data-status="SUCCEEDED"]{background:#174434;color:#aaffd2}.state[data-status="FAILED"]{background:#5c2439;color:#ffe3ee}
.audit-table th{background:#1f334a}.audit-table tr:hover td{background:#1e3246}
@media(max-width:760px){main{padding:18px 14px 60px}.panel{padding:16px}.welcome{gap:30px;margin-top:12px}.welcome .panel{padding:20px}header{gap:10px}h1{font-size:21px}.logo{width:46px;height:46px}.tag{margin-left:0}.intro h2{font-size:31px}.actions{gap:9px}button,.secondary{padding:10px 13px}.grid{grid-template-columns:minmax(0,1fr)}.bar>*{min-width:0}.signed-in{margin-bottom:16px}.panel .panel{padding:12px}.beats{font-size:13px}.sample-row span{display:block}}


</style>
