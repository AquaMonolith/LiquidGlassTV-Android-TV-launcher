package com.liquidglasstv.launcher.web;

import org.junit.Test;
import static org.junit.Assert.*;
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

/** A disposable protocol peer; does not connect to any Android device or execute commands. */
public class LegacyAdbTest {
    private static final int CONNECT=0x4e584e43, AUTH=0x48545541, OPEN=0x4e45504f,
            OKAY=0x59414b4f, WRTE=0x45545257, CLOSE=0x45534c43;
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
        assertEquals(c^-1,magic);assertTrue(n>=0&&n<=4096);
        byte[] data=new byte[n];in.readFully(data);assertEquals(sum,sum(data));return new Packet(c,a,b,data);
    }
    private static BigInteger little(byte[] b){
        for(int i=0;i<b.length/2;i++){byte t=b[i];b[i]=b[b.length-i-1];b[b.length-i-1]=t;}
        return new BigInteger(1,b);
    }
    private static void stream(Socket s,String expected,String output)throws Exception{
        Packet p=receive(s);assertEquals(OPEN,p.c);
        assertEquals("shell:"+expected+"; printf '\\nLGT_EXIT:%s\\n' $?\0",new String(p.data,StandardCharsets.UTF_8));
        send(s,OKAY,25,p.a,new byte[0]);send(s,WRTE,25,p.a,bytes(output+"\nLGT_EXIT:0\n"));
        assertEquals(OKAY,receive(s).c);send(s,CLOSE,25,p.a,new byte[0]);assertEquals(CLOSE,receive(s).c);
    }
    @Test public void actualRsaProtocolAndExactCommands()throws Exception{
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            Future<?> peer=executor.submit(()->{
                try(Socket s=server.accept()){
                    s.setSoTimeout(5000);assertEquals(CONNECT,receive(s).c);
                    byte[] challenge=new byte[20];Arrays.fill(challenge,(byte)7);
                    send(s,AUTH,1,0,challenge);
                    Packet signature=receive(s);assertEquals(AUTH,signature.c);assertEquals(2,signature.a);assertEquals(256,signature.data.length);
                    send(s,AUTH,1,0,challenge);
                    Packet key=receive(s);assertEquals(AUTH,key.c);assertEquals(3,key.a);
                    byte[] publicData=Base64.getDecoder().decode(new String(key.data,StandardCharsets.UTF_8).split(" ")[0]);
                    assertEquals(524,publicData.length);ByteBuffer k=ByteBuffer.wrap(publicData).order(ByteOrder.LITTLE_ENDIAN);
                    assertEquals(64,k.getInt());int inverse=k.getInt();byte[] n=new byte[256],rr=new byte[256];k.get(n);k.get(rr);
                    BigInteger modulus=little(n);assertEquals(1L,(modulus.multiply(BigInteger.valueOf(inverse&0xffffffffL)).negate().longValue()&0xffffffffL));
                    assertEquals(BigInteger.ONE.shiftLeft(4096).mod(modulus),little(rr));
                    Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");
                    cipher.init(Cipher.DECRYPT_MODE,KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus,BigInteger.valueOf(k.getInt()))));
                    byte[] signed=cipher.doFinal(signature.data);assertArrayEquals(challenge,Arrays.copyOfRange(signed,signed.length-20,signed.length));
                    send(s,CONNECT,0x01000000,4096,bytes("device::\0"));
                    stream(s,"id -u","2000");
                    stream(s,"pm disable-user --user 0 com.miui.tv.analytics","Package com.miui.tv.analytics new state: disabled-user");
                    stream(s,"pm default-state --user 0 com.miui.tv.analytics","Package com.miui.tv.analytics new state: default");
                    stream(s,"pm enable --user 0 com.miui.tv.analytics","Package com.miui.tv.analytics new state: enabled");
                }catch(Exception e){throw new RuntimeException(e);}
            });
            try(LegacyAdb adb=LegacyAdb.testConnection(new Socket(server.getInetAddress(),server.getLocalPort()))){
                assertEquals("2000",adb.uid());
                adb.change("com.miui.tv.analytics",3);adb.change("com.miui.tv.analytics",0);adb.change("com.miui.tv.analytics",1);
                try{adb.change("com.google.android.katniss",3);fail("protected");}catch(IllegalArgumentException expected){}
            }
            peer.get(10,TimeUnit.SECONDS);
        }finally{executor.shutdownNow();}
    }
    @Test public void unsecuredDaemonIsRejectedBeforeAnyShell()throws Exception{
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            Future<?> peer=executor.submit(()->{
                try(Socket s=server.accept()){
                    s.setSoTimeout(5000);assertEquals(CONNECT,receive(s).c);
                    send(s,CONNECT,0x01000000,4096,bytes("device::\0"));assertEquals(-1,s.getInputStream().read());
                }catch(Exception e){throw new RuntimeException(e);}
            });
            try{LegacyAdb.testConnection(new Socket(server.getInetAddress(),server.getLocalPort()));fail("No AUTH");}catch(IOException expected){}
            peer.get(10,TimeUnit.SECONDS);
        }finally{executor.shutdownNow();}
    }
    @Test public void shellMarkerIsStrictAndAllowsEmptyStdout()throws Exception{
        assertEquals("2000",LegacyAdb.shellOutput(bytes("2000\nLGT_EXIT:0\n")));
        assertEquals("2000",LegacyAdb.shellOutput(bytes("2000\r\nLGT_EXIT:0\r\n")));
        assertEquals("",LegacyAdb.shellOutput(bytes("\nLGT_EXIT:0\n")));
        assertEquals("",LegacyAdb.shellOutput(bytes("\r\nLGT_EXIT:0\r\n")));
        for(String invalid:new String[]{"2000\nLGT_EXIT:1\n","2000LGT_EXIT:0\n",
                "2000\nLGT_EXIT:0\nextra","2000\nLGT_EXIT:0","2000\nLGT_EXIT:0\n "}) {
            try{LegacyAdb.shellOutput(bytes(invalid));fail("Malformed marker accepted");}catch(IOException expected){}
        }
    }
    @Test public void actualWirePrintfMarkerMatchesPosixShellWithCrLf()throws Exception{
        // Reproduce the exact trailer from the ADB wire, NOT a PM command: run only
        // a fixed benign host printf. CI on POSIX also emulates ordinary PTY CRLF.
        org.junit.Assume.assumeTrue(new File("/bin/sh").canExecute());
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            Future<?> peer=executor.submit(()->{
                try(Socket s=server.accept()){
                    s.setSoTimeout(5000);assertEquals(CONNECT,receive(s).c);
                    send(s,AUTH,1,0,new byte[20]);
                    Packet signature=receive(s);assertEquals(AUTH,signature.c);assertEquals(2,signature.a);
                    send(s,CONNECT,0x01000000,4096,bytes("device::\0"));
                    for(boolean empty:new boolean[]{false,true}){
                        Packet request=receive(s);assertEquals(OPEN,request.c);
                        String wire=new String(request.data,StandardCharsets.UTF_8);
                        String prefix="shell:id -u";
                        String expectedTrailer="; printf '\\nLGT_EXIT:%s\\n' $?";
                        assertEquals(prefix+expectedTrailer+"\0",wire);
                        String trailer=wire.substring(prefix.length(),wire.length()-1);
                        Process process=new ProcessBuilder("/bin/sh","-c","printf '%s' \"$1\""+trailer,
                                "fixture",empty?"":"2000").start();
                        ByteArrayOutputStream data=new ByteArrayOutputStream();
                        byte[] buf=new byte[128];int n;while((n=process.getInputStream().read(buf))>=0)data.write(buf,0,n);
                        assertTrue(process.waitFor(5,TimeUnit.SECONDS));assertEquals(0,process.exitValue());
                        String stdout=new String(data.toByteArray(),StandardCharsets.UTF_8);
                        assertEquals((empty?"":"2000")+"\nLGT_EXIT:0\n",stdout);
                        byte[] crlf=bytes(stdout.replace("\n","\r\n"));
                        send(s,OKAY,25,request.a,new byte[0]);send(s,WRTE,25,request.a,crlf);
                        assertEquals(OKAY,receive(s).c);send(s,CLOSE,25,request.a,new byte[0]);assertEquals(CLOSE,receive(s).c);
                    }
                }catch(Exception e){throw new RuntimeException(e);}
            });
            try(LegacyAdb adb=LegacyAdb.testConnection(new Socket(server.getInetAddress(),server.getLocalPort()))){
                assertEquals("2000",adb.uid());assertEquals("",adb.uid());
            }
            peer.get(10,TimeUnit.SECONDS);
        }finally{executor.shutdownNow();}
    }

    @Test public void exactProfileAndPolicyRejectUnknowns(){
        assertTrue(AdbOptimizerPolicy.supported("MIBOX3","once",28,"PI.3934","Xiaomi"));
        assertFalse(AdbOptimizerPolicy.supported("MIBOX3","once",30,"PI.3934","Xiaomi"));
        assertFalse(AdbOptimizerPolicy.supported("MIBOX3","once",28,"PI.39340","Xiaomi"));
        assertFalse(AdbOptimizerPolicy.supported("MIBOX3","once",28,"PI.3934-unknown","Xiaomi"));
        assertFalse(AdbOptimizerPolicy.supported("MIBOX3","once",28,"PI.3934","Other"));
        assertFalse(AdbOptimizerPolicy.supported("MIBOX3","other",28,"PI.3934","Xiaomi"));
        for(String pkg:new String[]{"com.google.android.katniss","com.google.android.tv.remote.service",
                "com.google.android.tvlauncher","com.xiaomi.mitv.updateservice","com.vendor.unknown",
                "com.miui.tv.analytics; id","com.liquidglasstv.launcher","tv.alphonso.alphonso_eula"}){
            try{AdbOptimizerPolicy.command(pkg,3);fail(pkg);}catch(IllegalArgumentException expected){}
        }
        try{AdbOptimizerPolicy.command("com.miui.tv.analytics",2);fail();}catch(IllegalArgumentException expected){}
        assertFalse(AdbOptimizerPolicy.reversibleBefore(3));
        assertEquals("pm enable --user 0 com.google.android.feedback",AdbOptimizerPolicy.command("com.google.android.feedback",1));
        assertEquals("pm default-state --user 0 com.google.android.feedback",AdbOptimizerPolicy.command("com.google.android.feedback",0));
    }
}
