package com.liquidglasstv.launcher.system;

import android.media.session.PlaybackState;

/** Deterministic timeline and selection rules. All timestamps here are elapsed realtime. */
public final class MediaTimeline {
    private MediaTimeline() {}

    public static boolean validState(int state) {
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_PAUSED
                || state == PlaybackState.STATE_BUFFERING || state == PlaybackState.STATE_CONNECTING
                || state == PlaybackState.STATE_FAST_FORWARDING || state == PlaybackState.STATE_REWINDING
                || state == PlaybackState.STATE_SKIPPING_TO_NEXT || state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS
                || state == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM;
    }

    public static boolean moving(int state) {
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_FAST_FORWARDING
                || state == PlaybackState.STATE_REWINDING;
    }

    public static int score(int state, boolean local, boolean titlePresent, boolean sameSession) {
        if (!validState(state)) return Integer.MIN_VALUE;
        int score = moving(state) ? 300 : state == PlaybackState.STATE_BUFFERING
                || state == PlaybackState.STATE_CONNECTING ? 200 : 100;
        if (local) score += 12;
        if (titlePresent) score += 6;
        if (sameSession) score += 3;
        return score;
    }

    public static boolean canRemember(boolean selected, boolean realTitle, boolean playing, boolean sameRecordedMedia) {
        return selected && realTitle && (playing || sameRecordedMedia);
    }

    /** A non-zero position explicitly reported by a paused/stopped player is a resume point,
     * not proof of active playback. Only use it for the most recently opened selected app. */
    public static boolean canRememberResumePoint(boolean selected, boolean realTitle,
                                                 int playbackState, long reportedPosition,
                                                 boolean sameOpenedApp) {
        return selected && realTitle && sameOpenedApp && reportedPosition > 0
                && (playbackState == PlaybackState.STATE_PAUSED || playbackState == PlaybackState.STATE_STOPPED);
    }

    /** A real, currently observed paused session can expose its media title
     * even if it gives no resume point. This is last media, not proof of viewing.
     * Only the expressly opened, selected app may contribute that history. */
    public static boolean canRememberVisiblePausedTitle(boolean selected, boolean realTitle,
                                                         int state, boolean sameOpenedApp,
                                                         boolean sessionObserved) {
        return selected && realTitle && sameOpenedApp && sessionObserved
                && state == PlaybackState.STATE_PAUSED;
    }

    static final long LATE_TITLE_WINDOW_MS = 3000L;

    /** A title that arrives a little after the observed moving state can belong
     * to that same session. Require an opted-in, explicitly opened app; never
     * attach a previous item's position or accept conflicting explicit IDs. */
    public static boolean canCaptureLateTitle(boolean selected, boolean sameOpenedApp,
                                               boolean realTitle, int state,
                                               long movingAt, long now,
                                               String movingId, String titleId,
                                               long movingQueueId, long titleQueueId) {
        if (!selected || !sameOpenedApp || !realTitle) return false;
        if (state != PlaybackState.STATE_PAUSED && state != PlaybackState.STATE_STOPPED) return false;
        return recentExactItem(movingAt, now, movingId, titleId, movingQueueId, titleQueueId);
    }

    enum TerminalTitleDecision { ACCEPT, NO_RECENT_OPENING, MISSING_IDENTITY, CONFLICTING_IDENTITY }

    /**
     * NONE/null no longer proves playback. A real title received from the same
     * session observer can still be last-media evidence, but only if a fresh
     * explicitly opened, selected moving item has an exact, uncontradicted ID.
     * All such accepted samples have no timeline or transport controls.
     */
    static TerminalTitleDecision terminalTitleDecision(boolean selected, boolean realTitle,
            long movingOpenedAt, long currentOpenedAt, long movingAt, long now,
            String movingId, String titleId, long movingQueueId, long titleQueueId) {
        if (!selected || !realTitle || movingOpenedAt <= 0 || currentOpenedAt != movingOpenedAt
                || movingAt < 0 || now < movingAt || now - movingAt > LATE_TITLE_WINDOW_MS)
            return TerminalTitleDecision.NO_RECENT_OPENING;
        if (conflictingItem(movingId, titleId, movingQueueId, titleQueueId))
            return TerminalTitleDecision.CONFLICTING_IDENTITY;
        return sameExactItem(movingId, titleId, movingQueueId, titleQueueId)
                ? TerminalTitleDecision.ACCEPT : TerminalTitleDecision.MISSING_IDENTITY;
    }

    static boolean recentExactItem(long movingAt, long now, String movingId, String titleId,
                                   long movingQueueId, long titleQueueId) {
        return movingAt >= 0 && now >= movingAt && now - movingAt <= LATE_TITLE_WINDOW_MS
                && sameExactItem(movingId, titleId, movingQueueId, titleQueueId);
    }

