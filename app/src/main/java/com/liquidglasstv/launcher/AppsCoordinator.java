package com.liquidglasstv.launcher;

import android.os.Handler;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Coordinates asynchronous app catalog refreshes and coalesces package change events. */
final class AppsCoordinator {
    private final Consumer<Runnable> mainPost;
    private final ExecutorService executor;
    private final List<Runnable> callbacks = new ArrayList<>();
    private boolean loading;
    private boolean reloadPending;
    private boolean loaded;
    private boolean packagesChanged = true;
    private boolean presentationInvalidated = true;

    AppsCoordinator(Handler handler) {
        this(handler::post, Executors.newSingleThreadExecutor());
    }

    AppsCoordinator(Consumer<Runnable> mainPost, ExecutorService executor) {
        this.mainPost = mainPost;
        this.executor = executor;
    }

    boolean isLoading() {
        return loading;
    }

    boolean isLoaded() {
        return loaded;
    }

    void markPackagesChanged() {
        packagesChanged = true;
        presentationInvalidated = true;
    }

    void whenLoaded(Runnable callback) {
        if (callback != null) callbacks.add(callback);
    }

    void clearCallbacks() {
        callbacks.clear();
    }

    void close() {
        executor.shutdownNow();
        callbacks.clear();
    }

    void loadAppsAsync(Runnable onDone, Supplier<List<AppInfo>> loader,
                       BooleanSupplier hostUnavailable, Runnable invalidateIcons,
                       BiConsumer<List<AppInfo>, Boolean> onLoaded) {
        if (hostUnavailable.getAsBoolean() || executor.isShutdown()) return;
        if (onDone != null) callbacks.add(onDone);
        if (loading) {
            reloadPending = true;
            return;
        }
        if (packagesChanged) invalidateIcons.run();
        packagesChanged = false;
        loading = true;
        executor.execute(() -> {
            List<AppInfo> result = null;
            try {
                result = loader.get();
            } catch (RuntimeException error) {
                android.util.Log.w("LiquidGlassTV", "Could not refresh apps", error);
            }
            List<AppInfo> loadedApps = result;
            mainPost.accept(() -> {
                if (hostUnavailable.getAsBoolean() || executor.isShutdown()) return;
                loading = false;
                if (reloadPending || packagesChanged) {
                    reloadPending = false;
                    loadAppsAsync(null, loader, hostUnavailable, invalidateIcons, onLoaded);
                    return;
                }
                if (loadedApps != null) {
                    loaded = true;
                    boolean invalidatePresentation = presentationInvalidated;
                    presentationInvalidated = false;
                    onLoaded.accept(loadedApps, invalidatePresentation);
                } else {
                    packagesChanged = true;
                }
                List<Runnable> pending = new ArrayList<>(callbacks);
                callbacks.clear();
                for (Runnable callback : pending) callback.run();
            });
        });
    }
}
