package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import com.liquidglasstv.launcher.ui.AnimPolicy;

import java.util.Random;

public class TreeView extends View {
    private static final int[] BULB_COLORS = {
            0xFFFF4D5A, 0xFFFFC83D, 0xFF4DFF88, 0xFF4DA6FF,
            0xFFFF5CE1, 0xFF5CE8FF, 0xFFFF9A3D
    };
    private static final int STRINGS = 4;
    private static final int MAX_BULBS = 16;
    private static final int SPARKLES = 16;
    private static final float[] STRING_Y = {0.29f, 0.39f, 0.49f, 0.63f};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path clipPath = new Path();
    private final RectF dst = new RectF();
    private final float density;

    private final Bitmap treeBitmap;
    private final Bitmap[] bulbGlows = new Bitmap[BULB_COLORS.length];
    private final Bitmap starGlow;
    private final Bitmap sparkGlow;
    private float[] silL;
    private float[] silR;
    private final float[] garL = new float[STRINGS];
    private final float[] garR = new float[STRINGS];
    private final int[] garN = new int[STRINGS];
    private final int[] garSwags = new int[STRINGS];

    private final float[][] bulbPhase = new float[STRINGS][MAX_BULBS];
    private final float[] sparkX = new float[SPARKLES];
    private final float[] sparkY = new float[SPARKLES];
    private final float[] sparkPhase = new float[SPARKLES];
    private final float[] sparkSize = new float[SPARKLES];

