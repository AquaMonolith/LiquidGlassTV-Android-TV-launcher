package com.liquidglasstv.launcher.ui;

/** Small, allocation-free separable blur for downsampled glass backdrops. */
final class BackdropBlur {
    private BackdropBlur() {}

    static void apply(int[] pixels, int[] scratch, int width, int height, int radius) {
        if (radius <= 0 || width <= 0 || height <= 0) return;
        // Two consecutive box filters give a smoother, approximately Gaussian falloff.
        for (int pass = 0; pass < 2; pass++) {
            axis(pixels, scratch, width, height, radius, true);
            axis(scratch, pixels, width, height, radius, false);
        }
    }

    private static void axis(int[] source, int[] dest, int width, int height,
                             int radius, boolean horizontal) {
        int length = horizontal ? width : height;
        int lines = horizontal ? height : width;
        int stride = horizontal ? 1 : width;
        int diameter = 2 * radius + 1;
        for (int line = 0; line < lines; line++) {
            int base = horizontal ? line * width : line;
            int a = 0, r = 0, g = 0, b = 0;
            for (int k = -radius; k <= radius; k++) {
                int color = source[base + clamp(k, length) * stride];
                a += color >>> 24;
                r += (color >>> 16) & 255;
                g += (color >>> 8) & 255;
                b += color & 255;
            }
            for (int i = 0; i < length; i++) {
                dest[base + i * stride] = ((a + diameter / 2) / diameter << 24)
                        | ((r + diameter / 2) / diameter << 16)
                        | ((g + diameter / 2) / diameter << 8)
                        | (b + diameter / 2) / diameter;
                int removed = source[base + clamp(i - radius, length) * stride];
                int added = source[base + clamp(i + radius + 1, length) * stride];
                a += (added >>> 24) - (removed >>> 24);
                r += ((added >>> 16) & 255) - ((removed >>> 16) & 255);
                g += ((added >>> 8) & 255) - ((removed >>> 8) & 255);
                b += (added & 255) - (removed & 255);
            }
        }
    }

    private static int clamp(int index, int length) {
        return Math.max(0, Math.min(length - 1, index));
    }
}
