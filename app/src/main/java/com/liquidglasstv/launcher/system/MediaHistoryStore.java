package com.liquidglasstv.launcher.system;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.io.ByteArrayOutputStream;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/** Optional local last-media record. Never reads notifications and is separate from settings backups. */
public final class MediaHistoryStore {
    private static final String FILE = "local_media_history_v1", APPS = "selected_apps", LAST = "last", OPENED = "last_opened";
    private static final long MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final int TEXT_LIMIT = 256;
    private static final int ART_LIMIT = 65536, ART_EDGE = 256;
    private MediaHistoryStore() {}

    public static final class Record {
        public final String packageName, title, artist, mediaId;
        public final long position, duration, seenAt;
        private final String artwork;
        Record(String pkg, String title, String artist, String mediaId, long pos, long duration, long seen, String artwork) {
            packageName = pkg; this.title = title; this.artist = artist; this.mediaId = mediaId;
            this.position = pos; this.duration = duration; seenAt = seen; this.artwork = artwork;
        }
        public Bitmap artwork() {
            if (artwork.isEmpty() || artwork.length() > ((ART_LIMIT + 2) / 3) * 4) return null;
            try {
                byte[] bytes = Base64.decode(artwork, Base64.NO_WRAP);
                if (bytes.length > ART_LIMIT) return null;
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0
                        || Math.max(bounds.outWidth, bounds.outHeight) > ART_EDGE) return null;
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            } catch (RuntimeException ignored) { return null; }
        }
    }

    /** A successful launch requested by this launcher, not evidence that a title played. */
    public static final class OpenedApp {
        public final String packageName;
        public final long seenAt;
        OpenedApp(String pkg, long seen) { packageName = pkg; seenAt = seen; }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static Set<String> selected(Context context) {
        return new HashSet<>(prefs(context).getStringSet(APPS, java.util.Collections.emptySet()));
    }

    public static void setSelected(Context context, String pkg, boolean enabled) {
        Set<String> apps = selected(context);
        if (enabled) apps.add(pkg); else apps.remove(pkg);
        SharedPreferences.Editor edit = prefs(context).edit().putStringSet(APPS, apps);
        // Also remove expired or invalid records when the user deselects their source.
        if (apps.isEmpty() || !apps.contains(recordPackage(context))) edit.remove(LAST);
        OpenedApp opened = openedRaw(context, System.currentTimeMillis());
        if (opened == null || !apps.contains(opened.packageName)) edit.remove(OPENED);
        edit.apply();
        MediaDiagnostics.selectionChanged(apps);
        if (!enabled) MediaIslandListener.historyDeselected(pkg);
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(LAST).remove(OPENED).apply();
    }

    public static Record read(Context context) {
        Record record = readRaw(context, System.currentTimeMillis());
        if (record != null && selected(context).contains(record.packageName)
                && MediaTimeline.meaningfulTitle(record.title, record.packageName,
                        appLabel(context, record.packageName))) return record;
        if (prefs(context).contains(LAST)) prefs(context).edit().remove(LAST).apply();
        return null;
    }

    public static OpenedApp readOpened(Context context) {
        OpenedApp opened = openedRaw(context, System.currentTimeMillis());
        if (opened != null && selected(context).contains(opened.packageName)) return opened;
        if (prefs(context).contains(OPENED)) prefs(context).edit().remove(OPENED).apply();
        return null;
    }

    private static OpenedApp openedRaw(Context context, long now) {
        try {
            JSONObject json = new JSONObject(prefs(context).getString(OPENED, ""));
            String pkg = json.getString("package");
            long seen = json.getLong("seen");
            return !pkg.isEmpty() && MediaTimeline.fresh(seen, now, MAX_AGE_MS)
                    ? new OpenedApp(pkg, seen) : null;
        } catch (Exception ignored) { return null; }
    }

    public static void recordOpened(Context context, String pkg) {
        if (pkg == null || !selected(context).contains(pkg)) return;
        try {
            JSONObject json = new JSONObject().put("package", pkg).put("seen", System.currentTimeMillis());
            prefs(context).edit().putString(OPENED, json.toString()).apply();
        } catch (Exception ignored) {}
    }

    private static String recordPackage(Context context) {
        try { return new JSONObject(prefs(context).getString(LAST, "")).optString("package"); }
        catch (Exception ignored) { return ""; }
    }

    private static Record readRaw(Context context, long now) {
        try {
            JSONObject json = new JSONObject(prefs(context).getString(LAST, ""));
            String pkg = json.getString("package"), title = json.getString("title");
            long seen = json.getLong("seen");
            if (pkg.isEmpty() || title.trim().isEmpty() || !MediaTimeline.fresh(seen, now, MAX_AGE_MS)) return null;
            return new Record(pkg, title, json.optString("artist"), json.optString("id"),
                    json.optLong("position", -1), json.optLong("duration", -1), seen,
                    json.optString("artwork", ""));
        } catch (Exception ignored) { return null; }
    }

    static String appLabel(Context context, String pkg) {
        if (context == null || pkg == null) return pkg == null ? "" : pkg;
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception unavailable) { return pkg; }
    }

    private static String bounded(String value) {
        if (value == null) return "";
        String text = value.trim();
        return text.length() <= TEXT_LIMIT ? text : text.substring(0, TEXT_LIMIT);
    }

    private static String encodeArtwork(Bitmap bitmap) {
        if (bitmap == null) return "";
        try {
            int side = Math.max(bitmap.getWidth(), bitmap.getHeight());
            if (side > ART_EDGE) {
                float scale = (float) ART_EDGE / side;
                bitmap = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * scale)),
                        Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
            }
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 82, data) || data.size() > ART_LIMIT) return "";
            return Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP);
        } catch (RuntimeException ignored) { return ""; }
    }

    public static void save(Context context, String pkg, String title, String artist, String id,
                            long position, long duration, long now, Bitmap artwork, boolean refreshArt,
                            boolean terminalTitleOnly) {
        String cleanTitle = bounded(title), cleanId = bounded(id);
        if (!selected(context).contains(pkg)
                || !MediaTimeline.meaningfulTitle(cleanTitle, pkg, appLabel(context, pkg))) return;
        try {
            Record old = readRaw(context, now);
            boolean same = old != null && old.packageName.equals(pkg) && old.title.equals(cleanTitle)
                    && old.mediaId.equals(cleanId);
            boolean keepPrevious = same && !terminalTitleOnly;
            String storedArt = keepPrevious ? old.artwork : "";
            // Progress-only callbacks do not repeatedly encode the same cover.
            if (!terminalTitleOnly && artwork != null && (refreshArt || storedArt.isEmpty())) {
                String encoded = encodeArtwork(artwork);
                if (!encoded.isEmpty()) storedArt = encoded;
            }
            JSONObject json = new JSONObject().put("package", pkg).put("title", cleanTitle)
                    .put("artist", bounded(artist)).put("id", cleanId)
                    .put("position", terminalTitleOnly ? -1
                            : MediaTimeline.reportedOrKnown(position, keepPrevious ? old.position : -1, keepPrevious))
                    .put("duration", terminalTitleOnly ? -1 : MediaTimeline.reportedOrKnown(duration > 0 ? duration : -1,
                            keepPrevious ? old.duration : -1, keepPrevious)).put("seen", now);
            if (!storedArt.isEmpty()) json.put("artwork", storedArt);
            prefs(context).edit().putString(LAST, json.toString()).apply();
        } catch (Exception ignored) {}
    }
}
