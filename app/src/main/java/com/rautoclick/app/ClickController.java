package com.rautoclick.app;

import android.content.Context;
import android.graphics.PointF;
import android.os.Handler;
import android.os.Looper;

import java.security.SecureRandom;
import java.util.Random;

final class ClickController {
    private static final ClickController INSTANCE = new ClickController();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new SecureRandom();
    private ClickConfig config;
    private boolean running;
    private boolean paused;
    private int completed;
    private int generation;
    private boolean pending;
    private long finishedAt = -1;

    long finishedAt() {
        return finishedAt;
    }

    ClickConfig activeConfig() {
        return running ? config : null;
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            performNext();
        }
    };

    static ClickController get() {
        return INSTANCE;
    }

    void start(Context context, ClickConfig newConfig) {
        if (running) {
            return;
        }
        generation++;
        config = newConfig;
        config.save(context);
        completed = 0;
        running = true;
        paused = false;
        notifyState("开始点击");
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    void pauseOrResume() {
        if (!running) {
            notifyState("还没有开始");
            return;
        }
        paused = !paused;
        notifyState(paused ? "已暂停" : "继续点击");
        handler.removeCallbacks(tick);
        if (!paused && !pending) {
            handler.postDelayed(tick, Math.max(50, config == null ? 100 : config.nextDelayMs(random)));
        }
    }

    void stop() {
        stopWithMessage("已停止");
    }

    boolean isRunning() {
        return running;
    }

    boolean isPaused() {
        return paused;
    }

    int completed() {
        return completed;
    }

    int total() {
        return config == null ? 0 : config.maxClicks();
    }

    private void performNext() {
        if (!running || paused || config == null) {
            return;
        }
        if (ClickAccessibilityService.instance() == null) {
            stopWithMessage("请先开启辅助功能服务");
            return;
        }
        int task = generation;
        pending = true;
        PointF point = config.nextPoint(random);
        ClickAccessibilityService.instance().tap(point.x, point.y, new Runnable() {
            @Override
            public void run() {
                if (task != generation) {
                    return;
                }
                pending = false;
                completed++;
                if (!config.infinite && completed >= config.maxClicks()) {
                    finishedAt = android.os.SystemClock.elapsedRealtime();
                    stopWithMessage("点击完成");
                } else if (running && !paused) {
                    notifyState("点击中");
                    handler.postDelayed(tick, config.nextDelayMs(random));
                }
            }
        }, new Runnable() {
            @Override
            public void run() {
                if (task != generation) {
                    return;
                }
                stopWithMessage("点击失败，请确认辅助功能权限");
            }
        });
    }

    private void stopWithMessage(String message) {
        handler.removeCallbacks(tick);
        generation++;
        pending = false;
        running = false;
        paused = false;
        notifyState(message);
    }

    private void notifyState(String message) {
        // Gesture callbacks and controls both run on the main thread.
        MainActivity.onClickStateChanged(message);
        FloatingControlService.onClickStateChanged(message);
    }
}
