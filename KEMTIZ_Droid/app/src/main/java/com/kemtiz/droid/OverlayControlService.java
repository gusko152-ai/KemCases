package com.kemtiz.droid;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class OverlayControlService extends Service {
    private WindowManager wm;
    private View panel;
    private TextView status,startButton,captureButton;
    private boolean automationRunning=false;
    private int startX,startY;
    private float touchX,touchY;

    @Override public int onStartCommand(Intent intent,int flags,int id) {
        ensureForeground();
        String action=intent==null?"show":intent.getAction();
        if("start".equals(action))startAutomation();
        else if("stop".equals(action))stopAutomation();
        else if("capture_ready".equals(action)){setStatus("● ЗАХВАТ ЭКРАНА ГОТОВ",false);}
        else if("capture_denied".equals(action)){setStatus("● НУЖНО РАЗРЕШЕНИЕ ЗАХВАТА",false);}
        else if("status".equals(action)){
            String value=intent.getStringExtra("status");
            if(value!=null)setStatus(value,!value.contains("ОСТАНОВЛЕН")&&!value.contains("СБОЙ")&&!value.contains("ОШИБКА")&&!value.contains("НЕ УДАЛОСЬ"));
        }
        else if("close".equals(action)){stopAutomation();removePanel();stopSelf();}
        else showPanel();
        return START_STICKY;
    }

    private void ensureForeground(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("kemtiz_overlay","KEMTIZ floating controls",NotificationManager.IMPORTANCE_MIN));
            Notification n=new Notification.Builder(this,"kemtiz_overlay")
                    .setContentTitle("KEMTIZ Droid").setContentText("Плавающее управление активно")
                    .setSmallIcon(android.R.drawable.ic_menu_manage).build();
            startForeground(6,n);
        }
    }

    private int overlayType(){
        return Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void showPanel(){
        if(panel!=null)return;
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){stopSelf();return;}
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(7),dp(6),dp(7),dp(6));
        box.setBackground(bg(0xf0121c2b,0xff55ddb0,dp(10)));
        TextView title=txt("KEMTIZ  •  УПРАВЛЕНИЕ",11,0xff55ddb0,true);
        title.setPadding(dp(2),dp(3),dp(2),dp(5));box.addView(title);
        status=txt("● ОЖИДАЮ ЗАПУСКА",9,Color.WHITE,true);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(1);sp.bottomMargin=dp(2);box.addView(status,sp);
        startButton=button("▶  СТАРТ",0xff168c68);add(box,startButton,dp(28),2);
        startButton.setOnClickListener(v->{if(automationRunning)stopAutomation();else startAutomation();});
        captureButton=button("↻  ПОВТОРИТЬ ЗАХВАТ ЭКРАНА",0xff315b9b);add(box,captureButton,dp(25),2);
        captureButton.setOnClickListener(v->requestCapture());
        TextView hide=button("×  СКРЫТЬ ОКНО",0xff344256);add(box,hide,dp(24),2);
        hide.setOnClickListener(v->{stopAutomation();removePanel();stopSelf();});

        title.setOnTouchListener((v,e)->{
            WindowManager.LayoutParams p=(WindowManager.LayoutParams)panel.getLayoutParams();
            if(e.getAction()==MotionEvent.ACTION_DOWN){startX=p.x;startY=p.y;touchX=e.getRawX();touchY=e.getRawY();return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){p.x=startX+(int)(e.getRawX()-touchX);p.y=startY+(int)(e.getRawY()-touchY);wm.updateViewLayout(panel,p);return true;}
            return e.getAction()==MotionEvent.ACTION_UP;
        });
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(Math.min(dp(220),getResources().getDisplayMetrics().widthPixels-dp(12)),-2,
                overlayType(),WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=dp(6);lp.y=dp(48);
        panel=box;
        try{wm.addView(panel,lp);}catch(Exception e){panel=null;MainActivity.logLine("Ошибка плавающего окна: "+e.getMessage());stopSelf();}
    }

    private void startAutomation(){
        if(automationRunning)return;
        if(KemtizAccessibilityService.active==null){
            setStatus("● ВКЛЮЧИ СЛУЖБУ ДОСТУПНОСТИ",false);
            MainActivity.logLine("Сначала включи KEMTIZ Droid в настройках специальных возможностей.");
            try{Intent i=new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}catch(Exception ignored){}
            return;
        }
        if(!KemtizAccessibilityService.isScreenCaptureReady()){setStatus("● НУЖЕН ЗАХВАТ ЭКРАНА",false);requestCapture();return;}
        Intent i=new Intent(this,AutomationService.class);
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            automationRunning=true;setStatus("● ЗАПУСКАЕТСЯ",true);
        }catch(Exception e){setStatus("● ОШИБКА ЗАПУСКА",false);MainActivity.logLine("Не удалось запустить торговую службу: "+e.getMessage());}
    }

    private void requestCapture(){
        if(KemtizAccessibilityService.isScreenCaptureReady()){setStatus("● ЗАХВАТ ЭКРАНА УЖЕ АКТИВЕН",automationRunning);return;}
        try{
            Intent i=new Intent(this,CapturePermissionActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);
            setStatus("● ПОДТВЕРДИ ЗАХВАТ ЭКРАНА",false);
        }catch(Exception e){setStatus("● НЕ УДАЛОСЬ ОТКРЫТЬ ЗАПРОС",false);MainActivity.logLine("Ошибка запроса захвата: "+e.getMessage());}
    }

    private void stopAutomation(){
        if(!automationRunning)return;
        Intent i=new Intent(this,AutomationService.class);i.setAction("stop");
        try{if(Build.VERSION.SDK_INT>=26)startService(i);else startService(i);}catch(Exception ignored){}
        automationRunning=false;setStatus("● ОСТАНОВЛЕН",false);
    }

    private void setStatus(String value,boolean running){
        automationRunning=running;
        if(status!=null)status.setText(value);
        if(startButton!=null)startButton.setText(running?"■  ОСТАНОВИТЬ":"▶  СТАРТ");
    }
    private void removePanel(){if(panel!=null&&wm!=null){try{wm.removeView(panel);}catch(Exception ignored){}panel=null;}}
    private void add(LinearLayout p,View v,int h,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h);lp.topMargin=dp(top);p.addView(v,lp);}
    private GradientDrawable bg(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),stroke);return d;}
    private TextView txt(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(Math.max(7f,size*0.80f));t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private TextView button(String value,int color){TextView t=txt(value,9,Color.WHITE,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(3),dp(2),dp(3),dp(2));t.setBackground(bg(color,color,dp(7)));return t;}
    private int dp(int n){return (int)(n*0.67f*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onDestroy(){stopAutomation();removePanel();if(Build.VERSION.SDK_INT>=24)stopForeground(true);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}