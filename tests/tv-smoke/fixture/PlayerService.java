package com.liquidglasstv.smokefixture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

/** Real framework media playback service and MediaStyle notification. No audio or fake launcher metadata. */
public final class PlayerService extends Service {
    private static final String CHANNEL = "smoke_media";
    private MediaSession session;
    private long basePosition;
    private long startedAt;
    private boolean playing;
    private int track = 0;

    private void publishState(boolean play) {
        long now = SystemClock.elapsedRealtime();
        if (playing) basePosition = Math.min(120000L, basePosition + now - startedAt);
        playing = play;
        startedAt = now;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SKIP_TO_NEXT)
                .setState(play ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        basePosition, play ? 1f : 0f, now).build());
    }

    private static final class TransportCallback extends MediaSession.Callback {
        private final PlayerService service;
        TransportCallback(PlayerService service) { this.service = service; }
        @Override public void onPlay() { service.publishState(true); }
        @Override public void onPause() { service.publishState(false); }
        @Override public void onSkipToPrevious() { service.switchTrack(-1); }
        @Override public void onSkipToNext() { service.switchTrack(1); }
    }

    private void publishTrack() {
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "smoke-item-" + track)
                .putString(MediaMetadata.METADATA_KEY_TITLE,
                        track == 0 ? "Smoke Fixture Title" : "Smoke Fixture Other Track")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Smoke Fixture Artist")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L).build());
    }

    private void switchTrack(int step) {
        track = (track + step + 2) % 2;
        boolean wasPlaying = playing;
        playing = false;
        basePosition = 15000L;
        publishTrack();
        publishState(wasPlaying);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (session != null) return START_NOT_STICKY;
        session = new MediaSession(getApplicationContext(), "LiquidGlassTVSmokeSession");
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, PlayerActivity.class), PendingIntent.FLAG_IMMUTABLE);
        session.setSessionActivity(open);
        session.setCallback(new TransportCallback(this));
        publishTrack();
        basePosition = 15000L;
        publishState(true);
        session.setActive(true);
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "Smoke media",
                NotificationManager.IMPORTANCE_LOW));
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("TV smoke player")
                .setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(1, notification);
        }
        // Keep a genuine session and its token available after Home. force-stop
        // in the smoke deliberately destroys this separate app and its session.
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        if (session != null) session.release();
        session = null;
        super.onDestroy();
    }
}
