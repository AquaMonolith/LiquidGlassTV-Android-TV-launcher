package com.liquidglasstv.launcher;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.UserManager;
import android.content.pm.ResolveInfo;

import com.liquidglasstv.launcher.compat.RootShell;
import com.liquidglasstv.launcher.system.HomeGuard;
import com.liquidglasstv.launcher.system.LauncherAdminReceiver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * «Оптимизация системы» (ревью, P0-1, P1-1, P2-1, D-10).
 *
 * Правила:
 *   1. Узкий allowlist для системного отключения, отдельный список для визуального скрытия.
 *   2. Только системные пакеты (FLAG_SYSTEM). Пользовательские приложения не трогаем никогда.
 *   3. Только `pm disable-user --user 0` (обратимо). `pm uninstall` не используется вообще.
 *   4. Сначала plan() -> пользователь видит список -> только потом disable().
 *   5. Имя пакета валидируется SAFE_PKG перед подстановкой в команду.
 *   6. Есть device owner — работаем через DevicePolicyManager, без root.
 */
public final class SystemOptimizer {

    private static final String PREFS = "optimizer";
    private static final String KEY_DISABLED = "disabled_packages";
    private static final String KEY_RECORD_PREFIX = "disabled_record_";

    /** Historical suggestions for hiding launcher icons; also used to authorize legacy restoration. */
    private static final Set<String> SAFE_BLOAT = new HashSet<>(Arrays.asList(
            "com.android.adservices.api",
            "com.android.federatedcompute.services",
            "com.android.nearby.halfsheet",
            "com.android.ondevicepersonalization.services",
            "com.android.printspooler",
            "com.android.providers.calendar",
            "com.android.providers.contacts",
            "com.android.providers.userdictionary",
            "com.android.sdksandbox",
            "com.google.android.feedback",
            "com.google.android.partnersetup",
            "com.google.android.syncadapters.calendar",
            "com.google.android.tts",
            "com.google.android.play.games",
            "com.google.android.youtube.tvmusic",
            "com.google.android.apps.tv.dreamx",
            "com.miui.tv.analytics",
            "com.xiaomi.statistic",
            "com.xiaomi.mimusic2",
            "com.xiaomi.mitv.mediaexplorer",
            "com.xiaomi.mi_connect_service",
            "com.xiaomi.tvqs.overseas.y24",
            "com.xiaomo.tv.milegal",
            "com.xm.webcontent",
            "com.mitv.gallery",
            "com.mitv.videoplayer",
            "com.andevapps.ontv",
            "com.cybercat.adbappcontrol.tv",
            "com.airreceiver.tv"
    ));

    /**
     * Рискованные пакеты: вендорские сервисы, HOME-лаунчеры, Cast/Assistant.
     * По умолчанию НЕ отключаются (ревью, D-10): только по осознанному выбору.
     */
    private static final Set<String> RISKY_BLOAT = new HashSet<>(Arrays.asList(
            "com.google.android.tvlauncher",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvrecommendations",
            "com.google.android.apps.mediashell",
            "com.google.android.katniss",
            "com.google.android.tungsten.setupwraith",
            "com.google.android.marvin.talkback",
            "com.xiaomi.mitv.updateservice",
            "com.xiaomi.android.tvsetup.partnercustomizer",
            "com.xiaomi.mitv.smartshare",
            "com.xiaomi.wfdsinkhelperservice",
            "com.mitv.tvhome.atv",
            "com.mitv.tvhome.michannel",
            "com.mitv.tvhome.mitvplus",
            "com.mitv.tvhome.oemtab"
    ));

    // Real system disable is deliberately narrower than visually hiding shortcuts.
    private static final Set<String> DISABLE_BLOAT = new HashSet<>(Arrays.asList(
            "com.google.android.feedback",
            "com.miui.tv.analytics",
            "com.xiaomi.statistic"
    ));

    /** То, что нельзя трогать, даже если оно случайно попало в BLOAT. */
    private static final Set<String> PROTECTED = new HashSet<>(Arrays.asList(
            "android",
            "com.liquidglasstv.launcher",
            "top.jast.miracastreceiver",
            "com.android.systemui",
            "com.android.tv.settings",
            "com.android.settings",
            "com.android.settings.intelligence",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.networkstack",
            "com.android.providers.settings",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.android.vending",
            "com.google.android.youtube.tv",
            "com.topjohnwu.magisk"
    ));

    /** Имя пакета Android. Всё, что не подходит под шаблон, в команду не попадает. */
    private static final Pattern SAFE_PKG = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");

    private SystemOptimizer() {
    }

    // ------------------------------------------------------------------ plan

    public static final class Candidate {
        public final String pkg;
        public final String label;

