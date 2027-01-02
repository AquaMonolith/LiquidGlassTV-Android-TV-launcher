package com.liquidglasstv.launcher.system;

import android.content.Context;
import android.media.session.PlaybackState;
import android.os.SystemClock;

import com.liquidglasstv.launcher.R;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Manually started, memory-only media compatibility report. No media content or notification text. */
public final class MediaDiagnostics {
    private static final long CAPTURE_MS = 180000L, RETAIN_MS = 600000L;
    private static final Capture capture = new Capture();
    private static long startedAt = -1;
    private static boolean foreignOwnerObserved;

    private MediaDiagnostics() {}

    static final class Observation {
        boolean selectedDuringCapture;
        boolean present, seen, activeSource, notificationSource, mediaKeySource, sameOpened;
        boolean displayPresent, displayMeaningful, displayGeneric, titlePresent, titleMeaningful, titleGeneric, meaningfulTitle;
        boolean callbackSeen, historySaved, positivePosition, zeroPosition, unknownPosition, durationPresent;
        boolean nullPlayback, nonePlayback, mediaIdPresent, queueIdPresent, exactQueueTitle;
        boolean terminalAccepted, terminalNoFreshOpening, terminalMissingIdentity, terminalConflict;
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

        void noteEvidence(boolean nullPlayback, boolean nonePlayback, boolean mediaIdPresent,
                          boolean queueIdPresent, boolean exactQueueTitle) {
            this.nullPlayback |= nullPlayback;
            this.nonePlayback |= nonePlayback;
            this.mediaIdPresent |= mediaIdPresent;
            this.queueIdPresent |= queueIdPresent;
            this.exactQueueTitle |= exactQueueTitle;
        }

