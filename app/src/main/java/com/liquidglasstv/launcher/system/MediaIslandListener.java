package com.liquidglasstv.launcher.system;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaDescription;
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
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/** MediaSession-only bridge. The notification grant is never used to read notification messages. */
public class MediaIslandListener extends NotificationListenerService {
    public interface Callback { void onMediaStateChanged(State state); }

    public static final class State {
        public final String packageName, title, artist, mediaId;
        public final Bitmap artwork;
        public final boolean playing, history, buffering, appOnly;
        public final long actions, duration, seenAt;
        private final long position, update, observedElapsed;
        private final int playbackState;
        private final float speed;

        private State(String pkg, String title, String artist, String id, Bitmap artwork, boolean playing,
                      boolean buffering, long actions, long position, long duration,
                      long update, float speed, boolean history, boolean appOnly, long seenAt, int playbackState) {
            packageName = pkg; this.title = title; this.artist = artist; mediaId = id;
            this.artwork = artwork; this.playing = playing; this.buffering = buffering;
            this.actions = actions; this.position = position; this.duration = duration;
            this.update = update; this.speed = speed; this.history = history; this.appOnly = appOnly; this.seenAt = seenAt;
            this.playbackState = playbackState; observedElapsed = SystemClock.elapsedRealtime();
        }
        public long positionNow() {
            return MediaTimeline.position(position, duration, update, speed,
                    playing && !history, SystemClock.elapsedRealtime());
        }
        long observedPosition() {
            return MediaTimeline.position(position, duration, update, speed,
                    playing && !history, observedElapsed);
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<MediaSession.Token, Observer> observers = new HashMap<>();
    private static final Map<String, MediaSessionSources.Published> published = new LinkedHashMap<>();
    private static final Set<MediaSession.Token> destroyedTokens = new HashSet<>();
    private static Set<String> publishedSelection = Collections.emptySet();
    private static MediaIslandListener connectedService;
    private static Callback listener;
    private static MediaController activeController;
    private static State lastState;
    private static Context appContext;
    private static boolean serviceConnected;
    private static long lastRebindAt = -60000L, lastSavedAt;
    private static final Set<String> clearedMedias = new HashSet<>();
    private static long clearedAt;
    private static final Runnable saveProgress = () -> {
        if (appContext != null && hasNotificationAccess(appContext)) refreshNow(appContext);
    };
    private MediaSessionManager.OnActiveSessionsChangedListener sessionsListener;
    private MediaKeyDiscovery mediaKeyDiscovery;
    private final MediaDiscoveryRefresh discoveryRefresh = new MediaDiscoveryRefresh(
            new MediaDiscoveryRefresh.Scheduler() {
                @Override public void schedule(Runnable callback) { MAIN.postDelayed(callback, 80L); }
                @Override public void cancel(Runnable callback) { MAIN.removeCallbacks(callback); }
            }, () -> {
                if (serviceConnected && connectedService == this && hasNotificationAccess(this)) refreshNow(this);
            });

    /** Keep the API 33 listener type behind its own class on older televisions. */
    @android.annotation.TargetApi(33)
    private final class MediaKeyDiscovery implements MediaSessionManager.OnMediaKeyEventSessionChangedListener {
        private final MediaSessionManager manager;
        MediaKeyDiscovery(MediaSessionManager manager) {
            this.manager = manager;
        }
        void start() { manager.addOnMediaKeyEventSessionChangedListener(getMainExecutor(), this); }
        void stop() { manager.removeOnMediaKeyEventSessionChangedListener(this); }
        @Override public void onMediaKeyEventSessionChanged(String pkg, MediaSession.Token token) {
            if (connectedService != MediaIslandListener.this || mediaKeyDiscovery != this
                    || !serviceConnected || !hasNotificationAccess(MediaIslandListener.this)) return;
            // Re-query the current target rather than treating an already stale event token as live.
            discoveryRefresh.mediaKeyChanged(!MediaHistoryStore.selected(MediaIslandListener.this).isEmpty());
        }
    }
    private static final class Observer {
        final MediaController controller;
        final MediaController.Callback callback;
        private final Context context;
        private boolean detached;
        private State lastObserved;
        private long titlelessMovingAt = -1;
        private long titlelessOpenedAt = -1;
        private String titlelessMovingId = "";
        private long titlelessMovingQueueId = -1;
        // A different terminal item must not become history by borrowing an
        // earlier titleless item's playback evidence, even on repeated queries.
        private boolean rejectedTerminalTransition;
        private boolean missing;
        private int presenceGeneration;

        Observer(MediaController controller, Context context) {
            this.controller = controller;
            this.context = context;
            callback = new MediaController.Callback() {
                @Override public void onPlaybackStateChanged(PlaybackState playback) {
                    if (detached) return;
                    // Use the event value itself: the session can disappear before a new active-session query.
                    notePlaybackState(playback);
                    capture(playback, safeMetadata(controller), true);
                    refreshNow(context);
                }
                @Override public void onMetadataChanged(MediaMetadata metadata) {
                    if (detached) return;
                    PlaybackState playback = safePlayback(controller);
                    // Do not substitute an old PLAYING state for a null current state.
                    // A terminal title-only sample must re-prove the same item below.
                    capture(playback, metadata, playback != null);
                    refreshNow(context);
                }
                @Override public void onQueueChanged(List<MediaSession.QueueItem> queue) {
                    if (detached) return;
                    PlaybackState playback = safePlayback(controller);
                    capture(playback, safeMetadata(controller), playback != null, queue);
                    refreshNow(context);
                }
                @Override public void onSessionDestroyed() {
                    if (detached) return;
                    // The last real metadata can arrive with the terminal callback. Only
                    // the bounded, exact-item evidence path may capture a missing title.
                    if (hasTitlelessEvidence())
                        capture(safePlayback(controller), safeMetadata(controller), false);
                    // Persist the last observed sample, not extrapolated playback after the player vanished.
                    if (lastObserved != null) persist(context, lastObserved, true, false);
                    MediaSession.Token token = controller.getSessionToken();
                    if (destroyedTokens.size() >= 64) destroyedTokens.clear();
                    destroyedTokens.add(token);
                    published.entrySet().removeIf(entry -> token.equals(entry.getValue().token));
                    MAIN.post(() -> refreshNow(context));
                }
            };
        }
        void capture(PlaybackState playback, MediaMetadata metadata, boolean positionVerified) {
            capture(playback, metadata, positionVerified, null);
        }

        void capture(PlaybackState playback, MediaMetadata metadata, boolean positionVerified,
                     List<MediaSession.QueueItem> observedQueue) {
            capture(playback, metadata, positionVerified, observedQueue, true);
        }

        void captureFromQuery(PlaybackState playback, MediaMetadata metadata, boolean positionVerified) {
            capture(playback, metadata, positionVerified, null, false);
        }

        private void capture(PlaybackState playback, MediaMetadata metadata, boolean positionVerified,
                             List<MediaSession.QueueItem> observedQueue, boolean fromCallback) {
            if (detached || !hasNotificationAccess(context)) return;
            try {
                String pkg = controller.getPackageName();
                if (!MediaHistoryStore.selected(context).contains(pkg)) {
                    clearHistoryEvidence();
                    return;
                }
                if (MediaDiagnostics.recording()) {
                    if (fromCallback) MediaDiagnostics.callback(pkg, playback);
                    noteDiagnosticMetadata(pkg, metadata, false);
                    noteDiagnosticEvidence(pkg, playback, metadata, false);
                }
                if (positionVerified) notePlaybackState(playback);
                boolean noPlayback = playback == null || playback.getState() == PlaybackState.STATE_NONE;
                State sample = readState(controller, playback, metadata, !noPlayback, true, observedQueue, noPlayback);
                if (sample == null) return;
                MediaHistoryStore.OpenedApp opened = MediaHistoryStore.readOpened(context);
                long queueId = playback == null ? MediaSession.QueueItem.UNKNOWN_ID : playback.getActiveQueueItemId();
                boolean sameOpenedApp = opened != null && opened.packageName.equals(sample.packageName);
                if (noPlayback) {
                    if (sample.title.isEmpty()) return;
                    MediaTimeline.TerminalTitleDecision decision = rejectedTerminalTransition
                            ? MediaTimeline.TerminalTitleDecision.CONFLICTING_IDENTITY
                            : MediaTimeline.terminalTitleDecision(true, true, titlelessOpenedAt,
                                    sameOpenedApp ? opened.seenAt : -1,
                                    titlelessMovingAt, SystemClock.elapsedRealtime(),
                                    titlelessMovingId, sample.mediaId, titlelessMovingQueueId, queueId);
                    if (MediaDiagnostics.recording()) MediaDiagnostics.terminalTitle(pkg, decision);
                    if (decision == MediaTimeline.TerminalTitleDecision.CONFLICTING_IDENTITY)
                        rejectedTerminalTransition = true;
                    if (decision != MediaTimeline.TerminalTitleDecision.ACCEPT) return;
                    // readState's terminal-only result carries neither position, duration,
                    // playback actions nor artwork. Consume the same-item evidence once.
                    clearTitlelessMoving();
                    captureState(sample, true, true);
                    return;
                }
                if (sample.title.isEmpty()) {
                    if (positionVerified) noteTitlelessMoving(sample, queueId, opened);
                    return;
                }
                if (!positionVerified && sample.playing
                        && !(sameOpenedApp && ((titlelessOpenedAt == opened.seenAt
                                && MediaTimeline.recentExactItem(
                                titlelessMovingAt, SystemClock.elapsedRealtime(), titlelessMovingId,
                                sample.mediaId, titlelessMovingQueueId, queueId))
                            || (lastObserved != null && MediaTimeline.sameExactItem(lastObserved.mediaId,
                                sample.mediaId, -1, -1))))) return;
                boolean terminalIdentityAllowed = sample.playing
                        || allowPausedTitle(sample, queueId, sameOpenedApp, !missing && positionVerified && !fromCallback);
                // If a sparse title arrives by callback, wait for the immediately following
                // discovery query to establish that this PAUSED session is still present.
                if (!terminalIdentityAllowed && hasTitlelessEvidence()
                        && !MediaTimeline.conflictingItem(titlelessMovingId, sample.mediaId,
                                titlelessMovingQueueId, queueId) && sample.position <= 0) return;
                boolean visiblePausedTitle = MediaTimeline.canRememberVisiblePausedTitle(true, true,
                        sample.playbackState, sameOpenedApp, !missing && positionVerified)
                        && terminalIdentityAllowed;
                boolean lateTitle = !sample.playing && terminalIdentityAllowed
                        && sameOpenedApp && titlelessOpenedAt == opened.seenAt
                        && (!positionVerified || sample.position <= 0)
                        && MediaTimeline.canCaptureLateTitle(true,
                        sameOpenedApp, true, sample.playbackState, titlelessMovingAt, SystemClock.elapsedRealtime(),
                        titlelessMovingId, sample.mediaId, titlelessMovingQueueId, queueId);
                if (sample.playing || lateTitle
                        || !MediaTimeline.sameExactItem(titlelessMovingId, sample.mediaId,
                                titlelessMovingQueueId, queueId)) clearTitlelessMoving();
                if (!positionVerified || lateTitle) sample = new State(sample.packageName, sample.title, sample.artist,
                        sample.mediaId, sample.artwork, sample.playing, sample.buffering, 0,
                        -1, sample.duration, 0, 0, false, false, sample.seenAt, sample.playbackState);
                captureState(sample, true, lateTitle || visiblePausedTitle);
            } catch (RuntimeException invalid) {}
        }

        void notePlaybackState(PlaybackState playback) {
            if (playback == null) return;
            int state = playback.getState();
            // Idle/NONE is a common terminal handoff. Retain the same-token
            // titleless item for its original bounded window, never indefinitely.
            if (!MediaTimeline.moving(state) && state != PlaybackState.STATE_PAUSED
                    && state != PlaybackState.STATE_STOPPED && state != PlaybackState.STATE_NONE)
                clearTitlelessMoving();
        }

        boolean allowPausedTitle(State sample, long queueId, boolean sameOpenedApp, boolean currentQuery) {
            if (rejectedTerminalTransition) return false;
            if (hasTitlelessEvidence() && !MediaTimeline.sameExactItem(titlelessMovingId,
                    sample.mediaId, titlelessMovingQueueId, queueId)) {
                // A missing ID is not proof of conflict. Still require exact item evidence for
                // detached, stopped, NONE/null sessions. A current PAUSED title can stand alone.
                if (MediaTimeline.conflictingItem(titlelessMovingId, sample.mediaId,
                        titlelessMovingQueueId, queueId)) {
                    rejectedTerminalTransition = true;
                    return false;
                }
                return MediaTimeline.currentSparsePausedTitle(true, !sample.title.isEmpty(),
                        sample.playbackState, sameOpenedApp, currentQuery && !missing,
                        titlelessMovingId, sample.mediaId, titlelessMovingQueueId, queueId, sample.position);
            }
            return true;
        }

        void noteTitlelessMoving(State sample, long queueId, MediaHistoryStore.OpenedApp opened) {
            if (!missing && sample != null && sample.playing && sample.title.isEmpty()) {
                if (opened == null || !opened.packageName.equals(sample.packageName)
                        || sample.seenAt < opened.seenAt) {
                    clearTitlelessMoving();
                    return;
                }
                rejectedTerminalTransition = false;
                titlelessMovingAt = SystemClock.elapsedRealtime();
                titlelessOpenedAt = opened.seenAt;
                titlelessMovingId = sample.mediaId;
                titlelessMovingQueueId = queueId;
            }
        }

        private void clearTitlelessMoving() {
            titlelessMovingAt = -1;
            titlelessOpenedAt = -1;
            titlelessMovingId = "";
            titlelessMovingQueueId = -1;
        }

        boolean hasTitlelessEvidence() {
            return titlelessMovingAt >= 0
                    && SystemClock.elapsedRealtime() - titlelessMovingAt <= MediaTimeline.LATE_TITLE_WINDOW_MS;
        }

        long missingGraceMs() {
            long remaining = titlelessMovingAt < 0 ? 0
                    : MediaTimeline.LATE_TITLE_WINDOW_MS - (SystemClock.elapsedRealtime() - titlelessMovingAt);
            return Math.max(1200L, remaining);
        }

        void captureState(State sample, boolean liveSample) {
            captureState(sample, liveSample, false);
        }

        private void captureState(State sample, boolean liveSample, boolean titleOnlyEvidence) {
            if (detached || sample == null || sample.title.isEmpty() || !hasNotificationAccess(context)
                    || !MediaHistoryStore.selected(context).contains(sample.packageName)) return;
            try {
                if (sample.playing) {
                    rejectedTerminalTransition = false;
                    clearTitlelessMoving();
                }
                boolean identityChanged = lastObserved != null
                        && !mediaIdentity(lastObserved).equals(mediaIdentity(sample));
                if (identityChanged) clearedMedias.remove(mediaIdentity(lastObserved));
                boolean changed = lastObserved == null || identityChanged
                        || sample.playbackState != lastObserved.playbackState
                        || sample.duration != lastObserved.duration
                        || (sample.position >= 0 && lastObserved.position < 0)
                        || (sample.artwork != null && lastObserved.artwork == null);
                if (sample.playing || sample.position > 0 || titleOnlyEvidence) lastObserved = sample;
                persist(context, sample, changed, liveSample, titleOnlyEvidence);
            } catch (RuntimeException invalid) {}
        }
        void clearHistoryEvidence() {
            lastObserved = null;
            clearTitlelessMoving();
            rejectedTerminalTransition = false;
        }
        void detach() {
            detached = true;
            clearHistoryEvidence();
            try { controller.unregisterCallback(callback); } catch (RuntimeException ignored) {}
        }
    }

    private static PlaybackState safePlayback(MediaController controller) {
        try { return controller.getPlaybackState(); } catch (RuntimeException ignored) { return null; }
    }

    private static MediaMetadata safeMetadata(MediaController controller) {
        try { return controller.getMetadata(); } catch (RuntimeException ignored) { return null; }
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
        if (state == null || (!state.appOnly && !hasNotificationAccess(ctx))
                || (state.history && !MediaHistoryStore.selected(ctx).contains(state.packageName))) return false;
        // Never send a foreign or non-activity PendingIntent from a media session.
        if (!state.history && usable(c)) {
            try {
                PendingIntent source = c.getSessionActivity();
                if (source != null && c.getPackageName().equals(source.getCreatorPackage())
                        && (Build.VERSION.SDK_INT < 31 || source.isActivity())) {
                    source.send();
                    MediaHistoryStore.recordOpened(ctx, state.packageName);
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
            MediaHistoryStore.recordOpened(ctx, pkg);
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
            MediaDiagnostics.beginScan(app);
            clearObservers();
            clearPublished();
            activeController = null;
            emit(history(app, false));
            return;
        }
        requestBinding(app);
        List<MediaController> active = Collections.emptyList();
        try {
            MediaSessionManager manager = app.getSystemService(MediaSessionManager.class);
            if (manager != null) active = manager.getActiveSessions(new ComponentName(app, MediaIslandListener.class));
        } catch (RuntimeException ignored) {}
        updateFromControllers(app, active);
    }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        serviceConnected = true;
        connectedService = this;
        publishedSelection = Collections.emptySet();
        discoveryRefresh.cancel();
        removeSessionsListener();
        removeMediaKeyListener();
        MediaSessionManager manager = getSystemService(MediaSessionManager.class);
        if (manager != null) {
            try {
                sessionsListener = controllers -> {
                    if (connectedService == this && serviceConnected)
                        updateFromControllers(getApplicationContext(), controllers);
                };
                manager.addOnActiveSessionsChangedListener(sessionsListener,
                        new ComponentName(this, MediaIslandListener.class), MAIN);
            } catch (RuntimeException ignored) {}
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    mediaKeyDiscovery = new MediaKeyDiscovery(manager);
                    mediaKeyDiscovery.start();
                } catch (RuntimeException ignored) { removeMediaKeyListener(); }
            }
        }
        // Subscribe before the initial snapshot to close the registration window.
        refreshNow(this);
    }
    @Override public void onListenerDisconnected() {
        cleanup();
        super.onListenerDisconnected();
    }
    @Override public void onDestroy() {
        cleanup();
        super.onDestroy();
    }
    private void cleanup() {
        discoveryRefresh.cancel();
        removeSessionsListener();
        removeMediaKeyListener();
        if (connectedService != this) return;
        serviceConnected = false;
        if (hasNotificationAccess(this)) persist(this, lastState, true, false);
        connectedService = null;
        clearPublished();
        clearObservers();
        activeController = null;
        emit(history(this, hasNotificationAccess(this)));
    }
    private static void clearPublished() {
        published.clear();
        selectedMoving = false;
        destroyedTokens.clear();
        publishedSelection = Collections.emptySet();
    }

