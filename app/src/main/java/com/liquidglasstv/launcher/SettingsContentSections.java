package com.liquidglasstv.launcher;

import android.app.AlertDialog;

import com.liquidglasstv.launcher.update.CompanionBridge;
import android.widget.LinearLayout;

/** Builds app management and about sections for the TV settings panel. */
final class SettingsContentSections {
    private SettingsContentSections() {}

    static void renderApps(MainActivity host, LinearLayout content, AlertDialog dialog,
                           String sortLabel, boolean hasHiddenApps, String hiddenCount,
                           Runnable openApps, Runnable changeSort, Runnable manageApps,
                           Runnable restoreHiddenApps) {
        LinearLayout group = host.settingsGroup(content, host.getString(R.string.lgt_044));
        host.settingsRow(group, host.getString(R.string.lgt_064), null,
                R.drawable.ic_tab_apps, true, dialog, openApps);
        host.settingsRow(group, host.getString(R.string.lgt_061), sortLabel,
                R.drawable.ic_tab_apps, true, dialog, changeSort);
        host.settingsRow(group, host.getString(R.string.lgt_065), null,
                R.drawable.ic_tab_apps, true, dialog, manageApps);
        if (hasHiddenApps) {
            host.settingsRow(group, host.getString(R.string.settings_restore_hidden), hiddenCount,
                    R.drawable.ic_tab_apps, true, dialog, restoreHiddenApps);
        }
    }

    static void renderAbout(MainActivity host, LinearLayout content, AlertDialog dialog,
                            String appVersion, Runnable showBrand, Runnable showQr,
                            Runnable checkUpdates, Runnable installCompanion) {
        LinearLayout group = host.settingsGroup(content, host.getString(R.string.lgt_105));
        host.settingsRow(group, host.getString(R.string.lgt_106), appVersion,
                R.drawable.ic_tab_info, false, dialog, showBrand);
        host.settingsRow(group, host.getString(R.string.lgt_108), host.getString(R.string.lgt_109),
                R.drawable.ic_tab_info, true, dialog, showQr);
        host.settingsRow(group, host.getString(R.string.check_update), null,
                R.drawable.ic_cc_updates, false, dialog, checkUpdates);
        int companionStatus = CompanionBridge.available(host) ? R.string.companion_installed
                : CompanionBridge.installedTrusted(host) ? R.string.companion_incompatible
                : R.string.companion_missing;
        host.settingsRow(group, host.getString(R.string.companion_title),
                host.getString(companionStatus), R.drawable.ic_cc_updates, true,
                dialog, installCompanion);
    }
}
