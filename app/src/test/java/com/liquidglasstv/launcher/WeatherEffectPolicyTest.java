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
        assertEquals(WeatherEffectPolicy.CLEAR, WeatherEffectPolicy.modeForCode(0, false));
        assertEquals(WeatherEffectPolicy.CLEAR, WeatherEffectPolicy.modeForCode(-1, true));
        assertEquals(WeatherEffectPolicy.CLEAR, WeatherEffectPolicy.modeForCode(98, true));
    }

    @Test public void cachedDataAndUnknownLocationCannotCreateAnimation() {
        assertEquals(WeatherEffectPolicy.CLEAR,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.RAIN, false, true));
        assertEquals(WeatherEffectPolicy.CLEAR,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.RAIN, true, false));
        assertEquals(WeatherEffectPolicy.RAIN,
                WeatherEffectPolicy.modeForObservation(WeatherEffectPolicy.RAIN, true, true));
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

    private float opacity(float x, float y) {
        return WeatherEffectPolicy.edgeOpacity(x, y, 200, 100, 20, 10, 10);
    }
}
