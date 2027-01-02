package com.liquidglasstv.smokefixture;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Emits an unprivileged probe from the fixture's UID, not the ADB shell UID. */
public class HomeBroadcastProbe extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            context.sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
                    .setPackage("com.liquidglasstv.launcher").putExtra("reason", "homekey"));
            setResultCode(1);
        } catch (SecurityException platformDenied) {
            setResultCode(2);
        }
    }
}
