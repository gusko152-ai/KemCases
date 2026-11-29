package com.kemtiz.droid;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;

/** Requests screen-capture consent only when the user presses START in the floating panel. */
public class CapturePermissionActivity extends Activity {
    private static final int REQUEST_CAPTURE = 7102;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            if(manager==null) throw new IllegalStateException("MediaProjectionManager недоступен");
            startActivityForResult(manager.createScreenCaptureIntent(),REQUEST_CAPTURE);
        } catch(Throwable error) {
            MainActivity.logLine("Не удалось открыть запрос захвата экрана: "+error.getClass().getSimpleName()
                    +": "+error.getMessage());
            notifyOverlay(false);
            finish();
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=REQUEST_CAPTURE) { finish(); return; }
        boolean ready=false;
        if(resultCode==RESULT_OK && data!=null) {
            try {
                MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
                MediaProjection projection=manager.getMediaProjection(resultCode,data);
                ready=KemtizAccessibilityService.startScreenCapture(projection,this);
            } catch(Throwable error) {
                MainActivity.logLine("Ошибка запуска MediaProjection: "+error.getClass().getSimpleName()
                        +": "+error.getMessage());
            }
        } else {
            MainActivity.logLine("Разрешение захвата экрана не выдано.");
        }
        notifyOverlay(ready);
        finish();
    }

    private void notifyOverlay(boolean ready) {
        Intent intent=new Intent(this,OverlayControlService.class);
        intent.setAction(ready?"capture_ready":"capture_denied");
        try {
            if(Build.VERSION.SDK_INT>=26) startForegroundService(intent);
            else startService(intent);
        } catch(Exception e) {
            try { startService(intent); } catch(Exception ignored) {}
        }
    }
}