package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class BackdropBlurTest {
    @Test public void flatFieldRemainsUnchanged() {
        int[] pixels = new int[45];
        java.util.Arrays.fill(pixels, 0xff346789);
        BackdropBlur.apply(pixels, new int[pixels.length], 9, 5, 3);
        for (int color : pixels) assertEquals(0xff346789, color);
    }

    @Test public void isolatedWhitePixelSpreadsSymmetrically() {
        int[] pixels = new int[81];
        java.util.Arrays.fill(pixels, 0xff000000);
        pixels[40] = 0xffffffff;
        BackdropBlur.apply(pixels, new int[pixels.length], 9, 9, 1);
        assertTrue((pixels[40] & 255) < 255);
        assertTrue((pixels[39] & 255) > 0);
        assertEquals(pixels[39], pixels[41]);
        assertEquals(pixels[31], pixels[49]);
        assertEquals(pixels[39], pixels[31]);
        assertEquals(0xff000000, pixels[0]);
    }

    @Test public void singlePixelHandlesRadiusLargerThanImage() {
        int[] pixels = {0xffabc123};
        BackdropBlur.apply(pixels, new int[1], 1, 1, 3);
        assertEquals(0xffabc123, pixels[0]);
    }
}
