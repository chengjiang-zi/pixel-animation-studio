<script setup>
import {ref,onMounted} from 'vue';
const props=defineProps({api:{type:Function,required:true}});
const action=ref(''),busy=ref(false),error=ref('');
const result=ref({items:[],actions:[],page:0,size:12,total:0});
const message=ref('')
const labels={SUBMIT:'提审',APPROVE:'审核通过',REJECT:'审核驳回'};
async function load(page){
 if(busy.value)return;
 busy.value=true;error.value='';
 try{
  const query=new URLSearchParams({action:action.value,page,size:result.value.size});
  result.value=await props.api('/admin/audit?'+query);
  message.value='更新于 '+new Date().toLocaleTimeString('zh-CN');
 }catch(e){error.value=e.message}
 finally{busy.value=false}
}
onMounted(()=>load(0));
</script>
<template>
<section class="panel" :aria-busy="busy">
 <h2 id="audit-log" tabindex="-1">提审与审核日志</h2>
 <p>{{message}}　按时间从新到旧排列，动画编号可用于核对操作记录。</p><div class="actions">
  <label>事件类型<select v-model="action" :disabled="busy" @change="load(0)">
   <option value="">全部事件</option>
   <option v-for="code in result.actions" :key="code" :value="code">{{labels[code]||code}}</option>
  </select></label>
  <button type="button" class="secondary" :disabled="busy" @click="load(0)">刷新</button>
 </div>
 <p v-if="error" role="alert" class="notice">{{error}}</p>
 <p v-else-if="busy" role="status">正在加载日志…</p>
 <template v-else>
  <div v-if="result.items.length" class="audit-table">
   <table><thead><tr><th>时间</th><th>操作人</th><th>事件</th><th>动画 ID</th></tr></thead>
    <tbody><tr v-for="item in result.items" :key="item.id">
     <td><time :datetime="item.createdAt">{{new Date(item.createdAt).toLocaleString('zh-CN')}}</time></td>
     <td>{{item.actor}}</td><td><span class="state" :data-status="({APPROVE:'APPROVED',REJECT:'REJECTED',SUBMIT:'IN_REVIEW'})[item.action]">{{labels[item.action]||item.action}}</span></td><td>{{item.animationId}}</td>
    </tr></tbody>
   </table>
  </div>
  <p v-else>暂无匹配的审计记录。</p>
  <div class="actions">
   <button type="button" class="secondary" :disabled="!result.page" @click="load(result.page-1)">上一页</button>
   <span>第 {{result.page+1}} 页 · 共 {{result.total}} 条</span>
   <button type="button" class="secondary" :disabled="(result.page+1)*result.size>=result.total" @click="load(result.page+1)">下一页</button>
  </div>
 </template>
</section>
</template>
<style scoped>
.audit-table{overflow-x:auto;margin:16px 0}table{width:100%;border-collapse:collapse;text-align:left}th,td{padding:10px;white-space:nowrap;border-bottom:1px solid #8884}
</style>