    /** Rescan only on connection or an explicit selection change. No text/body/icon notification fields. */
    private static void syncPublished(Context context, Set<String> selected) {
        if (selected.equals(publishedSelection)) return;
        published.clear();
        publishedSelection = new HashSet<>(selected);
        if (selected.isEmpty() || connectedService == null || !hasNotificationAccess(context)) return;
        try {
            StatusBarNotification[] active = connectedService.getActiveNotifications();
            if (active == null) return;
            for (StatusBarNotification notification : active) {
                if (published.size() >= 32) break;
                updatePublished(notification, selected);
            }
        } catch (RuntimeException ignored) {}
    }

    private static MediaDiscoveryRefresh.Publication updatePublished(StatusBarNotification notification, Set<String> selected) {
        if (notification == null) return MediaDiscoveryRefresh.Publication.NONE;
        String key = notification.getKey();
        MediaSessionSources.Published previous = published.get(key);
        MediaSessionSources.Published next = MediaSessionSources.mediaToken(notification, selected);
        if (next == null || destroyedTokens.contains(next.token)) {
            return published.remove(key) != null ? MediaDiscoveryRefresh.Publication.CHANGED
                    : MediaDiscoveryRefresh.Publication.NONE;
        }
        if (previous != null && previous.token.equals(next.token) && previous.pkg.equals(next.pkg))
            return MediaDiscoveryRefresh.Publication.SAME_TOKEN;
        if (published.size() >= 32 && previous == null) return MediaDiscoveryRefresh.Publication.NONE;
        published.put(key, next);
        return MediaDiscoveryRefresh.Publication.CHANGED;
    }

