package com.liquidglasstv.launcher.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import com.liquidglasstv.updatecore.BridgeContract;
import com.liquidglasstv.updatecore.TrustedPackage;

/** Marker for real package replacement; the companion handles explicit foreground relaunch. */
public final class UpdateCompletionReceiver extends BroadcastReceiver {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("post_update_initialization",Context.MODE_PRIVATE);}
    public static void expect(Context c,String version,long code){
        prefs(c).edit().putString("expected_version",version).putLong("expected_code",code).commit();
    }
    public static boolean pending(Context c){
        PackageInfo installed=TrustedPackage.installed(c,BridgeContract.LAUNCHER);
        long version=TrustedPackage.code(installed);
        if(!TrustedPackage.trusted(installed)||version<=0)return false;
        SharedPreferences p=prefs(c);
        boolean actualReplacement=installed.lastUpdateTime>installed.firstInstallTime;
        if(!actualReplacement){p.edit().putLong("seen_code",version).apply();return false;}
        return version>p.getLong("seen_code",0L);
    }
    public static void initialized(Context c){
        PackageInfo installed=TrustedPackage.installed(c,BridgeContract.LAUNCHER);
        if(TrustedPackage.trusted(installed)){
            prefs(c).edit().putLong("seen_code",TrustedPackage.code(installed)).remove("expected_code")
                    .remove("expected_version").apply();
        }
    }
    @Override public void onReceive(Context c,Intent intent){
        if(!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))return;
        PackageInfo installed=TrustedPackage.installed(c,BridgeContract.LAUNCHER);
        if(!TrustedPackage.trusted(installed))return;
        SharedPreferences p=prefs(c);
        // API29+ blocks most background Activity starts. Companion launches from its own foreground;
        // the launcher marker is observed on the next actual launch even if Android resumes Home itself.
        if(Build.VERSION.SDK_INT<29&&TrustedPackage.exactTrusted(installed,BridgeContract.LAUNCHER,
                p.getLong("expected_code",-1),p.getString("expected_version",""))){
            try{c.startActivity(new Intent(Intent.ACTION_MAIN).setClassName(BridgeContract.LAUNCHER,
                    BridgeContract.LAUNCHER+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));}
            catch(RuntimeException ignored){}
        }
    }
}
