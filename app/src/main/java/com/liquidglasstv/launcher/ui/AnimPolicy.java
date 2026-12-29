package com.liquidglasstv.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.provider.Settings;

/**
 * Review U-7: respect system animation scales ("Remove animations" / accessibility).
 * Custom View-driven loops consult this policy before scheduling any frame work.
 */
public final class AnimPolicy {

    private AnimPolicy() {
    }

    public static boolean enabled(Context ctx) {
        if (!ValueAnimator.areAnimatorsEnabled()) return false;
        if (globalFloat(ctx, Settings.Global.ANIMATOR_DURATION_SCALE) <= 0f) return false;
        return globalFloat(ctx, Settings.Global.TRANSITION_ANIMATION_SCALE) > 0f;
    }

    public static long duration(Context ctx, long baseMs) {
        if (!enabled(ctx)) return 0L;
        float scale = globalFloat(ctx, Settings.Global.ANIMATOR_DURATION_SCALE);
        return Math.max(1L, (long) (baseMs * scale));
    }

    /** Scaled delay for postDelayed animation loops; Long.MAX_VALUE means "stop looping". */
    public static long loopDelay(Context ctx, long baseMs) {
        if (!enabled(ctx)) return Long.MAX_VALUE;
        return duration(ctx, baseMs);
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
