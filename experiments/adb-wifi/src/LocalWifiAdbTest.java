package com.liquidglasstv.experimental;

import org.conscrypt.Conscrypt;
import org.junit.*;
import static org.junit.Assert.*;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.concurrent.*;

/** Disposable authenticated TLS peer, never adbd. No Android device is contacted. */
public class LocalWifiAdbTest {
    private static final String GUID="twilight-fixture-GUID";
    private static final LocalWifiAdb.Identity ID=new LocalWifiAdb.Identity("MiTV-AFMU0","twilight",Afmu0Profile.FINGERPRINT,34);
    private static SSLContext client,server;
    private static RSAPublicKey publicKey;
    private static final char[] PASSWORD="testpass".toCharArray();
    @BeforeClass public static void contexts()throws Exception{
        KeyStore c=load(System.getProperty("fixture.client")),s=load(System.getProperty("fixture.server"));
        client=context(c,(X509Certificate)s.getCertificate("fixture"));
        server=context(s,(X509Certificate)c.getCertificate("fixture"));
        publicKey=(RSAPublicKey)c.getCertificate("fixture").getPublicKey();
    }
    private static KeyStore load(String path)throws Exception{
        KeyStore key=KeyStore.getInstance("PKCS12");try(InputStream in=new FileInputStream(path)){key.load(in,PASSWORD);}return key;
    }
    private static SSLContext context(KeyStore own,X509Certificate trusted)throws Exception{
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(own,PASSWORD);
        KeyStore trust=KeyStore.getInstance("PKCS12");trust.load(null,null);trust.setCertificateEntry("fixture",trusted);
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust);
        SSLContext ssl=SSLContext.getInstance("TLSv1.3",Conscrypt.newProvider());
        ssl.init(km.getKeyManagers(),tm.getTrustManagers(),new SecureRandom());return ssl;
    }
    private static ServerSocket listener()throws Exception{
        ServerSocket s=new ServerSocket(0,1,LocalWifiAdb.LOOPBACK);
        assertNotEquals(5555,s.getLocalPort());s.setSoTimeout(10000);return s;
    }
    private static SSLSocket serverTls(Socket socket,int port)throws Exception{
        SSLSocket tls=(SSLSocket)server.getSocketFactory().createSocket(socket,"127.0.0.1",port,true);
        tls.setUseClientMode(false);tls.setNeedClientAuth(true);tls.setEnabledProtocols(new String[]{"TLSv1.3"});tls.setSoTimeout(5000);
        tls.startHandshake();assertEquals("TLSv1.3",tls.getSession().getProtocol());return tls;
    }
    private static LocalWifiAdb.Paired pair(ExecutorService e)throws Exception{
        try(ServerSocket pairing=listener()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=pairing.accept();SSLSocket tls=serverTls(raw,pairing.getLocalPort())){
                    byte[] their=LocalWifiAdb.exchange(tls,LocalWifiAdb.bytes("123456"),false,LocalWifiAdb.peer(1,GUID));
                    assertArrayEquals(LocalWifiAdb.clientPeer(publicKey),their);
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            char[] code="123456".toCharArray();
            LocalWifiAdb.Paired paired=LocalWifiAdb.pair(pairing.getLocalPort(),code,client,publicKey);
            assertArrayEquals(new char[6],code);peer.get(10,TimeUnit.SECONDS);
            return paired;
        }
    }
    private static void answer(Socket socket,String command,String output)throws Exception{
        LocalWifiAdb.Packet p=LocalWifiAdb.read(socket);
        assertEquals(LocalWifiAdb.OPEN,p.cmd);
        assertEquals("shell:"+command+"; printf '\\nLGT_EXIT:%s\\n' $?\0",new String(p.data,StandardCharsets.UTF_8));
        LocalWifiAdb.send(socket,LocalWifiAdb.OKAY,25,p.a,new byte[0]);
        LocalWifiAdb.send(socket,LocalWifiAdb.WRTE,25,p.a,LocalWifiAdb.bytes(output+"\nLGT_EXIT:0\n"));
        assertEquals(LocalWifiAdb.OKAY,LocalWifiAdb.read(socket).cmd);
        LocalWifiAdb.send(socket,LocalWifiAdb.CLOSE,25,p.a,new byte[0]);
        assertEquals(LocalWifiAdb.CLOSE,LocalWifiAdb.read(socket).cmd);
    }
    private static SSLSocket openTls(Socket raw,int port)throws Exception{
        assertEquals(LocalWifiAdb.CONNECT,LocalWifiAdb.read(raw).cmd);
        LocalWifiAdb.send(raw,LocalWifiAdb.STLS,LocalWifiAdb.TLS_VERSION,0,new byte[0]);
        assertEquals(LocalWifiAdb.STLS,LocalWifiAdb.read(raw).cmd);
        SSLSocket tls=serverTls(raw,port);
        LocalWifiAdb.send(tls,LocalWifiAdb.CONNECT,LocalWifiAdb.VERSION,LocalWifiAdb.MAX,LocalWifiAdb.bytes("fixture::\0"));
        return tls;
    }
    @Test public void actualPairingAndEncryptedReadOnlyInventory()throws Exception{
        ExecutorService e=Executors.newSingleThreadExecutor();
        try(LocalWifiAdb.Paired paired=pair(e);ServerSocket connect=listener()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=connect.accept();SSLSocket tls=openTls(raw,connect.getLocalPort())){
                    answer(tls,"id -u","2000");answer(tls,"am get-current-user","0");
                    answer(tls,"getprop ro.adb.secure","1");answer(tls,"getprop service.adb.tls.port",Integer.toString(connect.getLocalPort()));
                    answer(tls,"getprop persist.adb.wifi.guid",GUID);
                    answer(tls,"getprop ro.product.model",ID.model);answer(tls,"getprop ro.product.device",ID.device);
                    answer(tls,"getprop ro.build.fingerprint",ID.fingerprint);answer(tls,"getprop ro.build.version.sdk","34");
                    answer(tls,"pm list packages --user 0","package:android\npackage:com.miui.tv.analytics\npackage:com.xiaomi.statistic\npackage:com.google.android.tungsten.setupwraith\npackage:com.google.android.tv.remote.service");
                    answer(tls,"pm list packages -d --user 0","package:com.xiaomi.statistic");
                    answer(tls,"pm list packages -s --user 0","package:android\npackage:com.miui.tv.analytics\npackage:com.xiaomi.statistic\npackage:com.google.android.tungsten.setupwraith\npackage:com.google.android.tv.remote.service");
                    assertEquals(-1,tls.getInputStream().read());
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            LocalWifiAdb.Inventory inventory=paired.readInventory(connect.getLocalPort(),ID);
            assertEquals(5,inventory.all.size());assertEquals(1,inventory.disabled.size());
            assertEquals(java.util.Collections.singleton("com.miui.tv.analytics"),inventory.reviewCandidates());
            peer.get(15,TimeUnit.SECONDS);
            try{paired.readInventory(connect.getLocalPort(),ID);fail("Replay");}catch(IOException expected){}
        }finally{e.shutdownNow();}
    }
    @Test public void wrongPairingCodeFailsAndClearsSecret()throws Exception{
        ExecutorService e=Executors.newSingleThreadExecutor();
        try(ServerSocket listener=listener()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=listener.accept();SSLSocket tls=serverTls(raw,listener.getLocalPort())){
                    LocalWifiAdb.exchange(tls,LocalWifiAdb.bytes("123456"),false,LocalWifiAdb.peer(1,GUID));
                    fail("Wrong code accepted by server");
                }catch(Exception expected){}
            });
            char[] wrong="654321".toCharArray();
            try{LocalWifiAdb.pair(listener.getLocalPort(),wrong,client,publicKey);fail("Wrong code");}catch(Exception expected){}
            assertArrayEquals(new char[6],wrong);peer.get(15,TimeUnit.SECONDS);
        }finally{e.shutdownNow();}
    }
    @Test public void legacyAndUnauthenticatedConnectionRejectedWithoutAuthOrShell()throws Exception{
        for(int type:new int[]{LocalWifiAdb.AUTH,LocalWifiAdb.CONNECT}){
            ExecutorService e=Executors.newSingleThreadExecutor();
            try(LocalWifiAdb.Paired paired=pair(e);ServerSocket connect=listener()){
                Future<?> peer=e.submit(()->{
                    try(Socket raw=connect.accept()){
                        raw.setSoTimeout(5000);assertEquals(LocalWifiAdb.CONNECT,LocalWifiAdb.read(raw).cmd);
                        LocalWifiAdb.send(raw,type,1,0,new byte[0]);
                        assertEquals(-1,raw.getInputStream().read()); // nothing else goes onto the cleartext wire
                    }catch(Exception failure){throw new RuntimeException(failure);}
                });
                try{paired.readInventory(connect.getLocalPort(),ID);fail("Legacy downgrade");}catch(IOException expected){}
                peer.get(10,TimeUnit.SECONDS);
            }finally{e.shutdownNow();}
        }
    }
    @Test public void mismatchedGuidPreventsInventory()throws Exception{
        ExecutorService e=Executors.newSingleThreadExecutor();
        try(LocalWifiAdb.Paired paired=pair(e);ServerSocket connect=listener()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=connect.accept();SSLSocket tls=openTls(raw,connect.getLocalPort())){
                    answer(tls,"id -u","2000");answer(tls,"am get-current-user","0");
                    answer(tls,"getprop ro.adb.secure","1");answer(tls,"getprop service.adb.tls.port",Integer.toString(connect.getLocalPort()));
                    answer(tls,"getprop persist.adb.wifi.guid","wrong-GUID");
                    assertEquals(-1,tls.getInputStream().read());
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            try{paired.readInventory(connect.getLocalPort(),ID);fail("Wrong GUID");}catch(IOException expected){}
            peer.get(10,TimeUnit.SECONDS);
        }finally{e.shutdownNow();}
    }
    @Test public void invalidPeerInputClearsOwnedPairingBytesBeforeTls()throws Exception{
        byte[] code=LocalWifiAdb.bytes("123456");
        try{LocalWifiAdb.exchange(null,code,true,new byte[1]);fail("Invalid peer accepted");}catch(IOException expected){}
        assertArrayEquals(new byte[6],code);
    }
    @Test public void preCancelledPairingNeverOpensSocketAndClearsCode()throws Exception{
        try(ServerSocket pairing=listener();LocalWifiAdb.Cancellation cancel=new LocalWifiAdb.Cancellation()){
            cancel.close();char[] code="123456".toCharArray();
            try{LocalWifiAdb.pair(pairing.getLocalPort(),code,client,publicKey,cancel);fail("Cancelled pairing");}catch(IOException expected){}
            assertArrayEquals(new char[6],code);
            pairing.setSoTimeout(200);
            try{pairing.accept();fail("Cancelled scope opened a socket");}catch(SocketTimeoutException expected){}
        }
    }
    @Test public void cancelPairingDuringRawTlsHandshakeClearsCodePromptly()throws Exception{
        ExecutorService e=Executors.newFixedThreadPool(2);
        CountDownLatch reached=new CountDownLatch(1);
        try(ServerSocket pairing=listener();LocalWifiAdb.Cancellation cancel=new LocalWifiAdb.Cancellation()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=pairing.accept()){
                    raw.setSoTimeout(3000);assertTrue(raw.getInputStream().read()>=0);reached.countDown();
                    while(raw.getInputStream().read()!=-1){} // The peer never completes its handshake.
                }catch(IOException expected){}
            });
            char[] code="123456".toCharArray();
            Future<?> worker=e.submit(()->{try{LocalWifiAdb.pair(pairing.getLocalPort(),code,client,publicKey,cancel);fail("Cancelled handshake succeeded");}catch(Exception expected){}});
            assertTrue(reached.await(5,TimeUnit.SECONDS));
            assertArrayEquals(new char[6],code); // cleared before network I/O
            cancel.close();worker.get(2,TimeUnit.SECONDS);peer.get(2,TimeUnit.SECONDS);
        }finally{e.shutdownNow();}
    }
    @Test public void cancelPairingDuringSpakeExchangeClosesLayeredSocket()throws Exception{
        ExecutorService e=Executors.newFixedThreadPool(2);
        CountDownLatch reached=new CountDownLatch(1);
        try(ServerSocket pairing=listener();LocalWifiAdb.Cancellation cancel=new LocalWifiAdb.Cancellation()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=pairing.accept();SSLSocket tls=serverTls(raw,pairing.getLocalPort())){
                    LocalWifiAdb.readPair(new DataInputStream(tls.getInputStream()),0,32);reached.countDown();
                    try{assertEquals(-1,tls.getInputStream().read());}catch(IOException expected){}
                }catch(Exception failure){throw new RuntimeException(failure);}
            });
            char[] code="123456".toCharArray();
            Future<?> worker=e.submit(()->{try{LocalWifiAdb.pair(pairing.getLocalPort(),code,client,publicKey,cancel);fail("Cancelled exchange succeeded");}catch(Exception expected){}});
            assertTrue(reached.await(5,TimeUnit.SECONDS));assertArrayEquals(new char[6],code);
            cancel.close();worker.get(2,TimeUnit.SECONDS);peer.get(2,TimeUnit.SECONDS);
        }finally{e.shutdownNow();}
    }
    @Test public void closeDuringStlsAndDuringInventoryReadInterruptsWorker()throws Exception{
        for(boolean encrypted:new boolean[]{false,true}){
            ExecutorService e=Executors.newFixedThreadPool(2);CountDownLatch reached=new CountDownLatch(1);
            try(LocalWifiAdb.Paired paired=pair(e);ServerSocket connect=listener()){
                Future<?> peer=e.submit(()->{
                    try(Socket raw=connect.accept()){
                        raw.setSoTimeout(5000);
                        if(encrypted){
                            try(SSLSocket tls=openTls(raw,connect.getLocalPort())){
                                assertEquals(LocalWifiAdb.OPEN,LocalWifiAdb.read(tls).cmd);reached.countDown();
                                try{assertEquals(-1,tls.getInputStream().read());}catch(IOException expected){}
                            }
                        }else{
                            assertEquals(LocalWifiAdb.CONNECT,LocalWifiAdb.read(raw).cmd);reached.countDown();
                            assertEquals(-1,raw.getInputStream().read());
                        }
                    }catch(Exception failure){throw new RuntimeException(failure);}
                });
                Future<?> worker=e.submit(()->{try{paired.readInventory(connect.getLocalPort(),ID);fail("Cancelled inventory succeeded");}catch(Exception expected){}});
                assertTrue(reached.await(5,TimeUnit.SECONDS));
                // close() cannot wait for readInventory's old monitor any more.
                ExecutorService closerThread=Executors.newSingleThreadExecutor();
                try{closerThread.submit(paired::close).get(2,TimeUnit.SECONDS);}
                finally{closerThread.shutdownNow();}
                worker.get(2,TimeUnit.SECONDS);peer.get(2,TimeUnit.SECONDS);
                try{paired.readInventory(connect.getLocalPort(),ID);fail("Cancelled paired scope reused");}catch(IOException expected){}
            }finally{e.shutdownNow();}
        }
    }
    @Test public void closeDuringStlsLayeredHandshakeInterruptsWorker()throws Exception{
        ExecutorService e=Executors.newFixedThreadPool(2);CountDownLatch reached=new CountDownLatch(1);
        try(LocalWifiAdb.Paired paired=pair(e);ServerSocket connect=listener()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=connect.accept()){
                    raw.setSoTimeout(5000);
                    assertEquals(LocalWifiAdb.CONNECT,LocalWifiAdb.read(raw).cmd);
                    LocalWifiAdb.send(raw,LocalWifiAdb.STLS,LocalWifiAdb.TLS_VERSION,0,new byte[0]);
                    assertEquals(LocalWifiAdb.STLS,LocalWifiAdb.read(raw).cmd);
                    assertTrue(raw.getInputStream().read()>=0);reached.countDown();
                    while(raw.getInputStream().read()!=-1){} // hold TLS upgrade after STLS
                }catch(IOException expected){}
            });
            Future<?> worker=e.submit(()->{try{paired.readInventory(connect.getLocalPort(),ID);fail("Cancelled upgrade succeeded");}catch(Exception expected){}});
            assertTrue(reached.await(5,TimeUnit.SECONDS));
            paired.close();worker.get(2,TimeUnit.SECONDS);peer.get(2,TimeUnit.SECONDS);
            try{paired.readInventory(connect.getLocalPort(),ID);fail("Cancelled paired scope reused");}catch(IOException expected){}
        }finally{e.shutdownNow();}
    }
    @Test public void absoluteTimeoutInterruptsDripFedSocketDespiteSoTimeout()throws Exception{
        ExecutorService e=Executors.newSingleThreadExecutor();
        try(ServerSocket listener=listener();LocalWifiAdb.Cancellation cancel=new LocalWifiAdb.Cancellation()){
            Future<?> peer=e.submit(()->{
                try(Socket raw=listener.accept()){
                    for(int i=0;i<80;i++){raw.getOutputStream().write(1);raw.getOutputStream().flush();Thread.sleep(60);}
                }catch(Exception expected){}
            });
            long start=System.nanoTime();Socket s=cancel.open(listener.getLocalPort(),400);
            try(Socket active=s){
                try{new DataInputStream(active.getInputStream()).readFully(new byte[64]);fail("Absolute timeout did not stop trickle");}
                catch(IOException expected){}
                assertTrue("Deadline must not reset per byte",System.nanoTime()-start<TimeUnit.SECONDS.toNanos(2));
            }finally{cancel.release(s);}
            peer.get(3,TimeUnit.SECONDS);
            try{cancel.checkOpen();fail("Expired scope remained open");}catch(IOException expected){}
        }finally{e.shutdownNow();}
    }
    @Test public void stalePairingSocketTimerCannotCloseReplacementDataSocket()throws Exception{
        ExecutorService e=Executors.newFixedThreadPool(2);
        try(ServerSocket first=listener();ServerSocket second=listener();LocalWifiAdb.Cancellation cancel=new LocalWifiAdb.Cancellation()){
            Future<?> firstPeer=e.submit(()->{try(Socket raw=first.accept()){assertEquals(-1,raw.getInputStream().read());}catch(Exception failure){throw new RuntimeException(failure);}});
            Socket previous=cancel.open(first.getLocalPort(),10000);previous.close();cancel.release(previous);firstPeer.get(2,TimeUnit.SECONDS);
            Future<?> secondPeer=e.submit(()->{try(Socket raw=second.accept()){assertEquals(42,raw.getInputStream().read());raw.getOutputStream().write(43);raw.getOutputStream().flush();}catch(Exception failure){throw new RuntimeException(failure);}});
            try(Socket replacement=cancel.open(second.getLocalPort(),10000)){
                // Simulate the old deadline callback already queued during socket replacement.
                cancel.expire(previous);cancel.checkOpen();
                replacement.getOutputStream().write(42);replacement.getOutputStream().flush();
                assertEquals(43,replacement.getInputStream().read());
                secondPeer.get(2,TimeUnit.SECONDS);
            }
        }finally{e.shutdownNow();}
    }
    @Test public void scopeRejectsSecondPairAndInventoryClaim()throws Exception{
        try(LocalWifiAdb.Cancellation cancel=new LocalWifiAdb.Cancellation()){
            cancel.claimPair();
            try{cancel.claimPair();fail("Reused pairing scope");}catch(IOException expected){}
            cancel.paired();cancel.claimInventory();
            try{cancel.claimInventory();fail("Reused inventory scope");}catch(IOException expected){}
        }
    }
    @Test public void protectionAndExactProfileAreReadOnly()throws Exception{
        assertTrue(Afmu0Profile.exact(ID));
        assertFalse(Afmu0Profile.exact(new LocalWifiAdb.Identity(ID.model,ID.device,ID.fingerprint+"x",34)));
        for(String pkg:Arrays.asList("com.google.android.tungsten.setupwraith","com.google.android.apps.tv.launcherx",
                "com.google.android.tv.remote.service","com.google.android.katniss","com.google.android.apps.mediashell",
                "com.xiaomi.mitv.updateservice","com.vendor.unknown","com.miui.tv.analytics; id"))
            assertFalse(pkg,Afmu0Profile.optional(pkg));
        try{LocalWifiAdb.checkPort(5555);fail();}catch(IOException expected){}
        try{LocalWifiAdb.packages("package:com.example; id");fail();}catch(IOException expected){}
    }
}
