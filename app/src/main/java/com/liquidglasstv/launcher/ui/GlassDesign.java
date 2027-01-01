package com.liquidglasstv.launcher.ui;

public final class GlassDesign {
    private GlassDesign() {}

    public static float focusScale(boolean lite) {
        return lite ? 1.04f : 1.06f;
    }

    public static float clockSize(String style, int preferred, int heightDp) {
        float size = Math.max(64, Math.min(144, preferred));
        if ("compact".equals(style)) size *= 0.64f;
        else if ("cinematic".equals(style)) size *= 1.12f;
        return Math.max(36f, Math.min(size, heightDp * 0.24f));
    }

    public static int wallpaperTint(int red, int green, int blue) {
        return 0xFF000000 | (channel(red) << 16) | (channel(green) << 8) | channel(blue);
    }

    public static int surfaceColor(int tint, int opacity, boolean brightWallpaper, boolean top) {
        int percent = Math.max(0, Math.min(100, opacity));
        int a = Math.round(percent * 255f / 100f);
        int delta = top ? 8 : -6;
        return (a << 24) | (shade(tint >> 16, delta) << 16)
                | (shade(tint >> 8, delta) << 8) | shade(tint, delta);
    }

    /** Shared dock and Dynamic Island glass rim, including transparent zero. */
    public static int surfaceRimColor(int opacity) {
        return withOpacity(0x42FFFFFF, opacity);
    }

    /** Scale a decorative glass layer's alpha without changing its tint. */
    public static int withOpacity(int color, int opacity) {
        int percent = Math.max(0, Math.min(100, opacity));
        int alpha = Math.round((color >>> 24) * percent / 100f);
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    /** On a very bright wallpaper and nearly transparent glass, keep foreground readable. */
    public static boolean darkGlassInk(boolean brightWallpaper, int opacity) {
        return brightWallpaper && opacity < 35;
    }

    private static int channel(int value) {
        return 17 + Math.max(0, Math.min(255, value)) * 29 / 255;
    }

    private static int shade(int value, int delta) {
        return Math.max(0, Math.min(255, (value & 255) + delta));
    }
}