    private boolean running;
    private float t;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long delay = AnimPolicy.loopDelay(getContext(), 40L);
            if (delay == Long.MAX_VALUE) {
                stop();
                invalidate();
                return;
            }
            t += 0.05f;
            invalidate();
            postDelayed(this, delay);
        }
    };

    public TreeView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wirePaint.setStyle(Paint.Style.STROKE);
        wirePaint.setStrokeWidth(Math.max(1.1f, 1.1f * density));
        wirePaint.setColor(0x88E8D9A8);
        wirePaint.setStrokeCap(Paint.Cap.ROUND);

        treeBitmap = BitmapFactory.decodeResource(getResources(), R.drawable.tree_natural);
        buildSilhouette();
        computeGarlandExtents();
        for (int i = 0; i < BULB_COLORS.length; i++) bulbGlows[i] = makeGlow(BULB_COLORS[i], 40);
        starGlow = makeGlow(0xFFFFD76A, 64);
        sparkGlow = makeGlow(0xFFFFFFFF, 28);

        for (int s = 0; s < STRINGS; s++) {
            for (int i = 0; i < MAX_BULBS; i++) {
                bulbPhase[s][i] = i * 0.83f + s * 1.7f;
            }
        }

        Random rnd = new Random(20261227L);
        for (int i = 0; i < SPARKLES; i++) {
            sparkX[i] = 0.10f + rnd.nextFloat() * 0.80f;
            sparkY[i] = 0.08f + rnd.nextFloat() * 0.78f;
            sparkPhase[i] = rnd.nextFloat() * 6.28f;
            sparkSize[i] = 0.011f + rnd.nextFloat() * 0.017f;
        }
    }

    private void buildSilhouette() {
        if (treeBitmap == null) return;
        int bw = treeBitmap.getWidth();
        int bh = treeBitmap.getHeight();
        silL = new float[bh];
        silR = new float[bh];
        int[] px = new int[bw];
        for (int y = 0; y < bh; y++) {
            treeBitmap.getPixels(px, 0, bw, 0, y, bw, 1);
            int l = -1, r = -1;
            for (int x = 0; x < bw; x++) {
                if ((px[x] >>> 24) > 100) {
                    if (l < 0) l = x;
                    r = x;
                }
            }
            if (l < 0) {
                silL[y] = -1f;
                silR[y] = -1f;
            } else {
                silL[y] = l / (float) bw;
                silR[y] = r / (float) bw;
            }
        }
    }

    private void computeGarlandExtents() {
        if (silL == null || silR == null) return;
        int bh = silL.length;
        int band = Math.max(2, Math.round(bh * 0.010f));
        // One shared vertical axis (the star/tree centre) so all three rows line up neatly.
        final float axis = 0.492f;
        for (int s = 0; s < STRINGS; s++) {
            int row = Math.round(STRING_Y[s] * (bh - 1));
            int y0 = Math.max(0, row - band);
            int y1 = Math.min(bh - 1, row + band);
            float l = -1f, r = -1f;
            for (int y = y0; y <= y1; y++) {
                if (silL[y] < 0f) continue;
                if (l < 0f) {
                    l = silL[y];
                    r = silR[y];
                } else {
                    l = Math.max(l, silL[y]);
                    r = Math.min(r, silR[y]);
                }
            }
            if (l < 0f || r <= l) {
                garL[s] = -1f;
                garR[s] = -1f;
                garN[s] = 0;
                continue;
            }
            float half = Math.min(axis - l, r - axis) * 0.95f;
            if (half <= 0.02f) {
                garL[s] = -1f;
                garR[s] = -1f;
                garN[s] = 0;
                continue;
            }
            garL[s] = axis - half;
            garR[s] = axis + half;
            float w = garR[s] - garL[s];
            int swags;
            int perSwag;
            if (s == 0) {
                // Short half-row at the very top: a single small swag.
                swags = 1;
                perSwag = 4;
            } else {
                swags = Math.max(2, Math.min(4, Math.round(w / 0.155f)));
                perSwag = Math.max(2, Math.min(MAX_BULBS / swags, Math.round((w / swags) / 0.048f)));
            }
            garSwags[s] = swags;
            garN[s] = swags * perSwag;
        }
    }

    private Bitmap makeGlow(int color, int sizeDp) {
        int size = Math.max(24, (int) (sizeDp * density));
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float r = size / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int core = (color & 0x00FFFFFF) | 0xCC000000;
        int edge = (color & 0x00FFFFFF);
        p.setShader(new RadialGradient(r, r, r, core, edge, Shader.TileMode.CLAMP));
        c.drawCircle(r, r, r, p);
        return b;
    }

    public void start() {
        if (running) return;
        if (!AnimPolicy.enabled(getContext())) {
            invalidate();
            return;
        }
        running = true;
        post(tick);
    }

    public void stop() {
        running = false;
        removeCallbacks(tick);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
    }

    private void computeDst(int w, int h) {
        if (treeBitmap == null) {
            dst.set(0, 0, w, h);
            return;
        }
        float scale = Math.min(w / (float) treeBitmap.getWidth(), h / (float) treeBitmap.getHeight());
        float dw = treeBitmap.getWidth() * scale;
        float dh = treeBitmap.getHeight() * scale;
        float left = (w - dw) / 2f;
        float top = h - dh;
        dst.set(left, top, left + dw, top + dh);
    }

    private void buildClipPath() {
        clipPath.reset();
        if (silL == null || silR == null) return;
        int bh = silL.length;
        int step = Math.max(1, bh / 160);
        boolean started = false;
        for (int y = 0; y < bh; y += step) {
            if (silL[y] < 0f) continue;
            float px = dst.left + dst.width() * silL[y];
            float py = dst.top + dst.height() * (y / (float) bh);
            if (!started) {
                clipPath.moveTo(px, py);
                started = true;
            } else {
                clipPath.lineTo(px, py);
            }
        }
        int last = bh - 1;
        while (last > 0 && silL[last] < 0f) last--;
        for (int y = last; y >= 0; y -= step) {
            if (silR[y] < 0f) continue;
            float px = dst.left + dst.width() * silR[y];
            float py = dst.top + dst.height() * (y / (float) bh);
            clipPath.lineTo(px, py);
        }
        clipPath.close();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        computeDst(w, h);

        drawStarHalo(canvas, w, h);
        if (treeBitmap != null) {
            canvas.drawBitmap(treeBitmap, null, dst, null);
        }
        buildClipPath();
        canvas.save();
        canvas.clipPath(clipPath);
        drawGarlands(canvas, w, h);
        canvas.restore();
        drawSparkles(canvas, w, h);
    }

    private void drawStarHalo(Canvas canvas, int w, int h) {
        float sx = dst.left + dst.width() * 0.50f;
        float sy = dst.top + dst.height() * 0.075f;
        float pulse = 0.86f + 0.14f * (float) Math.sin(t * 2.2f);
        float glowSize = dst.width() * 0.30f * pulse;
        glowPaint.setAlpha((int) (95 * pulse));
        canvas.drawBitmap(starGlow, sx - glowSize / 2f, sy - glowSize / 2f, glowPaint);
    }

    private void drawGarlands(Canvas canvas, int w, int h) {
        if (silL == null) return;
        int idx = 0;
        for (int s = 0; s < STRINGS; s++) {
            if (garL[s] < 0f || garR[s] <= garL[s]) continue;

            float x0 = dst.left + dst.width() * garL[s];
            float x2 = dst.left + dst.width() * garR[s];
            float y0 = dst.top + dst.height() * STRING_Y[s];
            float totalW = x2 - x0;

            // Several short scalloped swags instead of one big smile: looks like a real string
            // of lights draped between branches.
            int swags = garSwags[s] > 0 ? garSwags[s] : 2;
            float segW = totalW / swags;
            float sag = Math.min(dst.height() * 0.042f, segW * 0.45f);
            float knotR = dst.width() * 0.0060f;

            // Wire swags
            for (int k = 0; k < swags; k++) {
                float ax = x0 + k * segW;
                float bx = ax + segW;
                path.reset();
                path.moveTo(ax, y0);
                path.quadTo((ax + bx) / 2f, y0 + sag * 2f, bx, y0);
                canvas.drawPath(path, wirePaint);
            }

            // Gold fastening beads at every anchor point
            paint.setColor(0xFFE8C25A);
            for (int k = 0; k <= swags; k++) {
                canvas.drawCircle(x0 + k * segW, y0, knotR, paint);
            }

            int n = garN[s];
            int perSwag = Math.max(1, n / swags);
            for (int j = 0; j < swags * perSwag; j++) {
                int k = j / perSwag;
                float lu = (j % perSwag + 0.5f) / perSwag;
                float ax = x0 + k * segW;
                float bx = ax + segW;
                float mu = 1f - lu;
                float bxPos = mu * mu * ax + 2f * mu * lu * ((ax + bx) / 2f) + lu * lu * bx;
                float byPos = mu * mu * y0 + 2f * mu * lu * (y0 + sag * 2f) + lu * lu * y0;

                float tw = (float) (0.5 + 0.5 * Math.sin(t * 2.6f + bulbPhase[s][j]));
                tw = 0.30f + 0.70f * tw * tw;
                int ci = (idx + (int) (t * 0.55f)) % BULB_COLORS.length;
                int color = BULB_COLORS[ci];

                float br = dst.width() * 0.020f;
                float cy = byPos + br * 1.55f;
                float gs = br * 7.4f;
                glowPaint.setAlpha((int) (170 * tw));
                canvas.drawBitmap(bulbGlows[ci], bxPos - gs / 2f, cy - gs / 2f, glowPaint);

                int alpha = (int) (125 + 130 * tw);
                paint.setColor(Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)));
                path.reset();
                path.moveTo(bxPos, byPos);
                path.lineTo(bxPos + br * 0.74f, cy - br * 0.35f);
                path.lineTo(bxPos - br * 0.74f, cy - br * 0.35f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawCircle(bxPos, cy, br, paint);

                paint.setColor(0xBBFFFFFF);
                canvas.drawCircle(bxPos - br * 0.28f, cy - br * 0.30f, br * 0.26f, paint);
                idx++;
            }
        }
    }

    private void drawSparkles(Canvas canvas, int w, int h) {
        for (int i = 0; i < SPARKLES; i++) {
            float tw = (float) (0.5 + 0.5 * Math.sin(t * 3.1f + sparkPhase[i]));
            tw = tw * tw * tw;
            if (tw < 0.06f) continue;
            float x = w * sparkX[i];
            float y = h * sparkY[i];
            float s = w * sparkSize[i] * (0.6f + 0.6f * tw);

            float gs = s * 5f;
            glowPaint.setAlpha((int) (120 * tw));
            canvas.drawBitmap(sparkGlow, x - gs / 2f, y - gs / 2f, glowPaint);

            paint.setColor(Color.argb((int) (255 * tw), 255, 250, 220));
            path.reset();
            path.moveTo(x, y - s);
            path.quadTo(x, y, x + s, y);
            path.quadTo(x, y, x, y + s);
            path.quadTo(x, y, x - s, y);
            path.quadTo(x, y, x, y - s);
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
