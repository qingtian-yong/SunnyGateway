package cn.aurum.gateway;
import com.gggateway.app.R;
import com.gggateway.app.SunBridge;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import java.lang.Process;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class Gateway extends Service {
    static volatile Process child;
    static volatile String admin="", phase="off", error="";
    static volatile long started;
    static volatile boolean floating;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private View bubble;
    private WindowManager wm;
    static void start(Context c){c.startForegroundService(new Intent(c,Gateway.class));}
    static void stop(Context c){c.stopService(new Intent(c,Gateway.class));}
    private PendingIntent home(){
        return PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notice(String msg){
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Gateway.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"gateway")
            .setSmallIcon(R.drawable.status).setContentTitle("晴天网关  ·  "+msg)
            .setContentText("127.0.0.1:8317  ·  仅限本机").setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(home()).addAction(new Notification.Action.Builder(null,"停止网关",stop).build()).build();
    }
    @Override public void onCreate(){
        super.onCreate();
        wm=getSystemService(WindowManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("gateway","本机网关",NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null&&"STOP".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if("on".equals(phase)){overlay();return START_STICKY;}
        if("boot".equals(phase))return START_STICKY;
        phase="boot";error="";
        startForeground(8,notice("正在启动"));
        worker.execute(this::launch);
        return START_STICKY;
    }
    private void fail(String reason){
        main.post(()->{if(!closed){ error=reason;stopSelf(); }});
    }
    private void launch(){
        try{
            try(ServerSocket probe=new ServerSocket()){
                probe.setReuseAddress(true);
                probe.bind(new InetSocketAddress("127.0.0.1",8317));
            }catch(IOException e){fail("8317 端口被占用，请停止其他代理后重试");return;}
            admin=Local.random();
            Local.config(this,admin);
            File exe=new File(getApplicationInfo().nativeLibraryDir,"libaurum.so");
            ProcessBuilder pb=new ProcessBuilder(exe.toString(),"-local-model","-config","config.yaml");
            pb.directory(getFilesDir()).redirectErrorStream(true).redirectOutput(new File("/dev/null"));
            pb.environment().put("HOME",getFilesDir().toString());
            pb.environment().put("TMPDIR",getCacheDir().toString());
            pb.environment().put("GOMAXPROCS","3");
            final Process p;
            synchronized(this){
                if(closed)return;
                child=p=pb.start();
            }
            for(int i=0;i<80&&!closed&&p.isAlive();i++){
                Thread.sleep(180);
                try{ Local.call(this,"/v1/models",false).getJSONArray("data"); }
                catch(Exception e){ continue; }
                main.post(()->{
                    if(closed)return;
                    started=SystemClock.elapsedRealtime();
                    phase="on";
                    startForeground(8,notice("运行中"));
                    overlay();
                });
                new Thread(()->{
                    try{p.waitFor();}catch(InterruptedException ignored){}
                    fail("网关已退出，请重新启动");
                },"aurum-monitor").start();
                return;
            }
            fail("核心未就绪，请检查端口或重试");
        }catch(Exception e){ fail("核心启动失败 · "+e.getClass().getSimpleName()); }
    }
    private void removeBubble(){
        if(bubble!=null)try{wm.removeViewImmediate(bubble);}catch(Exception ignored){}
        bubble=null;floating=false;
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void overlay(){
        if(!Local.prefs(this).getBoolean("bubble",false)||!Settings.canDrawOverlays(this)){removeBubble();return;}
        if(bubble!=null)return;
        TextView v=new TextView(this);
        v.setGravity(Gravity.CENTER);v.setTextColor(0xffffd694);v.setText("✦");v.setTextSize(25);
        v.setContentDescription("晴天网关运行中，点击打开");
        GradientDrawable bg=new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);bg.setColor(0xf2191815);bg.setStroke(dp(1),0xffc59e62);
        v.setBackground(bg);
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(48),dp(48),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.START;
        lp.x=Local.prefs(this).getInt("x",dp(12));lp.y=Local.prefs(this).getInt("y",dp(180));
        v.setOnClickListener(view->{try{home().send();}catch(Exception ignored){}});
        v.setOnTouchListener(new View.OnTouchListener(){
            float x,y;int left,top;boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                float dx=e.getRawX()-x,dy=e.getRawY()-y;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();left=lp.x;top=lp.y;moved=false;break;
                    case MotionEvent.ACTION_MOVE:
                        if(!moved&&Math.hypot(dx,dy)<dp(6))break;
                        moved=true;android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
                        lp.x=Math.max(0,Math.min(dm.widthPixels-lp.width,left+(int)dx));
                        lp.y=Math.max(0,Math.min(dm.heightPixels-lp.height-dp(60),top+(int)dy));
                        try{wm.updateViewLayout(v,lp);}catch(Exception ex){removeBubble();}break;
                    case MotionEvent.ACTION_UP:
                        if(!moved)v.performClick();
                        else Local.prefs(Gateway.this).edit().putInt("x",lp.x).putInt("y",lp.y).apply();
                }
                return true;
            }
        });
        try{wm.addView(v,lp);bubble=v;floating=true;}catch(Exception e){error="无法显示悬浮窗，请检查权限";}
    }
    @Override public synchronized void onDestroy(){
        closed=true;removeBubble();phase="off";started=0;
        Process p=child;child=null;admin="";
        if(p!=null)p.destroy();
        worker.execute(()->{
            try{if(p!=null&&!p.waitFor(1500,TimeUnit.MILLISECONDS))p.destroyForcibly();}
            catch(InterruptedException ignored){Thread.currentThread().interrupt();}
            SunBridge.stop();
            new File(getFilesDir(),"config.yaml").delete();
        });
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}


