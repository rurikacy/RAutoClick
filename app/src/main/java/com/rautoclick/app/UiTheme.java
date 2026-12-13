package com.rautoclick.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.widget.TextView;

final class UiTheme {
    private static final int ACCENT = Color.rgb(156, 77, 251); // #9C4DFB

    final int accent;
    final int accentStrong;
    final int accentSoft;
    final int background;
    final int surface;
    final int surfaceHigh;
    final int text;
    final int subtext;
    final int outline;
    final int success;
    final int danger;

    private UiTheme(int accent) {
        this.accent = accent;
        this.accentStrong = Color.rgb(122, 44, 210);
        this.accentSoft = mix(Color.WHITE, accent, 0.12f);
        this.background = Color.rgb(247, 248, 250);
        this.surface = Color.WHITE;
        this.surfaceHigh = Color.rgb(243, 244, 247);
        this.text = Color.rgb(24, 26, 32);
        this.subtext = Color.rgb(105, 110, 122);
        this.outline = Color.rgb(213, 209, 224);
        this.success = Color.rgb(22, 138, 90);
        this.danger = Color.rgb(190, 52, 52);
    }

    static UiTheme from(Context context) {
        return new UiTheme(ACCENT);
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    Drawable rounded(int color, float radiusDp, Context context) {
        return new SmoothDrawable(color, 0, 0, dp(context, Math.round(radiusDp)));
    }

    Drawable stroked(int color, int strokeColor, float radiusDp, Context context) {
        return new SmoothDrawable(color, strokeColor, dp(context, 1), dp(context, Math.round(radiusDp)));
    }

    Drawable ripple(Drawable content, int rippleColor) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return new RippleDrawable(ColorStateList.valueOf(withAlpha(rippleColor, 40)), content, null);
        }
        return content;
    }

    void styleSystemBars(android.app.Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            activity.getWindow().setStatusBarColor(background);
            activity.getWindow().setNavigationBarColor(background);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            activity.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    void title(TextView view, float sizeSp) {
        view.setTextColor(text);
        view.setTextSize(sizeSp);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setIncludeFontPadding(false);
    }

    void body(TextView view, float sizeSp) {
        view.setTextColor(subtext);
        view.setTextSize(sizeSp);
        view.setIncludeFontPadding(true);
    }

    int onAccent() {
        return isLight(accent) ? Color.rgb(24, 26, 32) : Color.WHITE;
    }

    static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    static int mix(int base, int overlay, float amount) {
        float keep = 1f - amount;
        return Color.rgb(
                Math.round(Color.red(base) * keep + Color.red(overlay) * amount),
                Math.round(Color.green(base) * keep + Color.green(overlay) * amount),
                Math.round(Color.blue(base) * keep + Color.blue(overlay) * amount)
        );
    }

    private static final class SmoothDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final int strokeWidth;
        private final float radius;

        SmoothDrawable(int fillColor, int strokeColor, int strokeWidth, float radius) {
            this.strokeWidth = strokeWidth;
            this.radius = radius;
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokeWidth);
            strokePaint.setColor(strokeColor);
        }

        @Override
        public void draw(Canvas canvas) {
            float inset = strokeWidth > 0 ? strokeWidth / 2f : 0f;
            rect.set(getBounds());
            rect.inset(inset, inset);
            buildContinuousRoundRect(rect, Math.min(radius, Math.min(rect.width(), rect.height()) / 2f), path);
            canvas.drawPath(path, fillPaint);
            if (strokeWidth > 0) {
                canvas.drawPath(path, strokePaint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            strokePaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        private static void buildContinuousRoundRect(RectF r, float radius, Path out) {
            out.reset();
            out.moveTo(r.left + radius, r.top);
            out.lineTo(r.right - radius, r.top);
            appendSuperellipseCorner(out, r.right - radius, r.top + radius, radius, -Math.PI / 2d, 0d);
            out.lineTo(r.right, r.bottom - radius);
            appendSuperellipseCorner(out, r.right - radius, r.bottom - radius, radius, 0d, Math.PI / 2d);
            out.lineTo(r.left + radius, r.bottom);
            appendSuperellipseCorner(out, r.left + radius, r.bottom - radius, radius, Math.PI / 2d, Math.PI);
            out.lineTo(r.left, r.top + radius);
            appendSuperellipseCorner(out, r.left + radius, r.top + radius, radius, Math.PI, Math.PI * 1.5d);
            out.close();
        }

        private static void appendSuperellipseCorner(Path out, float centerX, float centerY,
                                                     float radius, double start, double end) {
            double exponent = 4.6d;
            int steps = Math.max(8, Math.min(18, Math.round(radius / 3f)));
            for (int i = 1; i <= steps; i++) {
                double t = start + (end - start) * i / steps;
                double cos = Math.cos(t);
                double sin = Math.sin(t);
                float x = centerX + signedPow(cos, 2d / exponent) * radius;
                float y = centerY + signedPow(sin, 2d / exponent) * radius;
                out.lineTo(x, y);
            }
        }

        private static float signedPow(double value, double power) {
            double magnitude = Math.pow(Math.abs(value), power);
            return (float) (value < 0d ? -magnitude : magnitude);
        }
    }

    private static boolean isLight(int color) {
        double r = Color.red(color) / 255d;
        double g = Color.green(color) / 255d;
        double b = Color.blue(color) / 255d;
        double luminance = 0.2126d * r + 0.7152d * g + 0.0722d * b;
        return luminance > 0.58d;
    }
}
