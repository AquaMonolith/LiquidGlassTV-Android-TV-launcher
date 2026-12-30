package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.text.Layout;
import android.widget.TextView;

import com.liquidglasstv.launcher.perf.DeviceProfile;
import com.liquidglasstv.launcher.perf.FramePacer;
import com.liquidglasstv.launcher.ui.AnimPolicy;

import java.util.Random;

/** Transparent, bounded particles drawn only underneath the weather widget's contents. */
public class WeatherFxView extends View {
    public static final int CLEAR = WeatherEffectPolicy.CLEAR;
    public static final int RAIN = WeatherEffectPolicy.RAIN;
    public static final int SNOW = WeatherEffectPolicy.SNOW;
    public static final int SUN = WeatherEffectPolicy.SUN;
    public static final int CLOUD = WeatherEffectPolicy.CLOUD;
    public static final int FOG = WeatherEffectPolicy.FOG;
    public static final int THUNDER = WeatherEffectPolicy.THUNDER;
    public static final int NIGHT = WeatherEffectPolicy.NIGHT;

    private static final int MAX = 24;
    private static final float OPACITY = .62f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF spriteBounds = new RectF();
    private final RectF textBounds = new RectF();
    private final RectF pendingBounds = new RectF();
    private final Path boltPath = new Path();
    private final Random random = new Random();
    private final float density;
    private final FramePacer framePacer = new FramePacer();

