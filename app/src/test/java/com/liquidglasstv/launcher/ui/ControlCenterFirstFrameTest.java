package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class ControlCenterFirstFrameTest {
    @Test public void initialBlurUnlocksRevealOnlyOnceAndAllowsRefresh() {
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame();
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
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame();
        assertTrue(popup.useTint());
        assertFalse(popup.pending());
        assertFalse(popup.acceptsSample());
        assertFalse(popup.useFrosted());
        assertFalse(popup.useTint());
    }

    @Test public void closeDuringPreparationPreventsEitherLateRevealAndDoesNotAffectReopening() {
        ControlCenterFirstFrame oldPopup = new ControlCenterFirstFrame();
        oldPopup.close();
        assertFalse(oldPopup.acceptsSample());
        assertFalse(oldPopup.useFrosted());
        assertFalse(oldPopup.useTint());

        ControlCenterFirstFrame newPopup = new ControlCenterFirstFrame();
        assertTrue(newPopup.useFrosted());
        assertTrue(newPopup.acceptsSample());
        assertFalse(oldPopup.acceptsSample());
    }

    @Test public void closeAfterRevealRejectsAllUpdates() {
        ControlCenterFirstFrame popup = new ControlCenterFirstFrame();
        assertTrue(popup.useFrosted());
        popup.close();
        assertFalse(popup.acceptsSample());
        assertFalse(popup.useFrosted());
        assertFalse(popup.useTint());
    }
}
