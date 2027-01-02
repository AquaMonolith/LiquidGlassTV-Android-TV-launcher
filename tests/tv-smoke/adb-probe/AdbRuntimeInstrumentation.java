package com.liquidglasstv.launcher.web;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.Arrays;
import java.util.concurrent.*;
import javax.crypto.Cipher;
import org.json.JSONArray;
import org.json.JSONObject;

/** Test-only, self-targeting. Never connects to port 5555 or a real ADB daemon. */
public final class AdbRuntimeInstrumentation extends Instrumentation {
    private static final int CONNECT=0x4e584e43,AUTH=0x48545541,OPEN=0x4e45504f,OKAY=0x59414b4f,WRTE=0x45545257,CLOSE=0x45534c43;
    private static final InetAddress LOOPBACK;
    static {try{LOOPBACK=InetAddress.getByAddress(new byte[]{127,0,0,1});}catch(Exception e){throw new AssertionError(e);}}
    private String pair;
    @Override public void onCreate(Bundle args){super.onCreate(args);pair=args.getString("pairing_url");start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            if(pair==null){protocol();unsecured();result.putString("result","ADB_RUNTIME_CRYPTO_PASS");}
            else {webPairing(pair);result.putString("result","ADB_READONLY_PAIRING_PASS");}
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            // Do not print URLs/authentication material from an HTTP exception.
            result.putString("probe_error",failure.getClass().getSimpleName());
            if(failure instanceof AssertionError)result.putString("assertion",failure.getMessage());
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private static void require(boolean valid,String message){if(!valid)throw new AssertionError(message);}
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static class Packet{
        final int c,a,b;final byte[] data;
        Packet(int c,int a,int b,byte[] data){this.c=c;this.a=a;this.b=b;this.data=data;}
    }
    private static int sum(byte[] b){int sum=0;for(byte x:b)sum+=x&255;return sum;}
    private static void send(Socket s,int c,int a,int b,byte[] data)throws Exception{
        ByteBuffer h=ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(c).putInt(a).putInt(b).putInt(data.length).putInt(sum(data)).putInt(c^-1);
        s.getOutputStream().write(h.array());s.getOutputStream().write(data);s.getOutputStream().flush();
    }
    private static Packet receive(Socket socket)throws Exception{
        DataInputStream in=new DataInputStream(socket.getInputStream());byte[] header=new byte[24];in.readFully(header);
        ByteBuffer h=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int c=h.getInt(),a=h.getInt(),b=h.getInt(),n=h.getInt(),sum=h.getInt(),magic=h.getInt();
        require(magic==(c^-1)&&n>=0&&n<=4096,"packet header");
        byte[] data=new byte[n];in.readFully(data);require(sum==sum(data),"packet checksum");return new Packet(c,a,b,data);
    }
    private static BigInteger little(byte[] b){
        for(int i=0;i<b.length/2;i++){byte t=b[i];b[i]=b[b.length-i-1];b[b.length-i-1]=t;}
        return new BigInteger(1,b);
    }
    private static void stream(Socket s,String expected,String output)throws Exception{
        Packet p=receive(s);require(p.c==OPEN,"stream command");
        require(("shell:"+expected+"; printf '\\nLGT_EXIT:%s\\n' $?\0").equals(new String(p.data,StandardCharsets.UTF_8)),"unexpected shell");
        send(s,OKAY,25,p.a,new byte[0]);send(s,WRTE,25,p.a,bytes(output+"\nLGT_EXIT:0\n"));
        require(receive(s).c==OKAY,"stream acknowledgment");send(s,CLOSE,25,p.a,new byte[0]);require(receive(s).c==CLOSE,"stream close");
    }
    private static void protocol()throws Exception{
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,LOOPBACK)){
            require(server.getLocalPort()!=5555,"fixture port");
            Future<?> peer=executor.submit(()->{
                try(Socket s=server.accept()){
                    s.setSoTimeout(10000);require(receive(s).c==CONNECT,"initial connect");
                    byte[] challenge=new byte[20];Arrays.fill(challenge,(byte)7);
                    send(s,AUTH,1,0,challenge);
                    Packet signature=receive(s);require(signature.c==AUTH&&signature.a==2&&signature.data.length==256,"RSA signature");
                    send(s,AUTH,1,0,challenge);
                    Packet key=receive(s);require(key.c==AUTH&&key.a==3,"public key");
                    byte[] publicData=Base64.getDecoder().decode(new String(key.data,StandardCharsets.UTF_8).split(" ")[0]);
                    require(publicData.length==524,"ADB public key structure");ByteBuffer k=ByteBuffer.wrap(publicData).order(ByteOrder.LITTLE_ENDIAN);
                    require(k.getInt()==64,"RSA words");int inverse=k.getInt();byte[] n=new byte[256],rr=new byte[256];k.get(n);k.get(rr);
                    BigInteger modulus=little(n);require((modulus.multiply(BigInteger.valueOf(inverse&0xffffffffL)).negate().longValue()&0xffffffffL)==1L,"modular inverse");
                    require(BigInteger.ONE.shiftLeft(4096).mod(modulus).equals(little(rr)),"Montgomery RR");
                    Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");
                    cipher.init(Cipher.DECRYPT_MODE,KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus,BigInteger.valueOf(k.getInt()))));
                    byte[] signed=cipher.doFinal(signature.data);
                    require(Arrays.equals(challenge,Arrays.copyOfRange(signed,signed.length-20,signed.length)),"Android RSA challenge verification");
                    send(s,CONNECT,0x01000000,4096,bytes("fixture::\0"));
                    stream(s,"id -u","2000");
                    stream(s,"getprop ro.build.fingerprint","fixture/fake");
                    // Client has no actual daemon: all output is mocked, no mutations sent.
                    require(s.getInputStream().read()==-1,"fixture closed");
                }catch(Exception e){throw new RuntimeException(e);}
            });
            try(LegacyAdb adb=LegacyAdb.testConnection(new Socket(LOOPBACK,server.getLocalPort()))){
                require("2000".equals(adb.uid()),"read mocked uid");
                require("fixture/fake".equals(adb.fingerprint()),"read mocked fingerprint");
            }
            peer.get(15,TimeUnit.SECONDS);
        }finally{executor.shutdownNow();}
    }
    private static void unsecured()throws Exception{
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,LOOPBACK)){
            require(server.getLocalPort()!=5555,"fixture port");
            Future<?> peer=executor.submit(()->{
                try(Socket s=server.accept()){
                    s.setSoTimeout(10000);require(receive(s).c==CONNECT,"unsecured initial connect");
                    send(s,CONNECT,0x01000000,4096,bytes("fixture::\0"));require(s.getInputStream().read()==-1,"unsecured peer must not get shell");
                }catch(Exception e){throw new RuntimeException(e);}
            });
            try{LegacyAdb.testConnection(new Socket(LOOPBACK,server.getLocalPort()));throw new AssertionError("unauthenticated peer accepted");}
            catch(IOException expected){}
            peer.get(15,TimeUnit.SECONDS);
        }finally{executor.shutdownNow();}
    }

    private static final class Reply{
        final int code;final String body;
        Reply(int code,String body){this.code=code;this.body=body;}
    }
    private static Reply request(URI origin,String token,String path,String body)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)origin.resolve(path).toURL().openConnection();
        conn.setConnectTimeout(3500);conn.setReadTimeout(5000);conn.setInstanceFollowRedirects(false);
        try{
            if(token!=null)conn.setRequestProperty("Authorization","Bearer "+token);
            if(body!=null){
                conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setRequestProperty("Origin",origin.toString());
                conn.setRequestProperty("Content-Type","application/json");
                try(OutputStream out=conn.getOutputStream()){out.write(bytes(body));}
            }
            int code=conn.getResponseCode();
            InputStream raw=code>=400?conn.getErrorStream():conn.getInputStream();
            if(raw==null)return new Reply(code,"");
            try(InputStream in=raw;ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){require(data.size()+n<1024*1024,"oversize reply");data.write(b,0,n);}
                return new Reply(code,new String(data.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{conn.disconnect();}
    }
    /** URL must have been decoded from the real TV QR. Negative requests cannot mutate anything. */
    private static void webPairing(String pairingUrl)throws Exception{
        URI qr=URI.create(pairingUrl);
        require("http".equals(qr.getScheme())&&qr.getPort()>0&&qr.getFragment()!=null
                &&qr.getFragment().matches("[A-Za-z0-9_-]{32}")&&"/".equals(qr.getPath()),"invalid pairing QR");
        require(InetAddress.getByName(qr.getHost()).isSiteLocalAddress(),"not a local pairing URL");
        URI origin=new URI("http",null,qr.getHost(),qr.getPort(),null,null,null);
        String token=qr.getFragment();
        require(request(origin,null,"/api/adb",null).code==401,"unauthenticated endpoint");
        Reply reply=request(origin,token,"/api/adb",null);
        require(reply.code==200,"paired endpoint");
        JSONObject data=new JSONObject(reply.body);
        require(data.getInt("sdk")==android.os.Build.VERSION.SDK_INT&&!data.getBoolean("supported")
                &&!data.getBoolean("connected")&&!data.getBoolean("busy"),"unknown device must be read-only");
        JSONArray packages=data.getJSONArray("packages");
        for(int i=0;i<packages.length();i++){
            JSONObject p=packages.getJSONObject(i);
            require(!p.getBoolean("canDisable")&&!p.getBoolean("canRestore"),"unknown device exposes mutation");
        }
        // Verify a forged request—even with an actual paired token and fresh nonce—is refused.
        JSONObject connect=new JSONObject().put("action","connect").put("confirm",true).put("nonce",data.getString("nonce"));
        require(request(origin,token,"/api/adb",connect.toString()).code==400,"unsupported connect accepted");
        require(request(origin,token,"/api/adb",connect.put("action","prepare_disable")
                .put("package","com.miui.tv.analytics").toString()).code==400,"unsupported prepare accepted");
        Reply after=request(origin,token,"/api/adb",null);
        JSONObject still=new JSONObject(after.body);
        require(after.code==200&&!still.getBoolean("connected")&&!still.getBoolean("busy")
                &&data.getString("nonce").equals(still.getString("nonce")),"read-only state changed");
        // Close the actual pairing session to invalidate the QR token.
        require(request(origin,token,"/api/stop","{}").code==200,"end session");
    }
}
