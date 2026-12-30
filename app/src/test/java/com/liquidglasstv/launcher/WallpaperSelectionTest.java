package com.liquidglasstv.launcher;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WallpaperSelectionTest {
    @Test public void survivingStaticArtKeepsIdentity() {
        assertEquals(0, WallpaperSelection.migrateCatalogIndex(1, false, true));
        assertEquals(15, WallpaperSelection.migrateCatalogIndex(22, false, true));
        assertEquals(18, WallpaperSelection.migrateCatalogIndex(32, false, true)); // removed Dunes
        assertEquals(20, WallpaperSelection.migrateCatalogIndex(37, false, true));
    }
    @Test public void removedArtAndVideosHaveSafeFallbacks() {
        assertEquals(18, WallpaperSelection.migrateCatalogIndex(0, false, true));
        for (int i = 23; i <= 31; i++) assertEquals(18, WallpaperSelection.migrateCatalogIndex(i, false, true));
        assertEquals(16, WallpaperSelection.migrateCatalogIndex(38, false, true));
        assertEquals(17, WallpaperSelection.migrateCatalogIndex(39, false, true));
        assertEquals(20, WallpaperSelection.migrateCatalogIndex(40, false, true));
        assertEquals(18, WallpaperSelection.migrateCatalogIndex(41, false, true));
        assertEquals(18, WallpaperSelection.migrateCatalogIndex(-1, false, true));
    }
    @Test public void olderVideosAndMixedSlideshowsMigrate() {
        assertEquals(16, WallpaperSelection.migrateCatalogIndex(34, false, false));
        assertEquals(20, WallpaperSelection.migrateCatalogIndex(36, false, false));
        assertEquals("0,18,17,20", WallpaperSelection.migrateCatalogSlideshow("1,23,39,40,41,broken,88", false, true));
        assertEquals("0,16,17,18", WallpaperSelection.migrateCatalogSlideshow("1,34,35,37", false, false));
        assertEquals("", WallpaperSelection.migrateCatalogSlideshow("", false, true));
        assertEquals("18", WallpaperSelection.migrateCatalogSlideshow("invalid", false, true));
    }
    @Test public void upgradesFrom28PreserveEveryRemainingImageAndDiscardSeven() {
        int next = 0;
        for (int old = 0; old < 28; old++) {
            if (old == 4 || old == 7 || old == 8 || old == 12 || old == 13 || old == 20 || old == 22) {
                assertEquals(18, WallpaperSelection.migrateCatalogIndex(old, true, true));
            } else {
                assertEquals(next++, WallpaperSelection.migrateCatalogIndex(old, true, true));
            }
        }
        assertEquals(21, next);
        assertEquals("0,15,20", WallpaperSelection.migrateCatalogSlideshow("0,4,7,21,22,27", true, true));
        assertEquals("18", WallpaperSelection.migrateCatalogSlideshow("4,7,8,12,13,20,22", true, true));
    }
    @Test public void zeroIsDistinctFromLegacyAll() {
        assertEquals(21, WallpaperSelection.decodeSlideshow("").size());
        assertEquals(0, WallpaperSelection.decodeSlideshow("none").size());
        assertEquals("none", WallpaperSelection.encodeSlideshow(java.util.Collections.emptyList()));
        assertEquals("none", WallpaperSelection.migrateCatalogSlideshow("none", true, true));
        assertEquals(java.util.Arrays.asList(0, 20), WallpaperSelection.decodeSlideshow("0,20,0,99,bad"));
        assertEquals("0,20", WallpaperSelection.encodeSlideshow(java.util.Arrays.asList(20, 0, 20)));
    }
}
