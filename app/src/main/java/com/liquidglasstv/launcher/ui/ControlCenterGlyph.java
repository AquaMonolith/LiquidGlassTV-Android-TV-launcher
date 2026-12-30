package com.liquidglasstv.launcher.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Layered icon shapes. Frame geometry never moves; only the semantic part animates. */
final class ControlCenterGlyph extends Drawable {
    private final ControlCenterMotion.Motion motion;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path mask = new Path();
    private float progress = -1;
    private int alpha = 255;

    ControlCenterGlyph(ControlCenterMotion.Motion motion) {
        this.motion = motion;
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }
    void phase(float progress) { this.progress = progress; invalidateSelf(); }
    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        c.save();
        float k = Math.min(b.width(), b.height()) / 24f;
        c.translate(b.exactCenterX() - 12*k, b.exactCenterY() - 12*k);
        c.scale(k,k);
        p.setAlpha(alpha);
        float spring = progress < 0 ? 0f : spring(progress);
        switch (motion) {
            case UPDATE:
                stroke(c,4,17,4,19,6,21,18,21,20,19,20,17);
                c.save(); c.translate(0, 3f*spring);
                stroke(c,12,3,12,14,8,10); stroke(c,12,14,16,10); c.restore(); break;
            case CAPSULE:
                // Two outlined switches. Their thumbs move independently while the capsule is focused.
                c.drawRoundRect(2.5f,3.8f,21.5f,10.6f,3.4f,3.4f,p);
                c.drawRoundRect(2.5f,13.4f,21.5f,20.2f,3.4f,3.4f,p);
                float slide = progress < 0f ? 0f : 2.4f * spring;
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(6.6f + slide,7.2f,1.8f,p);
                c.drawCircle(17.4f - slide,16.8f,1.8f,p);
                p.setStyle(Paint.Style.STROKE);
                break;
            case AIRPLAY:
                // Do not fill the triangle with an opaque color: its actual glass must show through.
                // Exclude the expanded moving triangle from the fixed screen's draw pass.
                float rise = AirPlayGeometry.rise(progress);
                mask.reset();
                mask.moveTo(AirPlayGeometry.CENTER-AirPlayGeometry.MASK_HALF,AirPlayGeometry.MASK_BOTTOM-rise);
                mask.lineTo(AirPlayGeometry.CENTER,AirPlayGeometry.MASK_TOP-rise);
                mask.lineTo(AirPlayGeometry.CENTER+AirPlayGeometry.MASK_HALF,AirPlayGeometry.MASK_BOTTOM-rise);
                mask.close();
                c.save();
                c.clipOutPath(mask); // API 26, the launcher's minimum supported Android.
                c.drawRoundRect(2.5f,3.5f,21.5f,16.5f,2,2,p);
                c.restore();
                c.save();
                c.translate(0f,-rise);
                stroke(c,AirPlayGeometry.CENTER-AirPlayGeometry.HALF,AirPlayGeometry.BOTTOM,
                        AirPlayGeometry.CENTER,AirPlayGeometry.TOP,
                        AirPlayGeometry.CENTER+AirPlayGeometry.HALF,AirPlayGeometry.BOTTOM,
                        AirPlayGeometry.CENTER-AirPlayGeometry.HALF,AirPlayGeometry.BOTTOM);
                c.restore();
                break;
            case WIFI:
                wifi(c); break;
            case SLEEP:
                c.drawRoundRect(2.5f,3.5f,21.5f,17.5f,2,2,p);
                stroke(c,8,21,16,21); stroke(c,12,17.5f,12,21);
                c.save(); c.rotate(progress < 0 ? 0 : progress*360f,12,10.5f);
                stroke(c,12,6.2f,13.2f,9.3f,16.3f,10.5f,13.2f,11.7f,12,14.8f,
                        10.8f,11.7f,7.7f,10.5f,10.8f,9.3f,12,6.2f);
                c.restore(); break;
            case LAUNCHER:
                c.drawRoundRect(2.5f,3.5f,21.5f,18.5f,2,2,p);
                stroke(c,9,21,15,21); stroke(c,12,18.5f,12,21);
                for (int i=0;i<3;i++) {
                    float y=7.5f+i*3.5f;
                    stroke(c,5.5f,y,18.5f,y);
                    float x=progress < 0 ? 8+i*4 : 12+4.4f*(float)Math.sin((progress+i/3f)*2*Math.PI);
                    p.setStyle(Paint.Style.FILL); c.drawCircle(x,y,1.8f,p); p.setStyle(Paint.Style.STROKE);
                }
                break;
            case SOUND:
                stroke(c,3,9,6,9,11,5,11,19,6,15,3,15,3,9);
                p.setAlpha(phaseAlpha(0)); c.drawArc(9,7,20,17,-50,100,false,p);
                p.setAlpha(phaseAlpha(1)); c.drawArc(8,3,24,21,-45,90,false,p); break;
            default: break;
        }
        p.setAlpha(alpha);
        c.restore();
    }
    private int phaseAlpha(int index) {
        if (progress < 0) return alpha;
        return (int)(alpha*(.22f+.78f*Math.max(0,Math.min(1,progress*3-index))));
    }
    private void wifi(Canvas c) {
        // Three arcs fill sequentially upward. The dot stays legible at all times.
        p.setStyle(Paint.Style.FILL); c.drawCircle(12,19.5f,1.25f,p); p.setStyle(Paint.Style.STROKE);
        for (int i=0;i<3;i++) {
            float r = 5f+i*4f;
            p.setAlpha(phaseAlpha(i));
            c.drawArc(12-r,19.5f-r,12+r,19.5f+r,-135,90,false,p);
        }
    }
    static float spring(float t) {
        // smooth forward movement, a small overshoot and return, starting/ending at rest
        return (float)(Math.sin(Math.PI * t) * (1.0 + .18*Math.sin(t * 4*Math.PI)));
    }
    private void stroke(Canvas c, float... xy) {
        path.reset(); path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
        c.drawPath(path,p);
    }
    @Override public void setTintList(android.content.res.ColorStateList tint) {
        setColorFilter(tint == null ? null : new android.graphics.PorterDuffColorFilter(
                tint.getColorForState(getState(), tint.getDefaultColor()), android.graphics.PorterDuff.Mode.SRC_IN));
    }
    @Override public void setAlpha(int value) { alpha=value; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return 24; }
    @Override public int getIntrinsicHeight() { return 24; }
}
