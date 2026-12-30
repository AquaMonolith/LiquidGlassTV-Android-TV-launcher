package com.liquidglasstv.launcher.system;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;

import java.util.List;

/** Bridges genuine media sessions into the launcher. Calls are confined to the main looper. */
public class MediaIslandListener extends NotificationListenerService {
    public interface Callback { void onMediaStateChanged(State state); }

    public static final class State {
        public final String packageName, title, artist;
        public final Bitmap artwork;
        public final boolean playing;
        public final long actions;

        private State(String packageName, String title, String artist, Bitmap artwork,
                      boolean playing, long actions) {
            this.packageName = packageName;
            this.title = title;
            this.artist = artist;
            this.artwork = artwork;
            this.playing = playing;
            this.actions = actions;
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Callback listener;
    private static MediaController activeController;
    private static MediaController.Callback controllerCallback;
    private static State lastState;
    private MediaSessionManager.OnActiveSessionsChangedListener sessionsListener;

    public static void setCallback(Callback cb) {
        listener = cb;
        if (cb != null) cb.onMediaStateChanged(lastState);
    }

    public static void clearCallback(Callback cb) {
        if (listener == cb) listener = null;
    }

    public static boolean hasNotificationAccess(Context ctx) {
        if (ctx == null) return false;
        try {
            String enabled = Settings.Secure.getString(
                    ctx.getContentResolver(), "enabled_notification_listeners");
            if (enabled == null || enabled.isEmpty()) return false;
            ComponentName self = new ComponentName(ctx, MediaIslandListener.class);
            for (String entry : enabled.split(":")) {
                if (self.equals(ComponentName.unflattenFromString(entry.trim()))) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static boolean togglePlayPause() {
        MediaController c = activeController;
        if (c == null) return false;
        try {
            PlaybackState ps = c.getPlaybackState();
            if (ps == null) return false;
            boolean playing = ps.getState() == PlaybackState.STATE_PLAYING;
            if (!MediaActions.canToggle(ps.getActions(), playing)) return false;
            long direct = playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY;
            if (MediaActions.supports(ps.getActions(), direct)) {
                if (playing) c.getTransportControls().pause();
                else c.getTransportControls().play();
            } else {
                // Some players advertise only the combined play/pause action.
                c.dispatchMediaButtonEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                c.dispatchMediaButtonEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
            }
            return true;
        } catch (Exception ignored) { return false; }
    }

    public static boolean skipToPrevious() { return skip(false); }
    public static boolean skipToNext() { return skip(true); }

    private static boolean skip(boolean next) {
        MediaController c = activeController;
        if (c == null) return false;
        try {
            PlaybackState ps = c.getPlaybackState();
            long required = next ? PlaybackState.ACTION_SKIP_TO_NEXT : PlaybackState.ACTION_SKIP_TO_PREVIOUS;
            if (ps == null || !MediaActions.supports(ps.getActions(), required)) return false;
            if (next) c.getTransportControls().skipToNext();
            else c.getTransportControls().skipToPrevious();
            return true;
        } catch (Exception ignored) { return false; }
    }

    public static boolean openActiveSession(Context ctx) {
        MediaController c = activeController;
        if (c == null) return false;
        try {
            PendingIntent source = c.getSessionActivity();
            if (source != null) {
                source.send();
                return true;
            }
        } catch (Exception ignored) {}
        return openPackage(ctx, c.getPackageName());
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
        try {
            MediaSessionManager msm = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) {
                updateFromControllers(app,
                        msm.getActiveSessions(new ComponentName(app, MediaIslandListener.class)));
                return;
            }
        } catch (SecurityException ignored) {
            // Access was denied or revoked. Never keep stale controls.
        }
        updateFromControllers(app, null);
    }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        refreshNow(this);
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return;
            removeSessionsListener();
            sessionsListener = controllers -> updateFromControllers(getApplicationContext(), controllers);
            msm.addOnActiveSessionsChangedListener(sessionsListener,
                    new ComponentName(this, MediaIslandListener.class), MAIN);
        } catch (Exception ignored) {}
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
        removeSessionsListener();
        detachControllerCallback();
        activeController = null;
        emit(null);
    }

    private void removeSessionsListener() {
        if (sessionsListener == null) return;
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) msm.removeOnActiveSessionsChangedListener(sessionsListener);
        } catch (Exception ignored) {}
        sessionsListener = null;
    }

    private static void detachControllerCallback() {
        if (activeController != null && controllerCallback != null) {
            try { activeController.unregisterCallback(controllerCallback); } catch (Exception ignored) {}
        }
        controllerCallback = null;
    }

    private static void attachControllerCallback(final Context app, final MediaController controller) {
        controllerCallback = new MediaController.Callback() {
            @Override public void onPlaybackStateChanged(PlaybackState state) {
                if (activeController == controller) refreshNow(app);
            }

            @Override public void onMetadataChanged(MediaMetadata metadata) {
                if (activeController == controller) refreshNow(app);
            }

            @Override public void onSessionDestroyed() {
                if (activeController != controller) return;
                detachControllerCallback();
                activeController = null;
                emit(null);
                MAIN.post(() -> refreshNow(app));
            }
        };
        try { controller.registerCallback(controllerCallback, MAIN); } catch (Exception ignored) {}
    }

    private static State readState(MediaController controller) {
        try {
            PlaybackState ps = controller.getPlaybackState();
            if (ps == null || ps.getState() == PlaybackState.STATE_NONE
                    || ps.getState() == PlaybackState.STATE_STOPPED
                    || ps.getState() == PlaybackState.STATE_ERROR) return null;
            boolean playing = ps.getState() == PlaybackState.STATE_PLAYING;
            MediaMetadata metadata = controller.getMetadata();
            String title = "", artist = "";
            Bitmap art = null;
            if (metadata != null) {
                CharSequence t = metadata.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                if (t == null || t.length() == 0) t = metadata.getText(MediaMetadata.METADATA_KEY_TITLE);
                CharSequence a = metadata.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
                if (a == null || a.length() == 0) a = metadata.getText(MediaMetadata.METADATA_KEY_ARTIST);
                if (t != null) title = t.toString();
                if (a != null) artist = a.toString();
                art = metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                if (art == null) art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
            }
            if (!playing && title.isEmpty() && ps.getActions() == 0) return null;
            return new State(controller.getPackageName(), title, artist, art, playing, ps.getActions());
        } catch (Exception ignored) { return null; }
    }

    private static void emit(State state) {
        lastState = state;
        Callback cb = listener;
        if (cb != null) cb.onMediaStateChanged(state);
    }

    private static void updateFromControllers(Context app, List<MediaController> controllers) {
        MediaController target = null;
        State state = null;
        if (controllers != null) {
            for (MediaController candidate : controllers) {
                State candidateState = readState(candidate);
                if (candidateState == null) continue;
                if (state == null || candidateState.playing) {
                    target = candidate;
                    state = candidateState;
                    if (state.playing) break;
                }
            }
        }
        boolean sameSession = activeController != null && target != null
                && activeController.getSessionToken().equals(target.getSessionToken());
        if (!sameSession) {
            detachControllerCallback();
            activeController = target;
            if (target != null) attachControllerCallback(app, target);
        }
        emit(state);
    }
}
