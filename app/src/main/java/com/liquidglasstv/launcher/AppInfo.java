package com.liquidglasstv.launcher;

import android.content.Intent;
import android.graphics.drawable.Drawable;

import com.liquidglasstv.launcher.ui.AppGridModel;

/** App metadata shared by the launcher catalog and app surfaces. */
final class AppInfo implements AppGridModel.Entry {
    String label;
    String key;
    Drawable icon;
    Intent launchIntent;
    int launchCount;
    long firstInstallTime;
    long lastUpdateTime;
    long versionCode;
    int iconResource;
    int bannerResource;
    long lastLaunchTime;
    boolean tvApp;

    @Override public String key() { return key; }
    @Override public String label() { return label; }
    @Override public int launchCount() { return launchCount; }
    @Override public long firstInstallTime() { return firstInstallTime; }
    @Override public long lastLaunchTime() { return lastLaunchTime; }
}
