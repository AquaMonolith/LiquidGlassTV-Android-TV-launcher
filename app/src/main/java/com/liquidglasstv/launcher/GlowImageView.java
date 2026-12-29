package com.liquidglasstv.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

public class GlowImageView extends ImageView {
    private boolean glow = false;
    private Bitmap iconBitmap;
    private Bitmap glowBitmap;
    private int cachedViewSize = 0;
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int iconSizePx;

    public GlowImageView(Context context) {
        super(context);
        iconSizePx = Math.round(46f * context.getResources().getDisplayMetrics().density);
    }

    public GlowImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        iconSizePx = Math.round(46f * context.getResources().getDisplayMetrics().density);
    }

    public GlowImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        iconSizePx = Math.round(46f * context.getResources().getDisplayMetrics().density);
    }

    public void setGlow(boolean enabled) {
        if (glow != enabled) {
            glow = enabled;
            invalidate();
        }
    }

    public boolean isGlow() {
        return glow;
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        invalidateCache();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        invalidateCache();
    }

    private void invalidateCache() {
        iconBitmap = null;
        glowBitmap = null;
        cachedViewSize = 0;
    }

    private Bitmap renderIconBitmap(int size) {
        Drawable d = getDrawable();
        if (d == null || size <= 0) return null;
        try {
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Rect old = d.copyBounds();
            d.setBounds(0, 0, size, size);
            d.draw(c);
            d.setBounds(old);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    
    private Bitmap buildGlowBitmap(Bitmap src, int glowSize) {
        int iconSize = src.getWidth();
        int pad = Math.max(0, (glowSize - iconSize) / 2);

        int[] srcPixels = new int[iconSize * iconSize];
        src.getPixels(srcPixels, 0, iconSize, 0, 0, iconSize, iconSize);

        float[] alpha = new float[glowSize * glowSize];
        for (int y = 0; y < iconSize; y++) {
            int dstRow = (y + pad) * glowSize + pad;
            int srcRow = y * iconSize;
            for (int x = 0; x < iconSize; x++) {
                alpha[dstRow + x] = Color.alpha(srcPixels[srcRow + x]);
            }
        }

        float[] tmp = new float[alpha.length];
        int radius1 = Math.max(3, iconSize / 18);
        blurHorizontal(alpha, tmp, glowSize, glowSize, radius1);
        blurVertical(tmp, alpha, glowSize, glowSize, radius1);
        int radius2 = Math.max(4, iconSize / 12);
        blurHorizontal(alpha, tmp, glowSize, glowSize, radius2);
        blurVertical(tmp, alpha, glowSize, glowSize, radius2);

        int[] out = new int[glowSize * glowSize];
        for (int i = 0; i < out.length; i++) {
            int a = (int) Math.min(255f, alpha[i] * 2.5f);
            out[i] = (a << 24) | 0x00FFFFFF;
        }
        Bitmap bmp = Bitmap.createBitmap(glowSize, glowSize, Bitmap.Config.ARGB_8888);
        bmp.setPixels(out, 0, glowSize, 0, 0, glowSize, glowSize);
        return bmp;
    }

    private static void blurHorizontal(float[] in, float[] out, int w, int h, int radius) {
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = 0f;
            int count = 0;
            for (int x = -radius; x <= radius; x++) {
                int xx = Math.min(w - 1, Math.max(0, x));
                sum += in[row + xx];
                count++;
            }
            for (int x = 0; x < w; x++) {
                out[row + x] = sum / count;
                int add = Math.min(w - 1, x + radius + 1);
                int rem = Math.max(0, x - radius);
                sum += in[row + add] - in[row + rem];
            }
        }
    }

    private static void blurVertical(float[] in, float[] out, int w, int h, int radius) {
        for (int x = 0; x < w; x++) {
            float sum = 0f;
            int count = 0;
            for (int y = -radius; y <= radius; y++) {
                int yy = Math.min(h - 1, Math.max(0, y));
                sum += in[yy * w + x];
                count++;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = sum / count;
                int add = Math.min(h - 1, y + radius + 1);
                int rem = Math.max(0, y - radius);
                sum += in[add * w + x] - in[rem * w + x];
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!glow) {
            super.onDraw(canvas);
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            super.onDraw(canvas);
            return;
        }
        int viewSize = Math.min(w, h);
        if (iconBitmap == null || cachedViewSize != viewSize) {
            int iconSize = Math.min(iconSizePx, viewSize);
            iconBitmap = renderIconBitmap(iconSize);
            glowBitmap = iconBitmap == null ? null : buildGlowBitmap(iconBitmap, viewSize);
            cachedViewSize = viewSize;
        }
        if (iconBitmap == null || glowBitmap == null) {
            super.onDraw(canvas);
            return;
        }

        
        glowPaint.setAlpha(255);
        canvas.drawBitmap(glowBitmap, (w - glowBitmap.getWidth()) / 2f,
                (h - glowBitmap.getHeight()) / 2f, glowPaint);

        
        int iconSize = iconBitmap.getWidth();
        canvas.drawBitmap(iconBitmap, (w - iconSize) / 2f, (h - iconSize) / 2f, iconPaint);
    }
}
