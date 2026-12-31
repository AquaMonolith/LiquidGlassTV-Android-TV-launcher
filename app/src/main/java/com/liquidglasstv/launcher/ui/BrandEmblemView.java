package com.liquidglasstv.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;
import com.liquidglasstv.updatecore.LeafWave;
import com.liquidglasstv.launcher.R;

/** Existing transparent LiquidGlassTV brand mark, shown without its icon-safe-area padding. */
public final class BrandEmblemView extends View {
    private static Bitmap artwork;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float[] mesh = new float[LeafWave.FLOAT_COUNT];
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
                if (l < r && t < b) artwork = Bitmap.createBitmap(artwork, l, t, r-l, b-t);
            }
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (artwork == null) return;
        float w=getWidth(), h=getHeight();
        float fit=moving ? LeafWave.FIT : .82f;
        float k=Math.min(w*fit/artwork.getWidth(), h*fit/artwork.getHeight());
        float hw=artwork.getWidth()*k/2, hh=artwork.getHeight()*k/2;
        float centerX=w/2, centerY=h/2;
        target.set(centerX-hw,centerY-hh,centerX+hw,centerY+hh);
        if (phase >= 0f) {
            LeafWave.fill(mesh,target.left,target.top,target.width(),target.height(),phase);
            canvas.drawBitmapMesh(artwork,LeafWave.COLUMNS,LeafWave.ROWS,mesh,0,null,0,imagePaint);
        } else {
            canvas.drawBitmap(artwork,null,target,imagePaint);
        }
    }

    private void updateAnimation() {
        boolean run = moving && isAttachedToWindow() && isShown() && hasWindowFocus() && AnimPolicy.enabled(getContext());
        if (run && animator == null) {
            animator = ValueAnimator.ofFloat(0f,1f);
            animator.setDuration(AnimPolicy.duration(getContext(),3800L));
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
