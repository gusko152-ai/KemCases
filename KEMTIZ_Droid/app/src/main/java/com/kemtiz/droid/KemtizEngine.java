package com.kemtiz.droid;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure KEMTIZ 1.9 price and safety rules. No UI or Android dependencies. */
public final class KemtizEngine {
    private KemtizEngine() {}

    public static float round(float value) {
        return Math.round(value * 100f) / 100f;
    }

    public static float parsePrice(String raw) {
        if (raw == null) throw new IllegalArgumentException("OCR пустой");
        String s = raw.replace(',', '.').replaceAll("[^0-9.]", "");
        if (s.isEmpty()) throw new IllegalArgumentException("Цена не распознана: " + raw);
        int last = s.lastIndexOf('.');
        if (last >= 0) {
            String left = s.substring(0, last).replace(".", "");
            String right = s.substring(last + 1).replace(".", "");
            s = left + "." + right;
        }
        float value = Float.parseFloat(s);
        if (!Float.isFinite(value) || value <= 0f || value > 1000000f)
            throw new IllegalArgumentException("Некорректная цена: " + raw);
        return round(value);
    }

    public static boolean stable(float a, float b, float tolerance) {
        return a > 0f && b > 0f && Math.abs(a - b) <= tolerance;
    }

    public static float validateRequest(float request, float minimum) {
        request = round(request);
        minimum = round(minimum);
        return request > 0f && minimum > 0f && request < minimum ? request : 0f;
    }

    public static float orderPrice(float request, float increment) {
        return round(round(request) + increment);
    }

    public static float safeGap(float minimum, float ourPrice) {
        return round(minimum - ourPrice);
    }

    public static boolean safeToOrder(float request, float minimum,
                                      float increment, float safeZone) {
        float own = orderPrice(request, increment);
        return validateRequest(request, minimum) > 0f
                && own < minimum
                && safeGap(minimum, own) >= safeZone;
    }

    public static boolean balanceCovers(float balance, float price) {
        return balance > 0f && price > 0f && balance + 0.0001f >= price;
    }

    public static boolean purchaseSpendValid(float before, float after,
                                             float expected, float extra) {
        float spent = round(before - after);
        return before > 0f && after > 0f && spent > 0.001f
                && spent <= expected + extra;
    }

    public static float resaleAfterCommission(float minimum, float commission) {
        return round(minimum * (1f - commission));
    }

    public static float profit(float spent, float resale) {
        return round(resale - spent);
    }

    public static String format(float value) {
        return String.format(Locale.US, "%.2f", value);
    }
}
