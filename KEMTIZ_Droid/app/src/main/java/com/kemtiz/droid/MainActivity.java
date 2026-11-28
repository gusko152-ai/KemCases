package com.kemtiz.droid;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import java.util.LinkedHashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int REQUEST_SCREEN_CAPTURE = 7001;
    private static TextView log;
    private final Map<String,EditText> inputs=new LinkedHashMap<>();
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff101827);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(14,12,14,12);root.setBackgroundColor(0xfff3f5f9);
        TextView title=new TextView(this);title.setText("KEMTIZ DROID");title.setTextSize(25);title.setTextColor(0xff101827);root.addView(title);
        TextView sub=new TextView(this);sub.setText("Android APK • BlueStacks • OCR • настройки координат и задержек");sub.setTextSize(12);root.addView(sub);
        addButton(root,"ВКЛЮЧИТЬ СЛУЖБУ ДОСТУПНОСТИ",v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addButton(root,"РАЗРЕШЕНИЕ ПОВЕРХ ОКОН",v->{if(Build.VERSION.SDK_INT>=23)startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));});
        addButton(root,"СОХРАНИТЬ НАСТРОЙКИ",v->save());
        addButton(root,"РАЗРЕШИТЬ ЗАХВАТ ЭКРАНА (НУЖНО ДЛЯ NOUGAT)",v->{
            MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(manager.createScreenCaptureIntent(),REQUEST_SCREEN_CAPTURE);
        });
        addButton(root,"ТЕСТ СКРИНШОТА И OCR",v->{KemtizAccessibilityService a=KemtizAccessibilityService.active;if(a==null){logLine("Служба доступности выключена");return;}a.capture(new KemtizAccessibilityService.OcrCallback(){public void success(String t){logLine("OCR TEST: "+t);}public void failure(String e){logLine(e);}});});
        addButton(root,"▶ ЗАПУСТИТЬ МОНИТОРИНГ",v->{save();startService(new Intent(this,AutomationService.class));});
        addButton(root,"■ ОСТАНОВИТЬ",v->{Intent i=new Intent(this,AutomationService.class);i.setAction("stop");startService(i);});
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(1);
        section(body,"РАЗМЕР ЭКРАНА И КООРДИНАТЫ");
        field(body,"screen_width","Базовая ширина экрана","1640");
        field(body,"screen_height","Базовая высота экрана","720");
        field(body,"cancel_white_threshold","Порог белого маркера отмены (0–255)","230");
        field(body,"error_white_threshold","Порог белого маркера ошибки (0–255)","230");
        section(body,"КООРДИНАТЫ — области: X1,Y1,X2,Y2; точки: X,Y");
        field(body,"request","S1–S2: область цены заявки","1279,113,1366,143");
        field(body,"minimum","S3–S4: область минимальной цены","738,279,837,309");
        field(body,"balance","S5–S6: область баланса","1457,25,1556,57");
        field(body,"open_order","S7: открыть окно","1493,129");
        field(body,"confirm","S9: подтвердить","826,494");
        field(body,"cancel","S10: отменить","1509,198");
        field(body,"price_input","S12: поле ввода цены","786,300");
        field(body,"close","CLOSE: закрыть окно","1232,185");
        field(body,"cancel_check","CANCEL_CHECK: точка маркера","1509,198");
        section(body,"ЗАДЕРЖКИ (мс)");
        field(body,"order_cancel_wait_ms","Ожидание до отмены заявки","1500");
        field(body,"repeat_after_cancel_wait_ms","Пауза перед второй попыткой","500");
        field(body,"cancel_retry_interval_ms","Интервал повторной отмены","300");
        field(body,"open_order_delay_ms","После открытия окна","200");
        field(body,"refresh_gap_ms","Пауза между закрытиями","300");
        field(body,"after_refresh_wait_ms","После обновления окна","1200");
        field(body,"balance_check_interval_ms","Интервал проверки баланса","250");
        field(body,"max_repeat_orders","Максимум попыток","2");
        field(body,"keyboard_delay_ms","Ожидание поля ввода","1000");
        field(body,"before_paste_delay_ms","Перед вставкой","300");
        field(body,"after_paste_delay_ms","После вставки","300");
        field(body,"after_confirm_delay_ms","После подтверждения","300");
        field(body,"refresh_interval_ms","Обновление рынка","10000");
        field(body,"loop_delay_ms","Интервал OCR-мониторинга","350");
        field(body,"max_spend_extra_gold","Допуск расхода сверх цены (G)","0.10");
        section(body,"ТОРГОВЫЕ ПАРАМЕТРЫ");
        field(body,"increment_gold","Шаг повышения (G)","0.02");
        field(body,"safe_zone_gold","Безопасная зона (G)","0.10");
        field(body,"commission_rate","Комиссия (0.20 = 20%)","0.20");
        load();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        section(root,"ЖУРНАЛ");log=new TextView(this);log.setTextColor(0xffd1fae5);log.setTextSize(11);log.setPadding(8,8,8,8);log.setBackgroundColor(0xff101827);
        ScrollView logs=new ScrollView(this);logs.addView(log);root.addView(logs,new LinearLayout.LayoutParams(-1,105));setContentView(root);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_SCREEN_CAPTURE){
            if(resultCode==RESULT_OK && data!=null){
                MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
                MediaProjection projection=manager.getMediaProjection(resultCode,data);
                KemtizAccessibilityService.startScreenCapture(projection,this);
                logLine("Захват экрана разрешён. Теперь можно нажать «ТЕСТ СКРИНШОТА И OCR».");
            }else{
                logLine("Разрешение на захват экрана не выдано.");
            }
        }
    }
    private void addButton(LinearLayout p,String text,android.view.View.OnClickListener l){Button b=new Button(this);b.setText(text);b.setOnClickListener(l);p.addView(b);}
    private void section(LinearLayout p,String s){TextView t=new TextView(this);t.setText(s);t.setTextColor(0xff1d4ed8);t.setTextSize(14);t.setPadding(0,12,0,3);p.addView(t);}
    private void field(LinearLayout p,String key,String label,String value){TextView t=new TextView(this);t.setText(label);t.setTextColor(0xff374151);p.addView(t);EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_TEXT);e.setText(value);p.addView(e);inputs.put(key,e);}
    private void load(){android.content.SharedPreferences p=getSharedPreferences("kemtiz",0);for(Map.Entry<String,EditText> e:inputs.entrySet())e.getValue().setText(p.getString(e.getKey(),e.getValue().getText().toString()));}
    private void save(){android.content.SharedPreferences.Editor p=getSharedPreferences("kemtiz",0).edit();for(Map.Entry<String,EditText> e:inputs.entrySet())p.putString(e.getKey(),e.getValue().getText().toString());p.apply();logLine("Настройки сохранены");}
    public static void logLine(String s){if(log!=null)log.post(()->log.append("• "+s+"\n"));}
}