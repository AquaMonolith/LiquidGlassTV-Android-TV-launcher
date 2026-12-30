package com.liquidglasstv.launcher;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WallpaperSelectionTest {
    @Test public void survivingStaticArtKeepsIdentity() {
        assertEquals(0, WallpaperSelection.migrateIndex(1, true));
        assertEquals(21, WallpaperSelection.migrateIndex(22, true));
        assertEquals(22, WallpaperSelection.migrateIndex(32, true));
        assertEquals(27, WallpaperSelection.migrateIndex(37, true));
    }
    @Test public void removedArtAndVideosHaveSafeFallbacks() {
        assertEquals(25, WallpaperSelection.migrateIndex(0, true));
        for (int i = 23; i <= 31; i++) assertEquals(25, WallpaperSelection.migrateIndex(i, true));
        assertEquals(23, WallpaperSelection.migrateIndex(38, true));
        assertEquals(24, WallpaperSelection.migrateIndex(39, true));
        assertEquals(27, WallpaperSelection.migrateIndex(40, true));
        assertEquals(25, WallpaperSelection.migrateIndex(41, true));
        assertEquals(25, WallpaperSelection.migrateIndex(-1, true));
    }
    @Test public void olderVideosAndMixedSlideshowsMigrate() {
        assertEquals(23, WallpaperSelection.migrateIndex(34, false));
        assertEquals(27, WallpaperSelection.migrateIndex(36, false));
        assertEquals("0,25,24,27", WallpaperSelection.migrateSlideshow("1,23,39,40,41,broken,88", true));
        assertEquals("0,23,24,25", WallpaperSelection.migrateSlideshow("1,34,35,37", false));
        assertEquals("", WallpaperSelection.migrateSlideshow("", true));
        assertEquals("25", WallpaperSelection.migrateSlideshow("invalid", true));
    }
    @Test public void zeroIsDistinctFromLegacyAll() {
        assertEquals(28, WallpaperSelection.decodeSlideshow("").size());
        assertEquals(0, WallpaperSelection.decodeSlideshow("none").size());
        assertEquals("none", WallpaperSelection.encodeSlideshow(java.util.Collections.emptyList()));
        assertEquals("none", WallpaperSelection.migrateSlideshow("none", true));
        assertEquals(java.util.Arrays.asList(0, 27), WallpaperSelection.decodeSlideshow("0,27,0,99,bad"));
        assertEquals("0,27", WallpaperSelection.encodeSlideshow(java.util.Arrays.asList(27, 0, 27)));
    }
}
