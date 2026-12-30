package com.liquidglasstv.launcher.web;
import org.junit.Test;
import static org.junit.Assert.*;

public class OptimizerPolicyTest {
    @Test public void exactConservativeAllowlistOnly() {
        for (String id : new String[]{"com.google.android.feedback","com.miui.tv.analytics","com.xiaomi.statistic"}) {
            assertTrue(OptimizerPolicy.exactCandidate(id));
            assertEquals(OptimizerPolicy.Group.RECOMMENDED, OptimizerPolicy.classify(id,true,false,true));
            assertEquals(OptimizerPolicy.Group.PROTECTED, OptimizerPolicy.classify(id,true,true,true));
            assertEquals(OptimizerPolicy.Group.PROTECTED, OptimizerPolicy.classify(id,true,false,false));
            assertEquals(OptimizerPolicy.Group.PROTECTED, OptimizerPolicy.classify(id,false,false,true));
        }
        for (String id : new String[]{"com.xiaomi.statistic;reboot","com.xiaomi.statistic.other","com.user.app",
                "com.google.android.katniss","com.google.android.gms","com.android.vending",
                "com.google.android.googlequicksearchbox","com.google.android.marvin.talkback",
                "com.google.android.tvlauncher","com.xiaomi.mitv.updateservice","com.vendor.tv.remote",
                "com.vendor.bluetooth","com.vendor.wifi","com.android.packageinstaller","com.vendor.inputmethod"}) {
            assertFalse(OptimizerPolicy.exactCandidate(id));
            assertNotEquals(OptimizerPolicy.Group.RECOMMENDED,OptimizerPolicy.classify(id,true,false,true));
        }
        assertEquals(OptimizerPolicy.Group.MANUAL,OptimizerPolicy.classify("com.vendor.unknown",true,false,true));
    }

    @Test public void actionRequiresConfirmationAndMatchingActualState() {
        for (OptimizerPolicy.Group group : new OptimizerPolicy.Group[]{OptimizerPolicy.Group.MANUAL,OptimizerPolicy.Group.PROTECTED})
            for (OptimizerPolicy.Action action : OptimizerPolicy.Action.values())
                assertFalse(OptimizerPolicy.mayOpen(group,action,true,false,true,true));
        OptimizerPolicy.Group rec = OptimizerPolicy.Group.RECOMMENDED;
        assertFalse(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.DISABLE,true,false,false,false));
        assertTrue(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.DISABLE,true,false,false,true));
        assertFalse(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.DISABLE,false,true,false,true));
        assertTrue(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.RESTORE,false,true,false,true));
        assertFalse(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.RESTORE,false,false,false,true));
        assertFalse(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.UPDATES,true,false,false,true));
        assertTrue(OptimizerPolicy.mayOpen(rec,OptimizerPolicy.Action.UPDATES,true,false,true,true));
    }

    @Test public void cardOpenNeverMeansOptimizationSucceeded() {
        assertEquals("unchanged",OptimizerPolicy.observedResult(OptimizerPolicy.Action.DISABLE,true,true,10,10,false,false));
        assertEquals("disabled_observed",OptimizerPolicy.observedResult(OptimizerPolicy.Action.DISABLE,true,false,10,10,false,false));
        assertEquals("restored_observed",OptimizerPolicy.observedResult(OptimizerPolicy.Action.RESTORE,false,true,10,10,false,false));
        assertEquals("updates_changed_observed",OptimizerPolicy.observedResult(OptimizerPolicy.Action.UPDATES,true,true,10,8,true,false));
        assertEquals("other_change_observed",OptimizerPolicy.observedResult(OptimizerPolicy.Action.DISABLE,true,true,10,11,true,true));
    }
}
