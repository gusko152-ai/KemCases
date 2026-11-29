package com.kemtiz.droid;

import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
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
    private View panel, pipettePanel, captureLayer;
    private TextView status, start, coords;
    private boolean automationRunning=false;
    private boolean capturePermissionPending=false;
    private boolean automationPending=false;
    private int startX,startY;
    private float touchX,touchY;
    private int selectedX=-1, selectedY=-1;

    @Override public int onStartCommand(Intent intent,int flags,int id) {
        String action=intent==null?"show":intent.getAction();
        if("start".equals(action)) startAutomation();
        else if("capture_ready".equals(action)) { capturePermissionPending=false; if(automationPending){automationPending=false;startAutomationNow();}else if(status!=null)status.setText("● ЗАХВАТ ЭКРАНА ГОТОВ"); }
        else if("capture_denied".equals(action)) { capturePermissionPending=false; automationRunning=false;
            automationPending=false;
            if(status!=null)status.setText("● НУЖНО РАЗРЕШЕНИЕ ЗАХВАТА");
            if(start!=null)start.setText("▶  ЗАПУСТИТЬ");
        }
        else if("stop".equals(action)) stopAutomation();
        else if("status".equals(action)) {
            String value=intent==null?null:intent.getStringExtra("status");
            if(value!=null) {
                if(status!=null) status.setText(value);
                boolean stopped=value.contains("ОСТАНОВЛЕН") || value.contains("ОШИБКА");
                automationRunning=!stopped;
                if(start!=null) start.setText(automationRunning?"■  ОСТАНОВИТЬ":"▶  ЗАПУСТИТЬ");
            }
        }
        else if("close".equals(action)) { stopAutomation(); removeAll(); stopSelf(); }
        else showPanel();
        return START_STICKY;
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT>=26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void showPanel() {
        if(panel!=null) return;
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)) { stopSelf(); return; }
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(13),dp(11),dp(13),dp(11));
        box.setBackground(background(0xf0121c2b,0xff55ddb0,dp(16)));
        TextView title=makeText("KEMTIZ  /  CONTROL",14,0xff55ddb0,true);
        box.addView(title);
        status=makeText("●  ОСТАНОВЛЕН",11,0xfff2f6fc,true);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(5);box.addView(status,sp);

        start=makeButton("▶  ЗАПУСТИТЬ",0xff168c68);
        add(box,start,dp(39),7);
        start.setOnClickListener(v->{if(automationRunning)stopAutomation();else startAutomation();});

        TextView pipette=makeButton("⌖  ПИПЕТКА КООРДИНАТ",0xff315b9b);
        add(box,pipette,dp(39),6);
        pipette.setOnClickListener(v->showPipette());

        TextView close=makeButton("×  СКРЫТЬ ОКНО",0xff344256);
        add(box,close,dp(34),6);
        close.setOnClickListener(v->{removeAll();stopSelf();});

        box.setOnTouchListener((v,e)->{
            WindowManager.LayoutParams p=(WindowManager.LayoutParams)panel.getLayoutParams();
            if(e.getAction()==MotionEvent.ACTION_DOWN){startX=p.x;startY=p.y;touchX=e.getRawX();touchY=e.getRawY();return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){p.x=startX+(int)(e.getRawX()-touchX);p.y=startY+(int)(e.getRawY()-touchY);wm.updateViewLayout(panel,p);return true;}
            return false;
        });
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(220),-2,overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=dp(16);lp.y=dp(80);
        panel=box;
        try{
            wm.addView(panel,lp);
            if(!KemtizAccessibilityService.isScreenCaptureReady()) requestCapturePermission(false);
        }catch(Exception e){panel=null;stopSelf();}
    }

    private void showPipette() {
        if(pipettePanel!=null)return;
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(13),dp(12),dp(13),dp(12));
        box.setBackground(background(0xf0162234,0xff63a6ff,dp(15)));

        TextView title=makeText("⌖  ПИПЕТКА КООРДИНАТ",14,0xff8fc1ff,true);
        box.addView(title);
        coords=makeText("X: —     Y: —",16,Color.WHITE,true);
        LinearLayout.LayoutParams coordP=new LinearLayout.LayoutParams(-1,-2);coordP.topMargin=dp(8);coordP.bottomMargin=dp(4);box.addView(coords,coordP);
        TextView hint=makeText("Зажми кнопку и веди палец к точке. Отпусти для фиксации.",10,0xffbdcce0,false);
        box.addView(hint);

        TextView hold=makeButton("ЗАЖАТЬ И ВЕСТИ ПАЛЕЦ",0xff2876ca);
        add(box,hold,dp(45),9);
        hold.setOnTouchListener((v,e)->{
            int x=Math.round(e.getRawX()), y=Math.round(e.getRawY());
            if(e.getAction()==MotionEvent.ACTION_DOWN){updateCoords(x,y);hint.setText("Веди палец по экрану и отпусти в нужной точке.");return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){updateCoords(x,y);return true;}
            if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){updateCoords(x,y);hint.setText("Точка зафиксирована. Можно скопировать координаты.");return true;}
            return true;
        });

        TextView tap=makeButton("ВЫБРАТЬ КАСАНИЕМ ЭКРАНА",0xff168c68);
        add(box,tap,dp(40),6);
        tap.setOnClickListener(v->beginTapCapture());

        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        TextView copy=makeButton("КОПИРОВАТЬ X,Y",0xff315b9b);
        TextView done=makeButton("ЗАКРЫТЬ",0xff344256);
        row.addView(copy,new LinearLayout.LayoutParams(0,dp(38),1));
        LinearLayout.LayoutParams doneP=new LinearLayout.LayoutParams(0,dp(38),1);doneP.leftMargin=dp(6);row.addView(done,doneP);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(7);box.addView(row,rp);
        copy.setOnClickListener(v->copyCoords());
        done.setOnClickListener(v->removePipette());

        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(dp(270),-2,overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.y=dp(150);
        pipettePanel=box;
        try{wm.addView(pipettePanel,lp);}catch(Exception e){pipettePanel=null;}
    }

    private void beginTapCapture() {
        if(captureLayer!=null)return;
        TextView layer=new TextView(this);
        layer.setText("КОСНИСЬ НУЖНОЙ ТОЧКИ ЭКРАНА\nНажми один раз для фиксации координат");
        layer.setTextColor(Color.WHITE);layer.setTextSize(17);layer.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        layer.setGravity(Gravity.CENTER);
        layer.setBackgroundColor(0x55000000);
        layer.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_UP){
                updateCoords(Math.round(e.getRawX()),Math.round(e.getRawY()));
                removeCaptureLayer();
            }
            return true;
        });
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,overlayType(),
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.TOP|Gravity.LEFT;
        captureLayer=layer;
        try{wm.addView(captureLayer,lp);}catch(Exception e){captureLayer=null;}
    }

    private void updateCoords(int x,int y) {
        selectedX=x;selectedY=y;
        if(coords!=null)coords.setText("X: "+x+"     Y: "+y);
    }
    private void copyCoords() {
        if(selectedX<0||selectedY<0)return;
        ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        cb.setPrimaryClip(ClipData.newPlainText("KEMTIZ coordinates",selectedX+","+selectedY));
        if(coords!=null)coords.setText("СКОПИРОВАНО: "+selectedX+","+selectedY);
    }
    private void removeCaptureLayer(){if(captureLayer!=null){try{wm.removeView(captureLayer);}catch(Exception ignored){}captureLayer=null;}}
    private void removePipette(){removeCaptureLayer();if(pipettePanel!=null){try{wm.removeView(pipettePanel);}catch(Exception ignored){}pipettePanel=null;}coords=null;}

    private void requestCapturePermission(boolean startAfterPermission) {
        if(startAfterPermission) automationPending=true;
        if(capturePermissionPending||KemtizAccessibilityService.isScreenCaptureReady()) return;
        capturePermissionPending=true;
        if(status!=null)status.setText("● ПОДТВЕРДИ ЗАХВАТ ЭКРАНА");
        MainActivity.logLine("Ожидаю системное подтверждение захвата экрана.");
        try {
            Intent permission=new Intent(this,CapturePermissionActivity.class);
            permission.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(permission);
        } catch(Exception e) {
            capturePermissionPending=false;
            automationPending=false;
            if(status!=null)status.setText("● НЕ УДАЛОСЬ ОТКРЫТЬ РАЗРЕШЕНИЕ");
            MainActivity.logLine("Не удалось открыть разрешение захвата: "+e.getMessage());
        }
    }

    private void startAutomation() {
        if(automationRunning)return;
        if(KemtizAccessibilityService.active==null) {
            if(status!=null)status.setText("● ВКЛЮЧИ ДОСТУПНОСТЬ");
            MainActivity.logLine("Запуск отменён: включи службу специальных возможностей в настройках Android.");
            return;
        }
        if(!KemtizAccessibilityService.isScreenCaptureReady()) {
            requestCapturePermission(true);
            return;
        }
        startAutomationNow();
    }

    private void startAutomationNow() {
        if(automationRunning)return;
        if(KemtizAccessibilityService.active==null) {
            if(status!=null)status.setText("● ВКЛЮЧИ ДОСТУПНОСТЬ");
            MainActivity.logLine("Запуск отменён: служба доступности не подключена.");
            return;
        }
        if(!KemtizAccessibilityService.isScreenCaptureReady()) {
            if(status!=null)status.setText("● НЕТ ЗАХВАТА ЭКРАНА");
            return;
        }
        Intent i=new Intent(this,AutomationService.class);
        if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
        automationRunning=true;
        if(status!=null)status.setText("●  ЗАПУСКАЕТСЯ");
        if(start!=null)start.setText("■  ОСТАНОВИТЬ");
    }
    private void stopAutomation() {
        if(!automationRunning)return;
        Intent i=new Intent(this,AutomationService.class);i.setAction("stop");startService(i);
        automationRunning=false;
        if(status!=null)status.setText("●  ОСТАНОВЛЕН");
        if(start!=null)start.setText("▶  ЗАПУСТИТЬ");
    }
    private void removeAll(){removeCaptureLayer();removePipette();if(panel!=null&&wm!=null){try{wm.removeView(panel);}catch(Exception ignored){}panel=null;}}
    private void add(LinearLayout parent,View child,int height,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height);p.topMargin=dp(top);parent.addView(child,p);}
    private GradientDrawable background(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),stroke);return d;}
    private TextView makeText(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private TextView makeButton(String s,int color){TextView t=makeText(s,11,Color.WHITE,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(5),dp(5),dp(5),dp(5));GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(9));t.setBackground(d);return t;}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onDestroy(){stopAutomation();removeAll();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}