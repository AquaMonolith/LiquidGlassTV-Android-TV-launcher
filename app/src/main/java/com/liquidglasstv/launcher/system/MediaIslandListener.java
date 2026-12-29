package com.liquidglasstv.launcher.system;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.service.notification.NotificationListenerService;

import java.util.List;

public class MediaIslandListener extends NotificationListenerService {

    public interface Callback {
        void onMediaStateChanged(boolean active, boolean playing, String title, String artist, Bitmap art);
    }

    private static volatile Callback listener;
    private static volatile MediaController activeController;
    private static volatile MediaController watchedController;
    private static volatile MediaController.Callback controllerCallback;
    private MediaSessionManager.OnActiveSessionsChangedListener sessionsListener;

    public static void setCallback(Callback cb) {
        listener = cb;
    }

    public static boolean hasNotificationAccess(Context ctx) {
        if (ctx == null) return false;
        try {
            String enabled = Settings.Secure.getString(
                    ctx.getContentResolver(), "enabled_notification_listeners");
            if (enabled == null || enabled.isEmpty()) return false;
            String self = new ComponentName(ctx, MediaIslandListener.class).flattenToString();
            for (String entry : enabled.split(":")) {
                if (self.equals(entry.trim())) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static void togglePlayPause() {
        MediaController c = activeController;
        if (c == null) return;
        try {
            PlaybackState ps = c.getPlaybackState();
            if (ps == null) return;
            if (ps.getState() == PlaybackState.STATE_PLAYING) {
                c.getTransportControls().pause();
            } else {
                c.getTransportControls().play();
            }
        } catch (Exception ignored) {
        }
    }

    public static void skipToNext() {
        MediaController c = activeController;
        if (c == null) return;
        try {
            c.getTransportControls().skipToNext();
        } catch (Exception ignored) {
        }
    }

    public static void refreshNow(Context ctx) {
        if (ctx == null) return;
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return;
            ComponentName cn = new ComponentName(ctx, MediaIslandListener.class);
            List<MediaController> controllers = msm.getActiveSessions(cn);
            updateFromControllers(controllers);
        } catch (SecurityException ignored) {
            // Notification listener access has not been granted yet
        }
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        refreshNow(this);
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return;
            if (sessionsListener != null) {
                msm.removeOnActiveSessionsChangedListener(sessionsListener);
            }
            sessionsListener = new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    updateFromControllers(controllers);
                }
            };
            msm.addOnActiveSessionsChangedListener(
                    sessionsListener, new ComponentName(this, MediaIslandListener.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onListenerDisconnected() {
        cleanup();
        super.onListenerDisconnected();
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        removeSessionsListener();
        detachControllerCallback();
        activeController = null;
    }

    private void removeSessionsListener() {
        if (sessionsListener == null) return;
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) msm.removeOnActiveSessionsChangedListener(sessionsListener);
        } catch (Exception ignored) {
        }
        sessionsListener = null;
    }

    private static void detachControllerCallback() {
        MediaController old = watchedController;
        MediaController.Callback cb = controllerCallback;
        watchedController = null;
        controllerCallback = null;
        if (old != null && cb != null) {
            try {
                old.unregisterCallback(cb);
            } catch (Exception ignored) {
            }
        }
    }

    private static void attachControllerCallback(final MediaController controller) {
        if (controller == null || controller == watchedController) return;
        detachControllerCallback();
        watchedController = controller;
        controllerCallback = new MediaController.Callback() {
            @Override public void onPlaybackStateChanged(PlaybackState state) {
                emitControllerState(controller);
            }
            @Override public void onMetadataChanged(MediaMetadata metadata) {
                emitControllerState(controller);
            }
            @Override public void onSessionDestroyed() {
                if (watchedController == controller) {
                    detachControllerCallback();
                    activeController = null;
                    Callback cb = listener;
                    if (cb != null) cb.onMediaStateChanged(false, false, "", "", null);
                }
            }
        };
        try {
            controller.registerCallback(controllerCallback);
        } catch (Exception ignored) {
        }
    }

    private static void emitControllerState(MediaController controller) {
        if (controller != activeController) return;
        PlaybackState ps = null;
        MediaMetadata meta = null;
        try {
            ps = controller.getPlaybackState();
            meta = controller.getMetadata();
        } catch (Exception ignored) {
        }
        boolean playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
        String title = "";
        String artist = "";
        Bitmap art = null;
        if (meta != null) {
            CharSequence t = meta.getText(MediaMetadata.METADATA_KEY_TITLE);
            CharSequence a = meta.getText(MediaMetadata.METADATA_KEY_ARTIST);
            if (t != null) title = t.toString();
            if (a != null) artist = a.toString();
            art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
        }
        boolean hasData = !title.isEmpty() || playing;
        Callback cb = listener;
        if (cb != null) cb.onMediaStateChanged(hasData, playing, title, artist, art);
    }

    private static void updateFromControllers(List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) {
            detachControllerCallback();
            activeController = null;
            Callback cb = listener;
            if (cb != null) cb.onMediaStateChanged(false, false, "", "", null);
            return;
        }
        MediaController target = controllers.get(0);
        for (MediaController c : controllers) {
            try {
                PlaybackState ps = c.getPlaybackState();
                if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                    target = c;
                    break;
                }
            } catch (Exception ignored) {
            }
        }
        boolean changed = target != activeController;
        activeController = target;
        if (changed) attachControllerCallback(target);
        emitControllerState(target);
    }
}
