package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.liquidglasstv.launcher.ui.ControlCenterMotion.Motion.*;

public class ControlCenterCaptionTest {
    @Test public void visibleTextTilesNeverRepeatTheirDescription() {
        for (ControlCenterMotion.Motion motion : new ControlCenterMotion.Motion[]{CAPSULE, WIFI, BLUETOOTH, SOUND, LAUNCHER, SLEEP}) {
            assertFalse(motion.name(), ControlCenterCaption.showFor(motion));
        }
    }

    @Test public void allFiveIconOnlyControlsKeepUsefulCaptions() {
        for (ControlCenterMotion.Motion motion : new ControlCenterMotion.Motion[]{GEAR, MEMORY, CHANNELS, UPDATE, AIRPLAY}) {
            assertTrue(motion.name(), ControlCenterCaption.showFor(motion));
        }
        assertEquals("Обновления · Проверить", ControlCenterCaption.text("Обновления", "Проверить"));
        assertEquals("Системные настройки", ControlCenterCaption.text("Системные настройки", null));
    }
}
