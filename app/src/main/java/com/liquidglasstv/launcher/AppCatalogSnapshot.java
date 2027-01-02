package com.liquidglasstv.launcher;

import java.util.List;
import java.util.Objects;

/** Compare catalog metadata, not Drawable identity (the bounded icon cache may evict entries). */
final class AppCatalogSnapshot {
    private AppCatalogSnapshot() {}

    static boolean samePresentation(List<AppInfo> oldApps, List<AppInfo> newApps) {
        if (oldApps.size() != newApps.size()) return false;
        for (int i = 0; i < oldApps.size(); i++) {
            AppInfo oldApp = oldApps.get(i), newApp = newApps.get(i);
            if (!Objects.equals(oldApp.key, newApp.key) || !Objects.equals(oldApp.label, newApp.label)
                    || oldApp.tvApp != newApp.tvApp || oldApp.firstInstallTime != newApp.firstInstallTime
                    || oldApp.lastUpdateTime != newApp.lastUpdateTime || oldApp.versionCode != newApp.versionCode
                    || oldApp.iconResource != newApp.iconResource || oldApp.bannerResource != newApp.bannerResource
                    || oldApp.launchCount != newApp.launchCount || oldApp.lastLaunchTime != newApp.lastLaunchTime) {
                return false;
            }
        }
        return true;
    }
}
