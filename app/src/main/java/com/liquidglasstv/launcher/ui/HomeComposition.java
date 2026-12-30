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
        if (naturalW <= 0 || naturalH <= 0) return new Box(x, y, 0, 0, 1f);
        w = Math.max(1, w);
        h = Math.max(1, h);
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

    public static Box[] arrange(String layout, int width, int top, int bottom, int edge, int gap,
                                int clockW, int clockH, int weatherW, int weatherH, float weatherScale,
                                int clockDx, int clockDy, int weatherDx, int weatherDy) {
        int w = Math.max(1, width - 2 * edge);
        int h = Math.max(1, bottom - top);
        boolean hasClock = clockW > 0 && clockH > 0;
        boolean hasWeather = weatherW > 0 && weatherH > 0;
        boolean cinematic = "cinematic".equals(layout);
        boolean compact = "compact".equals(layout);
        boolean focus = "focus".equals(layout);
        boolean controlCenter = "control_center".equals(layout);
        boolean islands = "islands".equals(layout);
        if (!hasClock || !hasWeather) {
            if (controlCenter) {
                int contentW = Math.max(1, Math.round(w * .66f));
                int weatherRoom = Math.max(1, Math.round(contentW * .42f));
                return new Box[]{
                        fit(edge, top, contentW, h, clockW, clockH, 1f, .5f, .38f, clockDx, clockDy),
                        fit(edge, top, weatherRoom, h, weatherW, weatherH,
                                weatherScale, 0f, .78f, weatherDx, weatherDy)
                };
            }
            if (islands) {
                int clockRoom = Math.max(1, Math.round(w * .56f));
                int weatherRoom = Math.max(1, Math.round(w * .40f));
                return new Box[]{
                        fit(edge, top, clockRoom, h, clockW, clockH, 1f, .5f, .30f, clockDx, clockDy),
                        fit(edge + w - weatherRoom, top, weatherRoom, h, weatherW, weatherH,
                                weatherScale, .5f, .68f, weatherDx, weatherDy)
                };
            }
            return new Box[]{
                    fit(edge, top, w, h, clockW, clockH, 1f, cinematic ? .5f : 0f,
                            compact ? 0f : .25f, clockDx, clockDy),
                    fit(edge, top, w, h, weatherW, weatherH, weatherScale,
                            .5f, focus || cinematic ? 1f : 0f, weatherDx, weatherDy)
            };
        }
        if (cinematic) {
            int zoneGap = Math.min(16, Math.max(0, h - 2));
            int clockZoneH = Math.max(1, Math.round((h - zoneGap) * .58f));
            int weatherZoneY = top + clockZoneH + zoneGap;
            int weatherZoneH = Math.max(1, bottom - weatherZoneY);
            int weatherRoom = Math.max(1, Math.round(w * .36f));
            return new Box[]{
                    fit(edge, top, w, clockZoneH, clockW, clockH, 1f, .5f, .5f,
                            clockDx, clockDy),
                    fit(edge, weatherZoneY, weatherRoom, weatherZoneH, weatherW, weatherH,
                            weatherScale, 0f, .5f, weatherDx, weatherDy)
            };
        }
        if (controlCenter) {
            int contentW = Math.max(1, Math.round(w * .66f));
            int weatherWRoom = Math.max(1, Math.round(contentW * .42f));
            return new Box[]{
                    fit(edge, top, contentW, h, clockW, clockH, 1f, .50f, .38f, clockDx, clockDy),
                    fit(edge, top, weatherWRoom, h, weatherW, weatherH,
                            weatherScale, 0f, .78f, weatherDx, weatherDy)
            };
        }
        if (islands) {
            int clockWRoom = Math.max(1, Math.round(w * .56f));
            int weatherWRoom = Math.max(1, Math.round(w * .40f));
            return new Box[]{
                    fit(edge, top, clockWRoom, h, clockW, clockH, 1f, .50f, .30f, clockDx, clockDy),
                    fit(edge + w - weatherWRoom, top, weatherWRoom, h, weatherW, weatherH,
                            weatherScale, .50f, .68f, weatherDx, weatherDy)
            };
        }
        int separation = Math.min(gap, Math.max(0, w - 2));
        int room = Math.max(2, w - separation);
        float clockShare = focus ? .52f : compact ? .44f : .54f;
        int clockRoom = clamp(Math.round(room * clockShare), 1, room - 1);
        return new Box[]{
                fit(edge, top, clockRoom, h, clockW, clockH, 1f, 0f,
                        compact ? 0f : focus ? .24f : .18f, clockDx, clockDy),
                fit(edge + clockRoom + separation, top, room - clockRoom, h, weatherW, weatherH,
                        weatherScale, .5f, focus ? 1f : compact ? 0f : .18f, weatherDx, weatherDy)
        };
    }
}
