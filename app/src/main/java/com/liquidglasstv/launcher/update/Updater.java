package com.liquidglasstv.launcher.update;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Самообновление оболочки (ревью, P0-3).
 *
 * Строгий порядок проверок, каждая может только отклонить обновление:
 *   1) сеть: /releases/latest -> tag, apkUrl (https), sha256 из digest;
 *   2) нет sha256 -> отказ (fail-closed);
 *   3) скачивание в приватный getCacheDir();
 *   4) sha256 файла == ожидаемому;
 *   5) сертификат подписи APK == сертификату установленного приложения;
 *   6) packageName из APK == нашему;
 *   7) versionCode из APK > установленного;
 *   8) установка через PackageInstaller, без root.
 */
public final class Updater {

    public enum Outcome {
        INSTALL_STARTED,
        UP_TO_DATE,
        FAILED_NETWORK,
        FAILED_NO_APK,
        FAILED_NO_DIGEST,
        FAILED_HASH,
        FAILED_SIGNATURE,
        FAILED_NOT_NEWER,
        FAILED_DOWNLOAD,
        FAILED_INSTALL,
        CANCELLED
    }

    public interface Progress {
        /** Вызывается из фонового потока; маршалить в main — забота вызывающего. */
        void onPercent(int percent);
    }

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 20_000;
    private static final long MAX_APK_BYTES = 200L * 1024L * 1024L;

    private final Context app;
    private final String repo;
    private volatile boolean cancelled = false;

    /** @param repo "owner/name" на GitHub */
    public Updater(Context ctx, String repo) {
        this.app = ctx.getApplicationContext();
        this.repo = repo;
    }

    /** Отменяет текущую загрузку (U-3). */
    public void cancel() {
        cancelled = true;
    }

    /** Блокирующая операция: вызывать только из фонового потока. */
    public Outcome update(Progress progress) {
        cancelled = false;
        Release release;
        try {
            release = fetchLatestRelease();
        } catch (IOException | JSONException e) {
            return Outcome.FAILED_NETWORK;
        }
        if (release == null) return Outcome.FAILED_NETWORK;
        if (release.apkUrl == null) return Outcome.FAILED_NO_APK;
        if (release.sha256 == null || release.sha256.trim().length() != 64) return Outcome.FAILED_NO_DIGEST;
        boolean newer = release.versionCode > 0
                ? release.versionCode > installedVersionCode()
                : (release.version.isValid() && release.version.isNewerThan(installedVersion()));
        if (!newer) {
            return Outcome.UP_TO_DATE;
        }
        if (cancelled) return Outcome.CANCELLED;

        File apk = new File(updatesDir(), "update.apk");
        //noinspection ResultOfMethodCallIgnored
        apk.delete();
        try {
            if (!download(release.apkUrl, apk, progress)) {
                //noinspection ResultOfMethodCallIgnored
                apk.delete();
                return cancelled ? Outcome.CANCELLED : Outcome.FAILED_DOWNLOAD;
            }
            if (cancelled) return reject(apk, Outcome.CANCELLED);
            if (!ApkIntegrity.matchesSha256(apk, release.sha256)) return reject(apk, Outcome.FAILED_HASH);
            if (!ApkIntegrity.isSignedBySameKey(app, apk)) return reject(apk, Outcome.FAILED_SIGNATURE);
            PackageInfo archive = app.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            if (archive == null || !app.getPackageName().equals(archive.packageName)) {
                return reject(apk, Outcome.FAILED_SIGNATURE);
            }
            if (versionCode(archive) <= installedVersionCode()) {
                return reject(apk, Outcome.FAILED_NOT_NEWER);
            }
        } catch (IOException e) {
            return reject(apk, Outcome.FAILED_HASH);
        }

        return ApkInstaller.install(app, apk) ? Outcome.INSTALL_STARTED : Outcome.FAILED_INSTALL;
    }

    // ------------------------------------------------------------------ network

    private Release fetchLatestRelease() throws IOException, JSONException {
        HttpURLConnection conn = (HttpURLConnection) new URL(
                "https://api.github.com/repos/" + repo + "/releases/latest").openConnection();
        try {
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "LiquidGlassTV");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + conn.getResponseCode());
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            JSONObject json = new JSONObject(sb.toString());
            String tag = json.optString("tag_name", "");
            String apkUrl = null;
            String sha256 = null;
            JSONArray assets = json.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    if (!a.optString("name", "").toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
                    apkUrl = a.optString("browser_download_url", null);
                    String digest = a.optString("digest", "");
                    if (digest.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
                        sha256 = digest.substring(7);
                    }
                    break;
                }
            }
            int code = parseVersionCode(json.optString("body", ""));
            return new Release(Version.parse(tag), apkUrl, sha256, code);
        } finally {
            conn.disconnect();
        }
    }

    private boolean download(String url, File dest, Progress progress) throws IOException {
        if (!url.startsWith("https://")) return false;
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/octet-stream");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return false;
            long len = conn.getContentLengthLong();
            if (len > MAX_APK_BYTES) return false;

            File dir = dest.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return false;

            long total = 0;
            int lastPct = -1;
            byte[] buf = new byte[64 * 1024];
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(dest)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (cancelled) return false;
                    out.write(buf, 0, n);
                    total += n;
                    if (total > MAX_APK_BYTES) return false;
                    if (progress != null && len > 0) {
                        int pct = (int) Math.min(100, total * 100 / len);
                        if (pct != lastPct) {
                            lastPct = pct;
                            progress.onPercent(pct);
                        }
                    }
                }
                out.getFD().sync();
            }
            return len <= 0 || total == len;
        } finally {
            conn.disconnect();
        }
    }

    // ------------------------------------------------------------------ helpers

    private Version installedVersion() {
        try {
            PackageInfo pi = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            return Version.parse(pi.versionName);
        } catch (PackageManager.NameNotFoundException e) {
            return Version.parse("0");
        }
    }

    private long installedVersionCode() {
        try {
            return versionCode(app.getPackageManager().getPackageInfo(app.getPackageName(), 0));
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo pi) {
        return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
    }

    private File updatesDir() {
        File dir = new File(app.getCacheDir(), "updates");
        //noinspection ResultOfMethodCallIgnored
        if (!dir.isDirectory()) dir.mkdirs();
        return dir;
    }

    private static Outcome reject(File apk, Outcome outcome) {
        //noinspection ResultOfMethodCallIgnored
        apk.delete();
        return outcome;
    }

    /** Читает versionCode из тела релиза, чтобы сравнение не зависело от смены линии версий. */
    public static int parseVersionCode(String releaseBody) {
        if (releaseBody == null) return -1;
        Matcher m = Pattern.compile("(?m)^\\s*versionCode\\s*[:=]\\s*(\\d+)\\s*$").matcher(releaseBody);
        if (!m.find()) return -1;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static final class Release {
        final Version version;
        final String apkUrl;
        final String sha256;
        final int versionCode;

        Release(Version version, String apkUrl, String sha256, int versionCode) {
            this.version = version;
            this.apkUrl = apkUrl;
            this.sha256 = sha256;
            this.versionCode = versionCode;
        }
    }
}
