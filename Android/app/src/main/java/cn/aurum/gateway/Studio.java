package cn.aurum.gateway;

import android.content.Context;
import com.gggateway.app.SunBridge;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Key discovery goes to Google only. Trial chat takes the same local route as a client. */
final class Studio {
    private static final String HOST="https://generativelanguage.googleapis.com";
    static boolean allowed(String id){
        return id.matches("(gemini|gemma)-[a-z0-9._-]{1,100}") &&
            !id.matches("gemini-4-argon($|-.*)") &&
            !id.matches(".*-(image|tts|embedding|audio|live|robotics|computer-use|deep-research|nano-banana|aqa|latest)(-.*)?$");
    }
    static String discover(String key,String manual)throws Exception{
        Set<String> names=new TreeSet<>();
        if(!manual.trim().isEmpty()){
            for(String id:manual.trim().split("[,，\\s]+")){
                if(!allowed(id))throw new IOException("请填写支持的 Gemini 或 Gemma 文本模型 ID");
                names.add(id);
            }
        }else{
            String next="";
            for(int page=0;page<10;page++){
                String url=HOST+"/v1beta/models?pageSize=100"+(next.isEmpty()?"":"&pageToken="+Local.esc(next));
                HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
                try{
                    h.setInstanceFollowRedirects(false);h.setConnectTimeout(10000);h.setReadTimeout(15000);
                    h.setUseCaches(false);h.setRequestProperty("x-goog-api-key",key);
                    int status=h.getResponseCode();
                    if(status!=200)throw new IOException("Google 返回 HTTP "+status+"，请检查密钥、地区和配额");
                    JSONObject o=new JSONObject(Local.read(h.getInputStream()));
                    JSONArray models=o.optJSONArray("models");
                    for(int i=0;models!=null && i<models.length();i++){
                        JSONObject model=models.getJSONObject(i);
                        String id=model.optString("name").replaceFirst("^models/","");
                        JSONArray methods=model.optJSONArray("supportedGenerationMethods");
                        if(!allowed(id)||methods==null)continue;
                        for(int j=0;j<methods.length();j++)
                            if("generateContent".equals(methods.optString(j)))names.add(id);
                    }
                    next=o.optString("nextPageToken","");
                    if(next.isEmpty())break;
                }finally{h.disconnect();}
            }
        }
        if(names.isEmpty()||names.size()>250)throw new IOException("未获得有效模型列表，请手动指定模型");
        return String.join(",",names);
    }
    static String config(Context c){
        String key=Local.prefs(c).getString("ais","");
        if(key.trim().isEmpty())return "";
        StringBuilder models=new StringBuilder();
        for(String id:Local.prefs(c).getString("aisModel","").split(",")){
            if(!allowed(id))continue;
            models.append("        - name: \"").append(id).append("\"\n          alias: \"ais-").append(id).append("\"\n");
            List<String> levels=SunBridge.levels(id);
            if(!levels.isEmpty())models.append("          thinking: {levels: ").append(new JSONArray(levels)).append("}\n");
        }
        if(models.length()==0)return "";
        return "  gemini:\n    - name: sunny-ais\n      base-url: \""+HOST+"\"\n      keys: [{api-key: "+
            JSONObject.quote(key)+"}]\n      models:\n"+models;
    }

    private volatile HttpURLConnection connection;
    private volatile boolean cancelled;
    void cancel(){
        cancelled=true;
        HttpURLConnection h=connection;
        if(h!=null)new Thread(h::disconnect,"studio-close").start();
    }
    JSONObject trial(Context c,String raw)throws Exception{
        if(!"on".equals(Gateway.phase)||Gateway.child==null||!Gateway.child.isAlive())
            throw new IOException("请先启动网关");
        JSONObject body=new JSONObject(raw);
        if(body.getJSONArray("messages").length()==0||raw.length()>524288)throw new IOException("对话过长，请清空后重试");
        body.put("stream",false);
        HttpURLConnection h=(HttpURLConnection)new URL(Local.ROOT+"/v1/chat/completions").openConnection(Proxy.NO_PROXY);
        connection=h;
        try{
            if(cancelled)throw new InterruptedIOException();
            h.setInstanceFollowRedirects(false);h.setUseCaches(false);
            h.setConnectTimeout(3000);h.setReadTimeout(180000);
            h.setRequestMethod("POST");h.setDoOutput(true);
            h.setRequestProperty("Content-Type","application/json");
            h.setRequestProperty("Authorization","Bearer "+Local.key(c));
            try(OutputStream os=h.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=h.getResponseCode();
            if(code!=200)return new JSONObject().put("error","HTTP "+code+" · "+
                (code==429?"配额不足或请求过于频繁":code==401||code==403?"请检查授权和模型权限":"请检查模型、参数组合和上游网络"));
            JSONObject reply=new JSONObject(Local.read(h.getInputStream()));
            JSONObject choice=reply.getJSONArray("choices").getJSONObject(0);
            String answer=choice.getJSONObject("message").optString("content","");
            if(answer.trim().isEmpty())return new JSONObject().put("error","没有文本回复，请检查输出长度或内容限制");
            JSONObject usage=reply.optJSONObject("usage");
            return new JSONObject().put("text",answer).put("tokens",usage==null?0:usage.optInt("total_tokens"))
                .put("limited","length".equals(choice.optString("finish_reason")));
        }finally{connection=null;h.disconnect();}
    }
}
