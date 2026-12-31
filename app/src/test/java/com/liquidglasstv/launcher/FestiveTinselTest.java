package com.liquidglasstv.launcher;

import static org.junit.Assert.*;
import org.junit.Test;

public class FestiveTinselTest {
    @Test public void strandsDrapeNaturallyInThreeSeparateTiers() {
        float priorBottom = 0f;
        assertEquals(3, FestiveTinsel.STRANDS.length);
        for (float[] strand : FestiveTinsel.STRANDS) {
            assertTrue(strand[0] > .1f && strand[2] < .9f);
            assertTrue(strand[2] > strand[0]);
            assertEquals(strand[1], FestiveTinsel.y(strand, 0f), .00001f);
            assertEquals(strand[3], FestiveTinsel.y(strand, 1f), .00001f);
            assertTrue(Math.min(strand[1], strand[3]) > priorBottom);
            float midpoint = FestiveTinsel.y(strand, .5f);
            assertTrue(midpoint > Math.max(strand[1], strand[3]));
            priorBottom = midpoint + .02f;
        }
    }

    @Test public void bothEndsDisappearIntoNeedles() {
        assertEquals(0f, FestiveTinsel.endFade(0f), 0f);
        assertEquals(0f, FestiveTinsel.endFade(1f), 0f);
        assertEquals(1f, FestiveTinsel.endFade(.5f), 0f);
        assertTrue(FestiveTinsel.endFade(.05f) > 0f && FestiveTinsel.endFade(.05f) < 1f);
        assertEquals(FestiveTinsel.endFade(.05f), FestiveTinsel.endFade(.95f), .00001f);
    }
}
