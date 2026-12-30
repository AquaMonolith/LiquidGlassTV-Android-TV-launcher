package com.liquidglasstv.launcher.ui;

import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

/** Exactly one single-line SSID; only overflowing text, never short labels, scrolls. */
public final class ControlCenterSsid {
    private ControlCenterSsid() {}

    public static void bind(TextView text) {
        if (text == null) return;
        text.setSingleLine(true);
        text.setMarqueeRepeatLimit(-1);
        text.setFocusable(false);
        text.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> sync(text));
        text.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { text.post(() -> sync(text)); }
            @Override public void onViewDetachedFromWindow(View v) { text.setSelected(false); }
        });
        text.post(() -> sync(text));
    }

    public static void set(TextView view, CharSequence content) {
        if (view == null) return;
        if (!TextUtils.equals(view.getText(), content)) view.setText(content);
        view.post(() -> sync(view));
    }

    private static void sync(TextView text) {
        int width = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        boolean move = shouldScroll(width,text.getPaint().measureText(text.getText().toString()),
                AnimPolicy.enabled(text.getContext())) && text.isShown();
        TextUtils.TruncateAt mode = move ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END;
        if (text.getEllipsize() != mode) text.setEllipsize(mode);
        if (text.isSelected() != move) text.setSelected(move);
    }

    static boolean shouldScroll(int width, float measuredText, boolean animations) {
        return animations && width > 0 && measuredText > width + .5f;
    }
}
