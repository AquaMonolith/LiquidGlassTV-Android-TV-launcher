package com.liquidglasstv.launcher;

/** One order for remote-friendly TV navigation and related phone settings. */
enum SettingsSection {
    HOME(R.string.lgt_045, R.string.settings_home_subtitle, R.drawable.ic_tab_home),
    DOCK(R.string.lgt_041, R.string.settings_dock_subtitle, R.drawable.ic_tab_apps),
    APPEARANCE(R.string.settings_appearance, R.string.settings_appearance_subtitle, R.drawable.ic_tab_image),
    APPS(R.string.lgt_044, R.string.settings_apps_subtitle, R.drawable.ic_tab_apps),
    PERFORMANCE(R.string.performance_title, R.string.settings_performance_subtitle, R.drawable.ic_cc_memory),
    GENERAL(R.string.settings_general, R.string.settings_general_subtitle, R.drawable.ic_cc_settings),
    ABOUT(R.string.lgt_047, R.string.settings_about_subtitle, R.drawable.ic_tab_info);

    final int title, subtitle, icon;
    SettingsSection(int title, int subtitle, int icon) {
        this.title = title; this.subtitle = subtitle; this.icon = icon;
    }

    static SettingsSection at(int index) {
        SettingsSection[] sections = values();
        return index >= 0 && index < sections.length ? sections[index] : HOME;
    }
}
