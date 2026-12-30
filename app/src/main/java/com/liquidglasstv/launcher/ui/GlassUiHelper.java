package com.liquidglasstv.launcher.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.view.View;

public final class GlassUiHelper {
    private static final int ACCENT_SAMPLE_SIZE = 12;

    private GlassUiHelper() {
    }

    public static void setBackgroundSmooth(View target, Drawable next, int durationMs) {
        if (target == null || next == null) {
            return;
        }
        Drawable prev = target.getBackground();
        if (prev instanceof TransitionDrawable) {
            TransitionDrawable current = (TransitionDrawable) prev;
            int layers = current.getNumberOfLayers();
            if (layers > 0) {
                prev = current.getDrawable(layers - 1);
            }
        }
        if (prev == null || durationMs <= 0) {
            target.setBackground(next);
            return;
        }
        if (prev == next) {
            return;
        }
        TransitionDrawable transition = new TransitionDrawable(new Drawable[]{prev, next});
        transition.setCrossFadeEnabled(false);
        target.setBackground(transition);
        transition.startTransition(durationMs);
        // TransitionDrawable otherwise retains the previous full-size bitmap permanently.
        target.postDelayed(() -> {
            if (target.getBackground() == transition) target.setBackground(next);
        }, durationMs + 32L);
    }

    public static GradientDrawable createAdaptiveGlassBg(float density, float radiusDp,
                                                         boolean lightWallpaper) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(lightWallpaper ? 0x7A101520 : 0x38FFFFFF);
        bg.setCornerRadius(density * radiusDp);
        return bg;
    }

    public static int extractAccentColor(Drawable icon, int fallbackColor) {
        if (icon == null) {
            return fallbackColor;
        }
        Rect originalBounds = icon.getBounds();
        Drawable work = icon.mutate();
        Bitmap small = null;
        try {
            small = Bitmap.createBitmap(ACCENT_SAMPLE_SIZE, ACCENT_SAMPLE_SIZE, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(small);
            work.setBounds(0, 0, ACCENT_SAMPLE_SIZE, ACCENT_SAMPLE_SIZE);
            work.draw(canvas);
            float[] hsv = new float[3];
            long rSum = 0;
            long gSum = 0;
            long bSum = 0;
            int count = 0;
            for (int y = 0; y < ACCENT_SAMPLE_SIZE; y++) {
                for (int x = 0; x < ACCENT_SAMPLE_SIZE; x++) {
                    int pixel = small.getPixel(x, y);
                    if (Color.alpha(pixel) < 64) {
                        continue;
                    }
                    int r = Color.red(pixel);
                    int g = Color.green(pixel);
                    int b = Color.blue(pixel);
                    Color.RGBToHSV(r, g, b, hsv);
                    if (hsv[1] > 0.25f && hsv[2] > 0.25f) {
                        rSum += r;
                        gSum += g;
                        bSum += b;
                        count++;
                    }
                }
            }
            if (count == 0) {
                return fallbackColor;
            }
            int r = (int) (rSum / count);
            int g = (int) (gSum / count);
            int b = (int) (bSum / count);
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        } finally {
            work.setBounds(originalBounds);
            if (small != null) {
                small.recycle();
            }
        }
    }
}
