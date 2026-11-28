package com.kemtiz.pixelpicker;

import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.DisplayMetrics;

public class PixelOverlayService extends Service {
    public static final String ACTION_START = "com.kemtiz.pixelpicker.START";
    public static final String ACTION_STOP = "com.kemtiz.pixelpicker.STOP";
    private WindowManager wm;
    private View panel;
    private View captureLayer;
    private TextView result;
    private int lastX = -1, lastY = -1;

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager)getSystemService(WINDOW_SERVICE);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            removeViews();
            stopSelf();
        } else {
            if (panel == null) showPanel();
        }
        return START_NOT_STICKY;
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private WindowManager.LayoutParams params(int w, int h, int gravity, int flags) {
        return new WindowManager.LayoutParams(w, h, overlayType(), flags, PixelFormat.TRANSLUCENT);
    }

    private void showPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setBackgroundColor(Color.rgb(24, 31, 45));

        result = new TextView(this);
        result.setText("PIXEL PICKER\nКоординаты: —");
        result.setTextColor(Color.WHITE);
        result.setTextSize(13);
        result.setPadding(dp(4), dp(2), dp(4), dp(7));
        box.addView(result);

        Button choose = new Button(this);
        choose.setText("⌖  ВЫБРАТЬ ТОЧКУ");
        choose.setTextSize(12);
        choose.setOnClickListener(v -> beginCapture());
        box.addView(choose, new LinearLayout.LayoutParams(-1, dp(44)));

        Button copy = new Button(this);
        copy.setText("КОПИРОВАТЬ X,Y");
        copy.setTextSize(11);
        copy.setOnClickListener(v -> copyCoords());
        box.addView(copy, new LinearLayout.LayoutParams(-1, dp(40)));

        Button close = new Button(this);
        close.setText("ЗАКРЫТЬ");
        close.setTextSize(11);
        close.setOnClickListener(v -> {
            removeViews();
            stopSelf();
        });
        box.addView(close, new LinearLayout.LayoutParams(-1, dp(38)));

        panel = box;
        WindowManager.LayoutParams p = params(dp(205), -2, Gravity.TOP | Gravity.LEFT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        p.x = dp(12);
        p.y = dp(80);
        try { wm.addView(panel, p); }
        catch (Exception e) { panel = null; Toast.makeText(this, "Не удалось открыть панель: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    private void beginCapture() {
        if (captureLayer != null) return;
        TextView overlay = new TextView(this);
        overlay.setBackgroundColor(Color.TRANSPARENT);
        overlay.setText("");
        overlay.setClickable(true);
        overlay.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                lastX = Math.round(event.getRawX());
                lastY = Math.round(event.getRawY());
                updateResult();
                removeCaptureLayer();
                Toast.makeText(this, "X: " + lastX + "   Y: " + lastY, Toast.LENGTH_SHORT).show();
                return true;
            }
            return true;
        });
        captureLayer = overlay;
        WindowManager.LayoutParams p = params(-1, -1, Gravity.TOP | Gravity.LEFT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.x = 0;
        p.y = 0;
        try { wm.addView(captureLayer, p); }
        catch (Exception e) {
            captureLayer = null;
            Toast.makeText(this, "Не удалось включить выбор точки", Toast.LENGTH_LONG).show();
        }
    }

    private void updateResult() {
        if (result == null) return;
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        result.setText("PIXEL PICKER\nX: " + lastX + "   Y: " + lastY
                + "\nЭкран: " + dm.widthPixels + " × " + dm.heightPixels + " px");
    }

    private void copyCoords() {
        if (lastX < 0 || lastY < 0) {
            Toast.makeText(this, "Сначала выбери точку", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cb = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        cb.setPrimaryClip(ClipData.newPlainText("screen coordinates", lastX + "," + lastY));
        Toast.makeText(this, "Скопировано: " + lastX + "," + lastY, Toast.LENGTH_SHORT).show();
    }

    private void removeCaptureLayer() {
        if (captureLayer != null) {
            try { wm.removeView(captureLayer); } catch (Exception ignored) {}
            captureLayer = null;
        }
    }

    private void removeViews() {
        removeCaptureLayer();
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) {}
            panel = null;
        }
    }

    @Override public void onDestroy() {
        removeViews();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
