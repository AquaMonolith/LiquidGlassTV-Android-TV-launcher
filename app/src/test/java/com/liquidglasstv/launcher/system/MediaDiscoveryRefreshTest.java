package com.liquidglasstv.launcher.system;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class MediaDiscoveryRefreshTest {
    private static final class FakeScheduler implements MediaDiscoveryRefresh.Scheduler {
        final List<Runnable> queued = new ArrayList<>();
        @Override public void schedule(Runnable callback) { queued.add(callback); }
        @Override public void cancel(Runnable callback) { queued.remove(callback); }
        void runNext() { queued.remove(0).run(); }
    }

    @Test public void sameTokenMediaNotificationRefreshesAgainWithoutPolling() {
        FakeScheduler scheduler = new FakeScheduler();
        int[] refreshed = {0};
        MediaDiscoveryRefresh events = new MediaDiscoveryRefresh(scheduler, () -> refreshed[0]++);
        events.notification(MediaDiscoveryRefresh.Publication.NONE);
        assertEquals(0, refreshed[0]);
        events.notification(MediaDiscoveryRefresh.Publication.CHANGED);
        assertEquals(1, refreshed[0]);
        for (int i = 0; i < 30; i++) events.notification(MediaDiscoveryRefresh.Publication.SAME_TOKEN);
        assertEquals(1, scheduler.queued.size());
        assertEquals(1, refreshed[0]);
        scheduler.runNext();
        assertEquals(2, refreshed[0]);
        assertTrue(scheduler.queued.isEmpty()); // no repeating timer
        events.notification(MediaDiscoveryRefresh.Publication.SAME_TOKEN);
        scheduler.runNext();
        assertEquals(3, refreshed[0]);
    }

    @Test public void keyTargetChangeTriggersQueryEvenWithoutActiveSessionListChange() {
        FakeScheduler scheduler = new FakeScheduler();
        int[] refreshed = {0};
        MediaDiscoveryRefresh events = new MediaDiscoveryRefresh(scheduler, () -> refreshed[0]++);
        events.mediaKeyChanged(false);
        assertEquals(0, refreshed[0]);
        events.notification(MediaDiscoveryRefresh.Publication.SAME_TOKEN);
        Runnable oldCallback = scheduler.queued.get(0);
        events.mediaKeyChanged(true);
        assertEquals(1, refreshed[0]);
        assertTrue(scheduler.queued.isEmpty());
        // A stale callback must not consume a newly scheduled refresh.
        events.notification(MediaDiscoveryRefresh.Publication.SAME_TOKEN);
        oldCallback.run();
        assertEquals(1, refreshed[0]);
        scheduler.runNext();
        assertEquals(2, refreshed[0]);
    }

    @Test public void disconnectRemovesPendingNotificationRefreshAndCanReconnect() {
        FakeScheduler scheduler = new FakeScheduler();
        int[] refreshed = {0};
        MediaDiscoveryRefresh events = new MediaDiscoveryRefresh(scheduler, () -> refreshed[0]++);
        events.notification(MediaDiscoveryRefresh.Publication.SAME_TOKEN);
        Runnable oldCallback = scheduler.queued.get(0);
        events.cancel();
        assertTrue(scheduler.queued.isEmpty());
        oldCallback.run();
        assertEquals(0, refreshed[0]);
        events.notification(MediaDiscoveryRefresh.Publication.CHANGED);
        assertEquals(1, refreshed[0]);
    }
}
