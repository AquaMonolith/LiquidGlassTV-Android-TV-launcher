package com.liquidglasstv.launcher.system;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.liquidglasstv.launcher.compat.RootShell;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Защита домашнего экрана (home guard): не отключать последний HOME-провайдер,
 * помнить прежний домашний экран и возвращать его при restore.
 */
public final class HomeGuard {

    private static final String PREFS = "optimizer";
    private static final String KEY_PREVIOUS_HOME = "previous_home";

    private static final Pattern SAFE_COMPONENT = Pattern.compile("[A-Za-z][A-Za-z0-9_.]*(\\.[A-Za-z0-9_]+)+/[A-Za-z0-9_.$]+");

    private HomeGuard() {
    }

    public static boolean isHomePackage(Context ctx, String pkg) {
        for (ResolveInfo ri : homeProviders(ctx)) {
            if (ri.activityInfo != null && pkg.equals(ri.activityInfo.packageName)) return true;
        }
        return false;
    }

    public static boolean hasOtherHome(Context ctx, String pkg) {
        for (ResolveInfo ri : homeProviders(ctx)) {
            if (ri.activityInfo == null || ri.activityInfo.applicationInfo == null) continue;
            if (pkg.equals(ri.activityInfo.packageName)) continue;
            if (ri.activityInfo.enabled && ri.activityInfo.applicationInfo.enabled) return true;
        }
        return false;
    }

    public static ComponentName currentHome(Context ctx) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo ri = ctx.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        if (ri == null || ri.activityInfo == null) return null;
        return new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
    }

    public static void rememberCurrentHome(Context ctx) {
        ComponentName cur = currentHome(ctx);
        if (cur == null) return;
        SharedPreferences p = prefs(ctx);
        if (p.getString(KEY_PREVIOUS_HOME, null) == null) {
            p.edit().putString(KEY_PREVIOUS_HOME, cur.flattenToString()).apply();
        }
    }

    public static boolean restorePreviousHome(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String flat = p.getString(KEY_PREVIOUS_HOME, null);
        if (flat == null) return false;
        if (!SAFE_COMPONENT.matcher(flat).matches()) {
            p.edit().remove(KEY_PREVIOUS_HOME).apply();
            return false;
        }
        boolean ok = RootShell.run("pm set-home-activity " + flat);
        if (ok) p.edit().remove(KEY_PREVIOUS_HOME).apply();
        return ok;
    }

    private static List<ResolveInfo> homeProviders(Context ctx) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        return ctx.getPackageManager().queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
