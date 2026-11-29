package com.kemtiz.droid;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.LinkedHashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int REQ_OVERLAY=7002, HOME=0, CONNECT=1, SETTINGS=2, LOG=3, TRADE=0, DELAYS=1;
    private static TextView logView;
    private static android.content.Context appContext;
    private LinearLayout content, nav;
    private final Map<String,EditText> fields=new LinkedHashMap<>();
    private int page=HOME, settingsTab=TRADE;
    private final int bg=0xff0a1220, panel=0xff141f30, panel2=0xff1d2b40, accent=0xff55d6a5, fg=0xfff3f6fb, muted=0xff9aaac0;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b); appContext=getApplicationContext();
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        removeLegacyCoordinateSettings(); buildShell(); showPage(HOME);
    }
    private void removeLegacyCoordinateSettings() {
        getSharedPreferences("kemtiz",0).edit().remove("screen_width").remove("screen_height")
            .remove("request").remove("own_request").remove("minimum").remove("balance")
            .remove("open_order").remove("confirm").remove("cancel").remove("price_input")
            .remove("close").remove("cancel_check").remove("error_point").apply();
    }
    private void buildShell() {
        LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(bg); root.setPadding(dp(8),dp(7),dp(8),dp(4));
        LinearLayout header=new LinearLayout(this); header.setOrientation(1);
        header.addView(text("KEMTIZ",20,fg,true)); header.addView(text("DROID  •  MARKET AUTOMATION",9,muted,true)); root.addView(header);
        View divider=new View(this); divider.setBackgroundColor(0xff29374b);
        LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(-1,dp(1)); dl.topMargin=dp(6);dl.bottomMargin=dp(5);root.addView(divider,dl);
        content=new LinearLayout(this);content.setOrientation(1);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=new LinearLayout(this);nav.setOrientation(0);nav.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nl=new LinearLayout.LayoutParams(-1,dp(36));nl.topMargin=dp(8);root.addView(nav,nl);
        setContentView(root); addNav("Главная",HOME);addNav("Доступ",CONNECT);addNav("Настройки",SETTINGS);addNav("Журнал",LOG);
    }
    private void addNav(String name,int target) {
        TextView item=text(name,10,muted,true);item.setGravity(Gravity.CENTER);item.setPadding(dp(3),0,dp(3),0);
        item.setOnClickListener(v->{saveIfNeeded();showPage(target);});nav.addView(item,new LinearLayout.LayoutParams(0,-1,1));
    }
    private void showPage(int target) {
        page=target;fields.clear();content.removeAllViews();
        for(int i=0;i<nav.getChildCount();i++){TextView v=(TextView)nav.getChildAt(i);v.setTextColor(i==target?accent:muted);v.setBackground(i==target?rounded(panel2,dp(12)):null);}
        if(target==HOME)homePage();else if(target==CONNECT)connectPage();else if(target==SETTINGS)settingsPage();else logPage();
    }
    private void homePage() {
        heading("Панель управления","Запускай KEMTIZ и следи за состоянием");
        LinearLayout c=card();add(c,"СОСТОЯНИЕ",10,muted,true);add(c,"Готов к работе",16,accent,true);
        add(c,"Открой плавающее окно. Системное разрешение захвата экрана появится сразу при его открытии — не нужно ждать нажатия «Старт».",12,muted,false);
        action(c,"ОТКРЫТЬ ПЛАВАЮЩЕЕ ОКНО",accent,v->openFloatingWindow());
        LinearLayout quick=card();add(quick,"БЫСТРЫЕ ДЕЙСТВИЯ",10,muted,true);
        action(quick,"Проверить захват и OCR",0xff30445e,v->testOcr());action(quick,"Открыть настройки",0xff30445e,v->showPage(SETTINGS));
        LinearLayout note=card();add(note,"Как запускать",14,fg,true);
        add(note,"1. Открой плавающее окно — появится запрос захвата экрана.\n2. Разреши KEMTIZ доступность в разделе «Доступ».\n3. Открой рынок нужного скина.\n4. Нажми «Старт» в плавающем окне.",12,muted,false);
    }
    private void openFloatingWindow() {
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)) {
            logLine("Нужно разрешение «Поверх других окон».");
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),REQ_OVERLAY);return;
        }
        showFloatingAndRequestCapture();
    }
    private void showFloatingAndRequestCapture() {
        try {
            Intent overlay=new Intent(this,OverlayControlService.class);overlay.setAction("show");if(Build.VERSION.SDK_INT>=26)startForegroundService(overlay);else startService(overlay);
            logLine("Плавающее окно открыто. Запрашиваю захват экрана.");
            if(!KemtizAccessibilityService.isScreenCaptureReady())new Handler(Looper.getMainLooper()).postDelayed(()->{
                if(!isFinishing())try{startActivity(new Intent(this,CapturePermissionActivity.class));}
                catch(Exception e){logLine("Не удалось открыть запрос захвата: "+e.getMessage());}
            },350); else logLine("Захват экрана уже разрешён.");
        } catch(Exception e){logLine("Не удалось открыть плавающее окно: "+e.getClass().getSimpleName()+" "+e.getMessage());}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQ_OVERLAY){if(Build.VERSION.SDK_INT<23||Settings.canDrawOverlays(this))showFloatingAndRequestCapture();else logLine("Разрешение поверх окон не выдано.");}
    }
    private void connectPage() {
        heading("Подключение","Системные разрешения и проверка захвата");
        LinearLayout a=card();add(a,"01  СЛУЖБА ДОСТУПНОСТИ",11,accent,true);
        add(a,KemtizAccessibilityService.active!=null?"Служба подключена":"Служба пока не подключена",14,KemtizAccessibilityService.active!=null?accent:fg,true);
        add(a,"Нужна для нажатий по интерфейсу игры и вставки цены.",12,muted,false);
        action(a,"ОТКРЫТЬ НАСТРОЙКИ ДОСТУПНОСТИ",0xff30445e,v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        LinearLayout b=card();add(b,"02  ЗАХВАТ ЭКРАНА",11,accent,true);
        add(b,KemtizAccessibilityService.isScreenCaptureReady()?"Захват экрана активен":"Захват ещё не разрешён",14,KemtizAccessibilityService.isScreenCaptureReady()?accent:fg,true);
        add(b,"Разрешение запрашивается автоматически при открытии плавающего окна. Если отказал — нажми повторить.",12,muted,false);
        action(b,"ПОВТОРИТЬ ЗАПРОС ЗАХВАТА",accent,v->{if(!KemtizAccessibilityService.isScreenCaptureReady())startActivity(new Intent(this,CapturePermissionActivity.class));else logLine("Захват экрана уже активен.");});
        LinearLayout d=card();add(d,"03  ПОВЕРХ ДРУГИХ ОКОН",11,accent,true);
        action(d,"ПРОВЕРИТЬ РАЗРЕШЕНИЕ",0xff30445e,v->{if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this))startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));else logLine("Разрешение поверх окон включено.");});
    }
    private void settingsPage() {
        heading("Настройки","Только параметры торговли и ввода — координаты определяются автоматически");
        LinearLayout tabs=new LinearLayout(this);tabs.setOrientation(0);tab(tabs,"Торговля",TRADE);tab(tabs,"Задержки",DELAYS);
        content.addView(tabs,new LinearLayout.LayoutParams(-1,dp(44)));LinearLayout c=card();
        if(settingsTab==TRADE) {
            add(c,"ПРАВИЛА ТОРГОВЛИ",11,accent,true);
            field(c,"increment_gold","Шаг повышения цены (G)","0.02",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field(c,"safe_zone_gold","Минимальный запас до минимума (G)","0.10",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field(c,"commission_rate","Комиссия (0.20 = 20%)","0.20",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field(c,"max_repeat_orders","Максимум попыток","2",InputType.TYPE_CLASS_NUMBER);
            field(c,"max_spend_extra_gold","Допуск расхода сверх цены (G)","0.10",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            add(c,"РЕЖИМ ВСТАВКИ ЦЕНЫ",11,accent,true);
            add(c,"Телефон: фокусирует поле, ждёт появления экранной клавиатуры и вставляет из буфера. BlueStacks: выделяет старое значение и выполняет прямую вставку — аналог Ctrl+V.",11,muted,false);
            RadioGroup group=new RadioGroup(this);group.setOrientation(1);
            RadioButton phone=new RadioButton(this);phone.setId(101);phone.setText("Телефон — открыть клавиатуру и вставить");phone.setTextColor(fg);
            RadioButton pc=new RadioButton(this);pc.setId(102);pc.setText("BlueStacks — прямая вставка (Ctrl+V)");pc.setTextColor(fg);
            group.addView(phone);group.addView(pc);
            String mode=getSharedPreferences("kemtiz",0).getString("input_mode","phone");phone.setChecked(!"pc".equals(mode));pc.setChecked("pc".equals(mode));
            group.setOnCheckedChangeListener((g,id)->getSharedPreferences("kemtiz",0).edit().putString("input_mode",id==102?"pc":"phone").apply());c.addView(group);
            add(c,"ПРОВЕРКА ПРИ ЗАПУСКЕ",11,accent,true);
            add(c,"Перед торговлей приложение вводит 0.03 G, проверяет значение до отправки, затем ищет собственную заявку и кнопку «Отмена». Если не может подтвердить результат, останавливается. Это реальная заявка.",11,muted,false);
        } else {
            add(c,"ЗАДЕРЖКИ  •  МИЛЛИСЕКУНДЫ",11,accent,true);
            field(c,"order_cancel_wait_ms","Ожидание до отмены заявки","1500",InputType.TYPE_CLASS_NUMBER);
            field(c,"repeat_after_cancel_wait_ms","Пауза перед повторной попыткой","500",InputType.TYPE_CLASS_NUMBER);
            field(c,"cancel_retry_interval_ms","Интервал повторной отмены","300",InputType.TYPE_CLASS_NUMBER);
            field(c,"open_order_delay_ms","После открытия окна рынка","250",InputType.TYPE_CLASS_NUMBER);
            field(c,"refresh_gap_ms","Пауза между закрытиями окна","300",InputType.TYPE_CLASS_NUMBER);
            field(c,"after_refresh_wait_ms","После обновления окна","850",InputType.TYPE_CLASS_NUMBER);
            field(c,"balance_check_interval_ms","Интервал проверки баланса","180",InputType.TYPE_CLASS_NUMBER);
            field(c,"keyboard_delay_ms","Ожидание клавиатуры","450",InputType.TYPE_CLASS_NUMBER);
            field(c,"after_confirm_delay_ms","После подтверждения","200",InputType.TYPE_CLASS_NUMBER);
            field(c,"refresh_interval_ms","Обновление рынка","10000",InputType.TYPE_CLASS_NUMBER);
            field(c,"loop_delay_ms","Интервал OCR-мониторинга","250",InputType.TYPE_CLASS_NUMBER);
            add(c,"Автопоиск интерфейса ограничен 30 секундами. Если элементы не найдены, приложение остановится.",11,muted,false);
        }
        action(c,"СОХРАНИТЬ НАСТРОЙКИ",accent,v->save());
    }
    private void tab(LinearLayout row,String label,int value) {
        TextView t=text(label,11,settingsTab==value?accent:muted,true);t.setGravity(Gravity.CENTER);t.setBackground(rounded(settingsTab==value?panel2:panel,dp(10)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(40),1);p.setMargins(dp(2),0,dp(2),0);row.addView(t,p);
        t.setOnClickListener(v->{save();settingsTab=value;showPage(SETTINGS);});
    }
    private void logPage() {
        heading("Журнал","Состояние автопоиска, OCR и торгового цикла");LinearLayout c=card();
        logView=text("",12,0xffbcebd7,false);logView.setTextIsSelectable(true);
        logView.setText(getSharedPreferences("kemtiz_log",0).getString("entries","Пока нет событий.\n"));
        ScrollView s=new ScrollView(this);s.setBackground(rounded(0xff08101d,dp(12)));s.setPadding(dp(10),dp(10),dp(10),dp(10));s.addView(logView);
        c.addView(s,new LinearLayout.LayoutParams(-1,dp(300)));
        action(c,"ОЧИСТИТЬ ЖУРНАЛ",0xff30445e,v->{logView.setText("");getSharedPreferences("kemtiz_log",0).edit().putString("entries","").apply();});
    }
    private void testOcr() {
        KemtizAccessibilityService service=KemtizAccessibilityService.active;
        if(service==null){logLine("Служба доступности не подключена.");return;}
        if(!KemtizAccessibilityService.isScreenCaptureReady()){logLine("Сначала открой плавающее окно и подтверди захват экрана.");return;}
        service.capture(new KemtizAccessibilityService.OcrCallback(){public void success(String value){logLine("OCR TEST: "+value);}public void failure(String error){logLine("OCR TEST ERROR: "+error);}});
    }
    private void heading(String title,String subtitle){add(content,title,16,fg,true);add(content,subtitle,10,muted,false);}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(4),dp(4),dp(4),dp(4));c.setBackground(rounded(panel,dp(16)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(2);p.bottomMargin=dp(2);content.addView(c,p);return c;}
    private void add(LinearLayout parent,String value,int size,int color,boolean bold){TextView t=text(value,size,color,bold);t.setPadding(0,dp(1),0,dp(1));parent.addView(t);}
    private void action(LinearLayout parent,String label,int color,View.OnClickListener listener){TextView b=text(label,10,bg,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(4),dp(3),dp(4),dp(3));b.setBackground(rounded(color,dp(11)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(2);parent.addView(b,p);b.setOnClickListener(listener);}
    private void field(LinearLayout parent,String key,String label,String fallback,int type){add(parent,label,12,muted,false);EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(12);e.setTextColor(fg);e.setInputType(type);e.setText(getSharedPreferences("kemtiz",0).getString(key,fallback));e.setPadding(dp(12),0,dp(12),0);e.setBackground(rounded(0xff0c1727,dp(9)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(29));p.topMargin=dp(2);p.bottomMargin=dp(5);parent.addView(e,p);fields.put(key,e);}
    private void saveIfNeeded(){if(page==SETTINGS)save();}
    private void save(){android.content.SharedPreferences.Editor e=getSharedPreferences("kemtiz",0).edit();for(Map.Entry<String,EditText> item:fields.entrySet())e.putString(item.getKey(),item.getValue().getText().toString().trim());e.apply();logLine("Настройки сохранены.");}
    public static void logLine(String message){
        String line="• "+message+"\n";
        if(appContext!=null){android.content.SharedPreferences p=appContext.getSharedPreferences("kemtiz_log",0);String next=p.getString("entries","")+line;if(next.length()>14000)next=next.substring(next.length()-10000);p.edit().putString("entries",next).apply();}
        if(logView!=null)logView.post(()->{logView.append(line);if(logView.length()>14000)logView.setText(logView.getText().subSequence(logView.length()-10000,logView.length()));});
    }
    private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(Math.max(8f,size*0.80f));t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private int dp(int value){return (int)(value*0.67f*getResources().getDisplayMetrics().density+0.5f);}
}