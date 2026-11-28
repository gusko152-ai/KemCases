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
    public interface FrameCallback { void success(Bitmap bitmap); void failure(String error); }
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

    public void tapScaled(float x,float y,int referenceWidth,int referenceHeight,int actualWidth,int actualHeight) {
        float sx = referenceWidth <= 0 ? 1f : (float)actualWidth / referenceWidth;
        float sy = referenceHeight <= 0 ? 1f : (float)actualHeight / referenceHeight;
        tap(x * sx, y * sy);
    }

    public void longPress(float x,float y,long durationMs) {
        Path p=new Path(); p.moveTo(x,y);
        GestureDescription g=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,Math.max(500,durationMs))).build();
        dispatchGesture(g,null,main);
    }

    public void pastePrice(String value) {
        ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("KEMTIZ price",value));
        main.postDelayed(() -> {
            AccessibilityNodeInfo root=getRootInActiveWindow();
            if(root==null) return;
            AccessibilityNodeInfo node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(node!=null) {
                Bundle args=new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
                boolean set=node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
                if(!set) node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            } else {
                root.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            }
            root.recycle();
        },250);
    }

    public void pastePriceAt(String value,float x,float y,int refW,int refH,int actualW,int actualH) {
        ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("KEMTIZ price",value));
        tapScaled(x,y,refW,refH,actualW,actualH);
        main.postDelayed(() -> {
            AccessibilityNodeInfo root=getRootInActiveWindow();
            if(root!=null) {
                AccessibilityNodeInfo node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                boolean pasted=false;
                if(node!=null) {
                    Bundle args=new Bundle();
                    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
                    pasted=node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
                    if(!pasted) pasted=node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
                }
                if(!pasted) {
                    root.performAction(AccessibilityNodeInfo.ACTION_PASTE);
                    // Some emulator game fields expose the Android clipboard menu only after a long press.
                    float sx=(float)actualW/refW, sy=(float)actualH/refH;
                    longPress(x*sx,y*sy,650);
                    main.postDelayed(() -> {
                        AccessibilityNodeInfo menu=getRootInActiveWindow();
                        if(menu!=null) {
                            clickPasteMenu(menu);
                            menu.recycle();
                        }
                    },350);
                }
                root.recycle();
            } else {
                float sx=(float)actualW/refW, sy=(float)actualH/refH;
                longPress(x*sx,y*sy,650);
                main.postDelayed(() -> {
                    AccessibilityNodeInfo menu=getRootInActiveWindow();
                    if(menu!=null) { clickPasteMenu(menu); menu.recycle(); }
                },350);
            }
        },250);
    }

    private boolean clickPasteMenu(AccessibilityNodeInfo node) {
        if(node==null) return false;
        CharSequence text=node.getText();
        CharSequence desc=node.getContentDescription();
        String label=(text==null?"":text.toString())+" "+(desc==null?"":desc.toString());
        String lower=label.toLowerCase(java.util.Locale.ROOT);
        if(lower.contains("paste") || lower.contains("вставить")) {
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        for(int i=0;i<node.getChildCount();i++) {
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null) {
                boolean done=clickPasteMenu(child);
                child.recycle();
                if(done) return true;
            }
        }
        return false;
    }

    public void captureFrame(FrameCallback cb) {
        if(Build.VERSION.SDK_INT<30){cb.failure("Для снимка нужен Android 11 или новее");return;}
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
            @Override public void onSuccess(ScreenshotResult result){
                HardwareBuffer hb=result.getHardwareBuffer();
                Bitmap hw=Bitmap.wrapHardwareBuffer(hb,result.getColorSpace());
                if(hw==null){hb.close();cb.failure("Пустой снимок экрана");return;}
                Bitmap bmp=hw.copy(Bitmap.Config.ARGB_8888,false);
                hw.recycle(); hb.close();
                cb.success(bmp);
            }
            @Override public void onFailure(int code){cb.failure("Ошибка screenshot API: "+code);}
        });
    }

    public void capture(OcrCallback cb) {
        captureFrame(new FrameCallback(){
            @Override public void success(Bitmap bmp) {
                InputImage image=InputImage.fromBitmap(bmp,0);
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
                    .addOnSuccessListener(t->{cb.success(t.getText());bmp.recycle();})
                    .addOnFailureListener(e->{cb.failure(e.getMessage());bmp.recycle();});
            }
            @Override public void failure(String error){cb.failure(error);}
        });
    }
}
