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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Обои: декод в фоне, inSampleSize под размер экрана, кэш на 1-2 битмапа (ревью, P-4).
 */
public final class WallpaperLoader {

    public interface Callback {
        /** Главный поток. drawable == null - декод не удался. */
        void onWallpaper(BitmapDrawable drawable, int resId);
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "wallpaper-loader");
        t.setDaemon(true);
        return t;
    });
    private final LruCache<Integer, Bitmap> cache;
    private final int targetW;
    private final int targetH;
    private final Bitmap.Config config;
    private int currentResId = -1;

    public WallpaperLoader(Context ctx) {
        this.app = ctx.getApplicationContext();
        DisplayMetrics dm = app.getResources().getDisplayMetrics();
        this.targetW = Math.max(dm.widthPixels, dm.heightPixels);
        this.targetH = Math.min(dm.widthPixels, dm.heightPixels);
        DeviceProfile profile = DeviceProfile.get(app);
        this.config = profile.isLowRam() ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;
        this.cache = new LruCache<Integer, Bitmap>(profile.wallpaperCacheCount()) {
            @Override
            protected int sizeOf(Integer key, Bitmap value) {
                return 1;
            }
        };
    }

    /** Повторный вызов отменяет предыдущий запрос: колбэк придёт только для последнего resId. */
    public void load(final int resId, final Callback callback) {
        currentResId = resId;
        Bitmap cached = cache.get(resId);
        if (cached != null && !cached.isRecycled()) {
            main.post(() -> {
                if (currentResId == resId) {
                    callback.onWallpaper(new BitmapDrawable(app.getResources(), cached), resId);
                }
            });
            return;
        }
        bg.execute(() -> {
            Bitmap bm = decode(resId);
            if (bm != null) cache.put(resId, bm);
            main.post(() -> {
                if (currentResId != resId) return;
                callback.onWallpaper(bm == null ? null : new BitmapDrawable(app.getResources(), bm), resId);
            });
        });
    }

    /** Небольшая миниатюра для превью (inSampleSize = 8). */
    public static BitmapDrawable decodeThumb(Context ctx, int resId) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ctx.getResources().openRawResource(resId)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= 240 && bounds.outHeight / (sample * 2) >= 135) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream in = ctx.getResources().openRawResource(resId)) {
                Bitmap bm = BitmapFactory.decodeStream(in, null, opts);
                return bm == null ? null : new BitmapDrawable(ctx.getResources(), bm);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private Bitmap decode(int resId) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = app.getResources().openRawResource(resId)) {
            BitmapFactory.decodeStream(in, null, bounds);
        } catch (Exception e) {
            return null;
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        int sample = 1;
        while ((bounds.outWidth / (sample * 2)) >= targetW
                && (bounds.outHeight / (sample * 2)) >= targetH) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = config;
        try (InputStream in = app.getResources().openRawResource(resId)) {
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (Exception e) {
            return null;
        }
    }
}