    private final float[] xs = new float[MAX], ys = new float[MAX], speed = new float[MAX],
            size = new float[MAX], phase = new float[MAX];
    private int mode = CLEAR, count;
    private boolean requested, running;
    private long lastNanos;
    private float elapsed;
    private Bitmap sprite;
    private final Runnable motionRecheck = new Runnable() {
        @Override public void run() {
            if (!requested || !isAttachedToWindow()) return;
            updateRunning();
            if (!running && requested && mode != CLEAR && isShown()) postDelayed(this, 1000L);
        }
    };
    private final ViewTreeObserver.OnPreDrawListener textLayoutListener = () -> {
        if (requested && mode != CLEAR) updateTextBounds();
        return true;
    };

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long nanos) {
            if (!running) return;
            if (!shouldRun()) {
                stopFrames();
                if (requested && mode != CLEAR && isShown()) {
                    removeCallbacks(motionRecheck);
                    postDelayed(motionRecheck, 1000L);
                }
                return;
            }
            if (framePacer.shouldDraw(nanos, DeviceProfile.get(getContext()).targetFps())) {
                float dt = lastNanos == 0L ? .016f : Math.min(.05f, (nanos - lastNanos) / 1e9f);
                lastNanos = nanos;
                elapsed += dt;
                step(dt / .033f);
                postInvalidateOnAnimation();
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public WeatherFxView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public int getMode() {
        return mode;
    }

    public void setMode(int value) {
        int next = value >= CLEAR && value <= NIGHT ? value : CLEAR;
        // A handful of larger, fully edge-faded cloud/fog sprites can all be invisible
        // simultaneously. Keep enough even on the lowest graphics tier.
        int desired = next == CLOUD ? 24 : next == FOG ? 24 : next == NIGHT ? 32
                : next == SUN ? 44 : next == THUNDER ? 80 : next == RAIN ? 74 : next == SNOW ? 66 : 0;
        int nextCount = Math.min(MAX, WeatherEffectPolicy.cardParticles(
                DeviceProfile.get(getContext()).weatherParticles(desired)));
        if (next == mode && nextCount == count) return;
        stopFrames();
        if (next != mode && sprite != null) {
            // Previous cached sprite will be collected after any in-flight display list draws.
            sprite = null;
        }
        mode = next;
        count = nextCount;
        elapsed = 0f;
        for (int i = 0; i < count; i++) {
            // Stratify the initial positions in the visible center. Also gives the
            // static reduced-motion state an intelligible weather pattern.
            xs[i] = .18f + .64f * (i + random.nextFloat()) / Math.max(1, count);
            ys[i] = next == CLOUD ? .36f + .28f * random.nextFloat()
                    : .22f + .56f * random.nextFloat();
            if (next == CLOUD) xs[i] = WeatherEffectPolicy.cloudPosition(0f, i, count);
            speed[i] = (near(i) ? .9f : .45f) + random.nextFloat() * .5f;
            size[i] = .7f + random.nextFloat() * .55f;
            phase[i] = random.nextFloat() * 6.28f;
        }
        invalidate();
        if (requested) updateTextBounds();
        else updateRunning();
    }

    public void resume() {
        requested = true;
        updateTextBounds();
        if (!running && mode != CLEAR && isShown()) {
            removeCallbacks(motionRecheck);
            postDelayed(motionRecheck, 1000L);
        }
    }

    public void stop() {
        requested = false;
        removeCallbacks(motionRecheck);
        stopFrames();
        invalidate();
    }

    private boolean shouldRun() {
        return requested && mode != CLEAR && isAttachedToWindow()
                && isShown() && getWindowVisibility() == VISIBLE
                && !textBounds.isEmpty() && getWidth() > 0 && getHeight() > 0
                && AnimPolicy.ambientEnabled(getContext());
    }

    private void updateRunning() {
        if (framePacer == null) return; // A visibility callback can run in View's constructor.
        if (shouldRun()) {
            if (!running) {
                running = true;
                lastNanos = 0L;
                framePacer.reset();
                Choreographer.getInstance().postFrameCallback(frame);
            }
        } else {
            stopFrames();
        }
    }

    private void stopFrames() {
        running = false;
        framePacer.reset();
        Choreographer.getInstance().removeFrameCallback(frame);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(textLayoutListener);
        updateTextBounds();
    }

    @Override protected void onDetachedFromWindow() {
        if (getViewTreeObserver().isAlive()) {
            getViewTreeObserver().removeOnPreDrawListener(textLayoutListener);
        }
        removeCallbacks(motionRecheck);
        stopFrames();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateRunning();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateRunning();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (requested) updateTextBounds();
    }

    /** Derive the effect viewport from actual rendered text, not the often much wider card. */
    private void updateTextBounds() {
        if (framePacer == null) return;
        pendingBounds.setEmpty();
        if (getParent() instanceof ViewGroup && getWidth() > 0 && getHeight() > 0) {
            ViewGroup card = (ViewGroup) getParent();
            if (card.getScaleX() > 0f && card.getScaleY() > 0f && card.isShown()) {
                // All weather styles (including generated forecast cells) share this parent.
                for (int i = 0; i < card.getChildCount(); i++) {
                    View child = card.getChildAt(i);
                    if (child != this) collectTextBounds(child, -getLeft(), -getTop());
                }
                if (!pendingBounds.isEmpty()) {
                    // A tiny breathing space for the fade, never the card's full width.
                    float margin = dp(4f);
                    pendingBounds.inset(-margin, -margin);
                    if (!pendingBounds.intersect(0, 0, getWidth(), getHeight())) pendingBounds.setEmpty();
                }
            }
        }
        if (!textBounds.equals(pendingBounds)) {
            textBounds.set(pendingBounds);
            invalidate();
        }
        updateRunning();
    }

    private void collectTextBounds(View view, float parentX, float parentY) {
        if (view == this || view.getVisibility() != VISIBLE || view.getAlpha() <= 0f) return;
        float x = parentX + view.getX() - view.getScrollX();
        float y = parentY + view.getY() - view.getScrollY();
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            Layout layout = text.getLayout();
            if (layout == null || text.length() == 0) return;
            float leftPad = text.getCompoundPaddingLeft();
            float topPad = text.getTotalPaddingTop();
            for (int i = 0; i < layout.getLineCount(); i++) {
                float left = Math.max(0, leftPad + layout.getLineLeft(i));
                float right = Math.min(text.getWidth(), leftPad + layout.getLineRight(i));
                float top = Math.max(0, topPad + layout.getLineTop(i));
                float bottom = Math.min(text.getHeight(), topPad + layout.getLineBottom(i));
                if (right > left && bottom > top) {
                    pendingBounds.union(x + left, y + top, x + right, y + bottom);
                }
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTextBounds(group.getChildAt(i), x, y);
            }
        }
    }

    private static boolean near(int index) {
        return index % 3 == 0;
    }

    private void step(float k) {
        for (int i = 0; i < count; i++) {
            float v = speed[i] * k;
            if (mode == RAIN || mode == THUNDER) {
                ys[i] += .045f * v;
                xs[i] -= .0025f * v;
                if (ys[i] > 1.14f) { ys[i] = -.14f; xs[i] = random.nextFloat(); }
            } else if (mode == SNOW) {
                ys[i] += .0085f * v;
                xs[i] += (float) Math.sin(elapsed * .9f + phase[i]) * .0012f * k;
                if (ys[i] > 1.12f) { ys[i] = -.12f; xs[i] = random.nextFloat(); }
            } else if (mode == SUN || mode == NIGHT) {
                ys[i] -= (mode == NIGHT ? .0007f : .003f) * v;
                xs[i] += (float) Math.sin(elapsed * .6f + phase[i]) * .0008f * k;
                if (ys[i] < -.12f) { ys[i] = 1.12f; xs[i] = random.nextFloat(); }
            } else if (mode == CLOUD) {
                xs[i] = WeatherEffectPolicy.cloudPosition(elapsed, i, count);
            } else if (mode == FOG) {
                xs[i] += .004f * v;
                ys[i] += (float) Math.sin(elapsed * .3f + phase[i]) * .0003f * k;
                if (xs[i] > 1.3f) { xs[i] = -.3f; ys[i] = .32f + .36f * random.nextFloat(); }
            }
            // Cloud/fog wrap outside the card. Do not send them straight back
            // to the right edge with the precipitation/stars' wrap rule.
            if (mode != CLOUD && mode != FOG) {
                if (xs[i] < -.16f) xs[i] = 1.16f;
                else if (xs[i] > 1.3f) xs[i] = -.16f;
            }
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = (int) textBounds.width(), h = (int) textBounds.height();
        if (!requested || mode == CLEAR || w <= 0 || h <= 0) return;
        ensureSprite();
        int checkpoint = canvas.save();
        canvas.translate(textBounds.left, textBounds.top);
        canvas.clipRect(0, 0, w, h);
        // No background, tint, full-card wash or plate: only individual fading sprites.
        float fade = Math.max(1f, Math.min(dp(12f), Math.min(w, h) * .19f));
        for (int i = 0; i < count; i++) {
            boolean near = near(i);
            float x = xs[i] * w, y = ys[i] * h;
            float sw, sh, opacity;
            if (mode == RAIN || mode == THUNDER) {
                sw = dp((near ? 7f : 5f) * size[i]);
                sh = dp((near ? 24f : 16f) * size[i]);
                opacity = near ? .9f : .48f;
            } else if (mode == SNOW || mode == SUN || mode == NIGHT) {
                sw = sh = dp((near ? 9f : 5f) * size[i]);
                opacity = near ? .9f : .5f;
                if (mode == SUN || mode == NIGHT)
                    opacity *= .79f + .21f * (float) Math.sin(elapsed * 1.6f + phase[i]);
            } else if (mode == CLOUD) {
                // A recognizable cloud silhouette at all card sizes, rather than a fading circle.
                sw = Math.min(dp((near ? 86f : 66f) * size[i]), w * .42f);
                sh = Math.min(sw * .50f, h * .42f);
                sw = sh * 2f;
                opacity = near ? .91f : .78f;
            } else {
                sw = dp((near ? 95f : 70f) * size[i]);
                sh = dp((near ? 44f : 32f) * size[i]);
                y = (.35f + .65f * ys[i]) * h;
                opacity = .63f;
            }
            // Keep enough room for both side and vertical fades, even in the compact weather line.
            sw = Math.min(sw, w * .53f);
            sh = Math.min(sh, h * .42f);
            float alpha = WeatherEffectPolicy.edgeOpacity(x, y, w, h, sw, sh, fade);
            if (alpha <= 0f) continue;
            paint.setAlpha(Math.round(255f * (mode == CLOUD ? .88f : OPACITY) * opacity * alpha));
            spriteBounds.set(x - sw / 2f, y - sh / 2f, x + sw / 2f, y + sh / 2f);
            canvas.drawBitmap(sprite, null, spriteBounds, paint);
        }
        if (mode == THUNDER) drawLightning(canvas, w, h);
        canvas.restoreToCount(checkpoint);
    }

    private void ensureSprite() {
        if (sprite != null) return;
        if (mode == RAIN || mode == THUNDER) {
            int w = Math.max(6, Math.round(dp(7))), h = Math.max(14, Math.round(dp(26)));
            sprite = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(0, 0, 0, h, 0x00FFFFFF, 0xE0DAEFFF, Shader.TileMode.CLAMP));
            p.setStrokeWidth(Math.max(1f, dp(1.3f)));
            p.setStrokeCap(Paint.Cap.ROUND);
            new Canvas(sprite).drawLine(w * .7f, dp(1), w * .3f, h - dp(1), p);
        } else if (mode == CLOUD) {
            sprite = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(sprite);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            Path cloud = new Path();
            cloud.moveTo(22f, 53f);
            cloud.cubicTo(5f, 53f, 2f, 29f, 25f, 26f);
            cloud.cubicTo(28f, 11f, 43f, 7f, 54f, 18f);
            cloud.cubicTo(65f, -1f, 93f, 5f, 96f, 27f);
            cloud.cubicTo(124f, 22f, 130f, 52f, 106f, 53f);
            cloud.close();
            // Tint and thin shaded edge give definition against both bright and dark wallpaper.
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0f, 5f, 0f, 54f,
                    new int[]{0xFFE5EEF7, 0xFFD4DDE8, 0xFF899BAE},
                    new float[]{0f, .52f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(cloud, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.7f);
            p.setColor(0xB050647A);
            c.drawPath(cloud, p);
        } else if (mode == NIGHT) {
            int px = Math.max(16, Math.round(dp(16)));
            sprite = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(sprite);
            float r = px / 2f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(r, r, r, 0xD4CDE5FF, 0x00CDE5FF, Shader.TileMode.CLAMP));
            c.drawCircle(r, r, r, p);
            p.setShader(null);
            p.setColor(0xE8F4F8FF);
            Path star = new Path();
            star.moveTo(r, r * .19f);
            star.lineTo(r * 1.16f, r * .84f);
            star.lineTo(r * 1.70f, r);
            star.lineTo(r * 1.16f, r * 1.16f);
            star.lineTo(r, r * 1.81f);
            star.lineTo(r * .84f, r * 1.16f);
            star.lineTo(r * .30f, r);
            star.lineTo(r * .84f, r * .84f);
            star.close();
            c.drawPath(star, p);
        } else {
            int px = Math.max(12, Math.round(dp(mode == CLOUD || mode == FOG ? 40 : 14)));
            int color = mode == SUN ? 0xE6FFDC88 : mode == FOG ? 0x90D7E3EE
                    : 0xE6FFFFFF;
            sprite = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            float r = px / 2f;
            p.setShader(new RadialGradient(r, r, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            new Canvas(sprite).drawCircle(r, r, r, p);
        }
    }

    private void drawLightning(Canvas canvas, int w, int h) {
        float phase = elapsed % 6.4f;
        float flash = phase < .18f ? (float) Math.sin(phase / .18f * Math.PI)
                : phase > .30f && phase < .42f ? .65f * (float) Math.sin((phase - .30f) / .12f * Math.PI) : 0f;
        if (flash <= .01f) return;
        int cycle = (int) (elapsed / 6.4f);
        float x = w * (.30f + .4f * ((cycle * 37 + 13) % 100) / 100f);
        float top = h * .18f, bottom = h * .7f;
        boltPath.reset();
        boltPath.moveTo(x, top);
        for (int i = 1; i <= 5; i++) {
            float dx = (float) Math.sin(cycle * 1.7f + i * 2.3f) * w * .035f;
            boltPath.lineTo(x + dx, top + (bottom - top) * i / 5f);
        }
        strokePaint.setColor(Color.argb((int) (120 * flash), 180, 215, 255));
        strokePaint.setStrokeWidth(dp(2.4f));
        canvas.drawPath(boltPath, strokePaint);
        strokePaint.setColor(Color.argb((int) (165 * flash), 248, 252, 255));
        strokePaint.setStrokeWidth(dp(1.1f));
        canvas.drawPath(boltPath, strokePaint);
    }

    private float dp(float value) {
        return value * density;
    }
}
