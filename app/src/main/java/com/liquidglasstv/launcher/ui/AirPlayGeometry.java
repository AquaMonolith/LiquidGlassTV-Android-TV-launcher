package com.liquidglasstv.launcher.ui;

/** Phase-dependent movement shared by the transparent AirPlay triangle and its exclusion mask. */
final class AirPlayGeometry {
    static final float CENTER = 12f;
    static final float TOP = 15.5f, BOTTOM = 21f, HALF = 5f;
    static final float MASK_TOP = 13.4f, MASK_BOTTOM = 21.8f, MASK_HALF = 6.3f;

    static float triangleHalfWidth(float localY) {
        return HALF * (localY - TOP) / (BOTTOM - TOP);
    }

    static float maskHalfWidth(float localY) {
        return MASK_HALF * (localY - MASK_TOP) / (MASK_BOTTOM - MASK_TOP);
    }

    static float rise(float phase) {
        if (phase < 0f) return 0f;
        return (float)(2.5 * Math.sin(Math.PI * phase) * (1.0 + .18 * Math.sin(4 * Math.PI * phase)));
    }

    private AirPlayGeometry() {}
}
