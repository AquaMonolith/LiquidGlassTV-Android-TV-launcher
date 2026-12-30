package com.liquidglasstv.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/** Stable migration from the old static/video and 28-image wallpaper catalogs. */
final class WallpaperSelection {
    static final int COUNT = 21;
    static final int FALLBACK = 18; // Alpine Lake
    private static final int OLD_FALLBACK = 25;
    private static final int[] MAP_28 = {0, 1, 2, 3, -1, 4, 5, -1, -1, 6, 7, 8,
            -1, -1, 9, 10, 11, 12, 13, 14, -1, 15, -1, 16, 17, 18, 19, 20};

    // Legacy empty string means all wallpapers. A separate sentinel represents deliberate zero.
    private static final String NONE = "none";

    private WallpaperSelection() {}

    static int validIndex(int index) {
        return index >= 0 && index < COUNT ? index : FALLBACK;
    }

    /** Old schemes are resolved into the prior 28-image catalog before pruning. */
    private static int toPrevious28(int old, boolean expanded) {
        if (!expanded && old >= 34 && old <= 37) old += 4;
        if (old >= 1 && old <= 22) return old - 1;
        if (old >= 32 && old <= 37) return old - 10;
        switch (old) {
            case 38: return 23; // Forest at Sunset
            case 39: return 24; // Northern Lights
            case 40: return 27; // Twilight Dunes
            default: return OLD_FALLBACK; // Removed video, GTA VI or invalid ID
        }
    }

    static int migrateCatalogIndex(int old, boolean previous28, boolean expanded) {
        int prior = previous28 ? old : toPrevious28(old, expanded);
        return prior >= 0 && prior < MAP_28.length && MAP_28[prior] >= 0
                ? MAP_28[prior] : FALLBACK;
    }

    static String migrateCatalogSlideshow(String raw, boolean previous28, boolean expanded) {
        if (raw == null || raw.isEmpty()) return "";
        if (NONE.equals(raw)) return NONE;
        Set<Integer> selected = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            try {
                int old = Integer.parseInt(part.trim());
                if (old >= 0 && old < (previous28 ? MAP_28.length : expanded ? 42 : 38)) {
                    int prior = previous28 ? old : toPrevious28(old, expanded);
                    int next = MAP_28[prior];
                    // Remove unwanted images from the user's playlist; don't reassign their positions.
                    if (next >= 0) selected.add(next);
                }
            } catch (NumberFormatException ignored) {}
        }
        if (selected.isEmpty()) selected.add(FALLBACK);
        StringBuilder result = new StringBuilder();
        for (int id : selected) {
            if (result.length() > 0) result.append(',');
            result.append(id);
        }
        return result.toString();
    }

    static List<Integer> decodeSlideshow(String raw) {
        List<Integer> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            for (int i = 0; i < COUNT; i++) result.add(i);
        } else if (!NONE.equals(raw)) {
            for (String part : raw.split(",")) {
                try {
                    int id = Integer.parseInt(part.trim());
                    if (id >= 0 && id < COUNT && !result.contains(id)) result.add(id);
                } catch (NumberFormatException ignored) {}
            }
        }
        return result;
    }

    static String encodeSlideshow(List<Integer> selected) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < COUNT; i++) {
            if (!selected.contains(i)) continue;
            if (result.length() > 0) result.append(',');
            result.append(i);
        }
        return result.length() == 0 ? NONE : result.toString();
    }
}
