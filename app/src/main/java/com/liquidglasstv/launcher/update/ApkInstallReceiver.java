package com.liquidglasstv.launcher.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;

/**
 * Результат установки из сессии PackageInstaller.
 *
 * Важно: если системе нужно подтверждение пользователя, она присылает
 * STATUS_PENDING_USER_ACTION и кладёт в EXTRA_INTENT интент экрана подтверждения.
 * Без его запуска установка молча висит в ожидании (именно так и было раньше).
 */
public final class ApkInstallReceiver extends BroadcastReceiver {

    private static final String PREFS = "updater";
    private static final String KEY_LAST_STATUS = "last_install_status";

    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirm);
                } catch (Exception e) {
                    android.util.Log.w("LGT_INSTALL", "Could not start install confirmation", e);
                }
            }
        }
        prefs(context).edit().putInt(KEY_LAST_STATUS, status).apply();
    }

    /** PackageInstaller.STATUS_* или -1, если установок ещё не было. */
    public static int lastStatus(Context ctx) {
        return prefs(ctx).getInt(KEY_LAST_STATUS, -1);
    }

    public static void clearStatus(Context ctx) {
        prefs(ctx).edit().remove(KEY_LAST_STATUS).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
