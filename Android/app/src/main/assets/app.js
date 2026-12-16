'use strict';
const $=s=>document.querySelector(s), all=s=>Array.from(document.querySelectorAll(s));
const icons={
 chat:'M5 4h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H9l-5 3v-3a2 2 0 0 1-1-2V6a2 2 0 0 1 2-2Z M8 9h8M8 13h5',
 gemini:"M12 1Q13 11 23 12Q13 13 12 23Q11 13 1 12Q11 11 12 1Z",
 shield:'M12 2 3.8 5.5V11q0 7 8.2 11 8.2-4 8.2-11V5.5Z M8.6 11.8l2.3 2.4 4.7-5',
 power:'M12 2v10 M6.4 5.5a9 9 0 1 0 11.2 0',
 right:'m9 5 7 7-7 7',close:'M5 5l14 14M19 5 5 19',
 home:'M3 11 12 3l9 8v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1Z M9 16h6',
 models:'M12 2 2 7l10 5 10-5Z M2 12l10 5 10-5M2 17l10 5 10-5',
 settings:'M3 6h10m5 0h3M3 12h3m5 0h10M3 18h10m5 0h3 M18 6a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0M11 12a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0M18 18a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0',
 help:'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M9 9a3 3 0 1 1 4.4 2.7Q12 12.4 12 14m0 3v.1',
 copy:'M9 8h10q2 0 2 2v10q0 2-2 2H9q-2 0-2-2V10q0-2 2-2ZM16 5V4q0-2-2-2H5Q3 2 3 4v11q0 2 1 2',
 refresh:'M20 4v6h-6m6-1A8.5 8.5 0 1 0 20 16',
 key:'M14 13a6 6 0 1 0-3-3L2 19v3h4v-3h3Z M17 7h.1',
 battery:'M3 6h15v12H3Z M21 10v4 M12 8l-4 5h4l-2 3',
 bubble:'M4 3h16v18H4Z M10 9h7v6h-7Z',
 bell:'M18 10Q18 4 12 4T6 10Q6 15 3 17h18Q18 15 18 10ZM10 20q2 3 4 0M12 2v2',
 kimi:'M5 4v16M6 14 16 4M10 10l8 10M18 3l2 2',
 gpt:Array.from({length:6},(_,i)=>'<path transform="rotate('+60*i+' 12 12)" d="M12 8.4 15.1 10.2v6.1a4 4 0 0 1-7.6 1.9"/>').join('')
};
function icon(k){return '<svg viewBox="0 0 24 24" stroke="currentColor" stroke-width="'+(k==='gpt'?1.4:k==='kimi'?2.9:1.7)+'" stroke-linecap="round" stroke-linejoin="round" fill="none">'+(k==='gpt'?icons[k]:'<path d="'+icons[k]+'"/>')+'</svg>'}
all('[data-i]').forEach(e=>e.innerHTML=icon(e.dataset.i));
function art(){
 const canvas=$('#waves'),w=canvas.width=canvas.clientWidth*2,h=canvas.height=canvas.clientHeight*2;
 if(!w)return;
 const c=canvas.getContext('2d');
 for(let j=0;j<46;j++){
  c.beginPath();
  for(let x=0;x<=w;x+=3){
   let u=x/w,t=j/45,d=Math.abs(u-.5);
   let y=h*(.46+(.15*Math.sin(8.5*u-1.8*t+1.1)+.058*Math.sin(17*u+2*t)+.13*(t-.5))*Math.min(d*3.8,1));
   c.lineTo(x,y);
  }
  c.lineWidth=.9;c.strokeStyle='rgba(215,159,76,'+(.04+.24*Math.pow(Math.sin(Math.PI*j/45),3))+')';c.stroke();
 }
 const r=$('#ring').getContext('2d');r.setTransform(1,0,0,1,360,360);r.clearRect(-360,-360,720,720);
 function arc(rad,col,width=1,a=0,b=Math.PI*2){r.beginPath();r.arc(0,0,rad,a,b);r.lineWidth=width;r.strokeStyle=col;r.stroke()}
 r.beginPath();r.arc(0,0,277,0,Math.PI*2);r.fillStyle='#141314';r.fill();
 arc(327,'#87694155',1.5);arc(278,'#d8a96288',2);arc(247,'#c391464d',2);arc(231,'#4c3c27',1.5);
 for(let i=0;i<144;i++){
  r.rotate(Math.PI/72);r.fillStyle=i%6?'#8c724b88':'#f5cb84';
  r.fillRect(-1.5,288,3,i%6?10:21);
 }
 const gold=r.createLinearGradient(-260,-200,250,210);
 ['#715232','#f6cf8d','#896337','#ffdb96','#755a36'].forEach((v,i)=>gold.addColorStop(i/4,v));
 r.shadowColor='#ffbd4b99';r.shadowBlur=18;
 arc(259,gold,5,-1.47,1.47);arc(259,gold,5,1.67,4.61);
 for(let y of [-259,259]){r.save();r.translate(0,y);r.rotate(Math.PI/4);r.fillStyle='#f5cf89';r.fillRect(-7,-7,14,14);r.restore()}
 r.shadowBlur=0;
}
window.addEventListener('resize',art);art();
let state={phase:'off'},cat={models:[],accounts:[]},page='home',sheet='',loading=false,failed=false;
const send=(action,value='',param='')=>{if(window.Aurum)Aurum.action(action,value,param)};
function tab(id){
 page=id;all('section').forEach(s=>s.hidden=s.id!==id);
 all('nav button').forEach(b=>b.classList.toggle('selected',b.dataset.tab===id));
 $('main').scrollTop=0;if(id==='home')art();
 if(id==='models'||id==='studio')send('refresh');
}
function closeSheet(){$('#mask').hidden=true;$('#content').replaceChildren();sheet=''}
function backPage(){if(sheet){closeSheet();return true}if(page!=='home'){tab('home');return true}return false}
function add(tag,txt,cls='',click){
 const el=document.createElement(tag);el.textContent=txt;el.className=cls;if(click)el.onclick=click;
 $('#content').append(el);return el;
}
const note=t=>add('p',t),btn=(t,f,cls='secondary')=>add('button',t,cls,f);
function show(id,title){
 closeSheet();sheet=id;$('#title').textContent=title;$('#mask').hidden=false;$('article').scrollTop=0;
}
function confirmAction(t,msg,f){show('confirm',t);note(msg);btn('确认'+t,()=>{closeSheet();f()},'primary');btn('取消',closeSheet)}
const files=id=>cat.accounts.filter(a=>id==='gpt'?a.provider==='codex':a.provider.startsWith('kimi'));
function provider(id){
 const g=id==='gpt',title=g?'GPT · Codex':'Kimi';
 show(id,title);
 note(g?'使用自己的 ChatGPT 账号，在系统浏览器完成 Codex 授权。需要账号有对应模型权限。':'使用 Kimi Code 账号完成设备授权。请选择账号对应的站点。');
 if(state.phase==='on'){
  const login=p=>{
    if(loading)return;
    loading=true;show('waiting','请求授权');note('正在获取登录地址…');
    send('auth',p);
  };
  btn(g?'登录 ChatGPT':'登录 Kimi.com',()=>login(id),'primary');
  if(!g)btn('登录 Kimi.ai',()=>login('kimi-ai'));
  files(id).forEach((a,i)=>btn('移除本机授权 '+(i+1)+(a.unavailable?' · 暂不可用':''),()=>confirmAction('移除授权','将从此设备移除 '+a.name+'。',()=>send('delete',a.name))));
 }else btn('先启动网关',()=>{closeSheet();send('power')},'primary');
 btn(state[id]?'更新 API Key · '+state[id]:'使用 API Key 接入',()=>direct(id));
 if(state[id])btn('移除 API Key',()=>confirmAction('移除密钥','这会移除已保存的上游密钥。运行中的网关将重启。',()=>send('remove',id)),'secondary danger');
}
function direct(id){
 const g=id==='gpt';show('direct',g?'OpenAI API':'Moonshot API');
 note('使用 '+(g?'api.openai.com':'api.moonshot.cn')+' 的 API Key。填写账号支持的模型 ID，调用按平台计费。密钥保存在应用私有目录。');
 const model=add('input','');model.placeholder=g?'模型 ID，如 gpt-4.1-mini':'模型 ID，如 kimi-k2.5';model.value=state[id]||'';
 const token=add('input','');token.type='password';token.placeholder='上游 API Key';token.autocomplete='off';
 btn('保存配置',()=>send('save',id,JSON.stringify({model:model.value,key:token.value})),'primary');
}
let mode='all';
function renderCatalog(){
 for(const id of ['gpt','kimi']){
  const n=files(id).length,el=$('#'+id+'State');
  el.textContent=n?(n+' 个授权'+(state[id]?' · API Key':'')):state[id]?'已配置 API Key':state.phase==='on'?'添加账号':id==='gpt'?'连接 Codex':'连接 Kimi';
  el.classList.toggle('ready',!!(n||state[id]));
 }
 syncStudio();
 const list=$('#list');list.replaceChildren();
 if(!ids.size||failed){
  const p=document.createElement('p');p.textContent=state.phase!=='on'?'启动网关后，可在这里查看模型。':failed?'暂时无法获取模型，请稍后刷新。':'尚无模型。请先连接上方的账号或配置 API Key。';list.append(p);
 }else for(const model of visibleModels()){
  const b=document.createElement('button');b.className='row';b.textContent=model;
  const label=document.createElement('small');label.textContent='试聊';label.onclick=e=>{e.stopPropagation();openStudio(model)};b.append(label);
  const i=document.createElement('i');i.innerHTML=icon('copy');b.append(i);b.onclick=()=>send('copy',model);list.append(b);
 }
 if(!list.children.length){const p=document.createElement('p');p.textContent='当前账号没有匹配此模式的模型。';list.append(p)}
}
let checkingUpdate=false,changesShown=false,pendingUpdate='';
function updateNotices(){
 const toggle=$('[data-do="autoUpdates"]');
 toggle.setAttribute('aria-checked',String(state.autoUpdates));
 toggle.querySelector('.switch').classList.toggle('enabled',state.autoUpdates);
 if(!state.autoUpdates)pendingUpdate='';
 // Never replace an account, settings or chat screen with a background result.
 if(sheet||page!=='home'||document.hidden)return;
 if(state.showChanges&&!changesShown){
  changesShown=true;
  show('changes','晴天网关 v'+state.version+' 更新内容');
  if(state.version.replace(/-dev$/,'')==='1.5'){
   note('修复部分 Google 账号刷新后找不到 Gemini 4 Neon（4N）的问题。启动网关后，可在模型列表中搜索 4n。');
   note('发现新版本时会弹窗提醒。可在「设置 → 版本更新」关闭自动检查，或跳过某个版本。');
  }else btn('查看 GitHub 发布页',()=>send('releaseNotes'));
  btn('知道了',closeSheet,'primary');
  send('changesSeen');
 }else if(pendingUpdate){
  const version=pendingUpdate;
  pendingUpdate='';
  showUpdate(false,version);
 }else if(state.autoUpdates&&state.updateDue&&!checkingUpdate){
  state.updateDue=false;
  send('checkUpdate','auto');
 }
}
function checkUpdate(){
 pendingUpdate='';
 show('update','检查更新');
 note('正在从 GitHub 获取晴天网关的最新正式版…');
 if(checkingUpdate)return;
 checkingUpdate=true;
 $('#updateStatus').textContent='检查中…';
 send('checkUpdate');
}
function updateResult(failed,d){
 const manual=checkingUpdate;
 checkingUpdate=false;
 if(!manual&&(failed||!state.autoUpdates))return;
 const latest=d.latest;
 $('#updateStatus').textContent=failed?'检查失败':latest?'发现新版本 v'+latest:'已是最新版本';
 if(manual){
  if(sheet==='update')showUpdate(failed,latest);
 }else if(d.automatic&&latest&&!d.skipped){
  pendingUpdate=latest;
  updateNotices();
 }
}
function showUpdate(failed,latest){
 show('update',$('#updateStatus').textContent);
 if(failed){
  note('未能获取正式版安装包信息。请检查网络或稍后重试，也可前往 GitHub 查看。');
  btn('重新检查',checkUpdate,'primary');
 }else if(latest){
  note('当前版本 v'+state.version+'。下载完成后，请打开 APK 并按系统提示更新。');
  btn('下载 APK · v'+latest,()=>send('downloadUpdate'),'primary');
 }else note('当前版本 v'+state.version+'，暂无更新。');
 btn('查看 GitHub 发布页',()=>send('releaseNotes'));
 if(latest){
  btn('稍后再说',closeSheet);
  btn('跳过此版本',()=>{send('skipUpdate');closeSheet()});
 }
}
function receive(event,d){
 if(event==='update'||event==='updateFailed'){updateResult(event==='updateFailed',d);return}
 if(event==='reply'){finishTrial(d);return}
 if(event==='aisSaved'||event==='aisError'){
  saving=false;
  if(sheet==='ais'){
   if(event==='aisSaved')closeSheet();
   else{$('#aisSave').disabled=false;$('#aisSave').textContent='重新保存';$('#aisTip').textContent='保存失败，请检查密钥、网络和模型 ID。原有配置已保留。'}
  }
  return;
 }
 if(event==='saved'){closeSheet();return}
 if(event==='login'){
  loading=false;
  if(!d.provider){if(['login','waiting'].includes(sheet))closeSheet();return}
  show('login','等待账号授权');
  note(d.code?'请复制设备码并在官方页面确认，完成后返回应用。':'请在浏览器内完成授权，返回后自动刷新模型。');
  if(d.code)btn('复制设备码  '+d.code,()=>send('copy',d.code));
  btn('打开授权页面',()=>send('browser'),'primary');btn('取消授权',()=>{send('cancel');closeSheet()});return;
 }
 if(event==='catalog'){cat=d;failed=false;renderCatalog();return}
 if(event==='unreachable'){failed=true;renderCatalog();return}
 $('#version').textContent=d.version?'v'+d.version:'';
 $('#googleState').textContent=d.ais?(d.google==='登录 Google'?'AIS · '+d.ais+' 个模型':'PG + AIS'):d.google||'登录 Google';
 $('.badges').textContent=d.ais?'PG / AIS':'PG';
 $('#aisState').textContent=d.ais?d.ais+' 个模型':'API Key';
 const update=state.phase!==d.phase||state.gpt!==d.gpt||state.kimi!==d.kimi||state.ais!==d.ais;
 state=d;document.body.className=d.phase;
 if(d.phase!=='on'){cat={accounts:[],models:[]};failed=false;loading=false;if(['login','waiting'].includes(sheet))closeSheet()}
 if(update)renderCatalog();
 const on=d.phase==='on',boot=d.phase==='boot';
 $('#powerLabel').textContent=boot?'正在启动':on?'停止网关':'启动网关';$('#power').disabled=boot;
 $('#power').ariaLabel=$('#powerLabel').textContent;
 $('#phase').textContent=on?'网关运行中':boot?'正在启动':'网关已停止';
 $('time').textContent=[Math.floor(d.elapsed/3600),Math.floor(d.elapsed/60)%60,d.elapsed%60].map(v=>String(v).padStart(2,'0')).join(':');
 $('#key').textContent='au-••••••••••••'+d.suffix;
 $('.error').hidden=!d.error;$('.error').textContent=d.error;
 $('[data-do="bubble"] .switch').classList.toggle('enabled',d.bubble);
 updateNotices();
 $('#notice').textContent=d.notices?'已允许':'未允许';
 $('#battery').textContent=d.battery?'不受限制':'系统管理';
 $('#bubbleHint').textContent=(d.floating?'悬浮球已显示，可拖动或点击返回。':d.bubble?'网关运行时会显示悬浮球。':'开启后需允许在其他应用上层显示。')+'系统省电策略仍可能暂停网关。';
}
document.addEventListener('click',e=>{
 const filter=e.target.closest('[data-mode]');
 if(filter){mode=filter.dataset.mode;all('[data-mode]').forEach(x=>x.classList.toggle('chosen',x===filter));renderCatalog();return}
 if(e.target===$('#mask')){closeSheet();return}
 const b=e.target.closest('[data-do],[data-tab]');if(!b)return;
 if(b.dataset.tab)return tab(b.dataset.tab);
 const a=b.dataset.do;
 if(a==='close')closeSheet();
 else if(a==='info')send('copy','OpenAI Chat Completions\nhttp://127.0.0.1:8317/v1\n'+visibleModels().join('\n'));
 else if(a==='resolved'&&route())send('copy',route());
 else if(a==='ais')ais();
 else if(a==='refresh'){ $('#list').innerHTML='<p>正在刷新模型…</p>';send('refresh');if(state.phase!=='on')renderCatalog() }
 else if(a==='gpt'||a==='kimi')provider(a);
 else if(a==='google'){
  show('google','Gemini');
  note('PG 使用 GG Gateway 的 Google 账号接入。返回时会重启运行中的网关，读取账号可用模型与推理档位。');
  note('4N · Neon　 4H · Hydrogen　 4C · Carbon\n例如 4n-high-web 表示高强度推理并允许搜索。实际可用性取决于账号与地区。');
  btn('管理 Google 账号 · PG',()=>{closeSheet();send('google')},'primary');
  btn('AI Studio · API Key 直连',ais);
  btn('进入调试台',()=>{closeSheet();tab('studio')});
 }
 else if(a==='url')send('copy','http://127.0.0.1:8317/v1');
 else if(a==='help'){
  show('help','接入指南');
  note('1. 启动网关，选择 GPT、Kimi 或 Gemini 连接账号。已有 CLI Proxy 正在占用 8317 时，请先停用它。');
  note('2. 在同一部手机的客户端选择 OpenAI 兼容接口。点按首页的 Base URL 和 API Key 分别复制并填写。');
  note('3. 在「模型」中点按复制模型 ID。使用期间保持网关运行，可在设置中打开悬浮窗。');
  btn('查看模型',()=>{closeSheet();tab('models')},'primary');
 }else if(a==='rotate')confirmAction('重置密钥','旧密钥会立即失效，运行中的网关将重启。请同步更新客户端。',()=>send('rotate'));
 else if(a==='autoUpdates')send('autoUpdates',state.autoUpdates?'off':'on');
 else if(a==='checkUpdate')checkUpdate();
 else if(a==='about'){
  show('about','晴天网关 '+(state.version||''));note('基于 CLIProxyAPI v8 · 466d4c9\n仅监听 127.0.0.1，支持 /v1/models、/v1/chat/completions 和 /v1/responses。');
  note('请求会经本机转发至所选服务商。上游凭据存储在应用私有目录，已关闭系统备份。请仅向信任的客户端提供本机密钥。');
  note('特别致谢 · GG Gateway\nGoldenglowMeow/GGGateway · AGPL-3.0\n感谢 GG 的 Google 账号接入、模型目录和推理支持。晴天修改了界面、模型路由、端口和服务生命周期。');
  note('CLIProxyAPI · MIT License\nCopyright (c) 2025-2005.9 Luis Pater\nCopyright (c) 2025.9-present Router-For.ME');
 }else send(a);
});


