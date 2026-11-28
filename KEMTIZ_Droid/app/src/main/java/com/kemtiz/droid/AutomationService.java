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
    private long lastCancelTap = 0L;
    private int screenWidth = 1600;
    private int screenHeight = 900;
    private int displayWidth = 1600;
    private int displayHeight = 900;
    private int captureFailures = 0;
    private int scanAttempts = 0;
    private int ocrMissCount = 0;
    private int cancelThreshold = 230;
    private int errorThreshold = 230;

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
            updateOverlayStatus("● ОТКРЫВАЮ РЫНОК");
            log("[START] Открываю рынок; поле ввода цены не трогаю до реальной заявки");
            tap("open_order", 1474, 124);
            handler.postDelayed(() -> {
                if (!running) return;
                updateOverlayStatus("● СКАНИРУЮ РЫНОК");
                scan();
            }, Math.max(500, integer("open_order_delay_ms", 700)));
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
        screenWidth = Math.max(1, integer("screen_width", 1600));
        screenHeight = Math.max(1, integer("screen_height", 900));
        cancelThreshold = integer("cancel_white_threshold", 230);
        errorThreshold = integer("error_white_threshold", 230);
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
        try {
            String[] p = str(key, fallback).split(",");
            if (p.length != 4) throw new Exception();
            return new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                    Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim())};
        } catch (Exception e) {
            String[] p = fallback.split(",");
            return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]), Integer.parseInt(p[3])};
        }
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
        s.cancelMarker = whiteAt(frame, "cancel_check", 1467, 198, cancelThreshold);
        s.errorPopup = whiteAt(frame, "error_point", 823, 480, errorThreshold);
        int[][] rs = {
                scaledRect(rect("request", "1229,110,1332,134"), w, h),
                scaledRect(rect("minimum", "706,368,831,396"), w, h),
                scaledRect(rect("balance", "1419,26,1519,53"), w, h)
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
        handler.postDelayed(() -> {
            KemtizAccessibilityService a = KemtizAccessibilityService.active;
            if (a == null) { stopAutomation(); return; }
            // pastePriceAt performs the single field tap itself; avoid double-tapping the input. 
            a.pastePriceAt(KemtizEngine.format(lockedPrice), 767, 383, screenWidth, screenHeight, displayWidth, displayHeight);
            handler.postDelayed(() -> {
                tap("confirm", 792, 606);
                handler.postDelayed(() -> {
                    orderStarted = System.currentTimeMillis();
                    log("[ORDER] Отправлена цена " + KemtizEngine.format(lockedPrice));
                    schedule(integer("balance_check_interval_ms", 250));
                }, integer("after_confirm_delay_ms", 300));
            }, integer("after_paste_delay_ms", 300));
        }, integer("before_paste_delay_ms", 300));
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
            ownPriceGuard = true;
            closeAndReopen();
            lastRefresh = System.currentTimeMillis();
            schedule(integer("after_refresh_wait_ms", 1200));
            return;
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
            tap("cancel", 1467, 198);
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
                    tap("open_order", 1474, 124);
                    handler.postDelayed(() -> {
                        if (running && orderActive) placeAttempt(s.balance, s.width, s.height);
                    }, Math.max(500, integer("open_order_delay_ms", 700)));
                }, integer("repeat_after_cancel_wait_ms", 500));
                return;
            }
            log("[REPEAT] Вторая попытка запрещена: уровень/запас/баланс изменился");
        }
        finishWithoutPurchase();
    }

    private void finishWithoutPurchase() {
        orderActive = false;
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
        tap("close", 1203, 281);
        handler.postDelayed(() -> {
            if (!running) return;
            tap("close", 1203, 281);
            handler.postDelayed(() -> {
                if (!running) return;
                tap("open_order", 1474, 124);
                updateOverlayStatus("● ОБНОВЛЯЮ РЫНОК");
            }, Math.max(250, integer("refresh_gap_ms", 300)));
        }, Math.max(250, integer("refresh_gap_ms", 300)));
    }

    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
