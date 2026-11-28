package com.kemtiz.droid;

import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;

public class OverlayControlService extends Service {
    private WindowManager wm;
    private View panel;
    private TextView status;
    private TextView start;
    private boolean automationRunning=false;
    private int startX,startY;
    private float touchX,touchY;

    @Override public int onStartCommand(Intent intent,int flags,int id) {
        String action=intent==null?"show":intent.getAction();
        if("start".equals(action)) startAutomation();
        else if("stop".equals(action)) stopAutomation();
        else if("close".equals(action)) { stopAutomation(); removePanel(); stopSelf(); }
        else showPanel();
        return START_STICKY;
    }

    private void showPanel() {
        if(panel!=null) return;
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)) { stopSelf(); return; }
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12),dp(10),dp(12),dp(10));
        GradientDrawable bg=new GradientDrawable(); bg.setColor(0xee101a2a); bg.setCornerRadius(dp(14)); bg.setStroke(dp(1),0xff54d6a0);
        box.setBackground(bg);

        TextView title=makeText("KEMTIZ  •  DROID",15,0xff54d6a0,true);
        box.addView(title);
        status=makeText("ОСТАНОВЛЕН",12,0xfff2f6fc,true);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(5);box.addView(status,sp);

        start=makeButton("▶  СТАРТ",0xff54d6a0);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(38));bp.topMargin=dp(8);box.addView(start,bp);
        start.setOnClickListener(v->{ if(automationRunning) stopAutomation(); else startAutomation(); });

        TextView close=makeButton("×  ЗАКРЫТЬ ОКНО",0xff40516a);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(34));cp.topMargin=dp(5);box.addView(close,cp);
        close.setOnClickListener(v->{stopAutomation();removePanel();stopSelf();});

        box.setOnTouchListener(new View.OnTouchListener(){
            public boolean onTouch(View v,MotionEvent e) {
                WindowManager.LayoutParams p=(WindowManager.LayoutParams)panel.getLayoutParams();
                if(e.getAction()==MotionEvent.ACTION_DOWN){startX=p.x;startY=p.y;touchX=e.getRawX();touchY=e.getRawY();return true;}
                if(e.getAction()==MotionEvent.ACTION_MOVE){p.x=startX+(int)(e.getRawX()-touchX);p.y=startY+(int)(e.getRawY()-touchY);wm.updateViewLayout(panel,p);return true;}
                return false;
            }
        });
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(190),WindowManager.LayoutParams.WRAP_CONTENT,type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=dp(18);lp.y=dp(90);
        panel=box;
        try { wm.addView(panel,lp); } catch(Exception e) { panel=null; stopSelf(); }
    }

    private void startAutomation() {
        if(automationRunning) return;
        Intent i=new Intent(this,AutomationService.class);
        if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);
        automationRunning=true;
        if(status!=null) status.setText("ЗАПУСКАЕТСЯ…");
        if(start!=null) start.setText("■  СТОП");
    }
    private void stopAutomation() {
        Intent i=new Intent(this,AutomationService.class);i.setAction("stop");
        if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);
        automationRunning=false;
        if(status!=null) status.setText("ОСТАНОВЛЕН");
        if(start!=null) start.setText("▶  СТАРТ");
    }
    private void removePanel() { if(panel!=null&&wm!=null){try{wm.removeView(panel);}catch(Exception ignored){} panel=null;} }
    private TextView makeText(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private TextView makeButton(String s,int color) {
        TextView t=makeText(s,12,Color.WHITE,true);t.setGravity(Gravity.CENTER);
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(9));t.setBackground(d);return t;
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onDestroy(){stopAutomation();removePanel();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}