        Candidate(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }

        @Override
        public String toString() {
            return label + " (" + pkg + ")";
        }
    }

    /**
     * Чистая функция без побочных эффектов: ровно то, что будет отключено.
     * Вызывать в фоне (PackageManager не бесплатный). Показывать список пользователю
     * и спрашивать подтверждение до вызова disable().
     */
    public static List<Candidate> plan(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        List<PackageInfo> installed;
        if (Build.VERSION.SDK_INT >= 33) {
            installed = pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0));
        } else {
            installed = pm.getInstalledPackages(0);
        }
        List<Candidate> out = new ArrayList<>();
        for (PackageInfo pi : installed) {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null) continue;
            String pkg = pi.packageName;
            if (!canDisablePackageName(pkg)) continue;
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0 || !ai.enabled) continue;
            if (HomeGuard.isHomePackage(ctx, pkg) || disabled(ctx).contains(pkg)) continue;
            out.add(new Candidate(pkg, String.valueOf(ai.loadLabel(pm))));
        }
        Collections.sort(out, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    /** Actual launchable package IDs, regardless of the launcher's current visual filter. */
    public static List<Candidate> visualPlan(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Set<String> seen = new HashSet<>();
        List<Candidate> out = new ArrayList<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo resolved : pm.queryIntentActivities(query, 0)) {
                if (resolved.activityInfo == null) continue;
                String pkg = resolved.activityInfo.packageName;
                if (!isBloat(pkg) || !seen.add(pkg)) continue;
                CharSequence label = resolved.loadLabel(pm);
                out.add(new Candidate(pkg, label == null ? pkg : label.toString()));
            }
        }
        out.sort(Comparator.comparing(c -> c.label, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** Only entries owned by this optimizer's rollback journal, never arbitrary disabled apps. */
    public static List<Candidate> restorePlan(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        List<Candidate> out = new ArrayList<>();
        for (String pkg : disabled(ctx)) {
            if (!isLegacyRestorable(pkg)) continue;
            String label = pkg;
            try {
                label = String.valueOf(pm.getApplicationInfo(pkg,
                        PackageManager.MATCH_UNINSTALLED_PACKAGES).loadLabel(pm));
            } catch (PackageManager.NameNotFoundException ignored) {}
            out.add(new Candidate(pkg, label));
        }
        out.sort(Comparator.comparing(c -> c.label, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    static boolean canDisablePackageName(String pkg) {
        return pkg != null && SAFE_PKG.matcher(pkg).matches()
                && DISABLE_BLOAT.contains(pkg) && !PROTECTED.contains(pkg);
    }

    private static boolean isLegacyRestorable(String pkg) {
        return pkg != null && SAFE_PKG.matcher(pkg).matches()
                && SAFE_BLOAT.contains(pkg) && !PROTECTED.contains(pkg);
    }

    // ------------------------------------------------------------------ apply

    public enum Result {OK, NO_PRIVILEGE, FAILED}

    /** Recheck the authorized package list immediately before changing its state. */
    public static synchronized Result disable(Context ctx, List<Candidate> selected) {
        if (selected.isEmpty()) return Result.OK;
        boolean owner = isDeviceOwner(ctx);
        boolean root = !owner && hasSystemUserRoot(ctx);
        if (!owner && !root) return Result.NO_PRIVILEGE;
        PackageManager pm = ctx.getPackageManager();
        DevicePolicyManager dpm = owner ? ctx.getSystemService(DevicePolicyManager.class) : null;
        ComponentName admin = owner ? LauncherAdminReceiver.component(ctx) : null;
        if (owner && dpm == null) return Result.FAILED;
        int done = 0;
        for (Candidate c : selected) {
            String pkg = c.pkg;
            if (!canDisablePackageName(pkg) || disabled(ctx).contains(pkg)) continue;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (!ai.enabled || (ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0
                        || HomeGuard.isHomePackage(ctx, pkg)) continue;
                if (owner) {
                    if (dpm.isApplicationHidden(admin, pkg)) continue;
                    if (!recordBeforeChange(ctx, pkg, "owner")) continue;
                    if (dpm.setApplicationHidden(admin, pkg, true)) done++;
                    // Keep the journal even if outcome is ambiguous; restoration is idempotent.
                } else {
                    int prior = pm.getApplicationEnabledSetting(pkg);
                    if (prior != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                            && prior != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) continue;
                    if (!recordBeforeChange(ctx, pkg, "root:" + prior)) continue;
                    if (RootShell.run("pm disable-user --user 0 " + pkg)) done++;
                }
            } catch (RuntimeException | PackageManager.NameNotFoundException ignored) {
                // Leave the journal on uncertain failure for explicit recovery.
            }
        }
        return done == selected.size() ? Result.OK : Result.FAILED;
    }

    /** Restore only selected, journaled packages; never silently change the default HOME app. */
    public static synchronized Result restore(Context ctx, List<Candidate> selected) {
        if (selected.isEmpty()) return Result.OK;
        PackageManager pm = ctx.getPackageManager();
        boolean owner = isDeviceOwner(ctx);
        DevicePolicyManager dpm = owner ? ctx.getSystemService(DevicePolicyManager.class) : null;
        ComponentName admin = owner ? LauncherAdminReceiver.component(ctx) : null;
        Boolean root = null; // Probe only when a root restoration is actually needed.
        boolean noPrivilege = false;
        int done = 0;
        for (Candidate c : selected) {
            String pkg = c.pkg;
            if (!isLegacyRestorable(pkg) || !disabled(ctx).contains(pkg)) continue;
            String method = prefs(ctx).getString(KEY_RECORD_PREFIX + pkg, "");
            try {
                boolean restored = false;
                if ("owner".equals(method)) {
                    if (dpm == null) { noPrivilege = true; continue; }
                    restored = !dpm.isApplicationHidden(admin, pkg)
                            || dpm.setApplicationHidden(admin, pkg, false);
                } else if (method.startsWith("root:") || method.isEmpty()) {
                    // Legacy records contain only IDs. An owner-hidden legacy item can still be recovered.
                    if (method.isEmpty() && dpm != null && dpm.isApplicationHidden(admin, pkg)) {
                        restored = dpm.setApplicationHidden(admin, pkg, false);
                    } else {
                        int current = pm.getApplicationEnabledSetting(pkg);
                        int prior = "root:0".equals(method)
                                ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                                : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
                        if (!method.isEmpty() && !"root:0".equals(method) && !"root:1".equals(method)) continue;
                        if (current == prior || (method.isEmpty()
                                && current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)) {
                            restored = pm.getApplicationInfo(pkg, 0).enabled;
                        } else if (current == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER) {
                            if (root == null) root = hasSystemUserRoot(ctx);
                            if (!root) { noPrivilege = true; continue; }
                            String action = restoreRootAction(method);
                            restored = action != null && RootShell.run("pm " + action + " --user 0 " + pkg);
                        }
                        // A different disabled state may have been set externally: do not override it.
                    }
                }
                if (restored && forgetRecord(ctx, pkg)) done++;
            } catch (RuntimeException | PackageManager.NameNotFoundException ignored) {
                // Retain original record; restoration can be retried later.
            }
        }
        return done == selected.size() ? Result.OK : noPrivilege && done == 0 ? Result.NO_PRIVILEGE : Result.FAILED;
    }

    static String restoreRootAction(String method) {
        if ("root:0".equals(method)) return "default-state";
        if ("root:1".equals(method) || "".equals(method)) return "enable";
        return null;
    }

    private static boolean recordBeforeChange(Context ctx, String pkg, String method) {
        Set<String> cur = disabled(ctx);
        cur.add(pkg);
        // Durable rollback record before the privileged mutation, including the original method/state.
        return prefs(ctx).edit().putStringSet(KEY_DISABLED, cur)
                .putString(KEY_RECORD_PREFIX + pkg, method).commit();
    }

    private static boolean forgetRecord(Context ctx, String pkg) {
        Set<String> cur = disabled(ctx);
        cur.remove(pkg);
        return prefs(ctx).edit().putStringSet(KEY_DISABLED, cur)
                .remove(KEY_RECORD_PREFIX + pkg).commit();
    }

    // ------------------------------------------------------------------ privileges

    public static boolean hasRoot() {
        return RootShell.isRootUsable();
    }

    public static boolean isDeviceOwner(Context ctx) {
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) ctx.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return dpm != null && dpm.isDeviceOwnerApp(ctx.getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean canDisableSystemApps(Context ctx) {
        return isDeviceOwner(ctx) || hasSystemUserRoot(ctx);
    }

    private static boolean hasSystemUserRoot(Context ctx) {
        UserManager users = ctx.getSystemService(UserManager.class);
        return users != null && users.isSystemUser() && hasRoot();
    }

    /** Используется оболочкой для скрытия списка лишних приложений (не отключения). */
    public static boolean isBloat(String pkg) {
        return pkg != null && (SAFE_BLOAT.contains(pkg) || RISKY_BLOAT.contains(pkg)) && !PROTECTED.contains(pkg);
    }

    // ------------------------------------------------------------------ state

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Set<String> disabled(Context ctx) {
        Set<String> s = prefs(ctx).getStringSet(KEY_DISABLED, null);
        return s == null ? new LinkedHashSet<String>() : new LinkedHashSet<>(s);
    }

}
