package com.liquidglasstv.launcher.ui;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

/** Compile and exercise the legacy and callback overloads with the immediate tint fallback. */
public class ControlCenterBackdropApiTest {
    @Test public void existingCallersWithoutCallbackRemainSourceCompatible() {
        ControlCenterBackdrop.attach(null, null, null, new int[0], new int[0]);
    }

    @Test public void immediateFallbackCallsReadyNotCancelled() {
        AtomicInteger ready = new AtomicInteger(), cancelled = new AtomicInteger();
        ControlCenterBackdrop.attach(null, null, null, new int[0], new int[0],
                ready::incrementAndGet);
        ControlCenterBackdrop.attach(null, null, null, new int[0], new int[0],
                ready::incrementAndGet, cancelled::incrementAndGet);
        assertEquals(2, ready.get());
        assertEquals(0, cancelled.get());
    }
}
