package com.liquidglasstv.updatecore;

/** Shared, allocation-free mesh for the supplied glass-leaf brand artwork.
 * The bend travels along the lower-left to upper-right axis of the mark.
 * Each vertex moves independently: unlike a rigid scale/rotation or highlight,
 * this changes the actual silhouette and apparent curvature. */
public final class LeafWave {
    public static final int COLUMNS = 16, ROWS = 16;
    public static final int FLOAT_COUNT = (COLUMNS + 1) * (ROWS + 1) * 2;
    public static final float FIT = .74f;
    private static final double TAU = 2.0 * Math.PI;

    private LeafWave() {}

    public static void fill(float[] out, float left, float top, float width, float height, float phase) {
        double t = TAU * phase;
        float driftX = .018f * (float) Math.sin(t);
        float driftY = .026f * (float) Math.cos(t);
        int i = 0;
        for (int row = 0; row <= ROWS; row++) {
            float y = row / (float) ROWS;
            for (int col = 0; col <= COLUMNS; col++) {
                float x = col / (float) COLUMNS;
                // u follows the actual diagonal length of the leaf; v follows its cross-section.
                float u = (x + 1f - y) * .5f;
                float v = (x + y - 1f) * .5f;
                double wave = TAU * u - t;
                float envelope = .65f + .35f * (float) Math.sin(Math.PI * u);
                float bend = envelope * (.092f * (float) Math.sin(wave)
                        + .018f * (float) Math.sin(2 * wave + .35d));
                // Small section-dependent twist and foreshortening accompany the main bend.
                float twist = .032f * v * (float) Math.cos(wave + .55d);
                float along = .017f * (float) Math.sin(2 * wave + .9d);
                out[i++] = left + width * (x + bend + twist + along + driftX);
                out[i++] = top + height * (y + bend + twist - along + driftY);
            }
        }
    }
}
