package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;

/** A single drawing layer outside the scrolling dock. Never changes a tile's measurements
 * and never takes remote, touch or accessibility focus. */
public final class DockFocusLabelView extends View {
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final int gap, inset;
    private final int[] origin = new int[2];
    private final int[] iconLocation = new int[2];
    private final int[] dockLocation = new int[2];
    private String label = "";
    private int center, occupiedTop, occupiedBottom;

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
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public int clearancePx() {
        Paint.FontMetrics fm = paint.getFontMetrics();
        // Keep the existing geometry even when the name moves to the lower side.
        return (int) Math.ceil(fm.bottom - fm.top) + gap + dp(5);
    }

    public void clearLabel() {
        if (label.isEmpty()) return;
        label = "";
        invalidate();
    }

    public void showAdaptive(String text, View icon, View dock) {
        if (text == null || text.isEmpty() || icon == null || dock == null
                || getWidth() <= 0 || getHeight() <= 0 || !icon.isShown() || !dock.isShown()) {
            clearLabel();
            return;
        }
        icon.getLocationInWindow(iconLocation);
        dock.getLocationInWindow(dockLocation);
        getLocationInWindow(origin);
        // The icon FRAME actually receives the scale/translation from FocusScale;
        // use its transformed bounds, not the unscaled focusable tile container.
        int iconWidth = (int) Math.ceil(icon.getWidth() * Math.abs(icon.getScaleX()));
        int iconHeight = (int) Math.ceil(icon.getHeight() * Math.abs(icon.getScaleY()));
        int viewportRight = dockLocation[0] + dock.getWidth();
        // A newly focused tile may momentarily be outside the scroll viewport.
        // Keep displaying its name at the nearest visible edge until scrolling lands.
        int requestedCenter = Math.max(dockLocation[0], Math.min(viewportRight,
                iconLocation[0] + iconWidth / 2)) - origin[0];
        int requestedTop = Math.min(dockLocation[1], iconLocation[1]) - origin[1];
        int requestedBottom = Math.max(dockLocation[1] + dock.getHeight(),
                iconLocation[1] + iconHeight) - origin[1];
        // App label line breaks don't make a second line in this single-line style.
        String singleLine = VisibleText.normalize(text.replace('\n', ' ').replace('\r', ' ')).toString();
        if (!singleLine.equals(label) || center != requestedCenter || occupiedTop != requestedTop
                || occupiedBottom != requestedBottom) {
            label = singleLine;
            center = requestedCenter;
            occupiedTop = requestedTop;
            occupiedBottom = requestedBottom;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (label.isEmpty() || getWidth() <= 0 || getHeight() <= 0) return;
        Paint.FontMetrics fm = paint.getFontMetrics();
        float textWidth = paint.measureText(label);
        float textHeight = fm.bottom - fm.top;
        // Do not truncate or alter the usual label style. Only an exceptionally
        // long name (or tiny display) scales uniformly to remain fully visible.
        float scale = DockGeometry.labelScale(textWidth, textHeight, getWidth(), getHeight(), inset);
        float width = textWidth * scale;
        int height = (int) Math.ceil(textHeight * scale);
        DockGeometry.LabelPlacement placement = DockGeometry.labelVertical(getHeight(), occupiedTop,
                occupiedBottom, height, gap, inset);
        float x = DockGeometry.labelCenter(getWidth(), center, width, inset);
        float baseline = placement.top - fm.top * scale;
        if (scale < 1f) {
            canvas.save();
            canvas.translate(x, baseline);
            canvas.scale(scale, scale);
            canvas.drawText(label, 0f, 0f, paint);
            canvas.restore();
        } else {
            canvas.drawText(label, x, baseline, paint);
        }
    }
}
