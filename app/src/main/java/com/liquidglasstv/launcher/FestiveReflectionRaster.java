package com.liquidglasstv.launcher;

import java.util.Arrays;

/**
 * Bake the same 28×28 masked reflection pixels as the original point sampler, using
 * one bulk bitmap read for each distinct source row rather than one JNI read per texel.
 * Reuse the buffers between lamps during one layout; the input photo is never copied.
 */
final class FestiveReflectionRaster {
    static final int SIZE = 28;

    interface RowReader {
        void read(int[] target, int x, int y, int width);
    }

    private final int[] pixels = new int[SIZE * SIZE];
    private final int[] sampleX = new int[SIZE];
    private int[] row = new int[0];

    int[] render(float left, float top, float right, float bottom,
                 float imageLeft, float imageTop, float imageRight, float imageBottom,
                 int imageWidth, int imageHeight, int tint, boolean tree, RowReader source) {
        Arrays.fill(pixels, 0);
        if (imageLeft >= imageRight || imageTop >= imageBottom || imageWidth <= 0 || imageHeight <= 0)
            return pixels;
        float width = right - left, height = bottom - top;
        float imageW = imageRight - imageLeft, imageH = imageBottom - imageTop;
        int minX = imageWidth, maxX = -1;
        for (int x = 0; x < SIZE; x++) {
            float u = (x + .5f) / SIZE;
            float px = left + width * u;
            int ix = px < imageLeft || px >= imageRight ? -1
                    : Math.min(imageWidth - 1, Math.max(0, (int) ((px - imageLeft) / imageW * imageWidth)));
            sampleX[x] = ix;
            if (ix >= 0) {
                minX = Math.min(minX, ix);
                maxX = Math.max(maxX, ix);
            }
        }
        if (maxX < minX) return pixels;
        int span = maxX - minX + 1;
        if (row.length < span) row = new int[span];
        int lastY = -1;
        for (int y = 0; y < SIZE; y++) {
            float v = (y + .5f) / SIZE;
            float py = top + height * v;
            if (py < imageTop || py >= imageBottom) continue;
            int iy = Math.min(imageHeight - 1, Math.max(0, (int) ((py - imageTop) / imageH * imageHeight)));
            if (iy != lastY) {
                source.read(row, minX, iy, span);
                lastY = iy;
            }
            for (int x = 0; x < SIZE; x++) {
                int ix = sampleX[x];
                if (ix < 0) continue;
                float u = (x + .5f) / SIZE;
                float dx = u * 2f - 1f, dy = v * 2f - 1f;
                float r2 = dx*dx + dy*dy;
                if (r2 >= 1f) continue;
                int needle = row[ix - minX];
                int alpha = needle >>> 24;
                float luminance = (((needle >> 16) & 255) * .22f
                        + ((needle >> 8) & 255) * .62f + (needle & 255) * .16f) / 255f;
                int a = GarlandGeometry.reflectionOpacity(alpha, luminance, r2, tree);
                pixels[y*SIZE+x] = (a << 24) | (tint & 0xFFFFFF);
            }
        }
        // Bitmap.createBitmap(int[], ...) copies these pixels before the next lamp.
        return pixels;
    }
}
