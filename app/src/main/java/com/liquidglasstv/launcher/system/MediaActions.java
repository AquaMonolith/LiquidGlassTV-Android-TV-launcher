package com.liquidglasstv.launcher.system;

import android.media.session.PlaybackState;

/** Exposes only controls actually advertised by the selected player. */
public final class MediaActions {
    private MediaActions() {}
    public static boolean supports(long actions, long action) {
        return (actions & action) != 0;
    }
    public static boolean canToggle(long actions, boolean playing) {
        return supports(actions, PlaybackState.ACTION_PLAY_PAUSE)
                || supports(actions, playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY);
    }
}
