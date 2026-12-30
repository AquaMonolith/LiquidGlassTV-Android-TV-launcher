package com.liquidglasstv.launcher.ui;

/** Screen-coordinate math for the two-way capsule-to-panel transition. */
final class ControlCenterRevealGeometry {
    static final class Bounds {
        final float left, top, width, height;

        Bounds(float left, float top, float width, float height) {
            this.left = left;
            this.top = top;
            this.width = Math.max(1f, width);
            this.height = Math.max(1f, height);
        }

        float centerX() { return left + width / 2f; }
        float centerY() { return top + height / 2f; }
    }

    static final class Frame {
        final float x, y, scaleX, scaleY, alpha, morphAlpha;
        final Bounds bounds;
        Frame(float x, float y, float scaleX, float scaleY, float alpha, float morphAlpha, Bounds bounds) {
            this.x = x; this.y = y; this.scaleX = scaleX; this.scaleY = scaleY;
            this.alpha = alpha; this.morphAlpha = morphAlpha; this.bounds = bounds;
        }
    }

    static Frame frame(Bounds anchor, Bounds panel, float openness) {
        float p = Math.max(0f, Math.min(1f, openness));
        float sx = lerp(anchor.width / panel.width, 1f, p);
        float sy = lerp(anchor.height / panel.height, 1f, p);
        float x = (anchor.centerX() - panel.centerX()) * (1f - p);
        float y = (anchor.centerY() - panel.centerY()) * (1f - p);
        Bounds rect = new Bounds(lerp(anchor.left, panel.left, p),
                lerp(anchor.top, panel.top, p), panel.width * sx, panel.height * sy);
        // Tiles become visible as the originating capsule stretches. The glass bridge disappears
        // before the full panel, preserving the individual tile backgrounds after the transition.
        float alpha = Math.min(1f, p / .43f);
        float morphAlpha = (float) Math.sin(Math.PI * Math.max(0f, Math.min(1f, p / .58f))) * .62f;
        return new Frame(x, y, sx, sy, alpha, morphAlpha, rect);
    }

    private static float lerp(float a, float b, float t) { return a + (b-a)*t; }
    private ControlCenterRevealGeometry() {}
}
