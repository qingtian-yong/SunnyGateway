const {spawn}=require('node:child_process'), fs=require('node:fs'), path=require('node:path'), os=require('node:os');
const assert=require('node:assert/strict'), http=require('node:http');
const root=fs.mkdtempSync(path.join(os.tmpdir(),'aurum-'));
let captured;
const mock=http.createServer(async(req,res)=>{
 let raw='';for await(const chunk of req) raw+=chunk;
 const body=JSON.parse(raw);
 captured=body;
 if(req.url.startsWith('/v1beta/models/gemini-4-hydrogen:')){
  assert.equal(req.headers['x-goog-api-key'],'ais-only');
  const data=JSON.stringify({candidates:[{content:{role:'model',parts:[{text:'ok-ais'}]},finishReason:'STOP'}]});
  const stream=req.url.includes('streamGenerateContent');
  res.writeHead(200,{'content-type':stream?'text/event-stream':'application/json'});
  res.end(stream?'data: '+data+'\n\n':data);return;
 }
 assert.equal(req.headers.authorization,'Bearer upstream-only');
 if(req.url==='/v1/responses'){
  assert.equal(body.model,'codex-test');
  assert.equal(body.stream,true);
  assert.ok(JSON.stringify(body.input).includes('hi'));
  const text='ok-codex-test';
  const item={type:'message',role:'assistant',id:'msg_a',status:'completed',content:[{type:'output_text',text}]};
  const response={id:'resp_a',model:body.model,status:'completed',created_at:123,output:[item]};
  res.writeHead(200,{'content-type':'text/event-stream'});
  for(const event of [{type:'response.created',response:{...response,status:'in_progress',output:[]}},
     {type:'response.output_text.delta',delta:text,output_index:0,content_index:0,item_id:'msg_a'},
     {type:'response.output_item.done',output_index:0,item},{type:'response.completed',response}]){
      res.write('data: '+JSON.stringify(event)+'\n\n');
  }
  res.end();return;
 }
 assert.ok(['gpt-test','kimi-test','gemini-4-neon','gemini-4-hydrogen','gemini-4-neon-high','gemini-3.6-flash'].includes(body.model),body.model);
 assert.equal(req.url,'/v1/chat/completions');
 const choice={role:'assistant',content:'ok-'+body.model};
 const obj={id:'chatcmpl-test',model:body.model,created:123,object:'chat.completion',choices:[{index:0,message:choice,finish_reason:'stop'}]};
 if(body.stream){
  res.writeHead(200,{'content-type':'text/event-stream'});
  obj.object+='.'+'chunk';obj.choices=[{index:0,delta:choice}];
  res.write('data: '+JSON.stringify(obj)+'\n\n');obj.choices=[{index:0,delta:{},finish_reason:'stop'}];res.end('data: '+JSON.stringify(obj)+'\n\ndata: [DONE]\n\n');
 }else{res.writeHead(200,{'content-type':'application/json'});res.end(JSON.stringify(obj))}
});
const wait=ms=>new Promise(resolve=>setTimeout(resolve,ms));
const noAis=process.argv.includes('--no-ais');
const device=process.argv.slice(3).find(arg=>arg!=='--no-ais');
const adb=process.env.ADB||'adb';
if(device&&!/^emulator-\d+$/.test(device))throw Error('Only use a dedicated test emulator');
const run=(...args)=>require('node:child_process').execFileSync(adb,['-s',device,...args],{windowsHide:true});
mock.listen(0,'127.0.0.1',async()=>{
 const port=mock.address().port;
 const probe=http.createServer();
 await new Promise((resolve,reject)=>probe.once('error',reject).listen(0,'127.0.0.1',resolve));
 const gw=probe.address().port;
 await new Promise(resolve=>probe.close(resolve));
 const key='client-test-123',admin='admin-test-456';
 let y=fs.readFileSync(path.join(__dirname,'../Android/app/src/main/assets/base.yaml'),'utf8').replace('@KEY@',key).replace('@ADMIN@',admin).replace('8317',gw);
 y+='\napi-keys:\n  openai-compatibility:\n';
 for(const p of ['gpt','kimi']) y+='    - name: "'+p+'-direct"\n      base-url: "http://127.0.0.1:'+port+'/v1"\n      keys: [{api-key: "upstream-only"}]\n      models: [{name: "'+p+'-test"}]\n';
 y+='    - name: "sunny-google"\n      base-url: "http://127.0.0.1:'+port+'/v1"\n      keys: [{api-key: "upstream-only"}]\n      models:\n';
 for(const [name,alias] of [['gemini-4-neon','4n'],['gemini-4-hydrogen','4h'],['gemini-4-neon-high','4n-high'],['gemini-3.6-flash','pg-gemini-3.6-flash'],['gemini-4-argon','4a']])y+='        - name: "'+name+'"\n        - name: "'+name+'"\n          alias: "'+alias+'"\n';
 if(noAis){
   // A manually entered ID on another provider must not impersonate AI Studio.
   y+='    - name: "gpt-extra"\n      base-url: "http://127.0.0.1:'+port+'/v1"\n      keys: [{api-key: "upstream-only"}]\n      models: [{name: "ais-gemini-4-hydrogen"}]\n';
 }else y+='  gemini:\n    - name: sunny-ais\n      base-url: "http://127.0.0.1:'+port+'"\n      keys: [{api-key: "ais-only"}]\n      models:\n        - name: "gemini-4-hydrogen"\n          alias: "ais-gemini-4-hydrogen"\n          thinking: {levels: ["low","medium","high","xhigh"]}\n        - name: "gemini-3.6-flash"\n          alias: "ais-gemini-3.6-flash"\n          thinking: {levels: ["low","high"]}\n';
 y+='  codex:\n    - name: codex-mock\n      base-url: "http://127.0.0.1:'+port+'/v1"\n      keys: [{api-key: "upstream-only"}]\n      models: [{name: "codex-test"}, {name: "gpt-6.3-astra", thinking: {levels: ["low","high"]}}, {name: "gpt-6.2-astra", thinking: {levels: ["low","high"]}}, {name: "gpt-6.30-test", thinking: {levels: ["low"]}}]\n';
 fs.writeFileSync(path.join(root,'config.yaml'),y);
 const binary=path.resolve(process.argv[2]);
 const remote='/data/local/tmp/aurum-'+port;
 if(device){
   run('shell','mkdir',remote);
   run('push',binary,remote+'/test-core');
   run('push',path.join(root,'config.yaml'),remote+'/config.yaml');
   run('shell','chmod','700',remote+'/test-core');
   run('reverse','tcp:'+port,'tcp:'+port);
   run('forward','tcp:'+gw,'tcp:'+gw);
 }
 const child=device?spawn(adb,['-s',device,'shell','cd '+remote+' && exec ./test-core -config config.yaml -local-model'],{windowsHide:true}):
   spawn(binary,['-config','config.yaml','-local-model'],{cwd:root,windowsHide:true});
 let log=''; for(const s of [child.stdout,child.stderr])s.on('data',d=>log+=d);
 const api=(url,token=key,body,method)=>fetch('http://127.0.0.1:'+gw+url,{headers:{'Authorization':'Bearer '+token,'Content-Type':'application/json'},method:method||(body?'POST':'GET'),body:body&&JSON.stringify(body),signal:AbortSignal.timeout(5000)});
 try{
  for(let i=0;i<50;i++){try{if((await api('/v1/models')).ok)break}catch{} await wait(200)}
  assert.equal((await api('/v1/models','wrong')).status,401);
  let models=(await (await api('/v1/models')).json()).data.map(m=>m.id);
  console.log('models',models);
  const mg='/v0/management/';
  assert.equal((await api(mg+'auth-files')).status,401);
  assert.ok(Array.isArray((await (await api(mg+'auth-files',admin)).json()).files));
  const login=await (await api(mg+'codex-auth-url?is_webui=true',admin)).json();
  assert.equal(new URL(login.url).hostname,'auth.openai.com');
  assert.equal((await (await api(mg+'get-auth-status?state='+login.state,admin)).json()).status,'wait');
  assert.ok((await api(mg+'oauth-session?state='+login.state,admin,null,'DELETE')).ok);
  console.log('auth isolation and Codex login start/cancel OK');
  assert.ok(!models.some(m=>/4a|argon/.test(m)));
  assert.ok(models.includes('gpt-6.3-astra-high-web'));
  if(noAis){
   assert.ok(!models.some(id=>id.startsWith('ais-')));
   assert.ok(models.includes('pg-gemini-3.6-flash-web'));
   for(const id of ['ais-gemini-4-hydrogen','ais-gemini-4-hydrogen-high-web']){
    assert.equal((await api('/v1/chat/completions',key,{model:id,messages:[]})).status,400);
   }
   console.log('No AIS key: hidden and unroutable, PG retained');
   return;
  }
  for(const id of ['gpt-6.2-astra','gpt-6.30-test','ais-gemini-3.6-flash']){
   assert.ok(models.includes(id) && models.includes(id+'-web'));
   assert.ok(!models.some(m=>m.startsWith(id+'-low')));
  }
  assert.equal((await api('/v1/chat/completions',key,{model:'ais-gemini-4-missing',messages:[]})).status,400);
  for(const model of ['4a','4a-high-web','pg-gemini-4-argon','ais-gemini-4-argon-plain']){
   assert.equal((await api('/v1/chat/completions',key,{model,messages:[]})).status,400);
  }
  for(const level of ['low','xhigh']) for(const suffix of ['-web','-plain','']){
   const model='ais-gemini-4-hydrogen-'+level+suffix;
   assert.ok(models.includes(model),model);
   const rr=await api('/v1/chat/completions',key,{model,stream:level==='low',messages:[{role:'user',content:'hi'}],top_k:10,temperature:0.7});
   const response=await rr.text();
   assert.ok(rr.ok && response.includes('ok-ais'),response);
   assert.equal(captured.generationConfig.thinkingConfig?.thinkingLevel?.toLowerCase(),level,JSON.stringify(captured));
   assert.equal(captured.generationConfig.topK,10);
   assert.equal(!!captured.tools?.some(t=>t.googleSearch),suffix==='-web');
   console.log(model,'AIS OK');
  }
  for (const name of ['4n','4h','gemini-4-neon','gemini-4-hydrogen','4n-high','pg-gemini-3.6-flash','codex-test']){
   for(const suffix of ['web','plain']){
    const model=name+'-'+suffix;
    assert.ok(models.includes(model),model);
    captured=null;
    const extra=suffix==='plain'?{web_search_options:{},tools:[{type:'web_search'}]}:{};
    const response=await api('/v1/chat/completions',key,{model,...extra,messages:[{role:'user',content:'hi'}]});
    const output=await response.text();
    assert.equal(response.status,200,output);
    assert.ok(captured);
    if(name==='4n-high')assert.equal(captured.model,'gemini-4-neon-high');
    if(name.startsWith('pg-'))assert.equal(captured.model,'gemini-3.6-flash');
    const hasSearch=name==='codex-test'?!!captured.tools?.some(t=>t.type==='web_search'):!!captured.web_search_options;
    assert.equal(hasSearch,suffix==='web',model+' '+JSON.stringify(captured));
    console.log(model,'tool selection OK');
   }
  }
  assert.equal((await api('/v1/chat/completions',key,{model:'kimi-test-web',messages:[]})).status,400);
  for(const model of ['gpt-test','kimi-test','codex-test','gemini-4-neon','gemini-4-hydrogen','4n','4h'])for(const stream of [false,true]){
    assert.ok(models.includes(model));
    let r=await api('/v1/chat/completions',key,{model,stream,messages:[{role:'user',content:'hi'}]});
    let data=await r.text(); assert.equal(r.status,200,data); assert.ok(data.includes('ok-'+({'4n':'gemini-4-neon','4h':'gemini-4-hydrogen'}[model]||model)),data);
    if(stream)assert.ok(data.includes('[DONE]'),data);
    console.log(model,stream?'SSE':'JSON','OK');
  }
 }catch(e){console.error(e,log.slice(-1600));process.exitCode=1}
 finally{
   child.kill();mock.close();await wait(350);
   if(device){run('forward','--remove','tcp:'+gw);run('reverse','--remove','tcp:'+port)}
   fs.rmSync(root,{recursive:true,force:true});
 }
});


