package com.liquidglasstv.localcast;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.Certificate;
import java.util.HexFormat;
import javax.net.ssl.*;
public class Fixture {
    public static void main(String[] a) throws Exception {
        KeyStore k=KeyStore.getInstance("PKCS12");
        try(InputStream in=new FileInputStream(a[0])){k.load(in,"local-test".toCharArray());}
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(k,"local-test".toCharArray());
        SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(km.getKeyManagers(),null,new SecureRandom());
        byte[] secret=new byte[32];new SecureRandom().nextBytes(secret);
        File dir=new File(a[2]);dir.mkdirs();
        InetAddress address=InetAddress.getByName(a[1]);
        CastProtocol p=new CastProtocol(ssl,address,secret,dir,Long.parseLong(a[3]),new CastProtocol.Listener(){
            public void received(File f,int kind){try{System.out.println("OK "+kind+" "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(f.toPath()))));}catch(Exception e){throw new RuntimeException(e);} }
            public void failed(String reason){System.out.println("FAIL");}
        }, InetAddress::isLoopbackAddress);
        if(!CastProtocol.privateV4(InetAddress.getByName("192.168.0.3"))||CastProtocol.privateV4(InetAddress.getByName("127.0.0.1"))||CastProtocol.privateV4(InetAddress.getByName("8.8.8.8")))throw new AssertionError("private LAN policy");
        Certificate cert=k.getCertificate("local");
        System.out.println("lgtcast://pair?v=1&host="+address.getHostAddress()+"&port="+p.port()+"&pin="+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()))+"&token="+HexFormat.of().formatHex(secret));
        p.serve();
    }
}
