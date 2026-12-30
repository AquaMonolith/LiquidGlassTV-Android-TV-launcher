package com.liquidglasstv.launcher.ui;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.graphics.drawable.Animatable;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

import com.liquidglasstv.launcher.R;
import com.liquidglasstv.launcher.perf.DeviceProfile;

/** Continuous, cancellable focus animations for independent Control Center glyphs. */
public final class ControlCenterMotion {
    public enum Motion { CAPSULE, WIFI, BLUETOOTH, SOUND, MEMORY, CHANNELS, LAUNCHER, UPDATE, GEAR, SLEEP, AIRPLAY }

    private ControlCenterMotion() {}

    public static void bind(View tile, ImageView glyph, Motion motion, FocusScale.ExtraListener onFocus) {
        if (tile == null) return;
        final boolean layered = motion == Motion.CAPSULE || motion == Motion.UPDATE || motion == Motion.AIRPLAY
                || motion == Motion.WIFI || motion == Motion.SLEEP || motion == Motion.LAUNCHER
                || motion == Motion.SOUND;
        final ControlCenterGlyph custom = glyph != null && layered ? new ControlCenterGlyph(motion) : null;
        if (custom != null) {
            // Explicitly preserve connection glyph tint; Canvas drawable handles the colored paint.
            glyph.setImageDrawable(custom);
        }
        FocusScale.ScaleSource scale = () -> DeviceProfile.get(tile.getContext()).tier() == DeviceProfile.Tier.LOW
                ? 1.035f : 1.055f;
        Runnable sync = () -> {
            if (glyph != null) animate(glyph, motion, custom,
                    tile.isFocused() && tile.isShown() && tile.hasWindowFocus());
        };
        FocusScale.bind(tile, tile, scale, 0f, 4f, 180L, 140L,
                new DecelerateInterpolator(), new DecelerateInterpolator(), false,
                (v, focused) -> {
                    if (onFocus != null) onFocus.onFocus(v, focused);
                    sync.run();
                });
        FocusScale.bindPressFeedback(tile, tile, scale);
        android.view.ViewTreeObserver.OnWindowFocusChangeListener window = focused -> sync.run();
        tile.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                tile.getViewTreeObserver().addOnWindowFocusChangeListener(window);
                sync.run();
            }
            @Override public void onViewDetachedFromWindow(View v) {
                if (tile.getViewTreeObserver().isAlive()) tile.getViewTreeObserver().removeOnWindowFocusChangeListener(window);
                if (glyph != null) animate(glyph, motion, custom, false);
                tile.animate().cancel();
                if (onFocus != null) onFocus.onFocus(tile, false);
            }
        });
        if (tile.isAttachedToWindow()) tile.getViewTreeObserver().addOnWindowFocusChangeListener(window);
        sync.run();
        if (tile.isFocused() && onFocus != null) onFocus.onFocus(tile, true);
    }

    private static void animate(ImageView glyph, Motion motion, ControlCenterGlyph custom, boolean focused) {
        Object current = glyph.getTag();
        if (current instanceof Animator) ((Animator) current).cancel();
        glyph.setTag(null);
        glyph.animate().cancel();
        glyph.setScaleX(1f);
        glyph.setScaleY(1f);
        glyph.setRotation(0f);
        glyph.setTranslationY(0f);
        glyph.setAlpha(1f);
        if (custom != null) custom.phase(-1f);
        if (!focused || !AnimPolicy.enabled(glyph.getContext())) return;

        android.animation.ValueAnimator animator;
        long duration = 950L;
        if (custom != null) {
            animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
            animator.addUpdateListener(a -> custom.phase((float)a.getAnimatedValue()));
            animator.setInterpolator(new android.view.animation.LinearInterpolator());
        } else {
            float density = glyph.getResources().getDisplayMetrics().density;
            switch (motion) {
                case BLUETOOTH:
                    animator = ObjectAnimator.ofPropertyValuesHolder(glyph,
                            PropertyValuesHolder.ofFloat("scaleX", 1f, .82f, 1.14f, 1f),
                            PropertyValuesHolder.ofFloat("scaleY", 1f, .82f, 1.14f, 1f));
                    break;
                case MEMORY:
                    animator = ObjectAnimator.ofFloat(glyph, "alpha", 1f, .50f, 1f);
                    break;
                case CHANNELS:
                    animator = ObjectAnimator.ofFloat(glyph, "translationY", 0f, -3f*density, 0f);
                    break;
                case GEAR:
                    animator = ObjectAnimator.ofFloat(glyph, "rotation", 0f, 360f);
                    duration = 1800L;
                    break;
                default: return;
            }
            animator.setInterpolator(motion == Motion.GEAR
                    ? new android.view.animation.LinearInterpolator()
                    : new AccelerateDecelerateInterpolator());
        }
        animator.setDuration(AnimPolicy.duration(glyph.getContext(), duration));
        animator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        glyph.setTag(animator);
        animator.start();
    }
}
