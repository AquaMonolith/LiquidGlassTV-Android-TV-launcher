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

    /**
     * The chosen size is still a stable preference level, not a per-device pixel value.
     * Remap the levels onto the measured width; normal docks show every favorite and
     * the All Apps tile in full, even if a preset would previously clip them.
     */
    public static final class Metrics {
        public final int icon, gap, horizontalPadding, verticalPadding, itemCount, viewport, visibleSlots;
        public final boolean scrolling;
        private Metrics(int icon, int gap, int horizontalPadding, int verticalPadding,
                        int itemCount, int viewport, int visibleSlots) {
            this.icon = icon;
            this.gap = gap;
            this.horizontalPadding = horizontalPadding;
            this.verticalPadding = verticalPadding;
            this.itemCount = itemCount;
            this.viewport = viewport;
            this.visibleSlots = visibleSlots;
            this.scrolling = visibleSlots < itemCount;
        }
        public int height() { return icon + 2 * verticalPadding; }
        public int stride() { return icon + gap; }
        public int contentWidth() { return icon * itemCount + (itemCount - 1) * gap + 2 * horizontalPadding; }
        public int scrollForFocus(int index) {
            if (!scrolling) return 0;
            int first = clamp(index - visibleSlots / 2, 0, itemCount - visibleSlots);
            return first * stride();
        }
        public boolean sameLayout(Metrics other) {
            return other != null && icon == other.icon && gap == other.gap
                    && horizontalPadding == other.horizontalPadding
                    && verticalPadding == other.verticalPadding && itemCount == other.itemCount
                    && viewport == other.viewport && visibleSlots == other.visibleSlots;
        }
    }

    private static int focusMargin(int icon, float density) {
        // Focus magnification (1.06 with a little spring overshoot) and the existing
        // neighbor wave (+/−3dp and 1.025x) must fit inside the viewport's half-gap.
        return Math.max((int) Math.ceil(icon * .04f),
                (int) Math.ceil(3f * density + icon * .015f)) + 1;
    }

    private static int responsiveGap(int icon, float density, boolean compact) {
        int preferred = Math.round(icon * (compact ? .12f : .17f));
        int gap = Math.max(preferred, 2 * focusMargin(icon, density));
        // Even gaps are significant: a scrolling viewport has gap/2 on both edges.
        return (gap + 1) & ~1;
    }

    private static int responsivePadding(int icon, float density) {
        return Math.max(Math.round(10f * density), Math.round(icon * 14f / 66f));
    }

    private static long fullWidth(int icon, int count, float density, boolean compact) {
        return (long) icon * count + (long) responsiveGap(icon, density, compact) * (count - 1)
                + 2L * responsivePadding(icon, density);
    }

    public static Metrics responsive(int measuredWidth, int count, int nominalMin, int nominalMax,
                                     int selectedLevel, int levelCount, float density, boolean compact) {
        int width = Math.max(1, measuredWidth);
        count = Math.max(1, count);
        density = Math.max(.1f, density);
        nominalMax = Math.max(1, nominalMax);
        nominalMin = clamp(nominalMin, 1, nominalMax);
        // Actual shelf width, rather than a legacy preset fraction, is available to
        // fit the saved apps. The preset still controls icon spacing and nominal size.
        int fit = 0;
        for (int candidate = Math.min(nominalMax, width); candidate > 0; candidate--) {
            if (fullWidth(candidate, count, density, compact) <= width) {
                fit = candidate;
                break;
            }
        }
        int readable = Math.min(nominalMax, Math.max(1, Math.round(40f * density)));
        int max;
        int min;
        // A shelf that only fits at its minimum would collapse all presets into
        // one. Keep a little visible spread, allowing whole-cell scrolling only
        // on the larger choices in that exceptionally tight case.
        int minimumSpread = Math.min(Math.max(0, nominalMax - readable),
                Math.max(0, Math.round(6f * density)));
        if (fit >= readable + minimumSpread) {
            max = fit;
            // Keep the five presets distinct by scaling the lower end too when the
            // shelf is crowded; don't simply clamp all large options to the same size.
            min = Math.min(max, Math.max(Math.min(readable, nominalMin),
                    Math.min(nominalMin, Math.round(max * .72f))));
        } else {
            // Further shrinking would make TV icons hard to recognize. Keep readable
            // sizes (capped to a modest range) and page through whole cells instead.
            max = Math.min(nominalMax, Math.max(readable, Math.round(64f * density)));
            while (max > 1 && max + responsiveGap(max, density, compact) > width) max--;
            min = Math.min(max, readable);
        }
        int level = clamp(selectedLevel, 0, Math.max(0, levelCount - 1));
        int icon = levelCount <= 1 ? max : min + Math.round((max - min) * level / (float) (levelCount - 1));
        int gap = responsiveGap(icon, density, compact);
        int verticalPadding = responsivePadding(icon, density);
        int horizontalPadding = verticalPadding;
        if (fullWidth(icon, count, density, compact) <= width) {
            return new Metrics(icon, gap, horizontalPadding, verticalPadding, count,
                    (int) fullWidth(icon, count, density, compact), count);
        }

        // All parked scroll offsets are multiples of a whole stride. Half a gap at
        // either edge leaves no part of the preceding/following tile in the viewport.
        if (icon + gap > width) gap = Math.max(0, width - icon) & ~1;
        horizontalPadding = gap / 2;
        int stride = Math.max(1, icon + gap);
        int slots = clamp(width / stride, 1, count);
        return new Metrics(icon, gap, horizontalPadding, verticalPadding, count,
                Math.min(width, slots * stride), slots);
    }

    /** A single focus acquisition may start the reflection in every graphics mode. */
    public static boolean startFocusReflection(boolean focused, boolean animationAllowed,
                                               boolean rebuilding, boolean preview, boolean windowFocused,
                                               boolean actualDock) {
        return focused && animationAllowed && !rebuilding && !preview && windowFocused && actualDock;
    }

    /** Translation on each axis for a 45-degree band. Both endpoints are fully
     * transparent because the band starts/ends outside the projected icon bounds. */
    public static float diagonalReflectionOffset(float width, float height, float halfBand, float progress) {
        final float diagonal = .70710678f;
        float extent = (Math.max(0f, width) + Math.max(0f, height)) * .5f * diagonal
                + Math.max(0f, halfBand);
        float p = Math.max(0f, Math.min(1f, progress));
        return (-extent + 2f * extent * p) * diagonal;
    }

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

    /** Preserve a safe edge while still leaving at least one pixel on tiny displays. */
    public static int labelInset(int displaySpan, int requestedInset) {
        return clamp(requestedInset, 0, Math.max(0, (displaySpan - 1) / 2));
    }

    /** Fractional center avoids half-pixel overflow for a label as wide as the safe area. */
    public static float labelCenter(int displayW, int desiredCenter, float textWidth, int inset) {
        if (displayW <= 0) return 0f;
        int margin = labelInset(displayW, inset);
        float half = Math.max(0f, Math.min(displayW - 2f * margin, textWidth)) * .5f;
        return Math.max(margin + half, Math.min(displayW - margin - half, desiredCenter));
    }

    /** Normal names keep their original font size. An exceptionally long name
     * only scales down if necessary to display the whole name on-screen. */
    public static float labelScale(float textWidth, float textHeight, int displayW, int displayH, int inset) {
        if (displayW <= 0 || displayH <= 0 || textWidth <= 0f || textHeight <= 0f) return 1f;
        int availableW = displayW - 2 * labelInset(displayW, inset);
        int availableH = displayH - 2 * labelInset(displayH, inset);
        return Math.min(1f, Math.min(availableW / textWidth, availableH / textHeight));
    }

    public static final class LabelPlacement {
        public final int top, height;
        public final boolean below;
        private LabelPlacement(int top, int height, boolean below) {
            this.top = top;
            this.height = height;
            this.below = below;
        }
        public int bottom() { return top + height; }
    }

    /**
     * Prefer the underside of the actual occupied dock/icon rectangle, provided the
     * full label and gap fit within the safe edge. If neither side fits, choose the
     * roomier side and clamp; overlapping the dock is better than clipping the name.
     */
    public static LabelPlacement labelVertical(int displayH, int occupiedTop, int occupiedBottom,
                                               int textHeight, int gap, int inset) {
        int screen = Math.max(0, displayH);
        int margin = labelInset(screen, inset);
        int h = clamp(textHeight, 0, Math.max(0, screen - 2 * margin));
        int upper = clamp(Math.min(occupiedTop, occupiedBottom), 0, screen);
        int lower = clamp(Math.max(occupiedTop, occupiedBottom), 0, screen);
        int spacing = Math.max(0, gap);
        int belowTop = lower + spacing;
        int aboveBottom = upper - spacing;
        int belowRoom = Math.max(0, screen - margin - belowTop);
        int aboveRoom = Math.max(0, aboveBottom - margin);
        boolean below = belowRoom >= h || (aboveRoom < h && belowRoom >= aboveRoom);
        int desiredTop = below ? belowTop : aboveBottom - h;
        return new LabelPlacement(clamp(desiredTop, margin, screen - margin - h), h, below);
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
