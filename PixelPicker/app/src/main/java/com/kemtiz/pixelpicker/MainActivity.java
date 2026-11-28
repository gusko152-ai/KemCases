package com.kemtiz.pixelpicker;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(0);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(22));
        root.setBackgroundColor(Color.rgb(17, 22, 32));

        TextView title = new TextView(this);
        title.setText("KEMTIZ\nPIXEL PICKER");
        title.setTextColor(Color.WHITE);
        title.setTextSize(27);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(10), 0, dp(18));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView info = new TextView(this);
        info.setText("Пипетка экранных координат\n\n1. Разреши показ поверх других окон.\n2. Запусти плавающую панель.\n3. В BlueStacks нажми «ВЫБРАТЬ ТОЧКУ».\n4. Коснись нужного места — приложение покажет X и Y в физических пикселях.\n\nКасание выбора перехватывается приложением и не нажимает кнопку игры.");
        info.setTextColor(Color.rgb(210, 218, 230));
        info.setTextSize(16);
        info.setLineSpacing(dp(4), 1f);
        root.addView(info, new LinearLayout.LayoutParams(-1, 0, 1));

        Button permission = makeButton("1. РАЗРЕШИТЬ ОКНО ПОВЕРХ ИГРЫ");
        permission.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } else Toast.makeText(this, "Разрешение уже выдано", Toast.LENGTH_SHORT).show();
        });
        root.addView(permission, buttonParams());

        Button start = makeButton("2. ЗАПУСТИТЬ ПИПЕТКУ");
        start.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Сначала выдай разрешение на окна поверх других приложений", Toast.LENGTH_LONG).show();
                return;
            }
            startService(new Intent(this, PixelOverlayService.class).setAction(PixelOverlayService.ACTION_START));
            Toast.makeText(this, "Панель запущена", Toast.LENGTH_SHORT).show();
            moveTaskToBack(true);
        });
        root.addView(start, buttonParams());

        Button stop = makeButton("ОСТАНОВИТЬ ПИПЕТКУ");
        stop.setOnClickListener(v -> startService(new Intent(this, PixelOverlayService.class).setAction(PixelOverlayService.ACTION_STOP)));
        root.addView(stop, buttonParams());

        setContentView(root);
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(14);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(42, 105, 190)));
        return b;
    }
    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(54));
        p.topMargin = dp(10);
        return p;
    }
}
