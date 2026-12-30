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

/** Short, cancellable TV-focus animations for the independent Control Center tiles. */
public final class ControlCenterMotion {
    public enum Motion { WIFI, BLUETOOTH, SOUND, MEMORY, CHANNELS, LAUNCHER, UPDATE, GEAR, SLEEP, AIRPLAY }

    private ControlCenterMotion() {}

    public static void bind(View tile, ImageView glyph, Motion motion, Runnable onFocused) {
        if (tile == null) return;
        FocusScale.ScaleSource scale = () -> DeviceProfile.get(tile.getContext()).tier() == DeviceProfile.Tier.LOW
                ? 1.035f : 1.055f;
        FocusScale.bind(tile, tile, scale, 0f, 4f, 180L, 140L,
                new DecelerateInterpolator(), new DecelerateInterpolator(), false,
                (v, focused) -> {
                    if (focused && onFocused != null) onFocused.run();
                    if (glyph != null) animate(glyph, motion, focused);
                });
        FocusScale.bindPressFeedback(tile, tile, scale);
        tile.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                if (glyph != null) animate(glyph, motion, false);
                tile.animate().cancel();
            }
        });
    }

    private static void animate(ImageView glyph, Motion motion, boolean focused) {
        Object current = glyph.getTag();
        if (current instanceof Animator) ((Animator) current).cancel();
        glyph.setTag(null);
        glyph.animate().cancel();
        glyph.setScaleX(1f);
        glyph.setScaleY(1f);
        glyph.setRotation(0f);
        glyph.setTranslationY(0f);
        glyph.setAlpha(1f);
        if (glyph.getDrawable() instanceof Animatable) ((Animatable) glyph.getDrawable()).stop();
        if (motion == Motion.SOUND) glyph.setImageResource(R.drawable.ic_cc_sound);
        if (!focused || !AnimPolicy.enabled(glyph.getContext())) return;

        if (motion == Motion.SOUND) {
            glyph.setImageResource(R.drawable.avd_cc_sound);
            if (glyph.getDrawable() instanceof Animatable) ((Animatable) glyph.getDrawable()).start();
            return;
        }

        float density = glyph.getResources().getDisplayMetrics().density;
        ObjectAnimator animator;
        long duration = 560L;
        switch (motion) {
            case WIFI:
                animator = ObjectAnimator.ofPropertyValuesHolder(glyph,
                        PropertyValuesHolder.ofFloat("scaleX", 1f, 1.18f, 1f),
                        PropertyValuesHolder.ofFloat("scaleY", 1f, 1.18f, 1f),
                        PropertyValuesHolder.ofFloat("alpha", .70f, 1f, 1f));
                break;
            case BLUETOOTH:
                animator = ObjectAnimator.ofFloat(glyph, "rotation", 0f, -12f, 10f, 0f);
                break;
            case MEMORY:
                animator = ObjectAnimator.ofFloat(glyph, "alpha", 1f, .50f, 1f);
                break;
            case CHANNELS:
                animator = ObjectAnimator.ofFloat(glyph, "translationY", 0f, -3f * density, 0f);
                break;
            case LAUNCHER:
                animator = ObjectAnimator.ofPropertyValuesHolder(glyph,
                        PropertyValuesHolder.ofFloat("scaleX", 1f, 1.12f, 1f),
                        PropertyValuesHolder.ofFloat("scaleY", 1f, 1.12f, 1f));
                break;
            case UPDATE:
                animator = ObjectAnimator.ofFloat(glyph, "translationY", 0f, 4f * density, 0f);
                break;
            case GEAR:
                animator = ObjectAnimator.ofFloat(glyph, "rotation", 0f, 180f, 360f);
                duration = 720L;
                break;
            case SLEEP:
                animator = ObjectAnimator.ofFloat(glyph, "rotation", 0f, -10f, 10f, 0f);
                break;
            case AIRPLAY:
            default:
                animator = ObjectAnimator.ofFloat(glyph, "translationY", 0f, -2f * density, 0f);
                break;
        }
        animator.setDuration(AnimPolicy.duration(glyph.getContext(), duration));
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        glyph.setTag(animator);
        animator.start();
    }
}
