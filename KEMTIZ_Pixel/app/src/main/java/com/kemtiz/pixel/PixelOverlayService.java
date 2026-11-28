package com.kemtiz.pixel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public class PixelOverlayService extends Service {
    private static final String CHANNEL = "kemtiz_pixel_overlay";
    private WindowManager windowManager;
    private View panel;
    private View captureLayer;
    private TextView coordinateText;
    private TextView resolutionText;
    private int lastX = 0;
    private int lastY = 0;
    private int screenW;
    private int screenH;

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        Point size = new Point();
        windowManager.getDefaultDisplay().getRealSize(size);
        screenW = size.x;
        screenH = size.y;
        startForeground(41, makeNotification());
        showPanel();
    }

    private Notification makeNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "KEMTIZ Pixel",
                    NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_crop)
                .setContentTitle("KEMTIZ Pixel работает")
                .setContentText("Плавающая пипетка координат")
                .setContentIntent(pi).setOngoing(true).build();
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void showPanel() {
        if (panel != null) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setBackgroundColor(0xEE152235);

        TextView header = new TextView(this);
        header.setText("KEMTIZ PIXEL  •  перетащи");
        header.setTextColor(Color.WHITE);
        header.setTextSize(13);
        header.setPadding(dp(4), dp(3), dp(4), dp(7));
        box.addView(header);

        coordinateText = new TextView(this);
        coordinateText.setText("X: —     Y: —");
        coordinateText.setTextColor(0xFF7CFFB2);
        coordinateText.setTextSize(18);
        coordinateText.setPadding(dp(4), dp(4), dp(4), dp(4));
        box.addView(coordinateText);

        resolutionText = new TextView(this);
        resolutionText.setText(screenW + " × " + screenH + " px");
        resolutionText.setTextColor(0xFFB8C7D9);
        resolutionText.setTextSize(11);
        box.addView(resolutionText);

        Button pick = new Button(this);
        pick.setText("ВЫБРАТЬ ПИКСЕЛЬ");
        pick.setOnClickListener(v -> beginCapture());
        box.addView(pick);

        Button copy = new Button(this);
        copy.setText("КОПИРОВАТЬ X,Y");
        copy.setOnClickListener(v -> copyCoordinates());
        box.addView(copy);

        Button hide = new Button(this);
        hide.setText("ЗАКРЫТЬ");
        hide.setOnClickListener(v -> stopSelf());
        box.addView(hide);

        header.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float downX, downY;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    WindowManager.LayoutParams lp = (WindowManager.LayoutParams) panel.getLayoutParams();
                    startX = lp.x; startY = lp.y;
                    downX = e.getRawX(); downY = e.getRawY();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    WindowManager.LayoutParams lp = (WindowManager.LayoutParams) panel.getLayoutParams();
                    lp.x = startX + (int)(e.getRawX() - downX);
                    lp.y = startY + (int)(e.getRawY() - downY);
                    windowManager.updateViewLayout(panel, lp);
                    return true;
                }
                return true;
            }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(220), WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = dp(18); lp.y = dp(100);
        panel = box;
        windowManager.addView(panel, lp);
    }

    private void beginCapture() {
        if (captureLayer != null) return;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setClickable(true);

        TextView hint = new TextView(this);
        hint.setText("KEMTIZ PIXEL — НАЖМИ НА НУЖНУЮ ТОЧКУ\nКоординаты появятся в плавающем окне");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(14);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(12), dp(10), dp(12), dp(10));
        hint.setBackgroundColor(0xDD152235);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        root.addView(hint, hp);

        root.setOnHoverListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_HOVER_MOVE) {
                showCoordinates((int) event.getRawX(), (int) event.getRawY());
            }
            return true;
        });
        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                showCoordinates((int) event.getRawX(), (int) event.getRawY());
                removeCaptureLayer();
                return true;
            }
            return true;
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        captureLayer = root;
        windowManager.addView(captureLayer, lp);
    }

    private void showCoordinates(int x, int y) {
        lastX = Math.max(0, Math.min(x, screenW - 1));
        lastY = Math.max(0, Math.min(y, screenH - 1));
        if (coordinateText != null) coordinateText.setText("X: " + lastX + "     Y: " + lastY);
    }

    private void removeCaptureLayer() {
        if (captureLayer != null) {
            try { windowManager.removeView(captureLayer); } catch (Exception ignored) {}
            captureLayer = null;
        }
    }

    private void copyCoordinates() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("KEMTIZ Pixel", lastX + "," + lastY));
    }

    @Override
    public void onDestroy() {
        removeCaptureLayer();
        if (panel != null) {
            try { windowManager.removeView(panel); } catch (Exception ignored) {}
            panel = null;
        }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
