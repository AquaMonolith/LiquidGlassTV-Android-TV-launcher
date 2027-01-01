package com.liquidglasstv.smokefixture;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.TextView;

/** Isolated diagnostic app: a real framework session with test-only title and transport callbacks. */
public class PlayerActivity extends Activity {
    private static MediaSession session;
    private static long basePosition;
    private static long startedAt;
    private static boolean playing;

    private static void publishState(boolean play) {
        long now = SystemClock.elapsedRealtime();
        if (playing) basePosition = Math.min(120000L, basePosition + now - startedAt);
        playing = play;
        startedAt = now;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE)
                .setState(play ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        basePosition, play ? 1f : 0f, now).build());
    }

    private static final class TransportCallback extends MediaSession.Callback {
        @Override public void onPlay() { publishState(true); }
        @Override public void onPause() { publishState(false); }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("TV smoke player");
        text.setTextSize(32);
        text.setTextColor(Color.WHITE);
        text.setBackgroundColor(0xFF1F4261);
        text.setGravity(Gravity.CENTER);
        setContentView(text);
        if (session != null) return;
        session = new MediaSession(getApplicationContext(), "LiquidGlassTVSmokeSession");
        session.setSessionActivity(PendingIntent.getActivity(this, 0,
                new Intent(this, PlayerActivity.class), PendingIntent.FLAG_IMMUTABLE));
        session.setCallback(new TransportCallback());
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "smoke-item-1")
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Smoke Fixture Title")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Smoke Fixture Artist")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L).build());
        basePosition = 15000L;
        publishState(true);
        session.setActive(true);
        // Keep the session active when Home returns to the launcher. The smoke test
        // force-stops only this fixture to exercise session-disappearance history.
    }
}
