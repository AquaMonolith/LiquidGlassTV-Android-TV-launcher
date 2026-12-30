package com.liquidglasstv.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.animation.AccelerateDecelerateInterpolator;

import com.liquidglasstv.launcher.ui.DockGeometry;

public class GlassEdgeDrawable extends Drawable {
    private static final int MAX_GLOW_ALPHA = 0x99;
    private static final float DIAGONAL = .70710678f;

    private final float density;
    private final float rimWidth;
    private final float bright;
    private final boolean capsule;
    private final float cornerPx;
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweepPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();
    private final Matrix sweepMatrix = new Matrix();
    private int glowColor;
    private float glowIntensity;
    private float sweepProgress = -1f;
    private ValueAnimator pulseAnimator;
    private ValueAnimator sweepAnimator;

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
        sweepPaint.setStyle(Paint.Style.FILL);
    }

    public void setAmbientGlow(int color, float intensity) {
        setAmbientGlow(color, intensity, false);
    }

    public void setAmbientGlow(int color, float intensity, boolean animatePulse) {
        stopPulse();
        glowColor = color;
        glowIntensity = Math.max(0f, Math.min(1f, intensity));
        boolean canPulse = animatePulse && glowIntensity > 0.01f
                && ValueAnimator.areAnimatorsEnabled();
        if (canPulse) {
            pulseAnimator = ValueAnimator.ofFloat(0.65f, 1.0f);
            pulseAnimator.setDuration(1400L);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
            pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            pulseAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator animation) {
                    if (getCallback() == null) {
                        stopPulse();
                        return;
                    }
                    glowIntensity = (Float) animation.getAnimatedValue();
                    updateGlowShader(getBounds());
                    invalidateSelf();
                }
            });
            pulseAnimator.start();
        } else {
            updateGlowShader(getBounds());
            invalidateSelf();
        }
    }

    /** One-shot diagonal light sweep across the glass when the tile receives focus. */
    public void triggerSweep() {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        stopSweep();
        sweepProgress = 0f;
        sweepAnimator = ValueAnimator.ofFloat(0f, 1f);
        // One broad, softly feathered reflection, not a narrow flashing streak.
        sweepAnimator.setDuration(620L);
        sweepAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        sweepAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator animation) {
                if (getCallback() == null) {
                    stopSweep();
                    return;
                }
                sweepProgress = (Float) animation.getAnimatedValue();
                invalidateSelf();
            }
        });
        sweepAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                sweepProgress = -1f;
                sweepAnimator = null;
                invalidateSelf();
            }
        });
        sweepAnimator.start();
    }

    private void stopPulse() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        glowIntensity = 0f;
        glowPaint.setShader(null);
    }

    private void stopSweep() {
        if (sweepAnimator != null) {
            sweepAnimator.cancel();
            sweepAnimator = null;
        }
        sweepProgress = -1f;
    }

    /** Losing focus aborts the pass immediately; no reflection animates on neighbors. */
    public void cancelSweep() {
        stopSweep();
        invalidateSelf();
    }

    @Override
    public boolean setVisible(boolean visible, boolean restart) {
        if (!visible) {
            stopPulse();
            stopSweep();
            invalidateSelf();
        }
        return super.setVisible(visible, restart);
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float h = b.height();
        float w = rimWidth;
        rim.setStrokeWidth(w);
        inner.setStrokeWidth(Math.max(1f, Math.min(w * 0.8f, 1.6f * density)));
        rim.setShader(new LinearGradient(0, b.top, b.right, b.bottom,
                new int[]{white(0xFF), white(0xE8), white(0xC8)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, b.top, 0, b.top + h * 0.5f,
                new int[]{white(0x2E), 0x00FFFFFF}, null, Shader.TileMode.CLAMP));

        // A warm solar highlight with transparent outer shoulders. The shader's
        // normal points down and right, making the visible band truly diagonal.
        float band = reflectionHalfWidth(b);
        float offset = band * DIAGONAL;
        sweepPaint.setShader(new LinearGradient(-offset, -offset, offset, offset,
                new int[]{0x00FFF4DC, solar(0x0B, 0xFFF4DC), solar(0x27, 0xFFF0CF),
                        solar(0x42, 0xFFF9E8), solar(0x22, 0xFFFFFF),
                        solar(0x08, 0xFFFFFF), 0x00FFFFFF},
                new float[]{0f, .20f, .37f, .50f, .64f, .82f, 1f}, Shader.TileMode.CLAMP));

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

    private float reflectionHalfWidth(Rect bounds) {
        return Math.max(4f * density, Math.min(bounds.width(), bounds.height()) * .37f);
    }

    private int solar(int alpha, int rgb) {
        return (scaledAlpha(alpha) << 24) | (rgb & 0xFFFFFF);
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
        if (b.isEmpty()) return;

        float radius = cornerPx > 0 ? cornerPx
                : capsule ? Math.min(b.width(), b.height()) / 2f : 0.225f * b.width();
        rect.set(b);

        boolean needClip = (glowIntensity > 0.01f && glowPaint.getShader() != null)
                || (sweepProgress >= 0f && sweepPaint.getShader() != null);

        if (needClip) {
            clipPath.reset();
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clipPath);

            if (glowIntensity > 0.01f && glowPaint.getShader() != null) {
                c.drawRect(rect, glowPaint);
            }
            if (sweepProgress >= 0f && sweepPaint.getShader() != null) {
                // Sweep from completely outside the top-left corner to outside
                // the bottom-right, both ends transparent; clip to the icon outline.
                float offset = DockGeometry.diagonalReflectionOffset(
                        b.width(), b.height(), reflectionHalfWidth(b), sweepProgress);
                sweepMatrix.setTranslate(b.exactCenterX() + offset, b.exactCenterY() + offset);
                sweepPaint.getShader().setLocalMatrix(sweepMatrix);
                c.drawRect(rect, sweepPaint);
            }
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
        sweepPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        rim.setColorFilter(colorFilter);
        inner.setColorFilter(colorFilter);
        sheen.setColorFilter(colorFilter);
        glowPaint.setColorFilter(colorFilter);
        sweepPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
