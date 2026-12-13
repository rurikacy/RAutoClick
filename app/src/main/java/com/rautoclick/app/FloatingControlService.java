package com.rautoclick.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

public class FloatingControlService extends Service {
    static final String EXTRA_SELECT_REGION = "selectRegion";

    private static final int NOTIFICATION_ID = 10;
    private static final String CHANNEL_ID = "auto_clicker_control";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windowManager;
    private WindowManager.LayoutParams panelParams;
    private WindowManager.LayoutParams bubbleParams;
    private View panelView;
    private View bubbleView;
    private RegionOverlayView regionView;
    private static WeakReference<FloatingControlService> instance = new WeakReference<>(null);
    private RegionOverlayView preview;
    private TextView timer;
    private Button startButton;
    private Button selectButton;
    private TextView statusText;

    static boolean shouldAutoOpen() {
        return instance.get() == null;
    }

    static void refreshSettings() {
        FloatingControlService current = instance.get();
        if (current != null) {
            current.config = ClickConfig.load(current);
            current.applyOverlayAlpha();
            current.updateStatus(null);
            current.scheduleCollapse();
        }
    }

    private final Runnable updateTimer = new Runnable() {
        @Override
        public void run() {
            handler.removeCallbacks(this);
            long finished = ClickController.get().finishedAt();
            if (timer == null || timer.getVisibility() != View.VISIBLE || finished < 0) {
                return;
            }
            long elapsed = android.os.SystemClock.elapsedRealtime() - finished;
            timer.setText(String.format(java.util.Locale.ROOT, "%02d:%02d",
                    elapsed / 60000, elapsed / 1000 % 60));
            handler.postDelayed(this, 1000 - elapsed % 1000);
        }
    };
    private Button pauseButton;
    private ClickConfig config;
    private UiTheme theme;
    private boolean collapsed;
    private final Rect visibleFrame = new Rect();
    private int rightOffset;
    private int topOffset;

    private final Runnable collapseRunnable = new Runnable() {
        @Override
        public void run() {
            collapseToBubble();
        }
    };

