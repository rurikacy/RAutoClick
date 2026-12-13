package com.rautoclick.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PointF;
import android.graphics.RectF;

import java.util.Locale;
import java.util.Random;

final class ClickConfig {
    static final String PREFS = "click_config";

    int clickCount;
    boolean infinite;
    int intervalMs;
    boolean randomPoint;
    boolean randomInterval;
    int intervalJitterPercent;
    float left;
    float top;
    float right;
    float bottom;
    float fixedX;
    float fixedY;
    int overlayOpacityPercent;
    int collapseDelaySeconds;

    static ClickConfig load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        ClickConfig config = new ClickConfig();
        config.clickCount = prefs.getInt("clickCount", 100);
        config.infinite = prefs.getBoolean("infinite", false);
        config.intervalMs = prefs.getInt("intervalMs", 200);
        config.randomPoint = prefs.getBoolean("randomPoint", true);
        config.randomInterval = prefs.getBoolean("randomInterval", false);
        config.intervalJitterPercent = prefs.getInt("intervalJitterPercent", 30);
        config.left = prefs.getFloat("left", 300f);
        config.top = prefs.getFloat("top", 600f);
        config.right = prefs.getFloat("right", 700f);
        config.bottom = prefs.getFloat("bottom", 1000f);
        config.fixedX = prefs.getFloat("fixedX", 540f);
        config.fixedY = prefs.getFloat("fixedY", 900f);
        config.overlayOpacityPercent = prefs.getInt("overlayOpacityPercent", 88);
        config.collapseDelaySeconds = prefs.getInt("collapseDelaySeconds", 6);
        config.normalize();
        return config;
    }

    void save(Context context) {
        normalize();
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt("clickCount", clickCount)
                .putBoolean("infinite", infinite)
                .putInt("intervalMs", intervalMs)
                .putBoolean("randomPoint", randomPoint)
                .putBoolean("randomInterval", randomInterval)
                .putInt("intervalJitterPercent", intervalJitterPercent)
                .putFloat("left", left)
                .putFloat("top", top)
                .putFloat("right", right)
                .putFloat("bottom", bottom)
                .putFloat("fixedX", fixedX)
                .putFloat("fixedY", fixedY)
                .putInt("overlayOpacityPercent", overlayOpacityPercent)
                .putInt("collapseDelaySeconds", collapseDelaySeconds)
                .apply();
    }

    PointF nextPoint(Random random) {
        normalize();
        if (!randomPoint) {
            return new PointF(fixedX, fixedY);
        }
        return new PointF(
                left + random.nextFloat() * Math.max(1f, right - left),
                top + random.nextFloat() * Math.max(1f, bottom - top)
        );
    }

    long nextDelayMs(Random random) {
        int base = Math.max(10, intervalMs);
        if (!randomInterval) {
            return base;
        }
        int jitter = Math.max(0, Math.min(90, intervalJitterPercent));
        int spread = Math.max(1, Math.round(base * jitter / 100f));
        int min = Math.max(10, base - spread);
        int max = Math.max(min, base + spread);
        return min + random.nextInt(max - min + 1);
    }

    int maxClicks() {
        return infinite ? Integer.MAX_VALUE : Math.max(1, clickCount);
    }

    String describeRegion() {
        normalize();
        if (!randomPoint) {
            return String.format(Locale.CHINA, "固定点：%.0f, %.0f", fixedX, fixedY);
        }
        return String.format(Locale.CHINA, "矩形：%.0f, %.0f - %.0f, %.0f", left, top, right, bottom);
    }

    private void normalize() {
        intervalMs = Math.max(10, intervalMs);
        clickCount = Math.max(1, clickCount);
        intervalJitterPercent = Math.max(0, Math.min(90, intervalJitterPercent));
        float minX = Math.min(left, right);
        float maxX = Math.max(left, right);
        float minY = Math.min(top, bottom);
        float maxY = Math.max(top, bottom);
        left = minX;
        right = Math.max(minX + 1f, maxX);
        top = minY;
        bottom = Math.max(minY + 1f, maxY);
        overlayOpacityPercent = Math.max(30, Math.min(100, overlayOpacityPercent));
        collapseDelaySeconds = Math.max(0, Math.min(30, collapseDelaySeconds));
    }

    RectF rect() {
        normalize();
        return new RectF(left, top, right, bottom);
    }
}