        void noteTerminal(MediaTimeline.TerminalTitleDecision decision) {
            terminalAccepted |= decision == MediaTimeline.TerminalTitleDecision.ACCEPT;
            terminalNoFreshOpening |= decision == MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING;
            terminalMissingIdentity |= decision == MediaTimeline.TerminalTitleDecision.MISSING_IDENTITY;
            terminalConflict |= decision == MediaTimeline.TerminalTitleDecision.CONFLICTING_IDENTITY;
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

    /** Eligible app observations are memory-only. A deselected package is erased, not hidden. */
    static final class Capture {
        final Map<String, Observation> reports = new LinkedHashMap<>();
        private final Set<String> selectedNow = new HashSet<>();
        boolean selectionChangedDuringCapture, selectionChangedAfterCapture;

        void start(Set<String> selected) {
            clear();
            selectedNow.addAll(selected);
            for (String pkg : selected) reports.put(pkg, new Observation());
        }

        void clear() {
            reports.clear();
            selectedNow.clear();
            selectionChangedDuringCapture = false;
            selectionChangedAfterCapture = false;
        }

        boolean reconcile(Set<String> selected, boolean collecting) {
            if (selectedNow.equals(selected)) return false;
            selectedNow.clear();
            selectedNow.addAll(selected);
            reports.keySet().retainAll(selected);
            for (String pkg : selected) {
                if (reports.containsKey(pkg)) continue;
                if (collecting) {
                    Observation observation = new Observation();
                    observation.selectedDuringCapture = true;
                    reports.put(pkg, observation);
                }
            }
            if (collecting) selectionChangedDuringCapture = true;
            else selectionChangedAfterCapture = true;
            return true;
        }
    }

    public static void start(Context context) {
        clear();
        capture.start(MediaHistoryStore.selected(context));
        if (!capture.reports.isEmpty()) startedAt = SystemClock.elapsedRealtime();
    }

    /** The user's history selection is authoritative immediately, including after collection. */
    static void selectionChanged(Set<String> selected) {
        long now = SystemClock.elapsedRealtime();
        if (!hasReportAt(now)) return;
        if (capture.reconcile(selected, now - startedAt <= CAPTURE_MS)) {
            // The aggregate other-owner flag may reflect a previously selected app;
            // reset it as well rather than presenting it against a different selection.
            foreignOwnerObserved = false;
        }
    }

    public static void clear() {
        startedAt = -1;
        capture.clear();
        foreignOwnerObserved = false;
    }

    private static boolean hasReportAt(long now) {
        if (startedAt >= 0 && now - startedAt > RETAIN_MS) clear();
        return startedAt >= 0;
    }

    public static boolean hasReport() {
        return hasReportAt(SystemClock.elapsedRealtime());
    }

    static boolean recording() {
        long now = SystemClock.elapsedRealtime();
        return hasReportAt(now) && now - startedAt <= CAPTURE_MS;
    }

    static void beginScan(Context context) {
        if (!hasReport()) return;
        selectionChanged(MediaHistoryStore.selected(context));
        if (!recording()) return;
        for (Observation observation : capture.reports.values()) observation.present = false;
    }

    private static Observation observation(String pkg) {
        if (!recording()) return null;
        Observation observation = capture.reports.get(pkg);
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

    static void evidence(String pkg, boolean nullPlayback, boolean nonePlayback, boolean mediaIdPresent,
                         boolean queueIdPresent, boolean exactQueueTitle) {
        Observation record = observation(pkg);
        if (record != null) record.noteEvidence(nullPlayback, nonePlayback, mediaIdPresent, queueIdPresent, exactQueueTitle);
    }

    static void terminalTitle(String pkg, MediaTimeline.TerminalTitleDecision decision) {
        Observation record = observation(pkg);
        if (record != null) record.noteTerminal(decision);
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
        if (recording() && !capture.reports.isEmpty()) foreignOwnerObserved = true;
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
        // Also reconcile here: never render an observation after its app is excluded.
        Set<String> selected = MediaHistoryStore.selected(context);
        selectionChanged(selected);
        if (!hasReport()) return "";
        long now = SystemClock.elapsedRealtime();
        StringBuilder text = new StringBuilder(context.getString(recording()
                ? R.string.di_diag_recording : R.string.di_diag_finished));
        text.append('\n').append(context.getString(R.string.di_diag_access, yesNo(context, access),
                yesNo(context, connected)));
        text.append('\n').append(context.getString(R.string.di_diag_foreign,
                capture.selectionChangedAfterCapture ? context.getString(R.string.di_diag_not_rechecked)
                        : yesNo(context, foreignOwnerObserved)));
        if (capture.selectionChangedDuringCapture)
            text.append('\n').append(context.getString(R.string.di_diag_selection_during));
        if (capture.selectionChangedAfterCapture)
            text.append('\n').append(context.getString(R.string.di_diag_selection_after));
        if (capture.reports.isEmpty())
            text.append("\n\n").append(context.getString(R.string.di_diag_no_apps_report));
        for (Map.Entry<String, Observation> entry : capture.reports.entrySet()) {
            if (!selected.contains(entry.getKey())) continue;
            Observation r = entry.getValue();
            text.append("\n\n").append(MediaHistoryStore.appLabel(context, entry.getKey()));
            if (r.selectedDuringCapture)
                text.append('\n').append(context.getString(R.string.di_diag_app_added));
            text.append('\n').append(context.getString(R.string.di_diag_source, yesNo(context, r.seen),
                    yesNo(context, r.present), yesNo(context, r.sameOpened)));
            text.append('\n').append(context.getString(R.string.di_diag_tokens,
                    yesNo(context, r.activeSource), yesNo(context, r.notificationSource),
                    yesNo(context, r.mediaKeySource), yesNo(context, r.callbackSeen)));
            text.append('\n').append(context.getString(R.string.di_diag_metadata,
                    keyStatus(context, r.displayPresent, r.displayMeaningful, r.displayGeneric),
                    keyStatus(context, r.titlePresent, r.titleMeaningful, r.titleGeneric),
                    yesNo(context, r.meaningfulTitle)));
            text.append('\n').append(context.getString(R.string.di_diag_item_evidence,
                    yesNo(context, r.mediaIdPresent), yesNo(context, r.queueIdPresent),
                    yesNo(context, r.exactQueueTitle), yesNo(context, r.nullPlayback), yesNo(context, r.nonePlayback)));
            text.append('\n').append(context.getString(R.string.di_diag_terminal_title,
                    yesNo(context, r.terminalAccepted), yesNo(context, r.terminalNoFreshOpening),
                    yesNo(context, r.terminalMissingIdentity), yesNo(context, r.terminalConflict)));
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
