<script setup>
import {ref,onMounted,onBeforeUnmount,watch,computed} from 'vue'
import GenerationPanel from './GenerationPanel.vue'
const emit=defineEmits(["saved"])
const props=defineProps({api:Function,route:String,editable:Boolean})
const meta=ref(null),file=ref(null),width=ref(16),height=ref(16),timing=ref('80,160,100,60'),error=ref(''),index=ref(0),playing=ref(!window.matchMedia('(prefers-reduced-motion: reduce)').matches),version=ref(0)
let timer=null,epoch=0
const sheet=computed(()=>'/api'+props.route+'/asset.png?v='+version.value)
function tick(){clearTimeout(timer);if(meta.value&&playing.value)timer=setTimeout(()=>{index.value=(index.value+1)%meta.value.durations.length;tick()},meta.value.durations[index.value])}
async function load(){const current=++epoch;clearTimeout(timer);index.value=0;try{const value=await props.api(props.route+'/asset');if(current!==epoch)return;meta.value=value;version.value++;width.value=value.width;height.value=value.height;timing.value=value.durations.join(',');tick()}catch(e){if(current===epoch)meta.value=null}}
const saving=ref(false)
const entries=computed(()=>timing.value.replaceAll('，',',').split(',').map(v=>v.trim()))
const timingOk=computed(()=>entries.value.length<=256 && entries.value.every(v=>/^[0-9]+$/.test(v) && +v>=1 && +v<=60000))
const total=computed(()=>meta.value?.durations.reduce((a,b)=>a+b,0)||0)
function seek(n){
  clearTimeout(timer)
  playing.value=false
  index.value=(n+meta.value.durations.length)%meta.value.durations.length
}
async function upload(){
 if(saving.value)return
 error.value=''
 if(!timingOk.value){error.value='请填写 1 至 256 帧，每帧为 1 至 60000 毫秒的整数。';return}
 if(!file.value || file.value.size>8*1024*1024){error.value='请选择不超过 8 MB 的 PNG。';return}
 saving.value=true
 try{
   const data=new FormData()
   data.append('file',file.value)
   data.append('width',width.value)
   data.append('height',height.value)
   data.append('durations',entries.value.join(','))
   await props.api(props.route+'/asset',{method:'POST',body:data})
   await load()
   emit('saved')
 }catch(e){error.value=e.message}
 finally{saving.value=false}
}
const analysis=ref(null),advice=ref(''),thinking=ref(false),warning=ref('')
let generation=0
watch(meta,()=>{generation++;analysis.value=null;advice.value='';warning.value='';thinking.value=false})
async function analyze(useAI){
 const current=++generation
 thinking.value=true;warning.value='';advice.value=''
 try{
  const value=await props.api(props.route+'/timing'+(useAI?'/advice':''),useAI?{method:'POST'}:{})
  if(generation!==current)return
  if(!useAI)analysis.value=value
  else if(value.sourceMs.join(',')===meta.value.durations.join(','))advice.value=value.text
  else warning.value='时长已变化，请刷新后重新分析。'
 }catch{if(generation===current)warning.value='分析未完成，请检查素材或本地模型状态。'}
 finally{if(generation===current)thinking.value=false}
}
const box=computed(()=>{if(!meta.value)return{};const m=meta.value,scale=Math.max(1,Math.min(4,Math.floor(180/Math.max(m.width,m.height))));return{width:m.width*scale+'px',height:m.height*scale+'px',backgroundImage:'url("'+sheet.value+'")',backgroundSize:' '+(m.columns*m.width*scale)+'px auto',backgroundPosition:(-(index.value%m.columns)*m.width*scale)+'px '+(-Math.floor(index.value/m.columns)*m.height*scale)+'px'}})
onMounted(load);watch(()=>props.route,load);watch(playing,tick);onBeforeUnmount(()=>{epoch++;clearTimeout(timer)})
</script>
<template>
<div class="asset-preview">
<div v-if="meta" class="viewer">
<div class="stage">
<div class="checker"><div class="pixel-preview" role="img" :aria-label="playing ? '像素动画播放中，可暂停' : '动画已暂停，第'+(index+1)+'帧，共'+meta.durations.length+'帧'" :style="box"></div></div>
<div><p class="eyebrow">帧 {{index+1}} / {{meta.durations.length}}</p>
<strong>{{meta.durations[index]}} ms</strong>
<p>总长 {{total}} ms，单帧 {{meta.width}} × {{meta.height}}</p></div>
</div>
<label class="seek">定位帧
<input type="range" min="1" :max="meta.durations.length" :value="index+1" @input="seek(+$event.target.value-1)" :aria-valuetext="'第 '+(index+1)+' 帧，'+meta.durations[index]+' 毫秒'"></label>
<div class="actions controls">
<button class="secondary" @click="seek(index-1)">上一帧</button>
<button @click="playing=!playing">{{playing?'暂停':'播放'}}</button>
<button class="secondary" @click="seek(index+1)">下一帧</button>
</div>
<p>透明 {{meta.transparent}} · 半透明 {{meta.partial}} · 不透明 {{meta.opaque}}</p>
<div class="actions"><a :href="sheet" download="sprite-sheet.png">下载此版本 PNG</a> <a v-if="route.startsWith('/projects/')" :href="'/api'+route+'/export'" download>导出帧 ZIP</a> <a v-if="route.startsWith('/projects/')" :href="'/api'+route+'/export/godot'" download>导出 Godot</a></div></div>
<p v-else>尚未上传实际动画素材。</p>
<form v-if="editable" @submit.prevent="upload">
<p class="sample"><a href="/assets/four.png" download="four.png">下载四帧样图</a>　单帧 16 × 16。<br><a href="/assets/flying-cat.png" download="flying-cat.png">下载飞行猫样图</a>　单帧 24 × 24。</p><label>PNG 精灵表<input type="file" accept="image/png" required @change="file=$event.target.files[0]"></label><label>单帧宽度<input v-model.number="width" type="number" min="1" required></label><label>单帧高度<input v-model.number="height" type="number" min="1" required></label><label>帧时长（毫秒，逗号分隔）<input v-model="timing" required></label><p v-if="timingOk" role="status">拟保存 {{entries.length}} 帧，共 {{entries.reduce((sum,v)=>sum+Number(v),0)}} ms</p>
<button :disabled="saving">{{saving?'正在保存…':'保存精灵表'}}</button><p v-if="error" role="alert">{{error}}</p></form>
<section v-if="meta && route.startsWith('/projects/')" class="timing">
<button class="secondary" :disabled="thinking" @click="analyze(false)">分析帧节奏</button>
<div role="status">
<p v-if="analysis">{{analysis.frames}} 帧，共 {{analysis.totalMs}} ms，平均 {{analysis.averageFps}} FPS。最短 {{analysis.shortestMs}} ms，最长 {{analysis.longestMs}} ms（第 {{analysis.firstLongestFrame}} 帧）。</p>
<p v-if="analysis&&!analysis.modelConfigured">本地模型未配置。以上为时长统计。</p>
<p v-if="thinking">正在分析…</p><p v-if="warning">{{warning}}</p>
<p v-if="advice">模型建议（仅供参考，不改草稿）：{{advice}}</p></div>
<template v-if="analysis?.modelConfigured && editable"><p>仅发送已保存的逐帧时长给本机模型。</p>
<button :disabled="thinking" @click="analyze(true)">获取 AI 节奏建议</button></template></section>
<GenerationPanel v-if="meta && route.startsWith('/projects/')" :api="api" :route="route" :editable="editable" @applied="load"/>
</div>
</template>
<style scoped>
.viewer{background:#111728;padding:18px;border-radius:12px;margin-bottom:20px}
.stage{display:flex;align-items:center;gap:22px;flex-wrap:wrap}
.stage strong{font-size:32px;font-variant-numeric:tabular-nums}
.stage .checker{padding:12px;border:1px solid #65708c;border-radius:6px}
.seek{margin-top:12px}.seek input{padding:0;accent-color:#7aefc0}
.controls{margin-bottom:14px;gap:8px}.controls button{padding:9px 14px}
.sample{font-size:14px;line-height:1.7}

.timing{margin-top:14px}.timing p{margin:10px 0}
.asset-preview{margin:12px 0}.checker{display:inline-block;max-width:100%;overflow:auto;background:repeating-conic-gradient(#535967 0% 25%,#303747 0% 50%) 0/16px 16px}.pixel-preview{image-rendering:pixelated;background-repeat:no-repeat;max-width:none}a{color:#7aefc0}
</style>
