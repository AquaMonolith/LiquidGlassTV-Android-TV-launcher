package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.LruCache;

import com.liquidglasstv.launcher.perf.DeviceProfile;

import java.io.InputStream;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Lifecycle-owned, latest-request-wins wallpaper decoder with a byte-budgeted cache. */
public final class WallpaperLoader implements AutoCloseable {
    public interface Callback {
        /** Main thread. drawable == null if decoding failed. */
        void onWallpaper(BitmapDrawable drawable, int resId);
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor bg = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
        Thread t = new Thread(r, "wallpaper-loader");
        t.setDaemon(true);
        return t;
    });
    private final LruCache<Integer, Bitmap> cache;
    private final int targetW;
    private final int targetH;
    private final Bitmap.Config config;
    private Future<?> pending;
    private long generation;
    private volatile boolean closed;

    public WallpaperLoader(Context ctx) {
        this(ctx, false);
    }

    /** Preview uses its own small cache, so it never cancels the real wallpaper. */
    public WallpaperLoader(Context ctx, boolean preview) {
        this(ctx, preview, false);
    }

    /** A gallery has its own decoder and thumbnail-sized, byte-budgeted cache. */
    public static WallpaperLoader forGallery(Context ctx) {
        return new WallpaperLoader(ctx, true, true);
    }

    private WallpaperLoader(Context ctx, boolean preview, boolean gallery) {
        app = ctx.getApplicationContext();
        DisplayMetrics dm = app.getResources().getDisplayMetrics();
        DeviceProfile profile = DeviceProfile.get(app);
        int width = Math.max(dm.widthPixels, dm.heightPixels);
        int height = Math.min(dm.widthPixels, dm.heightPixels);
        targetW = gallery ? Math.min(240, width) : preview ? Math.min(640, width) : width;
        targetH = gallery ? Math.min(135, height) : preview ? Math.min(360, height) : height;
        config = profile.isLowRam() || preview ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;
        cache = new LruCache<Integer, Bitmap>(gallery ? 4096 : preview ? 2048 : profile.wallpaperCacheKb()) {
            @Override
            protected int sizeOf(Integer key, Bitmap value) {
                return Math.max(1, (value.getAllocationByteCount() + 1023) / 1024);
            }
        };
    }

    /** Call on the main thread. A newer request always invalidates older callbacks. */
    public void load(final int resId, final Callback callback) {
        if (closed) return;
        cancel();
        final long request = generation;
        Bitmap cached = cache.get(resId);
        if (cached != null && !cached.isRecycled()) {
            main.post(() -> deliver(request, resId, cached, callback));
            return;
        }
        pending = bg.submit(() -> {
            Bitmap bm = decode(app, resId, targetW, targetH, config);
            if (Thread.currentThread().isInterrupted() || closed) return;
            if (bm != null) cache.put(resId, bm);
            main.post(() -> deliver(request, resId, bm, callback));
        });
    }

    private void deliver(long request, int resId, Bitmap bm, Callback callback) {
        if (closed || generation != request) return;
        callback.onWallpaper(bm == null ? null : new BitmapDrawable(app.getResources(), bm), resId);
    }

    /** Invalidate pending decoding and callbacks, while keeping reusable cached bitmaps. */
    public void cancel() {
        generation++;
        if (pending != null) {
            pending.cancel(true);
            pending = null;
            bg.purge();
        }
        main.removeCallbacksAndMessages(null);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        cancel();
        bg.shutdownNow();
        cache.evictAll();
    }

    public static BitmapDrawable decodeThumb(Context ctx, int resId) {
        Bitmap bm = decode(ctx, resId, 240, 135, Bitmap.Config.RGB_565);
        return bm == null ? null : new BitmapDrawable(ctx.getResources(), bm);
    }

    private static Bitmap decode(Context ctx, int resId, int width, int height, Bitmap.Config config) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = ctx.getResources().openRawResource(resId)) {
            BitmapFactory.decodeStream(in, null, bounds);
        } catch (Exception e) {
            return null;
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= width && bounds.outHeight / (sample * 2) >= height) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = config;
        try (InputStream in = ctx.getResources().openRawResource(resId)) {
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (Exception e) {
            return null;
        }
    }
}
