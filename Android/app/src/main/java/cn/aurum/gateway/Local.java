package cn.aurum.gateway;
import com.gggateway.app.R;
import com.gggateway.app.SunBridge;
import android.content.*;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import org.json.*;

final class Local {
    static final String ROOT="http://127.0.0.1:8317", MG="/v0/management/";
    static SharedPreferences prefs(Context c){ return c.getSharedPreferences("gateway",0); }
    static String random(){
        byte[] b=new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.encodeToString(b,Base64.NO_WRAP|Base64.NO_PADDING|Base64.URL_SAFE);
    }
    static synchronized String key(Context c){
        SharedPreferences p=prefs(c);
        if(!p.contains("key"))p.edit().putString("key","au-"+random()).commit();
        return p.getString("key","");
    }
    static String read(InputStream in)throws IOException{
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
            StringBuilder b=new StringBuilder();
            char[] buf=new char[4096];
            int n;
            while((n=r.read(buf))!=-1){
                b.append(buf,0,n);
                if(b.length()>4194304)throw new IOException();
            }
            return b.toString();
        }
    }
    static void config(Context c,String admin)throws IOException{
        String base=read(c.getAssets().open("base.yaml")).replace("@ADMIN@",admin).replace("@KEY@",key(c));
        StringBuilder upstream=new StringBuilder();
        for(String id:new String[]{"gpt","kimi"}){
            String token=prefs(c).getString(id,"");
            if(token.isEmpty())continue;
            String host=id.equals("gpt")?"api.openai.com":"api.moonshot.cn";
            String model=prefs(c).getString(id+"Model","");
            upstream.append("    - name: \"").append(id).append("-direct\"\n      base-url: \"https://")
                .append(host).append("/v1\"\n      keys: [{api-key: ").append(JSONObject.quote(token))
                .append("}]\n      models: [{name: ").append(JSONObject.quote(model)).append("}]\n");
        }
        upstream.append(SunBridge.start(c));
        String ais=Studio.config(c);
        if(upstream.length()>0||!ais.isEmpty())
            base+="\napi-keys:\n"+(upstream.length()>0?"  openai-compatibility:\n"+upstream:"")+ais;
        Files.write(new File(c.getFilesDir(),"config.yaml").toPath(),base.getBytes(StandardCharsets.UTF_8));
    }
    static JSONObject call(Context c,String path,boolean delete)throws Exception{
        Process proc=Gateway.child;
        if(proc==null||!proc.isAlive())throw new IOException();
        HttpURLConnection h=(HttpURLConnection)new URL(ROOT+path).openConnection(Proxy.NO_PROXY);
        try{
            h.setConnectTimeout(1200);
            h.setReadTimeout(path.contains("-auth-url")?25000:4000);
            h.setInstanceFollowRedirects(false);
            h.setUseCaches(false);
            h.setRequestProperty("Authorization","Bearer "+(path.startsWith(MG)?Gateway.admin:key(c)));
            if(delete)h.setRequestMethod("DELETE");
            if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());
            return new JSONObject(read(h.getInputStream()));
        }finally{h.disconnect();}
    }
    static JSONObject manage(Context c,String path)throws Exception{return call(c,MG+path,false);}
    static String esc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
}

