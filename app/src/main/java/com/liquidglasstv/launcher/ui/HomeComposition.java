package com.liquidglasstv.launcher.ui;

public final class HomeComposition {
    private HomeComposition() {}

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

    public static Box fit(int x, int y, int w, int h, int naturalW, int naturalH,
                          float preferredScale, float alignX, float alignY, int dx, int dy) {
        if (w <= 0 || h <= 0 || naturalW <= 0 || naturalH <= 0 || preferredScale <= 0f) {
            return new Box(x, y, 0, 0, 0f);
        }
        float scale = Math.min(preferredScale, Math.min(w / (float) naturalW, h / (float) naturalH));
        while (Math.ceil(naturalW * scale) > w || Math.ceil(naturalH * scale) > h) {
            scale = Math.nextDown(scale);
        }
        int actualW = (int) Math.ceil(naturalW * scale);
        int actualH = (int) Math.ceil(naturalH * scale);
        int left = clamp(Math.round((w - actualW) * alignX) + dx, 0, w - actualW);
        int top = clamp(Math.round((h - actualH) * alignY) + dy, 0, h - actualH);
        return new Box(x + left, y + top, naturalW, naturalH, scale);
    }

    /** Gap between the dock and the content follows the dock's actual top edge. */
    public static int contentBottom(int top, int dockTop, int gap) {
        return Math.max(top, dockTop - Math.max(0, gap));
    }

    /** Clamp a custom dock to its usable lane, leaving room for content if the display allows. */
    public static int dockTop(int height, int controlsBottom, int dockHeight,
                              int gap, int preferredContentHeight, int desiredY) {
        int maxY = Math.max(0, height - dockHeight);
        int minY = Math.min(maxY, Math.max(0, controlsBottom + gap + preferredContentHeight));
        return clamp(desiredY, minY, maxY);
    }

    /**
     * Keep each non-custom card anchored to the reference dock geometry, then constrain it to
     * the actual free area. Changing the dock can move/scale a card only when it would no longer fit.
     */
    public static Box[] arrangeAnchored(String layout, int width, int top, int bottom, int edge, int gap,
                                        int clockW, int clockH, int weatherW, int weatherH, float weatherScale,
                                        int clockDx, int clockDy, int weatherDx, int weatherDy,
                                        int rightReserve, int referenceBottom) {
        if (referenceBottom != bottom && referenceBottom > top) {
            Box[] preferred = arrange(layout, width, top, referenceBottom, edge, gap,
                    clockW, clockH, weatherW, weatherH, weatherScale, 0, 0, 0, 0, rightReserve);
            Box[] actual = arrange(layout, width, top, bottom, edge, gap,
                    clockW, clockH, weatherW, weatherH, weatherScale, 0, 0, 0, 0, rightReserve);
            if (preferred[0].width > 0 && actual[0].width > 0) {
                clockDx += (preferred[0].x + preferred[0].right() - actual[0].x - actual[0].right()) / 2;
                clockDy += (preferred[0].y + preferred[0].bottom() - actual[0].y - actual[0].bottom()) / 2;
            }
            if (preferred[1].width > 0 && actual[1].width > 0) {
                weatherDx += (preferred[1].x + preferred[1].right() - actual[1].x - actual[1].right()) / 2;
                weatherDy += (preferred[1].y + preferred[1].bottom() - actual[1].y - actual[1].bottom()) / 2;
            }
        }
        return arrange(layout, width, top, bottom, edge, gap, clockW, clockH, weatherW, weatherH,
                weatherScale, clockDx, clockDy, weatherDx, weatherDy, rightReserve);
    }

    /** Standard control-center reserve; callers with a measured panel should use the overload. */
    public static Box[] arrange(String layout, int width, int top, int bottom, int edge, int gap,
                                int clockW, int clockH, int weatherW, int weatherH, float weatherScale,
                                int clockDx, int clockDy, int weatherDx, int weatherDy) {
        int reserve = "control_center".equals(layout)
                ? Math.round(Math.max(0, width - 2 * edge) * .34f) : 0;
        return arrange(layout, width, top, bottom, edge, gap, clockW, clockH, weatherW, weatherH,
                weatherScale, clockDx, clockDy, weatherDx, weatherDy, reserve);
    }

