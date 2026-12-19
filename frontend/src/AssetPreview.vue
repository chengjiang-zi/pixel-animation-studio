<script setup>
import {ref,onMounted,onBeforeUnmount,watch,computed} from 'vue'
import GenerationPanel from './GenerationPanel.vue'
const emit=defineEmits(["saved"])
const props=defineProps({api:Function,route:String,editable:Boolean})
const meta=ref(null),file=ref(null),width=ref(16),height=ref(16),timing=ref('80,80,80,80'),error=ref(''),index=ref(0),playing=ref(true),version=ref(0)
let timer=null,epoch=0
const sheet=computed(()=>'/api'+props.route+'/asset.png?v='+version.value)
function tick(){clearTimeout(timer);if(meta.value&&playing.value)timer=setTimeout(()=>{index.value=(index.value+1)%meta.value.durations.length;tick()},meta.value.durations[index.value])}
async function load(){const current=++epoch;clearTimeout(timer);index.value=0;try{const value=await props.api(props.route+'/asset');if(current!==epoch)return;meta.value=value;version.value++;width.value=value.width;height.value=value.height;timing.value=value.durations.join(',');tick()}catch(e){if(current===epoch)meta.value=null}}
async function upload(){error.value='';try{const data=new FormData();data.append('file',file.value);data.append('width',width.value);data.append('height',height.value);data.append('durations',timing.value);await props.api(props.route+'/asset',{method:'POST',body:data});await load();emit('saved')}catch(e){error.value=e.message}}
const box=computed(()=>{if(!meta.value)return{};const m=meta.value,scale=Math.max(1,Math.min(4,Math.floor(180/Math.max(m.width,m.height))));return{width:m.width*scale+'px',height:m.height*scale+'px',backgroundImage:'url("'+sheet.value+'")',backgroundSize:' '+(m.columns*m.width*scale)+'px auto',backgroundPosition:(-(index.value%m.columns)*m.width*scale)+'px '+(-Math.floor(index.value/m.columns)*m.height*scale)+'px'}})
onMounted(load);watch(()=>props.route,load);watch(playing,tick);onBeforeUnmount(()=>{epoch++;clearTimeout(timer)})
</script>
<template>
<div class="asset-preview">
<div v-if="meta"><div class="checker"><div class="pixel-preview" :style="box"></div></div><p>第 {{index+1}} / {{meta.durations.length}} 帧 · {{meta.durations[index]}}ms</p><p>透明 {{meta.transparent}} · 半透明 {{meta.partial}} · 不透明 {{meta.opaque}}</p><button class="secondary" @click="playing=!playing">{{playing?'暂停':'播放'}}</button> <a :href="sheet" download="sprite-sheet.png">下载此版本 PNG</a> <a v-if="route.startsWith('/projects/')" :href="'/api'+route+'/export'" download>导出帧 ZIP</a> <a v-if="route.startsWith('/projects/')" :href="'/api'+route+'/export/godot'" download>导出 Godot</a></div>
<p v-else>尚未上传实际动画素材。</p>
<form v-if="editable" @submit.prevent="upload"><label>PNG 精灵表<input type="file" accept="image/png" required @change="file=$event.target.files[0]"></label><label>单帧宽度<input v-model.number="width" type="number" min="1" required></label><label>单帧高度<input v-model.number="height" type="number" min="1" required></label><label>帧时长（毫秒，逗号分隔）<input v-model="timing" required></label><button>保存精灵表</button><p v-if="error" role="alert">{{error}}</p></form>
<GenerationPanel v-if="meta && route.startsWith('/projects/')" :api="api" :route="route" :editable="editable" @applied="load"/>
</div>
</template>
<style scoped>
.asset-preview{margin:12px 0}.checker{display:inline-block;max-width:100%;overflow:auto;background:repeating-conic-gradient(#535967 0% 25%,#303747 0% 50%) 0/16px 16px}.pixel-preview{image-rendering:pixelated;background-repeat:no-repeat;max-width:none}a{color:#7aefc0}
</style>
