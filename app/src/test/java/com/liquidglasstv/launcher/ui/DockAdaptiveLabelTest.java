package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockAdaptiveLabelTest {
    @Test public void showsBelowWhenTheWholeLabelAndGapFit() {
        DockGeometry.LabelPlacement p=DockGeometry.labelVertical(720,460,590,26,8,8);
        assertTrue(p.below);
        assertEquals(598,p.top);
        assertEquals(624,p.bottom());

        // Exactly the required space including the safe edge is sufficient.
        p=DockGeometry.labelVertical(720,544,678,26,8,8);
        assertTrue(p.below);
        assertEquals(712,p.bottom());
    }

    @Test public void bottomDockMovesLabelAboveBeforeAnyClipping() {
        for(int lower:new int[]{679,695,712,720}) {
            DockGeometry.LabelPlacement p=DockGeometry.labelVertical(720,lower-110,lower,26,8,8);
            assertFalse(p.below);
            assertEquals(lower-110-8,p.bottom());
            assertTrue(p.top>=8);
            assertTrue(p.bottom()<=712);
        }
    }

    @Test public void usesExpandedIconBoundsNotOnlyTheUnfocusedDock() {
        // The dock itself ends at 678 and would just fit below, but the focused
        // icon's expanded edge protrudes three pixels farther.
        DockGeometry.LabelPlacement p=DockGeometry.labelVertical(720,540,681,26,8,8);
        assertFalse(p.below);
        assertEquals(532,p.bottom());
        // At the upper edge, protruding above the dock must also be avoided.
        p=DockGeometry.labelVertical(720,30,716,26,8,8);
        assertFalse(p.below);
        assertEquals(8,p.top); // clamp, because neither side physically fits
    }

    @Test public void ifNeitherSideFitsChooseMoreRoomAndClampTheFullName() {
        DockGeometry.LabelPlacement p=DockGeometry.labelVertical(100,8,75,30,8,8);
        assertTrue(p.below);
        assertEquals(62,p.top);
        assertEquals(92,p.bottom());
        assertEquals(30,p.height);
        p=DockGeometry.labelVertical(100,24,96,30,8,8);
        assertFalse(p.below);
        assertEquals(8,p.top);
        assertEquals(38,p.bottom());
        assertEquals(30,p.height);
    }

    @Test public void everyPositionAndSizeAcrossLayoutsKeepsSafeVerticalBounds() {
        for(String layout:new String[]{"classic","compact","focus","control_center","islands","cinematic"}) {
            for(int[] screen:new int[][]{{576,324},{720,480},{1280,720},{1920,1080},{3840,2160}}) {
                for(int level=0;level<5;level++) {
                    DockGeometry.Metrics m=DockGeometry.responsive(screen[0],11,48,144,level,5,1f,
                            "compact".equals(layout));
                    for(int y=0;y<=100;y++) {
                        HomeComposition.Box dock=DockGeometry.place(screen[0],screen[1],m.viewport,m.height(),
                                50,y,40,36);
                        DockGeometry.LabelPlacement p=DockGeometry.labelVertical(screen[1],dock.y,dock.bottom(),26,8,8);
                        assertTrue(p.top>=8);
                        assertTrue(p.bottom()<=screen[1]-8);
                        assertEquals(26,p.height);
                        if(screen[1]-8-dock.bottom()-8>=26) {
                            assertTrue(p.below);
                            assertEquals(dock.bottom()+8,p.top);
                        } else if(dock.y-8-8>=26) {
                            assertFalse(p.below);
                            assertEquals(dock.y-8,p.bottom());
                        }
                    }
                }
            }
        }
    }

    @Test public void normalTextKeepsSizeAndFullLongNamesAreScaledNotTruncated() {
        assertEquals(1f,DockGeometry.labelScale(180f,26f,720,480,8),.001f);
        // Long name uses more than the old arbitrary 420px maximum if it fits.
        assertEquals(1f,DockGeometry.labelScale(550f,26f,720,480,8),.001f);
        float scale=DockGeometry.labelScale(1000f,26f,721,480,8);
        assertEquals(.705f,scale,.001f);
        float width=1000f*scale;
        float center=DockGeometry.labelCenter(721,0,width,8);
        assertTrue(center-width/2>=8-.001f);
        assertTrue(center+width/2<=713+.001f);
        assertEquals(360.5f,center,.001f);
        center=DockGeometry.labelCenter(720,720,151.5f,8);
        assertEquals(712f,center+151.5f/2,.001f);
    }

    @Test public void tinyPhysicalDisplaysStillGiveTheLabelAVisibleBound() {
        for(int width=1;width<35;width++) {
            for(int height=1;height<35;height++) {
                float scale=DockGeometry.labelScale(100f,26f,width,height,8);
                assertTrue(scale>0f);
                int scaledH=Math.max(1,(int)Math.ceil(26f*scale));
                DockGeometry.LabelPlacement p=DockGeometry.labelVertical(height,0,height,scaledH,8,8);
                assertTrue(p.top>=0 && p.bottom()<=height);
                assertTrue(p.height>0);
                assertEquals(scaledH,p.height);
                float scaledW=100f*scale;
                float center=DockGeometry.labelCenter(width,-10,scaledW,8);
                assertTrue(center-scaledW/2>=-.001f);
                assertTrue(center+scaledW/2<=width+.001f);
            }
        }
    }
}
