package com.liquidglasstv.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.provider.Settings;
import android.os.SystemClock;

/**
 * Review U-7: respect system animation scales ("Remove animations" / accessibility).
 * Custom View-driven loops consult this policy before scheduling any frame work.
 */
public final class AnimPolicy {

    private static final long CACHE_MS = 750L;
    private static long refreshedAt = -CACHE_MS;
    private static float animatorScale = 1f;
    private static float transitionScale = 1f;

    private AnimPolicy() {
    }

    private static void refresh(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (now - refreshedAt < CACHE_MS) return;
        refreshedAt = now;
        animatorScale = globalFloat(ctx, Settings.Global.ANIMATOR_DURATION_SCALE);
        transitionScale = globalFloat(ctx, Settings.Global.TRANSITION_ANIMATION_SCALE);
    }

    public static synchronized boolean enabled(Context ctx) {
        refresh(ctx);
        return ValueAnimator.areAnimatorsEnabled() && animatorScale > 0f && transitionScale > 0f;
    }

    /** Persistent scene effects are not screen transitions. A TV may independently disable
     * only its transition scale; that must not suppress weather or the festive trim.
     * Still honor the actual animator duration/reduced-motion policy. */
    public static synchronized boolean ambientEnabled(Context ctx) {
        refresh(ctx);
        return ValueAnimator.areAnimatorsEnabled() && animatorScale > 0f;
    }

    public static synchronized long ambientLoopDelay(Context ctx, long baseMs) {
        if (!ambientEnabled(ctx)) return Long.MAX_VALUE;
        return Math.max(1L, (long) (baseMs * animatorScale));
    }

    /** ViewPropertyAnimator already applies the system animator scale. */
    public static synchronized long duration(Context ctx, long baseMs) {
        return enabled(ctx) ? Math.max(1L, baseMs) : 0L;
    }

    /** Scale manual callback delays; platform animators already scale their duration. */
    public static synchronized long loopDelay(Context ctx, long baseMs) {
        if (!enabled(ctx)) return Long.MAX_VALUE;
        return Math.max(1L, (long) (baseMs * animatorScale));
    }

    private static float globalFloat(Context ctx, String key) {
        if (ctx == null) return 1f;
        try {
            return Settings.Global.getFloat(ctx.getContentResolver(), key, 1f);
        } catch (SecurityException e) {
            return 1f;
        }
    }
}
