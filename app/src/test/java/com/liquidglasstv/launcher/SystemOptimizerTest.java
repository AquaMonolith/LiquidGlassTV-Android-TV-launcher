package com.liquidglasstv.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public class SystemOptimizerTest {
    @Test public void visibleSuggestionsAreNotPermissionToDisable() {
        assertTrue(SystemOptimizer.isBloat("com.android.providers.contacts"));
        assertTrue(SystemOptimizer.isBloat("com.google.android.tvlauncher"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.android.providers.contacts"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.android.providers.calendar"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.google.android.tts"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.google.android.tvlauncher"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.google.android.marvin.talkback"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.android.systemui"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.user.app"));
        assertFalse(SystemOptimizer.canDisablePackageName("com.xiaomi.statistic;reboot"));
        assertTrue(SystemOptimizer.canDisablePackageName("com.xiaomi.statistic"));
    }

    @Test public void restoresRecordedOriginalRootState() {
        assertEquals("default-state", SystemOptimizer.restoreRootAction("root:0"));
        assertEquals("enable", SystemOptimizer.restoreRootAction("root:1"));
        assertEquals("enable", SystemOptimizer.restoreRootAction(""));
        assertNull(SystemOptimizer.restoreRootAction("owner"));
        assertNull(SystemOptimizer.restoreRootAction("root:2"));
        assertNull(SystemOptimizer.restoreRootAction(null));
    }
}
