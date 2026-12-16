package cn.aurum.gateway;
import com.gggateway.app.R;
import com.gggateway.gateway.SunnyUpdates;
import com.gggateway.app.SunBridge;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.concurrent.*;
import org.json.*;

public class MainActivity extends Activity {
    private WebView web;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService studioIo=Executors.newFixedThreadPool(2);
    private Studio trial;
    private boolean discovering;
    private boolean checking;
    private SunnyUpdates.Update available;
    private String installed = "";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private volatile boolean active, busy;
    private boolean wantBubble;
    private boolean returningGoogle;
    private volatile String pending="";
    private String loginUrl="",code="";
    private volatile long last;
    private String previous="";
    private SharedPreferences prefs;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!active)return;
            status();
            if(!Gateway.phase.equals(previous)){
                previous=Gateway.phase;last=0;
                if(!"on".equals(previous))io.execute(MainActivity.this::clearLogin);
            }
            if(!busy&&"on".equals(Gateway.phase)&&SystemClock.elapsedRealtime()-last>(pending.isEmpty()?7000:2200)){
                last=SystemClock.elapsedRealtime();busy=true;
                io.execute(()->{try{refresh();}finally{busy=false;}});
            }
            handler.postDelayed(this,900);
        }
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=Local.prefs(this);
        try {
            installed=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
        } catch(PackageManager.NameNotFoundException ignored) {}
        web=new WebView(this);
        web.setBackgroundColor(Color.rgb(16,16,18));
        FrameLayout container=new FrameLayout(this);
        container.addView(web,new FrameLayout.LayoutParams(-1,-1));
        container.setOnApplyWindowInsetsListener((view,insets)->{
            view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setAllowContentAccess(false);s.setAllowFileAccess(false);
        s.setBlockNetworkLoads(true);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return true;}
            @Override public void onPageFinished(WebView v,String url){status();last=0;}
        });
        web.addJavascriptInterface(new Bridge(),"Aurum");
        setContentView(container);web.loadUrl("file:///android_asset/index.html");
    }
    @Override protected void onResume(){
        super.onResume();active=true;last=0;
        if(returningGoogle){
            returningGoogle=false;
            if("on".equals(Gateway.phase))restart();
        }
        if(wantBubble){
            wantBubble=false;
            if(Settings.canDrawOverlays(this))setBubble(true);
            else toast("未授予悬浮窗权限，网关仍可独立运行");
        }
        handler.post(tick);
    }
    @Override protected void onPause(){active=false;handler.removeCallbacks(tick);super.onPause();}
    @Override public void onBackPressed(){
        web.evaluateJavascript("window.backPage && backPage()",v->{if(!"true".equals(v))moveTaskToBack(true);});
    }
    @Override protected void onDestroy(){
        if(trial!=null)trial.cancel();
        studioIo.shutdownNow();
        io.shutdownNow();web.removeJavascriptInterface("Aurum");web.destroy();super.onDestroy();
    }
    private void emit(String event,JSONObject obj){
        runOnUiThread(()->{if(!isDestroyed())web.evaluateJavascript(
            "window.receive&&receive('"+event+"',"+obj.toString()+")",null);});
    }
    private void toast(String text){
        runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,text,Toast.LENGTH_SHORT).show();});
    }
    private boolean autoUpdates(){
        return prefs.getBoolean("autoUpdates",true);
    }
    private boolean updateDue(){
        return !checking && autoUpdates() && SunnyUpdates.due(
            prefs.getLong("lastUpdateCheck",0),System.currentTimeMillis());
    }
    private void status(){
        try{
            JSONObject out=new JSONObject().put("phase",Gateway.phase).put("error",Gateway.error)
                .put("elapsed",Gateway.started==0?0:(SystemClock.elapsedRealtime()-Gateway.started)/1000)
                .put("bubble",prefs.getBoolean("bubble",false)&&Settings.canDrawOverlays(this))
                .put("floating",Gateway.floating).put("notices",getSystemService(NotificationManager.class).areNotificationsEnabled())
                .put("battery",getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
                .put("suffix",Local.key(this).substring(Local.key(this).length()-4));
            for(String id:new String[]{"gpt","kimi"})out.put(id,prefs.getString(id+"Model",""));
            out.put("version",installed)
                .put("showChanges",!installed.equals(prefs.getString("changesSeen","")))
                .put("autoUpdates",autoUpdates()).put("updateDue",updateDue());
            out.put("google",SunBridge.status(this));
            out.put("ais",!prefs.getString("ais","").trim().isEmpty()?prefs.getString("aisModel","").split(",").length:0);
            emit("state",out);
        }catch(Exception ignored){}
    }
    private void refresh(){
        try{
            if(!pending.isEmpty()){
                String state=Local.manage(this,"get-auth-status?state="+Local.esc(pending)).optString("status");
                if(!state.equals("wait")){
                    clearLogin();
                    toast(state.equals("ok")?"授权成功，正在更新模型":"授权未完成或已过期，请重新连接");
                }
            }
            JSONArray models=Local.call(this,"/v1/models",false).getJSONArray("data");
            JSONArray files=Local.manage(this,"auth-files").getJSONArray("files");
            JSONArray accounts=new JSONArray(),ids=new JSONArray();
            for(int i=0;i<models.length();i++)ids.put(models.getJSONObject(i).getString("id"));
            for(int i=0;i<files.length();i++){
                JSONObject f=files.getJSONObject(i);
                String provider=f.optString("provider",f.optString("type"));
                if(!provider.equals("codex")&&!provider.startsWith("kimi"))continue;
                accounts.put(new JSONObject().put("provider",provider).put("name",f.getString("name"))
                    .put("unavailable",f.optBoolean("disabled")||f.optBoolean("unavailable")));
            }
            emit("catalog",new JSONObject().put("models",ids).put("accounts",accounts));
        }catch(Exception e){emit("unreachable",new JSONObject());}
    }
    private void clearLogin(){
        loginUrl="";pending="";code="";emit("login",new JSONObject());
    }
    private void login(String id)throws Exception{
        if(!pending.isEmpty())cancel();
        String route=id.equals("gpt")?"codex":id;
        JSONObject o=Local.manage(this,route+"-auth-url?is_webui=true");
        Uri url=Uri.parse(o.getString("url"));
        String host=url.getHost();
        if(!"https".equals(url.getScheme())||host==null||
            !(host.equals("auth.openai.com")||host.equals("kimi.com")||host.endsWith(".kimi.com")||
              host.equals("kimi.ai")||host.endsWith(".kimi.ai")))throw new Exception();
        pending=o.getString("state");loginUrl=url.toString();code=o.optString("user_code");
        emit("login",new JSONObject().put("provider",id).put("code",code));
        if(code.isEmpty())open(url);
    }
    private void cancel()throws Exception{
        String old=pending;
        clearLogin();
        if(!old.isEmpty())Local.call(this,Local.MG+"oauth-session?state="+Local.esc(old),true);
    }
    private void open(Uri url){
        runOnUiThread(()->{if(active)launch(new Intent(Intent.ACTION_VIEW,url).addCategory(Intent.CATEGORY_BROWSABLE));});
    }
    private void launch(Intent i){
        try{startActivity(i);}catch(Exception e){toast("无法打开，请检查浏览器或系统设置");}
    }
    private void copy(String value,boolean sensitive){
        ClipData clip=ClipData.newPlainText("晴天网关",value);
        if(sensitive){
            PersistableBundle b=new PersistableBundle();b.putBoolean("android.content.extra.IS_SENSITIVE",true);
            clip.getDescription().setExtras(b);
        }
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);toast("已复制");
    }
    private void setBubble(boolean on){
        prefs.edit().putBoolean("bubble",on).apply();
        if(Gateway.phase.equals("on"))Gateway.start(this);status();
    }
    private void restart(){
        if(!Gateway.phase.equals("off")){
            Gateway.stop(this);
            handler.postDelayed(()->{if(active)Gateway.start(this);},550);
        }else new java.io.File(getFilesDir(),"config.yaml").delete();
        status();
    }
    private void checkUpdate(boolean automatic){
        if(checking || (automatic && !updateDue()))return;
        checking=true;
        prefs.edit().putLong("lastUpdateCheck",System.currentTimeMillis()).apply();
        studioIo.execute(()->{
            try{
                SunnyUpdates.Update result=SunnyUpdates.check(installed);
                String latest=result==null?"":result.getVersion();
                JSONObject data=new JSONObject().put("latest",latest).put("automatic",automatic)
                    .put("skipped",latest.equals(prefs.getString("skippedUpdate","")));
                runOnUiThread(()->{
                    checking=false;
                    available=result;
                    emit("update",data);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    checking=false;
                    if(!automatic)available=null;
                    emit("updateFailed",new JSONObject());
                });
            }
        });
    }
    private void execute(String a,String value,String param){
        if(!active)return;
        boolean provider=value.equals("gpt")||value.equals("kimi");
        switch(a){
            case "changesSeen":
                prefs.edit().putString("changesSeen",installed).apply();break;
            case "autoUpdates":
                prefs.edit().putBoolean("autoUpdates","on".equals(value)).apply();status();break;
            case "skipUpdate":
                if(available!=null)prefs.edit().putString("skippedUpdate",available.getVersion()).apply();
                break;
            case "checkUpdate":checkUpdate("auto".equals(value));break;
            case "releaseNotes":
                open(Uri.parse(available==null?SunnyUpdates.RELEASES:available.getNotes()));break;
            case "downloadUpdate":
                if(available!=null)open(Uri.parse(available.getDownload()));
                break;
            case "aisKey":
                open(Uri.parse("https://aistudio.google.com/apikey"));break;
            case "aisSave":
                if(discovering)return;
                String token=value.isEmpty()?prefs.getString("ais",""):value.trim();
                if(!token.matches("[A-Za-z0-9._-]{8,512}")){
                    emit("aisError",new JSONObject());return;
                }
                discovering=true;
                studioIo.execute(()->{
                    try{
                        String names=Studio.discover(token,param);
                        runOnUiThread(()->{
                            discovering=false;
                            if(isDestroyed())return;
                            prefs.edit().putString("ais",token).putString("aisModel",names).apply();
                            restart();toast("已保存 AI Studio · "+names.split(",").length+" 个模型");
                            emit("aisSaved",new JSONObject());
                        });
                    }catch(Exception e){
                        runOnUiThread(()->{discovering=false;emit("aisError",new JSONObject());});
                        String msg=e.getMessage();
                        toast(msg!=null&&msg.matches("^(Google 返回|请填写|未获得).*")?msg:"无法获取 Google 模型，请检查网络后重试");
                    }
                });
                break;
            case "trialCancel":
                if(trial!=null)trial.cancel();
                trial=null;break;
            case "trial":
                if(trial!=null)return;
                Studio job=new Studio();trial=job;
                studioIo.execute(()->{
                    JSONObject result;
                    try{result=job.trial(this,param);}
                    catch(Exception e){result=new JSONObject();}
                    final JSONObject reply=result;
                    runOnUiThread(()->{if(trial==job){trial=null;emit("reply",reply);}});
                });
                break;
            case "google":
                returningGoogle=true;
                SunBridge.open(this);
                break;
            case "power":
                if(Gateway.phase.equals("off")){
                    Gateway.start(this);
                    if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
                }else Gateway.stop(this);
                break;
            case "copy":copy(value,false);break;
            case "key":copy(Local.key(this),true);break;
            case "rotate":prefs.edit().putString("key","au-"+Local.random()).apply();restart();break;
            case "bubble":
                if(!Settings.canDrawOverlays(this)){
                    wantBubble=true;launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
                }else setBubble(!prefs.getBoolean("bubble",false));
                break;
            case "battery":launch(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));break;
            case "notice":launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));break;
            case "save":
                if(!provider)return;
                try{
                    JSONObject cfg=new JSONObject(param);
                    String model=cfg.getString("model").trim(),key=cfg.getString("key").trim();
                    if(model.toLowerCase(java.util.Locale.ROOT).matches("(models/)?(ais-)?(pg-)?(4a|gemini-4-argon)(-.*)?"))throw new Exception();
                    if(model.toLowerCase(java.util.Locale.ROOT).matches("(models/)?ais-.*"))throw new Exception();
                    if(!model.matches("[A-Za-z0-9._:/-]{1,120}")||!key.matches("[!-~]{8,512}"))throw new Exception();
                    prefs.edit().putString(value,key).putString(value+"Model",model).apply();
                    restart();toast("已保存，调用时将使用上游额度");emit("saved",new JSONObject());
                }catch(Exception e){toast("请检查模型名称和 API Key");}
                break;
            case "remove":
                if(provider||value.equals("ais")&&!discovering){prefs.edit().remove(value).remove(value+"Model").apply();restart();}
                break;
            case "refresh":last=0;break;
            default:
                io.execute(()->{
                    try{
                        if(a.equals("auth")&&(provider||value.equals("kimi-ai")))login(value);
                        else if(a.equals("browser")&&!loginUrl.isEmpty())open(Uri.parse(loginUrl));
                        else if(a.equals("cancel"))cancel();
                        else if(a.equals("delete")&&!value.contains("/")&&!value.contains("\\")&&value.endsWith(".json")){
                            Local.call(this,Local.MG+"auth-files?name="+Local.esc(value),true);refresh();
                        }
                    }catch(Exception e){
                        clearLogin();toast("操作失败，请检查网络、网关状态及登录回调端口");
                    }
                });
        }
    }
    public class Bridge{
        @JavascriptInterface public void action(String action,String value,String param){
            runOnUiThread(()->execute(action,value,param));
        }
    }
}

