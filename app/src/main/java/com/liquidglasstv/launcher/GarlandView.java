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

/** Layered pine trim, cached once; coloured glass LEDs crossfade in groups. */
public class GarlandView extends View {
    private static final int[] SHADED_NEEDLES = {
            0xE3143025, 0xF01B3C2B, 0xDC234333, 0xE613291F
    };
    private static final int[] LIT_NEEDLES = {
            0xF2366247, 0xEF46765A, 0xE42C5540, 0xE25E8C68, 0xD17B9C72
    };
    private final Paint needle = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float density;
    private final Bitmap[] glows = new Bitmap[GarlandGeometry.COLOR_COUNT];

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
                    DeviceProfile.get(getContext()).tier() == DeviceProfile.Tier.LOW ? 100L : 50L);
            if (delay == Long.MAX_VALUE) {
                running = false;
                invalidate();
                return;
            }
            seconds = (SystemClock.uptimeMillis() - epoch) * .001f;
            invalidate();
            postDelayed(this, Math.max(33L, delay));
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
        for (int i = 0; i < glows.length; i++) glows[i] = makeGlow(GarlandGeometry.color(i));
    }

    private Bitmap makeGlow(int color) {
        final int side = 64;
        Bitmap image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        float r = side / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(r, r, r,
                new int[]{0xC0000000 | (color & 0xFFFFFF), 0x68000000 | (color & 0xFFFFFF),
                        0x20000000 | (color & 0xFFFFFF), color & 0xFFFFFF},
                new float[]{0f, .25f, .60f, 1f}, Shader.TileMode.CLAMP));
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
        for (int layer = 0; layer < 3; layer++) {
            Random r = new Random(0x33ACE2027L + layer * 31);
            int i = 0;
            for (float anchor = -28f; anchor <= widthDp + 42f; anchor += (layer == 2 ? 35f : 20f) + r.nextFloat() * 16f) {
                float u = anchor / Math.max(1f, widthDp);
                float y = GarlandGeometry.branchY(u) + (layer == 0 ? 5f : layer == 1 ? -5f : 2f)
                        + (r.nextFloat() - .5f) * 7f;
                float sign = (i++ % 2 == 0 ? 1f : -1f);
                float dx = sign * ((layer == 2 ? 27f : 44f) + r.nextFloat() * (layer == 0 ? 43f : 30f));
                float dy = 9f + r.nextFloat() * (layer == 0 ? 18f : 13f);
                bough(art, r, anchor - dx * .35f, y - 6f, dx, dy,
                        layer == 0 ? 17f : layer == 1 ? 14f : 10f, layer == 0 ? SHADED_NEEDLES : LIT_NEEDLES);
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
            lampY[i] = GarlandGeometry.lampY(u, decor.nextFloat() * 8f - 4f);
            phases[i] = GarlandGeometry.phase(i, (decor.nextFloat() - .5f) * .28f);
            angles[i] = decor.nextFloat() * 50f - 25f;
        }
        // Thin, uneven twisted dark cable lies among the foliage rather than a visible straight line.
        path.reset();
        if (count > 0) {
            path.moveTo(-2f, lampY[0] - 8f);
            for (int i = 0; i < count; i++) {
                float previous = i == 0 ? -2f : lampX[i - 1];
                path.quadTo((previous + lampX[i]) * .5f, lampY[i] - 14f, lampX[i], lampY[i] - 6f);
            }
            path.lineTo(widthDp + 2f, lampY[count - 1] - 8f);
        }
        needle.setStyle(Paint.Style.STROKE);
        needle.setStrokeWidth(1.45f);
        needle.setColor(0xB710261E);
        art.drawPath(path, needle);
        for (int i = 0; i < count; i++) {
            // Small stem and dark moulded socket, embedded in the needles.
            needle.setStyle(Paint.Style.STROKE);
            needle.setStrokeWidth(.9f);
            needle.setColor(0xC32D442F);
            art.drawLine(lampX[i], lampY[i] - 8f, lampX[i] + .2f, lampY[i] - 2f, needle);
            needle.setStyle(Paint.Style.FILL);
            needle.setColor(0xE639523F);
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
        needle.setStrokeWidth(1.65f);
        needle.setColor(0xDA3A3828);
        c.drawPath(path, needle);
        needle.setStrokeWidth(.65f);
        needle.setColor(0xB0776846);
        c.drawPath(path, needle);
        int clusters = Math.max(9, Math.round(length / 2.9f));
        for (int i = 0; i < clusters; i++) {
            float t = (i + .4f) / (clusters + .4f);
            float x = sx + dx * t;
            float y = sy + dy * (.56f * t + .44f * t * t);
            float taper = .57f + .43f * (float) Math.sin(t * Math.PI);
            for (int side : new int[]{-1, 1}) {
                int needles = 2 + r.nextInt(2);
                for (int j = 0; j < needles; j++) {
                    float l = maxNeedle * taper * (.44f + .56f * r.nextFloat());
                    float lean = .18f + .68f * r.nextFloat();
                    float flare = (float) Math.sqrt(1f - lean * lean) * side;
                    float endX = x + (tx * lean - ty * flare) * l;
                    float endY = y + (ty * lean + tx * flare) * l;
                    needle.setColor(colors[r.nextInt(colors.length)]);
                    // Curving needle with an uneven base and fine taper at the tip.
                    float baseX = x - tx * j * .6f, baseY = y - ty * j * .6f;
                    float bend = (r.nextFloat() - .5f) * 2.8f;
                    path.reset();
                    path.moveTo(baseX, baseY);
                    path.quadTo((baseX + endX) * .5f - ty * bend,
                            (baseY + endY) * .5f + tx * bend, endX, endY);
                    needle.setStrokeWidth(.55f + r.nextFloat() * .48f);
                    c.drawPath(path, needle);
                    if (r.nextInt(5) == 0) {
                        needle.setColor(0xA281AA7B);
                        needle.setStrokeWidth(.34f);
                        c.drawLine(baseX, baseY, baseX + (endX - baseX) * .63f,
                                baseY + (endY - baseY) * .63f, needle);
                    }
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
        // Soft coloured reflections on the foliage, with a bright core drawn separately.
        // Bitmaps are created once; no shader, bitmap or object allocations on each frame.
        for (int i = 0; i < lampX.length; i++) {
            float x = lampX[i], y = lampY[i];
            float tw = GarlandGeometry.intensity(seconds, phases[i]);
            float r = 9f + tw * (GarlandGeometry.HALO_DP - 9f);
            rect.set(x-r, y-r, x+r, y+r);
            light.setColor(0xFFFFFFFF);
            light.setAlpha(Math.round(190f * tw));
            canvas.drawBitmap(glows[GarlandGeometry.colorIndex(i)], null, rect, light);
        }
        for (int i = 0; i < lampX.length; i++) {
            float x = lampX[i], y = lampY[i];
            float tw = GarlandGeometry.intensity(seconds, phases[i]);
            int color = GarlandGeometry.color(GarlandGeometry.colorIndex(i));
            int glass = GarlandGeometry.mix(0xFF101A20, color, .18f + .82f * tw);
            int core = GarlandGeometry.mix(glass, 0xFFF9FFFF, tw * tw * .88f);
            canvas.save();
            canvas.rotate(angles[i], x, y);
            // Coloured glass shell, inner LED chip and vertical specular reflection.
            light.setColor(0xBF071511);
            canvas.drawOval(x - 2.45f, y - 3.15f, x + 2.45f, y + 5.3f, light);
            light.setColor(glass);
            canvas.drawOval(x - 2.1f, y - 2.6f, x + 2.1f, y + 4.65f, light);
            light.setColor(core);
            canvas.drawOval(x - 1.20f, y - 1.9f, x + 1.20f, y + 3.5f, light);
            light.setColor(0xFFF8FFFF);
            light.setAlpha(Math.round(45f + 180f * tw));
            canvas.drawOval(x - 1.35f, y - 1.6f, x - .45f, y + 1.0f, light);
            canvas.restore();
        }
        canvas.restoreToCount(saved);
    }
}
