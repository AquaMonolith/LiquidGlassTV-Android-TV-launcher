package com.liquidglasstv.updatecore;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;

public final class TrustedPackage {
    private TrustedPackage() {}
    public static PackageInfo installed(Context context, String name) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo info = pm.getPackageInfo(name, flags());
            if (signer(info) == null && Build.VERSION.SDK_INT >= 28) info=pm.getPackageInfo(name,PackageManager.GET_SIGNATURES);
            return info;
        } catch (PackageManager.NameNotFoundException | RuntimeException error) { return null; }
    }
    public static PackageInfo archive(Context context, File apk) {
        PackageManager pm=context.getPackageManager();
        PackageInfo info=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags());
        if (signer(info) == null && Build.VERSION.SDK_INT >= 28)
            info=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNATURES);
        return info;
    }
    private static int flags() {
        return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }
    @SuppressWarnings("deprecation") private static Signature signer(PackageInfo info) {
        if (info == null) return null;
        Signature[] sigs=(Build.VERSION.SDK_INT >= 28 && info.signingInfo != null)
                ? info.signingInfo.getApkContentsSigners() : info.signatures;
        return sigs == null || sigs.length != 1 ? null : sigs[0];
    }
    public static boolean trusted(PackageInfo info) {
        Signature signature=signer(info);
        return signature != null && equalHex(BridgeContract.SIGNER_SHA256,hex(digest().digest(signature.toByteArray())));
    }
    public static boolean sameSignedInstalled(Context ctx, String expectedPackage) {
        return trusted(installed(ctx,ctx.getPackageName())) && trusted(installed(ctx,expectedPackage))
                && ctx.getPackageManager().checkSignatures(ctx.getPackageName(),expectedPackage) == PackageManager.SIGNATURE_MATCH;
    }
    @SuppressWarnings("deprecation") public static long code(PackageInfo info) {
        if (info==null) return -1L;
        return Build.VERSION.SDK_INT>=28 ? info.getLongVersionCode() : info.versionCode;
    }
    public static boolean exactTrusted(PackageInfo info, String name, long code, String version) {
        return info != null && name.equals(info.packageName) && trusted(info)
                && BridgeContract.exactVersion(code,version,code(info),info.versionName);
    }
    public static boolean matchesSha(File file, String expected) throws IOException {
        if (!BridgeContract.validDigest(expected)) return false;
        MessageDigest md=digest();
        try (FileInputStream in=new FileInputStream(file)) {
            byte[] buf=new byte[65536]; int n;
            while((n=in.read(buf))>0) md.update(buf,0,n);
        }
        return equalHex(expected,hex(md.digest()));
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static boolean equalHex(String a, String b) {
        return MessageDigest.isEqual(a.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII),
                b.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }
    private static String hex(byte[] bytes) {
        char[] result=new char[bytes.length*2];
        String h="0123456789abcdef";
        for(int i=0;i<bytes.length;i++){int v=bytes[i]&255; result[i*2]=h.charAt(v>>>4);result[i*2+1]=h.charAt(v&15);}
        return new String(result);
    }
}
