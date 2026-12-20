<script setup>
import {ref,onMounted} from 'vue';
const props=defineProps({api:{type:Function,required:true},username:{type:String,required:true}});
const users=ref([]),roles=ref([]),permissions=ref([]),busy=ref(false),error=ref(''),message=ref('');
const newUser=ref({username:'',password:''}),newRole=ref({code:'',name:''}),passwords=ref({});
const json=(method,body)=>({method,headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
async function refresh(){const [u,r,p]=await Promise.all([props.api('/admin/users'),props.api('/admin/roles'),props.api('/admin/permissions')]);users.value=u;roles.value=r;permissions.value=p}
async function run(fn){if(busy.value)return;busy.value=true;error.value='';message.value='';try{await fn();await refresh();message.value='已保存'}catch(e){error.value=e.message}finally{busy.value=false}}
const permissionNames={PROJECT_WRITE:'新增和修改项目及动画',PROJECT_DELETE:'删除项目及草稿动画'};
const isProtected=u=>u.username===props.username||roles.value.some(r=>r.code==='ADMIN'&&u.roleIds.includes(r.id));
async function createUser(){await props.api('/admin/users',json('POST',newUser.value));newUser.value={username:'',password:''}}
async function addRole(){await props.api('/admin/roles',json('POST',newRole.value));newRole.value={code:'',name:''}}
async function saveRoles(u){await props.api('/admin/users/'+u.id+'/roles',json('PUT',{ids:u.roleIds}))}
async function savePerms(r){await props.api('/admin/roles/'+r.id+'/permissions',json('PUT',{ids:r.permissionIds}))}
async function resetPassword(u){await props.api('/admin/users/'+u.id+'/password',json('PUT',{password:passwords.value[u.id]}));delete passwords.value[u.id]}
async function removeUser(u){if(confirm('确认删除用户 '+u.username+'？有业务记录的用户不能删除。'))await props.api('/admin/users/'+u.id,{method:'DELETE'})}
async function removeRole(r){if(confirm('确认删除角色 '+r.name+'？'))await props.api('/admin/roles/'+r.id,{method:'DELETE'})}
onMounted(()=>run(refresh));
</script>
<template>
<section class="panel"><h2>权限管理</h2><p>管理员 · 角色和权限配置在用户重新登录后生效。</p><p role="alert" v-if="error" class="notice">{{error}}</p><p role="status" v-if="message">{{message}}</p>
<h3>新增用户</h3><form @submit.prevent="run(createUser)"><label>用户名<input v-model.trim="newUser.username" required minlength="3" maxlength="50" autocomplete="off"></label><label>初始密码<input v-model="newUser.password" type="password" required minlength="6" maxlength="60" autocomplete="new-password"></label><button :disabled="busy">创建</button></form>
<h3>用户列表</h3><article v-for="u in users" :key="u.id" class="panel"><h4>{{u.username}} · {{u.enabled?'启用':'停用'}}</h4><p v-if="isProtected(u)">受保护管理员</p>
<template v-else><label v-for="r in roles.filter(r=>r.code!=='ADMIN')" :key="r.id" class="choice"><input type="checkbox" :value="r.id" v-model="u.roleIds">{{r.name}}</label><div class="actions"><button :disabled="busy" @click="run(()=>saveRoles(u))">保存角色</button><button class="secondary" :disabled="busy" @click="run(()=>props.api('/admin/users/'+u.id+'/enabled',json('PUT',{enabled:!u.enabled})))">{{u.enabled?'停用':'启用'}}</button><button class="secondary" :disabled="busy" @click="run(()=>removeUser(u))">删除</button></div>
<form class="password-form" @submit.prevent="run(()=>resetPassword(u))"><label>重置密码<input type="password" v-model="passwords[u.id]" required minlength="6" maxlength="60" autocomplete="new-password"></label><button :disabled="busy">重置</button></form></template></article>
<h3>新增角色</h3><form @submit.prevent="run(addRole)"><label>角色代码<input v-model.trim="newRole.code" pattern="[A-Z][A-Z0-9_]{1,49}" required></label><label>名称<input v-model.trim="newRole.name" required maxlength="100"></label><button :disabled="busy">创建角色</button></form>
<h3>角色列表</h3><article v-for="r in roles" :key="r.id" class="panel"><h4>{{r.code}}</h4><p v-if="r.code==='ADMIN'">受保护的管理员角色</p><template v-else><label>角色名称<input v-model.trim="r.name" required maxlength="100"></label><button :disabled="busy" @click="run(()=>props.api('/admin/roles/'+r.id,json('PUT',{name:r.name})))">保存名称</button><label v-for="p in permissions.filter(p=>p.code!=='RBAC_ADMIN')" :key="p.id" class="choice"><input type="checkbox" :value="p.id" v-model="r.permissionIds">{{permissionNames[p.code]||p.name}}</label><div class="actions"><button :disabled="busy" @click="run(()=>savePerms(r))">保存权限</button><button v-if="!['CREATOR','REVIEWER'].includes(r.code)" class="secondary" :disabled="busy" @click="run(()=>removeRole(r))">删除角色</button></div></template></article></section>
</template>
<style scoped>
.choice{display:flex;align-items:center;gap:10px;margin:12px 0}.choice input{width:auto;margin:0}.password-form{margin-top:16px}h3{margin:24px 0 12px}h4{margin-top:0}
</style>
