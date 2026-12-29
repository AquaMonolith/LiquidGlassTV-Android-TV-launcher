package com.liquidglasstv.launcher.compat;

import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/**
 * Поведение на разных приставках и ТВ (ревью, D-1, D-2, D-11, D-13).
 */
public final class DeviceQuirks {

    private DeviceQuirks() {
    }

    public static boolean isTelevision(Context ctx) {
        UiModeManager ui = (UiModeManager) ctx.getSystemService(Context.UI_MODE_SERVICE);
        if (ui != null && ui.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) return true;
        return ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
    }

    public static boolean hasWifiDirect(Context ctx) {
        return ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT);
    }

    public static boolean hasEthernet(Context ctx) {
        return ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_ETHERNET);
    }

    /** WifiP2pConfig.Builder появился в API 29; на Android 9 (minSdk 28) его нет. */
    public static boolean supportsP2pConfigBuilder() {
        return Build.VERSION.SDK_INT >= 29;
    }

    public static String wifiDirectRuntimePermission() {
        return Build.VERSION.SDK_INT >= 33
                ? android.Manifest.permission.NEARBY_WIFI_DEVICES
                : android.Manifest.permission.ACCESS_FINE_LOCATION;
    }

    @SuppressWarnings("deprecation")
    public static void applyImmersive(Window window) {
        if (window == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController c = window.getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    public static int clampToScreenHeightDp(Context ctx, int valueDp) {
        float density = Math.max(1f, ctx.getResources().getDisplayMetrics().density);
        int screenDp = (int) (ctx.getResources().getDisplayMetrics().heightPixels / density);
        int max = Math.max(0, screenDp / 3);
        return Math.max(-max, Math.min(max, valueDp));
    }
}
