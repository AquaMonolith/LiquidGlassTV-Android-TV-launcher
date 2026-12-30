package com.liquidglasstv.launcher.system;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** MediaSession-only bridge. The notification grant is never used to read notification messages. */
public class MediaIslandListener extends NotificationListenerService {
    public interface Callback { void onMediaStateChanged(State state); }

    public static final class State {
        public final String packageName, title, artist, mediaId;
        public final Bitmap artwork;
        public final boolean playing, history, buffering;
        public final long actions, duration, seenAt;
        private final long position, update;
        private final float speed;

        private State(String pkg, String title, String artist, String id, Bitmap artwork, boolean playing,
                      boolean buffering, long actions, long position, long duration,
                      long update, float speed, boolean history, long seenAt) {
            packageName = pkg; this.title = title; this.artist = artist; mediaId = id;
            this.artwork = artwork; this.playing = playing; this.buffering = buffering;
            this.actions = actions; this.position = position; this.duration = duration;
            this.update = update; this.speed = speed; this.history = history; this.seenAt = seenAt;
        }
        public long positionNow() {
            return MediaTimeline.position(position, duration, update, speed,
                    playing && !history, SystemClock.elapsedRealtime());
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<MediaSession.Token, Observer> observers = new HashMap<>();
    private static Callback listener;
    private static MediaController activeController;
    private static State lastState;
    private static Context appContext;
    private static boolean serviceConnected;
    private static long lastRebindAt = -60000L, lastSavedAt;
    private static String clearedMedia = "";
    private static final Runnable saveProgress = new Runnable() {
        @Override public void run() {
            Context context = appContext;
            State state = lastState;
            if (context == null || state == null || state.history || !state.playing) return;
            if (hasNotificationAccess(context) && MediaHistoryStore.selected(context).contains(state.packageName)) {
                persist(context, state, true);
                MAIN.postDelayed(this, 15000L);
            }
        }
    };
    private MediaSessionManager.OnActiveSessionsChangedListener sessionsListener;

    private static final class Observer {
        final MediaController controller;
        final MediaController.Callback callback;
        Observer(MediaController controller, Context context) {
            this.controller = controller;
            callback = new MediaController.Callback() {
                @Override public void onPlaybackStateChanged(PlaybackState state) { refreshNow(context); }
                @Override public void onMetadataChanged(MediaMetadata metadata) { refreshNow(context); }
                @Override public void onSessionDestroyed() {
                    MAIN.postDelayed(() -> refreshNow(context), 150L);
                }
            };
        }
        void detach() {
            try { controller.unregisterCallback(callback); } catch (RuntimeException ignored) {}
        }
    }

    public static void setCallback(Callback cb) {
        listener = cb;
        if (cb != null) cb.onMediaStateChanged(lastState);
    }
    public static void clearCallback(Callback cb) { if (listener == cb) listener = null; }

    public static boolean hasNotificationAccess(Context ctx) {
        if (ctx == null) return false;
        ComponentName self = new ComponentName(ctx, MediaIslandListener.class);
        if (Build.VERSION.SDK_INT >= 27) {
            try {
                NotificationManager manager = ctx.getSystemService(NotificationManager.class);
                if (manager != null && manager.isNotificationListenerAccessGranted(self)) return true;
            } catch (RuntimeException ignored) {}
        }
        try {
            String enabled = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
            if (enabled != null) for (String entry : enabled.split(":")) {
                if (self.equals(ComponentName.unflattenFromString(entry.trim()))) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static void requestBinding(Context ctx) {
        long now = SystemClock.elapsedRealtime();
        if (serviceConnected || now - lastRebindAt < 30000L || !hasNotificationAccess(ctx)) return;
        lastRebindAt = now;
        try { NotificationListenerService.requestRebind(new ComponentName(ctx, MediaIslandListener.class)); }
        catch (RuntimeException ignored) {}
    }

    private static boolean usable(MediaController c) {
        return c != null && appContext != null && hasNotificationAccess(appContext);
    }

    public static boolean togglePlayPause() {
        MediaController c = activeController;
        if (!usable(c)) return false;
        try {
            PlaybackState ps = c.getPlaybackState();
            if (ps == null || !MediaTimeline.validState(ps.getState())) return false;
            boolean playing = MediaTimeline.moving(ps.getState());
            if (!MediaActions.canToggle(ps.getActions(), playing)) return false;
            long direct = playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY;
            if (MediaActions.supports(ps.getActions(), direct)) {
                if (playing) c.getTransportControls().pause(); else c.getTransportControls().play();
            } else {
                mediaButton(c, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            }
            return true;
        } catch (RuntimeException ignored) { return false; }
    }

    private static void mediaButton(MediaController c, int key) {
        long at = SystemClock.uptimeMillis();
        c.dispatchMediaButtonEvent(new android.view.KeyEvent(at, at, android.view.KeyEvent.ACTION_DOWN, key, 0));
        c.dispatchMediaButtonEvent(new android.view.KeyEvent(at, SystemClock.uptimeMillis(),
                android.view.KeyEvent.ACTION_UP, key, 0));
    }

    public static boolean skipToPrevious() { return skip(false); }
    public static boolean skipToNext() { return skip(true); }
    private static boolean skip(boolean next) {
        MediaController c = activeController;
        if (!usable(c)) return false;
        try {
            PlaybackState ps = c.getPlaybackState();
            long required = next ? PlaybackState.ACTION_SKIP_TO_NEXT : PlaybackState.ACTION_SKIP_TO_PREVIOUS;
            if (ps == null || !MediaActions.supports(ps.getActions(), required)) return false;
            if (next) c.getTransportControls().skipToNext(); else c.getTransportControls().skipToPrevious();
            return true;
        } catch (RuntimeException ignored) { return false; }
    }

    public static boolean openActiveSession(Context ctx) {
        MediaController c = activeController;
        State state = lastState;
        if (state == null || !hasNotificationAccess(ctx)) return false;
        // Never send a foreign or non-activity PendingIntent from a media session.
        if (!state.history && usable(c)) {
            try {
                PendingIntent source = c.getSessionActivity();
                if (source != null && c.getPackageName().equals(source.getCreatorPackage())
                        && (Build.VERSION.SDK_INT < 31 || source.isActivity())) {
                    source.send();
                    return true;
                }
            } catch (Exception ignored) {}
        }
        // There is no general Android API to resume a specific historical movie; return to its app.
        return openPackage(ctx, state.packageName);
    }

    private static boolean openPackage(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (launch == null) launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) return false;
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ctx.startActivity(launch);
            return true;
        } catch (Exception ignored) { return false; }
    }

    public static void refreshNow(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> refreshNow(app));
            return;
        }
        appContext = app;
        if (!hasNotificationAccess(app)) {
            clearObservers();
            activeController = null;
            emit(null);
            return;
        }
        requestBinding(app);
        try {
            MediaSessionManager manager = app.getSystemService(MediaSessionManager.class);
            if (manager != null) {
                updateFromControllers(app, manager.getActiveSessions(new ComponentName(app, MediaIslandListener.class)));
                return;
            }
        } catch (RuntimeException ignored) {}
        // Permission may have just been revoked; do not retain stale controls.
        clearObservers();
        activeController = null;
        emit(null);
    }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        serviceConnected = true;
        refreshNow(this);
        try {
            MediaSessionManager manager = getSystemService(MediaSessionManager.class);
            if (manager == null) return;
            removeSessionsListener();
            sessionsListener = controllers -> updateFromControllers(getApplicationContext(), controllers);
            manager.addOnActiveSessionsChangedListener(sessionsListener,
                    new ComponentName(this, MediaIslandListener.class), MAIN);
        } catch (RuntimeException ignored) {}
    }
    @Override public void onListenerDisconnected() {
        serviceConnected = false;
        cleanup();
        super.onListenerDisconnected();
    }
    @Override public void onDestroy() {
        serviceConnected = false;
        cleanup();
        super.onDestroy();
    }
    private void cleanup() {
        removeSessionsListener();
        if (hasNotificationAccess(this)) persist(this, lastState, true);
        clearObservers();
        activeController = null;
        emit(null);
    }
    private void removeSessionsListener() {
        if (sessionsListener == null) return;
        try {
            MediaSessionManager manager = getSystemService(MediaSessionManager.class);
            if (manager != null) manager.removeOnActiveSessionsChangedListener(sessionsListener);
        } catch (RuntimeException ignored) {}
        sessionsListener = null;
    }
    private static void clearObservers() {
        for (Observer observer : observers.values()) observer.detach();
        observers.clear();
    }

