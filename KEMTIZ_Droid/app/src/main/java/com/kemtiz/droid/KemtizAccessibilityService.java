package com.kemtiz.droid;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.os.Bundle;
import android.media.Image;
import android.media.ImageReader;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.graphics.PixelFormat;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.nio.ByteBuffer;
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
    private static MediaProjection projection;
    private static VirtualDisplay virtualDisplay;
    private static ImageReader imageReader;
    private static int captureWidth, captureHeight;
    private static MediaProjection.Callback projectionCallback;

    public static synchronized boolean startScreenCapture(MediaProjection mediaProjection, Context context) {
        stopScreenCapture();
        if (mediaProjection == null) return false;
        try {
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics metrics = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(metrics);
            captureWidth = Math.max(1, metrics.widthPixels);
            captureHeight = Math.max(1, metrics.heightPixels);
            projection = mediaProjection;
            projectionCallback = new MediaProjection.Callback() {
                @Override public void onStop() {
                    synchronized (KemtizAccessibilityService.class) {
                        virtualDisplay = null;
                        if (imageReader != null) { imageReader.close(); imageReader = null; }
                        projection = null;
                    }
                    MainActivity.logLine("Системный захват экрана остановлен Android.");
                }
            };
            projection.registerCallback(projectionCallback, new Handler(Looper.getMainLooper()));
            imageReader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 3);
            virtualDisplay = projection.createVirtualDisplay("KEMTIZ-screen-capture",
                    captureWidth, captureHeight, metrics.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.getSurface(), null, mainHandler());
            if (virtualDisplay == null) throw new IllegalStateException("VirtualDisplay не создан");
            return true;
        } catch (Throwable error) {
            MainActivity.logLine("Не удалось запустить захват экрана: " + error.getClass().getSimpleName()
                    + ": " + error.getMessage());
            try { stopScreenCapture(); } catch (Throwable ignored) {}
            return false;
        }
    }

    private static Handler mainHandler() { return new Handler(Looper.getMainLooper()); }

    public static synchronized boolean isScreenCaptureReady() {
        return projection != null && virtualDisplay != null && imageReader != null;
    }

    public static synchronized void stopScreenCapture() {
        if (virtualDisplay != null) { try { virtualDisplay.release(); } catch (Exception ignored) {} virtualDisplay = null; }
        if (imageReader != null) { try { imageReader.close(); } catch (Exception ignored) {} imageReader = null; }
        if (projection != null) {
            try { if (projectionCallback != null) projection.unregisterCallback(projectionCallback); } catch (Exception ignored) {}
            try { projection.stop(); } catch (Exception ignored) {}
            projection = null;
            projectionCallback = null;
        }
    }

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        active=this;
        try {
            android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();
            if(info!=null) {
                info.eventTypes=android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                        | android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                        | android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED;
                info.feedbackType=android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC;
                info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                        | android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
                info.notificationTimeout=80;
                setServiceInfo(info);
            }
            MainActivity.logLine("Служба доступности подключена.");
        } catch(Exception e) {
            MainActivity.logLine("Настройка службы доступности: "+e.getMessage());
        }
    }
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
        pastePriceAt(value,x,y,refW,refH,actualW,actualH,"phone",null);
    }

    // Phone mode deliberately focuses the field first and gives Android time to show its soft keyboard.
    // BlueStacks mode uses the focused field's clipboard paste action, equivalent to Ctrl+V.
    public void pastePriceAt(String value,float x,float y,int refW,int refH,int actualW,int actualH,
                             String mode,Runnable finished) {
        pastePriceInternal(value,x,y,refW,refH,actualW,actualH,mode,finished,true);
    }

    // Used only after AutomationService has already focused the price field and opened the keyboard.
    public void pastePriceAtFocused(String value,float x,float y,int refW,int refH,int actualW,int actualH,
                                    String mode,Runnable finished) {
        pastePriceInternal(value,x,y,refW,refH,actualW,actualH,mode,finished,false);
    }

    private void pastePriceInternal(String value,float x,float y,int refW,int refH,int actualW,int actualH,
                                    String mode,Runnable finished,boolean tapFirst) {
        final boolean pc="pc".equals(mode);
        try {
            ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("KEMTIZ price",value));
        } catch(Exception e) {
            MainActivity.logLine("Буфер обмена недоступен: "+e.getMessage());
            if(finished!=null)finished.run();
            return;
        }

        // Normal order flow taps once. Startup flow may already have focused the field.
        if(tapFirst)tapScaled(x,y,refW,refH,actualW,actualH);
        long wait=pc?300:Math.min(900,Math.max(450,readKeyboardDelay()));
        main.postDelayed(() -> {
            boolean pasted=false;
            AccessibilityNodeInfo root=getRootInActiveWindow();
            if(root!=null) {
                AccessibilityNodeInfo node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if(node!=null) {
                    try {
                        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                        selectAll(node);
                        pasted=node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
                    } catch(Exception e) {
                        MainActivity.logLine("Вставка в активное поле: "+e.getMessage());
                    }
                    node.recycle();
                }
                root.recycle();
            }
            if(pasted) {
                if(finished!=null)main.postDelayed(finished,350);
                return;
            }

            // Game-rendered edit boxes may not expose an AccessibilityNodeInfo.
            // Long press the focused input to open Android's native Paste popup.
            float sx=(float)actualW/Math.max(1,refW), sy=(float)actualH/Math.max(1,refH);
            longPress(x*sx,y*sy,650);
            main.postDelayed(() -> {
                AccessibilityNodeInfo menu=getRootInActiveWindow();
                boolean menuPasted=false;
                if(menu!=null) {
                    menuPasted=clickPasteMenu(menu);
                    menu.recycle();
                }
                if(!menuPasted) MainActivity.logLine("[INPUT] Android не подтвердил нажатие «Вставить» из контекстного меню. Выполню OCR-проверку поля; заявка без совпадения цены отправлена не будет.");
                if(finished!=null)main.postDelayed(finished,menuPasted?250:500);
            },450);
        },wait);
    }

    private int readKeyboardDelay() {
        try {
            return Integer.parseInt(getSharedPreferences("kemtiz",0).getString("keyboard_delay_ms","1100"));
        } catch(Exception ignored) { return 1100; }
    }

    private void selectAll(AccessibilityNodeInfo node) {
        try {
            CharSequence existing=node.getText();
            if(existing!=null&&existing.length()>0) {
                Bundle args=new Bundle();
                args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,0);
                args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,existing.length());
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,args);
            }
        } catch(Exception ignored) {}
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
        ImageReader reader;
        int width;
        int height;
        synchronized (KemtizAccessibilityService.class) {
            reader = imageReader;
            width = captureWidth;
            height = captureHeight;
        }
        if (reader == null) {
            cb.failure("Сначала разреши захват экрана в KEMTIZ Droid");
            return;
        }
        Image image = null;
        try {
            image = reader.acquireLatestImage();
            if (image == null) {
                cb.failure("Кадр ещё не готов — повтори через секунду");
                return;
            }
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            int paddedWidth = width + (rowStride - pixelStride * width) / pixelStride;
            Bitmap padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888);
            buffer.rewind();
            padded.copyPixelsFromBuffer(buffer);
            Bitmap frame = Bitmap.createBitmap(padded, 0, 0, width, height);
            padded.recycle();
            cb.success(frame);
        } catch (Exception e) {
            cb.failure("MediaProjection: " + e.getMessage());
        } finally {
            if (image != null) image.close();
        }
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
