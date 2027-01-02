package com.liquidglasstv.launcher.system;

import org.junit.Test;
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
}
