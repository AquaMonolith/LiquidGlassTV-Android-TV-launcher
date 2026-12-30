package com.liquidglasstv.launcher;

/** Lightweight deterministic layout and subtly varying intensity for the festive trim. */
final class GarlandGeometry {
    static final float HEIGHT_DP = 68f;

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
        return branchY(u) + 10f + Math.max(-3f, Math.min(3f, variation));
    }

    /** The warm bulbs never blink out or dramatically pulse. */
    static float intensity(float elapsedSeconds, float phase) {
        return .86f + .12f * (float) Math.sin(elapsedSeconds * 1.18f + phase)
                + .02f * (float) Math.sin(elapsedSeconds * 2.31f + phase * .7f);
    }
}
