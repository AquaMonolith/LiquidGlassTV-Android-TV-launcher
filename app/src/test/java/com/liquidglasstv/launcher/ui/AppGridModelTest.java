package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AppGridModelTest {
    private static final class App implements AppGridModel.Entry {
        final String key, label;
        final int launches;
        final long installed, used;

        App(String key, String label, int launches, long installed, long used) {
            this.key = key;
            this.label = label;
            this.launches = launches;
            this.installed = installed;
            this.used = used;
        }

        public String key() { return key; }
        public String label() { return label; }
        public int launchCount() { return launches; }
        public long firstInstallTime() { return installed; }
        public long lastLaunchTime() { return used; }
    }

    private final App a = new App("a", "Alpha", 2, 20, 200);
    private final App b = new App("b", "Beta", 9, 10, 100);
    private final App c = new App("c", "Cinema", 0, 30, 0);
    private final List<App> apps = Arrays.asList(c, b, a);

    private Set<String> keys(String... keys) {
        return new HashSet<>(Arrays.asList(keys));
    }

    @Test public void filtersNeverShowHiddenApps() {
        for (AppGridModel.Filter filter : AppGridModel.Filter.values()) {
            List<App> result = AppGridModel.select(apps, keys("a", "b"), keys("a"), filter, "name");
            assertTrue(!result.contains(a));
        }
    }

    @Test public void favoritesKeepOnlySelectedApps() {
        assertEquals(Arrays.asList(a, c), AppGridModel.select(apps, keys("a", "c"),
                Collections.emptySet(), AppGridModel.Filter.FAVORITES, "name"));
    }

    @Test public void recentIgnoresOtherSortAndUnopenedApps() {
        assertEquals(Arrays.asList(a, b), AppGridModel.select(apps, keys(),
                keys(), AppGridModel.Filter.RECENT, "frequency"));
    }

    @Test public void sortModesUseCurrentMetadata() {
        assertEquals(Arrays.asList(b, a, c), AppGridModel.select(apps, keys(), keys(),
                AppGridModel.Filter.ALL, "frequency"));
        assertEquals(Arrays.asList(c, a, b), AppGridModel.select(apps, keys(), keys(),
                AppGridModel.Filter.ALL, "date"));
        assertEquals(Arrays.asList(a, b, c), AppGridModel.select(apps, keys(), keys(),
                AppGridModel.Filter.ALL, "name"));
    }

    @Test public void restoresSelectionByKeyAfterReordering() {
        assertEquals(2, AppGridModel.selection(apps, "a", 0));
        assertEquals(2, AppGridModel.selection(apps, "removed", 99));
        assertEquals(0, AppGridModel.selection(apps, null, -1));
        assertEquals(-1, AppGridModel.selection(Collections.emptyList(), "a", 2));
    }

    @Test public void tieBreakIsStableAndSourceUnchanged() {
        App duplicate = new App("0", "Alpha", 2, 20, 200);
        List<App> original = Arrays.asList(a, duplicate);
        assertEquals(Arrays.asList(duplicate, a), AppGridModel.select(original, keys(), keys(),
                AppGridModel.Filter.ALL, "name"));
        assertEquals(Arrays.asList(a, duplicate), original);
    }
}
