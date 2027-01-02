package com.liquidglasstv.castdiagnostic;
import android.app.Activity;
import android.os.Bundle;
import com.liquidglasstv.launcher.liquidcast.miracast.OfflineMiracastDiagnostic;

public final class DiagnosticActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        OfflineMiracastDiagnostic.open(this);
    }
}