    private static void observeAll(Context context, List<MediaController> controllers) {
        Set<MediaSession.Token> present = new HashSet<>();
        if (controllers != null) for (MediaController controller : controllers) {
            try {
                MediaSession.Token token = controller.getSessionToken();
                present.add(token);
                if (!observers.containsKey(token)) {
                    Observer observer = new Observer(controller, context);
                    controller.registerCallback(observer.callback, MAIN);
                    observers.put(token, observer);
                }
            } catch (RuntimeException ignored) {}
        }
        for (MediaSession.Token token : new ArrayList<>(observers.keySet())) {
            if (!present.contains(token)) {
                Observer observer = observers.remove(token);
                if (observer != null) observer.detach();
            }
        }
    }

    private static String text(MediaMetadata metadata, String... keys) {
        if (metadata == null) return "";
        for (String key : keys) {
            CharSequence value = metadata.getText(key);
            if (value != null && !value.toString().trim().isEmpty()) return value.toString().trim();
        }
        return "";
    }

    private static State readState(MediaController controller, boolean artwork) {
        try {
            PlaybackState ps = controller.getPlaybackState();
            if (ps == null || !MediaTimeline.validState(ps.getState())) return null;
            boolean playing = MediaTimeline.moving(ps.getState());
            boolean buffering = ps.getState() == PlaybackState.STATE_BUFFERING || ps.getState() == PlaybackState.STATE_CONNECTING;
            MediaMetadata metadata = controller.getMetadata();
            String title = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE);
            String artist = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                    MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            String id = text(metadata, MediaMetadata.METADATA_KEY_MEDIA_ID);
            Bitmap art = null;
            if (artwork && metadata != null) {
                for (String key : new String[]{MediaMetadata.METADATA_KEY_DISPLAY_ICON,
                        MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART}) {
                    art = metadata.getBitmap(key);
                    if (art != null) break;
                }
                if (art != null && Math.max(art.getWidth(), art.getHeight()) > 256) {
                    float scale = 256f / Math.max(art.getWidth(), art.getHeight());
                    art = Bitmap.createScaledBitmap(art, Math.max(1, Math.round(art.getWidth() * scale)),
                            Math.max(1, Math.round(art.getHeight() * scale)), true);
                }
            }
            if (!playing && !buffering && title.isEmpty()) return null;
            long duration = metadata == null ? -1 : metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
            return new State(controller.getPackageName(), title, artist, id, art, playing, buffering,
                    ps.getActions(), ps.getPosition(), duration, ps.getLastPositionUpdateTime(),
                    ps.getPlaybackSpeed(), false, System.currentTimeMillis());
        } catch (RuntimeException ignored) { return null; }
    }

