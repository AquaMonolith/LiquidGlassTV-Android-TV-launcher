package com.liquidglasstv.launcher.update;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.liquidglasstv.launcher.update.UpdateCheckPolicy.*;

public class UpdateCheckPolicyTest {
    private static final long HOUR=3600000L;
    private static final String URL="https://updates.test/launcher.apk";
    private static final String SHA="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test public void checksAtHourlyBoundaryAfterLatestAttemptAndClockChange() {
        assertEquals(0,delayUntilDue(100L,0L));
        assertEquals(HOUR,delayUntilDue(100L,100L));
        assertEquals(1,delayUntilDue(100L+HOUR-1L,100L));
        assertEquals(0,delayUntilDue(100L+HOUR,100L));
        assertEquals(0,delayUntilDue(99L,100L));
    }

    @Test public void onlyTrustsValidReleaseAndCodeBeforeVersionName() {
        assertEquals(Status.AVAILABLE,classify("0.13.22",214,"0.13.21",213,URL,SHA));
        assertEquals(Status.AVAILABLE,classify("0.13.22",-1,"0.13.21",213,URL,SHA));
        assertEquals(Status.LATEST,classify("100",213,"0.13.21",213,URL,SHA));
        assertEquals(Status.ERROR,classify("0.13.22",214,"0.13.21",213,URL,"bad"));
        assertEquals(Status.ERROR,classify("0.13.22",214,"0.13.21",213,"http://bad",SHA));
        assertEquals(Status.ERROR,classify("invalid",-1,"0.13.21",213,URL,SHA));
    }

    @Test public void onlyExplicitStableNumericReleaseMetadataIsAccepted() {
        assertTrue(isStableRelease("0.14.1",false,false));
        assertTrue(isStableRelease("0.15",false,false));
        assertFalse(isStableRelease("0.15",false,true));
        assertFalse(isStableRelease("0.15",true,false));
        assertFalse(isStableRelease("0.15-beta.1",false,false));
        assertFalse(isStableRelease("liquidcast-preview-1",false,false));
        assertFalse(isStableRelease("updater-2",false,false));
        assertFalse(isStableRelease("0.15",null,false));
        assertFalse(isStableRelease("0.15",false,null));
        assertFalse(isStableRelease("0.15","false",false));
        assertFalse(isStableRelease("0.15",false,"false"));
        assertFalse(isStableRelease("",false,false));
    }

    @Test public void networkOrInconclusiveCheckNeverDiscardsConfirmedBadge() {
        assertTrue(badgeAfter(Status.ERROR,true));
        assertTrue(badgeAfter(Status.CHECKING,true));
        assertTrue(badgeAfter(Status.AVAILABLE,false));
        assertFalse(badgeAfter(Status.LATEST,true));
        assertFalse(badgeAfter(Status.ERROR,false));
    }
}
