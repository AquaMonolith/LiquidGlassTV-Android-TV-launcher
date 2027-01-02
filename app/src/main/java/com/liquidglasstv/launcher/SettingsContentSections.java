package com.liquidglasstv.launcher;

import static com.liquidglasstv.launcher.HomeVisualSettings.*;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.widget.LinearLayout;

import com.liquidglasstv.launcher.system.MediaHistoryStore;
import com.liquidglasstv.launcher.system.MediaIslandListener;
import com.liquidglasstv.launcher.ui.AmbientBehavior;

import java.util.Set;

/** Builds the contents of the TV settings panel sections. */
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
        int companionStatus = host.companionStatusText();
        host.settingsRow(group, host.getString(R.string.companion_title),
                host.getString(companionStatus), R.drawable.ic_cc_updates, true,
                dialog, installCompanion);
        host.settingsRow(group, host.getString(R.string.about_licenses), null,
                R.drawable.ic_tab_info, true, dialog, host::showLicenseNotices);
    }
    static void renderHome(MainActivity host, LinearLayout content, AlertDialog dialog,
                           int clockDefault, int clockMin, int clockMax, String weatherLocation,
                           Runnable changeLayout, Runnable resetPositions, Runnable changeClockStyle,
                           Runnable updateLayout, Runnable changeWeatherStyle, Runnable showWeather,
                           Runnable openMediaPermission, Runnable showMediaHistory, Runnable clearHistory,
                           Runnable showMediaDiagnostics) {
        LinearLayout layout = host.settingsGroup(content, host.getString(R.string.home_layout_title));
        host.settingsStringChooser(layout, host.getString(R.string.home_layout_title), KEY_HOME_LAYOUT, "cinematic",
                new String[]{"cinematic", "control_center", "islands", "classic", "compact", "focus"},
                new String[]{host.getString(R.string.home_layout_cinematic), host.getString(R.string.home_layout_control_center),
                    host.getString(R.string.home_layout_islands), host.getString(R.string.home_layout_classic),
                    host.getString(R.string.home_layout_compact), host.getString(R.string.home_layout_focus)},
                changeLayout);
        host.settingsNote(layout, host.getString(R.string.settings_position_hint));
        host.settingsResetHomePositions(layout, resetPositions);

        LinearLayout gc = host.settingsGroup(content, host.getString(R.string.lgt_076));
        host.settingsSwitch(gc, host.getString(R.string.lgt_077), R.drawable.ic_tab_clock, KEY_SHOW_CLOCK, true);
        host.settingsSwitch(gc, host.getString(R.string.lgt_078), R.drawable.ic_tab_clock, KEY_SHOW_DATE, true);
        host.settingsSwitch(gc, host.getString(R.string.lgt_079), R.drawable.ic_tab_clock, KEY_SHOW_GREETING, true);
        host.settingsSwitch(gc, host.getString(R.string.clock_format_24), R.drawable.ic_tab_clock, KEY_CLOCK_24, true);
        host.settingsStringChooser(gc, host.getString(R.string.clock_style_title), KEY_CLOCK_STYLE, "classic",
                new String[]{"classic", "minimal", "cinematic", "compact"},
                new String[]{host.getString(R.string.clock_classic), host.getString(R.string.clock_minimal),
                    host.getString(R.string.clock_cinematic), host.getString(R.string.clock_compact)},
                changeClockStyle);
        host.settingsChooser(gc, host.getString(R.string.lgt_082), KEY_CLOCK_WEIGHT, Typeface.BOLD,
                new int[]{Typeface.NORMAL, Typeface.BOLD},
                new String[]{host.getString(R.string.lgt_083), host.getString(R.string.lgt_084)});
        host.settingsSizeChooser(gc, host.getString(R.string.lgt_080),
                KEY_CLOCK_SIZE, clockDefault, clockMin, clockMax, updateLayout);
        host.settingsPositionPair(gc, KEY_CLOCK_X, KEY_CLOCK_Y);

        LinearLayout gw = host.settingsGroup(content, host.getString(R.string.lgt_040));
        host.settingsSwitch(gw, host.getString(R.string.lgt_069), R.drawable.ic_tab_clock, KEY_SHOW_WEATHER, true);
        host.settingsStringChooser(gw, host.getString(R.string.lgt_070), KEY_WEATHER_STYLE, "card",
                new String[]{"line", "card", "strip"},
                new String[]{host.getString(R.string.lgt_056), host.getString(R.string.lgt_058), host.getString(R.string.lgt_057)},
                changeWeatherStyle);
        host.settingsSizeChooser(gw, host.getString(R.string.lgt_071), KEY_WEATHER_SIZE,
                WeatherEffectPolicy.SIZE_DEFAULT, WeatherEffectPolicy.SIZE_MIN,
                WeatherEffectPolicy.SIZE_MAX, updateLayout);
        host.settingsPositionPair(gw, KEY_WEATHER_X, KEY_WEATHER_Y_PERCENT);
        host.settingsRow(gw, host.getString(R.string.lgt_074), weatherLocation,
                R.drawable.ic_tab_clock, true, dialog, showWeather);

        LinearLayout gv = host.settingsGroup(content, host.getString(R.string.settings_quick_controls));
        host.settingsSwitch(gv, host.getString(R.string.settings_wifi_shortcut), R.drawable.ic_tab_home, KEY_SHOW_WIFI, false);
        host.settingsSwitch(gv, host.getString(R.string.lgt_068), R.drawable.ic_tab_home, KEY_SHOW_CONTROL_PANEL, true);

        LinearLayout media = host.settingsGroup(content, host.getString(R.string.settings_media_island));
        boolean mediaAllowed = MediaIslandListener.hasNotificationAccess(host);
        host.settingsRow(media, host.getString(mediaAllowed ? R.string.di_media_access : R.string.di_grant_access),
                host.getString(mediaAllowed ? R.string.di_permission_on : R.string.di_permission_off),
                R.drawable.ic_cc_settings, true, dialog, openMediaPermission);
        host.settingsNote(media, host.getString(R.string.di_access_note));
        Set<String> historyApps = MediaHistoryStore.selected(host);
        host.settingsRow(media, host.getString(R.string.di_history_select),
                historyApps.isEmpty() ? host.getString(R.string.di_history_disabled)
                        : host.getString(R.string.di_history_count, historyApps.size()),
                R.drawable.ic_tab_apps, true, dialog, showMediaHistory);
        host.settingsNote(media, host.getString(R.string.di_history_description));
        if (MediaHistoryStore.read(host) != null || MediaHistoryStore.readOpened(host) != null) {
            host.settingsRow(media, host.getString(R.string.di_history_clear), null, 0, false, dialog, clearHistory);
        }
        host.settingsRow(media, host.getString(R.string.di_diag_title), null,
                R.drawable.ic_cc_settings, true, dialog, showMediaDiagnostics);
    }

    static void renderDock(MainActivity host, LinearLayout content, AlertDialog dialog,
                           String favoritesLabel, int defaultSize, int minimumSize, int maximumSize,
                           Runnable showFavorites, Runnable updateDock) {
        LinearLayout group = host.settingsGroup(content, host.getString(R.string.lgt_041));
        host.settingsRow(group, host.getString(R.string.lgt_059), favoritesLabel,
                R.drawable.ic_tab_apps, true, dialog, showFavorites);
        host.settingsSizeChooser(group, host.getString(R.string.lgt_086), KEY_DOCK_SIZE,
                defaultSize, minimumSize, maximumSize, updateDock);
        host.settingsPositionPair(group, KEY_DOCK_X, KEY_DOCK_Y);
        host.settingsBoolChooser(group, host.getString(R.string.lgt_088), KEY_DOCK_LABELS,
                new String[]{host.getString(R.string.lgt_089), host.getString(R.string.lgt_090)});
    }

    static void renderAppearance(MainActivity host, LinearLayout content, AlertDialog dialog,
                                 int wallpaperCount, String slideshowCount, Runnable applyGlass,
                                 Runnable openWallpapers, Runnable scheduleSlideshow,
                                 Runnable openSlideshowPicker) {
        LinearLayout glass = host.settingsGroup(content, host.getString(R.string.glass_title));
        host.settingsSwitch(glass, host.getString(R.string.glass_adaptive),
                R.drawable.ic_tab_image, KEY_GLASS_ADAPTIVE, true);
        host.settingsStepper(glass, host.getString(R.string.glass_opacity), "%",
                KEY_GLASS_OPACITY, 78, 0, 100, 5, applyGlass);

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
                R.drawable.ic_tab_home, KEY_GARLAND, true);
        host.settingsSwitch(effects, host.getString(R.string.lgt_093),
                R.drawable.ic_tab_home, KEY_TREE, true);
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
        host.settingsStringChooser(screensaver, host.getString(R.string.ambient_behavior_title),
                MainActivity.KEY_AMBIENT_BEHAVIOR, AmbientBehavior.ANIMATED,
                new String[]{AmbientBehavior.STATIC, AmbientBehavior.ANIMATED},
                host.remoteStrings(R.string.ambient_behavior_static, R.string.ambient_behavior_animated),
                scheduleAmbient);
        host.settingsNote(screensaver, host.getString(R.string.ambient_behavior_explanation));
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
        if (BuildConfig.LIQUID_CAST_PREVIEW) {
            host.settingsRow(general, host.getString(R.string.liquidcast_title),
                    host.getString(R.string.liquidcast_preview), R.drawable.ic_cc_airplay,
                    true, dialog, host::showLiquidCastPreview);
        } else {
            host.settingsRow(general, host.getString(R.string.lgt_107), receiverName,
                    R.drawable.ic_cc_airplay, true, dialog, showReceiverName);
        }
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
