package com.liquidglasstv.launcher.perf;

import static org.junit.Assert.*;
import org.junit.Test;

public class FramePacerTest {
    @Test public void caps60HzAt30Fps() {
        FramePacer pacer = new FramePacer();
        assertTrue(pacer.shouldDraw(0, 30));
        assertFalse(pacer.shouldDraw(16_666_667L, 30));
        assertTrue(pacer.shouldDraw(33_333_334L, 30));
        assertFalse(pacer.shouldDraw(50_000_001L, 30));
        assertTrue(pacer.shouldDraw(66_666_668L, 30));
    }

    @Test public void allows60HzAndResets() {
        FramePacer pacer = new FramePacer();
        assertTrue(pacer.shouldDraw(0, 60));
        assertTrue(pacer.shouldDraw(16_666_667L, 60));
        pacer.reset();
        assertTrue(pacer.shouldDraw(16_666_668L, 30));
    }

    @Test public void limits120HzTo60Fps() {
        FramePacer pacer = new FramePacer();
        assertTrue(pacer.shouldDraw(0, 60));
        assertFalse(pacer.shouldDraw(8_333_333L, 60));
        assertTrue(pacer.shouldDraw(16_666_666L, 60));
    }
}