    private static boolean same(MediaController a, MediaController b) {
        try { return a != null && b != null && a.getSessionToken().equals(b.getSessionToken()); }
        catch (RuntimeException e) { return false; }
    }

    private static String mediaIdentity(State state) {
        return state == null ? "" : state.packageName + "\n" + state.mediaId + "\n" + state.title;
    }

    /** Clearing a record while its track plays must not immediately recreate the same record. */
    public static void clearHistory(Context context) {
        if (lastState != null && !lastState.history) clearedMedia = mediaIdentity(lastState);
        else clearedMedia = "";
        MediaHistoryStore.clear(context);
        if (lastState != null && lastState.history) emit(null);
    }

    private static void persist(Context context, State state, boolean force) {
        if (state == null || state.history || state.title.isEmpty() || !hasNotificationAccess(context)
                || !MediaHistoryStore.selected(context).contains(state.packageName)
                || (!clearedMedia.isEmpty() && clearedMedia.equals(mediaIdentity(state)))) return;
        // A paused session on its own is not proof of actual viewing. Update only a known record.
        MediaHistoryStore.Record old = MediaHistoryStore.read(context);
        boolean sameMedia = old != null && old.packageName.equals(state.packageName)
                && old.title.equals(state.title) && old.mediaId.equals(state.mediaId);
        if (!MediaTimeline.canRemember(true, true, state.playing, sameMedia)) return;
        long now = SystemClock.elapsedRealtime();
        if (!force && sameMedia && now - lastSavedAt < 15000L) return;
        MediaHistoryStore.save(context, state.packageName, state.title, state.artist, state.mediaId,
                state.positionNow(), state.duration, System.currentTimeMillis());
        lastSavedAt = now;
    }

