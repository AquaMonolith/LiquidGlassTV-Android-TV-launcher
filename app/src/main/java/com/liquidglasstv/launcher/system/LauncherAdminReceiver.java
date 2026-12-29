package com.liquidglasstv.launcher.system;

import android.app.admin.DeviceAdminReceiver;
import android.content.ComponentName;
import android.content.Context;

/**
 * Админ-компонент для режима device owner: скрытие приложений через
 * DevicePolicyManager.setApplicationHidden() без root.
 */
public final class LauncherAdminReceiver extends DeviceAdminReceiver {

    public static ComponentName component(Context ctx) {
        return new ComponentName(ctx.getApplicationContext(), LauncherAdminReceiver.class);
    }
}
