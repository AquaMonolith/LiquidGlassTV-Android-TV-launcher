package com.liquidglasstv.launcher.update;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import com.liquidglasstv.updatecore.BridgeContract;
import com.liquidglasstv.updatecore.TrustedPackage;

public final class CompanionBridge {
    private CompanionBridge(){}
    public enum Result { STARTED, UNAVAILABLE, FAILED }
    public static boolean installedTrusted(Activity activity){
        PackageInfo helper=TrustedPackage.installed(activity,BridgeContract.HELPER);
        return TrustedPackage.exactTrusted(helper,BridgeContract.HELPER,BridgeContract.HELPER_CODE,BridgeContract.HELPER_VERSION)
                && TrustedPackage.sameSignedInstalled(activity,BridgeContract.HELPER);
    }
    public static boolean available(Activity activity){
        return installedTrusted(activity)
                && activity.checkSelfPermission(BridgeContract.START_PERMISSION)==PackageManager.PERMISSION_GRANTED;
    }
    public static Result launch(Activity activity,String version,int code,String url,String sha,long size,long installedCode){
        if(!available(activity))return Result.UNAVAILABLE;
        if(activity.isFinishing()||activity.isDestroyed()
                ||!BridgeContract.validRequest(version,code,url,sha,size,installedCode))return Result.FAILED;
        Bundle request=new Bundle();
        request.putString(BridgeContract.VERSION,version);request.putLong(BridgeContract.CODE,code);
        request.putString(BridgeContract.URL,url);request.putString(BridgeContract.SHA,sha);
        request.putLong(BridgeContract.SIZE,size);
        try{
            Bundle result=activity.getContentResolver().call(Uri.parse("content://"+BridgeContract.AUTHORITY),
                    "prepare",null,request);
            String ticket=result==null?null:result.getString(BridgeContract.TICKET);
            if(ticket==null||ticket.isEmpty())return Result.FAILED;
            Intent open=new Intent(BridgeContract.ACTION_UPDATE).setClassName(BridgeContract.HELPER,BridgeContract.HELPER_ACTIVITY)
                    .putExtra(BridgeContract.TICKET,ticket).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            activity.startActivity(open);
            return Result.STARTED;
        }catch(RuntimeException failure){return Result.FAILED;}
    }
}
