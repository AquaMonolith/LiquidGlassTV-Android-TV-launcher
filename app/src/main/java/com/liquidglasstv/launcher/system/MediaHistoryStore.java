package com.liquidglasstv.launcher.system;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/** Optional local last-media record. Never reads notifications and is separate from settings backups. */
public final class MediaHistoryStore {
    private static final String FILE = "local_media_history_v1", APPS = "selected_apps", LAST = "last", OPENED = "last_opened";
    private static final long MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final int TEXT_LIMIT = 256;
    private MediaHistoryStore() {}

    public static final class Record {
        public final String packageName, title, artist, mediaId;
        public final long position, duration, seenAt;
        Record(String pkg, String title, String artist, String mediaId, long pos, long duration, long seen) {
            packageName = pkg; this.title = title; this.artist = artist; this.mediaId = mediaId;
            this.position = pos; this.duration = duration; seenAt = seen;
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
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(LAST).remove(OPENED).apply();
    }

    public static Record read(Context context) {
        Record record = readRaw(context, System.currentTimeMillis());
        if (record != null && selected(context).contains(record.packageName)) return record;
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
                    json.optLong("position", -1), json.optLong("duration", -1), seen);
        } catch (Exception ignored) { return null; }
    }

    private static String bounded(String value) {
        if (value == null) return "";
        String text = value.trim();
        return text.length() <= TEXT_LIMIT ? text : text.substring(0, TEXT_LIMIT);
    }

    public static void save(Context context, String pkg, String title, String artist, String id,
                            long position, long duration, long now) {
        if (!selected(context).contains(pkg) || bounded(title).isEmpty()) return;
        try {
            JSONObject json = new JSONObject().put("package", pkg).put("title", bounded(title))
                    .put("artist", bounded(artist)).put("id", bounded(id))
                    .put("position", position).put("duration", duration).put("seen", now);
            prefs(context).edit().putString(LAST, json.toString()).apply();
        } catch (Exception ignored) {}
    }
}
