package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static com.liquidglasstv.launcher.ui.HomeFocusRouting.NONE;

public class HomeFocusRoutingTest {
    private static final int DOCK = 10, ISLAND = 20, CAPSULE = 30, WIFI = 40;
    private static final int OPEN = 21, PLAY = 22, NEXT = 23, PREVIOUS = 24;
    private static final int INLINE_TOP = 50, INLINE_BOTTOM = 51;

    @Test public void capsuleAndIslandAreReachableInBothDirections() {
        int upper = HomeFocusRouting.first(CAPSULE, WIFI);
        assertEquals(ISLAND, HomeFocusRouting.dockUp(ISLAND, NONE, upper));
        assertEquals(CAPSULE, upper);
        assertEquals(ISLAND, HomeFocusRouting.panelDown(ISLAND, DOCK));
        assertEquals(CAPSULE, HomeFocusRouting.islandRight(NONE, upper, OPEN));
    }

    @Test public void singleAppActionLeavesIslandAndMediaActionsStayInOrder() {
        assertEquals(CAPSULE, HomeFocusRouting.islandRight(NONE, CAPSULE, OPEN));
        assertEquals(PLAY, HomeFocusRouting.islandRight(PLAY, CAPSULE, PREVIOUS));
        assertEquals(NEXT, HomeFocusRouting.islandRight(NEXT, CAPSULE, PLAY));
        assertEquals(OPEN, HomeFocusRouting.islandRight(OPEN, CAPSULE, NEXT));
        assertEquals(CAPSULE, HomeFocusRouting.islandRight(NONE, CAPSULE, OPEN));
    }

    @Test public void missingCapsuleFallsBackToWifiOrStaysOnIsland() {
        int upper = HomeFocusRouting.first(NONE, WIFI);
        assertEquals(WIFI, upper);
        assertEquals(WIFI, HomeFocusRouting.islandRight(NONE, upper, OPEN));
        assertEquals(OPEN, HomeFocusRouting.islandRight(NONE, NONE, OPEN));
        assertEquals(ISLAND, HomeFocusRouting.dockUp(ISLAND, NONE, NONE));
        assertEquals(NONE, HomeFocusRouting.dockUp(NONE, NONE, NONE));
    }

    @Test public void noActionableIslandKeepsOldTopAndDockExits() {
        assertEquals(CAPSULE, HomeFocusRouting.dockUp(NONE, NONE, CAPSULE));
        assertEquals(WIFI, HomeFocusRouting.dockUp(NONE, NONE, WIFI));
        assertEquals(DOCK, HomeFocusRouting.panelDown(NONE, DOCK));
        assertEquals(NONE, HomeFocusRouting.panelDown(NONE, NONE));
    }

    @Test public void inlinePanelKeepsInternalEntryWhenNoIslandAndReturnsToIslandWhenAvailable() {
        assertEquals(ISLAND, HomeFocusRouting.dockUp(ISLAND, INLINE_BOTTOM, INLINE_TOP));
        assertEquals(INLINE_TOP, HomeFocusRouting.islandRight(NONE, INLINE_TOP, OPEN));
        assertEquals(ISLAND, HomeFocusRouting.panelDown(ISLAND, DOCK));
        assertEquals(INLINE_BOTTOM, HomeFocusRouting.dockUp(NONE, INLINE_BOTTOM, INLINE_TOP));
        assertEquals(DOCK, HomeFocusRouting.panelDown(NONE, DOCK));
    }
}
