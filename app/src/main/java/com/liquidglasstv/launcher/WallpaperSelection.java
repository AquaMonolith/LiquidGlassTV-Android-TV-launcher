package com.liquidglasstv.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/** Stable migration from the old static / video wallpaper catalog. */
final class WallpaperSelection {
    static final int COUNT = 28;
    static final int FALLBACK = 25; // Alpine Lake

    // Legacy empty string means all wallpapers. A separate sentinel represents deliberate zero.
    private static final String NONE = "none";

    private WallpaperSelection() {}

    static int validIndex(int index) {
        return index >= 0 && index < COUNT ? index : FALLBACK;
    }

    static int migrateIndex(int old, boolean expanded) {
        // Before the 38-image catalog, videos occupied positions 34–37.
        if (!expanded && old >= 34 && old <= 37) old += 4;
        if (old >= 1 && old <= 22) return old - 1;
        if (old >= 32 && old <= 37) return old - 10;
        // The video sources and preview frames are no longer packaged.
        switch (old) {
            case 38: return 23; // Forest at Sunset
            case 39: return 24; // Northern Lights
            case 40: return 27; // Twilight Dunes
            case 41: return FALLBACK;
            default: return FALLBACK; // Removed GTA VI or invalid ID
        }
    }

    static String migrateSlideshow(String raw, boolean expanded) {
        if (raw == null || raw.isEmpty()) return "";
        if (NONE.equals(raw)) return NONE;
        Set<Integer> selected = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            try {
                int old = Integer.parseInt(part.trim());
                if (old >= 0 && old < (expanded ? 42 : 38)) {
                    selected.add(migrateIndex(old, expanded));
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
