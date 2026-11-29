package com.kemtiz.droid;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.LinkedHashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int REQUEST_SCREEN_CAPTURE = 7001;
    private static final int NAV_HOME=0, NAV_CONNECT=1, NAV_SETTINGS=2, NAV_LOG=3;
    private static final int SET_TRADE=0, SET_COORDS=1, SET_DELAYS=2;
    private static TextView logView;
    private LinearLayout root, header, content, bottomNav;
    private final Map<String,EditText> inputs = new LinkedHashMap<>();
    private int currentPage=NAV_HOME, settingsPage=SET_TRADE;

    private final int bg=0xff0b1220, panel=0xff151f30, panel2=0xff1c2a40;
    private final int accent=0xff54d6a0, text=0xfff2f6fc, muted=0xff9eacc0;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        migrateOldDefaults();
        buildShell();
        showPage(NAV_HOME);
    }


    private void migrateOldDefaults() {
        android.content.SharedPreferences p=getSharedPreferences("kemtiz",0);
        android.content.SharedPreferences.Editor e=p.edit();
        replaceIfOld(e,p,"screen_width","1640","1600");
        replaceIfOld(e,p,"screen_height","720","900");
        replaceIfOld(e,p,"request","1229,110,1332,134","1217,102,1347,136");
        replaceIfOld(e,p,"minimum","706,368,831,396","650,390,875,460");
        replaceIfOld(e,p,"minimum","755,396,965,464","650,390,875,460");
        replaceIfOld(e,p,"balance","1419,26,1519,53","1404,21,1544,55");
        replaceIfOld(e,p,"open_order","1493,129","1474,124");
        replaceIfOld(e,p,"confirm","792,606","900,665");
        replaceIfOld(e,p,"cancel","1509,198","1467,198");
        replaceIfOld(e,p,"price_input","767,383","760,425");
        replaceIfOld(e,p,"price_input","860,430","760,425");
        replaceIfOld(e,p,"close","1203,281","1345,320");
        replaceIfOld(e,p,"cancel_check","1509,198","1467,198");
        e.apply();
    }

    private void replaceIfOld(android.content.SharedPreferences.Editor editor,
                              android.content.SharedPreferences prefs,String key,String oldValue,String newValue) {
        if(oldValue.equals(prefs.getString(key,oldValue))) editor.putString(key,newValue);
    }

    private void buildShell() {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(bg);
        root.setPadding(dp(16),dp(12),dp(16),dp(8));
        header=new LinearLayout(this); header.setOrientation(LinearLayout.VERTICAL);
        TextView brand=label("KEMTIZ",25,text,true);
        TextView subtitle=label("DROID  •  MARKET AUTOMATION",10,muted,true);
        header.addView(brand); header.addView(subtitle);
        root.addView(header);
        View line=new View(this); line.setBackgroundColor(0xff29364b);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1)); lp.topMargin=dp(12);lp.bottomMargin=dp(8);root.addView(line,lp);
        content=new LinearLayout(this);content.setOrientation(1);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        bottomNav=new LinearLayout(this);bottomNav.setOrientation(LinearLayout.HORIZONTAL);bottomNav.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams navlp=new LinearLayout.LayoutParams(-1,dp(58));navlp.topMargin=dp(8);root.addView(bottomNav,navlp);
        setContentView(root);
        addNav("Главная",NAV_HOME);addNav("Подключение",NAV_CONNECT);addNav("Настройки",NAV_SETTINGS);addNav("Журнал",NAV_LOG);
    }

    private void addNav(String name,int page) {
        TextView b=label(name,11,muted,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(4),0,dp(4),0);
        b.setOnClickListener(v->{saveIfNeeded();showPage(page);});
        bottomNav.addView(b,new LinearLayout.LayoutParams(0,-1,1));
    }

    private void showPage(int page) {
        currentPage=page;content.removeAllViews();inputs.clear();
        for(int i=0;i<bottomNav.getChildCount();i++) {
            TextView item=(TextView)bottomNav.getChildAt(i);
            item.setTextColor(i==page?accent:muted);
            item.setBackground(i==page?rounded(panel2,dp(12)):null);
        }
        if(page==NAV_HOME) buildHome();
        else if(page==NAV_CONNECT) buildConnection();
        else if(page==NAV_SETTINGS) buildSettings();
        else buildLog();
    }

    private void buildHome() {
        addText(content,"Панель управления",21,text,true);
        addText(content,"Управляй KEMTIZ с одного экрана",12,muted,false);
        LinearLayout status=card(content);
        addText(status,"СОСТОЯНИЕ ПРИЛОЖЕНИЯ",10,muted,true);
        addText(status,"Готов к запуску",18,accent,true);
        addText(status,"Перед стартом проверь доступность и захват экрана.",12,muted,false);
        addAction(status,"ОТКРЫТЬ ПЛАВАЮЩЕЕ ОКНО KEMTIZ",accent,v->{save();if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));logLine("Разреши отображение поверх других окон, затем снова нажми кнопку.");return;}Intent i=new Intent(this,OverlayControlService.class);i.setAction("show");startService(i);if(!KemtizAccessibilityService.isScreenCaptureReady()){startActivity(new Intent(this,CapturePermissionActivity.class));}});
        addText(status,"Торговый цикл запускается только кнопкой СТАРТ в плавающем окне.",11,muted,false);
        LinearLayout quick=card(content);
        addText(quick,"БЫСТРЫЕ ДЕЙСТВИЯ",10,muted,true);
        addAction(quick,"Проверить OCR",0xff293b55,v->testOcr());
        addAction(quick,"Открыть настройки",0xff293b55,v->showPage(NAV_SETTINGS));
        addAction(quick,"Настроить подключение",0xff293b55,v->showPage(NAV_CONNECT));
        LinearLayout info=card(content);
        addText(info,"Перед первой торговлей",14,text,true);
        addText(info,"1. Включи службу доступности.\n2. Разреши захват экрана.\n3. Проверь OCR и координаты.\n4. Только после проверки запускай мониторинг.",12,muted,false);
    }

    private void buildConnection() {
        addText(content,"Подключение",21,text,true);
        addText(content,"Настройка разрешений для телефона и BlueStacks",12,muted,false);
        LinearLayout a=card(content);
        addText(a,"01  СЛУЖБА ДОСТУПНОСТИ",11,accent,true);
        addText(a,"Нужна для нажатий и вставки цены.",13,text,false);
        addAction(a,"Открыть настройки доступности",accent,v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        LinearLayout b=card(content);
        addText(b,"02  ЗАХВАТ ЭКРАНА",11,accent,true);
        addText(b,"Теперь системное окно разрешения будет появляться автоматически при первом нажатии СТАРТ в плавающем окне. Отдельно открывать его здесь не нужно.",13,text,false);
        LinearLayout d=card(content);
        addText(d,"03  ПОВЕРХ ДРУГИХ ОКОН",11,accent,true);
        addText(d,"Дополнительное разрешение для будущих плавающих элементов.",13,text,false);
        addAction(d,"Открыть разрешение поверх окон",0xff293b55,v->{if(Build.VERSION.SDK_INT>=23)startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));});
        LinearLayout e=card(content);
        addText(e,"04  ПРОВЕРКА",11,accent,true);
        addText(e,"После выдачи разрешений проверь, что распознавание видит текст игры.",13,text,false);
        addAction(e,"Запустить тест OCR",0xff293b55,v->testOcr());
    }

    private void buildSettings() {
        addText(content,"Настройки",21,text,true);
        addText(content,"Параметры разделены по назначению",12,muted,false);
        LinearLayout tabs=new LinearLayout(this);tabs.setOrientation(LinearLayout.HORIZONTAL);
        addTab(tabs,"Торговля",SET_TRADE);addTab(tabs,"Координаты",SET_COORDS);addTab(tabs,"Задержки",SET_DELAYS);
        content.addView(tabs,new LinearLayout.LayoutParams(-1,dp(44)));
        LinearLayout form=card(content);
        if(settingsPage==SET_TRADE) {
            addText(form,"ТОРГОВЫЕ ПРАВИЛА",11,accent,true);
            field(form,"increment_gold","Шаг повышения цены (G)","0.02",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field(form,"safe_zone_gold","Минимальный запас до минимума (G)","0.10",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field(form,"commission_rate","Комиссия (0.20 = 20%)","0.20",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field(form,"max_repeat_orders","Максимум попыток","2",InputType.TYPE_CLASS_NUMBER);
            field(form,"max_spend_extra_gold","Допуск расхода сверх цены (G)","0.10",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            addText(form,"ПРОВЕРКА ПРИ ЗАПУСКЕ",11,accent,true);
            addText(form,"KEMTIZ выставляет реальную заявку 0.03 G. Перед подтверждением проверяет введённую цену, после отправки проверяет строку вашей заявки и кнопку «Отмена». Если проверка не проходит — останавливается. Заявка 0.03 G остаётся активной, пока её не заменит следующая заявка или пока вы не отмените её.",11,muted,false);
            addText(form,"РЕЖИМ ВВОДА ЦЕНЫ",11,accent,true);
            addText(form,"Телефон открывает экранную клавиатуру и вставляет цену. BlueStacks использует прямую команду вставки из буфера (аналог Ctrl+V).",11,muted,false);
            RadioGroup inputMode=new RadioGroup(this);
            inputMode.setOrientation(RadioGroup.VERTICAL);
            RadioButton phoneMode=new RadioButton(this);phoneMode.setId(1001);phoneMode.setText("Телефон — клавиатура + вставка");phoneMode.setTextColor(text);
            RadioButton pcMode=new RadioButton(this);pcMode.setId(1002);pcMode.setText("BlueStacks — вставка Ctrl+V");pcMode.setTextColor(text);
            inputMode.addView(phoneMode);inputMode.addView(pcMode);
            String selectedMode=getSharedPreferences("kemtiz",0).getString("input_mode","phone");
            phoneMode.setChecked(!"pc".equals(selectedMode));pcMode.setChecked("pc".equals(selectedMode));
            inputMode.setOnCheckedChangeListener((group,checkedId)->getSharedPreferences("kemtiz",0).edit()
                    .putString("input_mode",checkedId==pcMode.getId()?"pc":"phone").apply());
            form.addView(inputMode);
            addText(form,"Проверяй эти значения перед запуском автоматизации.",11,muted,false);
        } else if(settingsPage==SET_COORDS) {
            addText(form,"РАЗМЕР ЭКРАНА",11,accent,true);
            field(form,"screen_width","Базовая ширина","1600",InputType.TYPE_CLASS_NUMBER);
            field(form,"screen_height","Базовая высота","900",InputType.TYPE_CLASS_NUMBER);
            field(form,"cancel_white_threshold","Порог белого маркера отмены (0–255)","230",InputType.TYPE_CLASS_NUMBER);
            field(form,"error_white_threshold","Порог белого маркера ошибки (0–255)","230",InputType.TYPE_CLASS_NUMBER);
            addText(form,"OCR-ОБЛАСТИ  •  X1,Y1,X2,Y2",11,accent,true);
            field(form,"request","Область цены заявки","1217,102,1347,136",InputType.TYPE_CLASS_TEXT);
            field(form,"own_request","Область моей заявки","1217,165,1347,195",InputType.TYPE_CLASS_TEXT);
            field(form,"minimum","Область минимальной цены","650,390,875,460",InputType.TYPE_CLASS_TEXT);
            field(form,"balance","Область баланса","1404,21,1544,55",InputType.TYPE_CLASS_TEXT);
            addText(form,"ТОЧКИ НАЖАТИЙ  •  X,Y",11,accent,true);
            field(form,"open_order","Кнопка «Заказать» на рынке","1474,124",InputType.TYPE_CLASS_TEXT);
            field(form,"confirm","Подтвердить заявку","900,665",InputType.TYPE_CLASS_TEXT);
            field(form,"cancel","Отменить заявку","1467,198",InputType.TYPE_CLASS_TEXT);
            field(form,"price_input","Поле ввода цены","760,425",InputType.TYPE_CLASS_TEXT);
            field(form,"close","Крестик окна заявки","1345,320",InputType.TYPE_CLASS_TEXT);
            field(form,"cancel_check","Точка проверки маркера","1467,198",InputType.TYPE_CLASS_TEXT);
        } else {
            addText(form,"ТАЙМИНГИ  •  МИЛЛИСЕКУНДЫ",11,accent,true);
            field(form,"order_cancel_wait_ms","Ожидание до отмены заявки","1500",InputType.TYPE_CLASS_NUMBER);
            field(form,"repeat_after_cancel_wait_ms","Пауза перед повторной попыткой","500",InputType.TYPE_CLASS_NUMBER);
            field(form,"cancel_retry_interval_ms","Интервал повторной отмены","300",InputType.TYPE_CLASS_NUMBER);
            field(form,"open_order_delay_ms","После открытия окна","200",InputType.TYPE_CLASS_NUMBER);
            field(form,"refresh_gap_ms","Пауза между закрытиями","300",InputType.TYPE_CLASS_NUMBER);
            field(form,"after_refresh_wait_ms","После обновления окна","1200",InputType.TYPE_CLASS_NUMBER);
            field(form,"balance_check_interval_ms","Интервал проверки баланса","250",InputType.TYPE_CLASS_NUMBER);
            field(form,"keyboard_delay_ms","Ожидание поля ввода","1000",InputType.TYPE_CLASS_NUMBER);
            field(form,"before_paste_delay_ms","Перед вставкой цены","300",InputType.TYPE_CLASS_NUMBER);
            field(form,"after_paste_delay_ms","После вставки цены","300",InputType.TYPE_CLASS_NUMBER);
            field(form,"after_confirm_delay_ms","После подтверждения","300",InputType.TYPE_CLASS_NUMBER);
            field(form,"refresh_interval_ms","Обновление рынка","10000",InputType.TYPE_CLASS_NUMBER);
            field(form,"loop_delay_ms","Интервал OCR-мониторинга","350",InputType.TYPE_CLASS_NUMBER);
        }
        addAction(form,"СОХРАНИТЬ ИЗМЕНЕНИЯ",accent,v->save());
    }

    private void addTab(LinearLayout tabs,String name,int tab) {
        TextView t=label(name,11,settingsPage==tab?accent:muted,true);t.setGravity(Gravity.CENTER);
        t.setBackground(rounded(settingsPage==tab?panel2:panel,dp(10)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(40),1);p.setMargins(dp(2),0,dp(2),0);tabs.addView(t,p);
        t.setOnClickListener(v->{save();settingsPage=tab;showPage(NAV_SETTINGS);});
    }

    private void buildLog() {
        addText(content,"Журнал событий",21,text,true);
        addText(content,"Сообщения OCR и торгового цикла",12,muted,false);
        LinearLayout panel=card(content);
        logView=new TextView(this);logView.setTextColor(0xffbcebd7);logView.setTextSize(12);logView.setTextIsSelectable(true);
        logView.setText(getSharedPreferences("kemtiz_log",0).getString("entries","Пока нет событий.\n"));
        ScrollView s=new ScrollView(this);s.setBackground(rounded(0xff08101d,dp(12)));s.setPadding(dp(10),dp(10),dp(10),dp(10));s.addView(logView);
        panel.addView(s,new LinearLayout.LayoutParams(-1,dp(320)));
        addAction(panel,"Очистить журнал",0xff293b55,v->{logView.setText("");getSharedPreferences("kemtiz_log",0).edit().putString("entries","").apply();});
    }

    private void testOcr() {
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){logLine("Служба доступности выключена");return;}
        a.capture(new KemtizAccessibilityService.OcrCallback(){
            public void success(String t){logLine("OCR TEST: "+t);}
            public void failure(String e){logLine(e);}
        });
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_SCREEN_CAPTURE) {
            if(resultCode==RESULT_OK&&data!=null) {
                MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
                MediaProjection projection=manager.getMediaProjection(resultCode,data);
                KemtizAccessibilityService.startScreenCapture(projection,this);
                logLine("Захват экрана разрешён.");
            } else logLine("Разрешение на захват экрана не выдано.");
        }
    }

    private void field(LinearLayout parent,String key,String caption,String value,int type) {
        addText(parent,caption,12,muted,false);
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(14);e.setTextColor(text);e.setHintTextColor(muted);
        e.setInputType(type);e.setText(getSharedPreferences("kemtiz",0).getString(key,value));
        e.setPadding(dp(12),0,dp(12),0);e.setBackground(rounded(0xff0d1727,dp(9)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(44));p.topMargin=dp(5);p.bottomMargin=dp(12);parent.addView(e,p);inputs.put(key,e);
    }

    private void saveIfNeeded(){if(currentPage==NAV_SETTINGS)save();}
    private void save(){
        android.content.SharedPreferences.Editor editor=getSharedPreferences("kemtiz",0).edit();
        for(Map.Entry<String,EditText> entry:inputs.entrySet())editor.putString(entry.getKey(),entry.getValue().getText().toString().trim());
        editor.apply();logLine("Настройки сохранены");
    }

    public static void logLine(String message) {
        if(logView!=null)logView.post(()->{
            logView.append("• "+message+"\n");
            if(logView.length()>12000)logView.setText(logView.getText().subSequence(logView.length()-9000,logView.length()));
            logView.invalidate();
        });
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(14),dp(14),dp(14),dp(14));c.setBackground(rounded(panel,dp(16)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);p.bottomMargin=dp(8);parent.addView(c,p);return c;
    }
    private void addAction(LinearLayout parent,String title,int color,View.OnClickListener action) {
        TextView b=label(title,13,bg,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setBackground(rounded(color,dp(11)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);parent.addView(b,p);b.setOnClickListener(action);
    }
    private void addText(LinearLayout parent,String value,int size,int color,boolean bold) {
        TextView t=label(value,size,color,bold);t.setPadding(0,dp(4),0,dp(4));parent.addView(t);
    }
    private TextView label(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private GradientDrawable rounded(int color,int radius) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    private int dp(int value){return (int)(value*getResources().getDisplayMetrics().density+0.5f);}
}
