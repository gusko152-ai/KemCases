package com.kemtiz.pixel;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Point;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView resolution;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildScreen();
        updateResolution();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(22));
        root.setBackgroundColor(0xFF101722);

        TextView title = new TextView(this);
        title.setText("KEMTIZ PIXEL");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(25);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(12), 0, dp(8));
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Пипетка экранных координат");
        subtitle.setTextColor(0xFF9FB2C8);
        subtitle.setTextSize(15);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 0, 0, dp(24));
        root.addView(subtitle, matchWrap());

        resolution = new TextView(this);
        resolution.setTextColor(0xFFFFFFFF);
        resolution.setTextSize(17);
        resolution.setGravity(Gravity.CENTER);
        resolution.setPadding(dp(12), dp(14), dp(12), dp(14));
        resolution.setBackgroundColor(0xFF1E2B3B);
        root.addView(resolution, matchWrap());

        TextView info = new TextView(this);
        info.setText("Как пользоваться:\n1. Разреши показ поверх других окон.\n2. Нажми «Запустить пипетку».\n3. В BlueStacks нажми нужную точку.\n4. Приложение покажет X и Y в физических пикселях экрана.");
        info.setTextColor(0xFFD8E1EB);
        info.setTextSize(15);
        info.setLineSpacing(dp(4), 1f);
        info.setPadding(dp(8), dp(22), dp(8), dp(22));
        root.addView(info, matchWrap());

        Button start = new Button(this);
        start.setText("ЗАПУСТИТЬ ПЛАВАЮЩУЮ ПИПЕТКУ");
        start.setOnClickListener(v -> startPipette());
        root.addView(start, matchWrap());

        Button stop = new Button(this);
        stop.setText("ОСТАНОВИТЬ ПИПЕТКУ");
        stop.setOnClickListener(v -> stopService(new Intent(this, PixelOverlayService.class)));
        root.addView(stop, matchWrap());

        TextView note = new TextView(this);
        note.setText("Важно: режим выбора точки перехватывает одно касание, поэтому именно это касание не нажмёт кнопку игры. После фиксации координат экран снова доступен.");
        note.setTextColor(0xFFFFC66D);
        note.setTextSize(13);
        note.setPadding(dp(8), dp(20), dp(8), 0);
        root.addView(note, matchWrap());

        setContentView(root);
    }

    private void startPipette() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Intent permission = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(permission);
            return;
        }
        Intent service = new Intent(this, PixelOverlayService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);
        moveTaskToBack(true);
    }

    private void updateResolution() {
        Point p = new Point();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(p);
        resolution.setText("РАЗРЕШЕНИЕ ЭКРАНА\n" + p.x + " × " + p.y + " px");
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
