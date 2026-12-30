package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;

/** A single drawing layer outside the scrolling dock. Never changes a tile's measurements
 * and never takes remote, touch or accessibility focus. */
public final class DockFocusLabelView extends View {
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final int gap, inset, maxTextWidth;
    private final int[] origin = new int[2];
    private final int[] iconLocation = new int[2];
    private final int[] dockLocation = new int[2];
    private String label = "";
    private int center, bottom;

    public DockFocusLabelView(Context context) {
        super(context);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f,
                getResources().getDisplayMetrics()));
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(dp(4), 0f, dp(1), 0xD9000000);
        gap = dp(8);
        inset = dp(8);
        maxTextWidth = dp(420);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public int clearancePx() {
        Paint.FontMetrics fm = paint.getFontMetrics();
        return (int) Math.ceil(fm.bottom - fm.top) + gap + dp(5);
    }

    public void clearLabel() {
        if (label.isEmpty()) return;
        label = "";
        invalidate();
    }

    public void showAbove(String text, View icon, View dock) {
        if (text == null || text.isEmpty() || icon == null || dock == null
                || getWidth() <= 0 || !icon.isShown() || !dock.isShown()) {
            clearLabel();
            return;
        }
        icon.getLocationInWindow(iconLocation);
        dock.getLocationInWindow(dockLocation);
        getLocationInWindow(origin);
        int iconRight = iconLocation[0] + icon.getWidth();
        int viewportRight = dockLocation[0] + dock.getWidth();
        if (iconRight <= dockLocation[0] || iconLocation[0] >= viewportRight) {
            clearLabel();
            return;
        }
        int requestedCenter = Math.max(dockLocation[0], Math.min(viewportRight,
                iconLocation[0] + icon.getWidth() / 2)) - origin[0];
        int requestedBottom = dockLocation[1] - origin[1] - gap;
        if (!text.equals(label) || center != requestedCenter || bottom != requestedBottom) {
            label = text;
            center = requestedCenter;
            bottom = requestedBottom;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (label.isEmpty()) return;
        int available = Math.min(maxTextWidth, getWidth() - 2 * inset);
        if (available <= 0) return;
        String display = TextUtils.ellipsize(label, paint, available, TextUtils.TruncateAt.END).toString();
        Paint.FontMetrics fm = paint.getFontMetrics();
        float textHeight = fm.bottom - fm.top;
        // Top clearance normally makes this positive, even at the upper endpoint.
        if (bottom < textHeight || bottom > getHeight()) return;
        int x = DockGeometry.labelCenterX(getWidth(), center,
                (int) Math.ceil(paint.measureText(display)), inset);
        canvas.drawText(display, x, bottom - fm.bottom, paint);
    }
}
