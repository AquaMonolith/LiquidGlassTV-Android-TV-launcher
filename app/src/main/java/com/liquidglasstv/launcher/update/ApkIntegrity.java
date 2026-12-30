package com.liquidglasstv.launcher.update;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * Проверка целостности APK: SHA-256 файла и сертификат подписи.
 * Все методы fail-closed: "не смог проверить" = "проверка не пройдена".
 */
public final class ApkIntegrity {

    private static final String TRUSTED_RELEASE_SIGNER_SHA256 =
            "ef92e2e60bf6fb1191ee82c23789ca4e41790aa3fe059053561386f318e1db21";

    private ApkIntegrity() {
    }

    public static String sha256(File file) throws IOException {
        MessageDigest md = newDigest();
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return hex(md.digest());
    }

    /** Пустой/битый/неверной длины ожидаемый хеш — это отказ, а не пропуск проверки. */
    public static boolean matchesSha256(File file, String expectedHex) throws IOException {
        if (expectedHex == null) return false;
        String expected = expectedHex.trim().toLowerCase(Locale.ROOT);
        if (expected.length() != 64) return false;
        return MessageDigest.isEqual(
                sha256(file).getBytes(StandardCharsets.US_ASCII),
                expected.getBytes(StandardCharsets.US_ASCII));
    }

    public static String signerCertSha256(Context ctx, File apk) {
        PackageManager pm = ctx.getPackageManager();
        String path = apk.getAbsolutePath();
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo info = pm.getPackageArchiveInfo(path, flags);
        String digest = certSha256(info);
        if (digest != null || Build.VERSION.SDK_INT < 28) return digest;

        // Some TV package managers omit signingInfo for archives; retry through legacy signatures.
        return certSha256(pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES));
    }

    public static String installedSignerCertSha256(Context ctx) {
        try {
            int flags = Build.VERSION.SDK_INT >= 28
                    ? PackageManager.GET_SIGNING_CERTIFICATES
                    : PackageManager.GET_SIGNATURES;
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), flags);
            return certSha256(info);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static String certSha256(PackageInfo info) {
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28) {
            SigningInfo si = info.signingInfo;
            if (si == null) return null;
            sigs = si.getApkContentsSigners();
        } else {
            sigs = info.signatures;
        }
        if (sigs == null || sigs.length == 0) return null;
        return hex(newDigest().digest(sigs[0].toByteArray()));
    }

    public static boolean isSignedByTrustedKey(Context ctx, File apk) {
        String candidate = signerCertSha256(ctx, apk);
        if (candidate == null) return false;
        return MessageDigest.isEqual(
                TRUSTED_RELEASE_SIGNER_SHA256.getBytes(StandardCharsets.US_ASCII),
                candidate.getBytes(StandardCharsets.US_ASCII));
    }

    public static boolean isSignedBySameKey(Context ctx, File apk) {
        String installed = installedSignerCertSha256(ctx);
        String candidate = signerCertSha256(ctx, apk);
        if (installed == null || candidate == null) return false;
        return MessageDigest.isEqual(
                installed.getBytes(StandardCharsets.US_ASCII),
                candidate.getBytes(StandardCharsets.US_ASCII));
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hex(byte[] digest) {
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) sb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
        return sb.toString();
    }
}
