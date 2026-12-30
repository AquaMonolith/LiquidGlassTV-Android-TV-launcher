package com.liquidglasstv.launcher.perf;

/** Limits expensive updates while allowing vsync callbacks to keep their normal cadence. */
public final class FramePacer {
    private static final long TOLERANCE_NS = 1_000_000L;
    private long lastFrame = Long.MIN_VALUE;

    public boolean shouldDraw(long frameNanos, int maxFps) {
        long interval = 1_000_000_000L / Math.max(1, maxFps);
        if (lastFrame != Long.MIN_VALUE && frameNanos >= lastFrame
                && frameNanos - lastFrame < interval - TOLERANCE_NS) return false;
        lastFrame = frameNanos;
        return true;
    }

    public void reset() {
        lastFrame = Long.MIN_VALUE;
    }
}
