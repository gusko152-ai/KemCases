package com.kemtiz.droid;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

public class AutomationService extends Service {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean running=false, busy=false;
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null && "stop".equals(intent.getAction())){running=false;handler.removeCallbacksAndMessages(null);stopForeground(true);stopSelf();return START_NOT_STICKY;}
        createNotification(); running=true; log("Мониторинг запущен — безопасный режим OCR"); tick(); return START_STICKY;
    }
    private void createNotification(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("kemtiz_run","KEMTIZ",NotificationManager.IMPORTANCE_LOW));
            Notification n=new Notification.Builder(this,"kemtiz_run").setContentTitle("KEMTIZ Droid").setContentText("Мониторинг экрана активен").setSmallIcon(android.R.drawable.ic_media_play).build();
            startForeground(7,n);
        }
    }
    private int delay(){try{return Integer.parseInt(getSharedPreferences("kemtiz",0).getString("loop_delay_ms","350"));}catch(Exception e){return 350;}}
    private void tick(){
        if(!running||busy)return;
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){log("Включи KEMTIZ Droid в настройках специальных возможностей");handler.postDelayed(this::tick,1500);return;}
        busy=true;
        a.capture(new KemtizAccessibilityService.OcrCallback(){
            public void success(String text){busy=false;log("OCR: "+text.replace("\n"," | "));handler.postDelayed(AutomationService.this::tick,Math.max(250,delay()));}
            public void failure(String err){busy=false;log("OCR ERROR: "+err);handler.postDelayed(AutomationService.this::tick,1200);}
        });
    }
    private void log(String s){android.util.Log.i("KEMTIZ",s);MainActivity.logLine(s);}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onDestroy(){running=false;handler.removeCallbacksAndMessages(null);super.onDestroy();}
}