package com.liquidglasstv.launcher.ui;

/** Geometry shared by the real dock, layout previews and one-time legacy migration. */
public final class DockGeometry {
    private DockGeometry() {}

    private static int clamp(int value, int lo, int hi) {
        return Math.max(lo, Math.min(hi, value));
    }

    /** The sole visible app name is above the dock, so reserve that top clearance
     * even when names are disabled. The dock doesn't jump when labels toggle. */
    private static int top(int travel, int clearance) {
        return clamp(clearance, 0, travel);
    }

    private static int baseline(int travel, int clearance, int bottomMargin) {
        int upper = top(travel, clearance);
        // Keep room for both halves of the control on small displays.
        return travel - clamp(bottomMargin, 0, (travel - upper) / 2);
    }

    /** 50% is the normal bottom-aligned dock, 0% up, 100% flush bottom. */
    public static int yAtPercent(int travel, int percent, int clearance, int bottomMargin) {
        travel = Math.max(0, travel);
        int p = clamp(percent, 0, 100);
        int upper = top(travel, clearance);
        int middle = baseline(travel, clearance, bottomMargin);
        return p <= 50 ? upper + Math.round((middle - upper) * p / 50f)
                : middle + Math.round((travel - middle) * (p - 50) / 50f);
    }

    /** Inverse mapping selects the nearest position, used once for old absolute percentages. */
    public static int percentAtY(int travel, int pixel, int clearance, int bottomMargin) {
        travel = Math.max(0, travel);
        int upper = top(travel, clearance);
        int middle = baseline(travel, clearance, bottomMargin);
        int y = clamp(pixel, upper, travel);
        if (upper == travel || y == middle) return 50;
        if (y < middle) return clamp(Math.round(50f * (y - upper) / (middle - upper)), 0, 50);
        return clamp(50 + Math.round(50f * (y - middle) / (travel - middle)), 50, 100);
    }

    public static int migratePercent(int oldTravel, int oldPercent, int newTravel,
                                     int clearance, int bottomMargin) {
        return percentAtY(newTravel, HomeComposition.pixelAtPercent(oldTravel, oldPercent),
                clearance, bottomMargin);
    }

    public static HomeComposition.Box place(int displayW, int displayH, int dockW, int dockH,
                                           int xPercent, int yPercent, int clearance, int bottomMargin) {
        int w = clamp(dockW, 0, Math.max(0, displayW));
        int h = clamp(dockH, 0, Math.max(0, displayH));
        return new HomeComposition.Box(HomeComposition.pixelAtPercent(HomeComposition.travel(displayW, w), xPercent),
                yAtPercent(HomeComposition.travel(displayH, h), yPercent, clearance, bottomMargin),
                w, h, w > 0 && h > 0 ? 1f : 0f);
    }

    /** Width is a scroll viewport, not a limit on the number of favorites. */
    public static int viewportWidth(int displayW, int contentW, int singleTileW, float widthFraction) {
        if (displayW <= 0) return 0;
        int cap = Math.max(singleTileW, Math.round(displayW * widthFraction));
        return clamp(Math.min(Math.max(1, contentW), cap), 1, displayW);
    }

    public static int cellExtent(int iconPx) { return Math.max(1, iconPx); }

    public static boolean showFocusedLabel(boolean enabled, boolean activityResumed,
                                           boolean homeWindowFocused, boolean dockChildFocused,
                                           boolean modalOpen, boolean ambientVisible) {
        return enabled && activityResumed && homeWindowFocused && dockChildFocused
                && !modalOpen && !ambientVisible;
    }

    /** Focused label is centered on its icon, but kept horizontally inside the display. */
    public static int labelCenterX(int displayW, int desiredCenter, int labelWidth, int inset) {
        if (displayW <= 0) return 0;
        int margin = clamp(inset, 0, displayW / 2);
        int width = clamp(labelWidth, 0, Math.max(0, displayW - 2 * margin));
        int leftHalf = (width + 1) / 2;
        int minimum = margin + leftHalf;
        int maximum = displayW - margin - (width - leftHalf);
        return clamp(desiredCenter, minimum, maximum);
    }

    /** Last release's preset anchors, for migrating older constructor pixel offsets. */
    public static int legacyDefaultPercent(String layout) {
        switch (layout) {
            case "classic": return 93;
            case "compact": return 97;
            case "focus": return 99;
            case "control_center": return 98;
            case "islands":
            case "cinematic":
            default: return 94;
        }
    }
}
