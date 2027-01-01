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

    @Test public void glassOpacityHonorsUserChoiceOnAnyWallpaper() {
        int tint = GlassDesign.wallpaperTint(150, 100, 40);
        for (boolean bright : new boolean[]{true, false}) {
            for (boolean top : new boolean[]{true, false}) {
                assertEquals(0, GlassDesign.surfaceColor(tint, 0, bright, top) >>> 24);
                assertEquals(128, GlassDesign.surfaceColor(tint, 50, bright, top) >>> 24);
                assertEquals(255, GlassDesign.surfaceColor(tint, 100, bright, top) >>> 24);
                assertEquals(0, GlassDesign.surfaceColor(tint, -1, bright, top) >>> 24);
                assertEquals(255, GlassDesign.surfaceColor(tint, 101, bright, top) >>> 24);
            }
        }
    }
    @Test public void sharedGlassRimAndControlsFollowOpacityWithoutChangingTint() {
        assertEquals(0x00FFFFFF, GlassDesign.surfaceRimColor(0));
        assertEquals(0x21FFFFFF, GlassDesign.surfaceRimColor(50));
        assertEquals(0x42FFFFFF, GlassDesign.surfaceRimColor(100));
        assertEquals(0x18FFFFFF, GlassDesign.withOpacity(0x30FFFFFF, 50));
        assertTrue(GlassDesign.darkGlassInk(true, 0));
        assertFalse(GlassDesign.darkGlassInk(true, 78));
        assertFalse(GlassDesign.darkGlassInk(false, 0));
    }
}
