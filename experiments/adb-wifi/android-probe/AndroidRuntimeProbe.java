package com.liquidglasstv.experimental;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Build;
import android.os.Bundle;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.conscrypt.Conscrypt;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;

import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;
import java.io.*;
import java.math.BigInteger;
import java.net.Socket;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.*;

/** Test-only. Deliberately refuses non-emulator hardware before touching any socket. */
public final class AndroidRuntimeProbe extends Instrumentation {
    private Bundle args;
    private String systemPhase="system_initialization";
    @Override public void onCreate(Bundle args){super.onCreate(args);this.args=args;start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        String phase="hardware_guard";
        try{
            if(!("ranchu".equals(Build.HARDWARE)||"goldfish".equals(Build.HARDWARE))
                    ||Build.VERSION.SDK_INT!=34)throw new IOException("Disposable API34 emulator required");
            if("system".equals(args.getString("mode"))){
                phase="system_pairing_or_inventory";
                // A deliberately modified LGPL build is only evaluated against disposable mocks.
                if(Arrays.asList(getTargetContext().getAssets().list("")).contains("spake-replacement.txt"))
                    throw new IOException("Modified library fixture is mock-only");
                // Only a disposable emulator's short-lived displayed code/ports, supplied by the
                // test operator. Never distribute this fixture or use it on a physical device.
                String raw=args.getString("code");
                char[] code=raw==null?new char[0]:raw.toCharArray();args.remove("code");
                int count;
                try{count=actual(Integer.parseInt(args.getString("pair_port")),
                        Integer.parseInt(args.getString("connect_port")),code);}
                finally{Arrays.fill(code,'\0');}
                result.putString("result","ADB_WIFI_SYSTEM_READONLY_PASS");result.putInt("package_count",count);
            }else{
                phase="relink_or_mock";
                if("1".equals(args.getString("expect_relinked"))){
                    Object marker=io.github.muntashirakon.crypto.spake2.Spake2Context.class
                            .getMethod("lgtRelinkExercise").invoke(null);
                    if(!"LGT_RELINK_EXERCISE".equals(marker))throw new IOException("Replacement marker missing");
                    result.putString("relinked","SPAKE_REPLACEMENT_EXECUTED");
                }
                System.setProperty("fixture.client",asset("client.p12").getAbsolutePath());
                System.setProperty("fixture.server",asset("server.p12").getAbsolutePath());
                Result tested=JUnitCore.runClasses(LocalWifiAdbTest.class);
                if(!tested.wasSuccessful()){
                    result.putInt("failed",tested.getFailureCount());
                    // Failure method and exception type only; do not dump session internals.
                    result.putString("failure",tested.getFailures().get(0).getDescription().getMethodName()+":"
                            +tested.getFailures().get(0).getException().getClass().getSimpleName());
                    throw new IOException("Runtime mock tests failed");
                }
                result.putString("result","ADB_WIFI_ANDROID_TLS_MOCK_PASS");result.putInt("tests",tested.getRunCount());
            }
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("phase","system_pairing_or_inventory".equals(phase)?systemPhase:phase);
            result.putString("error",failure.getClass().getSimpleName());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private File asset(String name)throws IOException{
        File file=new File(getTargetContext().getCacheDir(),name);
        try(InputStream in=getTargetContext().getAssets().open(name);OutputStream out=new FileOutputStream(file)){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }return file;
    }
    private int actual(int pairingPort,int connectPort,char[] code)throws Exception{
        systemPhase="android_keystore";
        String alias="disposable-adb-probe-"+UUID.randomUUID();
        KeyStore android=KeyStore.getInstance("AndroidKeyStore");android.load(null);
        try{
            KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            Date now=new Date();
            generator.initialize(new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                    .setCertificateSubject(new X500Principal("CN=Disposable LiquidGlassTV ADB Probe"))
                    .setCertificateSerialNumber(BigInteger.ONE).setCertificateNotBefore(now)
                    .setCertificateNotAfter(new Date(now.getTime()+3600000)).build());
            generator.generateKeyPair();
            PrivateKey key=(PrivateKey)android.getKey(alias,null);
            X509Certificate cert=(X509Certificate)android.getCertificate(alias);
            if(key.getEncoded()!=null)throw new IOException("Unexpected exportable Android key");
            // AOSP ADB permits self-signed peer certificates; initial TLS is bound by PAKE and the
            // data connection additionally checks GUID and local identity. This trust policy is
            // isolated to a disposable, loopback-only experiment, never installed globally.
            SSLContext context=SSLContext.getInstance("TLSv1.3",Conscrypt.newProvider());
            context.init(new KeyManager[]{new FixtureKeyManager(alias,key,cert)},
                    new TrustManager[]{new FixtureTrustManager()},new SecureRandom());
            systemPhase="aosp_pairing";
            try(LocalWifiAdb.Paired paired=LocalWifiAdb.pair(pairingPort,code,context,(RSAPublicKey)cert.getPublicKey())){
                systemPhase="aosp_readonly_inventory";
                LocalWifiAdb.Identity identity=new LocalWifiAdb.Identity(Build.MODEL,Build.DEVICE,Build.FINGERPRINT,Build.VERSION.SDK_INT);
                return paired.readInventory(connectPort,identity).all.size();
            }
        }finally{
            // Delete only the fixture's own local private key. Also forget its public authorization
            // in the system debugging UI and turn Wi-Fi debugging off after the emulator test.
            android.deleteEntry(alias);
        }
    }
    private static final class FixtureKeyManager extends X509ExtendedKeyManager {
        final String alias;final PrivateKey key;final X509Certificate cert;
        FixtureKeyManager(String alias,PrivateKey key,X509Certificate cert){this.alias=alias;this.key=key;this.cert=cert;}
        @Override public String[] getClientAliases(String type,Principal[] issuers){return isRsa(type)?new String[]{alias}:null;}
        private boolean isRsa(String type){return type!=null&&type.startsWith("RSA");}
        @Override public String chooseClientAlias(String[] types,Principal[] issuers,Socket socket){
            for(String type:types)if(isRsa(type))return alias;return null;
        }
        @Override public String chooseEngineClientAlias(String[] types,Principal[] issuers,SSLEngine engine){
            return chooseClientAlias(types,issuers,null);
        }
        @Override public String[] getServerAliases(String type,Principal[] issuers){return null;}
        @Override public String chooseServerAlias(String type,Principal[] issuers,Socket socket){return null;}
        @Override public X509Certificate[] getCertificateChain(String requested){return alias.equals(requested)?new X509Certificate[]{cert}:null;}
        @Override public PrivateKey getPrivateKey(String requested){return alias.equals(requested)?key:null;}
    }
    private static final class FixtureTrustManager implements X509TrustManager {
        @Override public void checkClientTrusted(X509Certificate[] chain,String type){}
        @Override public void checkServerTrusted(X509Certificate[] chain,String type){}
        @Override public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
    }

}
