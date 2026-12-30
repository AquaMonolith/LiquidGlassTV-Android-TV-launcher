package com.liquidglasstv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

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
            // Even the maximum downwards variation plus the 13dp halo remains inside the trim.
            assertTrue(GarlandGeometry.lampY(u, 3f) + 13f < GarlandGeometry.HEIGHT_DP);
            assertTrue(GarlandGeometry.lampY(u, -3f) - 13f >= 0f);
        }
        assertTrue(max - min > 6f);
    }

    @Test public void lightsNeverBlinkOutAndChangeGently() {
        for (int i = 0; i < 1000; i++) {
            float t = i / 30f;
            for (float p : new float[]{0f, .8f, 2.8f, 4.7f}) {
                float v = GarlandGeometry.intensity(t, p);
                assertTrue(v >= .719f && v <= 1.001f);
                assertTrue(Math.abs(GarlandGeometry.intensity(t+.1f, p)-v) < .03f);
            }
        }
    }
}
