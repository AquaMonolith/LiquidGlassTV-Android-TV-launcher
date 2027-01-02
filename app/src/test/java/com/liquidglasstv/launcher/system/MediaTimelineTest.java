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
        assertFalse(MediaTimeline.preferOpened(200, 100, true));
        assertTrue(MediaTimeline.preferOpened(200, 0, true));
        assertEquals(-1, MediaTimeline.progress(-1, -1));
    }
    @Test public void lateOldSessionCallbacksMustNotReplaceTheNewerOpening() {
        assertFalse(MediaTimeline.mayRememberAfterOpening(200, 100, 100, true, false));
        assertFalse(MediaTimeline.mayRememberAfterOpening(200, 250, 100, false, false));
        assertTrue(MediaTimeline.mayRememberAfterOpening(200, 250, 100, true, false));
        assertTrue(MediaTimeline.mayRememberAfterOpening(200, 250, 100, false, true));
        assertTrue(MediaTimeline.mayRememberAfterOpening(0, 100, 100, false, false));
    }
    @Test public void resumePointRequiresSelectedOpenedAppAndActualNonzeroPosition() {
        assertTrue(MediaTimeline.canRememberResumePoint(true, true, PlaybackState.STATE_PAUSED, 12000, true));
        assertTrue(MediaTimeline.canRememberResumePoint(true, true, PlaybackState.STATE_STOPPED, 4000, true));
        assertFalse(MediaTimeline.canRememberResumePoint(true, true, PlaybackState.STATE_PAUSED, 0, true));
        assertFalse(MediaTimeline.canRememberResumePoint(true, true, PlaybackState.STATE_PAUSED, -1, true));
        assertFalse(MediaTimeline.canRememberResumePoint(true, true, PlaybackState.STATE_PAUSED, 12000, false));
        assertFalse(MediaTimeline.canRememberResumePoint(false, true, PlaybackState.STATE_PAUSED, 12000, true));
        assertFalse(MediaTimeline.canRememberResumePoint(true, false, PlaybackState.STATE_PAUSED, 12000, true));
    }
    @Test public void artworkRereadCannotDiscardEarlierRealPlaybackEvidence() {
        assertTrue(MediaTimeline.keepFirstHistorySample(true, -1, false, -1));
        assertTrue(MediaTimeline.keepFirstHistorySample(true, 1000, false, 0));
        assertTrue(MediaTimeline.keepFirstHistorySample(false, 1000, false, -1));
        assertFalse(MediaTimeline.keepFirstHistorySample(false, -1, false, -1));
        assertFalse(MediaTimeline.keepFirstHistorySample(true, 1000, false, 2000));
    }

    @Test public void appLabelPlaceholderIsNotARealMediaTitleAndCannotHideActualTitle() {
        assertFalse(MediaTimeline.meaningfulTitle(" VK   видео ", "ru.vk.video", "VK Видео"));
        assertFalse(MediaTimeline.meaningfulTitle("ru.vk.video", "ru.vk.video", "VK Видео"));
        assertFalse(MediaTimeline.meaningfulTitle("", "ru.vk.video", "VK Видео"));
        assertTrue(MediaTimeline.meaningfulTitle("A real video episode", "ru.vk.video", "VK Видео"));
        assertEquals("A real video episode", MediaTimeline.firstMeaningfulTitle(
                "VK Видео", "A real video episode", "ru.vk.video", "VK Видео"));
        assertEquals("", MediaTimeline.firstMeaningfulTitle(
                "VK Видео", "VK видео", "ru.vk.video", "VK Видео"));
    }

    @Test public void visiblePausedTitleCanBeRememberedWithoutInventingViewingOrProgress() {
        assertTrue(MediaTimeline.canRememberVisiblePausedTitle(true, true, PlaybackState.STATE_PAUSED, true, true));
        assertFalse(MediaTimeline.canRememberVisiblePausedTitle(false, true, PlaybackState.STATE_PAUSED, true, true));
        assertFalse(MediaTimeline.canRememberVisiblePausedTitle(true, false, PlaybackState.STATE_PAUSED, true, true));
        assertFalse(MediaTimeline.canRememberVisiblePausedTitle(true, true, PlaybackState.STATE_PAUSED, false, true));
        assertFalse(MediaTimeline.canRememberVisiblePausedTitle(true, true, PlaybackState.STATE_PAUSED, true, false));
        assertFalse(MediaTimeline.canRememberVisiblePausedTitle(true, true, PlaybackState.STATE_STOPPED, true, true));
    }

    @Test public void delayedGenuineTitleNeedsRecentMovingEvidenceAndSameOpenedAppAndExactItem() {
        assertTrue(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_STOPPED,
                1000, 1900, "item", "item", -1, -1));
        assertTrue(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_PAUSED,
                1000, 1900, "", "item", 7, 7));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_STOPPED,
                1000, 1900, "", "item", -1, -1));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_STOPPED,
                1000, 1900, "old", "new", 7, 7));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_STOPPED,
                1000, 1900, "item", "item", 7, 8));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_STOPPED,
                1000, 4500, "item", "item", -1, -1));
        assertFalse(MediaTimeline.canCaptureLateTitle(false, true, true, PlaybackState.STATE_STOPPED,
                1000, 1900, "item", "item", -1, -1));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, false, true, PlaybackState.STATE_STOPPED,
                1000, 1900, "item", "item", -1, -1));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, true, false, PlaybackState.STATE_STOPPED,
                1000, 1900, "item", "item", -1, -1));
        assertFalse(MediaTimeline.canCaptureLateTitle(true, true, true, PlaybackState.STATE_NONE,
                1000, 1900, "item", "item", -1, -1));
    }

    @Test public void queueMetadataMustMatchExactActiveId() {
        assertTrue(MediaTimeline.activeQueueItem(8, 8));
        assertFalse(MediaTimeline.activeQueueItem(8, 9));
        assertFalse(MediaTimeline.activeQueueItem(-1, -1));
    }
    @Test public void additionalTokenMustBelongToAnOptedInPublisher() {
        java.util.Set<String> selected = new java.util.HashSet<>(java.util.Arrays.asList("video.app", "music.app"));
        assertTrue(MediaSessionSources.allowedOwner("video.app", "video.app", selected));
        assertTrue(MediaSessionSources.allowedOwner("video.app", null, selected));
        assertFalse(MediaSessionSources.allowedOwner("music.app", "video.app", selected));
        assertFalse(MediaSessionSources.allowedOwner("other.app", "other.app", selected));
        assertFalse(MediaSessionSources.allowedOwner("other.app", null, selected));
    }
    @Test public void partialMetadataPreservesOnlySameMediaTimeline() {
        assertEquals(5000, MediaTimeline.reportedOrKnown(-1, 5000, true));
        assertEquals(-1, MediaTimeline.reportedOrKnown(-1, 5000, false));
        assertEquals(0, MediaTimeline.reportedOrKnown(0, 5000, true));
        assertEquals(5300, MediaTimeline.reportedOrKnown(5300, 5000, true));
    }
    @Test public void cachedTimestampMustBeRecentAndNotFromFuture() {
        assertTrue(MediaTimeline.fresh(100, 200, 100));
        assertFalse(MediaTimeline.fresh(99, 200, 100));
        assertFalse(MediaTimeline.fresh(201, 200, 100));
        assertFalse(MediaTimeline.fresh(0, 200, 100));
    }

    @Test public void terminalTitleNeedsSameExplicitOpeningAndRecentExactIdentity() {
        assertEquals(MediaTimeline.TerminalTitleDecision.ACCEPT, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1000, 1300, "same", "same", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.ACCEPT, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1000, 4000, "", "", 7, 7));
        assertEquals(MediaTimeline.TerminalTitleDecision.MISSING_IDENTITY, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1000, 1300, "same", "", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.CONFLICTING_IDENTITY, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1000, 1300, "old", "new", 7, 7));
        assertEquals(MediaTimeline.TerminalTitleDecision.CONFLICTING_IDENTITY, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1000, 1300, "same", "same", 7, 8));
        assertEquals(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1000, 4001, "same", "same", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING, MediaTimeline.terminalTitleDecision(
                true, true, 100, 101, 1000, 1300, "same", "same", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING, MediaTimeline.terminalTitleDecision(
                true, true, -1, 100, -1, 1300, "same", "same", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING, MediaTimeline.terminalTitleDecision(
                false, true, 100, 100, 1000, 1300, "same", "same", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING, MediaTimeline.terminalTitleDecision(
                true, false, 100, 100, 1000, 1300, "same", "same", -1, -1));
        assertEquals(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING, MediaTimeline.terminalTitleDecision(
                true, true, 100, 100, 1300, 1000, "same", "same", -1, -1));
    }


    @Test public void sparsePausedTitleIsStandaloneAndRequiresCurrentlyDiscoveredSelectedApp() {
        assertTrue(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_PAUSED,
                true, true, "", "", -1, -1, -1));
        assertTrue(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_PAUSED,
                true, true, "previous", "", -1, -1, 0));
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_PAUSED,
                true, false, "", "", -1, -1, -1)); // disappeared observer
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_NONE,
                true, true, "", "", -1, -1, -1)); // terminal remains strict
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_STOPPED,
                true, true, "", "", -1, -1, -1));
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, false, PlaybackState.STATE_PAUSED,
                true, true, "", "", -1, -1, -1));
        assertFalse(MediaTimeline.currentSparsePausedTitle(false, true, PlaybackState.STATE_PAUSED,
                true, true, "", "", -1, -1, -1));
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_PAUSED,
                false, true, "", "", -1, -1, -1));
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_PAUSED,
                true, true, "", "", 7, 8, -1)); // explicit conflict
        assertFalse(MediaTimeline.currentSparsePausedTitle(true, true, PlaybackState.STATE_PAUSED,
                true, true, "old", "new", -1, -1, -1));
        assertTrue(MediaTimeline.unidentifiedPausedTitleOnly(PlaybackState.STATE_PAUSED, "", -1));
        assertTrue(MediaTimeline.unidentifiedPausedTitleOnly(PlaybackState.STATE_PAUSED, "", 0));
        assertFalse(MediaTimeline.unidentifiedPausedTitleOnly(PlaybackState.STATE_PAUSED, "", 3000));
        assertFalse(MediaTimeline.unidentifiedPausedTitleOnly(PlaybackState.STATE_PAUSED, "known", -1));
    }
}
