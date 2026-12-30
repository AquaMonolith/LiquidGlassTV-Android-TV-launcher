package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import com.liquidglasstv.launcher.ui.AnimPolicy;

public class GarlandView extends View {
    private static final int[] COLORS = {
            0xFFFF5A5A, 0xFFFFD166, 0xFF6EE7B7, 0xFF7FD1E8, 0xFFC792EA, 0xFFFF9F68
    };
    private static final int BULBS = 28;
    private static final int ANCHORS = 7;

    private final Path wirePath = new Path();
    private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bulbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] phase = new float[BULBS];
    private final Bitmap[] glows = new Bitmap[COLORS.length];
    private final float density;

    private boolean running;
    private float t;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long delay = AnimPolicy.loopDelay(getContext(), 50L);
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

    public GarlandView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wirePaint.setStyle(Paint.Style.STROKE);
        wirePaint.setStrokeWidth(Math.max(1.2f, 1.4f * density));
        wirePaint.setColor(0x667A8798);
        for (int i = 0; i < BULBS; i++) {
            phase[i] = (float) (i * 0.55);
        }
        for (int i = 0; i < COLORS.length; i++) {
            glows[i] = makeGlow(COLORS[i]);
        }
    }

    private Bitmap makeGlow(int color) {
        int size = Math.max(32, (int) (34 * density));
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

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float top = 4f * density;
        float sag = Math.min(h * 0.42f, 26f * density);
        float stepX = w / (float) (ANCHORS - 1);
        float bulbY = top + sag * 0.55f;

        
        wirePath.reset();
        wirePath.moveTo(0, top);
        for (int a = 0; a < ANCHORS - 1; a++) {
            float x0 = a * stepX;
            float x1 = (a + 1) * stepX;
            wirePath.quadTo((x0 + x1) / 2f, top + sag * 2f, x1, top);
        }
        canvas.drawPath(wirePath, wirePaint);

        float radius = 4.6f * density;
        float glowSize = 34f * density;
        for (int i = 0; i < BULBS; i++) {
            float fx = (i + 0.5f) / BULBS;
            float x = fx * w;
            float seg = (x / stepX);
            int a = Math.min(ANCHORS - 2, (int) seg);
            float local = seg - a;
            
            float y = top + sag * 2f * local * (1f - local) + bulbY * 0.55f;

            float tw = (float) (0.5 + 0.5 * Math.sin(t * 2.1f - i * 0.62f + phase[i]));
            tw = 0.25f + 0.75f * tw * tw;
            int color = COLORS[i % COLORS.length];

            glowPaint.setAlpha((int) (150 * tw));
            canvas.drawBitmap(glows[i % COLORS.length],
                    x - glowSize / 2f, y - glowSize / 2f, glowPaint);

            bulbPaint.setColor(Color.argb((int) (110 + 145 * tw),
                    Color.red(color), Color.green(color), Color.blue(color)));
            canvas.drawCircle(x, y, radius * (0.82f + 0.18f * tw), bulbPaint);

            
            bulbPaint.setColor(0xAAFFFFFF);
            canvas.drawCircle(x - radius * 0.25f, y - radius * 0.3f, radius * 0.26f, bulbPaint);
        }
    }
}
