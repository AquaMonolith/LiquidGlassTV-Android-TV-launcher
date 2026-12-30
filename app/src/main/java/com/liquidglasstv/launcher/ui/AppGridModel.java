package com.liquidglasstv.launcher.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class AppGridModel {
    public enum Filter { ALL, FAVORITES, RECENT }

    public interface Entry {
        String key();
        String label();
        int launchCount();
        long firstInstallTime();
        long lastLaunchTime();
    }

    private AppGridModel() {}

    public static <T extends Entry> List<T> select(List<T> apps, Set<String> favorites,
                                                   Set<String> hidden, Filter filter, String sort) {
        List<T> result = new ArrayList<>();
        for (T app : apps) {
            if (hidden.contains(app.key())) continue;
            if (filter == Filter.FAVORITES && !favorites.contains(app.key())) continue;
            if (filter == Filter.RECENT && app.lastLaunchTime() <= 0) continue;
            result.add(app);
        }
        result.sort((a, b) -> compare(a, b, filter, sort));
        return result;
    }

    private static int compare(Entry a, Entry b, Filter filter, String sort) {
        int order = 0;
        if (filter == Filter.RECENT) order = Long.compare(b.lastLaunchTime(), a.lastLaunchTime());
        else if ("frequency".equals(sort)) order = Integer.compare(b.launchCount(), a.launchCount());
        else if ("date".equals(sort)) order = Long.compare(b.firstInstallTime(), a.firstInstallTime());
        if (order != 0) return order;
        order = a.label().compareToIgnoreCase(b.label());
        return order != 0 ? order : a.key().compareTo(b.key());
    }

    public static int selection(List<? extends Entry> apps, String key, int fallback) {
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).key().equals(key)) return i;
        }
        return apps.isEmpty() ? -1 : Math.max(0, Math.min(fallback, apps.size() - 1));
    }
}
