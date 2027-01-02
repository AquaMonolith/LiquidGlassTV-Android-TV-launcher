package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeCompositionTest {
    @Test
    public void eachElementCanReachEveryPhysicalEdge() {
        for (int[] screen : new int[][]{{576, 324}, {1280, 720}, {1920, 1080}, {3840, 2160}}) {
            for (float scale : new float[]{.75f, .9f, 1f, 1.5f}) {
                HomeComposition.Box lt = HomeComposition.place(screen[0], screen[1], 340, 180, scale, 0, 0);
                assertEquals(0, lt.x);
                assertEquals(0, lt.y);
                HomeComposition.Box rb = HomeComposition.place(screen[0], screen[1], 340, 180, scale, 100, 100);
                assertEquals(screen[0], rb.right());
                assertEquals(screen[1], rb.bottom());
            }
        }
    }

    @Test
    public void allowsIntentionalOverlapWithoutReflow() {
        HomeComposition.Box clock = HomeComposition.place(1280, 720, 340, 180, 1f, 50, 50);
        HomeComposition.Box weather = HomeComposition.place(1280, 720, 340, 180, 1f, 50, 50);
        HomeComposition.Box dock = HomeComposition.place(1280, 720, 620, 140, 1f, 50, 50);
        assertEquals(clock.x, weather.x);
        assertEquals(clock.y, weather.y);
        assertTrue(dock.x < clock.right() && dock.right() > clock.x);
        assertTrue(dock.y < clock.bottom() && dock.bottom() > clock.y);
        HomeComposition.Box raisedDock = HomeComposition.place(1280, 720, 620, 140, 1f, 10, 0);
        assertNotEquals(dock.x, raisedDock.x);
        assertNotEquals(dock.y, raisedDock.y);
        HomeComposition.Box stillClock = HomeComposition.place(1280, 720, 340, 180, 1f, 50, 50);
        HomeComposition.Box stillWeather = HomeComposition.place(1280, 720, 340, 180, 1f, 50, 50);
        assertEquals(clock.x, stillClock.x);
        assertEquals(clock.y, stillClock.y);
        assertEquals(weather.x, stillWeather.x);
        assertEquals(weather.y, stillWeather.y);
    }

    @Test
    public void transientIslandKeepsDefaultGreetingClearButDoesNotRepositionManualClock() {
        HomeComposition.Box island = new HomeComposition.Box(595, 24, 730, 124, 1f);
        HomeComposition.Box clock = HomeComposition.place(1920, 1080, 640, 310, 1f, 50, 12);
        assertTrue(clock.y < island.bottom());
        HomeComposition.Box preset = HomeComposition.keepDefaultClockBelowHeader(clock, island, 1080, 16, true);
        assertEquals(island.bottom() + 16, preset.y);
        assertEquals(clock.x, preset.x);
        assertSame(clock, HomeComposition.keepDefaultClockBelowHeader(clock, island, 1080, 16, false));
        assertSame(clock, HomeComposition.keepDefaultClockBelowHeader(clock, null, 1080, 16, true));
        assertSame(clock, HomeComposition.keepDefaultClockBelowHeader(clock, island, 300, 16, true));
    }

    @Test
    public void independentPercentTravelIsMonotonicAndClamped() {
        int travel = HomeComposition.travel(1280, 340);
        for (int i = 1; i <= 100; i++) {
            assertTrue(HomeComposition.pixelAtPercent(travel, i) > HomeComposition.pixelAtPercent(travel, i - 1));
        }
        assertEquals(0, HomeComposition.pixelAtPercent(travel, -200));
        assertEquals(travel, HomeComposition.pixelAtPercent(travel, 200));
        assertEquals(0, HomeComposition.travel(100, 200));
    }

    @Test
    public void oversizedItemFitsItsOwnDisplayNotAnotherCard() {
        HomeComposition.Box box = HomeComposition.place(576, 324, 900, 600, 1f, 100, 100);
        assertTrue(box.scale > 0f && box.scale < 1f);
        assertEquals(576, box.right());
        assertEquals(324, box.bottom());
    }

    @Test
    public void legacyPixelConversionKeepsPositionWithinOnePercent() {
        int travel = 940;
        for (int pixel : new int[]{0, 47, 300, 555, 939, 940}) {
            int pct = HomeComposition.percentAtPixel(travel, pixel);
            int converted = HomeComposition.pixelAtPercent(travel, pct);
            assertTrue(Math.abs(pixel - converted) <= travel / 100f);
        }
    }

    @Test
    public void presetsDistinctAndCompactFocusHaveDifferentSizes() {
        String[] layouts = {"cinematic", "control_center", "islands", "classic", "compact", "focus"};
        java.util.Set<String> signatures = new java.util.HashSet<>();
        for (String layout : layouts) {
            StringBuilder signature = new StringBuilder();
            for (HomeComposition.Element element : HomeComposition.Element.values()) {
                signature.append(HomeComposition.defaultPosition(layout, element, true)).append(':');
                signature.append(HomeComposition.defaultPosition(layout, element, false)).append(':');
            }
            signatures.add(signature.toString());
        }
        assertEquals(layouts.length, signatures.size());
        assertTrue(HomeComposition.defaultClockSizeSp("compact") < HomeComposition.defaultClockSizeSp("classic"));
        assertTrue(HomeComposition.defaultClockSizeSp("focus") > HomeComposition.defaultClockSizeSp("classic"));
        assertTrue(HomeComposition.dockWidthFraction("compact") < HomeComposition.dockWidthFraction("classic"));
    }
}
