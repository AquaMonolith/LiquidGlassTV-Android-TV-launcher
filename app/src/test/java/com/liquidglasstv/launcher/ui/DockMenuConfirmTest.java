package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockMenuConfirmTest {
    @Test public void heldTriggerCannotActivateAnyMenuAction() {
        DockMenuConfirm guard = new DockMenuConfirm();
        guard.down(100, 1);
        guard.down(100, 2);
        assertFalse(guard.up(100, false));
        assertFalse(guard.up(100, false));
    }

    @Test public void freshPressConfirmsExactlyOnceEvenWhenRepeated() {
        DockMenuConfirm guard = new DockMenuConfirm();
        guard.down(200, 0);
        guard.down(200, 1);
        assertTrue(guard.up(200, false));
        assertFalse(guard.up(200, false));
        guard.down(300, 0);
        assertTrue(guard.up(300, false));
    }

    @Test public void canceledOrMismatchedPressNeverConfirms() {
        DockMenuConfirm guard = new DockMenuConfirm();
        guard.down(100, 0);
        assertFalse(guard.up(200, false));
        guard.down(200, 0);
        assertFalse(guard.up(200, true));
        assertFalse(guard.up(200, false));
    }
}
