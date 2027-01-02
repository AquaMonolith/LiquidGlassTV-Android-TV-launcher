package com.liquidglasstv.launcher.system;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class MediaDiagnosticsTest {
    @Test public void metadataFlagsRememberActualTitlePresenceWithoutMediaContent() {
        MediaDiagnostics.Observation observation = new MediaDiagnostics.Observation();
        observation.noteTitleKeys(true, false, false, false, false, false);
        assertTrue(observation.displayPresent);
        assertFalse(observation.displayMeaningful);
        assertTrue(observation.displayGeneric);
        assertFalse(observation.meaningfulTitle);
        observation.noteTitleKeys(false, false, true, true, true, true);
        assertTrue(observation.displayPresent);
        assertFalse(observation.displayMeaningful);
        assertTrue(observation.titlePresent);
        assertTrue(observation.titleMeaningful);
        assertTrue(observation.meaningfulTitle);
        assertTrue(observation.durationPresent);
        observation.noteTitleKeys(false, false, false, false, false, false);
        assertTrue(observation.titleMeaningful);
        assertTrue(observation.meaningfulTitle);
    }

    private static Set<String> apps(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    @Test public void appSelectedDuringCollectionStartsWithNoOldObservation() {
        MediaDiagnostics.Capture capture = new MediaDiagnostics.Capture();
        capture.start(apps("first"));
        assertFalse(capture.reports.containsKey("later"));
        assertFalse(capture.selectionChangedDuringCapture);
        assertTrue(capture.reconcile(apps("first", "later"), true));
        assertTrue(capture.selectionChangedDuringCapture);
        assertFalse(capture.selectionChangedAfterCapture);
        MediaDiagnostics.Observation later = capture.reports.get("later");
        assertNotNull(later);
        assertTrue(later.selectedDuringCapture);
        assertFalse(later.seen);
        assertFalse(later.meaningfulTitle);
        assertEquals(-1L, later.seenAt);
        assertFalse(capture.reconcile(apps("first", "later"), true));
        assertSame(later, capture.reports.get("later"));
    }

    @Test public void deselectionErasesObservationAndReselectionDoesNotReviveFlags() {
        MediaDiagnostics.Capture capture = new MediaDiagnostics.Capture();
        capture.start(apps("first", "second"));
        MediaDiagnostics.Observation old = capture.reports.get("first");
        old.noteTitleKeys(true, true, true, true, true, true);
        old.seen = true;
        old.seenAt = 42;
        old.historySaved = true;
        assertTrue(capture.reconcile(apps("second"), true));
        assertFalse(capture.reports.containsKey("first"));
        assertTrue(capture.selectionChangedDuringCapture);
        assertTrue(capture.reconcile(apps("first", "second"), true));
        MediaDiagnostics.Observation fresh = capture.reports.get("first");
        assertNotSame(old, fresh);
        assertTrue(fresh.selectedDuringCapture);
        assertFalse(fresh.seen);
        assertFalse(fresh.historySaved);
        assertFalse(fresh.meaningfulTitle);
        assertEquals(-1L, fresh.seenAt);
    }

    @Test public void finishedCollectionDoesNotAddNewlyEligibleOrReselectedApps() {
        MediaDiagnostics.Capture capture = new MediaDiagnostics.Capture();
        capture.start(apps("first", "second"));
        capture.reports.get("first").seen = true;
        assertTrue(capture.reconcile(apps("second", "later"), false));
        assertTrue(capture.selectionChangedAfterCapture);
        assertFalse(capture.selectionChangedDuringCapture);
        assertEquals(apps("second"), capture.reports.keySet());
        assertTrue(capture.reconcile(apps("first", "second", "later"), false));
        assertEquals(apps("second"), capture.reports.keySet());
        assertFalse(capture.reconcile(apps("first", "second", "later"), false));
    }

    @Test public void clearingAllAppsAndRestartDiscardsRowsAndSelectionMarkers() {
        MediaDiagnostics.Capture capture = new MediaDiagnostics.Capture();
        capture.start(apps("first"));
        assertTrue(capture.reconcile(Collections.emptySet(), true));
        assertTrue(capture.reports.isEmpty());
        assertTrue(capture.selectionChangedDuringCapture);
        capture.reconcile(apps("second"), false);
        assertTrue(capture.selectionChangedAfterCapture);
        capture.start(apps("third"));
        assertFalse(capture.selectionChangedDuringCapture);
        assertFalse(capture.selectionChangedAfterCapture);
        assertFalse(capture.reports.get("third").selectedDuringCapture);
        assertEquals(apps("third"), capture.reports.keySet());
        capture.clear();
        assertTrue(capture.reports.isEmpty());
    }

    @Test public void diagnosticEvidenceAggregatesFlagsWithoutKeepingIdentifiersOrTitles() {
        MediaDiagnostics.Observation observation = new MediaDiagnostics.Observation();
        observation.noteEvidence(true, false, true, false, false);
        observation.noteEvidence(false, true, false, true, true);
        assertTrue(observation.nullPlayback);
        assertTrue(observation.nonePlayback);
        assertTrue(observation.mediaIdPresent);
        assertTrue(observation.queueIdPresent);
        assertTrue(observation.exactQueueTitle);
        observation.noteTerminal(MediaTimeline.TerminalTitleDecision.MISSING_IDENTITY);
        observation.noteTerminal(MediaTimeline.TerminalTitleDecision.CONFLICTING_IDENTITY);
        observation.noteTerminal(MediaTimeline.TerminalTitleDecision.NO_RECENT_OPENING);
        observation.noteTerminal(MediaTimeline.TerminalTitleDecision.ACCEPT);
        assertTrue(observation.terminalMissingIdentity);
        assertTrue(observation.terminalConflict);
        assertTrue(observation.terminalNoFreshOpening);
        assertTrue(observation.terminalAccepted);
        MediaDiagnostics.Capture capture = new MediaDiagnostics.Capture();
        capture.start(apps("app"));
        capture.reports.put("app", observation);
        capture.reconcile(Collections.emptySet(), true);
        capture.reconcile(apps("app"), true);
        assertFalse(capture.reports.get("app").terminalAccepted);
        assertFalse(capture.reports.get("app").mediaIdPresent);
    }

}
