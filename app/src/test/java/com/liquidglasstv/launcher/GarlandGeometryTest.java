package com.liquidglasstv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;

public class GarlandGeometryTest {
    @Test public void lampCountScalesWithoutUnlimitedOverdraw() {
        assertEquals(1, GarlandGeometry.lampCount(40));
        assertEquals(20, GarlandGeometry.lampCount(960));
        assertEquals(40, GarlandGeometry.lampCount(1920));
        assertEquals(42, GarlandGeometry.lampCount(3840));
    }

    @Test public void irregularOutlineAndAllLampGlowsFitWithinTrim() {
        float min = 100f, max = 0f;
        for (int i = 0; i <= 100; i++) {
            float u = i * .01f;
            float y = GarlandGeometry.lampY(u, 0f);
            min = Math.min(min, y);
            max = Math.max(max, y);
            assertTrue(GarlandGeometry.lampY(u, 4f) + GarlandGeometry.HALO_DP < GarlandGeometry.HEIGHT_DP);
            assertTrue(GarlandGeometry.lampY(u, -4f) - GarlandGeometry.HALO_DP >= 0f);
        }
        assertTrue(max - min > 6f);
    }

    @Test public void lightsHaveVisibleContrastAndSmoothTransitions() {
        for (int group = 0; group < GarlandGeometry.COLOR_COUNT; group++) {
            float min = 1f, max = 0f;
            float p = GarlandGeometry.phase(group, 0f);
            for (int i = 0; i <= 480; i++) {
                float t = i / 100f;
                float v = GarlandGeometry.intensity(t, p);
                min = Math.min(min, v); max = Math.max(max, v);
                assertTrue(v >= .119f && v <= 1.001f);
                assertTrue(Math.abs(GarlandGeometry.intensity(t+.1f, p)-v) < .1f);
                assertEquals(v, GarlandGeometry.intensity(t + GarlandGeometry.PERIOD_SECONDS, p), .00001f);
            }
            assertTrue(min < .13f && max > .99f);
        }
    }

    @Test public void fiveDifferentColorsChaseRatherThanFlashTogether() {
        Set<Integer> distinct = new HashSet<>();
        for (int i = 0; i < GarlandGeometry.COLOR_COUNT; i++) {
            distinct.add(GarlandGeometry.color(GarlandGeometry.colorIndex(i)));
            assertEquals(GarlandGeometry.colorIndex(i), GarlandGeometry.colorIndex(i + GarlandGeometry.COLOR_COUNT));
        }
        assertEquals(5, distinct.size());
        for (int i = 0; i < 48; i++) {
            float max = 0f, min = 1f;
            for (int group = 0; group < GarlandGeometry.COLOR_COUNT; group++) {
                float v = GarlandGeometry.intensity(i*.1f, GarlandGeometry.phase(group, 0f));
                max = Math.max(max, v); min = Math.min(min, v);
            }
            assertTrue(max > .82f && min < .14f);
        }
    }

    @Test public void coloredGlassAndCoreChangeWithBrightness() {
        for(int i = 0; i < GarlandGeometry.COLOR_COUNT; i++) {
            int color = GarlandGeometry.color(i);
            assertEquals(0xFF101A20, GarlandGeometry.mix(0xFF101A20, color, 0f));
            assertEquals(color, GarlandGeometry.mix(0xFF101A20, color, 1f));
            assertNotEquals(GarlandGeometry.mix(0xFF101A20, color, .2f),
                    GarlandGeometry.mix(0xFF101A20, color, .9f));
        }
    }
}
