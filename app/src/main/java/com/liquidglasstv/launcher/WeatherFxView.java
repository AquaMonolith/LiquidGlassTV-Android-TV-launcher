package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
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

/** Layered optical weather particles, clipped to and drawn underneath the widget text. */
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
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF spriteBounds = new RectF();
    private final RectF textBounds = new RectF();
    private final RectF pendingBounds = new RectF();
    private final Random random = new Random();
    private final float density;
    private final FramePacer framePacer = new FramePacer();

    private final float[] xs = new float[MAX], ys = new float[MAX], speed = new float[MAX],
            size = new float[MAX], phase = new float[MAX];
    private int mode = CLEAR, count;
    private boolean requested, running;
    private boolean textBoundsDirty = true;
    private boolean lastTextParentDrawable;
    private long lastNanos;
    private float elapsed;
    private final Bitmap[][] textures = new Bitmap[NIGHT + 1][2];
    private final Bitmap[] stormCloud = new Bitmap[2], bolts = new Bitmap[2];
    private final Runnable motionRecheck = new Runnable() {
        @Override public void run() {
            if (!requested || !isAttachedToWindow()) return;
            updateRunning();
            if (!running && requested && mode != CLEAR && isShown()) postDelayed(this, 1000L);
        }
    };
    // Global layout covers child size, visibility, hierarchy and geometry changes.
    // Text with unchanged measured dimensions is refreshed explicitly by resume()
    // when MainActivity applies new weather data. Don't scan every TextView on
    // every animation frame. Parent movement/positive scaling moves text and
    // particles together; a change in drawable availability still needs a refresh.
    private final ViewTreeObserver.OnGlobalLayoutListener geometryListener =
            () -> textBoundsDirty = true;
    private final ViewTreeObserver.OnPreDrawListener textLayoutListener = () -> {
        if (requested && mode != CLEAR
                && (textBoundsDirty || textParentDrawable() != lastTextParentDrawable)) {
            textBoundsDirty = false;
            updateTextBounds();
        }
        return true;
    };

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long nanos) {
            if (!running) return;
            if (!shouldRun()) {
                stopFrames();
                invalidate(); // Remove a frozen storm pulse when reduced motion changes.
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
        textBoundsDirty = true;
        mode = next;
        count = nextCount;
        elapsed = 0f;
        for (int i = 0; i < count; i++) {
            // Stratify the initial positions in the visible center. Also gives the
            // static reduced-motion state an intelligible weather pattern.
            xs[i] = .10f + .80f * (i + random.nextFloat()) / Math.max(1, count);
            ys[i] = next == CLOUD ? .34f + .32f * random.nextFloat()
                    : next == FOG ? .42f + .24f * random.nextFloat()
                    : .13f + .74f * random.nextFloat();
            speed[i] = (near(i) ? .94f : .51f) + random.nextFloat() * .37f;
            size[i] = .78f + random.nextFloat() * .48f;
            phase[i] = random.nextFloat() * 6.28f;
        }
        if (mode != CLEAR) ensureTextures();
        invalidate();
        if (requested) updateTextBounds();
        else updateRunning();
    }

    public void resume() {
        requested = true;
        // A same-size text update can invalidate without a new global layout.
        textBoundsDirty = true;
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
        getViewTreeObserver().addOnGlobalLayoutListener(geometryListener);
        getViewTreeObserver().addOnPreDrawListener(textLayoutListener);
        textBoundsDirty = true;
        updateTextBounds();
    }

    @Override protected void onDetachedFromWindow() {
        if (getViewTreeObserver().isAlive()) {
            getViewTreeObserver().removeOnGlobalLayoutListener(geometryListener);
            getViewTreeObserver().removeOnPreDrawListener(textLayoutListener);
        }
        textBoundsDirty = true;
        removeCallbacks(motionRecheck);
        stopFrames();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        textBoundsDirty = true;
        updateRunning();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        textBoundsDirty = true;
        updateRunning();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        textBoundsDirty = true;
        if (requested) updateTextBounds();
    }

    private boolean textParentDrawable() {
        if (!(getParent() instanceof ViewGroup) || getWidth() <= 0 || getHeight() <= 0) return false;
        ViewGroup card = (ViewGroup) getParent();
        return card.getScaleX() > 0f && card.getScaleY() > 0f && card.isShown();
    }

    /** Derive the effect viewport from actual rendered text, not the often much wider card. */
    private void updateTextBounds() {
        if (framePacer == null) return;
        pendingBounds.setEmpty();
        lastTextParentDrawable = textParentDrawable();
        if (lastTextParentDrawable) {
            ViewGroup card = (ViewGroup) getParent();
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

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = (int) textBounds.width(), h = (int) textBounds.height();
        if (!requested || mode == CLEAR || w <= 0 || h <= 0) return;
        ensureTextures();
        int checkpoint = canvas.save();
        canvas.translate(textBounds.left, textBounds.top);
        canvas.clipRect(0, 0, w, h);
        // Keep the entire footprint within the actual text viewport, leaving its outer edge
        // transparent. Neither fog nor storm flash may flood the card or adjacent controls.
        float fade = Math.max(1f, Math.min(dp(9f), Math.min(w, h) * .13f));
        if (mode == THUNDER) drawStorm(canvas, w, h, fade);
        if (mode == SUN) {
            float diameter = Math.min(dp(50f), Math.min(w * .29f, h * .61f));
            float sunX = w * (.31f + .03f * (float)Math.sin(elapsed * .14f));
            drawTexture(canvas, textures[SUN][0], sunX, h * .39f,
                    diameter, diameter, w, h, fade, .60f);
        }

        // Paint distant particles first, near particles last; all depths move independently.
        for (int layer = 0; layer < 2; layer++) {
            for (int i = 0; i < count; i++) {
                boolean close = near(i);
                if (close != (layer == 1)) continue;
                float x = WeatherFxMotion.x(mode, elapsed, xs[i], speed[i], phase[i], i, count) * w;
                float y = WeatherFxMotion.y(mode, elapsed, ys[i], speed[i], phase[i]) * h;
                float sw, sh, opacity;
                int variant = close ? 0 : 1;
                if (mode == RAIN || mode == THUNDER) {
                    sh = dp((close ? 27f : 17f) * size[i]);
                    sh = Math.min(sh, h * .44f);
                    sw = sh * (48f / 112f);
                    opacity = close ? .94f : .65f;
                } else if (mode == SNOW) {
                    sw = sh = Math.min(dp((close ? 8.5f : 5f) * size[i]), h * .28f);
                    opacity = close ? .96f : .71f;
                } else if (mode == NIGHT) {
                    sw = sh = Math.min(dp((close ? 7f : 4.5f) * size[i]), h * .25f);
                    opacity = (close ? .83f : .62f) * WeatherFxMotion.twinkle(elapsed, phase[i]);
                } else if (mode == SUN) {
                    sw = sh = Math.min(dp((close ? 11f : 6f) * size[i]), h * .32f);
                    opacity = (close ? .75f : .50f) * WeatherFxMotion.twinkle(elapsed, phase[i]);
                } else if (mode == CLOUD) {
                    sw = Math.min(dp((close ? 90f : 72f) * size[i]), w * .42f);
                    sh = Math.min(sw * .50f, h * .44f);
                    sw = sh * 2f;
                    opacity = close ? .89f : .67f;
                    variant = i & 1;
                } else { // FOG
                    sw = Math.min(dp((close ? 120f : 85f) * size[i]), w * .46f);
                    sh = Math.min(sw * .34f, h * .34f);
                    opacity = close ? .75f : .57f;
                    variant = i & 1;
                }
                sw = Math.min(sw, w * .53f);
                sh = Math.min(sh, h * .44f);
                drawTexture(canvas, textures[mode][variant], x, y, sw, sh, w, h, fade, opacity);
            }
        }
        canvas.restoreToCount(checkpoint);
    }

    /** The localized cloud illumination and thin forked bolt sit behind the rain layer. */
    private void drawStorm(Canvas canvas, int w, int h, float fade) {
        float cloudW = Math.min(dp(82f), Math.min(w * .41f, h * .85f));
        float cloudH = Math.min(cloudW * .50f, h * .35f);
        float x1 = WeatherEffectPolicy.cloudPosition(elapsed * .55f, 0, 3) * w;
        float x2 = WeatherEffectPolicy.cloudPosition(elapsed * .55f, 1, 3) * w;
        float x3 = WeatherEffectPolicy.cloudPosition(elapsed * .55f, 2, 3) * w;
        drawTexture(canvas, stormCloud[0], x1, h * .31f, cloudW, cloudH, w, h, fade, .81f);
        drawTexture(canvas, stormCloud[1], x2, h * .27f, cloudW, cloudH, w, h, fade, .78f);
        drawTexture(canvas, stormCloud[0], x3, h * .32f, cloudW, cloudH, w, h, fade, .74f);

        float flash = running ? WeatherFxMotion.flash(elapsed) : 0f;
        if (flash <= .005f) return;
        float x = WeatherFxMotion.flashX(elapsed) * w;
        int variant = WeatherFxMotion.flashVariant(elapsed);
        // Brighten only a small, textured cloud at the strike origin. Never tint the screen.
        drawTexture(canvas, textures[CLOUD][variant], x, h * .29f,
                cloudW, cloudH, w, h, fade, .58f * flash);
        float boltH = h * .73f;
        float boltW = Math.min(w * .40f, boltH * .84f);
        drawTexture(canvas, bolts[variant], x, h * .50f,
                boltW, boltH, w, h, Math.max(1f, fade * .65f), .82f * flash);
    }

    private void drawTexture(Canvas canvas, Bitmap bitmap, float x, float y, float sw, float sh,
                             int w, int h, float fade, float opacity) {
        if (bitmap == null || sw <= 0f || sh <= 0f) return;
        float alpha = WeatherEffectPolicy.edgeOpacity(x, y, w, h, sw, sh, fade) * opacity;
        if (alpha <= .005f) return;
        paint.setAlpha(Math.min(255, Math.round(255f * alpha)));
        spriteBounds.set(x - sw / 2f, y - sh / 2f, x + sw / 2f, y + sh / 2f);
        canvas.drawBitmap(bitmap, null, spriteBounds, paint);
    }

    private void ensureTextures() {
        if (mode == CLEAR) return;
        for (int i = 0; i < 2; i++) {
            if (textures[mode][i] == null) {
                if (mode == THUNDER) {
                    if (textures[RAIN][i] == null) textures[RAIN][i] = bitmap(WeatherFxArt.make(RAIN, i));
                    textures[mode][i] = textures[RAIN][i];
                } else {
                    textures[mode][i] = mode == CLOUD ? cloudBitmap(i, false) : mode == FOG ? fogBitmap(i)
                            : bitmap(WeatherFxArt.make(mode, i));
                }
            }
            if (mode == THUNDER) {
                if (stormCloud[i] == null) stormCloud[i] = cloudBitmap(i, true);
                if (textures[CLOUD][i] == null) textures[CLOUD][i] = cloudBitmap(i, false);
                if (bolts[i] == null) bolts[i] = bitmap(WeatherFxArt.lightning(i));
            }
        }
    }

    // Original photoreal alpha textures; retain the compact procedural version only
    // as a decoder fallback. nodpi resources avoid device-density-dependent upscaling.
    private Bitmap cloudBitmap(int variant, boolean storm) {
        int res = storm ? (variant == 0 ? R.drawable.weather_storm_0 : R.drawable.weather_storm_1)
                : (variant == 0 ? R.drawable.weather_cloud_0 : R.drawable.weather_cloud_1);
        Bitmap art = BitmapFactory.decodeResource(getResources(), res);
        return art != null ? art : bitmap(WeatherFxArt.cloud(variant, storm));
    }

    private Bitmap fogBitmap(int variant) {
        int res = variant == 0 ? R.drawable.weather_fog_0 : R.drawable.weather_fog_1;
        Bitmap art = BitmapFactory.decodeResource(getResources(), res);
        return art != null ? art : bitmap(WeatherFxArt.make(FOG, variant));
    }

    private static Bitmap bitmap(WeatherFxArt.Texture art) {
        return Bitmap.createBitmap(art.pixels, art.width, art.height, Bitmap.Config.ARGB_8888);
    }

    private float dp(float value) {
        return value * density;
    }
}
