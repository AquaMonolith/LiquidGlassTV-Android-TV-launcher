package com.liquidglasstv.launcher.web;

import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;

/** Minimal authenticated ADB client. The only production destination is this TV's loopback. */
final class LegacyAdb implements Closeable {
    private static final int CNXN=0x4e584e43, AUTH=0x48545541, OPEN=0x4e45504f,
            OKAY=0x59414b4f, WRTE=0x45545257, CLSE=0x45534c43;
    private static final int MAX_PACKET=4096, MAX_OUTPUT=65536;
    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private int nextId=1;
    private LegacyAdb(Socket socket) throws IOException {
        this.socket=socket;
        in=socket.getInputStream(); out=socket.getOutputStream();
    }
    static LegacyAdb connect(Socket socket,Identity identity) throws Exception {
        try {
            socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127,0,0,1}),5555),1500);
            LegacyAdb adb=new LegacyAdb(socket);
            adb.authenticate(identity);
            return adb;
        } catch(Exception failure) { socket.close(); throw failure; }
    }
    // Test seam: use only an already-connected disposable fixture socket.
    static LegacyAdb testConnection(Socket socket) throws Exception {
        LegacyAdb adb=new LegacyAdb(socket);
        try { adb.authenticate(Identity.create()); return adb; }
        catch(Exception failure) { adb.close(); throw failure; }
    }
    static final class Identity {
        final KeyPair key;
        final String fingerprint;
        private Identity(KeyPair key,String fingerprint){this.key=key;this.fingerprint=fingerprint;}
        static Identity create()throws Exception{
            KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair key=generator.generateKeyPair();
            // The Android 9 authorization dialog displays MD5 of the encoded ADB public-key
            // structure. Used only for human comparison with that dialog, not cryptographic trust.
            byte[] digest=MessageDigest.getInstance("MD5").digest(publicKeyBytes((RSAPublicKey)key.getPublic()));
            StringBuilder fp=new StringBuilder();for(byte b:digest){
                if(fp.length()!=0)fp.append(':');
                fp.append(String.format(java.util.Locale.ROOT,"%02X",b&255));
            }
            return new Identity(key,fp.toString());
        }
    }
    private void authenticate(Identity identity) throws Exception {
        KeyPair key=identity.key;
        socket.setSoTimeout(2500);
        send(CNXN,0x01000000,MAX_PACKET,bytes("host::\0"));
        Packet packet=receive();
        // Reject unprotected debug daemons and modern TLS pairing instead of downgrading.
        if(packet.command!=AUTH || packet.first!=1 || packet.data.length!=20)
            throw new IOException("Authenticated legacy ADB required");
        send(AUTH,2,0,signature(key,packet.data));
        packet=receive();
        if(packet.command==AUTH && packet.first==1 && packet.data.length==20) {
            send(AUTH,3,0,publicKey((RSAPublicKey)key.getPublic()));
            socket.setSoTimeout(40000);
            packet=receive();
        }
        if(packet.command!=CNXN || packet.first<0x01000000 || packet.second<MAX_PACKET)
            throw new IOException("ADB authorization refused or incompatible");
        socket.setSoTimeout(2500);
    }
    private static byte[] signature(KeyPair key, byte[] challenge) throws Exception {
        byte[] prefix={0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14};
        byte[] digest=Arrays.copyOf(prefix,prefix.length+challenge.length);
        System.arraycopy(challenge,0,digest,prefix.length,challenge.length);
        Cipher rsa=Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsa.init(Cipher.ENCRYPT_MODE,key.getPrivate());
        return rsa.doFinal(digest);
    }
    private static byte[] publicKey(RSAPublicKey key) {
        return bytes(Base64.getEncoder().encodeToString(publicKeyBytes(key))+" LiquidGlassTV-session\0");
    }
    private static byte[] publicKeyBytes(RSAPublicKey key) {
        BigInteger modulus=key.getModulus(), two32=BigInteger.ONE.shiftLeft(32);
        ByteBuffer b=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64).putInt(two32.subtract(modulus.modInverse(two32)).intValue());
        little(b,modulus); little(b,BigInteger.ONE.shiftLeft(4096).mod(modulus));
        b.putInt(key.getPublicExponent().intValue());
        return b.array();
    }
    private static void little(ByteBuffer b,BigInteger n) {
        for(int i=0;i<256;i++) {b.put(n.byteValue());n=n.shiftRight(8);}
    }

    /** Fixed read-only commands; no request-controlled shell text. */
    String fingerprint() throws IOException { return shell("getprop ro.build.fingerprint"); }
    String currentUser() throws IOException { return shell("am get-current-user"); }
    String uid() throws IOException { return shell("id -u"); }
    String secure() throws IOException { return shell("getprop ro.adb.secure"); }
    void change(String pkg,int state) throws IOException {
        String command=AdbOptimizerPolicy.command(pkg,state);
        String result=shell(command);
        if(!result.contains(pkg+" new state:")) throw new IOException("Unverified package manager response");
    }
    private String shell(String command) throws IOException {
        int id=nextId++;
        send(OPEN,id,0,bytes("shell:"+command+"; printf '\\nLGT_EXIT:%s\\n' $?\0"));
        Packet p=receive();
        if(p.command!=OKAY || p.second!=id || p.first<=0)throw new IOException("ADB stream refused");
        int remote=p.first;
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        long started=System.nanoTime();
        for(int n=0;n<128 && System.nanoTime()-started<10_000_000_000L;n++) {
            p=receive();
            if(p.first!=remote || p.second!=id)throw new IOException("Unexpected ADB stream");
            if(p.command==WRTE){
                if(data.size()+p.data.length>MAX_OUTPUT)throw new IOException("ADB response too large");
                data.write(p.data);send(OKAY,id,remote,new byte[0]);
            } else if(p.command==CLSE) {
                send(CLSE,id,remote,new byte[0]);
                return shellOutput(data.toByteArray());
            } else throw new IOException("Unexpected ADB packet");
        }
        throw new IOException("Incomplete ADB stream");
    }
    /** Validate the exact final line before trimming the stdout; legacy PTYs may emit CRLF. */
    static String shellOutput(byte[] output)throws IOException {
        String s=new String(output,StandardCharsets.UTF_8);
        String marker=s.endsWith("\nLGT_EXIT:0\r\n")?"\nLGT_EXIT:0\r\n":"\nLGT_EXIT:0\n";
        if(!s.endsWith(marker))throw new IOException("ADB command failed");
        return s.substring(0,s.length()-marker.length()).trim();
    }
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static int checksum(byte[] data){int sum=0;for(byte b:data)sum+=b&255;return sum;}
    private void send(int c,int a,int b,byte[] data)throws IOException{
        ByteBuffer h=ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(c).putInt(a).putInt(b).putInt(data.length).putInt(checksum(data)).putInt(c^-1);
        out.write(h.array());out.write(data);out.flush();
    }
    private Packet receive()throws IOException {
        ByteBuffer h=ByteBuffer.wrap(read(24)).order(ByteOrder.LITTLE_ENDIAN);
        int c=h.getInt(),a=h.getInt(),b=h.getInt(),length=h.getInt(),sum=h.getInt(),magic=h.getInt();
        if(magic!=(c^-1)||length<0||length>MAX_PACKET)throw new IOException("Invalid ADB packet");
        byte[] data=read(length);
        if(checksum(data)!=sum)throw new IOException("Invalid ADB checksum");
        return new Packet(c,a,b,data);
    }
    private byte[] read(int length)throws IOException{
        byte[] data=new byte[length];int offset=0;
        while(offset<length){int n=in.read(data,offset,length-offset);if(n<0)throw new EOFException();offset+=n;}
        return data;
    }
    @Override public void close()throws IOException{socket.close();}
    private static final class Packet{
        final int command,first,second;final byte[] data;
        Packet(int command,int first,int second,byte[] data){this.command=command;this.first=first;this.second=second;this.data=data;}
    }
}
