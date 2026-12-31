package com.liquidglasstv.launcher.system;

import android.media.session.PlaybackState;
import org.junit.Test;
import static org.junit.Assert.*;

public class MediaTimelineTest {
    @Test public void activePlayerWinsOverRememberedPausedOrRemoteIdleSession() {
        int playing = MediaTimeline.score(PlaybackState.STATE_PLAYING, false, false, false);
        assertTrue(playing > MediaTimeline.score(PlaybackState.STATE_PAUSED, true, true, true));
        assertTrue(playing > MediaTimeline.score(PlaybackState.STATE_BUFFERING, true, true, true));
        assertTrue(MediaTimeline.score(PlaybackState.STATE_PLAYING, true, true, true)
                > MediaTimeline.score(PlaybackState.STATE_PLAYING, false, true, true));
        assertEquals(Integer.MIN_VALUE, MediaTimeline.score(PlaybackState.STATE_STOPPED, true, true, true));
    }
    @Test public void extrapolationUsesElapsedClockOnlyWhilePlaying() {
        assertEquals(2500L, MediaTimeline.position(1000L, 5000L, 100L, 1.5f, true, 1100L));
        assertEquals(1000L, MediaTimeline.position(1000L, 5000L, 100L, 1f, false, 1100L));
        assertEquals(5000L, MediaTimeline.position(4500L, 5000L, 100L, 2f, true, 1100L));
        assertEquals(0L, MediaTimeline.position(300L, 5000L, 100L, -2f, true, 1100L));
        assertEquals(-1L, MediaTimeline.position(-1L, 5000L, 100L, 1f, true, 1100L));
        assertEquals(250L, MediaTimeline.position(250L, 5000L, 0L, 1f, true, 1100L));
    }
    @Test public void progressClampsAndDoesNotInventUnknownDuration() {
        assertEquals(500, MediaTimeline.progress(5000L, 10000L));
        assertEquals(1000, MediaTimeline.progress(12000L, 10000L));
        assertEquals(-1, MediaTimeline.progress(-1L, 10000L));
        assertEquals(-1, MediaTimeline.progress(250L, 0L));
    }
    @Test public void explicitAppConsentAndPlaybackEvidenceRequiredForHistory() {
        assertFalse(MediaTimeline.canRemember(false, true, true, false));
        assertFalse(MediaTimeline.canRemember(true, false, true, false));
        assertFalse(MediaTimeline.canRemember(true, true, false, false));
        assertTrue(MediaTimeline.canRemember(true, true, true, false));
        assertTrue(MediaTimeline.canRemember(true, true, false, true));
    }
    @Test public void actualSelectedAppOpeningCanReplaceMissingOrOlderMedia() {
        assertTrue(MediaTimeline.preferOpened(200, 0));
        assertTrue(MediaTimeline.preferOpened(200, 100));
        assertFalse(MediaTimeline.preferOpened(100, 200));
        assertFalse(MediaTimeline.preferOpened(200, 200));
        assertFalse(MediaTimeline.preferOpened(0, 0));
        assertEquals(-1, MediaTimeline.progress(-1, -1));
    }
    @Test public void lateOldSessionCallbacksMustNotReplaceTheNewerOpening() {
        assertFalse(MediaTimeline.mayRememberAfterOpening(200, 100, 100, true, false));
        assertFalse(MediaTimeline.mayRememberAfterOpening(200, 250, 100, false, false));
        assertTrue(MediaTimeline.mayRememberAfterOpening(200, 250, 100, true, false));
        assertTrue(MediaTimeline.mayRememberAfterOpening(200, 250, 100, false, true));
        assertTrue(MediaTimeline.mayRememberAfterOpening(0, 100, 100, false, false));
    }
    @Test public void cachedTimestampMustBeRecentAndNotFromFuture() {
        assertTrue(MediaTimeline.fresh(100, 200, 100));
        assertFalse(MediaTimeline.fresh(99, 200, 100));
        assertFalse(MediaTimeline.fresh(201, 200, 100));
        assertFalse(MediaTimeline.fresh(0, 200, 100));
    }
}
