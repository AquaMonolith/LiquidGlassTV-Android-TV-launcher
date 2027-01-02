package com.liquidglasstv.launcher.web;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;

import org.json.JSONObject;

import com.liquidglasstv.launcher.system.MediaIslandListener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.function.Consumer;

/** Session controller tied to the launcher lifecycle, never to boot or an external server. */
public final class WebSettingsSession implements AutoCloseable {
    private final Activity activity;
    private final Supplier<RemoteSettings> settings;
    private final SharedPreferences preferences;
    private final Runnable afterRestore;
    private final Supplier<Boolean> launcherVisible;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] wallpaperIds;
    private final boolean fullScreen;
    private final Consumer<WebSettingsSession> ended;
    private final ConnectivityManager networkManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private LocalWebServer server;
    private final AdbOptimizer adbOptimizer;

    public WebSettingsSession(Activity activity, Supplier<RemoteSettings> settings,
                              Supplier<Boolean> launcherVisible, int[] wallpaperIds, SharedPreferences preferences,
                              Runnable afterRestore, boolean fullScreen, Consumer<WebSettingsSession> ended) throws IOException {
        this.activity = activity;
        this.settings = settings;
        this.preferences = preferences;
        this.afterRestore = afterRestore;
        this.launcherVisible = launcherVisible;
        this.wallpaperIds = wallpaperIds.clone();
        this.fullScreen = fullScreen;
        this.ended = ended;
        networkManager = activity.getSystemService(ConnectivityManager.class);
        LocalLink local = localAddress(networkManager);
        if (local == null) throw new IOException("No private IPv4 Wi-Fi / Ethernet");
        LinkAddress link = local.address;
        byte[] html;
        try (InputStream input = activity.getAssets().open("web-settings.html")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = input.read(buf)) != -1) out.write(buf, 0, n);
            html = out.toByteArray();
        }
        adbOptimizer = new AdbOptimizer(activity, preferences, this::isOpen, launcherVisible);
        server = new LocalWebServer((Inet4Address) link.getAddress(), link.getPrefixLength(), html,
                new LocalWebServer.Host() {
                    @Override public byte[] settings() throws Exception { return runOnMain(() -> snapshot()); }
                    @Override public byte[] update(String body) throws Exception {
                        return runOnMain(() -> {
                            if (!launcherVisible.get()) throw new IllegalStateException("Return to launcher");
                            settings.get().update(body, () -> WebBackupStore.captureBefore(activity, preferences));
                            return snapshot();
                        });
                    }
                    @Override public byte[] backups() throws Exception {
                        return runOnMain(() -> WebBackupStore.list(activity, preferences));
                    }
                    @Override public byte[] applyBackup(String body) throws Exception {
                        return runOnMain(() -> {
                            if (!launcherVisible.get()) throw new IllegalStateException("Return to launcher");
                            return WebBackupStore.request(activity, preferences, body, afterRestore);
                        });
                    }
                    @Override public byte[] optimization() throws Exception {
                        if (!isOpen()) throw new IllegalStateException("Session ended");
                        return PhoneOptimizer.snapshot(activity.getApplicationContext());
                    }
                    @Override public byte[] openOptimizationCard(String body) throws Exception {
                        return runOnMain(() -> {
                            if (!launcherVisible.get()) throw new IllegalStateException("Return to launcher");
                            return PhoneOptimizer.openCard(activity, preferences, body);
                        });
                    }
                    @Override public byte[] adbStatus() throws Exception { return adbOptimizer.snapshot(); }
                    @Override public byte[] adbRequest(String body) throws Exception { return adbOptimizer.request(body); }
                    @Override public byte[] mediaDiagnostics() throws Exception {
                        return runOnMain(() -> new JSONObject()
                                .put("report", MediaIslandListener.diagnosticsReport(activity))
                                .toString().getBytes(StandardCharsets.UTF_8));
                    }
                    @Override public byte[] frame() throws Exception {
                        return fullScreen ? ScreenProjectionService.running() ? ScreenProjectionService.frame() : null
                                : launcherFrame();
                    }
                    @Override public byte[] wallpaper(int index) { return wallpaperThumbnail(index); }
                    @Override public void closed() {
                        adbOptimizer.close();
                        unregisterNetworkCallback();
                        main.post(() -> ended.accept(WebSettingsSession.this));
                    }
                });
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onLost(Network network) {
                if (local.network.equals(network)) close();
            }
            @Override public void onLinkPropertiesChanged(Network network, LinkProperties properties) {
                if (!local.network.equals(network)) return;
                for (LinkAddress current : properties.getLinkAddresses()) {
                    if (current.getAddress().equals(link.getAddress()) && current.getPrefixLength() == link.getPrefixLength()) return;
                }
                close();
            }
        };
        try {
            networkManager.registerNetworkCallback(new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build(), networkCallback);
        } catch (RuntimeException failed) {
            server.close(); throw new IOException("Could not monitor local connection", failed);
        }
    }

    private byte[] snapshot() throws Exception {
        JSONObject latest = WebBackupStore.latest(activity);
        return new JSONObject().put("settings", settings.get().snapshot())
                .put("backup", latest == null ? JSONObject.NULL : latest)
                .put("currentBackup", WebBackupStore.current(preferences))
                .put("preview", fullScreen ? "screen" : "launcher")
                .put("previewActive", fullScreen ? ScreenProjectionService.running() : launcherVisible.get())
                .toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] runOnMain(java.util.concurrent.Callable<byte[]> task) throws Exception {
        if (!isOpen()) throw new IllegalStateException("Session ended");
        FutureTask<byte[]> future = new FutureTask<>(() -> {
            if (!isOpen() || activity.isFinishing() || activity.isDestroyed())
                throw new IllegalStateException("Session ended");
            return task.call();
        });
        main.post(future);
        try { return future.get(2, TimeUnit.SECONDS); }
        catch (java.util.concurrent.ExecutionException error) {
            if (error.getCause() instanceof IllegalArgumentException) throw (IllegalArgumentException) error.getCause();
            throw error;
        } finally { future.cancel(false); }
    }

    private static final class LocalLink {
        final Network network; final LinkAddress address;
        LocalLink(Network network, LinkAddress address) { this.network = network; this.address = address; }
    }

    private static LocalLink localAddress(ConnectivityManager manager) {
        if (manager == null) return null;
        try {
            List<Network> networks = new ArrayList<>();
            Network active = manager.getActiveNetwork();
            if (active != null) networks.add(active);
            for (Network network : manager.getAllNetworks()) if (!networks.contains(network)) networks.add(network);
            for (Network network : networks) {
                NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
                if (capabilities == null || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                        || (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) continue;
                LinkProperties properties = manager.getLinkProperties(network);
                if (properties == null) continue;
                for (LinkAddress link : properties.getLinkAddresses()) {
                    InetAddress ip = link.getAddress();
                    if (ip instanceof Inet4Address && (ip.isSiteLocalAddress() || ip.isLinkLocalAddress())
                            && link.getPrefixLength() >= 8) return new LocalLink(network, link);
                }
            }
        } catch (RuntimeException denied) { }
        return null;
    }

    private byte[] launcherFrame() throws InterruptedException {
        // Only sample the actual launcher window. Never label this as a full-screen mirror.
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Bitmap> frame = new AtomicReference<>();
        Object lock = new Object();
        final boolean[] abandoned = {false};
        main.post(() -> {
            if (!isOpen() || !launcherVisible.get() || activity.isFinishing() || activity.isDestroyed()) {
                completed.countDown(); return;
            }
            View decor = activity.getWindow().getDecorView();
            int w = decor.getWidth(), h = decor.getHeight();
            if (w < 2 || h < 2) { completed.countDown(); return; }
            float scale = Math.min(1f, 960f / Math.max(w, h));
            Bitmap bitmap = Bitmap.createBitmap(Math.max(2, Math.round(w * scale)),
                    Math.max(2, Math.round(h * scale)), Bitmap.Config.ARGB_8888);
            try {
                PixelCopy.request(activity.getWindow(), bitmap, result -> {
                    synchronized (lock) {
                        if (result == PixelCopy.SUCCESS && !abandoned[0] && isOpen()
                                && launcherVisible.get()) frame.set(bitmap);
                        else bitmap.recycle();
                        completed.countDown();
                    }
                }, main);
            } catch (RuntimeException e) { bitmap.recycle(); completed.countDown(); }
        });
        Bitmap bitmap;
        try { completed.await(1200, TimeUnit.MILLISECONDS); }
        finally {
            synchronized (lock) {
                abandoned[0] = true;
                bitmap = frame.getAndSet(null);
            }
        }
        if (bitmap == null) return null;
        try { return jpeg(bitmap, 65); } finally { bitmap.recycle(); }
    }

    private byte[] wallpaperThumbnail(int index) {
        if (index < 0 || index >= wallpaperIds.length || !isOpen()) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        options.inScaled = false;
        BitmapFactory.decodeResource(activity.getResources(), wallpaperIds[index], options);
        int sample = 1;
        while (Math.max(options.outWidth, options.outHeight) / sample > 480) sample *= 2;
        options.inJustDecodeBounds = false; options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeResource(activity.getResources(), wallpaperIds[index], options);
        if (bitmap == null) return null;
        try { return jpeg(bitmap, 68); } finally { bitmap.recycle(); }
    }

    private static byte[] jpeg(Bitmap bitmap, int quality) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
        return out.toByteArray();
    }
    public boolean isOpen() { return server != null && server.isOpen(); }
    public String pairingUrl() { return server.pairingUrl(); }
    public String addressUrl() { return server.addressUrl(); }
    public boolean isFullScreen() { return fullScreen; }
    public void startProjection(Intent grant) {
        if (fullScreen && grant != null && isOpen()) ScreenProjectionService.start(activity, Activity.RESULT_OK, grant);
    }
    public void stopProjection() { if (fullScreen) ScreenProjectionService.stop(activity); }
    private synchronized void unregisterNetworkCallback() {
        if (networkCallback == null) return;
        try { networkManager.unregisterNetworkCallback(networkCallback); } catch (RuntimeException ignored) {}
        networkCallback = null;
    }
    @Override public void close() { if (server != null) server.close(); }
}
