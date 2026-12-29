package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.Interpolator;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Review U-2: single focus-highlight mechanism for all TV cards and dock items.
 * Replaces the separate focus paths (text-color scale, dock icon scale, glow).
 * Honors system animation settings via {@link AnimPolicy}.
 */
public final class FocusScale {

    public interface ScaleSource {
        float focusedScale();
    }

    public interface ExtraListener {
        void onFocus(View card, boolean hasFocus);
    }

    private FocusScale() {
    }

    public static void bind(View card, final View target, final ScaleSource scaleSource,
                            final float liftYDp, final float liftZDp,
                            final long focusMs, final long unfocusMs,
                            final Interpolator focusInterpolator, final Interpolator unfocusInterpolator,
                            final boolean recolorText) {
        bind(card, target, scaleSource, liftYDp, liftZDp, focusMs, unfocusMs,
                focusInterpolator, unfocusInterpolator, recolorText, null);
    }

    public static void bind(View card, final View target, final ScaleSource scaleSource,
                            final float liftYDp, final float liftZDp,
                            final long focusMs, final long unfocusMs,
                            final Interpolator focusInterpolator, final Interpolator unfocusInterpolator,
                            final boolean recolorText, final ExtraListener extra) {
        final float density = card.getResources().getDisplayMetrics().density;
        final List<TextView> texts = new ArrayList<TextView>();
        final List<Integer> colors = new ArrayList<Integer>();
        if (recolorText) collectTextViews(card, texts, colors);
        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                for (int i = 0; i < texts.size(); i++) {
                    texts.get(i).setTextColor(hasFocus ? 0xFF1C1C1E : colors.get(i).intValue());
                }
                float scale = hasFocus ? scaleSource.focusedScale() : 1f;
                float ty = hasFocus ? liftYDp * density : 0f;
                float tz = hasFocus ? liftZDp * density : 0f;
                long duration = hasFocus ? focusMs : unfocusMs;
                Interpolator interpolator = hasFocus ? focusInterpolator : unfocusInterpolator;
                apply(target, scale, ty, tz, duration, interpolator);
                if (extra != null) extra.onFocus(v, hasFocus);
            }
        });
    }

    /** Тактильное «вдавливание» плитки при нажатии OK / Enter на пульте. */
    public static void bindPressFeedback(final View card, final View target, final ScaleSource scaleSource) {
        if (card == null || target == null) return;
        card.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                    if (!AnimPolicy.enabled(v.getContext())) return false;
                    long downMs = AnimPolicy.duration(v.getContext(), 80L);
                    long upMs = AnimPolicy.duration(v.getContext(), 140L);
                    if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                        target.animate().cancel();
                        target.animate().scaleX(0.94f).scaleY(0.94f).setDuration(downMs).start();
                    } else if (event.getAction() == KeyEvent.ACTION_UP) {
                        target.animate().cancel();
                        float restore = v.hasFocus() && scaleSource != null ? scaleSource.focusedScale() : 1f;
                        target.animate().scaleX(restore).scaleY(restore).setDuration(upMs).start();
                    }
                }
                return false;
            }
        });
    }

    /** Applies focus transform; when system animations are off, snaps instantly. */
    public static void apply(View target, float scale, float translationY, float translationZ,
                             long durationMs, Interpolator interpolator) {
        if (target == null) return;
        target.animate().cancel();
        Context ctx = target.getContext();
        boolean animated = AnimPolicy.enabled(ctx);
        long duration = animated ? AnimPolicy.duration(ctx, durationMs) : 0L;
        ViewPropertyAnimator anim = target.animate()
                .scaleX(scale).scaleY(scale)
                .translationY(translationY).translationZ(translationZ)
                .setDuration(duration);
        if (animated && duration > 0L) {
            if (interpolator != null) anim.setInterpolator(interpolator);
            anim.withLayer();
        }
        anim.start();
    }

    private static void collectTextViews(View view, List<TextView> out, List<Integer> colors) {
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            out.add(tv);
            colors.add(Integer.valueOf(tv.getCurrentTextColor()));
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTextViews(group.getChildAt(i), out, colors);
            }
        }
    }
}
