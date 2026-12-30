package com.liquidglasstv.launcher.ui;

public final class HomeComposition {
    private HomeComposition() {}

    public static final class Box {
        public final int x, y, width, height;
        public final float scale;

        Box(int x, int y, int width, int height, float scale) {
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
        if (!hasClock || !hasWeather) {
            return new Box[]{
                    fit(edge, top, w, h, clockW, clockH, 1f, cinematic ? .5f : 0f,
                            compact ? 0f : .25f, clockDx, clockDy),
                    fit(edge, top, w, h, weatherW, weatherH, weatherScale,
                            cinematic ? 0f : 1f, focus || cinematic ? 1f : 0f, weatherDx, weatherDy)
            };
        }
        if (cinematic && h > gap + 1 && h >= gap + .65f * (clockH + weatherH * weatherScale)) {
            int room = h - gap;
            float fraction = clockH / (clockH + weatherH * weatherScale);
            int clockRoom = clamp(Math.round(room * fraction), 1, room - 1);
            return new Box[]{
                    fit(edge, top, w, clockRoom, clockW, clockH, 1f, .5f, .2f, clockDx, clockDy),
                    fit(edge, top + clockRoom + gap, w, room - clockRoom, weatherW, weatherH,
                            weatherScale, 0f, 1f, weatherDx, weatherDy)
            };
        }
        int separation = Math.min(gap, Math.max(0, w - 2));
        int room = Math.max(2, w - separation);
        float fraction = clockW / (clockW + weatherW * weatherScale);
        int clockRoom = clamp(Math.round(room * Math.max(.40f, Math.min(.60f, fraction))), 1, room - 1);
        return new Box[]{
                fit(edge, top, clockRoom, h, clockW, clockH, 1f, 0f,
                        compact ? 0f : focus ? .24f : .18f, clockDx, clockDy),
                fit(edge + clockRoom + separation, top, room - clockRoom, h, weatherW, weatherH,
                        weatherScale, 1f, focus ? 1f : compact ? 0f : .18f, weatherDx, weatherDy)
        };
    }
}
