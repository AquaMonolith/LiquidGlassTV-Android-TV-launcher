package com.liquidglasstv.launcher.web;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Fail closed: only exact, conservative optional system-package IDs can open a change card. */
final class OptimizerPolicy {
    enum Group { RECOMMENDED, MANUAL, PROTECTED, USER }
    enum Action { DISABLE, RESTORE, UPDATES, UNINSTALL }
    private static final Set<String> RECOMMENDED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "com.google.android.feedback",
            "com.miui.tv.analytics",
            "com.xiaomi.statistic"
    )));
    private static final Set<String> PROTECTED = new HashSet<>(Arrays.asList(
            "android", "com.liquidglasstv.launcher", "top.jast.miracastreceiver",
            "com.google.android.katniss", "com.google.android.googlequicksearchbox",
            "com.google.android.gms", "com.google.android.gsf", "com.android.vending",
            "com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher",
            "com.google.android.tvrecommendations", "com.google.android.apps.mediashell",
            "com.google.android.marvin.talkback", "com.google.android.tts",
            "com.google.android.tungsten.setupwraith", "com.mitv.tvhome.atv",
            "com.xiaomi.mi_connect_service", "com.xiaomi.mitv.updateservice",
            "com.xiaomi.mitv.smartshare", "com.xiaomi.wfdsinkhelperservice"
    ));
    private static final String[] CRITICAL_PARTS = {
            "assistant", "voice", "speech", "remote", "bluetooth", "wifi", "wlan",
            "connectivity", "network", "launcher", "tvhome", "updat", "ota",
            "inputmethod", "keyboard", "accessibility", "talkback", "permission",
            "installer", "settings", "systemui", "setup", "devicepolicy", "keychain",
            "telephony", "providers", "security", "miracast", "cast", "mediashell",
            "wfd", "airplay", "shell", "playstore", "adb", "debug", "authenticator", "deviceadmin", "mdm"
    };
    private OptimizerPolicy() {}

    static boolean exactCandidate(String id) { return RECOMMENDED.contains(id); }

    static boolean validPackageId(String id) {
        return id != null && id.length() <= 240 && id.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    }

    /** User-installed, independently launchable, and no known protected role. Android still confirms removal. */
    static Group classifyUser(String id, boolean system, boolean dynamicallyProtected,
                              boolean checksComplete, boolean launchable) {
        if (system || !validPackageId(id) || exactCandidate(id) || dynamicallyProtected
                || !checksComplete || !launchable || protectedName(id)) return Group.PROTECTED;
        return Group.USER;
    }

    static Group classify(String id, boolean system, boolean dynamicallyProtected, boolean checksComplete) {
        if (!system || id == null || dynamicallyProtected || protectedName(id)) return Group.PROTECTED;
        if (exactCandidate(id)) return checksComplete ? Group.RECOMMENDED : Group.PROTECTED;
        return Group.MANUAL;
    }

    private static boolean protectedName(String id) {
        if (PROTECTED.contains(id)) return true;
        String lower = id.toLowerCase(Locale.ROOT);
        // Never offer a change for unknown platform packages either; these names are read-only.
        if (lower.startsWith("com.android.")) return true;
        for (String part : CRITICAL_PARTS) if (lower.contains(part)) return true;
        return false;
    }

    static Action action(String name) {
        if ("disable".equals(name)) return Action.DISABLE;
        if ("restore".equals(name)) return Action.RESTORE;
        if ("updates".equals(name)) return Action.UPDATES;
        if ("uninstall".equals(name)) return Action.UNINSTALL;
        throw new IllegalArgumentException("Invalid action");
    }

    static boolean mayOpen(Group group, Action action, boolean enabled, boolean disabledByUser,
                           boolean updatedSystemApp, boolean confirmed) {
        if (!confirmed) return false;
        if (group == Group.USER) return action == Action.UNINSTALL;
        if (group != Group.RECOMMENDED) return false;
        switch (action) {
            case DISABLE: return enabled;
            case RESTORE: return !enabled && disabledByUser;
            case UPDATES: return enabled && updatedSystemApp;
            default: return false;
        }
    }

    static String observedResult(Action action, boolean beforeEnabled, boolean afterEnabled,
                                 long beforeVersion, long afterVersion, boolean beforeUpdated, boolean afterUpdated) {
        if (action == Action.DISABLE && beforeEnabled && !afterEnabled) return "disabled_observed";
        if (action == Action.RESTORE && !beforeEnabled && afterEnabled) return "restored_observed";
        if (action == Action.UPDATES && (afterVersion < beforeVersion || beforeUpdated && !afterUpdated))
            return "updates_changed_observed";
        return beforeEnabled == afterEnabled && beforeVersion == afterVersion && beforeUpdated == afterUpdated
                ? "unchanged" : "other_change_observed";
    }
}
