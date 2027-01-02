package com.liquidglasstv.launcher;

import java.util.ArrayList;
import java.util.function.LongSupplier;

/**
 * Main-thread clock shared by the tree and garland. Both invalidations happen in
 * one UI dispatch rather than two independently drifting delayed callbacks.
 * Each layer retains its own paused phase; the clock never owns view geometry.
 */
final class FestiveFrameClock {
    interface Dispatch {
        void post(Runnable callback, long delayMillis);
        void cancel(Runnable callback);
    }

    interface Listener {
        /** Return false when detached, hidden or otherwise no longer animating. */
        boolean frame(long now);
        void animationDisabled();
    }

    /** Same monotonic phase as the independent timers, excluding paused time. */
    static final class Phase {
        private long epoch;
        private float seconds;
        void resume(long now) { epoch = now - (long) (seconds * 1000f); }
        void advance(long now) { seconds = (now - epoch) * .001f; }
        float seconds() { return seconds; }
    }

    private final Dispatch dispatch;
    private final LongSupplier uptime;
    private final LongSupplier delay;
    private final ArrayList<Listener> listeners = new ArrayList<>(2);
    private final Runnable tick = this::tick;

    FestiveFrameClock(Dispatch dispatch, LongSupplier uptime, LongSupplier delay) {
        this.dispatch = dispatch;
        this.uptime = uptime;
        this.delay = delay;
    }

    void start(Listener listener) {
        if (listeners.contains(listener)) return;
        boolean first = listeners.isEmpty();
        listeners.add(listener);
        if (first) dispatch.post(tick, 0L);
    }

    void stop(Listener listener) {
        if (listeners.remove(listener) && listeners.isEmpty()) dispatch.cancel(tick);
    }

    private void tick() {
        if (listeners.isEmpty()) return;
        long interval = delay.getAsLong();
        if (interval == Long.MAX_VALUE) {
            // No rendering (or callbacks) while the system disables animations.
            for (int i = 0; i < listeners.size(); i++) listeners.get(i).animationDisabled();
            listeners.clear();
            return;
        }
        long now = uptime.getAsLong();
        // Listeners are internal, main-thread views; frame only invalidates and
        // reports liveness. Iterate backwards to remove without an allocation.
        for (int i = listeners.size() - 1; i >= 0; i--) {
            if (!listeners.get(i).frame(now)) listeners.remove(i);
        }
        if (!listeners.isEmpty()) dispatch.post(tick, Math.max(50L, interval));
    }
}
