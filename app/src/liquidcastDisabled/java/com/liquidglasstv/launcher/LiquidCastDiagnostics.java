package com.liquidglasstv.launcher;

import android.app.Activity;

/** Normal and release variants cannot reference or package experimental diagnostics. */
final class LiquidCastDiagnostics {
    private LiquidCastDiagnostics() {}
    static Runnable miracastOffline(Activity ignored) { return null; }
}
