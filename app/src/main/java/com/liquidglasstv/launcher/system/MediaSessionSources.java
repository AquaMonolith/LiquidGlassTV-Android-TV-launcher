package com.liquidglasstv.launcher.system;

import android.app.Notification;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Extra discovery of real controls only. Never accesses notification title, text, messages or images. */
final class MediaSessionSources {
    static final class Published {
        final String pkg;
        final MediaSession.Token token;
        Published(String pkg, MediaSession.Token token) { this.pkg = pkg; this.token = token; }
    }

    private MediaSessionSources() {}

    static Published mediaToken(StatusBarNotification posted, Set<String> selected) {
        if (posted == null || !selected.contains(posted.getPackageName())) return null;
        try {
            Notification notification = posted.getNotification();
            if (notification == null) return null;
            Bundle extras = notification.extras;
            if (extras == null) return null;
            // MediaStyle exposes an actual MediaSession.Token. No other notification extras are read.
            Object value = Build.VERSION.SDK_INT >= 33
                    ? extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token.class)
                    : extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
            if (!(value instanceof MediaSession.Token)) return null;
            return new Published(posted.getPackageName(), (MediaSession.Token) value);
        } catch (RuntimeException invalid) { return null; }
    }

    static List<MediaController> collect(Context context, List<MediaController> active,
                                         Map<String, Published> published, Set<String> selected) {
        LinkedHashMap<MediaSession.Token, MediaController> result = new LinkedHashMap<>();
        if (active != null) for (MediaController controller : active) {
            try { result.put(controller.getSessionToken(), controller); }
            catch (RuntimeException ignored) {}
        }
        if (!selected.isEmpty() && Build.VERSION.SDK_INT >= 33) {
            try {
                MediaSessionManager manager = context.getSystemService(MediaSessionManager.class);
                if (manager != null) {
                    MediaSession.Token token = manager.getMediaKeyEventSession();
                    if (com.liquidglasstv.launcher.BuildConfig.DEBUG)
                        android.util.Log.d("IslandSmoke", "media-key session token=" + (token != null));
                    append(context, result, token, null, selected);
                }
            } catch (RuntimeException denied) {
                if (com.liquidglasstv.launcher.BuildConfig.DEBUG)
                    android.util.Log.d("IslandSmoke", "media-key session failed: " + denied.getClass().getSimpleName());
            }
        }
        for (Published item : published.values()) {
            append(context, result, item.token, item.pkg, selected);
        }
        return new ArrayList<>(result.values());
    }

    static boolean allowedOwner(String owner, String expectedPackage, Set<String> selected) {
        return owner != null && selected.contains(owner)
                && (expectedPackage == null || expectedPackage.equals(owner));
    }

    private static void append(Context context, Map<MediaSession.Token, MediaController> result,
                               MediaSession.Token token, String expectedPackage, Set<String> selected) {
        if (token == null || result.containsKey(token)) return;
        try {
            MediaController controller = new MediaController(context, token);
            String owner = controller.getPackageName();
            if (!allowedOwner(owner, expectedPackage, selected)) return;
            result.put(token, controller);
        } catch (RuntimeException invalid) {}
    }
}
