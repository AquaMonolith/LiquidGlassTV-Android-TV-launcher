package com.liquidglasstv.launcher;

import com.liquidglasstv.launcher.ui.VisualPreviewDraft;

/** Existing persisted home appearance keys and pure decisions shared by settings and live preview. */
final class HomeVisualSettings {
    private HomeVisualSettings() {}

    static final String KEY_CLOCK_24 = "clock_24";
    static final String KEY_CLOCK_SIZE = "clock_size_sp";
    static final String KEY_CLOCK_STYLE = "clock_style";
    static final String KEY_CLOCK_WEIGHT = "clock_weight";
    static final String KEY_CLOCK_X = "clock_pos_x_pct";
    static final String KEY_CLOCK_Y = "clock_pos_y_pct";
    static final String KEY_DOCK_LABELS = "dock_labels";
    static final String KEY_DOCK_SIZE = "dock_size_dp";
    static final String KEY_DOCK_X = "dock_pos_x_pct";
    static final String KEY_DOCK_Y = "dock_pos_y_pct";
    static final String KEY_GARLAND = "new_year_garland";
    static final String KEY_GLASS_ADAPTIVE = "glass_adaptive";
    static final String KEY_GLASS_OPACITY = "glass_opacity";
    static final String KEY_HOME_LAYOUT = "home_layout";
    static final String KEY_SHOW_CLOCK = "show_clock";
    static final String KEY_SHOW_CONTROL_PANEL = "show_control_panel";
    static final String KEY_SHOW_DATE = "show_date";
    static final String KEY_SHOW_GREETING = "show_greeting";
    static final String KEY_SHOW_WEATHER = "show_weather";
    static final String KEY_SHOW_WIFI = "show_wifi";
    static final String KEY_TREE = "new_year_tree";
    static final String KEY_WEATHER_SIZE = "weather_size_pct";
    static final String KEY_WEATHER_STYLE = "weather_style";
    static final String KEY_WEATHER_X = "weather_pos_x_pct";
    static final String KEY_WEATHER_Y_PERCENT = "weather_pos_y_pct";

    static final String PREVIEW_RESET_POSITIONS = "@reset_home_positions";

    static boolean isVerticalPosition(String key) {
        return KEY_CLOCK_Y.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key) || KEY_DOCK_Y.equals(key);
    }

    static boolean homePositionKey(String key) {
        return KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key) || KEY_WEATHER_X.equals(key)
                || KEY_WEATHER_Y_PERCENT.equals(key) || KEY_DOCK_X.equals(key) || KEY_DOCK_Y.equals(key);
    }

    static boolean isHomeVisualKey(String key) {
        return homePositionKey(key) || KEY_HOME_LAYOUT.equals(key) || KEY_CLOCK_STYLE.equals(key)
                || KEY_CLOCK_WEIGHT.equals(key) || KEY_CLOCK_SIZE.equals(key) || KEY_CLOCK_24.equals(key)
                || KEY_WEATHER_STYLE.equals(key) || KEY_WEATHER_SIZE.equals(key) || KEY_DOCK_SIZE.equals(key)
                || KEY_DOCK_LABELS.equals(key) || KEY_GLASS_OPACITY.equals(key)
                || KEY_GLASS_ADAPTIVE.equals(key) || KEY_SHOW_CLOCK.equals(key)
                || KEY_SHOW_GREETING.equals(key) || KEY_SHOW_DATE.equals(key)
                || KEY_SHOW_WEATHER.equals(key) || KEY_SHOW_WIFI.equals(key)
                || KEY_SHOW_CONTROL_PANEL.equals(key) || KEY_GARLAND.equals(key) || KEY_TREE.equals(key);
    }

    // A changed layout previews the same geometry that confirmation will persist.
    static boolean usesDefault(VisualPreviewDraft draft, String key) {
        boolean presetDefaults = draft.matches(KEY_HOME_LAYOUT) && draft.changed();
        boolean positionDefaults = presetDefaults
                || (draft.matches(PREVIEW_RESET_POSITIONS) && draft.changed());
        return (positionDefaults && homePositionKey(key))
                || (presetDefaults && (KEY_CLOCK_SIZE.equals(key) || KEY_DOCK_SIZE.equals(key)));
    }

}
