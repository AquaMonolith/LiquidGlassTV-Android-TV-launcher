package com.liquidglasstv.launcher;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class FestiveLayerStateTest {
    private static final class FakeLayer implements FestiveLayerState.Layer {
        boolean visible, animated;
        @Override public void setLayerVisible(boolean visible) { this.visible = visible; }
        @Override public void start() { animated = true; }
        @Override public void stop() { animated = false; }
    }

    @Test public void disabledLayersAllocateNothingUntilFirstEnable() {
        AtomicInteger created = new AtomicInteger();
        FakeLayer layer = FestiveLayerState.apply(null, false, false, () -> {
            created.incrementAndGet();
            return new FakeLayer();
        });
        assertNull(layer);
        assertEquals(0, created.get());
        layer = FestiveLayerState.apply(layer, false, true, FakeLayer::new);
        assertNull(layer);
        layer = FestiveLayerState.apply(layer, true, false, () -> {
            created.incrementAndGet();
            return new FakeLayer();
        });
        assertEquals(1, created.get());
        assertTrue(layer.visible);
        assertFalse(layer.animated); // pre-resume or settings preview
    }

    @Test public void previewToggleAndPauseResumeReuseTheSameLayer() {
        FakeLayer original = FestiveLayerState.apply(null, true, true, FakeLayer::new);
        assertTrue(original.visible);
        assertTrue(original.animated);
        FakeLayer hidden = FestiveLayerState.apply(original, false, true, () -> { throw new AssertionError(); });
        assertSame(original, hidden);
        assertFalse(hidden.visible);
        assertFalse(hidden.animated);
        FakeLayer preview = FestiveLayerState.apply(hidden, true, false, () -> { throw new AssertionError(); });
        assertSame(original, preview);
        assertTrue(preview.visible);
        assertFalse(preview.animated);
        assertSame(original, FestiveLayerState.apply(preview, true, true, () -> { throw new AssertionError(); }));
        assertTrue(original.animated);
        assertSame(original, FestiveLayerState.apply(original, true, false, () -> { throw new AssertionError(); }));
        assertTrue(original.visible);
        assertFalse(original.animated);
    }

    @Test public void deferredCreationToleratesMissingRoot() {
        assertNull(FestiveLayerState.apply(null, true, false, () -> null));
        assertNotNull(FestiveLayerState.apply(null, true, false, FakeLayer::new));
    }
}
