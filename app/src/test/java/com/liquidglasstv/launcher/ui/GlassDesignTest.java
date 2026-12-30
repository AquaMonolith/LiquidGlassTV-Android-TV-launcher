package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class GlassDesignTest {
    @Test public void focusStaysSubtleAcrossTiers() {
        assertEquals(1.04f, GlassDesign.focusScale(true), 0.001f);
        assertEquals(1.06f, GlassDesign.focusScale(false), 0.001f);
    }

    @Test public void clockSizeFitsSmallScreens() {
        assertEquals(96f, GlassDesign.clockSize("classic", 96, 540), 0.001f);
        assertTrue(GlassDesign.clockSize("compact", 96, 540) < 70);
        assertTrue(GlassDesign.clockSize("cinematic", 144, 360) <= 360 * 0.24f);
    }

    @Test public void wallpaperTintIsDarkEvenForWhiteWallpaper() {
        int tint = GlassDesign.wallpaperTint(255, 255, 255);
        assertEquals(46, tint & 255);
        assertEquals(46, (tint >> 8) & 255);
        assertEquals(46, (tint >> 16) & 255);
    }

    @Test public void brightWallpaperKeepsGlassReadable() {
        int tint = GlassDesign.wallpaperTint(150, 100, 40);
        int color = GlassDesign.surfaceColor(tint, 70, true, true);
        assertTrue((color >>> 24) >= 214);
        assertTrue((color & 255) < 60);
        assertTrue((GlassDesign.surfaceColor(tint, 95, false, false) >>> 24) > 230);
    }
}
