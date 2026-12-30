package com.liquidglasstv.updater;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Explicit non-exported PackageInstaller status receiver. Never launches UI from the background. */
public final class InstallResultReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent){UpdateRun.receive(context,intent);}
}
