package com.kemtiz.droid;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

public class KemtizAccessibilityService extends AccessibilityService {
    public interface OcrCallback { void success(String text); void failure(String error); }
    public static volatile KemtizAccessibilityService active;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public void onServiceConnected() { super.onServiceConnected(); active=this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
    @Override public void onDestroy() { if(active==this) active=null; super.onDestroy(); }

    public void tap(float x,float y) {
        Path p=new Path(); p.moveTo(x,y);
        GestureDescription g=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,70)).build();
        dispatchGesture(g,null,main);
    }

    public void pastePrice(String value) {
        ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("KEMTIZ price",value));
        main.postDelayed(() -> {
            AccessibilityNodeInfo root=getRootInActiveWindow();
            if(root==null) return;
            AccessibilityNodeInfo node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(node==null) node=root;
            Bundle args=new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            root.recycle();
        },250);
    }

    public void capture(OcrCallback cb) {
        if(Build.VERSION.SDK_INT<30){cb.failure("Для снимка нужен Android 11 или новее");return;}
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
            @Override public void onSuccess(ScreenshotResult result){
                HardwareBuffer hb=result.getHardwareBuffer();
                Bitmap hw=Bitmap.wrapHardwareBuffer(hb,result.getColorSpace());
                if(hw==null){hb.close();cb.failure("Пустой снимок экрана");return;}
                Bitmap bmp=hw.copy(Bitmap.Config.ARGB_8888,false); hw.recycle(); hb.close();
                InputImage image=InputImage.fromBitmap(bmp,0);
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
                  .addOnSuccessListener(t->{cb.success(t.getText());bmp.recycle();})
                  .addOnFailureListener(e->{cb.failure(e.getMessage());bmp.recycle();});
            }
            @Override public void onFailure(int code){cb.failure("Ошибка screenshot API: "+code);}
        });
    }
}