package com.liquidglasstv.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public class SettingsSectionTest {
    @Test public void stableIntuitiveOrderWithDedicatedDock() {
        assertArrayEquals(new SettingsSection[]{
                SettingsSection.HOME, SettingsSection.DOCK, SettingsSection.APPEARANCE,
                SettingsSection.APPS, SettingsSection.PERFORMANCE, SettingsSection.GENERAL,
                SettingsSection.ABOUT}, SettingsSection.values());
        for (int i = 0; i < SettingsSection.values().length; i++) {
            SettingsSection s = SettingsSection.at(i);
            assertEquals(i, s.ordinal());
            assertNotEquals(0, s.title);
            assertNotEquals(0, s.subtitle);
            assertNotEquals(0, s.icon);
        }
        assertEquals(SettingsSection.HOME, SettingsSection.at(-1));
        assertEquals(SettingsSection.HOME, SettingsSection.at(99));
    }
}
