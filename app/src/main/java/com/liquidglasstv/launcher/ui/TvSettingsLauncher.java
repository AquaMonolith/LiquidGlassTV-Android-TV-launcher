package com.liquidglasstv.launcher.ui;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

/** System-only Android TV accessory settings, with explicit, observable fallbacks. */
public final class TvSettingsLauncher {
    private static final String CONNECT_INPUT = "com.google.android.intent.action.CONNECT_INPUT";
    private static final String TV_SETTINGS = "com.android.tv.settings";

    private TvSettingsLauncher() {}

    public enum Result { ACCESSORIES, GENERAL, UNAVAILABLE }

    public static Result openBluetooth(Activity activity) {
        Intent tvPairing = new Intent(CONNECT_INPUT).setPackage(TV_SETTINGS);
        Intent explicit = new Intent(CONNECT_INPUT).setComponent(new ComponentName(
                TV_SETTINGS, TV_SETTINGS + ".accessories.AddAccessoryActivity"));
        // Android TV CTS uses CONNECT_INPUT because generic phone Bluetooth settings may not resolve.
        if (startSystemActivity(activity, tvPairing)
                || startSystemActivity(activity, explicit)
                || startSystemActivity(activity, new Intent(CONNECT_INPUT))
                || startSystemActivity(activity, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) {
            return Result.ACCESSORIES;
        }
        // Some TV vendors expose pairing only in the system settings menu.
        return startSystemActivity(activity, new Intent(Settings.ACTION_SETTINGS))
                ? Result.GENERAL : Result.UNAVAILABLE;
    }

    private static boolean startSystemActivity(Activity activity, Intent intent) {
        try {
            ResolveInfo target = activity.getPackageManager().resolveActivity(intent,
                    PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY);
            ActivityInfo info = target == null ? null : target.activityInfo;
            if (info == null || !info.exported || !info.enabled) return false;
            // Keep the verified system component explicit rather than launching a chooser or third-party handler.
            intent.setComponent(new ComponentName(info.packageName, info.name));
            activity.startActivity(intent);
            return true;
        } catch (RuntimeException unavailable) {
            // OEM screens may be missing, disabled or protected on a particular firmware.
            return false;
        }
    }
}
