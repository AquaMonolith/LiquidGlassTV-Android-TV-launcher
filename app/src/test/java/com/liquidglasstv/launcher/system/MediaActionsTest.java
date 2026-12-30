package com.liquidglasstv.launcher.system;
import android.media.session.PlaybackState;
import org.junit.Test;
import static org.junit.Assert.*;
public class MediaActionsTest {
    @Test public void advertisesOnlySupportedActions() {
        long next = PlaybackState.ACTION_SKIP_TO_NEXT;
        assertTrue(MediaActions.supports(next, PlaybackState.ACTION_SKIP_TO_NEXT));
        assertFalse(MediaActions.supports(next, PlaybackState.ACTION_SKIP_TO_PREVIOUS));
        assertFalse(MediaActions.canToggle(next, true));
    }
    @Test public void togglesOnlyAvailablePlaybackDirection() {
        assertTrue(MediaActions.canToggle(PlaybackState.ACTION_PLAY, false));
        assertFalse(MediaActions.canToggle(PlaybackState.ACTION_PLAY, true));
        assertTrue(MediaActions.canToggle(PlaybackState.ACTION_PAUSE, true));
        assertFalse(MediaActions.canToggle(PlaybackState.ACTION_PAUSE, false));
        assertTrue(MediaActions.canToggle(PlaybackState.ACTION_PLAY_PAUSE, false));
        assertTrue(MediaActions.canToggle(PlaybackState.ACTION_PLAY_PAUSE, true));
    }
}
