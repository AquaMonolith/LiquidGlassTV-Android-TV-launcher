package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockGeometryTest {
    @Test public void allLayoutsDefaultToBottomBaseline() {
        for (String preset : new String[]{"cinematic","classic","compact","focus","islands","control_center"}) {
            assertEquals(50, HomeComposition.defaultPosition(preset, HomeComposition.Element.DOCK, false));
            HomeComposition.Box baseline = DockGeometry.place(1920,1080,800,128,
                    HomeComposition.defaultPosition(preset, HomeComposition.Element.DOCK, true),
                    50,40,36);
            assertEquals(1080-36, baseline.bottom());
        }
    }

    @Test public void verticalControlIsMonotonicAndKeepsLabelRoom() {
        for (int travel : new int[]{0,1,18,40,100,552,900,1970}) {
            int top = DockGeometry.yAtPercent(travel,0,40,36);
            int baseline = DockGeometry.yAtPercent(travel,50,40,36);
            assertTrue(top <= baseline);
            assertEquals(Math.min(40,travel),top);
            assertEquals(travel,DockGeometry.yAtPercent(travel,100,40,36));
            for (int p=1;p<=100;p++) {
                int y = DockGeometry.yAtPercent(travel,p,40,36);
                assertTrue(y >= top && y <= travel);
                assertTrue(y >= DockGeometry.yAtPercent(travel,p-1,40,36));
            }
        }
        assertEquals(516,DockGeometry.yAtPercent(552,50,40,36));
        assertTrue(DockGeometry.yAtPercent(552,40,40,36)<516);
        assertTrue(DockGeometry.yAtPercent(552,60,40,36)>516);
    }

    @Test public void manyFavoritesUseScrollableViewportWithinPhysicalBounds() {
        for (int w : new int[]{576,1280,1920,3840}) {
            for (String layout : new String[]{"cinematic","classic","compact","focus","islands","control_center"}) {
                int content = 80 * (144+16) + 60;
                int visible = DockGeometry.viewportWidth(w,content,204,HomeComposition.dockWidthFraction(layout));
                assertTrue(visible < content);
                assertTrue(visible <= w);
                assertEquals(visible,DockGeometry.place(w,324,visible,204,0,100,40,36).right());
                assertEquals(w,DockGeometry.place(w,324,visible,204,100,100,40,36).right());
                assertEquals(324,DockGeometry.place(w,324,visible,204,100,100,40,36).bottom());
            }
        }
    }

    @Test public void migratedExplicitPositionsKeepPhysicalTopWithinOneStep() {
        for (int oldTravel : new int[]{430,500,980}) {
            int newTravel=oldTravel+60; // Old labels occupied space beneath icons.
            for (int oldPercent : new int[]{0,15,50,75,93,100}) {
                int oldTop=HomeComposition.pixelAtPercent(oldTravel,oldPercent);
                int p=DockGeometry.migratePercent(oldTravel,oldPercent,newTravel,40,36);
                int y=DockGeometry.yAtPercent(newTravel,p,40,36);
                int expected=Math.max(40,oldTop);
                assertTrue(Math.abs(expected-y) <= Math.ceil(newTravel/100f)+1);
            }
        }
    }

    @Test public void focusedTextIsInBoundsAndDoesNotChangeSquareTileExtent() {
        assertEquals(66,DockGeometry.cellExtent(66));
        assertEquals(220,DockGeometry.labelCenterX(1280,220,170,8));
        assertEquals(93,DockGeometry.labelCenterX(1280,0,170,8));
        assertEquals(1187,DockGeometry.labelCenterX(1280,1280,170,8));
        assertEquals(50,DockGeometry.labelCenterX(100,50,420,8));
    }

    @Test public void onlyFocusedHomeTileCanDisplayOneName() {
        assertTrue(DockGeometry.showFocusedLabel(true,true,true,true,false,false));
        assertFalse(DockGeometry.showFocusedLabel(false,true,true,true,false,false));
        assertFalse(DockGeometry.showFocusedLabel(true,false,true,true,false,false));
        assertFalse(DockGeometry.showFocusedLabel(true,true,false,true,false,false));
        assertFalse(DockGeometry.showFocusedLabel(true,true,true,false,false,false));
        assertFalse(DockGeometry.showFocusedLabel(true,true,true,true,true,false));
        assertFalse(DockGeometry.showFocusedLabel(true,true,true,true,false,true));
    }
}
