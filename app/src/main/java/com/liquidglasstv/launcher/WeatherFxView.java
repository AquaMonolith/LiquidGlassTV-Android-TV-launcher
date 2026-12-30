package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.View;

import com.liquidglasstv.launcher.perf.DeviceProfile;
import com.liquidglasstv.launcher.perf.FramePacer;
import com.liquidglasstv.launcher.ui.AnimPolicy;

import java.util.Random;

public class WeatherFxView extends View {
    public static final int CLEAR = 0;
    public static final int RAIN = 1;
    public static final int SNOW = 2;
    public static final int SUN = 3;
    public static final int CLOUD = 4;
    public static final int FOG = 5;
    public static final int THUNDER = 6;

    private static final int MAX = 90;
    private int mode = CLEAR;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path boltPath = new Path();
    private final Path branchPath = new Path();
    private final Random rnd = new Random();
    private final float density;

    private float[] xs = new float[MAX];
    private float[] ys = new float[MAX];
    private float[] sp = new float[MAX];
    private float[] sz = new float[MAX];
    private float[] ph = new float[MAX];
    private int[] layer = new int[MAX];
    private int count = 0;

    private boolean running;
    private float t = 0f;
    private long lastNanos = 0L;
    private final FramePacer framePacer = new FramePacer();

    private int sunW = -1, sunH = -1;
    private int thunderCycle = -1, thunderW = -1, thunderH = -1;

