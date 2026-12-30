package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeCompositionTest {
    @Test
    public void layoutsFitTheAvailableAreaWithUserOffsets() {
        String[] layouts = {"cinematic", "classic", "compact", "focus"};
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
}
