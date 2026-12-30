package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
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
abstract class FestiveDecorView extends View {
    private static final int SPRITE_W = 64, SPRITE_H = 112;
    private static final int REFLECTION_PX = 28;
    private static final int ORNAMENT_TILE = 128;
    // Anchors on the photographed branches, balanced but deliberately not symmetrical.
    // x, cap y, height relative to tree image, atlas column.
    private static final float[][] BAUBLES = {
            {.44f, .22f, .058f, 2}, {.60f, .31f, .059f, 3},
            {.36f, .42f, .065f, 4}, {.55f, .47f, .068f, 2},
            {.28f, .61f, .073f, 3}, {.67f, .65f, .073f, 4},
            {.45f, .72f, .077f, 2}, {.77f, .79f, .077f, 3},
            {.20f, .82f, .068f, 4}
    };
    private final Bitmap foliage;
    private final FestiveLayoutData.Lamp[] lamps;
    private final boolean tree;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF imageRect = new RectF(), lampRect = new RectF();
    private final Rect source = new Rect();
    private final float[] xs, ys, sizes, phases;
    private final RectF[] reflectionRects;
    private final Bitmap[] reflections;
    private static Bitmap atlas, ornaments, gifts;
    private static final Bitmap[] glows = new Bitmap[GarlandGeometry.COLOR_COUNT];
    private final RectF bloomRect = new RectF(), ornamentRect = new RectF();
    private boolean running, requested;
    private long epoch;
    private float seconds;

