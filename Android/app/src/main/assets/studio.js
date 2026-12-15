'use strict';
let saving=false,ids=new Set(),bases=[],messages=[],pending=null,previousBase='';
const levels={'':'默认强度',minimal:'极低 · Minimal',low:'低 · Low',medium:'中 · Medium',high:'高 · High',xhigh:'极高 · XHigh',none:'关闭 · None',auto:'自动 · Auto',max:'最大 · Max'};
const modes={'':'跟随客户端',web:'可联网',plain:'不搜索'};
const suffix=v=>v?'-'+v:'';
function ais(){
 show('ais','AI Studio 直连');
 note('调用 Google Gemini API，模型名以 ais- 开头。密钥存放在应用私有目录，调用和搜索可能计费。');
 const token=add('input','');token.type='password';token.autocomplete='off';token.placeholder=state.ais?'留空沿用已保存的密钥':'粘贴 Google AI Studio API Key';
 const manual=add('textarea','');manual.rows=2;manual.placeholder='可选，手动填写模型 ID，用逗号分隔';
 const tip=note('模型留空会向 Google 获取文本模型列表。手动填写时直接保存，首次调用时验证。网关运行中会重启。');tip.id='aisTip';
 const save=btn(saving?'正在读取…':'保存并加载模型',()=>{
  if(!token.value.trim()&&!state.ais){tip.textContent='请先输入 API Key。';return}
  saving=save.disabled=true;save.textContent='正在读取…';send('aisSave',token.value.trim(),manual.value.trim());
 },'primary');save.id='aisSave';save.disabled=saving;
 btn('在 Google AI Studio 获取密钥',()=>send('aisKey'));
 if(state.ais&&!saving)btn('移除 AI Studio 密钥',()=>confirmAction('移除密钥','移除本机保存的 AI Studio 配置，并重启运行中的网关。',()=>send('remove','ais')),'secondary danger');
}
function options(el,choices,selected=el.value){
 el.replaceChildren();
 for(const [id,label] of choices)el.add(new Option(label,id));
 if(choices.some(([id])=>id===selected))el.value=selected;
 el.disabled=choices.length<2;
}
function splitModel(name){
 let base=name,level='',net='';
 const end=base.split('-').pop();
 if((end==='web'||end==='plain')&&ids.has(base.slice(0,-end.length-1))){
  net=end;base=base.slice(0,-end.length-1);
 }
 const tail=base.split('-').pop();
 if(Object.hasOwn(levels,tail)&&ids.has(base.slice(0,-tail.length-1))){
  level=tail;base=base.slice(0,-tail.length-1);
 }
 return {base,level,net};
}
function visibleModels(){
 const q=$('#query').value.toLowerCase().trim(),level=$('#level').value;
 const tail=suffix(level)+suffix(mode==='all'?'':mode);
 return bases.map(m=>m+tail).filter(id=>ids.has(id)&&id.toLowerCase().includes(q));
}
function syncStudio(){
 const next=failed||state.phase!=='on'?[]:cat.models.filter(id=>state.ais||!id.startsWith('ais-')).sort();
 if(next.length===ids.size&&next.every(x=>ids.has(x))&&$('#level').length)return;
 ids=new Set(next);bases=next.filter(id=>splitModel(id).base===id);
 options($('#level'),Object.entries(levels).filter(([v])=>!v||bases.some(b=>ids.has(b+suffix(v)))));
 $('#level').hidden=$('#level').disabled;
 const selected=$('#pick').value;
 options($('#pick'),bases.length?bases.map(id=>[id,id]):[['','暂无可用模型']],selected);
 updateEffort();updateRoute();
}
function updateEffort(){
 const b=$('#pick').value;
 if(previousBase!==b){clearChat();previousBase=b}
 options($('#effort'),Object.entries(levels).filter(([v])=>!v||ids.has(b+suffix(v))));
 $('#effort').parentElement.hidden=$('#effort').disabled;
}
function route(){return $('#pick').value+suffix($('#effort').value)+suffix($('#search').value)}
function updateRoute(){
 const b=$('#pick').value+suffix($('#effort').value);
 options($('#search'),Object.entries(modes).filter(([v])=>!v||ids.has(b+suffix(v))));
 const id=route(),ok=ids.has(id);
 $('#resolved').hidden=!ok;$('#route').textContent=id;
 $('#connect').hidden=ok;
 $('#studioHint').textContent=!ok?(state.phase==='on'?'请先连接账号或配置 API Key。':'请先在首页启动网关。'):
  (id.startsWith('ais-')?'AI Studio · API Key 直连':/^(pg-|gemini-|gemma-|4[nhc])/.test(id)?'PG · Google 账号':'本机网关')+
  ($('#search').value==='web'?' · 允许模型调用搜索工具':$('#search').value==='plain'?' · 禁用内置搜索':' · 使用默认搜索设置');
 $('#run').disabled=!pending&&!ok;$('#payload').disabled=!ok;
}
function openStudio(id){
 const {base,level,net}=splitModel(id);
 $('#pick').value=base;updateEffort();$('#effort').value=level;updateRoute();$('#search').value=net;updateRoute();tab('studio');
}
$('#query').oninput=renderCatalog;$('#level').onchange=renderCatalog;
$('#pick').onchange=()=>{updateEffort();updateRoute()};
$('#effort').onchange=$('#search').onchange=updateRoute;
const params=['temperature','top_p','top_k','max_tokens'];
$('#resetParams').onclick=()=>{for(const id of params)$('#'+id).value='';$('#jsonMode').checked=false};
function clearChat(){
 if(pending)send('trialCancel');
 pending=null;messages=[];$('#chat').replaceChildren();$('#trialStatus').textContent='';$('#run').textContent='发送';
}
$('#clear').onclick=()=>{clearChat();$('#prompt').value='';updateRoute()};
function request(){
 const body={model:route(),messages:[]};
 const system=$('#system').value.trim(),input=$('#prompt').value.trim();
 if(system)body.messages.push({role:'system',content:system});
 body.messages.push(...messages);
 if(input)body.messages.push({role:'user',content:input});
 for(const name of params){
  const el=$('#'+name);
  if(!el.checkValidity()){el.closest('details').open=true;el.reportValidity();return}
  if(el.value!=='')body[name]=Number(el.value);
 }
 if($('#jsonMode').checked)body.response_format={type:'json_object'};
 return body;
}
$('#payload').onclick=()=>{
 const body=request();
 if(body)confirmAction('复制请求','请求包含提示词和本轮对话，不含 API Key。',()=>send('copy',JSON.stringify(body,null,2)));
};
$('#run').onclick=()=>{
 if(pending){send('trialCancel');pending=null;$('#trialStatus').textContent='已停止等待，上游可能已计费。';$('#run').textContent='发送';return}
 const input=$('#prompt').value.trim();
 if(!input){$('#prompt').focus();return}
 const body=request();if(!body)return;
 pending={input,model:body.model,start:Date.now()};
 $('#trialStatus').textContent='等待 '+body.model+' 回复…';$('#run').textContent='停止';
 send('trial','',JSON.stringify(body));
};
function finishTrial(d){
 if(!pending)return;
 const {input,model,start}=pending;pending=null;$('#run').textContent='发送';
 if(!d.text){$('#trialStatus').textContent=d.error||'请求未完成，请检查连接、超时或对话长度。';return}
 for(const [role,content] of [['user',input],['assistant',d.text]]){
  messages.push({role,content});
  const line=document.createElement('div');line.className=role;
  const tag=document.createElement('small');tag.textContent=role==='user'?'你':model;
  line.append(tag,document.createTextNode(content));$('#chat').append(line);
 }
 if($('#prompt').value.trim()===input)$('#prompt').value='';
 $('#trialStatus').textContent=((Date.now()-start)/1000).toFixed(1)+' 秒'+(d.tokens?' · '+d.tokens+' tokens':'')+(d.limited?' · 已达输出上限':'');
 if(page==='studio')$('#chat').lastChild.scrollIntoView({block:'start'});
}
renderCatalog();
