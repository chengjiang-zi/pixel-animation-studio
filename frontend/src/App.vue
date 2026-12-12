<script setup>
import {ref,onMounted,computed} from 'vue';
import AdminPanel from './AdminPanel.vue';
import AssetPreview from './AssetPreview.vue';
const user=ref(null), projects=ref([]), username=ref(''), password=ref(''), name=ref(''), description=ref(''), editId=ref(null), notice=ref(''), busy=ref(false);
async function api(path, options={}) {
 const method=options.method||'GET', headers={...options.headers};
 if(method!=='GET') {
   const response=await fetch('/api/csrf'); if(!response.ok) throw new Error('无法取得请求令牌');
   const csrf=await response.json(); headers[csrf.headerName]=csrf.token;
 }
 const res=await fetch('/api'+path,{...options,headers});
 if (!res.ok) {
   const detail=await res.json().catch(()=>null);
   const messages={VALIDATION_ERROR:'请检查输入字段',INVALID_REQUEST:'请求格式或参数无效',FILE_TOO_LARGE:'文件超过允许的大小',INVALID_CREDENTIALS:'用户名或密码有误',AUTH_REQUIRED:'请先登录',ACCESS_DENIED:'没有操作权限',NOT_FOUND:'资源不存在或不可访问'};
   const fields=detail?.fields?Object.keys(detail.fields):[];
   const message=messages[detail?.code]||detail?.message||('操作失败（HTTP '+res.status+'）');
   throw new Error(message+(fields.length?'：'+fields.join('、'):''));
 }
 return res.status===204||res.headers.get('content-length')==='0'?null:await res.text().then(t=>t?JSON.parse(t):null);
}
const searchDraft=ref(''),searchQuery=ref(''),projectPage=ref(0),projectTotal=ref(0),projectSize=12;
const pageCount=computed(()=>Math.max(1,Math.ceil(projectTotal.value/projectSize)));
async function loadProjects(){
 if(!canRead.value){projects.value=[];projectTotal.value=0;return}
 const load=()=>api('/projects/page?'+new URLSearchParams({q:searchQuery.value,page:projectPage.value,size:projectSize}));
 let result=await load();
 const last=Math.max(0,Math.ceil(result.total/projectSize)-1);
 if(projectPage.value>last){projectPage.value=last;result=await load()}
 projects.value=result.items;projectTotal.value=result.total;
}
async function filterProjects(){searchQuery.value=searchDraft.value.trim();projectPage.value=0;await loadProjects()}
async function goPage(page){projectPage.value=page;await loadProjects()}
const canAdmin=computed(()=>user.value?.authorities?.includes('RBAC_ADMIN'));
const canRead=computed(()=>user.value?.authorities?.includes('PROJECT_READ'));
const canReview=computed(()=>user.value?.authorities?.includes('ANIMATION_REVIEW'));
const reviewQueue=ref([]), reviewerOptions=ref([]), selectedReviewer=ref({}), reviewNotes=ref({});
async function loadReviews(){reviewQueue.value=canReview.value?await api('/reviews'):[]}
async function submitReview(a){const reviewerId=selectedReviewer.value[a.id];if(!reviewerId)throw new Error('请选择审核员');await api('/projects/'+activeProject.value.id+'/animations/'+a.id+'/submit',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({reviewerId})});await refreshAnimations()}
async function revise(a){await api('/projects/'+activeProject.value.id+'/animations/'+a.id+'/revision',{method:'POST'});await refreshAnimations()}
async function decide(r,approved){const note=reviewNotes.value[r.id]||'';if(!approved&&!note.trim())throw new Error('驳回必须填写原因');await api('/reviews/'+r.id+'/decision',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({approved,note})});await loadReviews()}
const canWrite=computed(()=>user.value?.authorities?.includes('PROJECT_WRITE'));
const activeProject=ref(null), animations=ref([]), animationName=ref(''), frameCount=ref(0), fps=ref(12), animationId=ref(null);
function animationReset(){animationName.value='';frameCount.value=0;fps.value=12;animationId.value=null}
async function openProject(p){const items=await api('/projects/'+p.id+'/animations');activeProject.value=p;animations.value=items;reviewerOptions.value=canWrite.value?await api('/projects/reviewers'):[];animationReset()}
async function refreshAnimations(){animations.value=await api('/projects/'+activeProject.value.id+'/animations')}
function editAnimation(a){animationId.value=a.id;animationName.value=a.name;frameCount.value=a.frameCount;fps.value=a.fps}
async function saveAnimation(){await api('/projects/'+activeProject.value.id+'/animations'+(animationId.value===null?'':'/'+animationId.value),{method:animationId.value===null?'POST':'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:animationName.value,frameCount:frameCount.value,fps:fps.value})});animationReset();await refreshAnimations()}
async function removeAnimation(a){if(!confirm('删除草稿动画 '+a.name+'？'))return;await api('/projects/'+activeProject.value.id+'/animations/'+a.id,{method:'DELETE'});animationReset();await refreshAnimations()}
async function refresh(){user.value=await api('/me');await loadReviews();await loadProjects();if(activeProject.value&&!canRead.value){activeProject.value=null;animations.value=[]}}
async function run(fn){if(busy.value)return;busy.value=true;notice.value='';try{await fn()}catch(e){notice.value=e.message}finally{busy.value=false}}
async function login(){await api('/login',{method:'POST',body:new URLSearchParams({username:username.value,password:password.value})});password.value='';await refresh()}
async function register(){await api('/register',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:username.value,password:password.value})});await login()}
async function save(){const saved=await api('/projects'+(editId.value===null?'':'/'+editId.value),{method:editId.value===null?'POST':'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:name.value,description:description.value})});if(activeProject.value?.id===saved.id)activeProject.value=saved;if(editId.value===null){projectPage.value=0;searchQuery.value='';searchDraft.value=''}reset();await refresh()}
function reset(){editId.value=null;name.value='';description.value=''}
function edit(p){editId.value=p.id;name.value=p.name;description.value=p.description}
async function remove(p){if(!confirm('删除项目 '+p.name+'？'))return;await api('/projects/'+p.id,{method:'DELETE'});if(activeProject.value?.id===p.id){activeProject.value=null;animations.value=[]}reset();await refresh()}
async function logout(){await api('/logout',{method:'POST'});user.value=null;reviewQueue.value=[];reviewNotes.value={};selectedReviewer.value={};projects.value=[];projectTotal.value=0;projectPage.value=0;searchDraft.value='';searchQuery.value='';activeProject.value=null;animations.value=[];animationReset();reset()}
onMounted(async()=>{try{await refresh()}catch{user.value=null}})
</script>
<template>
<main><header><div class="logo">▦</div><div><p class="eyebrow">PIXEL STUDIO / 01</p><h1>像素动画工作室</h1></div><span class="tag">基础版</span></header>
<p v-if="notice" role="alert" class="notice">{{notice}}</p>
<section v-if="!user" class="panel"><h2>开始创作</h2><p>注册创作者账户，建立自己的动画项目。</p><form @submit.prevent="run(login)"><label>用户名<input v-model.trim="username" autocomplete="username" required minlength="3" maxlength="50"></label><label>密码<input type="password" v-model="password" autocomplete="current-password" required minlength="6" maxlength="60"></label><div class="actions"><button :disabled="busy">登录</button><button type="button" class="secondary" :disabled="busy" @click="run(register)">注册</button></div></form></section>
<template v-else><div class="bar"><p>{{user.username}}</p><button class="secondary" @click="run(logout)" :disabled="busy">退出</button></div><AdminPanel v-if="canAdmin" :api="api" :username="user.username"/><section v-if="canReview" class="panel"><div class="bar"><h2>审核工作台</h2><button class="secondary" @click="run(loadReviews)">刷新</button></div><p v-if="!reviewQueue.length">暂无分配的审核任务。</p><article v-for="r in reviewQueue" :key="r.id" class="panel"><p class="eyebrow">{{r.status}} · REV {{r.revision}}</p><h3>{{r.projectName}} / {{r.name}}</h3><p>{{r.frameCount}} 帧 · 参考 {{r.fps}} FPS</p><AssetPreview :api="api" :route="'/reviews/'+r.id" :editable="false"/><p v-if="r.reviewNote">{{r.reviewNote}}</p><template v-if="r.status==='IN_REVIEW'"><label>审核意见<textarea v-model="reviewNotes[r.id]" maxlength="500"></textarea></label><div class="actions"><button :disabled="busy" @click="run(()=>decide(r,true))">通过</button><button :disabled="busy" class="secondary" @click="run(()=>decide(r,false))">驳回</button></div></template></article></section><template v-if="canRead"><div class="bar"><div><h2>我的项目</h2><p>{{user.username}} · {{projectTotal}} 个项目</p></div></div>
<section v-if="canWrite" class="panel"><h2>{{editId===null?'新建项目':'编辑项目'}}</h2><form @submit.prevent="run(save)"><label>项目名称<input v-model.trim="name" maxlength="120" required></label><label>项目描述<textarea v-model="description" maxlength="500" rows="3"></textarea></label><div class="actions"><button :disabled="busy">保存</button><button v-if="editId!==null" type="button" class="secondary" @click="reset">取消</button></div></form></section>
<form class="panel search-panel" @submit.prevent="run(filterProjects)"><label>搜索项目<input v-model="searchDraft" placeholder="名称或描述" maxlength="120"></label><div class="actions"><button :disabled="busy">搜索</button><button type="button" class="secondary" :disabled="busy" @click="searchDraft='';run(filterProjects)">清空</button></div></form><div class="grid"><article v-for="p in projects" :key="p.id" class="panel project"><span class="eyebrow">PROJECT #{{p.id}}</span><h3>{{p.name}}</h3><p>{{p.description||'暂无描述'}}</p><div class="actions"><button @click="run(()=>openProject(p))" :disabled="busy">动画</button><button v-if="canWrite" class="secondary" @click="edit(p)">编辑</button><button v-if="canWrite" class="secondary" @click="run(()=>remove(p))" :disabled="busy">删除</button></div></article><p v-if="!projects.length">{{searchQuery?'没有匹配的项目':'还没有项目，先创建一个。'}}</p></div>
<div class="bar pagination"><button class="secondary" :disabled="busy||projectPage===0" @click="run(()=>goPage(projectPage-1))">上一页</button><p>第 {{projectPage+1}} / {{pageCount}} 页</p><button class="secondary" :disabled="busy||projectPage+1>=pageCount" @click="run(()=>goPage(projectPage+1))">下一页</button></div>
<section v-if="activeProject" class="panel"><div class="bar"><div><p class="eyebrow">ANIMATIONS</p><h2>{{activeProject.name}} · 动画</h2></div><button class="secondary" @click="activeProject=null">关闭</button></div>
<form v-if="canWrite" @submit.prevent="run(saveAnimation)"><label>动画名称<input v-model.trim="animationName" required maxlength="120"></label><label>帧数<input v-model.number="frameCount" type="number" min="0" max="4096" required></label><label>帧率 FPS<input v-model.number="fps" type="number" min="1" max="60" required></label><div class="actions"><button :disabled="busy">保存动画</button><button v-if="animationId!==null" type="button" class="secondary" @click="animationReset">取消</button></div></form>
<div class="grid"><article v-for="a in animations" :key="a.id" class="panel"><p class="eyebrow">{{a.status}} / REV {{a.revision}}</p><h3>{{a.name}}</h3><p>{{a.frameCount}} 帧 · 参考 {{a.fps}} FPS</p><AssetPreview :api="api" :route="'/projects/'+activeProject.id+'/animations/'+a.id" :editable="canWrite && a.status==='DRAFT'" @saved="refreshAnimations"/><div v-if="canWrite && a.status==='DRAFT'" class="actions"><button class="secondary" @click="editAnimation(a)">编辑</button><button class="secondary" :disabled="busy" @click="run(()=>removeAnimation(a))">删除</button></div><template v-if="canWrite && a.status==='DRAFT'"><label>审核员<select v-model.number="selectedReviewer[a.id]"><option disabled :value="undefined">请选择</option><option v-for="r in reviewerOptions" :key="r.id" :value="r.id">{{r.username}}</option></select></label><button :disabled="busy || !selectedReviewer[a.id] || a.frameCount<1" @click="run(()=>submitReview(a))">提交审核</button></template><p v-if="a.reviewNote">审核意见：{{a.reviewNote}}</p><button v-if="canWrite && ['APPROVED','REJECTED'].includes(a.status)" :disabled="busy" @click="run(()=>revise(a))">创建下一版本</button></article><p v-if="!animations.length">暂无动画。</p></div></section>
</template></template></main>
</template>
<style>
*{box-sizing:border-box}body{margin:0;background:#10121b;color:#e8edf9;font:15px system-ui,sans-serif}main{max-width:960px;margin:0 auto;padding:40px 24px}header,.bar,.actions{display:flex;align-items:center;gap:14px}header{padding-bottom:30px;border-bottom:1px solid #303747;margin-bottom:28px}.logo{display:grid;place-items:center;width:64px;height:64px;background:#7aefc0;color:#10231f;font-size:36px;border-radius:16px}h1,h2,h3,p{margin:0 0 12px}.eyebrow{font:12px monospace;letter-spacing:.12em;color:#7aefc0}.tag{margin-left:auto;color:#aab3c2;border:1px solid #445063;padding:6px 12px;border-radius:6px}.bar{justify-content:space-between}.panel{background:#1b2030;border:1px solid #303747;border-radius:14px;padding:24px;margin-bottom:20px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(250px,1fr));gap:16px}.project{overflow-wrap:anywhere}label{display:block;margin-bottom:16px;color:#bac8d9}input,textarea,select{display:block;width:100%;margin-top:6px;background:#10121b;color:#fff;border:1px solid #45516b;border-radius:7px;padding:12px;font:inherit}button{cursor:pointer;border:0;border-radius:7px;padding:10px 20px;background:#7aefc0;color:#10231f;font-weight:bold}.secondary{background:#303747;color:#e8edf9}button:disabled{opacity:.5;cursor:wait}.pagination{margin-bottom:20px}.pagination p{margin:0}.search-panel label{margin-bottom:10px}.notice{background:#502c37;padding:14px;border-radius:8px}p{color:#bac8d9}
</style>
