package com.liquidglasstv.launcher.ui;

/**
 * Independent geometry for the launcher's actual, measured display. Presets provide
 * initial anchors; every manual position may travel independently between physical edges.
 */
public final class HomeComposition {
    private HomeComposition() {}

    public enum Element { CLOCK, WEATHER, DOCK }

    public static final class Box {
        public final int x, y, width, height;
        public final float scale;

        public Box(int x, int y, int width, int height, float scale) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.scale = scale;
        }

        public int right() { return x + (int) Math.ceil(width * scale); }
        public int bottom() { return y + (int) Math.ceil(height * scale); }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Percentage anchors apply to the item's own travel, not to other items' reserved space. */
    public static int defaultPosition(String layout, Element element, boolean horizontal) {
        // Dock vertical controls use the bottom baseline as their midpoint.
        if (element == Element.DOCK && !horizontal) return 50;
        int[] positions;
        switch (layout) {
            case "classic": positions = new int[]{8, 24, 93, 35, 50, 93}; break;
            case "compact": positions = new int[]{5, 6, 95, 10, 50, 97}; break;
            case "focus": positions = new int[]{50, 34, 96, 65, 50, 99}; break;
            case "control_center": positions = new int[]{12, 14, 8, 63, 45, 98}; break;
            case "islands": positions = new int[]{25, 16, 86, 44, 66, 94}; break;
            case "cinematic":
            default: positions = new int[]{50, 12, 5, 63, 50, 94}; break;
        }
        return positions[element.ordinal() * 2 + (horizontal ? 0 : 1)];
    }

    public static int defaultClockSizeSp(String layout) {
        switch (layout) {
            case "compact": return 64;
            case "focus": return 128;
            case "control_center": return 84;
            case "islands": return 90;
            case "classic": return 96;
            case "cinematic":
            default: return 108;
        }
    }

    public static int defaultDockSizeDp(String layout) {
        switch (layout) {
            case "compact": return 54;
            case "focus": return 56;
            case "control_center": return 60;
            case "islands": return 64;
            case "cinematic":
            case "classic":
            default: return 66;
        }
    }

    public static float dockWidthFraction(String layout) {
        switch (layout) {
            case "compact": return .65f;
            case "focus": return .72f;
            case "islands": return .76f;
            case "control_center": return .84f;
            case "cinematic": return .90f;
            case "classic":
            default: return .94f;
        }
    }

    public static int travel(int displaySpan, int renderedSpan) {
        return Math.max(0, displaySpan - Math.max(0, renderedSpan));
    }

    public static int pixelAtPercent(int travel, int percent) {
        return Math.round(Math.max(0, travel) * clamp(percent, 0, 100) / 100f);
    }

    public static int percentAtPixel(int travel, int pixel) {
        if (travel <= 0) return 0;
        return clamp(Math.round(clamp(pixel, 0, travel) * 100f / travel), 0, 100);
    }

    public static float scaleToFit(int width, int height, int naturalW, int naturalH, float preferredScale) {
        if (width <= 0 || height <= 0 || naturalW <= 0 || naturalH <= 0 || preferredScale <= 0f) {
            return 0f;
        }
        float scale = Math.min(preferredScale, Math.min(width / (float) naturalW, height / (float) naturalH));
        while (Math.ceil(naturalW * scale) > width || Math.ceil(naturalH * scale) > height) {
            scale = Math.nextDown(scale);
        }
        return scale;
    }

    public static Box place(int displayW, int displayH, int naturalW, int naturalH,
                            float preferredScale, int xPercent, int yPercent) {
        float scale = scaleToFit(displayW, displayH, naturalW, naturalH, preferredScale);
        if (scale <= 0f) return new Box(0, 0, 0, 0, 0f);
        int actualW = (int) Math.ceil(naturalW * scale);
        int actualH = (int) Math.ceil(naturalH * scale);
        return new Box(pixelAtPercent(travel(displayW, actualW), xPercent),
                pixelAtPercent(travel(displayH, actualH), yPercent), naturalW, naturalH, scale);
    }

    /** Protect a preset clock's greeting from the transient header, never
     * constrain a manually positioned clock or persist an adjusted position. */
    public static Box keepDefaultClockBelowHeader(Box clock, Box header, int displayH, int gap,
                                                   boolean atPreset) {
        if (!atPreset || header == null || clock.scale <= 0f || header.scale <= 0f
                || clock.x >= header.right() || clock.right() <= header.x
                || clock.bottom() <= header.y || clock.y >= header.bottom() + gap) return clock;
        int target = header.bottom() + Math.max(0, gap);
        if (target + clock.bottom() - clock.y > displayH) return clock;
        return new Box(clock.x, target, clock.width, clock.height, clock.scale);
    }

    public static Box fit(int x, int y, int w, int h, int naturalW, int naturalH,
                          float preferredScale, float alignX, float alignY, int dx, int dy) {
        float scale = scaleToFit(w, h, naturalW, naturalH, preferredScale);
        if (scale <= 0f) return new Box(x, y, 0, 0, 0f);
        int actualW = (int) Math.ceil(naturalW * scale);
        int actualH = (int) Math.ceil(naturalH * scale);
        int left = clamp(Math.round((w - actualW) * alignX) + dx, 0, w - actualW);
        int top = clamp(Math.round((h - actualH) * alignY) + dy, 0, h - actualH);
        return new Box(x + left, y + top, naturalW, naturalH, scale);
    }
}
