package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockResponsiveTest {
    private static DockGeometry.Metrics choose(int width, int count, int level, float density, boolean compact) {
        return DockGeometry.responsive(width, count, Math.round(48 * density), Math.round(144 * density),
                level, 5, density, compact);
    }

    @Test public void tenFavoritesAndAllAppsFitEveryLevelOnMeasuredTvWidth() {
        // A 1920px screen whose Android UI density is 2x gives only 960dp of
        // layout space. The old preset-width cap clipped the larger sizes here.
        for (boolean compact : new boolean[]{false,true}) {
            int previous = 0;
            for (int level=0; level<5; level++) {
                DockGeometry.Metrics m=choose(1920,11,level,2f,compact);
                assertEquals(11,m.visibleSlots);
                assertFalse(m.scrolling);
                assertEquals(m.contentWidth(),m.viewport);
                assertTrue(m.viewport<=1920);
                assertTrue("size choices remain visually distinct", m.icon>previous);
                previous=m.icon;
                assertEquals(0,m.scrollForFocus(10));
            }
        }
    }

    @Test public void smallDisplayFitsAllWhenLegiblyPossibleForFiveLevels() {
        for(int width:new int[]{720,960,1280}) {
            int previous=0;
            for(int level=0;level<5;level++) {
                DockGeometry.Metrics m=choose(width,11,level,1f,false);
                assertTrue(m.icon>previous);
                assertTrue(m.viewport<=width);
                assertFalse(m.scrolling);
                assertEquals(11,m.visibleSlots);
                previous=m.icon;
            }
        }
    }

    @Test public void manyFavoritesScrollOnlyWholeCellsWithFocusRoom() {
        for (boolean compact:new boolean[]{false,true}) {
            for(int level=0;level<5;level++) {
                DockGeometry.Metrics m=choose(800,30,level,1f,compact);
                assertTrue(m.scrolling);
                assertTrue(m.icon>=40);
                assertEquals(m.gap/2,m.horizontalPadding);
                assertEquals(0,m.gap%2);
                assertEquals(m.visibleSlots*m.stride(),m.viewport);
                assertEquals(m.itemCount*m.stride(),m.contentWidth());
                assertTrue(m.viewport<=800);
                int maxScroll=m.contentWidth()-m.viewport;
                for(int focus=0;focus<m.itemCount;focus++) {
                    int scroll=m.scrollForFocus(focus);
                    assertEquals(0,scroll%m.stride());
                    assertTrue(scroll>=0 && scroll<=maxScroll);
                    int left=m.horizontalPadding+focus*m.stride()-scroll;
                    assertTrue(left>=m.horizontalPadding);
                    assertTrue(left+m.icon<=m.viewport-m.horizontalPadding);
                    // The preceding and following icon stay beyond the viewport.
                    int start=scroll/m.stride();
                    assertTrue(m.horizontalPadding+(start-1)*m.stride()+m.icon-scroll<=0);
                    assertTrue(m.horizontalPadding+(start+m.visibleSlots)*m.stride()-scroll>=m.viewport);
                }
                assertEquals(maxScroll,m.scrollForFocus(m.itemCount-1));
            }
        }
    }

    @Test public void nearFloorDoesNotCollapseEveryPresetToTheSameSize() {
        int previous=0;
        for(int level=0;level<5;level++) {
            DockGeometry.Metrics m=choose(550,11,level,1f,false);
            assertTrue(m.icon>previous);
            assertTrue(m.viewport<=550);
            previous=m.icon;
        }
    }

    @Test public void responsiveViewportAndPositionStayOnScreen() {
        for(int width:new int[]{576,720,1280,1920,3840}) {
            for(int count:new int[]{1,4,11,30}) {
                DockGeometry.Metrics m=choose(width,count,4,1f,false);
                assertTrue(m.viewport<=width);
                for(int position:new int[]{0,50,100}) {
                    HomeComposition.Box b=DockGeometry.place(width,540,m.viewport,m.height(),position,position,40,36);
                    assertTrue(b.x>=0 && b.right()<=width);
                    assertTrue(b.y>=0 && b.bottom()<=540);
                }
                assertTrue(m.sameLayout(choose(width,count,4,1f,false)));
            }
        }
    }

    @Test public void reflectionPassIsDiagonalContinuousAndNeverOnInactiveTile() {
        float a=DockGeometry.diagonalReflectionOffset(100,100,37,0f);
        float b=DockGeometry.diagonalReflectionOffset(100,100,37,.5f);
        float c=DockGeometry.diagonalReflectionOffset(100,100,37,1f);
        assertTrue(a < -50f);
        assertEquals(0f,b,.001f);
        assertTrue(c > 50f);
        assertEquals(-a,c,.001f);
        for(int i=1;i<=100;i++) {
            assertTrue(DockGeometry.diagonalReflectionOffset(100,100,37,i/100f)
                    > DockGeometry.diagonalReflectionOffset(100,100,37,(i-1)/100f));
        }
        assertTrue(DockGeometry.startFocusReflection(true,true,false,false,true,true));
        assertFalse(DockGeometry.startFocusReflection(false,true,false,false,true,true));
        assertFalse(DockGeometry.startFocusReflection(true,false,false,false,true,true)); // reduced motion
        assertFalse(DockGeometry.startFocusReflection(true,true,true,false,true,true)); // rebuilt
        assertFalse(DockGeometry.startFocusReflection(true,true,false,true,true,true)); // preview
        assertFalse(DockGeometry.startFocusReflection(true,true,false,false,false,true)); // popup
        assertFalse(DockGeometry.startFocusReflection(true,true,false,false,true,false)); // non-home
    }
}
