package com.liquidglasstv.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

import com.liquidglasstv.launcher.ui.AppGridModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Discovers launcher activities and builds the sorted app catalog. */
final class ApplicationCatalog {
    private final Context context;
    private final SharedPreferences prefs;
    private final LruCache<String, Drawable> iconCache;

    ApplicationCatalog(Context context, LruCache<String, Drawable> iconCache, SharedPreferences prefs) {
        this.context = context.getApplicationContext();
        this.iconCache = iconCache;
        this.prefs = prefs;
    }

    List<AppInfo> load(Set<String> visuallyHiddenPackages, boolean hideRecommendedApps, String sortMode) {
        PackageManager pm = context.getPackageManager();
        Map<String, ResolveInfo> activities = new LinkedHashMap<>();
        Map<String, String> categories = new HashMap<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                if (info.activityInfo == null) continue;
                String key = info.activityInfo.packageName + "/" + info.activityInfo.name;
                if (!activities.containsKey(key)) {
                    activities.put(key, info);
                    categories.put(key, category);
                }
            }
        }

        List<AppInfo> result = new ArrayList<>();
        Map<String, PackageInfo> metadata = new HashMap<>();
        for (ResolveInfo info : activities.values()) {
            if (info.activityInfo == null || info.activityInfo.packageName.equals(context.getPackageName())) continue;
            String packageName = info.activityInfo.packageName;
            if (visuallyHiddenPackages != null ? visuallyHiddenPackages.contains(packageName)
                    : hideRecommendedApps && SystemOptimizer.isBloat(packageName)) continue;

            AppInfo app = new AppInfo();
            CharSequence label = info.loadLabel(pm);
            app.label = label == null ? packageName : label.toString();
            app.key = packageName + "/" + info.activityInfo.name;

            PackageInfo pkg = metadata.get(packageName);
            if (!metadata.containsKey(packageName)) {
                try {
                    pkg = pm.getPackageInfo(packageName, 0);
                } catch (PackageManager.NameNotFoundException removedDuringQuery) {
                    // Package was removed between resolving launcher activities and metadata.
                    continue;
                } catch (RuntimeException unavailable) {
                    // Still retain a visible launch intent when metadata is unavailable.
                }
                metadata.put(packageName, pkg);
            }
            if (pkg != null) {
                app.firstInstallTime = pkg.firstInstallTime;
                app.lastUpdateTime = pkg.lastUpdateTime;
                app.versionCode = Build.VERSION.SDK_INT >= 28 ? pkg.getLongVersionCode() : pkg.versionCode;
            }
            app.iconResource = info.getIconResource();
            app.bannerResource = info.activityInfo.getBannerResource();
            // The component name alone stays the same during an APK replacement. A versioned
            // key refreshes its icon even if the vendor never delivers a package callback.
            String iconKey = app.key + ":" + app.firstInstallTime + ":" + app.lastUpdateTime
                    + ":" + app.versionCode + ":" + app.iconResource;
            Drawable icon = iconCache.get(iconKey);
            if (icon == null) {
                icon = info.loadIcon(pm);
                if (icon == null) icon = pm.getDefaultActivityIcon();
                if (icon != null) iconCache.put(iconKey, icon);
            }
            app.icon = icon;

            Intent launch = new Intent(Intent.ACTION_MAIN);
            launch.addCategory(categories.get(app.key));
            launch.setComponent(new ComponentName(packageName, info.activityInfo.name));
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            app.launchIntent = launch;
            app.tvApp = Intent.CATEGORY_LEANBACK_LAUNCHER.equals(categories.get(app.key));
            app.launchCount = prefs.getInt("app_launches_" + app.key, 0);
            app.lastLaunchTime = prefs.getLong("app_last_launch_" + app.key, 0);
            result.add(app);
        }
        return AppGridModel.select(result, Collections.emptySet(), Collections.emptySet(),
                AppGridModel.Filter.ALL, sortMode);
    }
}
