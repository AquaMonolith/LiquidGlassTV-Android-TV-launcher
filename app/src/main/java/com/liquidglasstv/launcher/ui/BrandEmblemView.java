package com.liquidglasstv.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;
import com.liquidglasstv.launcher.R;

/** Existing transparent LiquidGlassTV brand mark, shown without its icon-safe-area padding. */
public final class BrandEmblemView extends View {
    private static Bitmap artwork;
    private static Rect artworkBounds;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shimmer = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF target = new RectF();
    private final boolean moving;
    private ValueAnimator animator;
    private float phase = -1f;

    public BrandEmblemView(Context context, boolean moving) {
        super(context);
        this.moving = moving;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (artwork == null) {
            artwork = BitmapFactory.decodeResource(getResources(), R.drawable.launcher_foreground);
            if (artwork != null) {
                int w = artwork.getWidth(), h = artwork.getHeight();
                int[] pixels = new int[w*h];
                artwork.getPixels(pixels, 0, w, 0, 0, w, h);
                int l = w, t = h, r = 0, b = 0;
                for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
                    if ((pixels[y*w+x] >>> 24) > 3) {
                        l = Math.min(l,x); t = Math.min(t,y);
                        r = Math.max(r,x+1); b = Math.max(b,y+1);
                    }
                }
                artworkBounds = l < r && t < b ? new Rect(l,t,r,b) : new Rect(0,0,w,h);
            }
        }
        shimmer.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (artwork == null || artworkBounds == null) return;
        float w=getWidth(), h=getHeight();
        float k=Math.min(w*.82f/artworkBounds.width(), h*.82f/artworkBounds.height());
        float hw=artworkBounds.width()*k/2, hh=artworkBounds.height()*k/2;
        float centerX=w/2, centerY=h/2;
        target.set(centerX-hw,centerY-hh,centerX+hw,centerY+hh);
        canvas.save();
        if (phase >= 0f) {
            double theta=phase*2*Math.PI;
            canvas.translate(0f,(float)Math.sin(theta)*h*.045f);
            canvas.rotate((float)Math.sin(theta)*4.5f,centerX,centerY);
            float scale=1f+.015f*(float)Math.cos(theta);
            canvas.scale(scale,scale,centerX,centerY);
            int layer=canvas.saveLayer(target.left,target.top,target.right,target.bottom,null);
            canvas.drawBitmap(artwork,artworkBounds,target,imagePaint);
            float x=target.left + (target.width()*1.7f)*phase - target.width()*.35f;
            float band=target.width()*.19f;
            shimmer.setShader(new LinearGradient(x-band,target.top,x+band,target.bottom,
                    new int[]{0x00FFFFFF,0x55BDF4FF,0x7CFFFFFF,0x00FFFFFF},
                    new float[]{0f,.35f,.59f,1f},Shader.TileMode.CLAMP));
            canvas.drawRect(target,shimmer);
            canvas.restoreToCount(layer);
        } else {
            canvas.drawBitmap(artwork,artworkBounds,target,imagePaint);
        }
        canvas.restore();
    }

    private void updateAnimation() {
        boolean run = moving && isAttachedToWindow() && isShown() && hasWindowFocus() && AnimPolicy.enabled(getContext());
        if (run && animator == null) {
            animator = ValueAnimator.ofFloat(0f,1f);
            animator.setDuration(AnimPolicy.duration(getContext(),3600L));
            animator.setInterpolator(new LinearInterpolator());
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.addUpdateListener(a -> { phase=(float)a.getAnimatedValue(); invalidate(); });
            animator.start();
        } else if (!run && animator != null) {
            animator.cancel();
            animator=null;
            phase=-1f;
            invalidate();
        }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); updateAnimation(); }
    @Override public void onWindowFocusChanged(boolean focused) { super.onWindowFocusChanged(focused); updateAnimation(); }
    @Override protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed,visibility);
        updateAnimation();
    }
    @Override protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        animator=null;
        phase=-1f;
        super.onDetachedFromWindow();
    }
}
