package com.liquidglasstv.launcher;

import android.os.Handler;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Coordinates asynchronous app catalog refreshes and coalesces package change events. */
final class AppsCoordinator {
    private final Handler handler;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<Runnable> callbacks = new ArrayList<>();
    private boolean loading;
    private boolean reloadPending;
    private boolean loaded;
    private boolean packagesChanged = true;

    AppsCoordinator(Handler handler) {
        this.handler = handler;
    }

    boolean isLoading() {
        return loading;
    }

    boolean isLoaded() {
        return loaded;
    }

    boolean hasPendingPackageChanges() {
        return packagesChanged;
    }

    void markPackagesChanged() {
        packagesChanged = true;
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
                       Consumer<List<AppInfo>> onLoaded) {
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
            handler.post(() -> {
                if (hostUnavailable.getAsBoolean()) return;
                loading = false;
                if (reloadPending || packagesChanged) {
                    reloadPending = false;
                    loadAppsAsync(null, loader, hostUnavailable, invalidateIcons, onLoaded);
                    return;
                }
                if (loadedApps != null) {
                    loaded = true;
                    onLoaded.accept(loadedApps);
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