    @Override public void onNotificationPosted(StatusBarNotification notification) {
        if (!serviceConnected || connectedService != this || !hasNotificationAccess(this) || notification == null) return;
        Set<String> selected = MediaHistoryStore.selected(this);
        if (selected.contains(notification.getPackageName()))
            discoveryRefresh.notification(updatePublished(notification, selected));
    }

    @Override public void onNotificationRemoved(StatusBarNotification notification) {
        if (!serviceConnected || connectedService != this || notification == null) return;
        if (published.remove(notification.getKey()) != null)
            discoveryRefresh.notification(MediaDiscoveryRefresh.Publication.CHANGED);
    }

    private void removeMediaKeyListener() {
        if (Build.VERSION.SDK_INT >= 33 && mediaKeyDiscovery != null) {
            try { mediaKeyDiscovery.stop(); } catch (RuntimeException ignored) {}
        }
        mediaKeyDiscovery = null;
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
        Set<String> selected = MediaHistoryStore.selected(context);
        if (controllers != null) for (MediaController controller : controllers) {
            try {
                MediaSession.Token token = controller.getSessionToken();
                present.add(token);
                Observer observer = observers.get(token);
                if (observer == null) {
                    observer = new Observer(controller, context);
                    controller.registerCallback(observer.callback, MAIN);
                    observers.put(token, observer);
                }
                if (observer.missing) {
                    observer.missing = false;
                    observer.presenceGeneration++;
                }
            } catch (RuntimeException ignored) {}
        }
        for (MediaSession.Token token : new ArrayList<>(observers.keySet())) {
            if (present.contains(token)) continue;
            Observer observer = observers.get(token);
            if (observer == null) continue;
            boolean remember = false;
            try { remember = selected.contains(observer.controller.getPackageName()); }
            catch (RuntimeException ignored) {}
            if (remember && !destroyedTokens.contains(token)) {
                if (!observer.missing) {
                    // HOME can remove a session from the active list before its final queued metadata
                    // or paused-state event arrives. Keep the listener for a bounded grace period only;
                    // it is absent from UI/control selection throughout.
                    observer.missing = true;
                    int generation = ++observer.presenceGeneration;
                    if (observer.hasTitlelessEvidence()) {
                        // One bounded same-token probe if the OEM drops the callback with Home.
                        // It is not a new active session and cannot supply inferred progress.
                        MAIN.postDelayed(() -> {
                            if (observer.missing && generation == observer.presenceGeneration
                                    && observers.get(token) == observer && observer.hasTitlelessEvidence()
                                    && !destroyedTokens.contains(token)) {
                                observer.captureFromQuery(safePlayback(observer.controller),
                                        safeMetadata(observer.controller), false);
                                refreshNow(context);
                            }
                        }, 450L);
                    }
                    MAIN.postDelayed(() -> {
                        if (observer.missing && generation == observer.presenceGeneration
                                && observers.get(token) == observer) {
                            observers.remove(token);
                            observer.detach();
                        }
                    }, observer.missingGraceMs());
                }
            } else {
                observers.remove(token);
                observer.detach();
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

    private static String text(CharSequence text) {
        return text == null ? "" : text.toString().trim();
    }

    private static MediaDescription activeQueueItem(MediaController controller, PlaybackState playback,
                                                    List<MediaSession.QueueItem> observedQueue) {
        if (playback == null || playback.getActiveQueueItemId() == MediaSession.QueueItem.UNKNOWN_ID) return null;
        try {
            List<MediaSession.QueueItem> queue = observedQueue != null ? observedQueue : controller.getQueue();
            if (queue != null) for (MediaSession.QueueItem item : queue) {
                if (item != null && MediaTimeline.activeQueueItem(playback.getActiveQueueItemId(), item.getQueueId()))
                    return item.getDescription();
            }
        } catch (RuntimeException ignored) {}
        return null;
    }

    private static void noteDiagnosticMetadata(String pkg, MediaMetadata metadata, boolean meaningfulQueueTitle) {
        if (!MediaDiagnostics.recording()) return;
        try {
            String label = MediaHistoryStore.appLabel(appContext, pkg);
            String display = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            String title = text(metadata, MediaMetadata.METADATA_KEY_TITLE);
            boolean displayReal = MediaTimeline.meaningfulTitle(display, pkg, label);
            boolean titleReal = MediaTimeline.meaningfulTitle(title, pkg, label);
            MediaDiagnostics.metadata(pkg, !display.isEmpty(), displayReal, !title.isEmpty(), titleReal,
                    displayReal || titleReal || meaningfulQueueTitle,
                    metadata != null && metadata.getLong(MediaMetadata.METADATA_KEY_DURATION) > 0);
        } catch (RuntimeException ignored) {
            // Diagnostics must never alter playback/history handling.
        }
    }

    private static void noteDiagnosticEvidence(String pkg, PlaybackState playback,
                                               MediaMetadata metadata, boolean exactQueueTitle) {
        if (!MediaDiagnostics.recording()) return;
        try {
            MediaDiagnostics.evidence(pkg, playback == null,
                    playback != null && playback.getState() == PlaybackState.STATE_NONE,
                    !text(metadata, MediaMetadata.METADATA_KEY_MEDIA_ID).isEmpty(),
                    playback != null && playback.getActiveQueueItemId() != MediaSession.QueueItem.UNKNOWN_ID,
                    exactQueueTitle);
        } catch (RuntimeException ignored) {}
    }

    public static String diagnosticsReport(Context context) {
        return MediaDiagnostics.report(context, hasNotificationAccess(context), serviceConnected);
    }

    private static State readState(MediaController controller, boolean artwork) {
        return readState(controller, safePlayback(controller), safeMetadata(controller), artwork, false);
    }

    private static State readState(MediaController controller, PlaybackState ps, MediaMetadata metadata,
                                   boolean artwork, boolean allowResumePoint) {
        return readState(controller, ps, metadata, artwork, allowResumePoint, null);
    }

    private static State readState(MediaController controller, PlaybackState ps, MediaMetadata metadata,
                                   boolean artwork, boolean allowResumePoint,
                                   List<MediaSession.QueueItem> observedQueue) {
        return readState(controller, ps, metadata, artwork, allowResumePoint, observedQueue, false);
    }

    private static State readState(MediaController controller, PlaybackState ps, MediaMetadata metadata,
                                   boolean artwork, boolean allowResumePoint,
                                   List<MediaSession.QueueItem> observedQueue, boolean allowTerminalTitle) {
        try {
            boolean terminal = allowTerminalTitle && (ps == null || ps.getState() == PlaybackState.STATE_NONE);
            if (!terminal && (ps == null || (!MediaTimeline.validState(ps.getState())
                    && !(allowResumePoint && ps.getState() == PlaybackState.STATE_STOPPED)))) return null;
            boolean playing = !terminal && MediaTimeline.moving(ps.getState());
            boolean buffering = !terminal && (ps.getState() == PlaybackState.STATE_BUFFERING || ps.getState() == PlaybackState.STATE_CONNECTING);
            String pkg = controller.getPackageName();
            String appLabel = MediaHistoryStore.appLabel(appContext, pkg);
            String displayTitle = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            String metadataTitle = text(metadata, MediaMetadata.METADATA_KEY_TITLE);
            String title = MediaTimeline.firstMeaningfulTitle(displayTitle, metadataTitle, pkg, appLabel);
            String artist = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                    MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            String id = text(metadata, MediaMetadata.METADATA_KEY_MEDIA_ID);
            String metadataId = id;
            MediaDescription activeItem = (title.isEmpty() || !id.isEmpty())
                    ? activeQueueItem(controller, ps, observedQueue) : null;
            boolean conflict = activeItem != null && !id.isEmpty() && !text(activeItem.getMediaId()).isEmpty()
                    && !id.equals(text(activeItem.getMediaId()));
            MediaDescription queued = title.isEmpty() || conflict ? activeItem : null;
            if (queued != null) {
                String queuedTitle = text(queued.getTitle());
                title = MediaTimeline.meaningfulTitle(queuedTitle, pkg, appLabel) ? queuedTitle : "";
                artist = text(queued.getSubtitle());
                id = text(queued.getMediaId());
            }
            if (MediaDiagnostics.recording() && appContext != null && MediaHistoryStore.selected(appContext).contains(pkg)) {
                noteDiagnosticMetadata(pkg, metadata, queued != null && !title.isEmpty());
                noteDiagnosticEvidence(pkg, ps, metadata, queued != null && !title.isEmpty());
            }
            if (terminal) {
                if (title.isEmpty()) return null;
                // This path is only for the owning selected observer. A genuine
                // terminal title is not proof of position or currently active playback.
                return new State(pkg, title, artist, id, null, false, false, 0,
                        -1, -1, 0, 0, false, false, System.currentTimeMillis(), PlaybackState.STATE_NONE);
            }
            Bitmap art = null;
            if (artwork) {
                // If the title came from an exact active queue item, only use its own artwork.
                if (queued != null) art = queued.getIconBitmap();
                else if (metadata != null) {
                    for (String key : new String[]{MediaMetadata.METADATA_KEY_DISPLAY_ICON,
                            MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART}) {
                        art = metadata.getBitmap(key);
                        if (art != null) break;
                    }
                }
                if (art != null && Math.max(art.getWidth(), art.getHeight()) > 256) {
                    float scale = 256f / Math.max(art.getWidth(), art.getHeight());
                    art = Bitmap.createScaledBitmap(art, Math.max(1, Math.round(art.getWidth() * scale)),
                            Math.max(1, Math.round(art.getHeight() * scale)), true);
                }
            }
            if (!playing && !buffering && title.isEmpty()) return null;
            // Current metadata can supplement the exact queue item unless their explicit IDs conflict.
            boolean mismatched = queued != null && !metadataId.isEmpty() && !id.isEmpty() && !metadataId.equals(id);
            long duration = mismatched || metadata == null ? -1 : metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
            if (duration <= 0) duration = -1;
            return new State(pkg, title, artist, id, art, playing, buffering,
                    ps.getActions(), ps.getPosition(), duration, ps.getLastPositionUpdateTime(),
                    ps.getPlaybackSpeed(), false, false, System.currentTimeMillis(), ps.getState());
        } catch (RuntimeException ignored) { return null; }
    }

    private static boolean same(MediaController a, MediaController b) {
        try { return a != null && b != null && a.getSessionToken().equals(b.getSessionToken()); }
        catch (RuntimeException e) { return false; }
    }

    private static String mediaIdentity(State state) {
        return state == null ? "" : state.packageName + "\n" + state.mediaId + "\n" + state.title;
    }

    /** Deselecting an app erases observer-held history evidence even if it is still active. */
    static void historyDeselected(String pkg) {
        if (pkg == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> historyDeselected(pkg));
            return;
        }
        clearedMedias.removeIf(identity -> identity.startsWith(pkg + "\n"));
        for (Observer observer : observers.values()) {
            try {
                if (pkg.equals(observer.controller.getPackageName())) observer.clearHistoryEvidence();
            } catch (RuntimeException ignored) {}
        }
    }

    /** Clearing a record while its track plays must not immediately recreate the same record. */
    public static void clearHistory(Context context) {
        clearedMedias.clear();
        clearedAt = System.currentTimeMillis();
        if (lastState != null && !lastState.history) clearedMedias.add(mediaIdentity(lastState));
        for (Observer observer : observers.values()) {
            if (observer.lastObserved != null && clearedMedias.size() < 32)
                clearedMedias.add(mediaIdentity(observer.lastObserved));
            observer.clearHistoryEvidence();
        }
        MediaHistoryStore.clear(context);
        if (lastState != null && lastState.history) emit(null);
    }

    private static void persist(Context context, State state, boolean force, boolean liveSample) {
        persist(context, state, force, liveSample, false);
    }

    private static void persist(Context context, State state, boolean force, boolean liveSample,
                                boolean titleOnlyEvidence) {
        if (state == null || state.history || state.title.isEmpty() || !hasNotificationAccess(context)
                || !MediaHistoryStore.selected(context).contains(state.packageName)) return;
        // Only a genuinely observed, explicitly opened selected app may contribute
        // a paused title without a resume point. This records last media, not a claim
        // that the viewer watched it. Other paused/stopped sessions still need evidence.
        MediaHistoryStore.Record old = MediaHistoryStore.read(context);
        boolean sameMedia = old != null && old.packageName.equals(state.packageName)
                && old.title.equals(state.title) && old.mediaId.equals(state.mediaId);
        MediaHistoryStore.OpenedApp opened = MediaHistoryStore.readOpened(context);
        boolean sameOpenedApp = opened != null && opened.packageName.equals(state.packageName);
        String identity = mediaIdentity(state);
        if (clearedMedias.contains(identity)) {
            if (!sameOpenedApp || opened.seenAt <= clearedAt) return;
            clearedMedias.remove(identity);
        }
        if (!MediaTimeline.canRemember(true, true, state.playing, sameMedia)
                && !MediaTimeline.canRememberResumePoint(true, true, state.playbackState, state.position, sameOpenedApp)
                && !(titleOnlyEvidence && sameOpenedApp)) return;
        // A callback or destroyed session that was observed before the current stored item cannot replace it.
        if (old != null && state.seenAt < old.seenAt && !liveSample) return;
        if (opened != null && !MediaTimeline.mayRememberAfterOpening(opened.seenAt, state.seenAt,
                old == null ? 0 : old.seenAt, state.playing, sameOpenedApp)) return;
        long now = SystemClock.elapsedRealtime();
        if (!force && sameMedia && now - lastSavedAt < 15000L) return;
        MediaHistoryStore.save(context, state.packageName, state.title, state.artist, state.mediaId,
                (state.playbackState == PlaybackState.STATE_PAUSED || state.playbackState == PlaybackState.STATE_STOPPED)
                        && state.position <= 0 ? -1
                        : (liveSample ? state.positionNow() : state.observedPosition()), state.duration,
                liveSample ? System.currentTimeMillis() : state.seenAt, state.artwork, !sameMedia,
                state.playbackState == PlaybackState.STATE_NONE || MediaTimeline.unidentifiedPausedTitleOnly(
                        state.playbackState, state.mediaId, state.position));
        lastSavedAt = now;
        if (MediaDiagnostics.recording()) {
            MediaHistoryStore.Record stored = MediaHistoryStore.read(context);
            if (stored != null && stored.packageName.equals(state.packageName)
                    && stored.title.equals(state.title)) MediaDiagnostics.historySaved(state.packageName);
        }
    }

    private static boolean canOpen(Context context, String pkg) {
        try {
            PackageManager pm = context.getPackageManager();
            return pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null;
        } catch (RuntimeException ignored) { return false; }
    }

    private static State history(Context context, boolean mediaAllowed) {
        MediaHistoryStore.Record record = mediaAllowed ? MediaHistoryStore.read(context) : null;
        if (record != null && !canOpen(context, record.packageName)) record = null;
        MediaHistoryStore.OpenedApp opened = MediaHistoryStore.readOpened(context);
        if (opened != null && canOpen(context, opened.packageName)
                && MediaTimeline.preferOpened(opened.seenAt, record == null ? 0 : record.seenAt,
                record != null && opened.packageName.equals(record.packageName))) {
            // No fabricated title, timeline, transport controls or claim of viewing.
            return new State(opened.packageName, "", "", "", null, false, false, 0,
                    -1, -1, 0, 0, true, true, opened.seenAt, PlaybackState.STATE_NONE);
        }
        if (record == null) return null;
        return new State(record.packageName, record.title, record.artist, record.mediaId, record.artwork(),
                false, false, 0L, record.position, record.duration, 0, 0, true, false, record.seenAt,
                PlaybackState.STATE_NONE);
    }

    private static boolean selectedMoving;
    private static void emit(State state) {
        lastState = state;
        MAIN.removeCallbacks(saveProgress);
        if (selectedMoving && appContext != null && hasNotificationAccess(appContext)) MAIN.postDelayed(saveProgress, 15000L);
        Callback cb = listener;
        if (cb != null) cb.onMediaStateChanged(state);
    }

    private static void updateFromControllers(Context app, List<MediaController> controllers) {
        appContext = app;
        selectedMoving = false;
        MediaDiagnostics.beginScan(app);
        if (!hasNotificationAccess(app)) {
            clearObservers(); clearPublished(); activeController = null; emit(history(app, false)); return;
        }
        Set<String> selected = MediaHistoryStore.selected(app);
        syncPublished(app, selected);
        Set<MediaSession.Token> diagActive = new HashSet<>();
        if (MediaDiagnostics.recording() && controllers != null)
            for (MediaController controller : controllers) {
                try { diagActive.add(controller.getSessionToken()); } catch (RuntimeException ignored) {}
            }
        controllers = MediaSessionSources.collect(app, controllers, published, selected);
        controllers.removeIf(controller -> {
            try { return destroyedTokens.contains(controller.getSessionToken()); }
            catch (RuntimeException invalid) { return true; }
        });
        observeAll(app, controllers);
        MediaController target = null;
        State chosen = null;
        int best = Integer.MIN_VALUE;
        long newest = -1;
        MediaController historyTarget = null;
        State historySample = null;
        boolean historyTitleOnly = false;
        int historyBest = Integer.MIN_VALUE;
        long historyNewest = -1;
        MediaHistoryStore.OpenedApp opened = MediaHistoryStore.readOpened(app);
        MediaHistoryStore.Record old = MediaHistoryStore.read(app);
        if (controllers != null) for (MediaController candidate : controllers) {
            try {
                PlaybackState ps = safePlayback(candidate);
                MediaMetadata metadata = safeMetadata(candidate);
                if (MediaDiagnostics.recording()) {
                    String pkg = candidate.getPackageName();
                    if (selected.contains(pkg)) {
                        MediaSession.Token token = candidate.getSessionToken();
                        boolean active = diagActive.contains(token);
                        boolean notification = false;
                        for (MediaSessionSources.Published entry : published.values())
                            if (token.equals(entry.token) && pkg.equals(entry.pkg)) { notification = true; break; }
                        MediaDiagnostics.source(pkg, active, notification, !active && !notification,
                                opened != null && opened.packageName.equals(pkg), ps);
                        noteDiagnosticMetadata(pkg, metadata, false);
                        noteDiagnosticEvidence(pkg, ps, metadata, false);
                    } else if (opened != null && ps != null && MediaTimeline.validState(ps.getState())) {
                        MediaDiagnostics.foreignOwner();
                    }
                }
                if (ps == null || ps.getState() == PlaybackState.STATE_NONE) {
                    if (selected.contains(candidate.getPackageName())) {
                        Observer observed = observers.get(candidate.getSessionToken());
                        if (observed != null && observed.hasTitlelessEvidence())
                            observed.captureFromQuery(ps, metadata, ps != null);
                    }
                    continue;
                }
                boolean local = false;
                try {
                    MediaController.PlaybackInfo info = candidate.getPlaybackInfo();
                    local = info != null && info.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL;
                } catch (RuntimeException ignored) {}
                long updated = ps.getLastPositionUpdateTime();
                State candidateState = readState(candidate, ps, metadata, false, false);
                if (selected.contains(candidate.getPackageName())) {
                    // History records independently of the visible player. Even a stopped session
                    // may report an explicit resume point for the app just opened by the user.
                    Observer observed = observers.get(candidate.getSessionToken());
                    if (observed != null) observed.notePlaybackState(ps);
                    State record = candidateState != null ? candidateState : readState(candidate, ps, metadata, false, true);
                    if (record != null) {
                        selectedMoving |= record.playing;
                        if (observed != null && record.title.isEmpty()) observed.noteTitlelessMoving(record, ps.getActiveQueueItemId(), opened);
                        else if (observed != null && observed.hasTitlelessEvidence() && !record.playing)
                            observed.captureFromQuery(ps, metadata, true);
                        boolean sameOpened = opened != null && opened.packageName.equals(record.packageName);
                        boolean sameRecorded = old != null && old.packageName.equals(record.packageName)
                                && old.title.equals(record.title) && old.mediaId.equals(record.mediaId);
                        boolean visiblePausedTitle = MediaTimeline.canRememberVisiblePausedTitle(true,
                                !record.title.isEmpty(), record.playbackState, sameOpened, candidateState != null)
                                && (observed == null || observed.allowPausedTitle(record, ps.getActiveQueueItemId(),
                                        sameOpened, candidateState != null));
                        if (!record.title.isEmpty()
                                && (MediaTimeline.canRemember(true, true, record.playing, sameRecorded)
                                || MediaTimeline.canRememberResumePoint(true, true, record.playbackState,
                                record.position, sameOpened) || visiblePausedTitle)) {
                            int historyScore = record.playing ? 300 : 100;
                            if (sameOpened) historyScore += 400;
                            if (historyScore > historyBest || (historyScore == historyBest && updated > historyNewest)) {
                                historyBest = historyScore;
                                historyNewest = updated;
                                historyTarget = candidate;
                                historySample = record;
                                historyTitleOnly = visiblePausedTitle;
                            }
                        }
                    }
                }
                if (candidateState == null) continue;
                int score = MediaTimeline.score(ps.getState(), local, !candidateState.title.isEmpty(), same(candidate, activeController));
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
            else { chosen = null; activeController = null; }
        }
        if (previous != null && !previous.history && (switched || chosen == null
                || !previous.title.equals(chosen.title) || previous.playing != chosen.playing)) {
            // Observe the last genuine playback position even when Home makes a session disappear.
            // The first-pass selected history sample already captured any
            // eligible visible paused title. Do not authorize a new paused
            // record here: it may be a conflicting terminal item.
            persist(app, previous, true, false);
        }
        if (historyTarget != null) {
            // The first sample was genuine even if the session disappears during
            // the second (artwork) read. Never substitute a different item from
            // that later read, and never lose the title just because callback
            // registration failed or the session immediately died.
            Observer observer = observers.get(historyTarget.getSessionToken());
            State full = readState(historyTarget, safePlayback(historyTarget), safeMetadata(historyTarget), true, true);
            boolean fullSame = full != null && mediaIdentity(full).equals(mediaIdentity(historySample));
            if (fullSame && MediaTimeline.keepFirstHistorySample(historySample.playing,
                    historySample.position, full.playing, full.position)) fullSame = false;
            State observed = fullSame ? full : historySample;
            if (observer != null) observer.captureState(observed, fullSame, historyTitleOnly);
            else persist(app, observed, true, fullSame, historyTitleOnly);
        }
        if (chosen != null) {
            State remembered = history(app, true);
            if (!chosen.playing && !chosen.buffering && remembered != null
                    && !remembered.packageName.equals(chosen.packageName)
                    && opened != null && remembered.packageName.equals(opened.packageName)) {
                activeController = null;
                emit(remembered);
            } else {
                emit(chosen);
            }
        } else {
            emit(history(app, true));
        }
    }

}
