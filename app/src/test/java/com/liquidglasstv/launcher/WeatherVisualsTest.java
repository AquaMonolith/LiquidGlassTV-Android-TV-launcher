package com.liquidglasstv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class WeatherVisualsTest {
    @Test public void actualTexturesHaveTransparentOuterEdgesAndNonemptyVisibleCores() {
        for (int mode = WeatherEffectPolicy.RAIN; mode <= WeatherEffectPolicy.NIGHT; mode++) {
            for (int variant = 0; variant < 2; variant++) {
                WeatherFxArt.Texture art = WeatherFxArt.make(mode, variant);
                checkTexture(art);
                WeatherFxArt.Texture again = WeatherFxArt.make(mode, variant);
                assertArrayEquals("deterministic art", art.pixels, again.pixels);
            }
        }
        checkTexture(WeatherFxArt.cloud(0, true));
        checkTexture(WeatherFxArt.lightning(1));
    }

    private void checkTexture(WeatherFxArt.Texture art) {
        assertTrue("small reusable texture", art.width * art.height <= 30000);
        int strongest = 0, visible = 0, transparent = 0;
        for (int c : art.pixels) {
            int a = c >>> 24;
            strongest = Math.max(strongest, a);
            if (a > 20) visible++;
            if (a == 0) transparent++;
        }
        assertTrue(strongest >= 110);
        assertTrue(visible > art.pixels.length / 30);
        assertTrue("texture isn't an opaque plate", transparent > art.pixels.length / 10);
        assertEquals(0, art.pixels[0] >>> 24);
        assertEquals(0, art.pixels[art.width - 1] >>> 24);
        assertEquals(0, art.pixels[art.pixels.length - 1] >>> 24);
    }

    @Test public void cloudFogAndDropletTextureAreDifferentAndDepthVariantsDiffer() {
        for (int mode = WeatherEffectPolicy.RAIN; mode <= WeatherEffectPolicy.NIGHT; mode++) {
            WeatherFxArt.Texture front = WeatherFxArt.make(mode, 0), back = WeatherFxArt.make(mode, 1);
            assertFalse(java.util.Arrays.equals(front.pixels, back.pixels));
        }
        assertNotEquals(WeatherFxArt.make(WeatherEffectPolicy.CLOUD, 0).height,
                WeatherFxArt.make(WeatherEffectPolicy.FOG, 0).height);
    }

    @Test public void precipitationCyclesWithDistinctDepthAndWindWithoutEscapingBounds() {
        for (int tick = 0; tick < 2400; tick++) {
            float t = tick * .1f;
            for (int mode : new int[]{WeatherEffectPolicy.RAIN, WeatherEffectPolicy.THUNDER,
                    WeatherEffectPolicy.SNOW, WeatherEffectPolicy.SUN, WeatherEffectPolicy.NIGHT,
                    WeatherEffectPolicy.CLOUD, WeatherEffectPolicy.FOG}) {
                float x = WeatherFxMotion.x(mode, t, .45f, 1f, 1.2f, 0, 6);
                float y = WeatherFxMotion.y(mode, t, .45f, 1f, 1.2f);
                assertTrue(x >= -.301f && x <= 1.301f);
                assertTrue(y >= -.221f && y <= 1.221f);
            }
        }
        float nearX = WeatherFxMotion.x(WeatherEffectPolicy.RAIN,.1f,.5f,1.3f,0f,0,6);
        float farX = WeatherFxMotion.x(WeatherEffectPolicy.RAIN,.1f,.5f,.6f,0f,0,6);
        assertTrue("near drop drifts farther downwind", nearX < farX);
        assertTrue(WeatherFxMotion.y(WeatherEffectPolicy.RAIN,.1f,.5f,1.3f,0f)
                > WeatherFxMotion.y(WeatherEffectPolicy.RAIN,.1f,.5f,.6f,0f));
    }

    @Test public void stormHasOnlyOneShortSmoothPulsePerLongCycle() {
        assertEquals(0f, WeatherFxMotion.flash(0f), 0f);
        int onsets = 0;
        boolean lit = false;
        int previousOnset = -10000;
        for (int tick = 0; tick < 3000; tick++) {
            float flash = WeatherFxMotion.flash(tick * .02f);
            assertTrue(flash >= 0f && flash <= 1f);
            if (flash > .05f && !lit) {
                assertTrue("never a rapid double flash", tick - previousOnset > 400);
                previousOnset = tick;
                onsets++;
            }
            lit = flash > .05f;
        }
        assertTrue(onsets >= 5 && onsets <= 8);
        assertTrue(WeatherFxMotion.flash(1.28f) > .9f);
        assertEquals(0f, WeatherFxMotion.flash(2f), .001f);
        assertEquals(0f, WeatherFxMotion.flash(7f), .001f);
    }

    @Test public void nightStarsTwinkleWithoutAbruptBlanking() {
        for (int i = 0; i < 300; i++) {
            float t = i * .1f;
            float a = WeatherFxMotion.twinkle(t, 1f);
            assertTrue(a >= .62f && a <= 1f);
            assertTrue(Math.abs(WeatherFxMotion.twinkle(t + .1f, 1f) - a) < .06f);
        }
    }
}
