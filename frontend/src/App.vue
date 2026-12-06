<script setup>
import {ref,onMounted,computed} from 'vue';
import AdminPanel from './AdminPanel.vue';
const user=ref(null), projects=ref([]), username=ref(''), password=ref(''), name=ref(''), description=ref(''), editId=ref(null), notice=ref(''), busy=ref(false);
async function api(path, options={}) {
 const method=options.method||'GET', headers={...options.headers};
 if(method!=='GET') {
   const response=await fetch('/api/csrf'); if(!response.ok) throw new Error('无法取得请求令牌');
   const csrf=await response.json(); headers[csrf.headerName]=csrf.token;
 }
 const res=await fetch('/api'+path,{...options,headers});
 if (!res.ok) throw new Error('操作失败（HTTP '+res.status+'）');
 return res.status===204||res.headers.get('content-length')==='0'?null:await res.text().then(t=>t?JSON.parse(t):null);
}
const canAdmin=computed(()=>user.value?.authorities?.includes('RBAC_ADMIN'));
const canRead=computed(()=>user.value?.authorities?.includes('PROJECT_READ'));
const canWrite=computed(()=>user.value?.authorities?.includes('PROJECT_WRITE'));
const activeProject=ref(null), animations=ref([]), animationName=ref(''), frameCount=ref(0), fps=ref(12), animationId=ref(null);
function animationReset(){animationName.value='';frameCount.value=0;fps.value=12;animationId.value=null}
async function openProject(p){const items=await api('/projects/'+p.id+'/animations');activeProject.value=p;animations.value=items;animationReset()}
async function refreshAnimations(){animations.value=await api('/projects/'+activeProject.value.id+'/animations')}
function editAnimation(a){animationId.value=a.id;animationName.value=a.name;frameCount.value=a.frameCount;fps.value=a.fps}
async function saveAnimation(){await api('/projects/'+activeProject.value.id+'/animations'+(animationId.value===null?'':'/'+animationId.value),{method:animationId.value===null?'POST':'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:animationName.value,frameCount:frameCount.value,fps:fps.value})});animationReset();await refreshAnimations()}
async function removeAnimation(a){if(!confirm('删除草稿动画 '+a.name+'？'))return;await api('/projects/'+activeProject.value.id+'/animations/'+a.id,{method:'DELETE'});animationReset();await refreshAnimations()}
async function refresh(){user.value=await api('/me');projects.value=canRead.value?await api('/projects'):[];if(activeProject.value&&!projects.value.some(p=>p.id===activeProject.value.id)){activeProject.value=null;animations.value=[]}}
async function run(fn){if(busy.value)return;busy.value=true;notice.value='';try{await fn()}catch(e){notice.value=e.message}finally{busy.value=false}}
async function login(){await api('/login',{method:'POST',body:new URLSearchParams({username:username.value,password:password.value})});password.value='';await refresh()}
async function register(){await api('/register',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:username.value,password:password.value})});await login()}
async function save(){await api('/projects'+(editId.value===null?'':'/'+editId.value),{method:editId.value===null?'POST':'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:name.value,description:description.value})});reset();await refresh()}
function reset(){editId.value=null;name.value='';description.value=''}
function edit(p){editId.value=p.id;name.value=p.name;description.value=p.description}
async function remove(p){if(!confirm('删除项目 '+p.name+'？'))return;await api('/projects/'+p.id,{method:'DELETE'});reset();await refresh()}
async function logout(){await api('/logout',{method:'POST'});user.value=null;projects.value=[];activeProject.value=null;animations.value=[];animationReset();reset()}
onMounted(async()=>{try{await refresh()}catch{user.value=null}})
</script>
<template>
<main><header><div class="logo">▦</div><div><p class="eyebrow">PIXEL STUDIO / 01</p><h1>像素动画工作室</h1></div><span class="tag">基础版</span></header>
<p v-if="notice" role="alert" class="notice">{{notice}}</p>
<section v-if="!user" class="panel"><h2>开始创作</h2><p>注册创作者账户，建立自己的动画项目。</p><form @submit.prevent="run(login)"><label>用户名<input v-model.trim="username" autocomplete="username" required minlength="3" maxlength="50"></label><label>密码<input type="password" v-model="password" autocomplete="current-password" required minlength="6" maxlength="60"></label><div class="actions"><button :disabled="busy">登录</button><button type="button" class="secondary" :disabled="busy" @click="run(register)">注册</button></div></form></section>
<template v-else><div class="bar"><p>{{user.username}}</p><button class="secondary" @click="run(logout)" :disabled="busy">退出</button></div><AdminPanel v-if="canAdmin" :api="api" :username="user.username"/><template v-if="canRead"><div class="bar"><div><h2>我的项目</h2><p>{{user.username}} · {{projects.length}} 个项目</p></div></div>
<section v-if="canWrite" class="panel"><h2>{{editId===null?'新建项目':'编辑项目'}}</h2><form @submit.prevent="run(save)"><label>项目名称<input v-model.trim="name" maxlength="120" required></label><label>项目描述<textarea v-model="description" maxlength="500" rows="3"></textarea></label><div class="actions"><button :disabled="busy">保存</button><button v-if="editId!==null" type="button" class="secondary" @click="reset">取消</button></div></form></section>
<div class="grid"><article v-for="p in projects" :key="p.id" class="panel project"><span class="eyebrow">PROJECT #{{p.id}}</span><h3>{{p.name}}</h3><p>{{p.description||'暂无描述'}}</p><div class="actions"><button @click="run(()=>openProject(p))" :disabled="busy">动画</button><button v-if="canWrite" class="secondary" @click="edit(p)">编辑</button><button v-if="canWrite" class="secondary" @click="run(()=>remove(p))" :disabled="busy">删除</button></div></article><p v-if="!projects.length">还没有项目，先创建一个。</p></div>
<section v-if="activeProject" class="panel"><div class="bar"><div><p class="eyebrow">ANIMATIONS</p><h2>{{activeProject.name}} · 动画</h2></div><button class="secondary" @click="activeProject=null">关闭</button></div>
<form v-if="canWrite" @submit.prevent="run(saveAnimation)"><label>动画名称<input v-model.trim="animationName" required maxlength="120"></label><label>帧数<input v-model.number="frameCount" type="number" min="0" max="4096" required></label><label>帧率 FPS<input v-model.number="fps" type="number" min="1" max="60" required></label><div class="actions"><button :disabled="busy">保存动画</button><button v-if="animationId!==null" type="button" class="secondary" @click="animationReset">取消</button></div></form>
<div class="grid"><article v-for="a in animations" :key="a.id" class="panel"><p class="eyebrow">{{a.status}} / REV {{a.revision}}</p><h3>{{a.name}}</h3><p>{{a.frameCount}} 帧 · {{a.fps}} FPS</p><div v-if="canWrite && a.status==='DRAFT'" class="actions"><button class="secondary" @click="editAnimation(a)">编辑</button><button class="secondary" :disabled="busy" @click="run(()=>removeAnimation(a))">删除</button></div></article><p v-if="!animations.length">暂无动画。</p></div></section>
</template></template></main>
</template>
<style>
*{box-sizing:border-box}body{margin:0;background:#10121b;color:#e8edf9;font:15px system-ui,sans-serif}main{max-width:960px;margin:0 auto;padding:40px 24px}header,.bar,.actions{display:flex;align-items:center;gap:14px}header{padding-bottom:30px;border-bottom:1px solid #303747;margin-bottom:28px}.logo{display:grid;place-items:center;width:64px;height:64px;background:#7aefc0;color:#10231f;font-size:36px;border-radius:16px}h1,h2,h3,p{margin:0 0 12px}.eyebrow{font:12px monospace;letter-spacing:.12em;color:#7aefc0}.tag{margin-left:auto;color:#aab3c2;border:1px solid #445063;padding:6px 12px;border-radius:6px}.bar{justify-content:space-between}.panel{background:#1b2030;border:1px solid #303747;border-radius:14px;padding:24px;margin-bottom:20px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(250px,1fr));gap:16px}.project{overflow-wrap:anywhere}label{display:block;margin-bottom:16px;color:#bac8d9}input,textarea{display:block;width:100%;margin-top:6px;background:#10121b;color:#fff;border:1px solid #45516b;border-radius:7px;padding:12px;font:inherit}button{cursor:pointer;border:0;border-radius:7px;padding:10px 20px;background:#7aefc0;color:#10231f;font-weight:bold}.secondary{background:#303747;color:#e8edf9}button:disabled{opacity:.5;cursor:wait}.notice{background:#502c37;padding:14px;border-radius:8px}p{color:#bac8d9}
</style>
