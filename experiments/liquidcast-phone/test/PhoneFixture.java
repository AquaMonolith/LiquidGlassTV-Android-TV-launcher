package com.liquidglasstv.launcher.liquidcast.pc;
import java.io.*;
import java.net.*;
import java.nio.file.*;
public final class PhoneFixture{
    public static void main(String[] a)throws Exception{
        // The predictable key/session are fixtures only.
        byte[] sid=new byte[16], secret=new byte[32];for(int i=0;i<sid.length;i++)sid[i]=(byte)(48+i);for(int i=0;i<secret.length;i++)secret[i]=(byte)(64+i);
        File out=new File(a[1]);
        PhoneCastProtocol p=new PhoneCastProtocol(InetAddress.getByName("127.0.0.1"),sid,secret,out.getParentFile(),Long.parseLong(a[2]),
            new CastProtocol.Listener(){
                public void received(File f,int kind){try{Files.move(f.toPath(),out.toPath());System.out.println("RECEIVED "+kind);}catch(IOException e){throw new RuntimeException(e);}}
                public void failed(String reason){System.out.println("REJECTED");}
            },InetAddress::isLoopbackAddress,a[0]);
        System.out.println(p.port());System.out.flush();p.serve();
    }
}