    private static State history(Context context) {
        MediaHistoryStore.Record record = MediaHistoryStore.read(context);
        if (record == null) return null;
        try {
            PackageManager pm = context.getPackageManager();
            if (pm.getLeanbackLaunchIntentForPackage(record.packageName) == null
                    && pm.getLaunchIntentForPackage(record.packageName) == null) return null;
        } catch (RuntimeException ignored) { return null; }
        return new State(record.packageName, record.title, record.artist, record.mediaId, null,
                false, false, 0L, record.position, record.duration, 0, 0, true, record.seenAt);
    }

    private static void emit(State state) {
        lastState = state;
        MAIN.removeCallbacks(saveProgress);
        if (state != null && state.playing && appContext != null
                && MediaHistoryStore.selected(appContext).contains(state.packageName)) MAIN.postDelayed(saveProgress, 15000L);
        Callback cb = listener;
        if (cb != null) cb.onMediaStateChanged(state);
    }

    private static void updateFromControllers(Context app, List<MediaController> controllers) {
        appContext = app;
        if (!hasNotificationAccess(app)) {
            clearObservers(); activeController = null; emit(null); return;
        }
        observeAll(app, controllers);
        MediaController target = null;
        State chosen = null;
        int best = Integer.MIN_VALUE;
        long newest = -1;
        if (controllers != null) for (MediaController candidate : controllers) {
            State candidateState = readState(candidate, false);
            if (candidateState == null) continue;
            try {
                PlaybackState ps = candidate.getPlaybackState();
                if (ps == null) continue;
                MediaController.PlaybackInfo info = candidate.getPlaybackInfo();
                boolean local = info != null && info.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL;
                int score = MediaTimeline.score(ps.getState(), local, !candidateState.title.isEmpty(), same(candidate, activeController));
                long updated = ps.getLastPositionUpdateTime();
                if (score > best || (score == best && updated > newest)) {
                    best = score; newest = updated; target = candidate; chosen = candidateState;
                }
            } catch (RuntimeException ignored) {}
        }
        State previous = lastState;
        boolean switched = !same(activeController, target);
        activeController = target;
        if (chosen != null) {
            State full = readState(target, true);
            if (full != null) chosen = full;
        }
        if (previous != null && !previous.history && (switched || chosen == null
                || !previous.title.equals(chosen.title) || previous.playing != chosen.playing)) {
            // Observe the last genuine playback position even when Home makes a session disappear.
            persist(app, previous, true);
        }
        if (chosen != null) {
            if (!clearedMedia.equals(mediaIdentity(chosen))) clearedMedia = "";
            switchState(app, previous, chosen);
            emit(chosen);
        } else {
            clearedMedia = "";
            emit(history(app));
        }
    }

    private static void switchState(Context app, State previous, State chosen) {
        boolean changed = previous == null || previous.history || !previous.packageName.equals(chosen.packageName)
                || !previous.mediaId.equals(chosen.mediaId) || !previous.title.equals(chosen.title)
                || previous.playing != chosen.playing;
        persist(app, chosen, changed);
    }
}
