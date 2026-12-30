package com.liquidglasstv.updater;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import com.liquidglasstv.updatecore.BridgeContract;
import com.liquidglasstv.updatecore.TrustedPackage;

/** No data URI or file exposure. Only an authenticated launcher UID may authorize one native activity launch. */
public final class UpdateBridgeProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public Bundle call(String method,String arg,Bundle extras){
        Context c=getContext();
        if(c==null || !"prepare".equals(method) || extras==null)
            throw new SecurityException("Unsupported updater request");
        c.enforceCallingPermission(BridgeContract.START_PERMISSION,"Updater signature permission required");
        try{
            if(!BridgeContract.LAUNCHER.equals(getCallingPackage())
                    || c.getPackageManager().getPackageUid(BridgeContract.LAUNCHER,0)!=Binder.getCallingUid()
                    || !TrustedPackage.sameSignedInstalled(c,BridgeContract.LAUNCHER))
                throw new SecurityException("Untrusted launcher");
        }catch(android.content.pm.PackageManager.NameNotFoundException e){throw new SecurityException("Launcher missing");}
        long token=Binder.clearCallingIdentity();
        try{
            Intent request=new Intent().putExtras(extras);
            String ticket=UpdateRun.issueTicket(c,request);
            if(ticket==null)throw new SecurityException("Invalid update metadata or active session");
            Bundle result=new Bundle();result.putString(BridgeContract.TICKET,ticket);return result;
        }finally{Binder.restoreCallingIdentity(token);}
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] args,String sort){return null;}
    @Override public String getType(Uri u){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
