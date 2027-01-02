package com.liquidglasstv.launcher;

import org.junit.Test;
import java.util.Random;
import static org.junit.Assert.*;

public class FestiveReflectionRasterTest {
    private static final int SIZE = FestiveReflectionRaster.SIZE;

    private static final class Photo implements FestiveReflectionRaster.RowReader {
        final int width, height;
        final int[] rgba;
        int reads, oldReads, widest;
        Photo(int width, int height) {
            this.width = width; this.height = height;
            rgba = new int[width * height];
            Random r = new Random(87L);
            for (int i = 0; i < rgba.length; i++) rgba[i] = r.nextInt();
        }
        @Override public void read(int[] out, int x, int y, int width) {
            assertTrue(x >= 0 && y >= 0 && y < height && x + width <= this.width && width <= out.length);
            reads++;
            widest = Math.max(widest, width);
            System.arraycopy(rgba, y * this.width + x, out, 0, width);
        }
        int getPixel(int x, int y) {
            oldReads++;
            return rgba[y*width+x];
        }
    }

    // Exact reference loop from FestiveDecorView in 0.14.1, with Bitmap.getPixel
    // replaced by the reference input array. All comparisons include alpha and RGB.
    private static int[] reference(Photo photo, float[] rect, float[] image, int tint, boolean tree) {
        int[] pixels = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float u = (x + .5f) / SIZE, v = (y + .5f) / SIZE;
                float px = rect[0] + (rect[2]-rect[0]) * u, py = rect[1] + (rect[3]-rect[1]) * v;
                if (!(px >= image[0] && px < image[2] && py >= image[1] && py < image[3])) continue;
                float dx = u * 2f - 1f, dy = v * 2f - 1f;
                float r2 = dx*dx + dy*dy;
                if (r2 >= 1f) continue;
                int ix = Math.min(photo.width - 1, Math.max(0,
                        (int) ((px - image[0]) / (image[2]-image[0]) * photo.width)));
                int iy = Math.min(photo.height - 1, Math.max(0,
                        (int) ((py - image[1]) / (image[3]-image[1]) * photo.height)));
                int needle = photo.getPixel(ix, iy);
                int alpha = needle >>> 24;
                float luminance = (((needle >> 16) & 255) * .22f
                        + ((needle >> 8) & 255) * .62f + (needle & 255) * .16f) / 255f;
                int a = GarlandGeometry.reflectionOpacity(alpha, luminance, r2, tree);
                pixels[y*SIZE+x] = (a << 24) | (tint & 0xFFFFFF);
            }
        }
        return pixels;
    }

    private static void verify(FestiveReflectionRaster raster, Photo photo, float[] rect,
                               float[] image, int tint, boolean tree) {
        assertArrayEquals(reference(photo, rect, image, tint, tree),
                raster.render(rect[0], rect[1], rect[2], rect[3], image[0], image[1], image[2], image[3],
                        photo.width, photo.height, tint, tree, photo));
    }

    @Test public void actualLampGeometryIsPixelEquivalentWithBoundedRowReads() {
        Photo garland = new Photo(1672, 202), tree = new Photo(496, 800);
        FestiveReflectionRaster raster = new FestiveReflectionRaster();
        // 720p / density 1.0, 1080p / density 1.5, and a compact layout.
        for (float density : new float[]{1f, 1.5f, .75f}) {
            float[] garlandBounds = {0, 0, 1280f*density, GarlandGeometry.HEIGHT_DP*density};
            float treeW = 238f*density, treeH = 322f*density;
            float scale = Math.min(treeW / tree.width, treeH / ((1f+GarlandGeometry.STAR_HEADROOM)*tree.height));
            float[] treeBounds = {treeW-tree.width*scale, treeH-tree.height*scale, treeW, treeH};
            int oldPointReads = garland.oldReads + tree.oldReads, rows = garland.reads + tree.reads;
            for (boolean isTree : new boolean[]{false, true}) {
                Photo photo = isTree ? tree : garland;
                float[] image = isTree ? treeBounds : garlandBounds;
                float w = image[2]-image[0], h = image[3]-image[1];
                for (FestiveLayoutData.Lamp lamp : isTree ? FestiveLayoutData.TREE : FestiveLayoutData.TOP) {
                    float size = h * (isTree ? GarlandGeometry.TREE_LED_HEIGHT : GarlandGeometry.TOP_LED_HEIGHT)
                            * lamp.scale;
                    float x = image[0]+lamp.x*w, y = image[1]+lamp.y*h;
                    double angle = Math.toRadians(lamp.angle);
                    float cx = x-(float)Math.sin(angle)*size*.44f, cy = y+(float)Math.cos(angle)*size*.44f;
                    float radius = size*(isTree ? GarlandGeometry.TREE_REFLECTION_RADIUS : GarlandGeometry.REFLECTION_RADIUS);
                    verify(raster, photo, new float[]{cx-radius, cy-radius, cx+radius, cy+radius},
                            image, GarlandGeometry.color(lamp.color), isTree);
                }
            }
            int oldReads = garland.oldReads+tree.oldReads-oldPointReads;
            int newReads = garland.reads+tree.reads-rows;
            assertTrue(newReads > 0 && newReads < oldReads / 10);
            System.out.printf("density=%.2f: legacy point reads=%d; batched row reads=%d; reduction=%.1f%%%n",
                    density, oldReads, newReads, 100d*(oldReads-newReads)/oldReads);
        }
        assertTrue(garland.widest <= garland.width && tree.widest <= tree.width);
    }

    @Test public void clippedAndVerySmallImagesPreservePixelsAndClearReusedBuffer() {
        FestiveReflectionRaster raster = new FestiveReflectionRaster();
        Photo photo = new Photo(3, 5);
        float[] image = {5.25f, 6.75f, 6.25f, 10.1f};
        for (boolean tree : new boolean[]{false, true}) {
            for (float[] rect : new float[][]{{0,0,20,20}, {5,6,6,8}, {6,10,7,11}, {40,50,80,90}, {5.25f,6.75f,6.25f,10.1f}}) {
                verify(raster, photo, rect, image, 0xFFAABBCC, tree);
            }
        }
        assertTrue(photo.widest <= 3);
    }
}
