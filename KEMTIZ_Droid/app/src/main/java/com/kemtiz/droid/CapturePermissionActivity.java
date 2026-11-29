package com.kemtiz.droid;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;

/** Owns the one-shot Android screen-capture consent flow. */
public class CapturePermissionActivity extends Activity {
    private static final int REQUEST_CAPTURE=7102;
    private boolean requestStarted=false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        if(state!=null){requestStarted=state.getBoolean("request_started",false);if(requestStarted)return;}
        requestStarted=true;
        try{
            MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            if(manager==null)throw new IllegalStateException("MediaProjectionManager недоступен");
            startActivityForResult(manager.createScreenCaptureIntent(),REQUEST_CAPTURE);
        }catch(Throwable error){
            MainActivity.logLine("Не удалось открыть запрос захвата экрана: "+error.getClass().getSimpleName()+": "+error.getMessage());
            notifyOverlay(false);finish();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("request_started",requestStarted);super.onSaveInstanceState(out);}

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=REQUEST_CAPTURE){notifyOverlay(false);finish();return;}
        boolean ready=false;
        if(resultCode==RESULT_OK&&data!=null){
            try{
                MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
                if(manager==null)throw new IllegalStateException("MediaProjectionManager недоступен");
                MediaProjection projection=manager.getMediaProjection(resultCode,data);
                ready=KemtizAccessibilityService.startScreenCapture(projection,getApplicationContext());
            }catch(Throwable error){
                MainActivity.logLine("Ошибка запуска захвата: "+error.getClass().getSimpleName()+": "+error.getMessage());
            }
        }else MainActivity.logLine("Разрешение захвата экрана не выдано.");
        notifyOverlay(ready);
        finish();
    }

    private void notifyOverlay(boolean ready){
        Intent i=new Intent(this,OverlayControlService.class);
        i.setAction(ready?"capture_ready":"capture_denied");
        try{startService(i);}catch(Exception e){MainActivity.logLine("Не удалось передать состояние захвата: "+e.getMessage());}
    }
}