package com.liquidglasstv.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.Random;

/** Static metallic strands tucked into three photographed branch tiers. */
final class FestiveTinsel {
    private static final int WIDTH = 372, HEIGHT = 600;
    // x left, y left, x right, y right, drape, gold/silver.
    static final float[][] STRANDS = {
            {.36f, .26f, .64f, .30f, .043f, 0f},
            {.27f, .44f, .71f, .40f, .060f, 1f},
            {.18f, .62f, .82f, .65f, .075f, 0f}
    };
    private static final int[] SILVER = {
            0xff747975, 0xffaeb2b1, 0xffd0d5d4, 0xffeeeee6, 0xfff9f8ef
    };
    private static final int[] GOLD = {
            0xff826e3d, 0xffb49b59, 0xffd8be78, 0xffecd79b, 0xfffff0cc
    };

    private FestiveTinsel() {}

    static float y(float[] strand, float t) {
        return strand[1] + (strand[3] - strand[1]) * t + 4f * strand[4] * t * (1f - t);
    }
    static float endFade(float t) {
        // Fade into the needles at the mount points instead of visibly hanging in mid-air.
        float v = Math.max(0f, Math.min(1f, Math.min(t, 1f-t) * 9f));
        return v*v*(3f-2f*v);
    }

    static Bitmap create() {
        Bitmap layer = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(layer);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        for (int row = 0; row < STRANDS.length; row++) {
            float[] strand = STRANDS[row];
            int[] colors = strand[5] == 1f ? GOLD : SILVER;
            float left = strand[0] * WIDTH, right = strand[2] * WIDTH;
            int samples = Math.max(1, Math.round((right-left) * 2.5f));
            Random random = new Random(2761L + row * 872L);

            // Very fine, partly hidden core fibre, with a different sheen on each section.
            for (int i = 0; i < samples; i++) {
                float t = i / (float) samples, next = (i+1f)/samples;
                paint.setColor(colors[1]);
                paint.setAlpha(Math.round(116f * endFade(t)));
                paint.setStrokeWidth(1.35f);
                canvas.drawLine(left+(right-left)*t, y(strand,t)*HEIGHT,
                        left+(right-left)*next, y(strand,next)*HEIGHT, paint);
            }
            // Small irregular foil filaments; dark valleys, satin faces and a few bright tips.
            for (int i = 0; i < samples; i++) {
                float t = i / (float) samples;
                float fade = endFade(t);
                float x = left+(right-left)*t;
                float baseline = y(strand,t)*HEIGHT;
                float jitter = (random.nextFloat()-.5f)*2.1f;
                float direction = random.nextBoolean() ? 1f : -1f;
                float len = (1.35f + random.nextFloat()*4.1f) * (.38f+.62f*fade);
                float sweep = (random.nextFloat()-.5f)*6.2f;
                int shade = random.nextInt(colors.length);
                paint.setColor(colors[shade]);
                paint.setAlpha(Math.round((shade == 4 ? 235f : 174f) * fade));
                paint.setStrokeWidth(.48f + random.nextFloat()*.63f);
                canvas.drawLine(x, baseline+jitter, x+sweep, baseline+jitter+direction*len, paint);
            }
        }
        return layer;
    }
}
