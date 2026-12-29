package com.liquidglasstv.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

public class GlassEdgeDrawable extends Drawable {
    private static final int MAX_GLOW_ALPHA = 0x45;

    private final float density;
    private final float rimWidth;
    private final float bright;
    private final boolean capsule;
    private final float cornerPx;
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();
    private int glowColor;
    private float glowIntensity;

    public GlassEdgeDrawable(float density, int thicknessSteps, int brightnessPercent, boolean capsule) {
        this(density, thicknessSteps, brightnessPercent, capsule, 0f);
    }

    public GlassEdgeDrawable(float density, int thicknessSteps, int brightnessPercent, float cornerPx) {
        this(density, thicknessSteps, brightnessPercent, false, cornerPx);
    }

    private GlassEdgeDrawable(float density, int thicknessSteps, int brightnessPercent,
                              boolean capsule, float cornerPx) {
        this.density = density;
        this.bright = Math.max(0, brightnessPercent) / 100f;
        this.rimWidth = Math.max(1f, thicknessSteps * 0.5f * density);
        this.capsule = capsule;
        this.cornerPx = cornerPx;
        rim.setStyle(Paint.Style.STROKE);
        inner.setStyle(Paint.Style.STROKE);
        inner.setColor(0x26000000);
        glowPaint.setStyle(Paint.Style.FILL);
    }

    public void setAmbientGlow(int color, float intensity) {
        glowColor = color;
        glowIntensity = Math.max(0f, Math.min(1f, intensity));
        updateGlowShader(getBounds());
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float h = b.height();
        float w = rimWidth;
        rim.setStrokeWidth(w);
        inner.setStrokeWidth(Math.max(1f, Math.min(w * 0.8f, 1.6f * density)));
        rim.setShader(new LinearGradient(0, b.top, b.right, b.bottom,
                new int[]{white(0xEE), white(0x35), coolBlue(0x38)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, b.top, 0, b.top + h * 0.5f,
                new int[]{white(0x2E), 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        updateGlowShader(b);
    }

    private void updateGlowShader(Rect b) {
        if (glowIntensity <= 0.01f || b == null || b.isEmpty()) {
            glowPaint.setShader(null);
            return;
        }
        float cx = b.centerX();
        float cy = b.top + b.height() * 0.88f;
        float radius = Math.max(b.width(), b.height()) * 0.85f;
        int alpha = Math.min(MAX_GLOW_ALPHA, Math.round(MAX_GLOW_ALPHA * glowIntensity));
        int center = (alpha << 24) | (glowColor & 0x00FFFFFF);
        int edge = center & 0x00FFFFFF;
        glowPaint.setShader(new RadialGradient(cx, cy, radius, center, edge, Shader.TileMode.CLAMP));
    }

    private int white(int alpha) {
        return (scaledAlpha(alpha) << 24) | 0xFFFFFF;
    }

    private int coolBlue(int alpha) {
        return (scaledAlpha(alpha) << 24) | 0x00C8E1FF;
    }

    private int scaledAlpha(int alpha) {
        return Math.min(255, Math.round(alpha * bright));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float radius = cornerPx > 0 ? cornerPx
                : capsule ? Math.min(b.width(), b.height()) / 2f : 0.225f * b.width();
        rect.set(b);
        if (glowIntensity > 0.01f && glowPaint.getShader() != null) {
            clipPath.reset();
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);
            c.drawRect(rect, glowPaint);
            c.restore();
        }
        c.drawRoundRect(rect, radius, radius, sheen);
        float half = rim.getStrokeWidth() / 2f;
        rect.inset(half, half);
        c.drawRoundRect(rect, radius - half, radius - half, rim);
        float in = rim.getStrokeWidth() + inner.getStrokeWidth() / 2f;
        rect.set(b);
        rect.inset(in, in);
        c.drawRoundRect(rect, radius - in, radius - in, inner);
    }

    @Override
    public void setAlpha(int alpha) {
        rim.setAlpha(alpha);
        inner.setAlpha(alpha);
        sheen.setAlpha(alpha);
        glowPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        rim.setColorFilter(colorFilter);
        inner.setColorFilter(colorFilter);
        sheen.setColorFilter(colorFilter);
        glowPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
