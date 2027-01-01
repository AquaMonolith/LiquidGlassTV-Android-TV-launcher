package com.liquidglasstv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.widget.Toast;

import com.liquidglasstv.launcher.ui.GlassToast;
import com.liquidglasstv.launcher.ui.LauncherDialogs;
import com.liquidglasstv.launcher.update.CompanionBridge;
import com.liquidglasstv.launcher.update.UpdateCompletionReceiver;
import com.liquidglasstv.launcher.update.Updater;

import java.util.concurrent.atomic.AtomicBoolean;

/** Installs the verified release selected by the user, including companion handoff and cancellation. */
final class UpdateInstallController {
    interface Host {
        void onDialogOpened(AlertDialog dialog);
        void onDialogClosed(AlertDialog dialog);
        void onAlreadyLatest();
        void onFinished();
    }

    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private final Activity activity;
    private final Handler handler;
    private final LauncherDialogs launcherDialogs;
    private final String repository;
    private final String appVersion;
    private final int appVersionCode;
    private final Host host;

    UpdateInstallController(Activity activity, Handler handler, LauncherDialogs launcherDialogs,
                            String repository, String appVersion, int appVersionCode, Host host) {
        this.activity = activity;
        this.handler = handler;
        this.launcherDialogs = launcherDialogs;
        this.repository = repository;
        this.appVersion = appVersion;
        this.appVersionCode = appVersionCode;
        this.host = host;
    }

    static boolean isRunning() {
        return RUNNING.get();
    }

    void install(String version, int versionCode, String url, String sha256, long sizeBytes) {
        if (!RUNNING.compareAndSet(false, true)) return;
        UpdateCompletionReceiver.expect(activity,version,versionCode);
        CompanionBridge.Result handoff=CompanionBridge.launch(activity,version,versionCode,url,sha256,sizeBytes,appVersionCode);
        if (handoff != CompanionBridge.Result.UNAVAILABLE) {
            RUNNING.set(false);
            if(handoff==CompanionBridge.Result.FAILED)
                GlassToast.makeText(activity,R.string.companion_handoff_failed,Toast.LENGTH_LONG).show();
            // The trusted companion may already own an installer session; never race it with a fallback.
            return;
        }
        final com.liquidglasstv.launcher.ui.GlassProgress box = new com.liquidglasstv.launcher.ui.GlassProgress(
                activity, R.string.update_download_title, R.drawable.ic_cc_updates);
        final AlertDialog progress = launcherDialogs.builder(activity).setView(box).setCancelable(true).create();
        if (progress.getWindow() != null) progress.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        final Updater updater = new Updater(activity, repository);
        final java.util.concurrent.atomic.AtomicBoolean updateFinished = new java.util.concurrent.atomic.AtomicBoolean(false);
        progress.setOnCancelListener(d -> updater.cancel());
        progress.setOnDismissListener(d -> { if (!updateFinished.get()) updater.cancel(); });
        host.onDialogOpened(progress);
        progress.show();

        new Thread(() -> {
            Updater.Outcome outcome;
            try {
                outcome = updater.updateConfirmed(version,versionCode,url,sha256,sizeBytes,percent ->
                        handler.post(() -> { if (progress.isShowing()) box.setPercent(percent); }));
            } catch (RuntimeException error) {
                outcome = Updater.Outcome.FAILED_INSTALL;
            }
            final Updater.Outcome result = outcome;
            updateFinished.set(true);
            RUNNING.set(false);
            handler.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                try { progress.dismiss(); } catch (Exception ignored) {}
                host.onDialogClosed(progress);
                if (result == Updater.Outcome.INSTALL_STARTED) {
                    // Android only opened its installer; the user may still cancel. Keep the badge
                    // until the package's new version actually starts.
                    GlassToast.makeText(activity, R.string.lgt_151, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.UP_TO_DATE) {
                    host.onAlreadyLatest();
                    GlassToast.makeText(activity, activity.getString(R.string.update_up_to_date, appVersion), Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.FAILED_NO_DIGEST) {
                    GlassToast.makeText(activity, R.string.lgt_143, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.FAILED_HASH) {
                    GlassToast.makeText(activity, R.string.update_hash_failed, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.FAILED_SIGNATURE) {
                    GlassToast.makeText(activity, R.string.lgt_152, Toast.LENGTH_LONG).show();
                } else if (result == Updater.Outcome.CANCELLED) {
                    GlassToast.makeText(activity, R.string.update_cancelled, Toast.LENGTH_SHORT).show();
                } else {
                    GlassToast.makeText(activity, R.string.update_failed, Toast.LENGTH_LONG).show();
                }
                host.onFinished();
            });
        },"software-update-download").start();
    }


}
