package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import com.liquidglasstv.launcher.perf.DeviceProfile;
import com.liquidglasstv.launcher.ui.AnimPolicy;

/**
 * Two static photographic foliage layers share a tiny real-glass-state LED atlas.
 * Lamps are embedded at explicitly authored photo anchors. The wire is buried in
 * the greenery; only tiny moulded sockets emerge. Reflections follow needle
 * luminance and alpha, never a large colored disk over empty wallpaper.
 */
abstract class FestiveDecorView extends View implements FestiveLayerState.Layer {
    private static final int SPRITE_W = 64, SPRITE_H = 112;
    private static final int REFLECTION_PX = FestiveReflectionRaster.SIZE;
    private static final int ORNAMENT_TILE = 128;
    // Anchors on the photographed branches, balanced but deliberately not symmetrical.
    // x, cap y, height relative to tree image, atlas column.
    private static final float[][] BAUBLES = {
            {.44f, .22f, .058f, 2}, {.60f, .31f, .059f, 3},
            {.36f, .42f, .065f, 4}, {.55f, .47f, .068f, 2},
            {.28f, .61f, .073f, 3}, {.67f, .65f, .073f, 4},
            {.45f, .72f, .077f, 2}, {.77f, .79f, .077f, 3},
            {.20f, .82f, .068f, 4},
            {.53f, .17f, .052f, 5}, {.31f, .35f, .059f, 6}, {.70f, .54f, .066f, 5}
    };
    // Two extra finishes from the original glass sprites: sapphire and silver.
    // The filter lives for the lifetime of the view class, not in the draw loop.
    private static final ColorMatrixColorFilter SAPPHIRE = new ColorMatrixColorFilter(new float[]{
            0f, 0f, 1f, 0f, 0f, .12f, .9f, 0f, 0f, 0f,
            1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f});
    private static final ColorMatrixColorFilter SILVER = silverFilter();

    private static ColorMatrixColorFilter silverFilter() {
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(.13f);
        return new ColorMatrixColorFilter(matrix);
    }
    private final Bitmap foliage;
    private final FestiveLayoutData.Lamp[] lamps;
    private final boolean tree;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF imageRect = new RectF(), lampRect = new RectF();
    private final Rect source = new Rect();
    private final float[] xs, ys, sizes, phases, brightness;
    private final RectF[] reflectionRects;
    private final Bitmap[] reflections;
    private static Bitmap atlas, ornaments, gifts, tinsel;
    private static FestiveFrameClock sharedClock;

    private final FestiveFrameClock clock;
    private Bitmap ledSprites, ornamentSprites, giftSprites;
    private final Bitmap tinselSprite;
    private static final Bitmap[] topGlows = new Bitmap[GarlandGeometry.COLOR_COUNT];
    private static final Bitmap[] treeGlows = new Bitmap[GarlandGeometry.COLOR_COUNT];
    private final Bitmap[] glows;
    private final RectF bloomRect = new RectF(), ornamentRect = new RectF();
    private boolean running, requested;
    private final FestiveFrameClock.Phase phase = new FestiveFrameClock.Phase();

    FestiveDecorView(Context context, int foliageResource, FestiveLayoutData.Lamp[] lamps,
                     boolean tree) {
        super(context);
        this.lamps = lamps;
        this.tree = tree;
        foliage = decode(context, foliageResource);
        ledSprites = sharedAtlas(context);
        ornamentSprites = tree ? sharedOrnaments(context) : null;
        giftSprites = tree ? sharedGifts(context) : null;
        tinselSprite = tree ? sharedTinsel() : null;
        glows = sharedGlows(tree);
        clock = sharedClock(context);
        xs = new float[lamps.length]; ys = new float[lamps.length];
        sizes = new float[lamps.length]; phases = new float[lamps.length];
        brightness = new float[lamps.length];
        reflectionRects = new RectF[lamps.length]; reflections = new Bitmap[lamps.length];
        for (int i = 0; i < lamps.length; i++) {
            reflectionRects[i] = new RectF();
            phases[i] = GarlandGeometry.phase(lamps[i].color, lamps[i].phaseOffset);
        }
        setWillNotDraw(false);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static Bitmap decode(Context c, int res) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeResource(c.getResources(), res, options);
    }

    private static synchronized Bitmap sharedAtlas(Context context) {
        if (atlas == null) atlas = decode(context, R.drawable.festive_led_atlas);
        return atlas;
    }

    private static synchronized Bitmap sharedOrnaments(Context context) {
        if (ornaments == null) ornaments = decode(context, R.drawable.festive_ornaments);
        return ornaments;
    }

    private static synchronized Bitmap sharedGifts(Context context) {
        if (gifts == null) gifts = decode(context, R.drawable.festive_gifts);
        return gifts;
    }

    private static synchronized Bitmap sharedTinsel() {
        if (tinsel == null) tinsel = FestiveTinsel.create();
        return tinsel;
    }

