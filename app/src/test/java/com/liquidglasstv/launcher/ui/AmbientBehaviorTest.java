package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class AmbientBehaviorTest {
    @Test public void migratesExistingSelectionsWithoutChangingTheirBehavior() {
        assertEquals(AmbientBehavior.STATIC, AmbientBehavior.normalize("standard"));
        assertEquals(AmbientBehavior.ANIMATED, AmbientBehavior.normalize("oled"));
        assertEquals(AmbientBehavior.ANIMATED, AmbientBehavior.normalize("unknown"));
        assertFalse(AmbientBehavior.isAnimated("standard"));
        assertTrue(AmbientBehavior.isAnimated("oled"));
        assertTrue(AmbientBehavior.isAnimated("unknown"));
    }

    @Test public void defaultsSafelyForFreshOrUnrecognizedSavedModes() {
        for (Object old : new Object[] {null, "pending", "invalid", 1, true}) {
            assertEquals(AmbientBehavior.ANIMATED, AmbientBehavior.normalize(old));
            assertTrue(AmbientBehavior.isAnimated(old));
        }
    }

    @Test public void staticHasOnlySmallDiscreteBoundedPixelShift() {
        assertArrayEquals(new float[]{-12, -10},
                AmbientPosition.staticOffsets(720, 480, 360, 240, 0, 12, 10), 0.001f);
        assertArrayEquals(new float[]{-12, -10},
                AmbientPosition.staticOffsets(720, 480, 360, 240, 59999, 12, 10), 0.001f);
        assertArrayEquals(new float[]{0, -10},
                AmbientPosition.staticOffsets(720, 480, 360, 240, 60000, 12, 10), 0.001f);
        assertArrayEquals(new float[]{-2, -1},
                AmbientPosition.staticOffsets(100, 100, 96, 98, 0, 12, 10), 0.001f);
        assertArrayEquals(new float[]{0, 0},
                AmbientPosition.staticOffsets(0, 480, 360, 240, 0, 12, 10), 0.001f);
    }
}
