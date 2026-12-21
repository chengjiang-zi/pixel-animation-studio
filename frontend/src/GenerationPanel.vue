<script setup>
import {ref,onMounted,watch} from 'vue'
const props=defineProps({api:Function,route:String,editable:Boolean})
const emit=defineEmits(['applied'])
const jobs=ref([]),step=ref(16),error=ref(''),busy=ref(false)
const statusText={QUEUED:'待执行',RUNNING:'处理中',SUCCEEDED:'已完成',FAILED:'失败',CANCELLED:'已取消'}
async function refresh(){jobs.value=await props.api(props.route+'/jobs')}
async function action(fn){if(busy.value)return;busy.value=true;error.value='';try{await fn();await refresh()}catch(e){error.value=e.message}finally{busy.value=false}}
function create(){return action(()=>props.api(props.route+'/jobs',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({step:step.value})}))}
function run(j){return action(()=>props.api(props.route+'/jobs/'+j.id+'/run',{method:'POST'}))}
function cancel(j){return action(()=>props.api(props.route+'/jobs/'+j.id+'/cancel',{method:'POST'}))}
function retry(j){return action(()=>props.api(props.route+'/jobs/'+j.id+'/retry',{method:'POST'}))}
function apply(j){if(!confirm('将结果应用到当前草稿？原始输入仍保留在任务中。'))return;return action(async()=>{await props.api(props.route+'/jobs/'+j.id+'/apply',{method:'POST'});emit('applied')})}
function url(j,kind){return '/api'+props.route+'/jobs/'+j.id+'/'+kind+'.png'}
onMounted(()=>action(refresh));watch(()=>props.route,()=>action(refresh))
</script>
<template>
<section class="jobs">
<h3>像素处理任务</h3><p>统一 RGB 色阶，保留透明通道和帧时长。结果先独立保存，不自动覆盖原图。</p>
<p class="hint" v-if="editable">步长越大，颜色越少。创建任务后点击「执行」，对比前后效果，满意再应用到草稿。</p>
<form v-if="editable" @submit.prevent="create"><label>颜色量化步长<input type="number" min="2" max="64" v-model.number="step" required></label><button :disabled="busy">创建任务</button></form>
<button class="secondary" :disabled="busy" @click="action(refresh)">刷新任务</button><p v-if="!busy&&!jobs.length&&!error">暂无任务。原始图片可以直接提交审核。</p>
<p v-if="error" role="alert">{{error}}</p>
<article v-for="j in jobs" :key="j.id"><h4>#{{j.id}} · <span class="state" :data-status="j.status">{{statusText[j.status]||j.status}}</span> · 步长 {{j.parameters}}</h4>
<p v-if="j.errorSummary">{{j.errorSummary}}</p>
<div v-if="j.status==='QUEUED' && editable" class="actions"><button :disabled="busy" @click="run(j)">执行</button><button :disabled="busy" class="secondary" @click="cancel(j)">取消任务</button></div>
<button v-if="j.status==='FAILED' && editable" :disabled="busy" class="secondary" @click="retry(j)">重新排队</button>
<div v-if="j.status==='SUCCEEDED'" class="comparison"><figure><img :src="url(j,'source')" alt="任务原始精灵表"><figcaption>原始输入</figcaption></figure><figure><img :src="url(j,'result')" alt="处理结果精灵表"><figcaption>处理结果</figcaption></figure></div>
<div v-if="j.status==='SUCCEEDED'"><a :href="url(j,'result')" download>下载结果</a> <button v-if="editable" :disabled="busy" @click="apply(j)">应用到草稿</button></div>
</article></section>
</template>
<style scoped>
.jobs{border-top:1px solid #45516b;padding-top:16px;margin-top:16px}.comparison{display:grid;grid-template-columns:1fr 1fr;gap:8px}figure{margin:0;min-width:0}img{width:100%;image-rendering:pixelated;background:repeating-conic-gradient(#535967 0% 25%,#303747 0% 50%) 0/16px 16px}a{color:#7aefc0}article{border-top:1px solid #45516b;margin:12px 0;padding-top:8px}
</style>
