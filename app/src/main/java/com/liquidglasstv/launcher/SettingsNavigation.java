package com.liquidglasstv.launcher;

/** Shared selected section state for the launcher settings surfaces. */
final class SettingsNavigation {
    private int currentIndex = SettingsSection.HOME.ordinal();

    int currentIndex() {
        return currentIndex;
    }

    void select(int index) {
        currentIndex = SettingsSection.at(index).ordinal();
    }
}