    static boolean conflictingItem(String firstId, String secondId, long firstQueue, long secondQueue) {
        boolean haveIds = firstId != null && !firstId.isEmpty() && secondId != null && !secondId.isEmpty();
        boolean haveQueue = firstQueue != -1L && secondQueue != -1L;
        return (haveIds && !firstId.equals(secondId)) || (haveQueue && firstQueue != secondQueue);
    }

    /** At least one real identity must agree, and neither may contradict it. */
    public static boolean sameExactItem(String firstId, String secondId, long firstQueue, long secondQueue) {
        boolean haveIds = firstId != null && !firstId.isEmpty() && secondId != null && !secondId.isEmpty();
        boolean haveQueue = firstQueue != -1L && secondQueue != -1L;
        return (haveIds || haveQueue) && !conflictingItem(firstId, secondId, firstQueue, secondQueue);
    }

    /** A visible, current paused player may report its own title before leaving HOME.
     * Without item identity this is a standalone title only; never join it to the earlier
     * moving item or accept it after the player disappears from the current discovery scan. */
    static boolean currentSparsePausedTitle(boolean selected, boolean realTitle, int state,
            boolean sameOpenedApp, boolean currentQuery, String firstId, String currentId,
            long firstQueue, long currentQueue, long position) {
        return canRememberVisiblePausedTitle(selected, realTitle, state, sameOpenedApp, currentQuery)
                && (currentId == null || currentId.isEmpty()) && position <= 0
                && !conflictingItem(firstId, currentId, firstQueue, currentQueue);
    }

    /** No identity means an unknown/zero paused position must not inherit a timeline. */
    static boolean unidentifiedPausedTitleOnly(int state, String mediaId, long position) {
        return state == PlaybackState.STATE_PAUSED && (mediaId == null || mediaId.isEmpty()) && position <= 0;
    }

    /** The artwork reread may race the terminal state and lose the only
     * moving/resume evidence. Keep the genuine earlier sample in that case. */
    public static boolean keepFirstHistorySample(boolean firstPlaying, long firstPosition,
                                                  boolean rereadPlaying, long rereadPosition) {
        return rereadPosition <= 0 && (firstPosition > 0 || (firstPlaying && !rereadPlaying));
    }

    /** A player may publish its own app label as a placeholder, not a media title. */
    public static boolean meaningfulTitle(String title, String packageName, String appLabel) {
        String value = normalizedLabel(title);
        return !value.isEmpty() && !value.equals(normalizedLabel(packageName))
                && !value.equals(normalizedLabel(appLabel));
    }

    public static String firstMeaningfulTitle(String displayTitle, String title,
                                               String packageName, String appLabel) {
        if (meaningfulTitle(displayTitle, packageName, appLabel)) return displayTitle.trim();
        return meaningfulTitle(title, packageName, appLabel) ? title.trim() : "";
    }

    private static String normalizedLabel(String value) {
        return value == null ? "" : value.trim().replaceAll("[\\s\\p{Z}]+", " ")
                .toLowerCase(java.util.Locale.ROOT);
    }

    /** The queue fallback is only the exact active item, never a guess at the next/first entry. */
    public static boolean activeQueueItem(long activeId, long candidateId) {
        return activeId != -1L && activeId == candidateId;
    }

    /** Failed/missing observations cannot erase a known timeline for the same selected media. */
    public static long reportedOrKnown(long reported, long known, boolean sameMedia) {
        return reported >= 0 ? reported : sameMedia ? known : -1;
    }

    /** For different apps, a newer explicit opening replaces older unrelated media. */
    public static boolean preferOpened(long openedAt, long mediaAt) {
        return preferOpened(openedAt, mediaAt, false);
    }

    /** Reopening the same app is not a newer media item: retain its genuine last-media record. */
    public static boolean preferOpened(long openedAt, long mediaAt, boolean sameApp) {
        return openedAt > 0 && (mediaAt <= 0 || (!sameApp && openedAt > mediaAt));
    }

    /** An old session losing focus must not overwrite a newer selected app opening. */
    public static boolean mayRememberAfterOpening(long openedAt, long observedAt,
                                                   long recordedAt, boolean playing, boolean sameApp) {
        if (openedAt <= 0 || sameApp) return true;
        if (openedAt > observedAt) return false;
        // Repeated paused-session callbacks do not prove that the old app was used again.
        return playing || openedAt <= recordedAt;
    }

    public static boolean fresh(long seen, long now, long limit) {
        return seen > 0 && now >= seen && now - seen <= limit;
    }

    public static long position(long base, long duration, long update, float speed, boolean moving, long now) {
        if (base < 0) return -1;
        double position = base;
        if (moving && update > 0 && now >= update && Float.isFinite(speed)) {
            position += ((double) now - update) * speed;
        }
        long result = Math.max(0L, Math.min(Long.MAX_VALUE, Math.round(position)));
        return duration > 0 ? Math.min(duration, result) : result;
    }

    public static int progress(long position, long duration) {
        if (position < 0 || duration <= 0) return -1;
        return (int) Math.round(Math.max(0d, Math.min(1d, (double) position / duration)) * 1000d);
    }
}
