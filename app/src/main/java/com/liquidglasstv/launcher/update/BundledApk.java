package com.liquidglasstv.launcher.update;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Достаёт APK из assets в приватный каталог и проверяет SHA-256, зафиксированный в коде.
 * Установка — только через ApkInstaller (PackageInstaller) с подтверждением пользователя.
 */
public final class BundledApk {

    private BundledApk() {
    }

    public interface ProgressListener {
        void onProgress(int percent);
        boolean isCancelled();
    }

    /** Скачивает APK по https, проверяет SHA-256 (fail-closed) и атомарно кладёт в dest. */
    public static boolean downloadVerified(Context ctx, String url, String expectedSha256, File dest) {
        return downloadVerified(ctx, url, expectedSha256, dest, null);
    }

    /** То же, но с прогрессом 0..100 и возможностью отмены. */
    public static synchronized boolean downloadVerified(Context ctx, String url, String expectedSha256,
                                           File dest, ProgressListener listener) {
        if (url == null || !url.startsWith("https://")) return false;
        if (expectedSha256 == null || expectedSha256.trim().length() != 64) return false;
        if (dest.isFile()) {
            try {
                if (ApkIntegrity.matchesSha256(dest, expectedSha256)) return true;
            } catch (IOException ignored) {
            }
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
        }
        if (listener != null && listener.isCancelled()) return false;
        HttpURLConnection conn = null;
        File tmp = new File(dest.getAbsolutePath() + ".part");
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/octet-stream");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return false;
            long len = conn.getContentLengthLong();
            if (len > 60L * 1024L * 1024L) return false;
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(tmp, false)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                long total = 0;
                int lastPercent = -1;
                while ((n = in.read(buf)) > 0) {
                    if (listener != null && listener.isCancelled()) return false;
                    out.write(buf, 0, n);
                    total += n;
                    if (total > 60L * 1024L * 1024L) return false;
                    if (listener != null && len > 0) {
                        int percent = (int) Math.min(100, (100L * total) / len);
                        if (percent >= lastPercent + 2 || percent == 100) {
                            lastPercent = percent;
                            listener.onProgress(percent);
                        }
                    }
                }
                out.getFD().sync();
            }
            if (!ApkIntegrity.matchesSha256(tmp, expectedSha256)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            if (dest.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            }
            if (!tmp.renameTo(dest)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                return false;
            }
            return true;
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static boolean extractVerified(Context ctx, String assetName, String expectedSha256, File dest) {
        if (expectedSha256 == null || expectedSha256.trim().length() != 64) return false;
        try (InputStream in = ctx.getAssets().open(assetName);
             FileOutputStream out = new FileOutputStream(dest, false)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.getFD().sync();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            return false;
        }
        try {
            if (!ApkIntegrity.matchesSha256(dest, expectedSha256)) {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
                return false;
            }
            return true;
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            return false;
        }
    }
}
