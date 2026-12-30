package com.liquidglasstv.launcher.ui;

/** A time-based DVD-style bounce constrained to the display's safe area. */
public final class AmbientPosition {
    private AmbientPosition() {}

    public static float[] offsets(int width, int height, int blockWidth, int blockHeight,
                                  int margin, long elapsedMs, float speedX, float speedY) {
        if (width <= 0 || height <= 0 || blockWidth <= 0 || blockHeight <= 0) {
            return new float[]{0f, 0f};
        }
        int safeMargin = Math.max(0, margin);
        float maxX = Math.max(0f, (width - blockWidth) / 2f - safeMargin);
        float maxY = Math.max(0f, (height - blockHeight) / 2f - safeMargin);
        return new float[]{bounce(maxX, elapsedMs, speedX, 0f),
                bounce(maxY, elapsedMs, speedY, .37f)};
    }

    private static float bounce(float limit, long elapsedMs, float speed, float phase) {
        if (limit <= 0f || speed <= 0f) return 0f;
        double span = 2d * limit;
        double cycle = 2d * span;
        double distance = (elapsedMs / 1000d * speed + span * phase) % cycle;
        if (distance < 0d) distance += cycle;
        return (float) (-limit + Math.min(distance, cycle - distance));
    }
}
