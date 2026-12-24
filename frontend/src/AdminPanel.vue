<script setup>
import {computed,nextTick,onBeforeUnmount,onMounted,ref} from 'vue';
const props=defineProps({api:{type:Function,required:true},username:{type:String,required:true}});
const pageSize=10,users=ref({items:[],total:0,page:0,size:pageSize}),roles=ref([]),permissions=ref([]);
const userDraft=ref(''),userQuery=ref(''),roleQuery=ref('');
const newUser=ref({username:'',password:''}),newRole=ref({code:'',name:''});
const busy=ref(false),searching=ref(false),ready=ref(false),error=ref(''),message=ref('');
const locked=computed(()=>busy.value||searching.value||!ready.value);
const pageCount=computed(()=>Math.max(1,Math.ceil(users.value.total/pageSize)));
const availableRoles=computed(()=>roles.value.filter(r=>r.code!=='ADMIN'));
const availablePermissions=computed(()=>permissions.value.filter(p=>p.code!=='RBAC_ADMIN'));
const filteredRoles=computed(()=>{
 const q=roleQuery.value.trim().toLowerCase();
 return roles.value.filter(r=>r.name.toLowerCase().includes(q)||r.code.toLowerCase().includes(q));
});
const permissionNames={PROJECT_WRITE:'新增和修改项目及动画',PROJECT_DELETE:'删除项目及草稿动画'};
// 按角色合并已保存的权限；撤销一个角色不一定意味着失去它与其他角色共享的权限。
function rights(ids){
 const all=new Set(roles.value.filter(r=>ids.includes(r.id)).flatMap(r=>r.permissionIds))
 return permissions.value.filter(p=>all.has(p.id)).map(p=>permissionNames[p.code]||p.name).join('、')||'无'
}
// 从服务端返回的角色里追加一个。保留已有角色，直到点保存才提交。
function appendRole(u,select){
 const role=availableRoles.value.find(r=>String(r.id)===select.value)
 if(role&&!u.selected.includes(role.id))u.selected=[...u.selected,role.id]
 select.value=''
}
// 逐项列出权限来源，方便判断移除某个角色后还有谁授予同一权限。
function sources(ids,permissionId){
 return roles.value.filter(r=>ids.includes(r.id)&&r.permissionIds.includes(permissionId)).map(r=>r.name).join('、')
}
// 模板只修改角色草稿。按权限代码匹配当前数据库 ID，绝不包含受保护的后台管理权限。
const presets=[
 {name:'只读项目',codes:['PROJECT_READ']},
 {name:'创作（不含删除）',codes:['PROJECT_READ','PROJECT_WRITE']},
 {name:'创作和删除',codes:['PROJECT_READ','PROJECT_WRITE','PROJECT_DELETE']},
 {name:'仅审核分配的动画',codes:['ANIMATION_REVIEW']}
]
function applyPreset(r,select){
 const preset=presets.find(item=>item.name===select.value)
 select.value=''
 if(!preset)return
 const ids=availablePermissions.value.filter(p=>preset.codes.includes(p.code)).map(p=>p.id)
 if(ids.length!==preset.codes.length){error.value='模板所需权限不齐，请刷新管理数据。';return}
 r.selected=ids
}
const isProtected=u=>u.username===props.username||roles.value.some(r=>r.code==='ADMIN'&&u.roleIds.includes(r.id));
const json=(method,body)=>({method,headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
const relogin='相关用户重新登录后生效。';
const passwordRule='密码须为 6–60 位，包含英文字母和数字，可用半角符号，不能含空格。';
const passwordPattern='(?=.*[A-Za-z])(?=.*[0-9])[!-~]{6,60}';
const errors={
 'Username already exists':'用户名已存在，请换一个用户名。',
 'Role already exists':'角色代码已存在，请换一个代码。',
 'Role assigned to users':'仍有用户使用此角色，请先取消分配。',
 'User owns projects or review records':'该用户有项目或审核记录，无法删除。',
 'User has dependent data':'该用户有关联数据，无法删除。',
 'Unknown role':'角色已变更，请刷新管理数据。',
 'Invalid or protected permission':'权限无效或受保护，请刷新管理数据。'
};
function explain(e){
 if(e.message?.startsWith('请检查输入字段'))return '请检查输入内容是否符合要求。';
 return errors[e.message]||(/[\u4e00-\u9fff]/.test(e.message)?e.message:'操作失败，请刷新管理数据后重试。');
}

const changed=(a,b)=>a.length!==b.length||a.some(id=>!b.includes(id));
const userEdited=u=>changed(u.selected,u.roleIds)||!!u.password;
const roleEdited=r=>changed(r.selected,r.permissionIds)||r.draftName!==r.name;
const canLeaveUsers=()=>!users.value.items.some(userEdited)||confirm('离开本页会清除未保存的用户角色和重置密码，确认继续？');
function focus(id){
 document.getElementById(id)?.focus();
}
let request=0;
onBeforeUnmount(()=>{request++});
async function restoreFocus(token,source,target){
 await nextTick();
 if(token!==request||(document.activeElement!==document.body&&document.activeElement!==source))return;
 if(error.value&&(!ready.value||!source?.isConnected))focus('admin-error');
 else if(!error.value&&target)focus(target);
 else if(source?.isConnected)source.focus();
}

// 输入框中的文字只有提交后才参与分页和写入后的刷新。
async function readPage(q,page){
 const read=n=>props.api('/admin/users/page?'+new URLSearchParams({q,page:n,size:pageSize}));
 const result=await read(page);
 const last=Math.max(0,Math.ceil(result.total/pageSize)-1);
 return page>last?read(last):result;
}
function setUsers(result,q,keepEdits){
 const previous=new Map(users.value.items.map(u=>[u.id,u]));
 const items=result.items.map(u=>{
  const old=keepEdits&&!isProtected(u)&&previous.get(u.id);
  const selected=old&&changed(old.selected,old.roleIds)?old.selected.filter(id=>availableRoles.value.some(r=>r.id===id)):u.roleIds;
  return {...u,selected,password:old?.password||''};
 });
 users.value={...result,items};
 userQuery.value=q;
}
async function findUsers(q,page=0,clear=false){
 if(busy.value||!ready.value||!canLeaveUsers())return;
 if(clear)userDraft.value='';
 const token=++request,source=document.activeElement,draft=userDraft.value;
 searching.value=true;error.value='';message.value='';
 try{
  const result=await readPage(q,page);
  if(token===request)setUsers(result,q,false);
 }catch(e){
  if(token===request)error.value=explain(e);
 }finally{
  if(token===request){
   searching.value=false;
   if(userDraft.value===draft)await restoreFocus(token,source,clear?'admin-user-search':'admin-user-count');
  }
 }
}

// 一次只提交一项改动。保留其他表单的草稿，整组请求成功后再替换列表。
async function run(action,success='',target=''){
 if(busy.value||searching.value||(action&&!ready.value))return;
 const token=++request,source=document.activeElement;
 busy.value=true;error.value='';message.value='';
 let saved=false;
 try{
  if(action){await action();saved=true}
  if(token!==request)return;
  const q=userQuery.value,page=users.value.page;
  const [result,list,perms]=await Promise.all([readPage(q,page),props.api('/admin/roles'),props.api('/admin/permissions')]);
  if(token!==request)return;
  const previous=new Map(roles.value.map(r=>[r.id,r]));
  roles.value=list.map(r=>{
   const old=saved&&previous.get(r.id);
   return {...r,draftName:old&&old.draftName!==old.name?old.draftName:r.name,
    selected:old&&changed(old.selected,old.permissionIds)?old.selected:r.permissionIds};
  });
  permissions.value=perms;
  setUsers(result,q,saved);
  ready.value=true;message.value=success;
 }catch(e){
  if(token!==request)return;
  if(saved)ready.value=false;
  error.value=saved?success+' 列表刷新失败，请刷新管理数据，无需重复提交。':explain(e);
 }finally{
  if(token===request){
   busy.value=false;
   await restoreFocus(token,source,target);
  }
 }
}
function refresh(){
 if((users.value.items.some(userEdited)||roles.value.some(roleEdited))&&!confirm('刷新将清除列表中未保存的修改，确认刷新？'))return;
 run(null,'管理数据已刷新。');
}
async function createUser(){
 await props.api('/admin/users',json('POST',newUser.value));
 newUser.value={username:'',password:''};
 userDraft.value='';userQuery.value='';users.value={items:[],total:0,page:0,size:pageSize};
}
async function addRole(){
 await props.api('/admin/roles',json('POST',newRole.value));
 newRole.value={code:'',name:''};roleQuery.value='';
}
function saveRoles(u){
 if(!u.selected.length&&u.roleIds.length&&!confirm('确认移除“'+u.username+'”的全部角色？'))return;
 run(async()=>{
  await props.api('/admin/users/'+u.id+'/roles',json('PUT',{ids:u.selected}));
  u.roleIds=u.selected;
 },'已保存“'+u.username+'”的角色。'+relogin);
}
function savePerms(r){
 if(!r.selected.length&&r.permissionIds.length&&!confirm('确认移除“'+r.name+'”的全部可分配权限？'))return;
 run(async()=>{
  await props.api('/admin/roles/'+r.id+'/permissions',json('PUT',{ids:r.selected}));
  r.permissionIds=r.selected;
 },'已保存“'+r.name+'”的权限。'+relogin);
}
function renameRole(r){
 run(async()=>{
  await props.api('/admin/roles/'+r.id,json('PUT',{name:r.draftName}));
  r.name=r.draftName;
 },'已更新角色“'+r.code+'”的名称。',roleQuery.value.trim()?'admin-roles':'');
}
function toggleUser(u){
 const verb=u.enabled?'停用':'启用';
 if(confirm('确认'+verb+'用户“'+u.username+'”？'))
  run(()=>props.api('/admin/users/'+u.id+'/enabled',json('PUT',{enabled:!u.enabled})),'已'+verb+'用户“'+u.username+'”。');
}
function resetPassword(u){
 if(!confirm('确认重置“'+u.username+'”的密码？原密码将失效。'))return;
 run(async()=>{
  await props.api('/admin/users/'+u.id+'/password',json('PUT',{password:u.password}));
  u.password='';
 },'已重置“'+u.username+'”的密码。');
}
function removeUser(u){
 if(confirm('确认删除用户“'+u.username+'”？有业务记录的用户不能删除。'))
  run(()=>props.api('/admin/users/'+u.id,{method:'DELETE'}),'已删除用户“'+u.username+'”。','admin-users');
}
function removeRole(r){
 if(confirm('确认删除角色“'+r.name+'”（'+r.code+'）？仍有用户使用的角色不能删除。'))
  run(()=>props.api('/admin/roles/'+r.id,{method:'DELETE'}),'已删除角色“'+r.name+'”。','admin-roles');
}
onMounted(()=>run());
</script>
<template>
<section class="panel admin" aria-labelledby="admin-title">
 <div class="bar">
  <h2 id="admin-title">权限管理</h2>
  <button type="button" class="secondary" :disabled="busy||searching" @click="refresh">刷新管理数据</button>
 </div>
 <p class="hint">给一个人增加权限：先在角色列表配置并保存权限，再到用户列表勾选对应角色并保存。多个角色的权限会合并。</p>
 <p id="admin-relogin">用户角色和角色权限变更后，{{relogin}}</p>
 <nav id="admin-nav" tabindex="-1" class="shortcuts" aria-label="权限管理导航">
  <a href="#admin-new-user">跳到新增用户</a><a href="#admin-users">跳到用户列表</a>
  <a href="#admin-new-role">跳到新增角色</a><a href="#admin-roles">跳到角色列表</a>
 </nav>
 <div class="feedback">
  <p v-if="error" id="admin-error" role="alert" tabindex="-1" class="notice">{{error}}</p>
  <p v-else-if="busy||message" role="status">{{busy?'正在更新管理数据…':message}}</p>
 </div>

 <h3 id="admin-new-user" tabindex="-1">新增用户</h3>
 <p id="admin-user-rule">用户名为 3–50 位英文字母、数字或下划线。新用户默认分配创作者角色。</p>
 <p id="admin-password-rule">{{passwordRule}}</p>
 <form class="fields" aria-labelledby="admin-new-user" @submit.prevent="canLeaveUsers()&&run(createUser,'已创建用户“'+newUser.username+'”。','admin-users')">
  <label>用户名<input v-model.trim="newUser.username" required minlength="3" maxlength="50" pattern="[A-Za-z0-9_]{3,50}" autocomplete="off" aria-describedby="admin-user-rule" :disabled="locked"></label>
  <label>初始密码<input v-model="newUser.password" type="password" required minlength="6" maxlength="60" :pattern="passwordPattern" autocomplete="new-password" aria-describedby="admin-password-rule" :disabled="locked"></label>
  <button type="submit" :disabled="locked">创建</button>
 </form>

 <div class="bar section-title">
  <h3 id="admin-users" tabindex="-1">用户列表</h3>
  <a href="#admin-nav">返回管理导航</a>
 </div>
 <form class="fields" role="search" aria-label="用户查找" @submit.prevent="findUsers(userDraft.trim())">
  <label>查找用户<input id="admin-user-search" type="search" v-model="userDraft" maxlength="50" placeholder="输入完整或部分用户名" :disabled="busy||!ready"></label>
  <button type="submit" :disabled="busy||!ready">查找用户</button>
  <button type="button" class="secondary" :disabled="busy||!ready" @click="findUsers('',0,true)">清空用户查找</button>
 </form>
 <div class="bar results">
  <p id="admin-user-count" role="status" tabindex="-1">
   <template v-if="searching">正在查找用户…</template>
   <template v-else-if="ready">{{userQuery?'“'+userQuery+'”的匹配结果':'全部用户'}} · 共 {{users.total}} 人 · 每页 {{pageSize}} 人 · 第 {{users.page+1}} / {{pageCount}} 页</template>
   <template v-else-if="!busy">请刷新管理数据以加载用户列表。</template>
  </p>
  <nav v-if="pageCount>1" class="actions" aria-label="用户分页">
   <button type="button" class="secondary" :disabled="locked||users.page===0" @click="findUsers(userQuery,users.page-1)">上一页</button>
   <button type="button" class="secondary" :disabled="locked||users.page+1>=pageCount" @click="findUsers(userQuery,users.page+1)">下一页</button>
  </nav>
 </div>
 <p v-if="ready&&!searching&&!users.items.length">{{userQuery?'没有匹配的用户，请更换关键词或清空查找。':'暂无用户。'}}</p>
 <article v-for="u in users.items" :key="u.id" class="panel entry" :aria-labelledby="'admin-user-'+u.id">
  <div class="bar">
   <h4 :id="'admin-user-'+u.id">{{u.username}} · {{u.enabled?'启用':'停用'}}</h4>
   <span v-if="isProtected(u)" class="badge">受保护管理员</span>
   <div v-else class="actions">
    <button type="button" class="secondary" :disabled="locked" :aria-describedby="'admin-user-'+u.id" @click="toggleUser(u)">{{u.enabled?'停用':'启用'}}</button>
    <button type="button" class="secondary danger" :disabled="locked" :aria-describedby="'admin-user-'+u.id" @click="removeUser(u)">删除</button>
   </div>
  </div>
  <template v-if="!isProtected(u)">
   <form @submit.prevent="saveRoles(u)">
    <fieldset :disabled="locked">
     <legend>分配角色</legend>
     <div class="quick">
      <label>快速添加角色
       <select @change="appendRole(u,$event.target)">
        <option value="">选择要追加的角色</option>
        <option v-for="r in availableRoles" :key="r.id" :value="r.id" :disabled="u.selected.includes(r.id)">{{r.name}}（{{r.code}}）</option>
       </select>
      </label>
      <button type="button" class="secondary" :disabled="!changed(u.selected,u.roleIds)" @click="u.selected=[...u.roleIds]">撤销角色更改</button>
     </div>
 <p class="access">已保存的权限 · {{rights(u.roleIds)}}</p><p v-if="changed(u.selected,u.roleIds)" class="pending">保存后 · {{rights(u.selected)}}</p>
     <div class="choices">

      <label v-for="r in availableRoles" :key="r.id" class="choice"><input type="checkbox" :value="r.id" v-model="u.selected">{{r.name}}</label>
     </div>
     <details class="origin">
      <summary>查看权限来源（按当前勾选预览）</summary>
      <dl><template v-for="p in availablePermissions" :key="p.id">
       <dt>{{permissionNames[p.code]||p.name}}</dt><dd>{{sources(u.selected,p.id)||'未授予'}}</dd>
      </template></dl>
     </details>
    </fieldset>
    <div class="actions">
     <button type="submit" :disabled="locked" :aria-describedby="'admin-user-'+u.id+' admin-relogin'">保存角色</button>
     <span v-if="changed(u.selected,u.roleIds)" class="pending">角色尚未保存</span>
    </div>
   </form>
   <form class="fields password-form" @submit.prevent="resetPassword(u)">
    <label>重置密码<input type="password" v-model="u.password" required minlength="6" maxlength="60" :pattern="passwordPattern" :title="passwordRule" :aria-describedby="'admin-user-'+u.id+' admin-password-rule'" autocomplete="new-password" :disabled="locked"></label>
    <button type="submit" class="secondary" :disabled="locked" :aria-describedby="'admin-user-'+u.id">重置</button>
   </form>
  </template>
 </article>
 <a v-if="users.items.length" href="#admin-users">返回用户查找与分页</a>

 <div class="bar section-title">
  <h3 id="admin-new-role" tabindex="-1">新增角色</h3>
  <a href="#admin-nav">返回管理导航</a>
 </div>
 <p id="admin-role-rule">代码须为 2–50 位，以大写英文字母开头，只能使用大写英文字母、数字或下划线。</p>
 <form class="fields" aria-labelledby="admin-new-role" @submit.prevent="run(addRole,'已创建角色“'+newRole.name+'”。','admin-role-'+newRole.code)">
  <label>角色代码<input v-model.trim="newRole.code" pattern="[A-Z][A-Z0-9_]{1,49}" required maxlength="50" aria-describedby="admin-role-rule" :disabled="locked"></label>
  <label>名称<input v-model.trim="newRole.name" required maxlength="100" pattern=".*\S.*" :disabled="locked"></label>
  <button type="submit" :disabled="locked">创建角色</button>
 </form>

 <div class="bar section-title">
  <h3 id="admin-roles" tabindex="-1">角色列表</h3>
  <a href="#admin-nav">返回管理导航</a>
 </div>
 <div class="fields" role="search" aria-label="角色查找">
  <label>查找角色<input id="admin-role-search" type="search" v-model="roleQuery" placeholder="按代码或名称实时查找" maxlength="100" :disabled="busy"></label>
  <button type="button" class="secondary" :disabled="busy" @click="roleQuery='';focus('admin-role-search')">清空角色查找</button>
 </div>
 <p v-if="ready" role="status" class="results">显示 {{filteredRoles.length}} 个角色 · 共 {{roles.length}} 个</p>
 <p v-if="ready&&!filteredRoles.length">{{roles.length?'没有匹配的角色，请更换关键词或清空查找。':'暂无角色。'}}</p>
 <article v-for="r in filteredRoles" :key="r.id" class="panel entry" :aria-labelledby="'admin-role-'+r.code">
  <div class="bar">
   <h4 :id="'admin-role-'+r.code" tabindex="-1">{{r.code}}</h4>
   <span v-if="r.code==='ADMIN'" class="badge">受保护的管理员角色</span>
   <span v-else-if="['CREATOR','REVIEWER'].includes(r.code)" class="badge">内置角色</span>
   <button v-else type="button" class="secondary danger" :disabled="locked" :aria-describedby="'admin-role-'+r.code" @click="removeRole(r)">删除角色</button>
  </div>
  <template v-if="r.code!=='ADMIN'">
   <form class="fields" @submit.prevent="renameRole(r)">
    <label>角色名称<input v-model.trim="r.draftName" required maxlength="100" pattern=".*\S.*" :disabled="locked"></label>
    <button type="submit" class="secondary" :disabled="locked" :aria-describedby="'admin-role-'+r.code">保存名称</button>
   </form>
   <form @submit.prevent="savePerms(r)">
    <fieldset :disabled="locked">
     <legend>分配权限</legend>
     <div class="quick">
      <label>权限模板
       <select @change="applyPreset(r,$event.target)">
        <option value="">选择模板替换勾选项</option>
        <option v-for="preset in presets" :key="preset.name" :value="preset.name">{{preset.name}}</option>
       </select>
      </label>
      <button type="button" class="secondary" :disabled="!changed(r.selected,r.permissionIds)" @click="r.selected=[...r.permissionIds]">撤销权限更改</button>
     </div>
     <p>可继续逐项勾选。只想修改一个人时，请新建专用角色并单独分配。</p>
 <p>已选择 {{r.selected.length}} 项。修改后会影响所有使用该角色的用户。</p>
     <div class="choices">
      <label v-for="p in availablePermissions" :key="p.id" class="choice"><input type="checkbox" :value="p.id" v-model="r.selected">{{permissionNames[p.code]||p.name}}</label>
     </div>
    </fieldset>
    <div class="actions">
     <button type="submit" :disabled="locked" :aria-describedby="'admin-role-'+r.code+' admin-relogin'">保存权限</button>
     <span v-if="changed(r.selected,r.permissionIds)" class="pending">权限尚未保存</span>
    </div>
   </form>
  </template>
 </article>
 <a href="#admin-nav">返回管理导航</a>
</section>
</template>
<style scoped>
.admin{line-height:1.55}
.admin :is(h2,h3,h4,p,nav,label){margin:0}
.admin :is(h2,h3,h4){line-height:1.35}
.admin :is(h3,h4,.fields>*,fieldset,.bar>*){min-width:0}
.admin :is(a,button,input,[tabindex]){scroll-margin-block:7rem 1.5rem}
.admin :is(a,button,input):focus-visible,.admin [tabindex="-1"]:focus{outline:3px solid #ffd881;outline-offset:4px}
.admin a{display:inline-flex;align-items:center;min-height:38px;text-underline-offset:4px}
.admin button{min-height:42px;padding:10px 16px;font-size:14px}
.admin .danger:not(:disabled){color:#ffc1c7;border-color:#cf929c;background:#402835}
.admin .actions,.admin .bar{gap:10px}
.admin>p,.admin h3+p{margin-top:8px}
.admin .shortcuts{display:flex;flex-wrap:wrap;gap:6px 22px;margin:14px 0 24px;padding:8px 0;border-block:1px solid #46536b}
.feedback{position:sticky;top:8px;z-index:1}
.feedback p{background:#153b36;color:#a7f9df;padding:12px 16px;border-radius:8px;margin:12px 0}
.feedback .notice{background:#502c37;color:#ffe6e9}
.section-title{margin-top:28px;padding-top:16px;border-top:1px solid #46536b}
.fields{display:flex;flex-wrap:wrap;gap:12px;align-items:flex-end;margin-top:12px}
.fields label{flex:1 1 210px}
.fields input{min-height:44px;padding:9px 12px;font-size:16px}
.admin .results{margin:16px 0}
.admin .entry{padding:18px;margin-bottom:14px;background:#151b29;border-color:#43516a;border-radius:10px}
.entry h4{font-size:17px}
.entry .bar{padding-bottom:12px;border-bottom:1px solid #39465d}
.entry .bar:only-child{padding-bottom:0;border-bottom:0}
.badge,.pending{font-size:14px;color:#a7f9df}
.pending{color:#ffd881}
fieldset{padding:0;margin:14px 0 10px;border:0}
legend{padding:0;color:#bac8d9}
.choices{display:flex;flex-wrap:wrap;gap:4px 22px;margin-top:4px}
.choice{display:flex;align-items:center;gap:10px;min-height:38px;color:#e8edf9;cursor:pointer}
.choice input{flex:none;width:18px;height:18px;margin:0;accent-color:#7aefc0}
.password-form{border-top:1px solid #39465d;padding-top:12px}
@media(max-width:600px){
 .admin.panel,.admin .entry{padding:14px}
 .fields label{flex-basis:100%}
 .fields button,.actions button{flex:1 1 auto}
 .admin .actions{width:100%}
 .admin .shortcuts{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:6px 12px}
 .admin button{min-height:44px;padding:10px 12px}
 .choices{gap:4px 16px}
 .choice{min-height:44px}
}
@media(max-height:480px){.feedback{position:static}}
.quick{display:flex;align-items:flex-end;gap:10px;flex-wrap:wrap;margin:10px 0 14px}
.quick label{min-width:0;flex:1 1 235px;max-width:420px}
.quick select{display:block;width:100%;min-width:0;min-height:44px;margin-top:4px;padding:8px 10px;background:#101a29;color:#eef6ff;border:1px solid #718399;border-radius:8px;font-size:16px}
.origin{margin-top:8px;color:#b7c9df;overflow-wrap:anywhere}
.origin summary{cursor:pointer;color:#93efd0;padding:8px 0}
.origin dl{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:6px 0}
.origin dd{margin:0;color:#edf6ff}
.quick select:focus-visible,.origin summary:focus-visible{outline:3px solid #ffd881;outline-offset:3px}
</style>
