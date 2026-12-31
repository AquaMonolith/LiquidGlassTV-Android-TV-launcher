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
    static void renderDock(MainActivity host, LinearLayout content, AlertDialog dialog,
                           String favoritesLabel, int defaultSize, int minimumSize, int maximumSize,
                           Runnable showFavorites, Runnable updateDock) {
        LinearLayout group = host.settingsGroup(content, host.getString(R.string.lgt_041));
        host.settingsRow(group, host.getString(R.string.lgt_059), favoritesLabel,
                R.drawable.ic_tab_apps, true, dialog, showFavorites);
        host.settingsSizeChooser(group, host.getString(R.string.lgt_086), MainActivity.KEY_DOCK_SIZE,
                defaultSize, minimumSize, maximumSize, updateDock);
        host.settingsPositionPair(group, MainActivity.KEY_DOCK_X, MainActivity.KEY_DOCK_Y);
        host.settingsBoolChooser(group, host.getString(R.string.lgt_088), MainActivity.KEY_DOCK_LABELS,
                new String[]{host.getString(R.string.lgt_089), host.getString(R.string.lgt_090)});
    }

    static void renderAppearance(MainActivity host, LinearLayout content, AlertDialog dialog,
                                 int wallpaperCount, String slideshowCount, Runnable applyGlass,
                                 Runnable openWallpapers, Runnable scheduleSlideshow,
                                 Runnable openSlideshowPicker) {
        LinearLayout glass = host.settingsGroup(content, host.getString(R.string.glass_title));
        host.settingsSwitch(glass, host.getString(R.string.glass_adaptive),
                R.drawable.ic_tab_image, MainActivity.KEY_GLASS_ADAPTIVE, true);
        host.settingsStepper(glass, host.getString(R.string.glass_opacity), "%",
                MainActivity.KEY_GLASS_OPACITY, 78, 0, 100, 5, applyGlass);

        LinearLayout wallpapers = host.settingsGroup(content, host.getString(R.string.lgt_099));
        host.settingsRow(wallpapers, host.getString(R.string.lgt_100), String.valueOf(wallpaperCount),
                R.drawable.ic_tab_image, true, dialog, openWallpapers);

        LinearLayout slideshow = host.settingsGroup(content, host.getString(R.string.lgt_102));
        host.settingsSwitch(slideshow, host.getString(R.string.lgt_103),
                R.drawable.ic_tab_image, MainActivity.KEY_SLIDESHOW, false);
        String[] intervals = host.getResources().getStringArray(R.array.slideshow_intervals);
        int[] intervalValues = new int[intervals.length];
        for (int i = 0; i < intervals.length; i++) intervalValues[i] = i;
        host.settingsChooser(slideshow, host.getString(R.string.lgt_104),
                MainActivity.KEY_SLIDESHOW_INTERVAL, 1, intervalValues, intervals, scheduleSlideshow);
        host.settingsRow(slideshow, host.getString(R.string.slideshow_pick), slideshowCount,
                R.drawable.ic_tab_image, true, dialog, openSlideshowPicker);

        LinearLayout effects = host.settingsGroup(content, host.getString(R.string.lgt_091));
        host.settingsSwitch(effects, host.getString(R.string.lgt_092),
                R.drawable.ic_tab_home, MainActivity.KEY_GARLAND, true);
        host.settingsSwitch(effects, host.getString(R.string.lgt_093),
                R.drawable.ic_tab_home, MainActivity.KEY_TREE, true);
    }

    static void renderPerformance(MainActivity host, LinearLayout content, AlertDialog dialog,
                                  Runnable applyGraphicsMode, Runnable openOptimizer) {
        LinearLayout performance = host.settingsGroup(content, host.getString(R.string.performance_title));
        host.settingsStringChooser(performance, host.getString(R.string.performance_mode),
                MainActivity.KEY_PERFORMANCE_MODE, "balanced",
                new String[]{"lite", "balanced", "ultra"},
                host.remoteStrings(R.string.performance_lite,
                        R.string.performance_balanced, R.string.performance_ultra),
                applyGraphicsMode);
        host.settingsRow(performance, host.getString(R.string.phone_optimizer_title), null,
                R.drawable.ic_cc_memory, true, dialog, openOptimizer);
    }

    static void renderGeneral(MainActivity host, LinearLayout content, AlertDialog dialog,
                              String screensaverDelay, boolean webSettingsActive,
                              String receiverName, Runnable scheduleAmbient, Runnable showDelay,
                              Runnable showWebSettings, Runnable changeLanguage, Runnable showReceiverName,
                              Runnable openAppDetails, Runnable backupSettings, Runnable restoreSettings) {
        LinearLayout screensaver = host.settingsGroup(content, host.getString(R.string.settings_screensaver));
        host.settingsSwitch(screensaver, host.getString(R.string.settings_screensaver),
                R.drawable.ic_tab_clock, MainActivity.KEY_AMBIENT, true);
        host.settingsStringChooser(screensaver, host.getString(R.string.display_type_title),
                MainActivity.KEY_DISPLAY_TYPE, "standard",
                new String[]{"standard", "oled", "unknown"},
                new String[]{host.getString(R.string.settings_display_standard),
                        host.getString(R.string.settings_display_oled),
                        host.getString(R.string.settings_display_unknown)}, scheduleAmbient);
        host.settingsNote(screensaver, host.getString(R.string.settings_display_explanation));
        host.settingsRow(screensaver, host.getString(R.string.settings_screensaver_delay),
                screensaverDelay, R.drawable.ic_tab_clock, true, dialog, showDelay);
        host.settingsSwitch(screensaver, host.getString(R.string.lgt_095),
                R.drawable.ic_tab_home, MainActivity.KEY_NIGHT_DIM, false);

        LinearLayout general = host.settingsGroup(content, host.getString(R.string.settings_general));
        host.settingsRow(general, host.getString(R.string.web_settings),
                webSettingsActive ? host.getString(R.string.web_active) : null,
                R.drawable.ic_tab_home, true, dialog, showWebSettings);
        host.settingsStringChooser(general, host.getString(R.string.lang_title),
                MainActivity.KEY_LANG, "system",
                new String[]{"system", "ru", "en"},
                new String[]{host.getString(R.string.lang_system), host.getString(R.string.lang_ru),
                        host.getString(R.string.lang_en)}, changeLanguage);
        host.settingsRow(general, host.getString(R.string.lgt_107), receiverName,
                R.drawable.ic_cc_airplay, true, dialog, showReceiverName);
        host.settingsRow(general, host.getString(R.string.lgt_110), null,
                R.drawable.ic_cc_settings, true, dialog, openAppDetails);

        LinearLayout data = host.settingsGroup(content, host.getString(R.string.settings_data));
        host.settingsNote(data, host.getString(R.string.auto_backup_note));
        host.settingsRow(data, host.getString(R.string.settings_backup), null,
                R.drawable.ic_tab_info, false, dialog, backupSettings);
        host.settingsRow(data, host.getString(R.string.settings_restore), null,
                R.drawable.ic_tab_info, false, dialog, restoreSettings);
    }

}
