package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class ControlCenterHomeTransitionTest {
    @Test public void physicalHomeDeliveredBetweenPauseAndResumeReverses() {
        ControlCenterHomeTransition t = new ControlCenterHomeTransition();
        t.pause();
        t.requestHome();
        assertEquals(ControlCenterHomeTransition.Resume.REVERSE, t.resume());
        assertFalse(t.expire());
    }
    @Test public void broadcastBeforePauseAlsoReverses() {
        ControlCenterHomeTransition t = new ControlCenterHomeTransition();
        t.requestHome();
        t.pause();
        assertEquals(ControlCenterHomeTransition.Resume.REVERSE, t.resume());
        assertEquals(ControlCenterHomeTransition.Resume.NONE, t.resume());
    }
    @Test public void trueBackgroundClosesEvenIfHomeWasReported() {
        ControlCenterHomeTransition t = new ControlCenterHomeTransition();
        t.requestHome();
        t.pause();
        assertTrue(t.expire());
        assertEquals(ControlCenterHomeTransition.Resume.NONE, t.resume());
        assertFalse(t.expire());
    }
    @Test public void nonHomePauseDiscardsOnReturn() {
        ControlCenterHomeTransition t = new ControlCenterHomeTransition();
        t.pause();
        assertEquals(ControlCenterHomeTransition.Resume.DISMISS, t.resume());
    }
    @Test public void dismissedDialogCannotAffectNextDialog() {
        ControlCenterHomeTransition t = new ControlCenterHomeTransition();
        t.pause();
        t.requestHome();
        t.clear();
        t.pause();
        assertEquals(ControlCenterHomeTransition.Resume.DISMISS, t.resume());
    }
}
