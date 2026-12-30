package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class AmbientPositionTest {
    @Test public void reflectsContinuouslyAtHorizontalEdges() {
        // Available horizontal travel: 200px, speed: 20px/s.
        assertEquals(-100f, AmbientPosition.offsets(400, 300, 160, 100, 20, 0, 20, 15)[0], .001f);
        assertEquals(0f, AmbientPosition.offsets(400, 300, 160, 100, 20, 5000, 20, 15)[0], .001f);
        assertEquals(100f, AmbientPosition.offsets(400, 300, 160, 100, 20, 10000, 20, 15)[0], .001f);
        assertEquals(0f, AmbientPosition.offsets(400, 300, 160, 100, 20, 15000, 20, 15)[0], .001f);
    }

    @Test public void remainsInsideSafeAreaOnDifferentDisplaysOverLongIdle() {
        for (int[] screen : new int[][]{{720, 480}, {1280, 720}, {1920, 1080}, {3840, 2160}}) {
            int blockW = screen[0] / 2, blockH = screen[1] / 3;
            float maxX = (screen[0] - blockW) / 2f - 32;
            float maxY = (screen[1] - blockH) / 2f - 32;
            for (long t = 0; t < 24L * 3600000L; t += 3913L) {
                float[] p = AmbientPosition.offsets(screen[0], screen[1], blockW, blockH,
                        32, t, 23, 17);
                assertTrue(Math.abs(p[0]) <= maxX + .001f);
                assertTrue(Math.abs(p[1]) <= maxY + .001f);
            }
        }
    }

    @Test public void unmeasuredOrFullSizeBlockStaysCentered() {
        assertArrayEquals(new float[]{0, 0}, AmbientPosition.offsets(0, 1080, 500, 300, 32, 1, 23, 17), .001f);
        assertArrayEquals(new float[]{0, 0}, AmbientPosition.offsets(1280, 720, 1280, 720, 32, 1, 23, 17), .001f);
    }
}
