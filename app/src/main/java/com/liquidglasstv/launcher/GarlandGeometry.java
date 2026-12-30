package com.liquidglasstv.launcher;

/** Timing and color groups for the independent, tinted glass LED states. */
final class GarlandGeometry {
    static final float HEIGHT_DP = 88f;
    static final int COLOR_COUNT = 5;
    static final float PERIOD_SECONDS = 4.0f;
    static final float TOP_LED_HEIGHT = .17f, TREE_LED_HEIGHT = .036f;
    static final float REFLECTION_RADIUS = .82f;
    // The light bloom is roughly the bulb's width, not an oversized halo.
    static final float BLOOM_RADIUS = .47f;
    static final float STAR_HEIGHT = .105f;
    static final float STAR_OVERLAP = .013f;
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
    static float intensity(float elapsedSeconds, float phase) {
        float wave = .5f + .5f * (float) Math.cos(elapsedSeconds * TAU / PERIOD_SECONDS - phase);
        return .18f + .82f * wave;
    }

    /** Red glass remains visible at its dimmest; pulse is continuous, never a strobe. */
    static float starIntensity(float elapsedSeconds) {
        float wave = .5f + .5f * (float) Math.cos(elapsedSeconds * TAU / STAR_PERIOD_SECONDS);
        return .25f + .75f * wave;
    }
}
