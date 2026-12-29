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
import android.provider.Settings;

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
 *   1. Только allowlist BLOAT — «отключить всё, что не в keep-листе» запрещено.
 *   2. Только системные пакеты (FLAG_SYSTEM). Пользовательские приложения не трогаем никогда.
 *   3. Только `pm disable-user --user 0` (обратимо). `pm uninstall` не используется вообще.
 *   4. Сначала plan() -> пользователь видит список -> только потом disable().
 *   5. Имя пакета валидируется SAFE_PKG перед подстановкой в команду.
 *   6. Есть device owner — работаем через DevicePolicyManager, без root.
 */
public final class SystemOptimizer {

    private static final String PREFS = "optimizer";
    private static final String KEY_DISABLED = "disabled_packages";

    /** Безопасный список: отключается по умолчанию (после подтверждения). */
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
            if (!SAFE_BLOAT.contains(pkg)) continue;                         // allowlist-only, safe by default
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0) continue;    // пользовательские — никогда
            if (PROTECTED.contains(pkg)) continue;
            if (!ai.enabled) continue;                                      // уже отключено
            if (HomeGuard.isHomePackage(ctx, pkg) && !HomeGuard.hasOtherHome(ctx, pkg)) continue;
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

    // ------------------------------------------------------------------ apply

    public enum Result {OK, NO_PRIVILEGE, FAILED}

    /** Отключение ровно того, что пришло в plan. Блокирующая — звать из фонового потока. */
    public static Result disable(Context ctx, List<Candidate> plan) {
        if (plan.isEmpty()) return Result.OK;

        HomeGuard.rememberCurrentHome(ctx);

        Set<String> done = new LinkedHashSet<>();
        if (isDeviceOwner(ctx)) {
            DevicePolicyManager dpm = ctx.getSystemService(DevicePolicyManager.class);
            if (dpm == null) return Result.FAILED;
            ComponentName admin = LauncherAdminReceiver.component(ctx);
            for (Candidate c : plan) {
                if (HomeGuard.isHomePackage(ctx, c.pkg) && !HomeGuard.hasOtherHome(ctx, c.pkg)) continue;
                try {
                    if (dpm.setApplicationHidden(admin, c.pkg, true)) done.add(c.pkg);
                } catch (SecurityException ignored) {
                    // пакет не скрылся — не считаем его отключённым
                }
            }
        } else if (hasRoot()) {
            for (Candidate c : plan) {
                if (!SAFE_PKG.matcher(c.pkg).matches()) continue;
                if (HomeGuard.isHomePackage(ctx, c.pkg) && !HomeGuard.hasOtherHome(ctx, c.pkg)) continue;
                if (RootShell.run("pm disable-user --user 0 " + c.pkg)) done.add(c.pkg);
            }
        } else {
            return Result.NO_PRIVILEGE;
        }

        saveDisabled(ctx, done, true);
        return done.size() == plan.size() ? Result.OK : Result.FAILED;
    }

    /** Возвращает ровно то, что было отключено, и ничего больше. */
    public static Result restore(Context ctx) {
        Set<String> pkgs = disabled(ctx);
        if (pkgs.isEmpty()) return Result.OK;

        Set<String> remaining = new LinkedHashSet<>(pkgs);
        if (isDeviceOwner(ctx)) {
            DevicePolicyManager dpm = ctx.getSystemService(DevicePolicyManager.class);
            if (dpm == null) return Result.FAILED;
            ComponentName admin = LauncherAdminReceiver.component(ctx);
            for (String pkg : pkgs) {
                try {
                    if (dpm.setApplicationHidden(admin, pkg, false)) remaining.remove(pkg);
                } catch (SecurityException ignored) {
                    // оставляем в списке — попробуем в следующий раз
                }
            }
        } else if (hasRoot()) {
            for (String pkg : pkgs) {
                if (!SAFE_PKG.matcher(pkg).matches()) continue;
                if (RootShell.run("pm enable --user 0 " + pkg)) remaining.remove(pkg);
            }
        } else {
            return Result.NO_PRIVILEGE;
        }

        Set<String> restored = new LinkedHashSet<>(pkgs);
        restored.removeAll(remaining);
        saveDisabled(ctx, restored, false);
        if (remaining.isEmpty()) HomeGuard.restorePreviousHome(ctx);
        return remaining.isEmpty() ? Result.OK : Result.FAILED;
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
        return isDeviceOwner(ctx) || hasRoot();
    }

    /** Используется оболочкой для скрытия списка лишних приложений (не отключения). */
    public static boolean isBloat(String pkg) {
        return pkg != null && (SAFE_BLOAT.contains(pkg) || RISKY_BLOAT.contains(pkg)) && !PROTECTED.contains(pkg);
    }

    // ------------------------------------------------------------------ animations

    /**
     * Возвращает true только если настройки реально записаны.
     * Settings.Global недоступны обычному приложению: нужен root или device owner.
     * false = привилегий нет; UI не должен показывать «анимации ускорены».
     */
    public static boolean applyAnimations(Context ctx) {
        if (ctx == null) return false;

        String[] keys = {
                Settings.Global.WINDOW_ANIMATION_SCALE,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                Settings.Global.ANIMATOR_DURATION_SCALE
        };

        if (RootShell.isRootUsable()) {
            for (String key : keys) {
                if (!RootShell.run("settings put global " + key + " 0.5")) return false;
            }
            return true;
        }

        if (Build.VERSION.SDK_INT >= 23) {
            DevicePolicyManager dpm = (DevicePolicyManager) ctx.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null && dpm.isDeviceOwnerApp(ctx.getPackageName())) {
                ComponentName admin = LauncherAdminReceiver.component(ctx);
                try {
                    for (String key : keys) {
                        dpm.setGlobalSetting(admin, key, "0.5");
                    }
                    return true;
                } catch (SecurityException | IllegalArgumentException e) {
                    return false;
                }
            }
        }
        return false;
    }

    /**
     * WRITE_SECURE_SETTINGS / Settings.Global нельзя запросить через системный экран
     * разрешений обычному приложению (только root, device owner или adb shell).
     * Оставлено возвращать null ради совместимости с существующими вызовами.
     */
    public static Intent writeSettingsPermissionIntent(Context ctx) {
        return null;
    }

    // ------------------------------------------------------------------ state

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Set<String> disabled(Context ctx) {
        Set<String> s = prefs(ctx).getStringSet(KEY_DISABLED, null);
        return s == null ? new LinkedHashSet<String>() : new LinkedHashSet<>(s);
    }

    private static void saveDisabled(Context ctx, Set<String> changed, boolean add) {
        Set<String> cur = disabled(ctx);
        if (add) cur.addAll(changed); else cur.removeAll(changed);
        prefs(ctx).edit().putStringSet(KEY_DISABLED, cur).apply();
    }
}
