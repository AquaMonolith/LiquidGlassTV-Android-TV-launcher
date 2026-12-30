package com.liquidglasstv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class WeatherEffectPolicyTest {
    @Test public void actualWeatherCodesAndDaylightChooseEffect() {
        assertEquals(WeatherEffectPolicy.RAIN, WeatherEffectPolicy.modeForCode(65, false));
        assertEquals(WeatherEffectPolicy.SNOW, WeatherEffectPolicy.modeForCode(86, true));
        assertEquals(WeatherEffectPolicy.FOG, WeatherEffectPolicy.modeForCode(48, false));
        assertEquals(WeatherEffectPolicy.THUNDER, WeatherEffectPolicy.modeForCode(99, true));
        assertEquals(WeatherEffectPolicy.CLOUD, WeatherEffectPolicy.modeForCode(3, false));
        assertEquals(WeatherEffectPolicy.SUN, WeatherEffectPolicy.modeForCode(0, true));
        assertEquals(WeatherEffectPolicy.NIGHT, WeatherEffectPolicy.modeForCode(0, false));
        assertEquals(WeatherEffectPolicy.NIGHT, WeatherEffectPolicy.modeForCode(1, false));
        assertEquals(WeatherEffectPolicy.CLEAR, WeatherEffectPolicy.modeForCode(-1, true));
        assertEquals(WeatherEffectPolicy.CLEAR, WeatherEffectPolicy.modeForCode(98, true));
    }

    @Test public void untrustworthyDataAndUnknownLocationCannotCreateAnimation() {
        assertEquals(WeatherEffectPolicy.CLEAR,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.RAIN, false, true));
        assertEquals(WeatherEffectPolicy.CLEAR,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.RAIN, true, false));
        assertEquals(WeatherEffectPolicy.RAIN,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.RAIN, true, true));
    }

    @Test public void recentSameLocationCacheRemainsTrusted() {
        long time = 10_000_000L;
        assertTrue(WeatherEffectPolicy.canUseCache("59,30", "59,30", time, time - 30 * 60_000L));
        assertFalse(WeatherEffectPolicy.canUseCache("59,30", "55,37", time, time - 60_000L));
        assertFalse(WeatherEffectPolicy.canUseCache("59,30", "59,30", time, time - 121 * 60_000L));
        assertFalse(WeatherEffectPolicy.canUseCache("59,30", "59,30", time, time + 1));
        assertFalse(WeatherEffectPolicy.canUseCache("59,30", "59,30", time, 0));
        assertEquals(WeatherEffectPolicy.NIGHT,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.NIGHT, true, true));
    }

    @Test public void fiveSizesAreDistinctAndScreenBounded() {
        int[] levels = com.liquidglasstv.launcher.ui.InlineEdit.sizeLevels(
                WeatherEffectPolicy.SIZE_MIN, WeatherEffectPolicy.SIZE_MAX);
        assertArrayEquals(new int[]{50, 70, 90, 110, 130}, levels);
        assertEquals(90, WeatherEffectPolicy.SIZE_DEFAULT);
        for (int level : levels) {
            com.liquidglasstv.launcher.ui.HomeComposition.Box narrow =
                    com.liquidglasstv.launcher.ui.HomeComposition.place(320, 180,
                            340, 210, level / 100f, 100, 100);
            assertTrue(narrow.right() <= 320);
            assertTrue(narrow.bottom() <= 180);
        }
    }

    @Test public void smallerCardPreservesProportionalDeviceBudgets() {
        assertEquals(0, WeatherEffectPolicy.cardParticles(0));
        assertEquals(7, WeatherEffectPolicy.cardParticles(28));
        assertEquals(14, WeatherEffectPolicy.cardParticles(56));
        assertEquals(20, WeatherEffectPolicy.cardParticles(80));
    }

    @Test public void transparentControlCenterDoesNotPauseWeather() {
        assertTrue(WeatherEffectPolicy.canAnimate(true, false, false));
        assertTrue(WeatherEffectPolicy.canAnimate(true, true, true));
        assertFalse(WeatherEffectPolicy.canAnimate(true, true, false));
        assertFalse(WeatherEffectPolicy.canAnimate(false, false, false));
        assertFalse(WeatherEffectPolicy.canAnimate(false, true, true));
    }

    @Test public void particleFadesAtAllInvisibleEdges() {
        // Widget 200x100, sprite 20x10, fade band 10 pixels.
        assertEquals(0f, opacity(100, 5), .0001f);
        assertEquals(.5f, opacity(100, 10), .0001f);
        assertEquals(1f, opacity(100, 15), .0001f);
        assertEquals(.5f, opacity(100, 90), .0001f);
        assertEquals(0f, opacity(100, 95), .0001f);
        assertEquals(0f, opacity(10, 50), .0001f);
        assertEquals(.5f, opacity(15, 50), .0001f);
        assertEquals(0f, opacity(190, 50), .0001f);
    }

    @Test public void overcastCloudsContinuouslyTraverseAndStayVisible() {
        for (int tick = 0; tick < 2400; tick++) {
            float seconds = tick * .1f;
            int clearlyVisible = 0;
            for (int i = 0; i < 6; i++) {
                float x = WeatherEffectPolicy.cloudPosition(seconds, i, 6);
                assertTrue(x >= -.30001f && x < 1.30001f);
                if (WeatherEffectPolicy.edgeOpacity(x * 180f, 20f, 180f, 40f,
                        32f, 16f, 7f) > .8f) clearlyVisible++;
            }
            assertTrue("No clouds visible at " + seconds, clearlyVisible >= 2);
        }
        assertNotEquals(WeatherEffectPolicy.cloudPosition(0f, 0, 6),
                WeatherEffectPolicy.cloudPosition(2f, 0, 6), .01f);
    }

    private float opacity(float x, float y) {
        return WeatherEffectPolicy.edgeOpacity(x, y, 200, 100, 20, 10, 10);
    }
}
