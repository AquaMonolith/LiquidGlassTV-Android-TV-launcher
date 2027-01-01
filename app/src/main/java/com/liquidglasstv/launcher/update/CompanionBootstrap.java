package com.liquidglasstv.launcher.update;

import android.content.Context;
import com.liquidglasstv.updatecore.BridgeContract;
import com.liquidglasstv.updatecore.TrustedPackage;
import com.liquidglasstv.updatecore.VerifiedPayload;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

public final class CompanionBootstrap {
    private CompanionBootstrap(){}
    /** Explicit user invocation only; fixed tag and asset, digest and actual signer/package/version verified. */
    public static boolean install(Context c,VerifiedPayload.Listener listener) throws Exception {
        if (!canInstall(c)) return false;
        HttpsURLConnection conn=(HttpsURLConnection)new URL("https://api.github.com/repos/"+BridgeContract.REPOSITORY
                +"/releases/tags/"+BridgeContract.HELPER_TAG).openConnection();
        String sha=null;long size=-1L;
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(10000);conn.setReadTimeout(20000);
            conn.setRequestProperty("Accept","application/vnd.github+json");conn.setRequestProperty("User-Agent","LiquidGlassTV");
            if(conn.getResponseCode()!=200)return false;
            StringBuilder body=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(conn.getInputStream(),java.nio.charset.StandardCharsets.UTF_8))){
                String line;while((line=reader.readLine())!=null){if(body.length()+line.length()>1024*1024)return false;body.append(line);}
            }
            JSONObject rel=new JSONObject(body.toString());
            if(!BridgeContract.HELPER_TAG.equals(rel.optString("tag_name",""))||rel.optBoolean("draft",true))return false;
            JSONArray assets=rel.getJSONArray("assets");
            for(int i=0;i<assets.length();i++){
                JSONObject asset=assets.optJSONObject(i);
                if(asset==null||!BridgeContract.HELPER_ASSET.equals(asset.optString("name","")))continue;
                if(!BridgeContract.helperUrl().equals(asset.optString("browser_download_url","")))return false;
                String digest=asset.optString("digest","");
                if(!digest.startsWith("sha256:"))return false;
                sha=digest.substring(7);size=asset.optLong("size",-1L);break;
            }
        }finally{conn.disconnect();}
        if(!BridgeContract.validDigest(sha)||listener.cancelled()||!TrustedPackage.trusted(TrustedPackage.installed(c,BridgeContract.LAUNCHER)))return false;
        File apk=new File(c.getCacheDir(),"companion-release.apk");
        try{
            if(!VerifiedPayload.download(BridgeContract.helperUrl(),sha,size,apk,listener))return false;
            if(listener.cancelled()||!TrustedPackage.exactTrusted(TrustedPackage.archive(c,apk),BridgeContract.HELPER,
                    BridgeContract.HELPER_CODE,BridgeContract.HELPER_VERSION)||!TrustedPackage.matchesSha(apk,sha))return false;
            return !listener.cancelled() && canInstall(c) && ApkInstaller.install(c,apk);
        }finally{apk.delete();}
    }
    // Never attempt replacement of an unknown/newer helper, even if a stale
    // confirmation dialog survived while another update was installed.
    private static boolean canInstall(Context c) {
        android.content.pm.PackageInfo installed=TrustedPackage.installed(c,BridgeContract.HELPER);
        return installed == null || (BridgeContract.HELPER.equals(installed.packageName)
                && BridgeContract.outdatedHelperVersion(TrustedPackage.code(installed),installed.versionName)
                && TrustedPackage.trusted(installed) && TrustedPackage.sameSignedInstalled(c,BridgeContract.HELPER));
    }
}