    private Bitmap snowDot;
    private Bitmap sunDot;
    private Bitmap cloudPuff;
    private Bitmap fogPuff;
    private Bitmap rainStreak;

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long nanos) {
            if (!running) return;
            if (!AnimPolicy.enabled(getContext())) {
                running = false;
                Choreographer.getInstance().removeFrameCallback(this);
                invalidate();
                return;
            }
            if (!framePacer.shouldDraw(nanos, DeviceProfile.get(getContext()).targetFps())) {
                Choreographer.getInstance().postFrameCallback(this);
                return;
            }
            float dt = lastNanos == 0L ? 0.016f : Math.min(0.05f, (nanos - lastNanos) / 1e9f);
            lastNanos = nanos;
            t += dt;
            step(dt / 0.033f);
            postInvalidateOnAnimation();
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

    public void setMode(int m) {
        int desired = (m == CLOUD) ? 11 : (m == FOG) ? 8 : (m == SUN) ? 44
                : (m == THUNDER) ? 80 : (m == RAIN) ? 74 : m == CLEAR ? 0 : 66;
        int newCount = DeviceProfile.get(getContext()).weatherParticles(desired);
        if (m == mode && count == newCount) return;
        mode = m;
        count = newCount;
        stop();
        if (m == CLEAR) {
            invalidate();
            return;
        }
        for (int i = 0; i < count; i++) {
            xs[i] = rnd.nextFloat();
            ys[i] = rnd.nextFloat();
            boolean near = (i % 3) == 0;
            layer[i] = near ? 1 : 0;
            sp[i] = (near ? 0.9f : 0.45f) + rnd.nextFloat() * (near ? 0.5f : 0.35f);
            sz[i] = 0.55f + rnd.nextFloat() * 0.9f;
            ph[i] = rnd.nextFloat() * 6.28f;
        }
        t = 0f;
        lastNanos = 0L;
        if (!AnimPolicy.enabled(getContext())) {
            running = false;
            invalidate();
            return;
        }
        running = true;
        Choreographer.getInstance().postFrameCallback(frame);
    }

    public void resume() {
        if (mode == CLEAR || running) return;
        if (!AnimPolicy.enabled(getContext())) {
            invalidate();
            return;
        }
        running = true;
        lastNanos = 0L;
        framePacer.reset();
        Choreographer.getInstance().postFrameCallback(frame);
    }

    public void stop() {
        running = false;
        framePacer.reset();
        Choreographer.getInstance().removeFrameCallback(frame);
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    private void step(float k) {
        for (int i = 0; i < count; i++) {
            float speed = sp[i];
            if (mode == RAIN || mode == THUNDER) {
                ys[i] += 0.055f * speed * k;
                xs[i] -= 0.0032f * speed * k;
                if (ys[i] > 1.14f) { ys[i] = -0.14f; xs[i] = rnd.nextFloat() * 1.1f; }
            } else if (mode == FOG) {
                xs[i] += 0.00045f * speed * k;
                ys[i] += (float) Math.sin(t * 0.25f + ph[i]) * 0.00018f * k;
                if (xs[i] > 1.3f) { xs[i] = -0.3f; ys[i] = 0.15f + rnd.nextFloat() * 0.75f; }
            } else if (mode == SNOW) {
                ys[i] += 0.0085f * speed * k;
                xs[i] += (float) Math.sin(t * 0.9f + ph[i]) * 0.0009f * k;
                if (ys[i] > 1.08f) { ys[i] = -0.08f; xs[i] = rnd.nextFloat(); }
            } else if (mode == SUN) {
                ys[i] -= 0.0022f * speed * k;
                xs[i] += (float) Math.sin(t * 0.6f + ph[i]) * 0.0004f * k;
                if (ys[i] < -0.08f) { ys[i] = 1.08f; xs[i] = rnd.nextFloat(); }
            } else if (mode == CLOUD) {
                xs[i] += 0.00055f * speed * k;
                if (xs[i] > 1.3f) { xs[i] = -0.3f; ys[i] = rnd.nextFloat(); }
            }
            if (xs[i] < -0.15f) xs[i] = 1.1f;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (mode == CLEAR || xs == null) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (mode == RAIN) drawRain(canvas, w, h);
        else if (mode == SNOW) drawSnow(canvas, w, h);
        else if (mode == SUN) drawSun(canvas, w, h);
        else if (mode == CLOUD) drawCloud(canvas, w, h);
        else if (mode == FOG) drawFog(canvas, w, h);
        else if (mode == THUNDER) drawThunder(canvas, w, h);
    }

    private Bitmap softSprite(int size, int coreColor, int edgeColor) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float r = size / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(r, r, r, coreColor, edgeColor, Shader.TileMode.CLAMP));
        c.drawCircle(r, r, r, p);
        return b;
    }

    private Bitmap rainSprite() {
        int w = Math.max(8, (int) dp(10f));
        int h = Math.max(32, (int) dp(44f));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, h,
                0x00FFFFFF, 0xB0FFFFFF, Shader.TileMode.CLAMP));
        p.setStrokeWidth(Math.max(2f, dp(1.6f)));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(w * 0.65f, 0, w * 0.35f, h, p);
        return b;
    }

    private void ensureSprites() {
        int s = Math.max(32, (int) dp(24f));
        if (snowDot == null) snowDot = softSprite(s, 0xE6FFFFFF, 0x00FFFFFF);
        if (sunDot == null) sunDot = softSprite(s, Color.argb(200, 255, 232, 180), Color.argb(0, 255, 210, 130));
        if (cloudPuff == null) cloudPuff = softSprite(Math.max(64, (int) dp(160f)), 0x7AFFFFFF, 0x00FFFFFF);
        if (fogPuff == null) fogPuff = softSprite(Math.max(64, (int) dp(240f)), 0x38D7E3EE, 0x00D7E3EE);
        if (rainStreak == null) rainStreak = rainSprite();
    }

    private void drawRain(Canvas canvas, int w, int h) {
        ensureSprites();
        float bw = rainStreak.getWidth();
        float bh = rainStreak.getHeight();
        for (int pass = 0; pass < 2; pass++) {
            boolean near = pass == 1;
            for (int i = 0; i < count; i++) {
                if (layer[i] != (near ? 1 : 0)) continue;
                float scale = (near ? 1.05f : 0.68f) * sz[i];
                float dw = bw * scale;
                float dh = bh * scale;
                float x = xs[i] * w - dw / 2f;
                float y = ys[i] * h - dh;
                paint.setAlpha(near ? 210 : 105);
                canvas.drawBitmap(rainStreak, x, y, paint);
            }
        }
        paint.setAlpha(255);
    }

    private void drawSnow(Canvas canvas, int w, int h) {
        ensureSprites();
        for (int pass = 0; pass < 2; pass++) {
            boolean near = pass == 1;
            for (int i = 0; i < count; i++) {
                if (layer[i] != (near ? 1 : 0)) continue;
                float d = dp((near ? 14f : 8f) * sz[i]);
                float x = xs[i] * w - d / 2f;
                float y = ys[i] * h - d / 2f;
                paint.setAlpha(near ? 225 : 120);
                canvas.drawBitmap(snowDot, x, y, paint);
            }
        }
        paint.setAlpha(255);
    }

    private void drawSun(Canvas canvas, int w, int h) {
        ensureSprites();
        float gx = w * 0.82f;
        float gy = h * 0.12f;
        float glowR = Math.max(w, h) * 0.55f;
        float breathe = 0.9f + 0.1f * (float) Math.sin(t * 0.7f);
        if (sunW != w || sunH != h) {
            sunW = w;
            sunH = h;
            glowPaint.setShader(new RadialGradient(gx, gy, glowR,
                    0xFFFFD68C, 0x00FFC878, Shader.TileMode.CLAMP));
        }
        glowPaint.setAlpha((int) (44 * breathe));
        canvas.drawRect(0, 0, w, h, glowPaint);

        for (int i = 0; i < count; i++) {
            float x = xs[i] * w;
            float y = ys[i] * h;
            float d = dp((layer[i] == 1 ? 22f : 12f) * sz[i]);
            float twinkle = 0.55f + 0.45f * (float) Math.sin(t * 1.6f + ph[i]);
            paint.setAlpha((int) ((layer[i] == 1 ? 150 : 85) * twinkle));
            canvas.drawBitmap(sunDot, x - d / 2f, y - d / 2f, paint);
        }
        paint.setAlpha(255);
    }

    private void drawCloud(Canvas canvas, int w, int h) {
        ensureSprites();
        for (int i = 0; i < count; i++) {
            float x = xs[i] * w;
            float y = ys[i] * h;
            float d = dp((layer[i] == 1 ? 360f : 240f) * sz[i]);
            paint.setAlpha(layer[i] == 1 ? 150 : 95);
            canvas.drawBitmap(cloudPuff, x - d / 2f, y - d / 2f, paint);
            paint.setAlpha(layer[i] == 1 ? 95 : 60);
            canvas.drawBitmap(cloudPuff, x - d * 0.15f, y - d * 0.62f, paint);
        }
        paint.setAlpha(255);
    }

    private void drawFog(Canvas canvas, int w, int h) {
        ensureSprites();
        canvas.drawColor(Color.argb(8, 214, 228, 242));
        for (int i = 0; i < count; i++) {
            float x = xs[i] * w;
            float y = (0.45f + 0.55f * ys[i]) * h;
            float d = dp((layer[i] == 1 ? 380f : 280f) * sz[i]);
            int breathe = (int) (64 + 26 * Math.sin(t * 0.45f + ph[i]));
            paint.setAlpha(Math.max(0, Math.min(255, breathe)));
            canvas.drawBitmap(fogPuff, x - d / 2f, y - d / 2f, paint);
        }
        paint.setAlpha(255);
    }

    private void drawThunder(Canvas canvas, int w, int h) {
        ensureSprites();
        drawRain(canvas, w, h);
        float phase = (float) (t % 6.4f);
        float flash = 0f;
        if (phase < 0.18f) flash = (float) Math.sin(phase / 0.18f * Math.PI);
        else if (phase > 0.30f && phase < 0.42f) flash = 0.65f * (float) Math.sin((phase - 0.30f) / 0.12f * Math.PI);
        if (flash <= 0.01f) return;

        int cycle = (int) (t / 6.4f);
        float bx = w * (0.16f + 0.68f * (((cycle * 37 + 13) % 100) / 100f));
        float top = h * 0.02f;
        float bottom = h * 0.40f;
        boltPath.reset();
        boltPath.moveTo(bx, top);
        int segs = 6;
        float px = bx, py = top;
        for (int i = 1; i <= segs; i++) {
            float y = top + (bottom - top) * i / segs;
            float dx = (float) Math.sin(cycle * 1.7f + i * 2.3f) * w * 0.03f;
            px = bx + dx;
            py = y;
            boltPath.lineTo(px, py);
        }
        branchPath.reset();
        branchPath.moveTo(bx + (float) Math.sin(cycle * 1.7f + 3 * 2.3f) * w * 0.03f, top + (bottom - top) * 0.5f);
        branchPath.lineTo(px + w * 0.035f, top + (bottom - top) * 0.72f);
        branchPath.lineTo(px + w * 0.02f, bottom * 0.92f);

        if (thunderCycle != cycle || thunderW != w || thunderH != h) {
            thunderCycle = cycle;
            thunderW = w;
            thunderH = h;
            glowPaint.setShader(new RadialGradient(bx, top + h * 0.12f, h * 0.26f,
                    0xFFBEDCFF, 0x00BEDCFF, Shader.TileMode.CLAMP));
        }
        glowPaint.setAlpha((int) (46 * flash));
        canvas.drawCircle(bx, top + h * 0.12f, h * 0.26f, glowPaint);

        strokePaint.setColor(Color.argb((int) (110 * flash), 180, 215, 255));
        strokePaint.setStrokeWidth(dp(8f));
        canvas.drawPath(boltPath, strokePaint);
        canvas.drawPath(branchPath, strokePaint);
        strokePaint.setColor(Color.argb((int) (250 * flash), 248, 252, 255));
        strokePaint.setStrokeWidth(dp(2.6f));
        canvas.drawPath(boltPath, strokePaint);
        canvas.drawPath(branchPath, strokePaint);
    }

    private float dp(float v) {
        return v * density;
    }
}
