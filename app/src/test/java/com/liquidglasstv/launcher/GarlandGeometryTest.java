package com.liquidglasstv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;

public class GarlandGeometryTest {
    @Test public void photoAnchorsAreDenseBoundedVariedAndUseAllColors() {
        assertTrue(FestiveLayoutData.TOP.length >= 40 && FestiveLayoutData.TOP.length <= 56);
        assertTrue(FestiveLayoutData.TREE.length >= 32 && FestiveLayoutData.TREE.length <= 52);
        for (FestiveLayoutData.Lamp[] lamps : new FestiveLayoutData.Lamp[][]{
                FestiveLayoutData.TOP, FestiveLayoutData.TREE}) {
            float minY = 1f, maxY = 0f, minAngle = 180f, maxAngle = -180f;
            Set<Integer> colors = new HashSet<>();
            for (FestiveLayoutData.Lamp lamp : lamps) {
                assertTrue(lamp.x > 0f && lamp.x < 1f);
                assertTrue(lamp.y > 0f && lamp.y < 1f);
                assertTrue(lamp.scale > .75f && lamp.scale < 1.2f);
                minY = Math.min(minY, lamp.y); maxY = Math.max(maxY, lamp.y);
                minAngle = Math.min(minAngle, lamp.angle); maxAngle = Math.max(maxAngle, lamp.angle);
                colors.add(lamp.color);
            }
            assertTrue(maxY-minY > .34f);
            assertTrue(minAngle < -100f && maxAngle > 100f);
            assertEquals(5, colors.size());
        }
    }

    @Test public void reflectionRemainsLocalToEachSmallBulb() {
        assertTrue(GarlandGeometry.TOP_LED_HEIGHT < .18f);
        assertTrue(GarlandGeometry.TREE_LED_HEIGHT < .04f);
        assertEquals(.82f, GarlandGeometry.REFLECTION_RADIUS, 0f);
        assertTrue(GarlandGeometry.TREE_REFLECTION_RADIUS > 1f && GarlandGeometry.TREE_REFLECTION_RADIUS < 1.2f);
        assertEquals(.47f, GarlandGeometry.BLOOM_RADIUS, 0f);
        assertTrue(GarlandGeometry.TREE_BLOOM_RADIUS > .5f && GarlandGeometry.TREE_BLOOM_RADIUS < .65f);
    }

    @Test public void reflectionBrightensRealNeedlesButLeavesWallpaperTransparent() {
        int center = GarlandGeometry.reflectionOpacity(255, .25f, 0f, true);
        assertTrue(center > 140);
        assertTrue(center > GarlandGeometry.reflectionOpacity(255, .25f, 0f, false));
        // Preserve the approved top branch's precise reflection profile.
        assertEquals(Math.round(142f * (.22f + .78f * .25f * 1.8f)),
                GarlandGeometry.reflectionOpacity(255, .25f, 0f, false));
        assertEquals(0, GarlandGeometry.reflectionOpacity(0, 1f, 0f, true));
        assertEquals(0, GarlandGeometry.reflectionOpacity(255, 1f, 1f, true));
        assertTrue(center > GarlandGeometry.reflectionOpacity(255, .25f, .5f, true));
        assertTrue(center > GarlandGeometry.reflectionOpacity(255, .05f, 0f, true));
    }

    @Test public void starSocketOverlapsTipWhileKeepingOriginalTreeScale() {
        assertEquals(.092f, GarlandGeometry.STAR_HEADROOM, .0001f);
        assertTrue(GarlandGeometry.STAR_OVERLAP > .03f);
        assertTrue(GarlandGeometry.STAR_OVERLAP < GarlandGeometry.STAR_HEIGHT * .5f);
        assertTrue(GarlandGeometry.STAR_HEADROOM >= GarlandGeometry.STAR_HEIGHT - GarlandGeometry.STAR_OVERLAP);
    }

    @Test public void horizontalGarlandKeepsExactlyThePreviousAnimationProfile() {
        for (int group = 0; group < GarlandGeometry.COLOR_COUNT; group++) {
            float phase = GarlandGeometry.phase(group, 0f);
            for (int i = 0; i <= 480; i++) {
                float t = i / 100f;
                float priorWave = .5f + .5f * (float) Math.cos(
                        t * (float) (Math.PI * 2) / 4.0f - phase);
                assertEquals(.18f + .82f * priorWave,
                        GarlandGeometry.intensity(t, phase, false), 0f);
            }
        }
    }

    @Test public void lightsHaveVisibleContrastAndSmoothTransitions() {
        for (int group = 0; group < GarlandGeometry.COLOR_COUNT; group++) {
            float min = 1f, max = 0f;
            float p = GarlandGeometry.phase(group, 0f);
            for (int i = 0; i <= 480; i++) {
                float t = i / 100f;
                float v = GarlandGeometry.intensity(t, p, true);
                min = Math.min(min, v); max = Math.max(max, v);
                assertTrue(v >= GarlandGeometry.TREE_MIN_LED_INTENSITY - .001f && v <= 1.001f);
                assertTrue(Math.abs(GarlandGeometry.intensity(t+.1f, p, true)-v) < .1f);
                assertEquals(v, GarlandGeometry.intensity(t + GarlandGeometry.PERIOD_SECONDS, p, true), .00001f);
            }
            assertTrue(min < .31f && max > .99f);
        }
    }

    @Test public void redStarPulsesGentlyAndNeverTurnsInvisible() {
        assertTrue(GarlandGeometry.STAR_HEIGHT > .08f && GarlandGeometry.STAR_HEIGHT < .12f);
        float min = 1f, max = 0f;
        for (int i = 0; i <= 360; i++) {
            float t = i / 100f, v = GarlandGeometry.starIntensity(t);
            min = Math.min(min, v); max = Math.max(max, v);
            assertTrue(Math.abs(GarlandGeometry.starIntensity(t + .1f) - v) < .08f);
            assertEquals(v, GarlandGeometry.starIntensity(t + GarlandGeometry.STAR_PERIOD_SECONDS), .00001f);
        }
        assertTrue(min >= .249f && min < .26f && max > .99f);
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
                float v = GarlandGeometry.intensity(i*.1f, GarlandGeometry.phase(group, 0f), true);
                max = Math.max(max, v); min = Math.min(min, v);
            }
            assertTrue(max > .82f && min < .37f);
        }
    }
}
