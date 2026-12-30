package com.liquidglasstv.launcher.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class AppArtworkLoader implements AutoCloseable {
    private final PackageManager pm;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
        Thread thread = new Thread(r, "app-artwork");
        thread.setDaemon(true);
        return thread;
    });
    private final LruCache<String, Bitmap> cache;
    private final Set<String> missing = Collections.synchronizedSet(new HashSet<>());
    private final WeakHashMap<ImageView, Future<?>> requests = new WeakHashMap<>();
    private volatile long generation;
    private volatile boolean closed;

    public AppArtworkLoader(Context context, int cacheKb) {
        pm = context.getApplicationContext().getPackageManager();
        cache = new LruCache<String, Bitmap>(cacheKb) {
            @Override protected int sizeOf(String key, Bitmap value) {
                return Math.max(1, (value.getAllocationByteCount() + 1023) / 1024);
            }
        };
    }

    public void bind(ImageView image, ComponentName component, boolean tvApp) {
        Future<?> old = requests.remove(image);
        if (old != null) {
            old.cancel(true);
            executor.purge();
        }
        String key = component.flattenToString();
        Object token = new Object();
        image.setTag(token);
        image.setImageDrawable(null);
        image.setVisibility(View.INVISIBLE);
        if (closed || !tvApp || missing.contains(key)) return;

        Bitmap cached = cache.get(key);
        if (cached != null) {
            display(image, cached);
            return;
        }
        long current = generation;
        WeakReference<ImageView> target = new WeakReference<>(image);
        Future<?> request = executor.submit(() -> {
            Bitmap artwork = load(component);
            if (Thread.currentThread().isInterrupted()) return;
            synchronized (cache) {
                if (closed || current != generation) return;
                if (artwork == null) missing.add(key);
                else cache.put(key, artwork);
            }
            main.post(() -> {
                ImageView view = target.get();
                if (view == null || closed || generation != current || view.getTag() != token) return;
                requests.remove(view);
                if (artwork != null) display(view, artwork);
            });
        });
        requests.put(image, request);
    }

    private void display(ImageView view, Bitmap artwork) {
        view.setImageBitmap(artwork);
        view.setVisibility(View.VISIBLE);
    }

    private Bitmap load(ComponentName component) {
        try {
            Drawable banner = pm.getActivityInfo(component, 0).loadBanner(pm);
            if (banner == null) banner = pm.getApplicationBanner(component.getPackageName());
            if (banner == null) return null;
            int width = banner.getIntrinsicWidth();
            int height = banner.getIntrinsicHeight();
            if (width <= 0 || height <= 0 || width < height * 1.3f) return null;
            float scale = Math.min(1f, Math.min(320f / width, 180f / height));
            int w = Math.max(1, Math.round(width * scale));
            int h = Math.max(1, Math.round(height * scale));
            Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            banner.setBounds(0, 0, w, h);
            banner.draw(new Canvas(bitmap));
            return bitmap;
        } catch (PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    public void cancelPending() {
        synchronized (cache) { generation++; }
        for (Future<?> request : requests.values()) request.cancel(true);
        requests.clear();
        executor.purge();
        main.removeCallbacksAndMessages(null);
    }

    public void invalidate() {
        cancelPending();
        synchronized (cache) {
            cache.evictAll();
            missing.clear();
        }
    }

    @Override public void close() {
        closed = true;
        invalidate();
        executor.shutdownNow();
    }
}
