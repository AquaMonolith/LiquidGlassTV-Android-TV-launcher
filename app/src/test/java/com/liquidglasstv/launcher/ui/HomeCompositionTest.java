package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeCompositionTest {
    @Test
    public void layoutsFitTheAvailableAreaWithUserOffsets() {
        String[] layouts = {"cinematic", "classic", "compact", "focus", "control_center", "islands"};
        int[][] screens = {{576, 324}, {864, 486}, {1152, 648}, {1728, 972}};
        int cases = 0;
        for (int[] screen : screens) {
            int w = screen[0], h = screen[1];
            for (String layout : layouts) {
                for (int top : new int[]{16, 78, 136}) {
                    for (int dock : new int[]{100, 145, 180}) {
                        int bottom = h - dock - 20;
                        if (bottom <= top + 20) continue;
                        for (int clockW : new int[]{0, 170, 390, 540}) {
                            for (int weatherH : new int[]{0, 65, 125, 180}) {
                                for (float scale : new float[]{.75f, 1f, 1.5f}) {
                                    for (int offset : new int[]{-300, 0, 300}) {
                                        HomeComposition.Box[] boxes = HomeComposition.arrange(layout,
                                                w, top, bottom, 24, 16, clockW, clockW == 0 ? 0 : 185,
                                                weatherH == 0 ? 0 : 340, weatherH, scale,
                                                offset, -offset, -offset, offset);
                                        for (HomeComposition.Box box : boxes) {
                                            assertTrue(box.x >= 24);
                                            assertTrue(box.y >= top);
                                            assertTrue(box.right() <= w - 24);
                                            assertTrue(box.bottom() <= bottom);
                                        }
                                        HomeComposition.Box a = boxes[0], b = boxes[1];
                                        if (a.width > 0 && b.width > 0) {
                                            assertTrue(a.right() + 16 <= b.x || b.right() + 16 <= a.x
                                                    || a.bottom() + 16 <= b.y || b.bottom() + 16 <= a.y);
                                        }
                                        cases++;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue(cases > 10000);
    }

    @Test
    public void preferredWeatherScaleIsUsedWhenThereIsRoom() {
        HomeComposition.Box[] boxes = HomeComposition.arrange("classic", 1200, 80, 600, 24, 16,
                220, 100, 280, 100, 1.5f, 0, 0, 0, 0);
        assertEquals(1.5f, boxes[1].scale, .001f);
    }
    @Test
    public void controlCenterReservesMeasuredPanelAndSeparateRows() {
        int width = 1152, edge = 24, gap = 16, panelW = 350;
        int panelX = width - edge - panelW;
        for (int offset : new int[]{-300, 0, 300}) {
            HomeComposition.Box[] boxes = HomeComposition.arrange("control_center", width, 78, 448,
                    edge, gap, 540, 185, 340, 180, .9f,
                    offset, -offset, -offset, offset, panelW + gap);
            HomeComposition.Box clock = boxes[0], weather = boxes[1];
            assertTrue(clock.right() + gap <= panelX);
            assertTrue(weather.right() + gap <= panelX);
            assertTrue(clock.bottom() + gap <= weather.y);
            assertTrue(weather.bottom() <= 448);
        }
    }

    @Test
    public void actualDockPositionDefinesContentBoundary() {
        int top = 72, gap = 16, height = 648, dockH = 140;
        int lowerDockTop = height - dockH - 36;
        int raisedDockTop = height - dockH - 160;
        assertEquals(456, HomeComposition.contentBottom(top, lowerDockTop, gap));
        assertEquals(332, HomeComposition.contentBottom(top, raisedDockTop, gap));
        assertEquals(top, HomeComposition.contentBottom(top, top, gap));
    }

    @Test
    public void customDockKeepsItsOwnOffsetInTheAvailableLane() {
        int first = HomeComposition.dockTop(648, 80, 140, 16, 180, 420);
        int raised = HomeComposition.dockTop(648, 80, 140, 16, 180, 380);
        assertEquals(420, first);
        assertEquals(40, first - raised);
        assertEquals(276, HomeComposition.dockTop(648, 80, 140, 16, 180, 0));
        assertEquals(508, HomeComposition.dockTop(648, 80, 140, 16, 180, 1000));
    }

    @Test
    public void zeroHeightDoesNotInventSpaceOrKeepVisibleCards() {
        HomeComposition.Box[] boxes = HomeComposition.arrange("control_center", 576, 100, 100,
                24, 16, 220, 100, 280, 100, .9f, 0, 0, 0, 0, 210);
        for (HomeComposition.Box box : boxes) {
            assertEquals(100, box.bottom());
            assertEquals(0f, box.scale, .001f);
        }
    }

    @Test
    public void raisedDockLeavesWeatherAndClockAnchorsStableUntilTheyWouldCollide() {
        HomeComposition.Box[] before = HomeComposition.arrangeAnchored("classic", 1152, 78, 520,
                24, 16, 300, 100, 280, 100, .9f, 0, 0, 0, 0, 0, 520);
        HomeComposition.Box[] after = HomeComposition.arrangeAnchored("classic", 1152, 78, 470,
                24, 16, 300, 100, 280, 100, .9f, 0, 0, 0, 0, 0, 520);
        assertEquals(before[0].x, after[0].x);
        assertEquals(before[0].y, after[0].y);
        assertEquals(before[1].x, after[1].x);
        assertEquals(before[1].y, after[1].y);
        HomeComposition.Box[] cramped = HomeComposition.arrangeAnchored("classic", 1152, 78, 150,
                24, 16, 300, 100, 280, 100, .9f, 0, 0, 0, 0, 0, 520);
        assertTrue(cramped[0].bottom() <= 150);
        assertTrue(cramped[1].bottom() <= 150);
    }

}
