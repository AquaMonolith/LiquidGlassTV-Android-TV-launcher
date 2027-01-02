package com.liquidglasstv.launcher.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/**
 * Owns one popup's reversible animation. The host is full-screen but fully transparent,
 * so the actual shortcut can be the origin (not an arbitrary point on the small dialog).
 */
public final class ControlCenterReveal {
    private final FrameLayout host;
    private final View panel, shortcut;
    private final View bridge;
    private ControlCenterRevealGeometry.Bounds panelBounds, anchorBounds;
    private ValueAnimator animator;
    private final View.OnLayoutChangeListener panelLayout;
    private float openness;
    private boolean closing, disposed, suspended;
    private Runnable dismiss;

    public ControlCenterReveal(FrameLayout host, View panel, View shortcut) {
        this.host = host;
        this.panel = panel;
        this.shortcut = shortcut;
        bridge = new View(host.getContext());
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xAA7A93AB, 0x7B465C73, 0x80435364});
        surface.setCornerRadius(28f * host.getResources().getDisplayMetrics().density);
        surface.setStroke(Math.max(1, Math.round(host.getResources().getDisplayMetrics().density)), 0xA6E5F5FF);
        bridge.setBackground(surface);
        bridge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        bridge.setAlpha(0f);
        bridge.setVisibility(View.INVISIBLE);
        host.addView(bridge,0,new FrameLayout.LayoutParams(
                Math.max(1,panel.getMeasuredWidth()), Math.max(1,panel.getMeasuredHeight())));
        // Also dispose on window detach even when another popup has already replaced this one.
        host.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { dispose(); }
        });

        boolean animate = AnimPolicy.enabled(host.getContext());
        openness = animate ? 0f : 1f;
        // The caller opens the reveal only once the initial tile style is fixed.
        // Even when animations are disabled the preparation frame stays invisible.
        panel.setAlpha(0f);
        panelLayout = (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> startWhenLaidOut();
    }

    public void open() {
        if (disposed || closing) return;
        panel.addOnLayoutChangeListener(panelLayout);
        panel.post(this::startWhenLaidOut);
    }

    private void startWhenLaidOut() {
        if (disposed || suspended || panelBounds != null || closing || !panel.isAttachedToWindow()
                || panel.getWidth() <= 0 || panel.getHeight() <= 0) return;
        panel.removeOnLayoutChangeListener(panelLayout);
        panelBounds = screenBounds(panel, false);
        anchorBounds = findAnchor();
        panel.setPivotX(panel.getWidth() / 2f);
        panel.setPivotY(panel.getHeight() / 2f);
        apply(openness);
        animateTo(1f);
    }

    public boolean isClosing() { return closing; }

    public boolean isPreparing() { return panelBounds == null; }

    /** Freeze current progress while the system temporarily takes the launcher away. */
    public void suspendMotion() {
        if (disposed || suspended) return;
        suspended = true;
        stopAnimation();
    }

    /** Continue the close from the retained frame after HOME returns to the launcher. */
    public void resumeMotion() {
        if (disposed || !suspended) return;
        suspended = false;
        // A pending HOME always closes; don't restart the opening animation first.
        if (closing) {
            if (panelBounds == null) finishClose();
            else animateTo(0f);
        }
    }

    /** Reverses even a partly opened popup. Repeated Back/Home cannot schedule duplicate dismisses. */
    public void close(Runnable onDismiss) {
        if (disposed || closing) return;
        closing = true;
        dismiss = onDismiss;
        if (panelBounds == null || !AnimPolicy.enabled(host.getContext())) {
            finishClose();
            return;
        }
        // At the resting state it is safe to re-read a shortcut that has since moved.
        if (openness >= .999f) anchorBounds = findAnchor();
        animateTo(0f);
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        dismiss = null;
        stopAnimation();
        panel.removeOnLayoutChangeListener(panelLayout);
        panel.animate().cancel();
        if (bridge.getParent() == host) host.removeView(bridge);
    }

    private void animateTo(float target) {
        stopAnimation();
        if (disposed || suspended) return;
        if (!AnimPolicy.enabled(host.getContext()) || Math.abs(target - openness) < .001f) {
            apply(target);
            if (closing) finishClose();
            return;
        }
        ValueAnimator next = ValueAnimator.ofFloat(openness, target);
        animator = next;
        long whole = target > openness ? 300L : 225L;
        next.setDuration(Math.max(60L, Math.round(whole * Math.abs(target - openness))));
        next.setInterpolator(target > openness
                ? new PathInterpolator(.18f,.83f,.24f,1f)
                : new PathInterpolator(.5f,0f,.65f,.28f));
        next.addUpdateListener(a -> {
            if (animator == next && !disposed) apply((float) a.getAnimatedValue());
        });
        next.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (animator != next || disposed) return;
                animator = null;
                apply(target);
                if (closing) finishClose();
            }
        });
        next.start();
    }

    private void stopAnimation() {
        ValueAnimator old = animator;
        animator = null;
        if (old != null) {
            old.removeAllUpdateListeners();
            old.removeAllListeners();
            old.cancel();
        }
    }

    private void finishClose() {
        Runnable action = dismiss;
        dismiss = null;
        stopAnimation();
        panel.setAlpha(0f);
        bridge.setAlpha(0f);
        bridge.setVisibility(View.INVISIBLE);
        if (action != null && !disposed) action.run();
    }

    private void apply(float value) {
        openness = value;
        if (panelBounds == null || anchorBounds == null) return;
        ControlCenterRevealGeometry.Frame frame = ControlCenterRevealGeometry.frame(anchorBounds, panelBounds, value);
        panel.setTranslationX(frame.x);
        panel.setTranslationY(frame.y);
        panel.setScaleX(frame.scaleX);
        panel.setScaleY(frame.scaleY);
        panel.setAlpha(frame.alpha);
        // Draw the bridge from the actual source capsule to the tiled panel. Use a simple
        // transformed panel-sized view to avoid remeasuring on every animation frame.
        if (frame.morphAlpha > .001f) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bridge.getLayoutParams();
            if (lp.width != panel.getWidth() || lp.height != panel.getHeight()) {
                lp.width = panel.getWidth();
                lp.height = panel.getHeight();
                bridge.setLayoutParams(lp);
            }
            int[] hostPosition = new int[2];
            host.getLocationOnScreen(hostPosition);
            bridge.setPivotX(0f);
            bridge.setPivotY(0f);
            bridge.setTranslationX(frame.bounds.left - hostPosition[0]);
            bridge.setTranslationY(frame.bounds.top - hostPosition[1]);
            bridge.setScaleX(frame.scaleX);
            bridge.setScaleY(frame.scaleY);
            bridge.setVisibility(View.VISIBLE);
            bridge.setAlpha(frame.morphAlpha);
        } else {
            bridge.setAlpha(0f);
            bridge.setVisibility(View.INVISIBLE);
        }
    }

    private ControlCenterRevealGeometry.Bounds findAnchor() {
        if (shortcut != null && shortcut.isAttachedToWindow() && shortcut.isShown()
                && shortcut.getWidth() > 0 && shortcut.getHeight() > 0) {
            return screenBounds(shortcut, true);
        }
        // Dedicated remote shortcuts still work when the home capsule is disabled.
        float density = host.getResources().getDisplayMetrics().density;
        float width = Math.min(panelBounds.width,70f*density);
        float height = Math.min(panelBounds.height,50f*density);
        return new ControlCenterRevealGeometry.Bounds(panelBounds.left + panelBounds.width - width,
                Math.max(0f, panelBounds.top-height-8f*density),width,height);
    }

    private static ControlCenterRevealGeometry.Bounds screenBounds(View view, boolean scaled) {
        int[] screen = new int[2];
        view.getLocationOnScreen(screen);
        Rect visible = new Rect();
        boolean visibleRect = scaled && view.getGlobalVisibleRect(visible) && !visible.isEmpty();
        float width = visibleRect ? visible.width() : view.getWidth();
        float height = visibleRect ? visible.height() : view.getHeight();
        return new ControlCenterRevealGeometry.Bounds(screen[0],screen[1],width,height);
    }
}
