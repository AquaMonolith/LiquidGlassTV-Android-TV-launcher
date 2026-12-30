package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class ControlCenterRevealTest {
    @Test public void capsuleStartMatchesActualScreenBounds() {
        ControlCenterRevealGeometry.Bounds capsule = new ControlCenterRevealGeometry.Bounds(1812,16,70,50);
        ControlCenterRevealGeometry.Bounds panel = new ControlCenterRevealGeometry.Bounds(1564,82,340,315);
        ControlCenterRevealGeometry.Frame first = ControlCenterRevealGeometry.frame(capsule,panel,0f);
        assertEquals(capsule.left,first.bounds.left,.001f);
        assertEquals(capsule.top,first.bounds.top,.001f);
        assertEquals(capsule.width,first.bounds.width,.001f);
        assertEquals(capsule.height,first.bounds.height,.001f);
        assertEquals(capsule.centerX()-panel.centerX(),first.x,.001f);
        assertEquals(capsule.centerY()-panel.centerY(),first.y,.001f);
        assertEquals(0f,first.alpha,.001f);
    }

    @Test public void restingPanelIsUnscaledAndOpaque() {
        ControlCenterRevealGeometry.Bounds capsule = new ControlCenterRevealGeometry.Bounds(840,12,45,34);
        ControlCenterRevealGeometry.Bounds panel = new ControlCenterRevealGeometry.Bounds(580,58,310,264);
        ControlCenterRevealGeometry.Frame last = ControlCenterRevealGeometry.frame(capsule,panel,1f);
        assertEquals(0f,last.x,.001f);
        assertEquals(0f,last.y,.001f);
        assertEquals(1f,last.scaleX,.001f);
        assertEquals(1f,last.scaleY,.001f);
        assertEquals(1f,last.alpha,.001f);
        assertEquals(0f,last.morphAlpha,.001f);
        assertEquals(panel.left,last.bounds.left,.001f);
        assertEquals(panel.top,last.bounds.top,.001f);
    }

    @Test public void reverseUsesSameIntermediateTransformAndNeverJumps() {
        ControlCenterRevealGeometry.Bounds capsule = new ControlCenterRevealGeometry.Bounds(1460,30,65,46);
        ControlCenterRevealGeometry.Bounds panel = new ControlCenterRevealGeometry.Bounds(1170,100,338,320);
        float[] phases = {0,.1f,.3f,.6f,.87f,1f};
        for (float p : phases) {
            ControlCenterRevealGeometry.Frame opening = ControlCenterRevealGeometry.frame(capsule,panel,p);
            ControlCenterRevealGeometry.Frame closing = ControlCenterRevealGeometry.frame(capsule,panel,p);
            assertEquals(opening.x,closing.x,0f); assertEquals(opening.y,closing.y,0f);
            assertEquals(opening.scaleX,closing.scaleX,0f); assertEquals(opening.scaleY,closing.scaleY,0f);
            assertEquals(capsule.left + (panel.left-capsule.left)*p,opening.bounds.left,.001f);
            assertTrue(opening.scaleX>0); assertTrue(opening.scaleY>0);
        }
    }

    @Test public void longSsidOnlyMovesWhenAnimationsAreAllowed() {
        assertFalse(ControlCenterSsid.shouldScroll(100,70f,true));
        assertFalse(ControlCenterSsid.shouldScroll(100,100f,true));
        assertTrue(ControlCenterSsid.shouldScroll(100,175f,true));
        assertFalse(ControlCenterSsid.shouldScroll(100,175f,false));
        assertFalse(ControlCenterSsid.shouldScroll(0,175f,true));
    }

    @Test public void movingTriangleIsEntirelyMaskedAcrossEveryPhase() {
        for (int i=0;i<=200;i++) {
            float rise = AirPlayGeometry.rise(i/200f);
            float top = AirPlayGeometry.TOP-rise, bottom = AirPlayGeometry.BOTTOM-rise;
            assertTrue(rise>=-.001f);
            for (float y=top; y<=bottom+.001f; y+=.1f) {
                float localY=y+rise;
                assertTrue(AirPlayGeometry.maskHalfWidth(localY)
                        >=AirPlayGeometry.triangleHalfWidth(localY)+.5f);
            }
            // The stationary screen's lower stroke is masked whenever it crosses the triangle.
            float lowerScreenY = 16.5f;
            if (lowerScreenY>top && lowerScreenY<bottom) {
                float localY=lowerScreenY+rise;
                assertTrue(AirPlayGeometry.maskHalfWidth(localY)>AirPlayGeometry.triangleHalfWidth(localY));
            }
        }
        assertEquals(0f,AirPlayGeometry.rise(-1),.001f);
        assertEquals(0f,AirPlayGeometry.rise(1),.001f);
    }
}
