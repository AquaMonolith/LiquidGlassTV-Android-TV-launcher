package com.liquidglasstv.launcher.update;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Установка APK без root через сессию PackageInstaller.
 * Система сама показывает подтверждение (нужны REQUEST_INSTALL_PACKAGES и разрешение
 * на установку из неизвестных источников). Результат приходит в ApkInstallReceiver.
 */
public final class ApkInstaller {

    public static final String ACTION_INSTALL_STATUS = "com.liquidglasstv.launcher.action.INSTALL_STATUS";

    private ApkInstaller() {
    }

    /** true = сессия создана и передана системе (пользователь ещё должен подтвердить). */
    public static boolean install(Context ctx, File apk) {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setSize(apk.length());
        int sessionId = -1;
        try {
            sessionId = pi.createSession(params);
            try (PackageInstaller.Session session = pi.openSession(sessionId)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    session.fsync(out);
                }
                // commit() must run after the write stream is closed, otherwise the framework
                // throws SecurityException("Files still open") and abandons the session.
                session.commit(statusIntent(ctx, sessionId).getIntentSender());
            }
            return true;
        } catch (Exception e) {
            android.util.Log.w("LGT_INSTALL", "PackageInstaller session failed", e);
            if (sessionId != -1) pi.abandonSession(sessionId);
            return false;
        }
    }

    private static PendingIntent statusIntent(Context ctx, int sessionId) {
        Intent intent = new Intent(ctx, ApkInstallReceiver.class).setAction(ACTION_INSTALL_STATUS);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, sessionId, intent, flags);
    }
}
