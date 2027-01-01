package com.liquidglasstv.launcher;

/** Timing and color groups for the independent, tinted glass LED states. */
final class GarlandGeometry {
    static final float HEIGHT_DP = 88f;
    static final int COLOR_COUNT = 5;
    static final float PERIOD_SECONDS = 4.0f;
    static final float TOP_LED_HEIGHT = .17f, TREE_LED_HEIGHT = .036f;
    static final float REFLECTION_RADIUS = .82f;
    static final float TREE_REFLECTION_RADIUS = 1.08f;
    // Local optical bloom; the wider reflection is masked to the photographic needles.
    static final float BLOOM_RADIUS = .47f;
    static final float TREE_BLOOM_RADIUS = .59f;
    static final float TREE_MIN_LED_INTENSITY = .30f;
    static final float STAR_HEIGHT = .105f;
    // Keep the exact existing tree dimensions and seat the star socket lower on the tip.
    static final float STAR_HEADROOM = .092f;
    static final float STAR_OVERLAP = .038f;
    static final float STAR_PERIOD_SECONDS = 3.6f;
    private static final float TAU = (float) (Math.PI * 2);
    private static final int[] LED_COLORS = {
            0xFFFF2B33, 0xFF1FF683, 0xFF4D97FF, 0xFFFFB023, 0xFF1EDEEC
    };
    private GarlandGeometry() {}

    static int colorIndex(int lamp) {
        return Math.floorMod(lamp, COLOR_COUNT);
    }

    static int color(int index) {
        return LED_COLORS[index];
    }

    static float phase(int index, float offset) {
        return colorIndex(index) * TAU / COLOR_COUNT + offset;
    }

    /** Controlled smooth group chase; a tiny tinted glass reflection remains when dim. */
    static float intensity(float elapsedSeconds, float phase, boolean tree) {
        float wave = .5f + .5f * (float) Math.cos(elapsedSeconds * TAU / PERIOD_SECONDS - phase);
        return tree ? TREE_MIN_LED_INTENSITY + (1f - TREE_MIN_LED_INTENSITY) * wave
                : .18f + .82f * wave;
    }

    /** Light follows actual needle texture. Transparent wallpaper receives no spill. */
    static int reflectionOpacity(int alpha, float luminance, float radiusSquared, boolean tree) {
        float edge = Math.max(0f, 1f - radiusSquared);
        if (!tree) return Math.round(142f * (alpha / 255f) * edge * edge
                * (.22f + .78f * Math.min(1f, luminance * 1.8f)));
        float needle = .35f + .65f * Math.min(1f, luminance * 2.2f);
        return Math.round(212f * (alpha / 255f) * edge * edge * needle);
    }

    /** Red glass remains visible at its dimmest; pulse is continuous, never a strobe. */
    static float starIntensity(float elapsedSeconds) {
        float wave = .5f + .5f * (float) Math.cos(elapsedSeconds * TAU / STAR_PERIOD_SECONDS);
        return .25f + .75f * wave;
    }
}