    private void drawGifts(Canvas canvas) {
        if (giftSprites == null) giftSprites = sharedGifts(getContext());
        Bitmap boxes = giftSprites;
        if (boxes == null) return;
        float width = imageRect.width() * .94f;
        float height = width * boxes.getHeight() / boxes.getWidth();
        float center = imageRect.centerX();
        ornamentRect.set(center - width / 2f, imageRect.bottom - height,
                center + width / 2f, imageRect.bottom);
        imagePaint.setAlpha(255);
        canvas.drawBitmap(boxes, null, ornamentRect, imagePaint);
    }

    private static synchronized Bitmap[] sharedGlows(boolean tree) {
        Bitmap[] glows = tree ? treeGlows : topGlows;
        for (int i = 0; i < glows.length; i++) {
            if (glows[i] != null) continue;
            int[] pixels = new int[REFLECTION_PX * REFLECTION_PX];
            int tint = GarlandGeometry.color(i) & 0xFFFFFF;
            for (int y = 0; y < REFLECTION_PX; y++) {
                for (int x = 0; x < REFLECTION_PX; x++) {
                    float dx = (x + .5f) * 2f / REFLECTION_PX - 1f;
                    float dy = (y + .5f) * 2f / REFLECTION_PX - 1f;
                    float falloff = Math.max(0f, 1f - dx*dx - dy*dy);
                    pixels[y * REFLECTION_PX + x] = (Math.round((tree ? 204f : 168f) * falloff * falloff) << 24) | tint;
                }
            }
            glows[i] = Bitmap.createBitmap(pixels, REFLECTION_PX, REFLECTION_PX, Bitmap.Config.ARGB_8888);
        }
        return glows;
    }

    private void drawOrnament(Canvas canvas, Bitmap sprites, int column, float x, float top,
                              float size, int opacity) {
        source.set(column * ORNAMENT_TILE, 0, (column + 1) * ORNAMENT_TILE, ORNAMENT_TILE);
        ornamentRect.set(x - size / 2f, top, x + size / 2f, top + size);
        imagePaint.setAlpha(opacity);
        canvas.drawBitmap(sprites, source, ornamentRect, imagePaint);
    }

    private void drawTreeOrnaments(Canvas canvas) {
        if (ornamentSprites == null) ornamentSprites = sharedOrnaments(getContext());
        Bitmap sprites = ornamentSprites;
        if (sprites == null) return;
        float h = imageRect.height(), w = imageRect.width();
        for (float[] ornament : BAUBLES) {
            int finish = (int) ornament[3];
            if (finish == 5) imagePaint.setColorFilter(SAPPHIRE);
            else if (finish == 6) imagePaint.setColorFilter(SILVER);
            drawOrnament(canvas, sprites, finish == 5 ? 2 : finish == 6 ? 3 : finish,
                    imageRect.left + w * ornament[0],
                    imageRect.top + h * ornament[1], h * ornament[2], 255);
            if (finish >= 5) imagePaint.setColorFilter(null);
        }
        float starSize = h * GarlandGeometry.STAR_HEIGHT;
        float starTop = imageRect.top - starSize + h * GarlandGeometry.STAR_OVERLAP;
        float tipX = imageRect.left + w * .493f;
        drawOrnament(canvas, sprites, 0, tipX, starTop, starSize, 255);
        drawOrnament(canvas, sprites, 1, tipX, starTop, starSize,
                Math.round(255f * GarlandGeometry.starIntensity(phase.seconds())));
        imagePaint.setAlpha(255);
    }

    private static FestiveFrameClock sharedClock(Context context) {
        // Views are created on the main thread. Capture only the application;
        // removing the last active view cancels the pending dispatch.
        if (sharedClock == null) {
            Context app = context.getApplicationContext();
            Handler handler = new Handler(Looper.getMainLooper());
            sharedClock = new FestiveFrameClock(new FestiveFrameClock.Dispatch() {
                @Override public void post(Runnable callback, long delayMillis) {
                    handler.postDelayed(callback, delayMillis);
                }
                @Override public void cancel(Runnable callback) {
                    handler.removeCallbacks(callback);
                }
            }, SystemClock::uptimeMillis, () -> AnimPolicy.ambientLoopDelay(app,
                    DeviceProfile.get(app).tier() == DeviceProfile.Tier.LOW ? 88L : 55L));
        }
        return sharedClock;
    }

    private final FestiveFrameClock.Listener frame = new FestiveFrameClock.Listener() {
        @Override public boolean frame(long now) {
            if (!requested || !running || !isShown() || getWindowVisibility() != VISIBLE) {
                running = false;
                return false;
            }
            phase.advance(now);
            invalidate();
            return true;
        }
        @Override public void animationDisabled() { running = false; }
    };

