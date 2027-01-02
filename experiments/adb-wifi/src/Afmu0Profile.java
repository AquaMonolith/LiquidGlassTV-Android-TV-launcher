package com.liquidglasstv.experimental;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Exact observed profile, reference evidence only; never authorizes mutation. */
final class Afmu0Profile {
    static final String FINGERPRINT="Xiaomi/twilight/twilight:14/UKG3.250826.001/V816.0.11.0.UZFAABX:user/release-keys";
    private static final Set<String> OPTIONAL=new HashSet<>(Arrays.asList(
            "com.miui.tv.analytics","com.xiaomi.statistic","com.google.android.feedback"));
    // Explicit deny list documents the known dangerous dependency. Unknown packages also denied.
    private static final Set<String> PROTECTED=new HashSet<>(Arrays.asList(
            "android","com.liquidglasstv.launcher","com.liquidglasstv.updater",
            "com.google.android.tungsten.setupwraith","com.google.android.apps.tv.launcherx",
            "com.google.android.katniss","com.google.android.tv.remote.service","com.google.android.apps.mediashell",
            "com.xiaomi.mitv.smartshare","com.xiaomi.wfdsinkhelperservice","com.xiaomi.mi_connect_service",
            "com.google.android.gms","com.android.vending","com.xiaomi.mitv.updateservice",
            "com.mitv.download.service","com.xiaomi.android.tvsetup.partnercustomizer","mitv.service"));
    static boolean exact(LocalWifiAdb.Identity device){
        return device.sdk==34&&"MiTV-AFMU0".equals(device.model)&&"twilight".equals(device.device)
                &&FINGERPRINT.equals(device.fingerprint);
    }
    static boolean optional(String pkg){
        return pkg!=null&&!PROTECTED.contains(pkg)&&OPTIONAL.contains(pkg);
    }
    private Afmu0Profile(){}
}
