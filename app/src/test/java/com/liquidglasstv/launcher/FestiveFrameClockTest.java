package com.liquidglasstv.launcher;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class FestiveFrameClockTest {
    private static final class Queue implements FestiveFrameClock.Dispatch {
        Runnable pending;
        long postedDelay;
        int posts, cancels, policyChecks;
        long now, interval = 88;
        final FestiveFrameClock clock = new FestiveFrameClock(this, () -> now,
                () -> { policyChecks++; return interval; });
        @Override public void post(Runnable callback, long delayMillis) {
            assertNull("at most one pending dispatch", pending);
            pending = callback;
            postedDelay = delayMillis;
            posts++;
        }
        @Override public void cancel(Runnable callback) {
            assertSame(pending, callback);
            pending = null;
            cancels++;
        }
        void runAt(long now) {
            assertNotNull(pending);
            this.now = now;
            Runnable callback = pending;
            pending = null;
            callback.run();
        }
    }

    private static final class Layer implements FestiveFrameClock.Listener {
        final List<Long> frames = new ArrayList<>();
        boolean alive = true;
        int disabled;
        @Override public boolean frame(long now) {
            if (!alive) return false;
            frames.add(now);
            return true;
        }
        @Override public void animationDisabled() { disabled++; }
    }

    @Test public void bothLayersReceiveOneTimestampFromOnePolicyCheckAndDispatch() {
        Queue q = new Queue();
        Layer garland = new Layer(), tree = new Layer();
        q.clock.start(garland);
        q.clock.start(tree);
        q.clock.start(tree);
        assertEquals(1, q.posts);
        assertEquals(0, q.postedDelay);
        for (int i = 0; i < 100; i++) {
            q.runAt(12L + 88L * i);
            assertEquals(88, q.postedDelay);
        }
        assertEquals(100, q.policyChecks);
        assertEquals(101, q.posts);
        assertEquals(100, garland.frames.size());
        assertEquals(garland.frames, tree.frames);
    }

    @Test public void oneLayerCanPauseAndRejoinWithoutDuplicateCallbacks() {
        Queue q = new Queue();
        Layer garland = new Layer(), tree = new Layer();
        q.clock.start(garland);
        q.clock.start(tree);
        q.runAt(5);
        q.clock.stop(tree);
        q.runAt(93);
        q.clock.start(tree);
        q.runAt(181);
        assertEquals(Arrays.asList(5L, 93L, 181L), garland.frames);
        assertEquals(Arrays.asList(5L, 181L), tree.frames);
        q.clock.stop(tree);
        q.clock.stop(garland);
        assertNull(q.pending);
        assertEquals(1, q.cancels);
        q.clock.stop(garland);
        assertEquals(1, q.cancels);
        q.clock.start(tree);
        assertEquals(0, q.postedDelay);
        q.runAt(400);
        assertEquals(Arrays.asList(5L, 181L, 400L), tree.frames);
    }

    @Test public void invisibleOrDetachedLayerIsRemovedDuringDispatch() {
        Queue q = new Queue();
        Layer garland = new Layer(), tree = new Layer();
        q.clock.start(garland);
        q.clock.start(tree);
        tree.alive = false;
        q.runAt(1);
        assertTrue(tree.frames.isEmpty());
        q.runAt(89);
        assertEquals(2, garland.frames.size());
        garland.alive = false;
        q.runAt(177);
        assertNull(q.pending);
        assertEquals(0, q.cancels);
        tree.alive = true;
        q.clock.start(tree);
        q.runAt(180);
        assertEquals(Arrays.asList(180L), tree.frames);
    }

    @Test public void reducedMotionStopsTheWholeLoopWithoutRendering() {
        Queue q = new Queue();
        Layer garland = new Layer(), tree = new Layer();
        q.clock.start(garland);
        q.clock.start(tree);
        q.interval = Long.MAX_VALUE;
        q.runAt(11);
        assertNull(q.pending);
        assertEquals(1, garland.disabled);
        assertEquals(1, tree.disabled);
        assertTrue(garland.frames.isEmpty());
        assertTrue(tree.frames.isEmpty());
        q.interval = 55;
        q.clock.start(tree);
        q.runAt(25);
        assertEquals(55, q.postedDelay);
        assertEquals(Arrays.asList(25L), tree.frames);
    }

    @Test public void sharedTimestampsDoNotAdvancePausedLayerPhase() {
        FestiveFrameClock.Phase garland = new FestiveFrameClock.Phase();
        FestiveFrameClock.Phase tree = new FestiveFrameClock.Phase();
        garland.resume(1000);
        tree.resume(1000);
        garland.advance(1088);
        tree.advance(1088);
        assertEquals(garland.seconds(), tree.seconds(), 0f);
        // Tree is stopped, garland keeps running for ten seconds.
        garland.advance(11088);
        assertEquals(.088f, tree.seconds(), .0001f);
        tree.resume(11088);
        garland.advance(11176);
        tree.advance(11176);
        assertEquals(10.176f, garland.seconds(), .0001f);
        assertEquals(.176f, tree.seconds(), .0011f); // existing ms rounding
    }

    @Test public void delayKeepsExistingFiftyMillisecondFloorAndRespondsToModeChanges() {
        Queue q = new Queue();
        q.clock.start(new Layer());
        q.interval = 25;
        q.runAt(1);
        assertEquals(50, q.postedDelay);
        q.interval = 110;
        q.runAt(51);
        assertEquals(110, q.postedDelay);
    }
}
