package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class ControlCenterFirstFrameTest {
    @Test public void initialBlurUnlocksRevealOnlyOnceAndAllowsRefresh() {
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame(null, null);
        assertTrue(popup.pending());
        assertTrue(popup.acceptsSample());
        assertTrue(popup.useFrosted());
        assertFalse(popup.pending());
        assertTrue(popup.acceptsSample());
        // Later success refreshes the same style, and later errors cannot choose tint.
        assertFalse(popup.useFrosted());
        assertFalse(popup.useTint());
    }

    @Test public void timeoutLocksTintAndRejectsLatePixelCopy() {
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame(null, null);
        assertTrue(popup.useTint());
        assertFalse(popup.pending());
        assertFalse(popup.acceptsSample());
        assertFalse(popup.useFrosted());
        assertFalse(popup.useTint());
    }

    @Test public void closeDuringPreparationPreventsEitherLateRevealAndDoesNotAffectReopening() {
        ControlCenterFirstFrame oldPopup = new ControlCenterFirstFrame(null, null);
        oldPopup.close();
        assertFalse(oldPopup.acceptsSample());
        assertFalse(oldPopup.useFrosted());
        assertFalse(oldPopup.useTint());

        ControlCenterFirstFrame newPopup = new ControlCenterFirstFrame(null, null);
        assertTrue(newPopup.useFrosted());
        assertTrue(newPopup.acceptsSample());
        assertFalse(oldPopup.acceptsSample());
    }

    @Test public void closeAfterRevealRejectsAllUpdates() {
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame(null, null);
        assertTrue(popup.useFrosted());
        popup.close();
        assertFalse(popup.acceptsSample());
        assertFalse(popup.useFrosted());
        assertFalse(popup.useTint());
    }

    @Test public void detachWhilePendingResolvesCancellationExactlyOnce() {
        List<String> outcomes = new ArrayList<>();
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame(
                () -> outcomes.add("ready"), () -> outcomes.add("cancelled"));
        popup.close();
        popup.close();
        assertFalse(popup.useFrosted()); // delayed PixelCopy
        assertFalse(popup.useTint());    // delayed timeout
        assertEquals(Arrays.asList("cancelled"), outcomes);
    }

    @Test public void readyOutcomesCannotBeFollowedByCancellation() {
        for (boolean frosted : new boolean[]{true, false}) {
            List<String> outcomes = new ArrayList<>();
            ControlCenterFirstFrame popup = new ControlCenterFirstFrame(
                    () -> outcomes.add("ready"), () -> outcomes.add("cancelled"));
            assertTrue(frosted ? popup.useFrosted() : popup.useTint());
            assertFalse(popup.useFrosted());
            assertFalse(popup.useTint());
            popup.close();
            popup.close();
            assertEquals(Arrays.asList("ready"), outcomes);
        }
    }

    @Test public void callbacksCanCloseReentrantlyWithoutASecondOutcome() {
        List<String> outcomes = new ArrayList<>();
        ControlCenterFirstFrame[] popup = new ControlCenterFirstFrame[1];
        popup[0] = new ControlCenterFirstFrame(() -> {
            outcomes.add("ready");
            popup[0].close();
        }, () -> outcomes.add("cancelled"));
        assertTrue(popup[0].useFrosted());
        assertFalse(popup[0].acceptsSample());
        assertEquals(Arrays.asList("ready"), outcomes);
    }
}
