package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import com.liquidglasstv.launcher.ui.AnimPolicy;
import com.liquidglasstv.launcher.perf.DeviceProfile;

import java.util.Random;

/** A thin cedar/pine trim. Needle art is pre-rendered once; only warm light softly breathes. */
public class GarlandView extends View {
    private static final int[] SHADED_NEEDLES = {
            0xD91C3427, 0xF02A4531, 0xCC314B34, 0xE0203D2D
    };
    private static final int[] LIT_NEEDLES = {
            0xF23B6244, 0xE3447152, 0xDB2E573C, 0xE15C8056, 0xC277956A
    };
    private final Paint needle = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float density;
    private final Bitmap glow;

    private Bitmap foliage;
    private float[] lampX = new float[0], lampY = new float[0], phases = new float[0], angles = new float[0];
    private boolean running;
    private boolean requested;
    private long epoch;
    private float seconds;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running || !requested || !isShown()) {
                running = false;
                return;
            }
            long delay = AnimPolicy.ambientLoopDelay(getContext(),
                    DeviceProfile.get(getContext()).tier() == DeviceProfile.Tier.LOW ? 100L : 66L);
            if (delay == Long.MAX_VALUE) {
                running = false;
                invalidate();
                return;
            }
            seconds = (SystemClock.uptimeMillis() - epoch) * .001f;
            invalidate();
            postDelayed(this, delay);
        }
    };

    public GarlandView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        needle.setStrokeCap(Paint.Cap.ROUND);
        glow = makeGlow();
    }

    private Bitmap makeGlow() {
        final int side = 64;
        Bitmap image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        float r = side / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(r, r, r,
                new int[]{0xC6FFDF9F, 0x56FFC36C, 0x18FF9D36, 0x00FFAA44},
                new float[]{0f, .29f, .66f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(image).drawCircle(r, r, r, p);
        return image;
    }

    public void start() {
        requested = true;
        beginIfVisible();
    }

    private void beginIfVisible() {
        if (running || !requested || !isAttachedToWindow() || !isShown()) return;
        if (!AnimPolicy.ambientEnabled(getContext())) {
            invalidate();
            return;
        }
        running = true;
        epoch = SystemClock.uptimeMillis() - (long) (seconds * 1000f);
        post(tick);
    }

    public void stop() {
        requested = false;
        running = false;
        removeCallbacks(tick);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        beginIfVisible();
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (tick == null) return;
        if (visibility != VISIBLE) {
            running = false;
            removeCallbacks(tick);
        } else beginIfVisible();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        rebuild(w, h);
    }

    /** Render layers of individual branchlets in dp coordinates; use at most a 2048-pixel bitmap. */
    private void rebuild(int w, int h) {
        float widthDp = w / density;
        float heightDp = h / density;
        int bitmapWidth = Math.min(2048, Math.max(1, w));
        int bitmapHeight = Math.max(1, Math.round(bitmapWidth * h / (float) w));
        foliage = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
        Canvas art = new Canvas(foliage);
        art.scale(bitmapWidth / widthDp, bitmapHeight / heightDp);
        art.clipRect(0, 0, widthDp, heightDp);

        // Dark, receding boughs and then brighter, shorter overlapping boughs.
        // Do not lay down a solid ribbon: spaces between needles let the wallpaper show through.
        for (int layer = 0; layer < 2; layer++) {
            Random r = new Random(0x33ACE2027L + layer * 31);
            int i = 0;
            for (float anchor = -28f; anchor <= widthDp + 42f; anchor += 23f + r.nextFloat() * 14f) {
                float u = anchor / Math.max(1f, widthDp);
                float y = GarlandGeometry.branchY(u) + (layer == 0 ? 2f : -7f)
                        + (r.nextFloat() - .5f) * 7f;
                float sign = (i++ % 2 == 0 ? 1f : -1f);
                float dx = sign * (43f + r.nextFloat() * (layer == 0 ? 43f : 30f));
                float dy = 8f + r.nextFloat() * (layer == 0 ? 15f : 10f);
                bough(art, r, anchor - dx * .35f, y - 6f, dx, dy,
                        layer == 0 ? 15f : 12f, layer == 0 ? SHADED_NEEDLES : LIT_NEEDLES);
                // Smaller irregular sprigs emerge downwards from a few of the main boughs.
                if (r.nextInt(3) != 0) {
                    bough(art, r, anchor, y + 1f, dx * (.36f + r.nextFloat() * .28f),
                            dy + 6f + r.nextFloat() * 5f, 8f, layer == 0 ? SHADED_NEEDLES : LIT_NEEDLES);
                }
            }
        }

        int count = GarlandGeometry.lampCount(widthDp);
        lampX = new float[count]; lampY = new float[count];
        phases = new float[count]; angles = new float[count];
        Random decor = new Random(0xC0FFEE27L);
        for (int i = 0; i < count; i++) {
            float u = (i + .5f + (decor.nextFloat() - .5f) * .46f) / count;
            lampX[i] = u * widthDp;
            lampY[i] = GarlandGeometry.lampY(u, decor.nextFloat() * 6f - 3f);
            phases[i] = decor.nextFloat() * 6.28f;
            angles[i] = decor.nextFloat() * 50f - 25f;
            // Small stem and dark brass cap, embedded in the needles.
            needle.setStyle(Paint.Style.STROKE);
            needle.setStrokeWidth(.9f);
            needle.setColor(0xA84C5130);
            art.drawLine(lampX[i], lampY[i] - 8f, lampX[i] + .2f, lampY[i] - 2f, needle);
            needle.setStyle(Paint.Style.FILL);
            needle.setColor(0xCFAE9862);
            art.drawRoundRect(lampX[i] - 1.8f, lampY[i] - 4.5f,
                    lampX[i] + 1.8f, lampY[i] - 1.4f, .7f, .7f, needle);
        }
        invalidate();
    }

    private void bough(Canvas c, Random r, float sx, float sy, float dx, float dy,
                       float maxNeedle, int[] colors) {
        float length = (float) Math.hypot(dx, dy);
        float tx = dx / length, ty = dy / length;
        path.reset();
        path.moveTo(sx, sy);
        path.quadTo(sx + dx * .5f, sy + dy * .28f, sx + dx, sy + dy);
        needle.setStyle(Paint.Style.STROKE);
        needle.setStrokeWidth(1.05f);
        needle.setColor(0xB34C4931);
        c.drawPath(path, needle);
        int clusters = Math.max(9, Math.round(length / 3.1f));
        for (int i = 0; i < clusters; i++) {
            float t = (i + .4f) / (clusters + .4f);
            float x = sx + dx * t;
            float y = sy + dy * (.56f * t + .44f * t * t);
            float taper = .57f + .43f * (float) Math.sin(t * Math.PI);
            for (int side : new int[]{-1, 1}) {
                int needles = 2 + r.nextInt(2);
                for (int j = 0; j < needles; j++) {
                    float l = maxNeedle * taper * (.53f + .47f * r.nextFloat());
                    float lean = .30f + .53f * r.nextFloat();
                    float flare = (float) Math.sqrt(1f - lean * lean) * side;
                    float endX = x + (tx * lean - ty * flare) * l;
                    float endY = y + (ty * lean + tx * flare) * l;
                    needle.setColor(colors[r.nextInt(colors.length)]);
                    needle.setStrokeWidth(.65f + r.nextFloat() * .35f);
                    c.drawLine(x - tx * j * .6f, y - ty * j * .6f, endX, endY, needle);
                }
            }
        }
        needle.setStyle(Paint.Style.FILL);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (foliage == null) return;
        rect.set(0, 0, getWidth(), getHeight());
        needle.setStyle(Paint.Style.FILL);
        needle.setColor(0xFFFFFFFF);
        canvas.drawBitmap(foliage, null, rect, needle);
        int saved = canvas.save();
        canvas.scale(density, density);
        for (int i = 0; i < lampX.length; i++) {
            float x = lampX[i], y = lampY[i];
            float tw = GarlandGeometry.intensity(seconds, phases[i]);
            float r = 11f + tw * 1.8f;
            rect.set(x-r, y-r, x+r, y+r);
            light.setColor(0xFFFFFFFF);
            light.setAlpha((int) (125f * tw));
            canvas.drawBitmap(glow, null, rect, light);

            canvas.save();
            canvas.rotate(angles[i], x, y);
            light.setColor(0xFFF9BD6D);
            canvas.drawOval(x - 2.15f, y - 2.55f, x + 2.15f, y + 4.6f, light);
            light.setColor(0xFFFFE6AC);
            canvas.drawOval(x - 1.25f, y - 1.8f, x + 1.25f, y + 3.1f, light);
            light.setColor(0xDBFFFAE3);
            canvas.drawOval(x - 1.05f, y - 1.2f, x - .2f, y + .95f, light);
            canvas.restore();

            // Small, gentle optical star glints at just a few lights.
            if (i % 7 == 3) {
                light.setColor(0xFFFEE6AE);
                light.setAlpha((int) (120f * tw));
                path.reset();
                path.moveTo(x, y - 8f);
                path.lineTo(x + 1.1f, y - 1.1f);
                path.lineTo(x + 5.6f, y);
                path.lineTo(x + 1.1f, y + 1.1f);
                path.lineTo(x, y + 8f);
                path.lineTo(x - 1.1f, y + 1.1f);
                path.lineTo(x - 5.6f, y);
                path.lineTo(x - 1.1f, y - 1.1f);
                path.close();
                canvas.drawPath(path, light);
            }
        }
        canvas.restoreToCount(saved);
    }
}