    FestiveDecorView(Context context, int foliageResource, FestiveLayoutData.Lamp[] lamps,
                     boolean tree) {
        super(context);
        this.lamps = lamps;
        this.tree = tree;
        foliage = decode(context, foliageResource);
        sharedAtlas(context);
        if (tree) { sharedOrnaments(context); sharedGifts(context); }
        sharedGlows();
        xs = new float[lamps.length]; ys = new float[lamps.length];
        sizes = new float[lamps.length]; phases = new float[lamps.length];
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

    private void drawGifts(Canvas canvas) {
        Bitmap boxes = sharedGifts(getContext());
        if (boxes == null) return;
        float width = imageRect.width() * .94f;
        float height = width * boxes.getHeight() / boxes.getWidth();
        float center = imageRect.centerX();
        ornamentRect.set(center - width / 2f, imageRect.bottom - height,
                center + width / 2f, imageRect.bottom);
        imagePaint.setAlpha(255);
        canvas.drawBitmap(boxes, null, ornamentRect, imagePaint);
    }

    private static synchronized void sharedGlows() {
        for (int i = 0; i < glows.length; i++) {
            if (glows[i] != null) continue;
            int[] pixels = new int[REFLECTION_PX * REFLECTION_PX];
            int tint = GarlandGeometry.color(i) & 0xFFFFFF;
            for (int y = 0; y < REFLECTION_PX; y++) {
                for (int x = 0; x < REFLECTION_PX; x++) {
                    float dx = (x + .5f) * 2f / REFLECTION_PX - 1f;
                    float dy = (y + .5f) * 2f / REFLECTION_PX - 1f;
                    float falloff = Math.max(0f, 1f - dx*dx - dy*dy);
                    pixels[y * REFLECTION_PX + x] = (Math.round(168f * falloff * falloff) << 24) | tint;
                }
            }
            glows[i] = Bitmap.createBitmap(pixels, REFLECTION_PX, REFLECTION_PX, Bitmap.Config.ARGB_8888);
        }
    }

    private void drawOrnament(Canvas canvas, Bitmap sprites, int column, float x, float top,
                              float size, int opacity) {
        source.set(column * ORNAMENT_TILE, 0, (column + 1) * ORNAMENT_TILE, ORNAMENT_TILE);
        ornamentRect.set(x - size / 2f, top, x + size / 2f, top + size);
        imagePaint.setAlpha(opacity);
        canvas.drawBitmap(sprites, source, ornamentRect, imagePaint);
    }

    private void drawTreeOrnaments(Canvas canvas) {
        Bitmap sprites = sharedOrnaments(getContext());
        if (sprites == null) return;
        float h = imageRect.height(), w = imageRect.width();
        for (float[] ornament : BAUBLES) {
            drawOrnament(canvas, sprites, (int) ornament[3], imageRect.left + w * ornament[0],
                    imageRect.top + h * ornament[1], h * ornament[2], 255);
        }
        float starSize = h * GarlandGeometry.STAR_HEIGHT;
        float starTop = imageRect.top - starSize + h * GarlandGeometry.STAR_OVERLAP;
        float tipX = imageRect.left + w * .493f;
        drawOrnament(canvas, sprites, 0, tipX, starTop, starSize, 255);
        drawOrnament(canvas, sprites, 1, tipX, starTop, starSize,
                Math.round(255f * GarlandGeometry.starIntensity(seconds)));
        imagePaint.setAlpha(255);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!requested || !running || !isShown() || getWindowVisibility() != VISIBLE) {
                halt();
                return;
            }
            long delay = AnimPolicy.ambientLoopDelay(getContext(),
                    DeviceProfile.get(getContext()).tier() == DeviceProfile.Tier.LOW ? 88L : 55L);
            if (delay == Long.MAX_VALUE) { halt(); return; }
            seconds = (SystemClock.uptimeMillis() - epoch) * .001f;
            invalidate();
            postDelayed(this, Math.max(50L, delay));
        }
    };

    public final void start() { requested = true; begin(); }
    public final void stop() { requested = false; halt(); }
    private void begin() {
        if (tick == null || running || !requested || !isAttachedToWindow()
                || !isShown() || getWindowVisibility() != VISIBLE) return;
        if (!AnimPolicy.ambientEnabled(getContext())) { invalidate(); return; }
        running = true;
        epoch = SystemClock.uptimeMillis() - (long) (seconds * 1000f);
        post(tick);
    }
    private void halt() {
        running = false;
        if (tick != null) removeCallbacks(tick);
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
            float scale = Math.min(w / (float) foliage.getWidth(), h / ((1f + GarlandGeometry.STAR_HEIGHT - GarlandGeometry.STAR_OVERLAP) * foliage.getHeight()));
            imageRect.set(w - foliage.getWidth() * scale, h - foliage.getHeight() * scale, w, h);
        } else {
            imageRect.set(0, 0, w, h);
        }
        // Per-lamp local reflection textures are tiny (28x28), baked on size change only.
        // No bitmap, shader, path, color-filter or layout allocation during animation.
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
            float radius = size * GarlandGeometry.REFLECTION_RADIUS;
            RectF rect = reflectionRects[i];
            rect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            reflections[i] = makeReflection(rect, GarlandGeometry.color(lamp.color));
        }
        invalidate();
    }

    private Bitmap makeReflection(RectF rect, int tint) {
        int[] pixels = new int[REFLECTION_PX * REFLECTION_PX];
        for (int y = 0; y < REFLECTION_PX; y++) {
            for (int x = 0; x < REFLECTION_PX; x++) {
                float u = (x + .5f) / REFLECTION_PX, v = (y + .5f) / REFLECTION_PX;
                float px = rect.left + rect.width() * u, py = rect.top + rect.height() * v;
                if (!imageRect.contains(px, py)) continue;
                float dx = u * 2f - 1f, dy = v * 2f - 1f;
                float r2 = dx*dx + dy*dy;
                if (r2 >= 1f) continue;
                int ix = Math.min(foliage.getWidth()-1, Math.max(0,
                        (int) ((px - imageRect.left) / imageRect.width() * foliage.getWidth())));
                int iy = Math.min(foliage.getHeight()-1, Math.max(0,
                        (int) ((py - imageRect.top) / imageRect.height() * foliage.getHeight())));
                int needle = foliage.getPixel(ix, iy);
                int alpha = needle >>> 24;
                float luminance = (((needle >> 16) & 255) * .22f
                        + ((needle >> 8) & 255) * .62f + (needle & 255) * .16f) / 255f;
                float edge = 1f - r2;
                int a = Math.round(142f * (alpha / 255f) * edge * edge
                        * (.22f + .78f * Math.min(1f, luminance * 1.8f)));
                pixels[y*REFLECTION_PX+x] = (a << 24) | (tint & 0xFFFFFF);
            }
        }
        return Bitmap.createBitmap(pixels, REFLECTION_PX, REFLECTION_PX, Bitmap.Config.ARGB_8888);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (foliage == null || imageRect.isEmpty()) return;
        imagePaint.setAlpha(255);
        canvas.drawBitmap(foliage, null, imageRect, imagePaint);
        if (tree) drawTreeOrnaments(canvas);
        Bitmap sprites = sharedAtlas(getContext());
        if (sprites == null) return;
        for (int i = 0; i < lamps.length; i++) {
            if (reflections[i] == null) continue;
            float brightness = GarlandGeometry.intensity(seconds, phases[i]);
            imagePaint.setAlpha(Math.round(230f * brightness));
            canvas.drawBitmap(reflections[i], null, reflectionRects[i], imagePaint);
        }
        for (int i = 0; i < lamps.length; i++) {
            FestiveLayoutData.Lamp led = lamps[i];
            float h = sizes[i], w = h * SPRITE_W / SPRITE_H;
            float x = xs[i], y = ys[i];
            if (h <= 0f) continue;
            float brightness = GarlandGeometry.intensity(seconds, phases[i]);
            float cx = reflectionRects[i].centerX(), cy = reflectionRects[i].centerY();
            float radius = h * GarlandGeometry.BLOOM_RADIUS;
            bloomRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            imagePaint.setAlpha(Math.round(230f * brightness));
            canvas.drawBitmap(glows[led.color], null, bloomRect, imagePaint);
            int save = canvas.save();
            canvas.rotate(led.angle, x, y);
            lampRect.set(x-w/2f, y-h*.20f, x+w/2f, y+h*.80f);
            int left = led.color * SPRITE_W;
            source.set(left, 0, left + SPRITE_W, SPRITE_H);
            imagePaint.setAlpha(255);
            canvas.drawBitmap(sprites, source, lampRect, imagePaint);
            source.set(left, SPRITE_H, left + SPRITE_W, SPRITE_H * 2);
            imagePaint.setAlpha(Math.round(255f * brightness));
            canvas.drawBitmap(sprites, source, lampRect, imagePaint);
            canvas.restoreToCount(save);
        }
        if (tree) drawGifts(canvas);
        imagePaint.setAlpha(255);
    }
}
