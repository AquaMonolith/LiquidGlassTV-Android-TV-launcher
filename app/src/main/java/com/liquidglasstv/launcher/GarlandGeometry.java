package com.liquidglasstv.launcher;

/** Deterministic trim layout and a smooth, visibly animated LED chase. */
final class GarlandGeometry {
    static final float HEIGHT_DP = 68f;
    static final float HALO_DP = 16f;
    static final int COLOR_COUNT = 5;
    static final float PERIOD_SECONDS = 4.8f;
    private static final float TAU = (float) (Math.PI * 2);
    // Warm red, emerald, icy blue, amber, turquoise. Physical bulbs retain their tint.
    private static final int[] LED_COLORS = {
            0xFFFF363B, 0xFF31F77A, 0xFF5296FF, 0xFFFFB72E, 0xFF22E7F5
    };

    private GarlandGeometry() {}

    static int lampCount(float widthDp) {
        return Math.max(1, Math.min(42, Math.round(widthDp / 48f)));
    }

    /** Irregular low-frequency outline instead of an identical scalloped cord. */
    static float branchY(float u) {
        return 12f + 3.8f * (float) Math.sin(u * 18f + .4f)
                + 2.2f * (float) Math.sin(u * 39f + 1.2f);
    }

    static float lampY(float u, float variation) {
        return branchY(u) + 15f + Math.max(-4f, Math.min(4f, variation));
    }

    static int colorIndex(int lamp) {
        return Math.floorMod(lamp, COLOR_COUNT);
    }

    static int color(int index) {
        return LED_COLORS[index];
    }

    /** Lamps of each tint form a group; neighbouring groups crossfade like a real string. */
    static float phase(int index, float offset) {
        return colorIndex(index) * TAU / COLOR_COUNT + offset;
    }

    /**
     * A 4.8-second cycle has a clearly visible dark/bright contrast, but no abrupt
     * blinking. Smooth ramps preserve the glow in each group and avoid strobe flashes.
     */
    static float intensity(float elapsedSeconds, float phase) {
        float wave = .5f + .5f * (float) Math.cos(elapsedSeconds * TAU / PERIOD_SECONDS - phase);
        return .12f + .88f * wave * wave;
    }

    /** All lamp components, not just the halo, change from tinted glass to light. */
    static int mix(int from, int to, float f) {
        float amount = Math.max(0f, Math.min(1f, f));
        int r = Math.round(((from >>> 16) & 255) * (1f - amount) + ((to >>> 16) & 255) * amount);
        int g = Math.round(((from >>> 8) & 255) * (1f - amount) + ((to >>> 8) & 255) * amount);
        int b = Math.round((from & 255) * (1f - amount) + (to & 255) * amount);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
