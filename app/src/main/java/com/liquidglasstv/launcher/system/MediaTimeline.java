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