    /** rightReserve is the actual control panel width plus its separation from the left content. */
    public static Box[] arrange(String layout, int width, int top, int bottom, int edge, int gap,
                                int clockW, int clockH, int weatherW, int weatherH, float weatherScale,
                                int clockDx, int clockDy, int weatherDx, int weatherDy, int rightReserve) {
        int w = Math.max(0, width - 2 * edge);
        int h = Math.max(0, bottom - top);
        gap = Math.max(0, gap);
        boolean hasClock = clockW > 0 && clockH > 0;
        boolean hasWeather = weatherW > 0 && weatherH > 0;
        boolean cinematic = "cinematic".equals(layout);
        boolean compact = "compact".equals(layout);
        boolean focus = "focus".equals(layout);
        boolean controlCenter = "control_center".equals(layout);
        boolean islands = "islands".equals(layout);

        if (controlCenter) {
            w -= clamp(rightReserve, 0, w);
        }
        if (!hasClock || !hasWeather) {
            if (islands) {
                int clockRoom = Math.round(w * .56f);
                int weatherRoom = Math.round(w * .40f);
                return new Box[]{
                        fit(edge, top, clockRoom, h, clockW, clockH, 1f, .5f, .30f, clockDx, clockDy),
                        fit(edge + w - weatherRoom, top, weatherRoom, h, weatherW, weatherH,
                                weatherScale, .5f, .68f, weatherDx, weatherDy)
                };
            }
            return new Box[]{
                    fit(edge, top, w, h, clockW, clockH, 1f,
                            cinematic || controlCenter ? .5f : 0f,
                            controlCenter ? .38f : compact ? 0f : .25f, clockDx, clockDy),
                    fit(edge, top, w, h, weatherW, weatherH, weatherScale,
                            controlCenter ? 0f : .5f, controlCenter ? .78f : focus || cinematic ? 1f : 0f,
                            weatherDx, weatherDy)
            };
        }
        if (cinematic || controlCenter) {
            // Reserve distinct rows; a user offset may move each item only within its own row.
            int zoneGap = Math.min(gap, Math.max(0, h - 2));
            int room = h - zoneGap;
            int clockZoneH = room < 2 ? room : clamp(Math.round(room * .58f), 1, room - 1);
            int weatherZoneY = top + clockZoneH + zoneGap;
            int weatherRoom = controlCenter ? w : Math.max(1, Math.round(w * .36f));
            return new Box[]{
                    fit(edge, top, w, clockZoneH, clockW, clockH, 1f, .5f, .5f,
                            clockDx, clockDy),
                    fit(edge, weatherZoneY, Math.min(w, weatherRoom), room - clockZoneH,
                            weatherW, weatherH, weatherScale, 0f, .5f, weatherDx, weatherDy)
            };
        }

        // Every remaining layout reserves non-overlapping columns, including Island Cards.
        int separation = Math.min(gap, Math.max(0, w - 2));
        int room = w - separation;
        float clockShare = islands ? .58f : focus ? .52f : compact ? .44f : .54f;
        int clockRoom = room < 2 ? room : clamp(Math.round(room * clockShare), 1, room - 1);
        return new Box[]{
                fit(edge, top, clockRoom, h, clockW, clockH, 1f, islands ? .5f : 0f,
                        islands ? .30f : compact ? 0f : focus ? .24f : .18f, clockDx, clockDy),
                fit(edge + clockRoom + separation, top, room - clockRoom, h, weatherW, weatherH,
                        weatherScale, .5f, islands ? .68f : focus ? 1f : compact ? 0f : .18f,
                        weatherDx, weatherDy)
        };
    }
}
