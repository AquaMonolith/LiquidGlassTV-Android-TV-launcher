package com.liquidglasstv.launcher;

import android.app.Activity;
import com.liquidglasstv.launcher.liquidcast.miracast.OfflineMiracastDiagnostic;

/** Only compiled into explicitly opted-in debug builds. Never a ready receiver adapter. */
final class LiquidCastDiagnostics {
    private LiquidCastDiagnostics() {}
    static Runnable miracastOffline(Activity activity) {
        return BuildConfig.LIQUID_CAST_PREVIEW ? () -> OfflineMiracastDiagnostic.open(activity) : null;
    }
}
