package com.liquidglasstv.launcher.system;

import android.content.Context;
import android.media.session.PlaybackState;
import android.os.SystemClock;

import com.liquidglasstv.launcher.R;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Manually started, memory-only media compatibility report. No media content or notification text. */
public final class MediaDiagnostics {
    private static final long CAPTURE_MS = 180000L, RETAIN_MS = 600000L;
    private static final Map<String, Observation> reports = new LinkedHashMap<>();
    private static long startedAt = -1;
    private static boolean foreignOwnerObserved;

    private MediaDiagnostics() {}

    static final class Observation {
        boolean present, seen, activeSource, notificationSource, mediaKeySource, sameOpened;
        boolean displayPresent, displayMeaningful, displayGeneric, titlePresent, titleMeaningful, titleGeneric, meaningfulTitle;
        boolean callbackSeen, historySaved, positivePosition, zeroPosition, unknownPosition, durationPresent;
        int state = -1;
        long actions, seenAt = -1;

        void notePlayback(PlaybackState playback) {
            if (playback == null) return;
            state = playback.getState();
            actions |= playback.getActions();
            long position = playback.getPosition();
            positivePosition |= position > 0;
            zeroPosition |= position == 0;
            unknownPosition |= position < 0;
        }

        void noteTitleKeys(boolean displayPresent, boolean displayMeaningful,
                           boolean titlePresent, boolean titleMeaningful, boolean meaningful, boolean duration) {
            this.displayPresent |= displayPresent;
            this.displayMeaningful |= displayMeaningful;
            this.displayGeneric |= displayPresent && !displayMeaningful;
            this.titlePresent |= titlePresent;
            this.titleMeaningful |= titleMeaningful;
            this.titleGeneric |= titlePresent && !titleMeaningful;
            this.meaningfulTitle |= meaningful;
            this.durationPresent |= duration;
        }
    }

    public static void start(Context context) {
        clear();
        Set<String> selected = MediaHistoryStore.selected(context);
        for (String pkg : selected) reports.put(pkg, new Observation());
        if (!reports.isEmpty()) startedAt = SystemClock.elapsedRealtime();
    }

    public static void clear() {
        startedAt = -1;
        reports.clear();
        foreignOwnerObserved = false;
    }

    public static boolean hasReport() {
        long now = SystemClock.elapsedRealtime();
        if (startedAt >= 0 && now - startedAt > RETAIN_MS) clear();
        return startedAt >= 0;
    }

    static boolean recording() {
        return hasReport() && SystemClock.elapsedRealtime() - startedAt <= CAPTURE_MS;
    }

    static void beginScan() {
        if (!recording()) return;
        for (Observation observation : reports.values()) observation.present = false;
    }

    private static Observation observation(String pkg) {
        if (!recording()) return null;
        Observation observation = reports.get(pkg);
        if (observation != null) {
            observation.seen = true;
            observation.seenAt = SystemClock.elapsedRealtime();
        }
        return observation;
    }

    static void source(String pkg, boolean active, boolean notification, boolean mediaKey,
                       boolean sameOpened, PlaybackState playback) {
        Observation record = observation(pkg);
        if (record == null) return;
        record.present = true;
        record.activeSource |= active;
        record.notificationSource |= notification;
        record.mediaKeySource |= mediaKey;
        record.sameOpened |= sameOpened;
        record.notePlayback(playback);
    }

    static void metadata(String pkg, boolean displayPresent, boolean displayMeaningful,
                         boolean titlePresent, boolean titleMeaningful, boolean meaningful,
                         boolean durationPresent) {
        Observation record = observation(pkg);
        if (record != null) record.noteTitleKeys(displayPresent, displayMeaningful, titlePresent,
                titleMeaningful, meaningful, durationPresent);
    }

    static void callback(String pkg, PlaybackState playback) {
        Observation record = observation(pkg);
        if (record != null) {
            record.callbackSeen = true;
            record.notePlayback(playback);
        }
    }

    static void historySaved(String pkg) {
        Observation record = observation(pkg);
        if (record != null) record.historySaved = true;
    }

    static void foreignOwner() {
        if (recording()) foreignOwnerObserved = true;
    }

    private static String yesNo(Context context, boolean value) {
        return context.getString(value ? R.string.di_diag_yes : R.string.di_diag_no);
    }

    private static String keyStatus(Context context, boolean present, boolean meaningful, boolean generic) {
        return context.getString(meaningful ? (generic ? R.string.di_diag_key_both : R.string.di_diag_key_real)
                : present ? R.string.di_diag_key_generic : R.string.di_diag_key_missing);
    }

    public static String report(Context context, boolean access, boolean connected) {
        if (!hasReport()) return "";
        long now = SystemClock.elapsedRealtime();
        StringBuilder text = new StringBuilder(context.getString(recording()
                ? R.string.di_diag_recording : R.string.di_diag_finished));
        text.append('\n').append(context.getString(R.string.di_diag_access, yesNo(context, access),
                yesNo(context, connected)));
        text.append('\n').append(context.getString(R.string.di_diag_foreign, yesNo(context, foreignOwnerObserved)));
        Set<String> selected = MediaHistoryStore.selected(context);
        for (Map.Entry<String, Observation> entry : reports.entrySet()) {
            if (!selected.contains(entry.getKey())) continue;
            Observation r = entry.getValue();
            text.append("\n\n").append(MediaHistoryStore.appLabel(context, entry.getKey()));
            text.append('\n').append(context.getString(R.string.di_diag_source, yesNo(context, r.seen),
                    yesNo(context, r.present), yesNo(context, r.sameOpened)));
            text.append('\n').append(context.getString(R.string.di_diag_tokens,
                    yesNo(context, r.activeSource), yesNo(context, r.notificationSource),
                    yesNo(context, r.mediaKeySource), yesNo(context, r.callbackSeen)));
            text.append('\n').append(context.getString(R.string.di_diag_metadata,
                    keyStatus(context, r.displayPresent, r.displayMeaningful, r.displayGeneric),
                    keyStatus(context, r.titlePresent, r.titleMeaningful, r.titleGeneric),
                    yesNo(context, r.meaningfulTitle)));
            text.append('\n').append(context.getString(R.string.di_diag_playback, r.state,
                    "0x" + Long.toHexString(r.actions), yesNo(context, r.positivePosition),
                    yesNo(context, r.zeroPosition), yesNo(context, r.unknownPosition),
                    yesNo(context, r.durationPresent)));
            text.append('\n').append(context.getString(R.string.di_diag_history, yesNo(context, r.historySaved),
                    r.seenAt < 0 ? "-" : Long.toString(Math.max(0, now - r.seenAt) / 1000L)));
        }
        return text.toString();
    }
}