    @Override public final void setLayerVisible(boolean visible) {
        setVisibility(visible ? View.VISIBLE : View.GONE);
    }
    @Override public final void start() { requested = true; begin(); }
    @Override public final void stop() { requested = false; halt(); }
    private void begin() {
        if (clock == null || frame == null || running || !requested || !isAttachedToWindow()
                || !isShown() || getWindowVisibility() != VISIBLE) return;
        if (!AnimPolicy.ambientEnabled(getContext())) { invalidate(); return; }
        running = true;
        phase.resume(SystemClock.uptimeMillis());
        clock.start(frame);
    }
    private void halt() {
        running = false;
        if (clock != null && frame != null) clock.stop(frame);
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); begin(); }
    @Override protected void onDetachedFromWindow() { halt(); super.onDetachedFromWindow(); }
    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (v == VISIBLE) begin(); else halt();
    }
    @Override protected void onVisibilityChanged(View changed, int v) {
        super.onVisibilityChanged(changed, v);
        if (v == VISIBLE) begin(); else halt();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (foliage == null || w <= 0 || h <= 0) return;
        if (tree) {
            float scale = Math.min(w / (float) foliage.getWidth(), h / ((1f + GarlandGeometry.STAR_HEADROOM) * foliage.getHeight()));
            imageRect.set(w - foliage.getWidth() * scale, h - foliage.getHeight() * scale, w, h);
        } else {
            imageRect.set(0, 0, w, h);
        }
        // Per-lamp local reflection textures are tiny (28x28), baked on size change only.
        // No bitmap, shader, path, color-filter or layout allocation during animation.
        FestiveReflectionRaster raster = new FestiveReflectionRaster();
        FestiveReflectionRaster.RowReader read = (row, left, top, width) ->
                foliage.getPixels(row, 0, width, left, top, width, 1);
        for (int i = 0; i < lamps.length; i++) {
            FestiveLayoutData.Lamp lamp = lamps[i];
            float size = imageRect.height() * (tree ? GarlandGeometry.TREE_LED_HEIGHT
                    : GarlandGeometry.TOP_LED_HEIGHT) * lamp.scale;
            xs[i] = imageRect.left + lamp.x * imageRect.width();
            ys[i] = imageRect.top + lamp.y * imageRect.height();
            sizes[i] = size;
            double radians = Math.toRadians(lamp.angle);
            float cx = xs[i] - (float) Math.sin(radians) * size * .44f;
            float cy = ys[i] + (float) Math.cos(radians) * size * .44f;
            float radius = size * (tree ? GarlandGeometry.TREE_REFLECTION_RADIUS : GarlandGeometry.REFLECTION_RADIUS);
            RectF rect = reflectionRects[i];
            rect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            int[] mask = raster.render(rect.left, rect.top, rect.right, rect.bottom,
                    imageRect.left, imageRect.top, imageRect.right, imageRect.bottom,
                    foliage.getWidth(), foliage.getHeight(), GarlandGeometry.color(lamp.color), tree, read);
            reflections[i] = Bitmap.createBitmap(mask, REFLECTION_PX, REFLECTION_PX, Bitmap.Config.ARGB_8888);
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (foliage == null || imageRect.isEmpty()) return;
        imagePaint.setAlpha(255);
        canvas.drawBitmap(foliage, null, imageRect, imagePaint);
        if (tree) {
            // The foil stays behind balls and LEDs. No per-frame path or bitmap allocation.
            canvas.drawBitmap(tinselSprite, null, imageRect, imagePaint);
            drawTreeOrnaments(canvas);
        }
        if (ledSprites == null) ledSprites = sharedAtlas(getContext());
        Bitmap sprites = ledSprites;
        if (sprites == null) return;
        for (int i = 0; i < lamps.length; i++) {
            // The reflection and bulb/bloom use the same phase at the same instant.
            // Reuse the intensity rather than repeating the cosine for each draw pass.
            brightness[i] = GarlandGeometry.intensity(phase.seconds(), phases[i], tree);
            if (reflections[i] == null) continue;
            imagePaint.setAlpha(Math.round((tree ? 255f : 230f) * brightness[i]));
            canvas.drawBitmap(reflections[i], null, reflectionRects[i], imagePaint);
        }
        for (int i = 0; i < lamps.length; i++) {
            FestiveLayoutData.Lamp led = lamps[i];
            float h = sizes[i], w = h * SPRITE_W / SPRITE_H;
            float x = xs[i], y = ys[i];
            if (h <= 0f) continue;
            float intensity = brightness[i];
            float cx = reflectionRects[i].centerX(), cy = reflectionRects[i].centerY();
            float radius = h * (tree ? GarlandGeometry.TREE_BLOOM_RADIUS : GarlandGeometry.BLOOM_RADIUS);
            bloomRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            imagePaint.setAlpha(Math.round((tree ? 255f : 230f) * intensity));
            canvas.drawBitmap(glows[led.color], null, bloomRect, imagePaint);
            int save = canvas.save();
            canvas.rotate(led.angle, x, y);
            lampRect.set(x-w/2f, y-h*.20f, x+w/2f, y+h*.80f);
            int left = led.color * SPRITE_W;
            source.set(left, 0, left + SPRITE_W, SPRITE_H);
            imagePaint.setAlpha(255);
            canvas.drawBitmap(sprites, source, lampRect, imagePaint);
            source.set(left, SPRITE_H, left + SPRITE_W, SPRITE_H * 2);
            imagePaint.setAlpha(Math.round(255f * intensity));
            canvas.drawBitmap(sprites, source, lampRect, imagePaint);
            canvas.restoreToCount(save);
        }
        if (tree) drawGifts(canvas);
        imagePaint.setAlpha(255);
    }
}
