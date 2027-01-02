package com.liquidglasstv.smokefixture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/** Real framework media playback service and MediaStyle notification. No audio or fake launcher metadata. */
public final class PlayerService extends Service {
    private static final String CHANNEL = "smoke_media";
    private MediaSession session;
    private long basePosition;
    private long startedAt;
    private boolean playing;
    private int track = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());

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
        String late = intent == null ? null : intent.getStringExtra("late_mode");
        if (late == null || late.isEmpty()) {
            publishTrack();
            basePosition = 15000L;
            publishState(true);
        } else if ("sparse-seed".equals(late)) {
            // Same title and missing ID as the following paused fixture, but with
            // a genuinely reported position, duration and cover in this session.
            Bitmap cover = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
            cover.eraseColor(0xff33aa77);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Smoke Sparse Paused")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L)
                    .putBitmap(MediaMetadata.METADATA_KEY_ART, cover).build());
            basePosition = 15000L;
            publishState(true);
        } else if ("notification-only".equals(late)) {
            // This session is *not* active in MediaSessionManager. The selected
            // MediaStyle notification is its genuine token discovery source.
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "notification-only-video")
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "TV smoke player").build());
            basePosition = 15000L;
            publishState(true);
        } else if ("terminal-only".equals(late)) {
            // Different session token, even with a reused media ID, has no
            // prior moving evidence. A genuine but unobserved terminal title
            // may not overwrite the previously established history.
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "smoke-late-none-detached")
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Smoke Unobserved Terminal").build());
            session.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_NONE, PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                            0f, SystemClock.elapsedRealtime()).build());
        } else if ("brief".equals(late) || "display".equals(late) || "generic".equals(late)) {
            // A real paused player exposes a title with no resume point, then
            // disappears shortly after Home. Never claims it was playing.
            MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "smoke-" + late)
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "brief".equals(late) ? "Smoke Brief Paused"
                            : "display".equals(late) ? "Smoke Real Title" : "TV SMOKE PLAYER");
            if (!"brief".equals(late)) metadata.putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "TV smoke player");
            if (!"generic".equals(late)) metadata.putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L);
            session.setMetadata(metadata.build());
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY)
                    .setState(PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                            0f, SystemClock.elapsedRealtime()).build());
        } else {
            // Real media identity and PLAYING state, but no title until the
            // player pauses with zero/unknown position. No launcher state injected.
            MediaMetadata.Builder titleless = new MediaMetadata.Builder();
            if (!late.startsWith("sparse"))
                titleless.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "smoke-late-" + late);
            if (late.startsWith("none") || "null".equals(late) || late.startsWith("sparse"))
                titleless.putString(MediaMetadata.METADATA_KEY_TITLE, "TV smoke player");
            session.setMetadata(titleless.build());
            session.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                            1f, SystemClock.elapsedRealtime()).build());
        }
        session.setActive(!"notification-only".equals(late));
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
        if ("notification-only".equals(late)) {
            handler.postDelayed(() -> {
                if (session == null) return;
                session.setMetadata(new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "notification-only-video")
                        .putString(MediaMetadata.METADATA_KEY_TITLE, "Smoke Notification Video")
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L).build());
                // Same notification key and same token, intentionally unrelated text.
                notifications.notify(1, new Notification.Builder(this, CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_media_play)
                        .setContentTitle("NOT MEDIA METADATA")
                        .setContentIntent(open)
                        .setVisibility(Notification.VISIBILITY_PUBLIC)
                        .setOngoing(true)
                        .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build());
            }, 2000L);
        } else if ("brief".equals(late) || "display".equals(late) || "generic".equals(late)
                || "terminal-only".equals(late) || "sparse-seed".equals(late)) {
            handler.postDelayed(this::releaseLateSession, 2800L);
        } else if (late != null && (late.startsWith("none") || "null".equals(late))) {
            // The real MediaSession reports a generic app label while PLAYING,
            // then clears its playback state and only afterwards publishes TITLE.
            // These are Android framework calls, not launcher state injection.
            handler.postDelayed(() -> {
                if (session == null) return;
                session.setPlaybackState("null".equals(late) ? null : new PlaybackState.Builder()
                        .setState(PlaybackState.STATE_NONE, PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                                0f, SystemClock.elapsedRealtime()).build());
                if ("none-detached".equals(late)) {
                    session.setActive(false);
                    stopForeground(STOP_FOREGROUND_REMOVE);
                }
            }, 1700L);
            handler.postDelayed(() -> {
                if (session == null) return;
                String title = "none".equals(late) ? "Smoke Terminal NONE"
                        : "null".equals(late) ? "Smoke Terminal Null"
                        : "none-detached".equals(late) ? "Smoke Terminal Detached" : "Smoke Wrong Terminal";
                MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L);
                if (!"none-missing".equals(late)) metadata.putString(MediaMetadata.METADATA_KEY_MEDIA_ID,
                        "none-conflict".equals(late) ? "smoke-unrelated-terminal" : "smoke-late-" + late);
                session.setMetadata(metadata.build());
            }, 2050L);
            handler.postDelayed(this::releaseLateSession, 2650L);
        } else if (late != null && !late.isEmpty()) {
            handler.postDelayed(() -> {
                if (session == null) return;
                session.setPlaybackState(new PlaybackState.Builder()
                        .setState(PlaybackState.STATE_PAUSED, "zero".equals(late) ? 0
                                : PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f, SystemClock.elapsedRealtime()).build());
                if ("sparse-detached".equals(late)) {
                    session.setActive(false);
                    stopForeground(STOP_FOREGROUND_REMOVE);
                }
            }, 1700L);
            handler.postDelayed(() -> {
                if (session == null) return;
                String id = "conflict".equals(late) ? "smoke-unrelated-item" : "smoke-late-" + late;
                String title = "zero".equals(late) ? "Smoke Late Zero"
                        : "unknown".equals(late) ? "Smoke Late Unknown"
                        : "sparse-paused".equals(late) ? "Smoke Sparse Paused"
                        : "sparse-detached".equals(late) ? "Smoke Unobserved Sparse" : "Smoke Wrong Item";
                MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, 120000L);
                if (!late.startsWith("sparse")) metadata.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, id);
                session.setMetadata(metadata.build());
            }, 2050L);
            handler.postDelayed(this::releaseLateSession, 2550L);
        }
        // Keep a genuine session and its token available after Home. force-stop
        // in the smoke deliberately destroys this separate app and its session.
        return START_NOT_STICKY;
    }

    private void releaseLateSession() {
        if (session == null) return;
        session.setActive(false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (session != null) session.release();
        session = null;
        super.onDestroy();
    }
}
