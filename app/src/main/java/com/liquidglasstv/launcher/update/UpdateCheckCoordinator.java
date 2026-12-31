package com.liquidglasstv.launcher.update;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Owns persisted release state and the asynchronous release metadata check. */
public final class UpdateCheckCoordinator {
    private static final String KEY_UPDATE_AVAILABLE = "update_available";
    private static final String KEY_UPDATE_VERSION = "update_version";
    private static final String KEY_UPDATE_CODE = "update_code";
    private static final String KEY_UPDATE_CHANGELOG = "update_changelog";
    private static final String KEY_UPDATE_APK_URL = "update_apk_url";
    private static final String KEY_UPDATE_SHA256 = "update_sha256";
    private static final String KEY_UPDATE_SIZE = "update_size";
    private static final String KEY_UPDATE_LAST_CHECK = "update_last_check";
    private static final String KEY_UPDATE_LAST_ATTEMPT = "update_last_attempt";
    private static final String KEY_UPDATE_CHECK_RESULT = "update_check_result";

    private static final AtomicBoolean CHECK_RUNNING = new AtomicBoolean();

    private final Context appContext;
    private final SharedPreferences prefs;
    private final String appVersion;
    private final int appVersionCode;
    private final String repository;
    private final Handler handler;

    public UpdateCheckCoordinator(Context context, SharedPreferences prefs,
                                  String appVersion, int appVersionCode,
                                  String repository, Handler handler) {
        this.appContext = context.getApplicationContext();
        this.prefs = prefs;
        this.appVersion = appVersion;
        this.appVersionCode = appVersionCode;
        this.repository = repository;
        this.handler = handler;
    }

    public boolean isChecking() {
        return CHECK_RUNNING.get();
    }

    public boolean confirmedUpdateAvailable() {
        return prefs.getBoolean(KEY_UPDATE_AVAILABLE, false)
                && UpdateCheckPolicy.isNewer(prefs.getString(KEY_UPDATE_VERSION, ""),
                    prefs.getInt(KEY_UPDATE_CODE, -1), appVersion, appVersionCode)
                && UpdateCheckPolicy.validDownload(prefs.getString(KEY_UPDATE_APK_URL, ""),
                    prefs.getString(KEY_UPDATE_SHA256, ""));
    }

    public SharedPreferences.Editor removeConfirmedUpdate(SharedPreferences.Editor edit) {
        return edit.putBoolean(KEY_UPDATE_AVAILABLE, false).remove(KEY_UPDATE_VERSION)
                .remove(KEY_UPDATE_CODE).remove(KEY_UPDATE_CHANGELOG)
                .remove(KEY_UPDATE_APK_URL).remove(KEY_UPDATE_SHA256).remove(KEY_UPDATE_SIZE);
    }

    public UpdateCheckPolicy.Status currentStatus(boolean downloadRunning) {
        if (downloadRunning) return UpdateCheckPolicy.Status.DOWNLOADING;
        if (isChecking()) return UpdateCheckPolicy.Status.CHECKING;
        String result = prefs.getString(KEY_UPDATE_CHECK_RESULT, "");
        if (UpdateCheckPolicy.Status.ERROR.name().equals(result)) return UpdateCheckPolicy.Status.ERROR;
        if (confirmedUpdateAvailable()) return UpdateCheckPolicy.Status.AVAILABLE;
        if (UpdateCheckPolicy.Status.LATEST.name().equals(result)) return UpdateCheckPolicy.Status.LATEST;
        return UpdateCheckPolicy.Status.UNKNOWN;
    }

    public void check(BooleanSupplier downloadRunning, Runnable onStarted, Runnable onFinished) {
        if (downloadRunning.getAsBoolean() || !CHECK_RUNNING.compareAndSet(false, true)) {
            handler.postDelayed(onFinished, 1000L);
            return;
        }

        prefs.edit().putLong(KEY_UPDATE_LAST_ATTEMPT, System.currentTimeMillis()).apply();
        handler.post(onStarted);
        final SharedPreferences updatePrefs = prefs;
        new Thread(() -> {
            try {
                Updater.ReleaseInfo release =
                        new Updater(appContext, repository).checkLatestRelease();
                UpdateCheckPolicy.Status status = UpdateCheckPolicy.classify(release.versionName,
                        release.versionCode, appVersion, appVersionCode,
                        release.apkUrl, release.sha256);
                SharedPreferences.Editor edit = updatePrefs.edit()
                        .putString(KEY_UPDATE_CHECK_RESULT, status.name())
                        .putBoolean(KEY_UPDATE_AVAILABLE, UpdateCheckPolicy.badgeAfter(status,
                                updatePrefs.getBoolean(KEY_UPDATE_AVAILABLE, false)));
                if (status == UpdateCheckPolicy.Status.AVAILABLE) {
                    edit.putBoolean(KEY_UPDATE_AVAILABLE, true)
                            .putString(KEY_UPDATE_VERSION, release.versionName)
                            .putInt(KEY_UPDATE_CODE, release.versionCode)
                            .putString(KEY_UPDATE_APK_URL, release.apkUrl)
                            .putString(KEY_UPDATE_SHA256, release.sha256)
                            .putLong(KEY_UPDATE_SIZE, release.sizeBytes)
                            .putLong(KEY_UPDATE_LAST_CHECK, System.currentTimeMillis());
                } else if (status == UpdateCheckPolicy.Status.LATEST) {
                    removeConfirmedUpdate(edit)
                            .putLong(KEY_UPDATE_LAST_CHECK, System.currentTimeMillis());
                }
                // Failed or unusable metadata must not erase a previously verified release.
                edit.apply();
            } catch (Exception networkOrInvalidResponse) {
                updatePrefs.edit()
                        .putString(KEY_UPDATE_CHECK_RESULT, UpdateCheckPolicy.Status.ERROR.name())
                        .apply();
            } finally {
                CHECK_RUNNING.set(false);
            }
            handler.post(onFinished);
        }, "software-update-check").start();
    }
}
