package com.kemtiz.droid;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Native KEMTIZ 1.9 automation loop.
 * Trading actions are driven by three cropped OCR regions and the configured cancel pixel.
 */
public class AutomationService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running = false;
    private boolean busy = false;
    private boolean initialized = false;
    private boolean orderActive = false;
    private boolean purchaseDetected = false;
    private boolean blockSameLevel = false;
    private boolean ownPriceGuard = false;
    private boolean waitingForCancel = false;
    private boolean repeatApproved = false;

    private float previousRequest = 0f;
    private float requestCandidate = 0f;
    private int requestStableCount = 0;
    private float minimumCandidate = 0f;
    private int minimumStableCount = 0;
    private float balanceCandidate = 0f;
    private int balanceStableCount = 0;
    private float minimumPrice = 0f;
    private float currentRequest = 0f;
    private float lockedPrice = 0f;
    private float lastOwnPrice = 0f;
    private float balanceBefore = 0f;
    private float balanceAfter = 0f;
    private float minimumAtCatch = 0f;
    private float blockedLevel = 0f;
    private int attempt = 0;
    private long lastRefresh = 0L;
    private long orderStarted = 0L;
    private long orderSubmitAt = 0L;
    private long probeSubmitAt = 0L;
    private boolean awaitingOrderAppearance = false;
    private long lastCancelTap = 0L;
    private int screenWidth = 1;
    private int screenHeight = 1;
    private int displayWidth = 1;
    private int displayHeight = 1;
    private int captureFailures = 0;
    private int scanAttempts = 0;
    private int ocrMissCount = 0;
    private int cancelThreshold = 230;
    private int errorThreshold = 230;
    private float marketOrderX, marketOrderY, cancelX, cancelY;
    private float confirmX, confirmY, inputX, inputY, closeX, closeY;
    private long calibrationStartedAt=0L;
    private boolean calibrationDone=false;
    private boolean probeVerified=false;
    private boolean calibrationCached=false;
    private static final long STARTUP_TIMEOUT_MS=30000L;

    private static final class Sample {
        float request, minimum, balance;
        int width, height;
        Bitmap frame;
        String requestText, minimumText, balanceText;
        boolean cancelMarker, errorPopup;
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && "stop".equals(intent.getAction())) {
            stopAutomation();
            return START_NOT_STICKY;
        }
        createNotification();
        if (!running) {
            running = true;
            loadConfig();
            log("KEMTIZ 1.9: запуск торгового цикла");
            KemtizAccessibilityService a = KemtizAccessibilityService.active;
            if (a == null) {
                log("ОШИБКА: включи службу специальных возможностей");
                stopAutomation();
                return START_NOT_STICKY;
            }
            calibrationStartedAt=System.currentTimeMillis();
            updateOverlayStatus("● ПОИСК КНОПОК (0/30 СЕК)");
            log("[CALIBRATION] Поиск элементов и проверочная заявка 0.03 G. Общий лимит 30 секунд.");
            calibrateStart();
        }
        return START_STICKY;
    }

    private void createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("kemtiz_run", "KEMTIZ", NotificationManager.IMPORTANCE_LOW));
            Notification n = new Notification.Builder(this, "kemtiz_run")
                    .setContentTitle("KEMTIZ Droid")
                    .setContentText("Автоматизация рынка активна")
                    .setSmallIcon(android.R.drawable.ic_media_play).build();
            startForeground(7, n);
        }
    }

    private void updateOverlayStatus(String value) {
        try {
            Intent statusIntent = new Intent(this, OverlayControlService.class);
            statusIntent.setAction("status");
            statusIntent.putExtra("status", value);
            startService(statusIntent);
        } catch (Exception ignored) { }
    }

    private void stopAutomation() {
        running = false;
        updateOverlayStatus("● ОСТАНОВЛЕН");
        busy = false;
        handler.removeCallbacksAndMessages(null);
        stopForeground(true);
        stopSelf();
        log("KEMTIZ остановлен");
    }

    private android.content.SharedPreferences prefs() {
        return getSharedPreferences("kemtiz", 0);
    }
    private String str(String key, String fallback) { return prefs().getString(key, fallback); }
    private int integer(String key, int fallback) {
        try { return Integer.parseInt(str(key, String.valueOf(fallback)).trim()); }
        catch (Exception e) { return fallback; }
    }
    private float decimal(String key, float fallback) {
        try { return Float.parseFloat(str(key, String.valueOf(fallback)).trim().replace(',', '.')); }
        catch (Exception e) { return fallback; }
    }
    private void loadConfig() {
        // Reuse verified screen geometry and tap targets from the previous successful startup.
        android.content.SharedPreferences saved=prefs();
        screenWidth=saved.getInt("cal_screen_width",1);screenHeight=saved.getInt("cal_screen_height",1);
        displayWidth=screenWidth;displayHeight=screenHeight;
        calibrationCached=saved.getBoolean("cal_ready",false)&&screenWidth>1&&screenHeight>1;
        marketOrderX=saved.getFloat("cal_order_x",0f);marketOrderY=saved.getFloat("cal_order_y",0f);
        inputX=saved.getFloat("cal_input_x",0f);inputY=saved.getFloat("cal_input_y",0f);
        confirmX=saved.getFloat("cal_confirm_x",0f);confirmY=saved.getFloat("cal_confirm_y",0f);
        cancelX=saved.getFloat("cal_cancel_x",0f);cancelY=saved.getFloat("cal_cancel_y",0f);
        closeX=saved.getFloat("cal_close_x",0f);closeY=saved.getFloat("cal_close_y",0f);
        if(!calibrationCached||marketOrderX<=0f||inputX<=0f){screenWidth=1;screenHeight=1;calibrationCached=false;}
        cancelThreshold=integer("cancel_white_threshold",230);
        errorThreshold=integer("error_white_threshold",230);
    }
    private void log(String s) {
        Log.i("KEMTIZ", s);
        MainActivity.logLine(s);
    }
    private void tap(String key, float defaultX, float defaultY) {
        KemtizAccessibilityService a = KemtizAccessibilityService.active;
        if (a == null) return;
        float[] p = point(str(key, defaultX + "," + defaultY), defaultX, defaultY);
        a.tapScaled(p[0], p[1], screenWidth, screenHeight, displayWidth, displayHeight);
    }
    private float[] point(String value, float dx, float dy) {
        try {
            String[] p = value.split(",");
            return new float[]{Float.parseFloat(p[0].trim()), Float.parseFloat(p[1].trim())};
        } catch (Exception e) { return new float[]{dx, dy}; }
    }
    private int[] rect(String key, String fallback) {
        String[] p=fallback.split(",");
        float sx=(float)Math.max(1,screenWidth)/1600f;
        float sy=(float)Math.max(1,screenHeight)/900f;
        return new int[]{Math.round(Integer.parseInt(p[0].trim())*sx),Math.round(Integer.parseInt(p[1].trim())*sy),
                Math.round(Integer.parseInt(p[2].trim())*sx),Math.round(Integer.parseInt(p[3].trim())*sy)};
    }
    private int[] scaledRect(int[] r, int w, int h) {
        float sx = (float)w / screenWidth, sy = (float)h / screenHeight;
        int l = Math.max(0, Math.min(w - 1, Math.round(r[0] * sx)));
        int t = Math.max(0, Math.min(h - 1, Math.round(r[1] * sy)));
        int rr = Math.max(l + 1, Math.min(w, Math.round(r[2] * sx)));
        int bb = Math.max(t + 1, Math.min(h, Math.round(r[3] * sy)));
        return new int[]{l, t, rr, bb};
    }
    private float[] scaledPoint(String key, float dx, float dy, int w, int h) {
        float[] p = point(str(key, dx + "," + dy), dx, dy);
        return new float[]{p[0] * w / screenWidth, p[1] * h / screenHeight};
    }
    private boolean whiteAt(Bitmap b, String key, float dx, float dy, int threshold) {
        try {
            float[] p = scaledPoint(key, dx, dy, b.getWidth(), b.getHeight());
            int x = Math.max(0, Math.min(b.getWidth() - 1, Math.round(p[0])));
            int y = Math.max(0, Math.min(b.getHeight() - 1, Math.round(p[1])));
            int c = b.getPixel(x, y);
            return Color.red(c) >= threshold && Color.green(c) >= threshold && Color.blue(c) >= threshold;
        } catch (Exception e) { return false; }
    }


    private void tapAt(float x,float y) {
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a!=null) a.tapScaled(x,y,screenWidth,screenHeight,displayWidth,displayHeight);
    }

    private float[] findColorCenter(Bitmap b,float nx1,float ny1,float nx2,float ny2,int type) {
        int l=Math.max(0,(int)(b.getWidth()*nx1)), t=Math.max(0,(int)(b.getHeight()*ny1));
        int r=Math.min(b.getWidth(),(int)(b.getWidth()*nx2)), bot=Math.min(b.getHeight(),(int)(b.getHeight()*ny2));
        int minX=r,minY=bot,maxX=l,maxY=t,count=0;
        for(int y=t;y<bot;y+=2) for(int x=l;x<r;x+=2) {
            int color=b.getPixel(x,y), red=Color.red(color), green=Color.green(color), blue=Color.blue(color);
            boolean ok= type==0 ? red>185&&green>75&&green<195&&blue<115&&red-green>35
                    : type==1 ? red>75&&red<195&&green>115&&blue>155&&blue>red*1.12&&blue>green*.98
                    : red>215&&green>215&&blue>215;
            if(ok){count++;minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);}
        }
        if(count<(type==2?5:35)||maxX-minX<(type==2?2:45)||maxY-minY<(type==2?2:12)) return null;
        return new float[]{(minX+maxX)/2f,(minY+maxY)/2f};
    }

    private int[] cropAround(float cx,float cy,float hw,float hh,int w,int h) {
        int l=Math.max(0,Math.min(w-2,Math.round(cx-hw))), t=Math.max(0,Math.min(h-2,Math.round(cy-hh)));
        int r=Math.max(l+1,Math.min(w,Math.round(cx+hw))), b=Math.max(t+1,Math.min(h,Math.round(cy+hh)));
        return new int[]{l,t,r,b};
    }

    private void calibrateStart() {
        if(!running||calibrationDone)return;
        if(System.currentTimeMillis()-calibrationStartedAt>STARTUP_TIMEOUT_MS){
            log("[CALIBRATION] Не удалось завершить подготовку за 30 секунд. Останавливаюсь без торговых действий.");
            stopAutomation(); updateOverlayStatus("● ОШИБКА ПОИСКА КНОПОК"); return;
        }
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){stopAutomation();return;}
        a.captureFrame(new KemtizAccessibilityService.FrameCallback(){
            @Override public void success(Bitmap frame){
                if(!running){frame.recycle();return;}
                if(screenWidth<=1||screenHeight<=1) {
                    screenWidth=frame.getWidth();screenHeight=frame.getHeight();
                    inputX=screenWidth*.54f;inputY=screenHeight*.48f;
                    marketOrderX=screenWidth*.92f;marketOrderY=screenHeight*.18f;
                    cancelX=screenWidth*.92f;cancelY=screenHeight*.25f;
                    confirmX=screenWidth*.57f;confirmY=screenHeight*.75f;
                    closeX=screenWidth*.82f;closeY=screenHeight*.36f;
                    log("[SCREEN] Автоматически определён экран "+screenWidth+"×"+screenHeight+" px.");
                }
                displayWidth=frame.getWidth(); displayHeight=frame.getHeight();
                float[] order=null;
                if(calibrationCached&&screenWidth>1&&screenHeight>1) {
                    float nx=marketOrderX/screenWidth,ny=marketOrderY/screenHeight;
                    order=findColorCenter(frame,Math.max(0f,nx-.075f),Math.max(0f,ny-.055f),Math.min(1f,nx+.075f),Math.min(1f,ny+.055f),0);
                    if(order!=null)log("[CALIBRATION] Использую сохранённое расположение кнопок.");
                }
                if(order==null)order=findColorCenter(frame,.76f,.10f,.995f,.29f,0);
                float[] close=findColorCenter(frame,.70f,.23f,.92f,.50f,2);
                if(order!=null){
                    marketOrderX=order[0]*screenWidth/frame.getWidth(); marketOrderY=order[1]*screenHeight/frame.getHeight();
                    float[] cancel=findColorCenter(frame,.74f,.16f,.995f,.36f,1);
                    if(cancel!=null){cancelX=cancel[0]*screenWidth/frame.getWidth();cancelY=cancel[1]*screenHeight/frame.getHeight();}
                    calibrationDone=true; frame.recycle();
                    log("[CALIBRATION] «Заказать»: "+Math.round(marketOrderX)+","+Math.round(marketOrderY));
                    if(cancel!=null)log("[CALIBRATION] «Отмена» уже видна: "+Math.round(cancelX)+","+Math.round(cancelY));
                    updateOverlayStatus("● ОТКРЫВАЮ ФОРМУ ЗАЯВКИ");
                    tapAt(marketOrderX,marketOrderY);
                    handler.postDelayed(AutomationService.this::focusAndReadMinimum,Math.min(500,Math.max(250,integer("open_order_delay_ms",250))));
                    return;
                }
                if(close!=null){closeX=close[0]*screenWidth/frame.getWidth();closeY=close[1]*screenHeight/frame.getHeight();frame.recycle();tapAt(closeX,closeY);}
                else frame.recycle();
                long sec=Math.min(30,(System.currentTimeMillis()-calibrationStartedAt)/1000);
                updateOverlayStatus("● ПОИСК КНОПОК ("+sec+"/30 СЕК)");
                handler.postDelayed(AutomationService.this::calibrateStart,100);
            }
            @Override public void failure(String error){if(running)handler.postDelayed(AutomationService.this::calibrateStart,300);}
        });
    }


    private interface PriceReadCallback {
        void done(float price,String raw,Bitmap frame);
    }

    private void readPriceRegion(String key,String fallback,PriceReadCallback callback) {
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){callback.done(0f,"",null);return;}
        a.captureFrame(new KemtizAccessibilityService.FrameCallback(){
            @Override public void success(Bitmap frame) {
                try {
                    TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                    if("minimum".equals(key)) {
                        // The price field is located from OCR on every frame, so keyboard/dialog shifts are tolerated.
                        recognizer.process(InputImage.fromBitmap(frame,0))
                            .addOnSuccessListener(result -> {
                                android.graphics.Rect best=null;float bestPrice=0f;double bestScore=Double.MAX_VALUE;String bestRaw="";
                                for(Text.TextBlock block:result.getTextBlocks())for(Text.Line line:block.getLines()) {
                                    android.graphics.Rect bounds=line.getBoundingBox();if(bounds==null)continue;
                                    float cx=bounds.centerX(),cy=bounds.centerY();
                                    // Only the upper input row is the price field. Quantity is directly below.
                                    float targetX=inputX*frame.getWidth()/Math.max(1,screenWidth);
                                    float targetY=inputY*frame.getHeight()/Math.max(1,screenHeight);
                                    if(Math.abs(cx-targetX)>frame.getWidth()*.14f
                                            ||Math.abs(cy-targetY)>frame.getHeight()*.09f)continue;
                                    float value=0f;try{value=KemtizEngine.parsePrice(line.getText());}catch(Exception ignored){}
                                    if(value<=0f)continue;
                                    double score=Math.abs(cx-frame.getWidth()*.49f)/frame.getWidth()
                                            +Math.abs(cy-frame.getHeight()*.49f)/frame.getHeight();
                                    if(score<bestScore){bestScore=score;best=bounds;bestPrice=value;bestRaw=line.getText();}
                                }
                                if(best!=null) {
                                    // Reading the displayed number must never move the saved tap target.
                                    callback.done(bestPrice,bestRaw,frame);
                                } else callback.done(0f,"Поле цены не найдено по OCR",frame);
                            })
                            .addOnFailureListener(error->callback.done(0f,error.getMessage(),frame))
                            .addOnCompleteListener(task->recognizer.close());
                    } else {
                        int[] r=scaledRect(rect(key,fallback),frame.getWidth(),frame.getHeight());
                        Bitmap crop=Bitmap.createBitmap(frame,r[0],r[1],Math.max(1,r[2]-r[0]),Math.max(1,r[3]-r[1]));
                        recognizer.process(InputImage.fromBitmap(crop,0))
                            .addOnSuccessListener(result->{
                                String raw=result.getText();float price=0f;
                                try{price=KemtizEngine.parsePrice(raw);}catch(Exception ignored){}
                                callback.done(price,raw,frame);
                            })
                            .addOnFailureListener(error->callback.done(0f,error.getMessage(),frame))
                            .addOnCompleteListener(task->{crop.recycle();recognizer.close();});
                    }
                } catch(Exception error){callback.done(0f,error.getMessage(),frame);}
            }
            @Override public void failure(String error){callback.done(0f,error,null);}
        });
    }

    private void focusAndReadMinimum() {
        if(!running)return;
        if(System.currentTimeMillis()-calibrationStartedAt>STARTUP_TIMEOUT_MS){stopForStartup("Истёк лимит 30 секунд до чтения минимальной цены.");return;}
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){stopForStartup("Служба доступности отключена.");return;}
        updateOverlayStatus("● ИЩУ ПОЛЕ МИНИМАЛЬНОЙ ЦЕНЫ");
        locateAndFocusPriceField();
    }


    private void locateAndFocusPriceField() {
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){stopForStartup("Служба доступности отключена.");return;}
        a.captureFrame(new KemtizAccessibilityService.FrameCallback(){
            @Override public void success(Bitmap frame) {
                final boolean[] priceFieldFound={false};
                final float[] detectedPrice={0f};
                TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                recognizer.process(InputImage.fromBitmap(frame,0))
                        .addOnSuccessListener(result -> {
                            android.graphics.Rect best=null;
                            float bestPrice=0f;
                            double bestScore=Double.MAX_VALUE;
                            for(Text.TextBlock block:result.getTextBlocks()) {
                                for(Text.Line line:block.getLines()) {
                                    android.graphics.Rect bounds=line.getBoundingBox();
                                    if(bounds==null)continue;
                                    float cx=bounds.centerX(), cy=bounds.centerY();
                                    // Restrict to the price row; never consider the quantity row below it.
                                    if(cx<frame.getWidth()*.39f || cx>frame.getWidth()*.62f
                                            || cy<frame.getHeight()*.39f || cy>frame.getHeight()*.52f)continue;
                                    float value=0f;
                                    try { value=KemtizEngine.parsePrice(line.getText()); } catch(Exception ignored) {}
                                    if(value<=0.03f)continue;
                                    double score=Math.abs(cx-frame.getWidth()*.475f)/frame.getWidth()
                                            +Math.abs(cy-frame.getHeight()*.47f)/frame.getHeight();
                                    if(score<bestScore){bestScore=score;best=bounds;bestPrice=value;}
                                }
                            }
                            if(best!=null) {
                                priceFieldFound[0]=true;
                                detectedPrice[0]=bestPrice;
                                inputX=best.centerX()*screenWidth/frame.getWidth();
                                inputY=best.centerY()*screenHeight/frame.getHeight();
                                prefs().edit().putString("price_input",Math.round(inputX)+","+Math.round(inputY)).apply();
                                log("[VISION] Поле минимальной цены найдено по тексту OCR: "+Math.round(inputX)+","+Math.round(inputY)
                                        +", значение "+KemtizEngine.format(bestPrice)+" G.");
                            } else {
                                log("[VISION] Поле «Введите цену» в верхней строке не найдено. Не нажимаю на поле количества.");
                            }
                        })
                        .addOnCompleteListener(task -> {
                            recognizer.close();
                            frame.recycle();
                            if(!running)return;
                            if(!priceFieldFound[0]) {
                                stopForStartup("Не найдено поле цены. Безопасно остановился, поле количества не нажимал.");
                                return;
                            }
                            minimumPrice=detectedPrice[0];
                            minimumCandidate=minimumPrice;
                            minimumStableCount=2;
                            log("[PROBE] Исходная минимальная цена считана ДО открытия клавиатуры: "+KemtizEngine.format(minimumPrice)+" G.");
                            // One tap only: focus the upper price input. The following paste routine must not tap again.
                            tapAt(inputX,inputY);
                            handler.postDelayed(() -> readPriceRegion("balance","1404,21,1544,55",(balance,balanceRaw,balanceFrame)->{
                                if(balanceFrame!=null)balanceFrame.recycle();
                                if(!running)return;
                                if(balance<0.03f) {
                                    stopForStartup("Не удалось подтвердить баланс не меньше 0.03 G: OCR='"+balanceRaw+"'. Проверочная заявка не отправлена.");
                                    return;
                                }
                                log("[PROBE] Баланс для проверочной заявки подтверждён: "+KemtizEngine.format(balance)+" G.");
                                enterProbePrice();
                            }),Math.min(650,Math.max(300,integer("keyboard_delay_ms",450))));
                        });
            }
            @Override public void failure(String error) {
                log("[VISION] Не удалось прочитать кадр для поиска поля: "+error);
                if(running)stopForStartup("Не удалось безопасно определить поле цены. Не нажимаю по резервным координатам: "+error);
            }
        });
    }

    private void focusAndReadMinimumFallback() {
        readPriceRegion("minimum","650,390,875,460",(price,raw,frame)->{
            if(frame!=null)frame.recycle();
            if(!running)return;
            if(price<=0.03f){stopForStartup("Не распознана минимальная цена после резервного нажатия.");return;}
            minimumPrice=price;minimumCandidate=price;minimumStableCount=2;
            readPriceRegion("balance","1404,21,1544,55",(balance,balanceRaw,balanceFrame)->{
                if(balanceFrame!=null)balanceFrame.recycle();
                if(!running)return;
                if(balance<0.03f){stopForStartup("Баланс для заявки 0.03 G не подтверждён: '"+balanceRaw+"'.");return;}
                enterProbePrice();
            });
        });
    }

    private void enterProbePrice() {
        if(!running)return;
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){stopForStartup("Служба доступности отключена перед вставкой цены.");return;}
        updateOverlayStatus("● ВСТАВЛЯЮ 0.03 G");
        String mode=str("input_mode","phone");
        log("[PROBE] Режим ввода: "+("pc".equals(mode)?"BlueStacks / Ctrl+V":"Телефон / экранная клавиатура")+". Проверяю поле до подтверждения.");
        a.pastePriceAtFocused("0.03",inputX,inputY,screenWidth,screenHeight,displayWidth,displayHeight,mode,
                () -> verifyInputAndConfirm(0.03f,0,true));
    }

    private void verifyInputAndConfirm(float expected,int attempt,boolean probe) {
        if(!running)return;
        verifyExpectedPrice(expected,(matched,raw,frame)->{
            float[] submit=null;
            if(frame!=null) {
                submit=findColorCenter(frame,.22f,.56f,.86f,.91f,0);
                if(submit!=null) {
                    confirmX=submit[0]*screenWidth/frame.getWidth();
                    confirmY=submit[1]*screenHeight/frame.getHeight();
                }
                frame.recycle();
            }
            if(!running)return;
            if(matched && submit!=null) {
                log("[INPUT] Значение "+KemtizEngine.format(expected)+" G найдено в кадре (OCR: '"+raw+"'). Кнопка подтверждения найдена.");
                tapAt(confirmX,confirmY);
                handler.postDelayed(() -> {
                    if(probe) {
                        probeSubmitAt=System.currentTimeMillis();
                        verifyProbeSubmitted(0);
                    } else {
                        orderSubmitAt=System.currentTimeMillis();
                        orderStarted=0L;
                        awaitingOrderAppearance=true;
                        lastCancelTap=0L;
                        log("[ORDER] Подтверждение отправлено для цены "+KemtizEngine.format(expected)+" G. Жду фактического появления заявки.");
                        schedule(integer("balance_check_interval_ms",180));
                    }
                },probe?Math.max(1500,integer("order_cancel_wait_ms",1500)):integer("after_confirm_delay_ms",200));
                return;
            }
            log("[INPUT] Значение "+KemtizEngine.format(expected)+" не подтверждено: OCR='"+raw+"'. Подтверждение не нажимаю.");
            if(attempt<1 && (!probe || System.currentTimeMillis()-calibrationStartedAt<STARTUP_TIMEOUT_MS)) {
                KemtizAccessibilityService service=KemtizAccessibilityService.active;
                if(service!=null) service.pastePriceAtFocused(KemtizEngine.format(expected),inputX,inputY,screenWidth,screenHeight,
                        displayWidth,displayHeight,str("input_mode","phone"),
                        () -> verifyInputAndConfirm(expected,attempt+1,probe));
            } else if(probe) stopForStartup("Не удалось подтвердить значение в поле цены после двух попыток.");
            else {
                log("[ORDER] Цена не прошла проверку ввода. Заявка не отправлена.");
                finishWithoutPurchase();
            }
        });
    }

    private interface ExpectedPriceCallback { void done(boolean matched,String raw,Bitmap frame); }

    private void verifyExpectedPrice(float expected,ExpectedPriceCallback callback) {
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){callback.done(false,"служба доступности недоступна",null);return;}
        a.captureFrame(new KemtizAccessibilityService.FrameCallback(){
            @Override public void success(Bitmap frame) {
                TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                recognizer.process(InputImage.fromBitmap(frame,0))
                        .addOnSuccessListener(result->{
                            StringBuilder seen=new StringBuilder();
                            String expectedDigits=KemtizEngine.format(expected).replaceAll("[^0-9]","");
                            boolean found=false;
                            double bestScore=Double.MAX_VALUE;
                            String bestRaw="";
                            float tx=inputX*frame.getWidth()/Math.max(1,screenWidth);
                            float ty=inputY*frame.getHeight()/Math.max(1,screenHeight);
                            for(Text.TextBlock block:result.getTextBlocks())for(Text.Line line:block.getLines()) {
                                android.graphics.Rect bounds=line.getBoundingBox();
                                if(bounds==null)continue;
                                float cx=bounds.centerX(),cy=bounds.centerY();
                                if(cx<frame.getWidth()*.12f||cx>frame.getWidth()*.90f
                                        ||cy<frame.getHeight()*.25f||cy>frame.getHeight()*.78f)continue;
                                String raw=line.getText();
                                String digits=raw.replaceAll("[^0-9]","");
                                boolean exactDigits=expectedDigits.equals(digits);
                                boolean parsed=false;
                                try { parsed=Math.abs(KemtizEngine.parsePrice(raw)-expected)<=0.001f; } catch(Exception ignored) {}
                                if(seen.length()>0)seen.append(" | ");
                                seen.append(raw);
                                if(exactDigits||parsed) {
                                    double score=Math.abs(cx-tx)/frame.getWidth()+Math.abs(cy-ty)/frame.getHeight();
                                    if(score<bestScore){bestScore=score;bestRaw=raw;found=true;}
                                }
                            }
                            if(found)callback.done(true,bestRaw,frame);
                            else callback.done(false,seen.length()==0?"в области цены OCR ничего не прочитал":seen.toString(),frame);
                        })
                        .addOnFailureListener(error->callback.done(false,"OCR: "+error.getMessage(),frame))
                        .addOnCompleteListener(task->recognizer.close());
            }
            @Override public void failure(String error){callback.done(false,error,null);}
        });
    }

    private void verifyProbeSubmitted(int attempt) {
        if(!running)return;
        updateOverlayStatus("● ПРОВЕРЯЮ ЗАЯВКУ 0.03");
        readPriceRegion("own_request","1217,165,1347,195",(price,raw,frame)->{
            boolean cancelFound=false;
            if(frame!=null) {
                float[] cancel=findColorCenter(frame,.78f,.18f,.995f,.30f,1);
                cancelFound=cancel!=null;
                if(cancel!=null) {
                    cancelX=cancel[0]*screenWidth/frame.getWidth();
                    cancelY=cancel[1]*screenHeight/frame.getHeight();
                }
                frame.recycle();
            }
            if(!running)return;
            if(price>0f && Math.abs(price-0.03f)<=0.001f && cancelFound) {
                probeVerified=true;
                log("[PROBE] УСПЕХ: на экране подтверждена заявка 0.03 G и найдена кнопка «Отмена».");
                updateOverlayStatus("● ОТМЕНЯЮ ПРОВЕРОЧНУЮ ЗАЯВКУ");
                log("[PROBE] Проверочная заявка будет отменена, чтобы не оставлять покупку 0.03 G активной.");
                tapAt(cancelX,cancelY);
                handler.postDelayed(() -> verifyProbeCancelled(0),500);
                return;
            }
            if(System.currentTimeMillis()-probeSubmitAt<12000L && System.currentTimeMillis()-calibrationStartedAt<STARTUP_TIMEOUT_MS) {
                if(attempt==0 || attempt%4==0)log("[PROBE] Ожидаю заявку 0.03 G: OCR='"+raw+"', отмена="+(cancelFound?"да":"нет")+". Попытка "+(attempt+1)+".");
                handler.postDelayed(() -> verifyProbeSubmitted(attempt+1),300);
            } else {
                stopForStartup("Не удалось доказать, что заявка 0.03 G выставлена и кнопка «Отмена» появилась. Дальше не торгую.");
            }
        });
    }

    private void verifyProbeCancelled(int attempt) {
        if(!running)return;
        KemtizAccessibilityService a=KemtizAccessibilityService.active;
        if(a==null){stopForStartup("Служба доступности отключилась при отмене проверочной заявки.");return;}
        a.captureFrame(new KemtizAccessibilityService.FrameCallback(){
            @Override public void success(Bitmap frame) {
                float[] cancel=findColorCenter(frame,.74f,.16f,.995f,.36f,1);
                frame.recycle();
                if(!running)return;
                if(cancel==null) {
                    log("[PROBE] Проверочная заявка 0.03 G отменена; кнопка «Отмена» больше не отображается.");
                    saveVerifiedCalibration();
                    log("[CALIBRATION] Проверенная раскладка сохранена для следующих запусков.");
                    lastRefresh=System.currentTimeMillis();
                    handler.postDelayed(AutomationService.this::scan,500);
                } else if(attempt<3) {
                    cancelX=cancel[0]*screenWidth/displayWidth;
                    cancelY=cancel[1]*screenHeight/displayHeight;
                    log("[PROBE] Кнопка «Отмена» ещё видна, повторяю отмену "+(attempt+1)+"/3.");
                    tapAt(cancelX,cancelY);
                    handler.postDelayed(() -> verifyProbeCancelled(attempt+1),500);
                } else stopForStartup("Не удалось убрать проверочную заявку 0.03 G. Останавливаюсь, чтобы не оставить её висеть.");
            }
            @Override public void failure(String error){
                if(attempt<3)handler.postDelayed(() -> verifyProbeCancelled(attempt+1),400);
                else stopForStartup("Не удалось проверить отмену тестовой заявки: "+error);
            }
        });
    }

    private void saveVerifiedCalibration() {
        prefs().edit().putBoolean("cal_ready",true)
                .putInt("cal_screen_width",screenWidth).putInt("cal_screen_height",screenHeight)
                .putFloat("cal_order_x",marketOrderX).putFloat("cal_order_y",marketOrderY)
                .putFloat("cal_input_x",inputX).putFloat("cal_input_y",inputY)
                .putFloat("cal_confirm_x",confirmX).putFloat("cal_confirm_y",confirmY)
                .putFloat("cal_cancel_x",cancelX).putFloat("cal_cancel_y",cancelY)
                .putFloat("cal_close_x",closeX).putFloat("cal_close_y",closeY).apply();
        calibrationCached=true;
    }

    private void stopForStartup(String reason) {
        log("[STARTUP] ОСТАНОВКА: "+reason);
        stopAutomation();
        // Keep a useful status after stopAutomation() has sent its generic stopped state.
        updateOverlayStatus("● СБОЙ: СМОТРИ ЖУРНАЛ");
    }

    private void scan() {
        if (!running || busy) return;
        KemtizAccessibilityService a = KemtizAccessibilityService.active;
        if (a == null) { log("Служба доступности отключена"); stopAutomation(); return; }
        busy = true;
        scanAttempts++;
        if (!initialized) updateOverlayStatus("● СКАНИРУЮ РЫНОК");
        a.captureFrame(new KemtizAccessibilityService.FrameCallback() {
            @Override public void success(Bitmap frame) { recognize(frame); }
            @Override public void failure(String error) {
                busy = false;
                captureFailures++;
                log("Снимок экрана: " + error);
                if (captureFailures >= 5) {
                    log("ОШИБКА: захват экрана не работает. Останавливаю цикл; заново выдай разрешение на захват.");
                    updateOverlayStatus("● ОШИБКА ЗАХВАТА");
                    stopAutomation();
                    return;
                }
                schedule(integer("loop_delay_ms", 350));
            }
        });
    }

    private void recognize(Bitmap frame) {
        if (!running) { frame.recycle(); busy = false; return; }
        captureFailures = 0;
        int w = frame.getWidth(), h = frame.getHeight();
        displayWidth = w; displayHeight = h;
        Sample s = new Sample();
        s.width = w; s.height = h;
        float[] order=findColorCenter(frame,.78f,.14f,.995f,.22f,0);
        if(order!=null){marketOrderX=order[0]*screenWidth/w;marketOrderY=order[1]*screenHeight/h;}
        float[] cancel=findColorCenter(frame,.78f,.18f,.995f,.30f,1);
        s.cancelMarker=cancel!=null;
        if(cancel!=null){cancelX=cancel[0]*screenWidth/w;cancelY=cancel[1]*screenHeight/h;}
        float[] submit=findColorCenter(frame,.28f,.58f,.82f,.90f,0);
        if(submit!=null){confirmX=submit[0]*screenWidth/w;confirmY=submit[1]*screenHeight/h;}
        float[] close=findColorCenter(frame,.70f,.23f,.92f,.50f,2);
        if(close!=null){closeX=close[0]*screenWidth/w;closeY=close[1]*screenHeight/h;}
        int[][] rs = {
                cropAround(marketOrderX*w/screenWidth-190,marketOrderY*h/screenHeight-5,65,17,w,h),
                cropAround(inputX*w/screenWidth,inputY*h/screenHeight,105,34,w,h),
                cropAround(marketOrderX*w/screenWidth,marketOrderY*h/screenHeight-86,70,17,w,h)
        };
        String[] values = new String[3];
        Bitmap[] crops = new Bitmap[3];
        for (int i = 0; i < 3; i++) {
            int[] r = rs[i];
            crops[i] = Bitmap.createBitmap(frame, r[0], r[1], r[2] - r[0], r[3] - r[1]);
        }
        frame.recycle();
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        AtomicInteger done = new AtomicInteger(0);
        for (int i = 0; i < 3; i++) {
            final int index = i;
            Bitmap crop = crops[i];
            recognizer.process(InputImage.fromBitmap(crop, 0))
                    .addOnSuccessListener(text -> values[index] = text.getText())
                    .addOnFailureListener(err -> values[index] = "")
                    .addOnCompleteListener(task -> {
                        crop.recycle();
                        if (done.incrementAndGet() == 3) {
                            recognizer.close();
                            s.requestText = values[0] == null ? "" : values[0];
                            s.minimumText = values[1] == null ? "" : values[1];
                            s.balanceText = values[2] == null ? "" : values[2];
                            try { s.request = KemtizEngine.parsePrice(s.requestText); } catch (Exception ignored) {}
                            try { s.minimum = KemtizEngine.parsePrice(s.minimumText); } catch (Exception ignored) {}
                            try { s.balance = KemtizEngine.parsePrice(s.balanceText); } catch (Exception ignored) {}
                            s.frame = null;
                            handleSample(s, w, h);
                        }
                    });
        }
    }

    private void handleSample(Sample s, int w, int h) {
        busy = false;
        if (!running) return;
        if (!initialized && calibrationStartedAt > 0L
                && System.currentTimeMillis() - calibrationStartedAt > STARTUP_TIMEOUT_MS) {
            log("[STARTUP] Общий лимит запуска 30 секунд превышен. Останавливаюсь без торговых действий.");
            stopAutomation();
            return;
        }
        // The game closes the price dialog after an order is submitted.
        // Keep the last confirmed minimum price while monitoring the live request and balance.
        if (s.minimum <= 0f && minimumPrice > 0f) {
            s.minimum = minimumPrice;
            s.minimumText = KemtizEngine.format(minimumPrice);
        }
        if (s.request <= 0f || s.minimum <= 0f || s.balance <= 0f) {
            ocrMissCount++;
            updateOverlayStatus("● OCR НЕ ЧИТАЕТ ВСЕ ПОЛЯ");
            if (ocrMissCount == 1 || ocrMissCount % 5 == 0) {
                log("[OCR " + ocrMissCount + "] Не все поля распознаны. Заявка='" + s.requestText
                        + "' / минимум='" + s.minimumText + "' / баланс='" + s.balanceText + "'");
                log("[OCR] Проверь прямоугольники областей на вкладке Настройки → Координаты.");
            }
            schedule(700);
            return;
        }
        if (ocrMissCount > 0) {
            log("[OCR] Все три области снова читаются.");
            ocrMissCount = 0;
        }
        updateStableValues(s);
        if (s.balance > 0f) {
            if (balanceCandidate > 0f && Math.abs(balanceCandidate - s.balance) <= 0.01f) balanceStableCount++;
            else { balanceCandidate = s.balance; balanceStableCount = 1; }
        }
        boolean marker = s.cancelMarker;
        boolean popup = s.errorPopup;
        if (popup) {
            log("[POPUP] Белый маркер ошибки — закрываю");
            tap("error_point", 823, 480);
            schedule(300);
            return;
        }

        if (!initialized) {
            if (minimumStableCount < 2 || balanceStableCount < 2) {
                updateOverlayStatus("● ПОДТВЕРЖДАЮ OCR");
                schedule(300);
                return;
            }
            minimumPrice = s.minimum;
            previousRequest = s.request;
            log("[INIT] Баланс " + KemtizEngine.format(s.balance) + " G");
            log("[INIT] Заявка " + KemtizEngine.format(previousRequest) + " / минимум " + KemtizEngine.format(minimumPrice));
            initialized = true;
            updateOverlayStatus("● РАБОТАЕТ");
            log("[INIT] OCR подтверждён. Мониторинг рынка начат.");
            lastRefresh = System.currentTimeMillis();
            schedule(integer("loop_delay_ms", 350));
            return;
        }

        if (orderActive) {
            handleActiveOrder(s, marker);
            return;
        }

        if (System.currentTimeMillis() - lastRefresh >= integer("refresh_interval_ms", 10000)) {
            log("[REFRESH] Обновляю окно рынка");
            closeAndReopen();
            lastRefresh = System.currentTimeMillis();
            if (minimumStableCount >= 2) minimumPrice = s.minimum;
            if (!isOwnPrice(s.request)) previousRequest = s.request;
            schedule(integer("after_refresh_wait_ms", 1200));
            return;
        }

        if (minimumStableCount >= 2) minimumPrice = s.minimum;
        if (isOwnPrice(s.request)) { schedule(integer("loop_delay_ms", 350)); return; }
        if (ownPriceGuard) { ownPriceGuard = false; log("[OWN PRICE] Защита снята: обнаружена внешняя цена"); }

        if (blockSameLevel) {
            if (Math.abs(s.request - blockedLevel) <= 0.001f) {
                schedule(integer("loop_delay_ms", 350)); return;
            }
            blockSameLevel = false;
            blockedLevel = 0f;
            log("[LOCK] Новый уровень рынка, блокировка снята");
        }

        if (s.request < previousRequest - 0.001f) {
            previousRequest = s.request;
            log("[REQUEST] Цена снизилась до " + KemtizEngine.format(previousRequest));
            schedule(integer("loop_delay_ms", 350)); return;
        }
        if (s.request <= previousRequest + 0.001f || requestStableCount < 2) {
            schedule(integer("loop_delay_ms", 350)); return;
        }

        float confirmed = s.request;
        float valid = KemtizEngine.validateRequest(confirmed, minimumPrice);
        if (valid <= 0f) {
            log("[SKIP] Заявка выше или равна минимальной цене");
            previousRequest = confirmed;
            schedule(integer("loop_delay_ms", 350)); return;
        }
        currentRequest = valid;
        previousRequest = valid;
        float increment = decimal("increment_gold", 0.02f);
        float safe = decimal("safe_zone_gold", 0.10f);
        lockedPrice = KemtizEngine.orderPrice(currentRequest, increment);
        float gap = KemtizEngine.safeGap(minimumPrice, lockedPrice);
        log("[MARKET] " + KemtizEngine.format(currentRequest) + " -> наша " + KemtizEngine.format(lockedPrice)
                + " / минимум " + KemtizEngine.format(minimumPrice) + " / запас " + KemtizEngine.format(gap));
        if (lockedPrice >= minimumPrice || gap < safe) {
            log("[SKIP] Недостаточный безопасный запас");
            schedule(integer("loop_delay_ms", 350)); return;
        }
        if (balanceStableCount < 2) {
            log("[SKIP] Баланс пока не подтверждён стабильным OCR");
            schedule(integer("loop_delay_ms", 350)); return;
        }
        if (!KemtizEngine.balanceCovers(s.balance, lockedPrice)) {
            log("[SKIP] Недостаточно голды для заявки");
            schedule(integer("loop_delay_ms", 350)); return;
        }
        orderActive = true;
        purchaseDetected = false;
        attempt = 1;
        repeatApproved = false;
        minimumAtCatch = minimumPrice;
        log("[ORDER] Начинаю цикл. Цена " + KemtizEngine.format(lockedPrice));
        placeAttempt(s.balance, w, h);
    }

    private void updateStableValues(Sample s) {
        if (s.minimum > 0f) {
            if (minimumCandidate > 0f && Math.abs(minimumCandidate - s.minimum) <= 0.05f) minimumStableCount++;
            else { minimumCandidate = s.minimum; minimumStableCount = 1; }
        }
        if (s.request > 0f) {
            if (requestCandidate > 0f && Math.abs(requestCandidate - s.request) <= 0.001f) requestStableCount++;
            else { requestCandidate = s.request; requestStableCount = 1; }
        }
    }

    private boolean isOwnPrice(float request) {
        return ownPriceGuard && lastOwnPrice > 0f && Math.abs(KemtizEngine.round(request) - lastOwnPrice) <= 0.001f;
    }

    private void placeAttempt(float balance, int w, int h) {
        if (!running || !orderActive) return;
        if (!KemtizEngine.balanceCovers(balance, lockedPrice)) {
            log("[ORDER] Проверка баланса не пройдена");
            finishWithoutPurchase();
            return;
        }
        balanceBefore = balance;
        balanceAfter = balance;
        lastOwnPrice = lockedPrice;
        ownPriceGuard = true;
        log("[ORDER] Попытка " + attempt + " из " + integer("max_repeat_orders", 2));
        // Open the order dialog first. The paste helper focuses the price field once, then pastes.
        tapAt(marketOrderX,marketOrderY);
        handler.postDelayed(() -> {
            KemtizAccessibilityService a=KemtizAccessibilityService.active;
            if(a==null){stopAutomation();return;}
            a.pastePriceAt(KemtizEngine.format(lockedPrice),inputX,inputY,screenWidth,screenHeight,
                    displayWidth,displayHeight,str("input_mode","phone"),
                    () -> verifyInputAndConfirm(lockedPrice,0,false));
        },Math.max(500,integer("open_order_delay_ms",700)));
    }

    private void handleActiveOrder(Sample s, boolean marker) {
        float spend = KemtizEngine.round(balanceBefore - s.balance);
        if (balanceStableCount >= 2 && KemtizEngine.purchaseSpendValid(balanceBefore, s.balance, lockedPrice,
                decimal("max_spend_extra_gold", 0.10f))) {
            purchaseDetected = true;
            balanceAfter = s.balance;
            float resale = KemtizEngine.resaleAfterCommission(minimumAtCatch, decimal("commission_rate", 0.20f));
            float profit = KemtizEngine.profit(spend, resale);
            log("[PURCHASE] Подтверждена. Потрачено " + KemtizEngine.format(spend) + " G");
            log("[PROFIT] После комиссии: " + KemtizEngine.format(resale) + " G; результат: " + KemtizEngine.format(profit) + " G");
            orderActive = false;
            awaitingOrderAppearance = false;
            ownPriceGuard = true;
            closeAndReopen();
            lastRefresh = System.currentTimeMillis();
            schedule(integer("after_refresh_wait_ms", 1200));
            return;
        }
        if(awaitingOrderAppearance) {
            if(marker) {
                awaitingOrderAppearance=false;
                orderStarted=System.currentTimeMillis();
                log("[ORDER] Кнопка «Отмена» появилась — заявка действительно принята. Начинаю отсчёт 1500 мс с момента появления.");
            } else {
                long pending=System.currentTimeMillis()-orderSubmitAt;
                if(pending<15000L) {
                    if(pending<500 || pending/1000!=(pending-250)/1000)log("[ORDER] Сервер ещё обрабатывает заявку; жду появления кнопки «Отмена» ("+(pending/1000)+" сек).");
                    schedule(integer("balance_check_interval_ms",250));
                    return;
                }
                log("[ORDER] За 15 секунд заявка не появилась. Не закрываю рынок и не отправляю повторную заявку: возможна задержка сервера. Останавливаюсь для безопасной проверки.");
                stopAutomation();
                return;
            }
        }
        if (System.currentTimeMillis() - orderStarted < integer("order_cancel_wait_ms", 1500)) {
            schedule(integer("balance_check_interval_ms", 250)); return;
        }
        if (!marker) {
            log("[CANCEL] Маркер не активен — заявка уже не висит");
            onCancelConfirmed(s);
            return;
        }
        if (System.currentTimeMillis() - lastCancelTap >= integer("cancel_retry_interval_ms", 300)) {
            tapAt(cancelX,cancelY);
            lastCancelTap = System.currentTimeMillis();
            log("[CANCEL] Повторная попытка отмены");
        }
        schedule(integer("cancel_retry_interval_ms", 300));
    }

    private void onCancelConfirmed(Sample s) {
        waitingForCancel = false;
        log("[CANCEL] Отмена подтверждена");
        if (attempt < integer("max_repeat_orders", 2)) {
            float min = minimumStableCount >= 2 ? s.minimum : minimumPrice;
            float gap = KemtizEngine.safeGap(min, lockedPrice);
            boolean sameRequest = Math.abs(s.request - currentRequest) <= 0.001f && requestStableCount >= 2;
            boolean safe = lockedPrice < min && gap >= decimal("safe_zone_gold", 0.10f);
            boolean funds = balanceStableCount >= 2 && KemtizEngine.balanceCovers(s.balance, lockedPrice);
            if (sameRequest && safe && funds && !isOwnPrice(s.request)) {
                attempt++;
                minimumPrice = min;
                minimumAtCatch = min;
                log("[REPEAT] Та же цена подтверждена — вторая попытка разрешена");
                handler.postDelayed(() -> {
                    if (running && orderActive) placeAttempt(s.balance, s.width, s.height);
                }, integer("repeat_after_cancel_wait_ms", 500));
                return;
            }
            log("[REPEAT] Вторая попытка запрещена: уровень/запас/баланс изменился");
        }
        finishWithoutPurchase();
    }

    private void finishWithoutPurchase() {
        orderActive = false;
        awaitingOrderAppearance = false;
        blockSameLevel = true;
        blockedLevel = currentRequest;
        log("[ORDER] Покупки нет. Этот уровень временно заблокирован");
        closeAndReopen();
        lastRefresh = System.currentTimeMillis();
        schedule(integer("after_refresh_wait_ms", 1200));
    }

    private void schedule(long delay) {
        if (running) handler.postDelayed(this::scan, Math.max(100, delay));
    }

    private void closeAndReopen() {
        log("[REFRESH] Закрываю окно крестиком двумя нажатиями с паузой.");
        tapAt(closeX,closeY);
        handler.postDelayed(() -> {
            if(!running)return;
            tapAt(closeX,closeY);
            handler.postDelayed(() -> {
                if(!running)return;
                tapAt(marketOrderX,marketOrderY);
                updateOverlayStatus("● ОБНОВЛЯЮ РЫНОК");
            },Math.max(250,integer("refresh_gap_ms",300)));
        },Math.max(300,integer("refresh_gap_ms",350)));
    }

    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