    static void onClickStateChanged(String message) {
        FloatingControlService view = instance.get();
        if (view != null) {
            view.updateStatus(message);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        theme = UiTheme.from(this);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        config = ClickConfig.load(this);
        rightOffset = dp(20);
        topOffset = dp(36);
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        instance = new WeakReference<>(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        config = ClickConfig.load(this);
        if (intent != null && intent.hasExtra(EXTRA_SELECT_REGION)) {
            expandPanel();
            if (intent.getBooleanExtra(EXTRA_SELECT_REGION, false)) {
                showRegionOverlay(true);
            }
        } else if (panelView == null && bubbleView == null) {
            collapsed = true;
            showBubble();
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        instance.clear();
        if (ClickController.get().isRunning()) {
            ClickController.get().stop();
        }
        removeRegionOverlay();
        handler.removeCallbacksAndMessages(null);
        removePanel();
        removeBubble();
        super.onDestroy();
    }

    private void showPanel() {
        if (!Settings.canDrawOverlays(this) || panelView != null) {
            return;
        }
        removeBubble();
        collapsed = false;
        config = ClickConfig.load(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.setBackground(theme.stroked(theme.surface, theme.outline, 22, this));
        root.setElevation(dp(10));

        statusText = new TextView(this);
        statusText.setTextColor(theme.text);
        statusText.setTextSize(13);
        statusText.setMaxWidth(dp(238));
        statusText.setLineSpacing(dp(2), 1f);
        root.addView(statusText);
        timer = new TextView(this);
        timer.setText("00:00");
        timer.setTextColor(theme.accentStrong);
        timer.setTextSize(18);
        timer.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        root.addView(timer);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(9), 0, 0);
        startButton = primaryButton("开始");
        pauseButton = tonalButton("暂停");
        Button stop = dangerButton("停止");
        row1.addView(startButton, buttonParams());
        row1.addView(pauseButton, buttonParams());
        row1.addView(stop, buttonParams());
        root.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(7), 0, 0);
        selectButton = tonalButton(config.randomPoint ? "选区" : "定点");
        Button settings = tonalButton("设置");
        Button close = quietButton("关闭");
        row2.addView(selectButton, buttonParams());
        row2.addView(settings, buttonParams());
        row2.addView(close, buttonParams());
        root.addView(row2);

        panelParams = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT
        );
        positionControl(root, panelParams);
        preview = new RegionOverlayView(this, config, true);
        WindowManager.LayoutParams outline = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        outline.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        outline.alpha = 0.7f;
        windowManager.addView(preview, outline);
        windowManager.addView(root, panelParams);
        panelView = root;

        startButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                markInteraction();
                MainActivity.saveVisibleForm();
                config = ClickConfig.load(FloatingControlService.this);
                if (!PermissionUtils.isAccessibilityEnabled(FloatingControlService.this)) {
                    Toast.makeText(FloatingControlService.this, "请先开启辅助功能服务", Toast.LENGTH_LONG).show();
                    openAccessibilitySettings();
                    return;
                }
                ClickController.get().start(FloatingControlService.this, config);
            }
        });
        pauseButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                markInteraction();
                ClickController.get().pauseOrResume();
            }
        });
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                markInteraction();
                ClickController.get().stop();
            }
        });
        selectButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                markInteraction();
                showRegionOverlay(false);
            }
        });
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                markInteraction();
                openMain();
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClickController.get().stop();
                collapseToBubble();
            }
        });

        updateStatus("悬浮控制已打开");
        scheduleCollapse();
    }

    private void openMain() {
        collapseToBubble();
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }

    private void showBubble() {
        if (!Settings.canDrawOverlays(this) || bubbleView != null) {
            return;
        }
        ImageView bubble = new ImageView(this);
        bubble.setBackgroundColor(Color.WHITE);
        bubble.setImageResource(R.drawable.ic_bubble);
        bubble.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bubble.setElevation(dp(10));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bubble.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(9));
                }
            });
        }

        bubble.setClipToOutline(true);
        int size = Math.round(44.8f * getResources().getDisplayMetrics().density);
        bubbleParams = overlayParams(size, size);
        positionControl(bubble, bubbleParams);
        bubble.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expandPanel();
            }
        });
        windowManager.addView(bubble, bubbleParams);
        bubbleView = bubble;
    }

    private void positionControl(View view, WindowManager.LayoutParams params) {
        params.gravity = Gravity.TOP | Gravity.RIGHT;
        params.x = rightOffset;
        params.y = topOffset;
        params.alpha = overlayAlpha();
        view.setOnTouchListener(new DragTouchListener(params));
        view.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                moveControl(v, params, params.x, params.y));
    }

    private void moveControl(View view, WindowManager.LayoutParams params, int x, int y) {
        view.getWindowVisibleDisplayFrame(visibleFrame);
        rightOffset = Math.max(0, Math.min(x, visibleFrame.width() - view.getWidth()));
        topOffset = Math.max(visibleFrame.top, Math.min(y, visibleFrame.bottom - view.getHeight()));
        if (params.x != rightOffset || params.y != topOffset) {
            params.x = rightOffset;
            params.y = topOffset;
            windowManager.updateViewLayout(view, params);
        }
    }

    private void collapseToBubble() {
        if (collapsed || regionView != null || panelView == null) {
            return;
        }
        handler.removeCallbacks(collapseRunnable);
        removePanel();
        collapsed = true;
        showBubble();
    }

    private void expandPanel() {
        removeBubble();
        collapsed = false;
        showPanel();
    }

    private void showRegionOverlay(boolean fromMain) {
        if (!Settings.canDrawOverlays(this)) {
            return;
        }
        removeRegionOverlay();
        MainActivity.saveVisibleForm();
        config = ClickConfig.load(this);
        preview.setVisibility(View.GONE);
        panelView.setVisibility(View.GONE);
        regionView = new RegionOverlayView(this, config, false);
        regionView.returnToMain = fromMain;
        WindowManager.LayoutParams params = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        windowManager.addView(regionView, params);
        updateStatus(config.randomPoint ? "拖动选择范围" : "点击选择固定点");
        handler.removeCallbacks(collapseRunnable);
    }

    private void removeRegionOverlay() {
        if (regionView != null) {
            try {
                windowManager.removeView(regionView);
            } catch (IllegalArgumentException ignored) {
            }
            regionView = null;
            panelView.setVisibility(View.VISIBLE);
            preview.setVisibility(View.VISIBLE);
            scheduleCollapse();
        }
    }

    private void removePanel() {
        if (panelView != null) {
            try {
                windowManager.removeView(panelView);
            } catch (IllegalArgumentException ignored) {
            }
            windowManager.removeView(preview);
            preview = null;
            handler.removeCallbacks(updateTimer);
            timer = null;
            startButton = null;
            selectButton = null;
            panelView = null;
            statusText = null;
            pauseButton = null;
        }
    }

    private void removeBubble() {
        if (bubbleView != null) {
            try {
                windowManager.removeView(bubbleView);
            } catch (IllegalArgumentException ignored) {
            }
            bubbleView = null;
        }
    }

    private void markInteraction() {
        config = ClickConfig.load(this);
        applyOverlayAlpha();
        scheduleCollapse();
    }

    private void scheduleCollapse() {
        handler.removeCallbacks(collapseRunnable);
        if (config.collapseDelaySeconds <= 0) {
            return;
        }
        if (!collapsed && panelView != null && regionView == null) {
            handler.postDelayed(collapseRunnable, Math.max(1, config.collapseDelaySeconds) * 1000L);
        }
    }

    private void applyOverlayAlpha() {
        float alpha = overlayAlpha();
        if (panelParams != null && panelView != null) {
            panelParams.alpha = alpha;
            windowManager.updateViewLayout(panelView, panelParams);
        }
        if (bubbleParams != null && bubbleView != null) {
            bubbleParams.alpha = alpha;
            windowManager.updateViewLayout(bubbleView, bubbleParams);
        }
    }

    private float overlayAlpha() {
        return Math.max(0.3f, Math.min(1f, config.overlayOpacityPercent / 100f));
    }

    private Button baseButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(13);
        button.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(8), 0, dp(8), 0);
        return button;
    }

    private Button primaryButton(String text) {
        Button button = baseButton(text);
        button.setTextColor(theme.onAccent());
        button.setBackground(theme.ripple(theme.rounded(theme.accent, 16, this), theme.accentStrong));
        return button;
    }

    private Button tonalButton(String text) {
        Button button = baseButton(text);
        button.setTextColor(theme.accentStrong);
        button.setBackground(theme.ripple(theme.rounded(theme.accentSoft, 16, this), theme.accent));
        return button;
    }

    private Button dangerButton(String text) {
        Button button = baseButton(text);
        button.setTextColor(Color.WHITE);
        button.setBackground(theme.ripple(theme.rounded(theme.danger, 16, this), theme.danger));
        return button;
    }

    private Button quietButton(String text) {
        Button button = baseButton(text);
        button.setTextColor(theme.text);
        button.setBackground(theme.ripple(theme.stroked(theme.surfaceHigh, theme.outline, 16, this), theme.accent));
        return button;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(66), dp(40));
        params.setMargins(0, 0, dp(6), 0);
        return params;
    }

    private WindowManager.LayoutParams overlayParams(int width, int height) {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        return new WindowManager.LayoutParams(
                width,
                height,
                type,
                flags,
                android.graphics.PixelFormat.TRANSLUCENT
        );
    }

    private Notification buildNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "RAutoClick 悬浮控制",
                    NotificationManager.IMPORTANCE_LOW
            );
            manager.createNotificationChannel(channel);
        }
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                        ? PendingIntent.FLAG_IMMUTABLE
                        : 0
        );
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setContentTitle("RAutoClick")
                .setContentText("悬浮控制正在运行")
                .setSmallIcon(R.drawable.ic_bubble)
                .setContentIntent(pendingIntent)
                .build();
    }

    private void openAccessibilitySettings() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
    }

    private void updateStatus(String message) {
        if (statusText == null) {
            return;
        }
        ClickController controller = ClickController.get();
        String state;
        if (controller.isRunning()) {
            String total = controller.total() == Integer.MAX_VALUE ? "无限" : String.valueOf(controller.total());
            state = "进度 " + controller.completed() + "/" + total + (controller.isPaused() ? " 已暂停" : " 点击中");
        } else {
            state = message == null ? "待开始" : message;
        }
        statusText.setText(state);
        ClickConfig shown = controller.isRunning() ? controller.activeConfig() : config;
        startButton.setEnabled(!controller.isRunning());
        selectButton.setEnabled(!controller.isRunning());
        pauseButton.setEnabled(controller.isRunning());
        selectButton.setText(config.randomPoint ? "选区" : "定点");
        boolean changed = preview.draft != shown;
        if (changed) {
            preview.draft = shown;
            preview.invalidate();
        }
        int visibility = shown.infinite ? View.GONE : View.VISIBLE;
        if (!controller.isRunning() || changed) {
            timer.setVisibility(visibility);
            updateTimer.run();
        }
        if (pauseButton != null) {
            pauseButton.setText(controller.isPaused() ? "继续" : "暂停");
        }
    }

    private int dp(int value) {
        return UiTheme.dp(this, value);
    }

    private final class DragTouchListener implements View.OnTouchListener {
        private final WindowManager.LayoutParams params;
        private int startX;
        private int startY;
        private float touchX;
        private float touchY;
        private boolean moved;

        DragTouchListener(WindowManager.LayoutParams params) {
            this.params = params;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    markInteraction();
                    startX = params.x;
                    startY = params.y;
                    touchX = event.getRawX();
                    touchY = event.getRawY();
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int dx = Math.round(event.getRawX() - touchX);
                    int dy = Math.round(event.getRawY() - touchY);
                    if (Math.abs(dx) + Math.abs(dy) > dp(4)) {
                        moved = true;
                    }
                    if (!moved) {
                        return true;
                    }
                    moveControl(v, params, startX - dx, startY + dy);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved) {
                        v.performClick();
                    }
                    scheduleCollapse();
                    return true;
                default:
                    return false;
            }
        }
    }

    private final class RegionOverlayView extends View {
        private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int[] screenLocation = new int[2];
        private ClickConfig draft;
        private final boolean previewOnly;
        private boolean returnToMain;
        private final boolean selectingRandomRange;
        private float downX;
        private float downY;
        private boolean draggingExisting;
        private ButtonMode buttonMode = ButtonMode.NONE;

        RegionOverlayView(Context context, ClickConfig config, boolean previewOnly) {
            super(context);
            this.previewOnly = previewOnly;
            this.draft = config;
            this.selectingRandomRange = config.randomPoint;
            dimPaint.setColor(Color.argb(128, 24, 26, 32));
            shapePaint.setStyle(Paint.Style.STROKE);
            shapePaint.setStrokeWidth(dp(previewOnly ? 1 : 3));
            shapePaint.setColor(previewOnly ? theme.accentStrong : theme.accentSoft);
            handlePaint.setColor(theme.accent);
            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(dp(15));
            textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            setBackgroundColor(Color.TRANSPARENT);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            captureScreenLocation();
            if (previewOnly) {
                canvas.translate(-screenLocation[0], -screenLocation[1]);
                if (draft.randomPoint) {
                    canvas.drawRect(draft.rect(), shapePaint);
                } else {
                    canvas.drawCircle(draft.fixedX, draft.fixedY, dp(10), shapePaint);
                }
                return;
            }
            canvas.drawRect(0, 0, getWidth(), getHeight(), dimPaint);

            if (selectingRandomRange) {
                rect.set(draft.rect());
                rect.offset(-screenLocation[0], -screenLocation[1]);
                canvas.drawRect(rect, shapePaint);
                canvas.drawCircle(rect.left, rect.top, dp(7), handlePaint);
                canvas.drawCircle(rect.right, rect.bottom, dp(7), handlePaint);
            } else {
                float localFixedX = screenToLocalX(draft.fixedX);
                float localFixedY = screenToLocalY(draft.fixedY);
                canvas.drawCircle(localFixedX, localFixedY, dp(20), shapePaint);
                canvas.drawCircle(localFixedX, localFixedY, dp(7), handlePaint);
            }

            drawButton(canvas, 0, "保存");
            drawButton(canvas, 1, "取消");
            textPaint.setColor(Color.WHITE);
            canvas.drawText(selectingRandomRange
                    ? "拖动屏幕选择矩形范围，底部按钮可保存或取消"
                    : "点击或拖动选择固定点击点", dp(16), dp(34), textPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            captureScreenLocation();
            float localX = event.getX();
            float localY = event.getY();
            float screenX = localToScreenX(localX);
            float screenY = localToScreenY(localY);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = screenX;
                    downY = screenY;
                    buttonMode = hitButton(localX, localY);
                    if (buttonMode != ButtonMode.NONE) {
                        return true;
                    }
                    if (!selectingRandomRange) {
                        draft.fixedX = clamp(screenX, screenLeft(), screenRight());
                        draft.fixedY = clamp(screenY, screenTop(), screenBottom());
                        invalidate();
                        return true;
                    }
                    draggingExisting = hitExistingShape(screenX, screenY);
                    if (!draggingExisting) {
                        draft.left = screenX;
                        draft.top = screenY;
                        draft.right = screenX + 1;
                        draft.bottom = screenY + 1;
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (buttonMode != ButtonMode.NONE) {
                        return true;
                    }
                    if (!selectingRandomRange) {
                        draft.fixedX = clamp(screenX, screenLeft(), screenRight());
                        draft.fixedY = clamp(screenY, screenTop(), screenBottom());
                        invalidate();
                        return true;
                    }
                    if (draggingExisting) {
                        float dx = screenX - downX;
                        float dy = screenY - downY;
                        draft.left += dx;
                        draft.right += dx;
                        draft.top += dy;
                        draft.bottom += dy;
                        downX = screenX;
                        downY = screenY;
                    } else {
                        draft.right = screenX;
                        draft.bottom = screenY;
                    }
                    clampToScreen();
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    ButtonMode upMode = hitButton(localX, localY);
                    if (buttonMode != ButtonMode.NONE && buttonMode == upMode) {
                        handleButton(upMode);
                    }
                    buttonMode = ButtonMode.NONE;
                    draggingExisting = false;
                    return true;
                default:
                    return true;
            }
        }

        private boolean hitExistingShape(float x, float y) {
            RectF current = draft.rect();
            return current.contains(x, y);
        }

        private void clampToScreen() {
            float left = screenLeft();
            float top = screenTop();
            float right = screenRight();
            float bottom = screenBottom();
            draft.left = clamp(draft.left, left, right);
            draft.right = clamp(draft.right, left, right);
            draft.top = clamp(draft.top, top, bottom);
            draft.bottom = clamp(draft.bottom, top, bottom);
        }

        private void handleButton(ButtonMode mode) {
            if (mode == ButtonMode.SAVE) {
                draft.save(FloatingControlService.this);
                MainActivity.reloadVisibleForm();
            }
            removeRegionOverlay();
            refreshSettings();
            if (mode == ButtonMode.SAVE) {
                updateStatus(selectingRandomRange ? "已保存范围" : "已保存固定点");
            } else if (returnToMain) {
                openMain();
            }
        }

        private void drawButton(Canvas canvas, int index, String text) {
            float width = dp(96);
            float height = dp(42);
            float gap = dp(12);
            float total = width * 2 + gap;
            float left = (getWidth() - total) / 2f + index * (width + gap);
            float top = getHeight() - dp(70);
            Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            boolean quiet = index == 1;
            buttonPaint.setColor(quiet ? UiTheme.withAlpha(Color.WHITE, 238) : theme.accent);
            RectF button = new RectF(left, top, left + width, top + height);
            canvas.drawRoundRect(button, dp(18), dp(18), buttonPaint);
            textPaint.setColor(quiet ? theme.text : theme.onAccent());
            Paint.FontMetrics metrics = textPaint.getFontMetrics();
            float textX = left + (width - textPaint.measureText(text)) / 2f;
            float textY = top + (height - metrics.bottom + metrics.top) / 2f - metrics.top;
            canvas.drawText(text, textX, textY, textPaint);
        }

        private ButtonMode hitButton(float x, float y) {
            float width = dp(96);
            float height = dp(42);
            float gap = dp(12);
            float total = width * 2 + gap;
            float top = getHeight() - dp(70);
            for (int i = 0; i < 2; i++) {
                float left = (getWidth() - total) / 2f + i * (width + gap);
                if (x >= left && x <= left + width && y >= top && y <= top + height) {
                    return i == 0 ? ButtonMode.SAVE : ButtonMode.CANCEL;
                }
            }
            return ButtonMode.NONE;
        }

        private float clamp(float value, float min, float max) {
            return Math.max(min, Math.min(max, value));
        }

        private void captureScreenLocation() {
            getLocationOnScreen(screenLocation);
        }

        private float localToScreenX(float localX) {
            return screenLocation[0] + localX;
        }

        private float localToScreenY(float localY) {
            return screenLocation[1] + localY;
        }

        private float screenToLocalX(float screenX) {
            return screenX - screenLocation[0];
        }

        private float screenToLocalY(float screenY) {
            return screenY - screenLocation[1];
        }

        private float screenLeft() {
            return screenLocation[0];
        }

        private float screenTop() {
            return screenLocation[1];
        }

        private float screenRight() {
            return screenLocation[0] + Math.max(1, getWidth());
        }

        private float screenBottom() {
            return screenLocation[1] + Math.max(1, getHeight());
        }
    }

    private enum ButtonMode {
        NONE,
        SAVE,
        CANCEL
    }
}
