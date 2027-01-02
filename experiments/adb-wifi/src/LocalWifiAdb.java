package com.liquidglasstv.experimental;

import io.github.muntashirakon.crypto.spake2.Spake2Context;
import io.github.muntashirakon.crypto.spake2.Spake2Role;
import org.conscrypt.Conscrypt;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.util.*;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * EXPERIMENT ONLY: AOSP pairing + STLS stream, same-device loopback, read-only inventory.
 * Not included in the release APK, no UI, no raw command entry point, no port discovery.
 */
final class LocalWifiAdb {
    static final InetAddress LOOPBACK;
    static {try{LOOPBACK=InetAddress.getByAddress(new byte[]{127,0,0,1});}catch(Exception e){throw new AssertionError(e);}}
    static final int CONNECT=0x4e584e43, STLS=0x534c5453, AUTH=0x48545541,
            OPEN=0x4e45504f, OKAY=0x59414b4f, WRTE=0x45545257, CLOSE=0x45534c43;
    static final int VERSION=0x01000001, TLS_VERSION=0x01000000, MAX=4096, MAX_OUTPUT=262144;
    static final int PEER_SIZE=8192, ENCRYPTED_PEER_SIZE=PEER_SIZE+16;
    static final long PAIR_TIMEOUT_MS=20000, INVENTORY_TIMEOUT_MS=30000;
    private static final ScheduledThreadPoolExecutor DEADLINES=new ScheduledThreadPoolExecutor(1,r->{
        Thread t=new Thread(r,"adb-wifi-deadline");t.setDaemon(true);return t;
    });
    static {DEADLINES.setRemoveOnCancelPolicy(true);}
    static final String CLIENT_NAME="adb pair client\0", SERVER_NAME="adb pair server\0";
    private LocalWifiAdb(){}

    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static void require(boolean valid,String message)throws IOException{if(!valid)throw new IOException(message);}
    static void checkPort(int port)throws IOException{
        require(port>=1024&&port<=65535&&port!=5555,"Explicit system Wi-Fi debugging port required, no legacy 5555");
    }
    /** A single session owns at most one explicit loopback socket. Closing it is irreversible. */
    static final class Cancellation implements Closeable {
        private Socket raw;
        private SSLSocket tls;
        private ScheduledFuture<?> timer;
        private boolean cancelled,claimed,paired,inventoryClaimed;
        synchronized void claimPair()throws IOException{
            checkOpen();require(!claimed,"Pairing scope already used");claimed=true;
        }
        synchronized void paired()throws IOException{
            checkOpen();require(claimed&&!paired&&raw==null,"Pairing incomplete");paired=true;
        }
        synchronized void claimInventory()throws IOException{
            checkOpen();require(paired&&!inventoryClaimed,"Inventory scope already used");inventoryClaimed=true;
        }
        synchronized void checkOpen()throws IOException{require(!cancelled,"Pairing or inventory cancelled");}
        Socket open(int port,long durationMs)throws IOException{
            checkPort(port);require(durationMs>0,"Invalid timeout");
            Socket socket=new Socket();
            synchronized(this){
                try{
                    checkOpen();require(raw==null,"Another session socket is active");
                    raw=socket;
                    timer=DEADLINES.schedule(()->expire(socket),durationMs,TimeUnit.MILLISECONDS);
                }catch(IOException|RuntimeException failure){
                    // The newly allocated socket has not connected and cannot escape.
                    closeQuiet(socket);if(raw==socket)raw=null;throw failure;
                }
            }
            try{
                socket.connect(new InetSocketAddress(LOOPBACK,port),2000);
                socket.setSoTimeout(5000);checkOpen();
                return socket;
            }catch(IOException failure){release(socket);closeQuiet(socket);throw failure;}
        }
        void attachTls(Socket expected,SSLSocket layered)throws IOException{
            synchronized(this){
                if(!cancelled&&raw==expected){tls=layered;return;}
            }
            closeQuiet(layered);throw new IOException("Session socket cancelled");
        }
        synchronized void release(Socket expected){
            if(raw!=expected)return; // A late cleanup must never affect the next socket.
            raw=null;tls=null;if(timer!=null){timer.cancel(false);timer=null;}
        }
        // Package-private to verify stale-timer races in the disposable fixture.
        void expire(Socket expected){cancel(expected);}
        private void cancel(Socket expected){
            Socket old;SSLSocket oldTls;
            synchronized(this){
                // An old timeout task must not cancel a later data socket.
                if(expected!=null&&raw!=expected)return;
                cancelled=true;old=raw;oldTls=tls;raw=null;tls=null;
                if(timer!=null){timer.cancel(false);timer=null;}
            }
            // Close underlying transport first to interrupt connect/read/native TLS handshake.
            closeQuiet(old);closeQuiet(oldTls);
        }
        private static void closeQuiet(Socket socket){
            if(socket!=null)try{socket.close();}catch(IOException ignored){}
        }
        @Override public void close(){cancel(null);}
    }
    static SSLSocket upgrade(SSLContext context,Socket socket,int port,Cancellation cancellation)throws IOException{
        SSLSocket tls=(SSLSocket)context.getSocketFactory().createSocket(socket,"127.0.0.1",port,true);
        try{
            cancellation.attachTls(socket,tls);
            tls.setEnabledProtocols(new String[]{"TLSv1.3"});tls.setSoTimeout(5000);
            // Do not resume a cached TLS session across pairing and the data transport.
            Conscrypt.setUseSessionTickets(tls,false);
            tls.startHandshake();
            require("TLSv1.3".equals(tls.getSession().getProtocol()),"TLS 1.3 required");
            cancellation.checkOpen();
            return tls;
        }catch(IOException|RuntimeException failure){
            Cancellation.closeQuiet(tls);throw failure;
        }
    }
    /** The caller supplies one ephemeral SSL context containing the same RSA identity as publicKey. */
    static Paired pair(int port,char[] code,SSLContext context,RSAPublicKey publicKey)throws Exception{
        return pair(port,code,context,publicKey,new Cancellation());
    }
    /** Explicit caller-owned scope permits cancellation before the pairing operation returns. */
    static Paired pair(int port,char[] code,SSLContext context,RSAPublicKey publicKey,Cancellation cancellation)throws Exception{
        byte[] secret=new byte[6];boolean claimed=false,success=false;
        try{
            Objects.requireNonNull(cancellation);cancellation.claimPair();claimed=true;
            require(code!=null&&code.length==6,"Six digit pairing code required");
            for(int i=0;i<6;i++){require(code[i]>='0'&&code[i]<='9',"Six digit pairing code required");secret[i]=(byte)code[i];}
            // Caller-provided code is no longer needed. Keep only the short-lived mutable byte copy.
            Arrays.fill(code,'\0');
            Socket owned=cancellation.open(port,PAIR_TIMEOUT_MS);
            String guid;
            try(Socket socket=owned;SSLSocket tls=upgrade(context,socket,port,cancellation)){
                verifyClientIdentity(tls,publicKey);
                byte[] info=exchange(tls,secret,true,clientPeer(publicKey));
                try{guid=readGuid(info);}finally{Arrays.fill(info,(byte)0);}
            }finally{cancellation.release(owned);}
            cancellation.paired();
            Paired result=new Paired(context,guid,port,publicKey,cancellation);success=true;return result;
        }finally{
            if(claimed&&!success)cancellation.close();
            if(code!=null)Arrays.fill(code,'\0');Arrays.fill(secret,(byte)0);
        }
    }
    private static void verifyClientIdentity(SSLSocket tls,RSAPublicKey expected)throws IOException{
        java.security.cert.Certificate[] sent=tls.getSession().getLocalCertificates();
        require(sent!=null&&sent.length>0&&expected.equals(sent[0].getPublicKey()),"TLS client did not use paired RSA key");
    }
    /** AOSP TLS exporter + SPAKE2 + HKDF/AES-GCM peer info. Server role exists only for mock test. */
    static byte[] exchange(SSLSocket tls,byte[] code,boolean client,byte[] localPeer)throws Exception{
        byte[] exported=null,password=null,material=null,key=null;
        Spake2Context spake=null;
        try{
            require(localPeer!=null&&localPeer.length==PEER_SIZE,"Invalid peer info");
            require(code!=null&&code.length==6,"Invalid pairing code");
            exported=Conscrypt.exportKeyingMaterial(tls,"adb-label\0",null,64);
            require(exported!=null&&exported.length==64,"No authenticated TLS exporter");
            password=Arrays.copyOf(code,code.length+exported.length);
            System.arraycopy(exported,0,password,code.length,exported.length);
            Arrays.fill(code,(byte)0);
            spake=new Spake2Context(client?Spake2Role.Alice:Spake2Role.Bob,
                    bytes(client?CLIENT_NAME:SERVER_NAME),bytes(client?SERVER_NAME:CLIENT_NAME));
            DataInputStream in=new DataInputStream(tls.getInputStream());
            DataOutputStream out=new DataOutputStream(tls.getOutputStream());
            byte[] msg=spake.generateMessage(password);require(msg.length==32,"SPAKE2 message length");
            // PAKE context has derived its password fields; clear caller-owned buffers before I/O.
            Arrays.fill(password,(byte)0);Arrays.fill(exported,(byte)0);
            writePair(out,0,msg);byte[] other=readPair(in,0,32);
            material=spake.processMessage(other);require(material!=null&&material.length==64,"SPAKE2 failed");
            key=hkdf(material);
            writePair(out,1,gcm(Cipher.ENCRYPT_MODE,key,localPeer));
            return gcm(Cipher.DECRYPT_MODE,key,readPair(in,1,ENCRYPTED_PEER_SIZE));
        }finally{
            try{if(spake!=null)spake.destroy();}
            finally{
                if(code!=null)Arrays.fill(code,(byte)0);
                if(password!=null)Arrays.fill(password,(byte)0);if(exported!=null)Arrays.fill(exported,(byte)0);
                if(material!=null)Arrays.fill(material,(byte)0);if(key!=null)Arrays.fill(key,(byte)0);
            }
        }
    }
    static void writePair(DataOutputStream out,int type,byte[] data)throws IOException{
        out.writeByte(1);out.writeByte(type);out.writeInt(data.length);out.write(data);out.flush();
    }
    static byte[] readPair(DataInputStream in,int type,int exact)throws IOException{
        require(in.readUnsignedByte()==1&&in.readUnsignedByte()==type,"Unexpected pairing packet");
        int length=in.readInt();require(length==exact,"Unexpected pairing packet size");
        byte[] data=new byte[length];in.readFully(data);return data;
    }
    static byte[] hkdf(byte[] material)throws Exception{
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(new byte[32],"HmacSHA256"));
        byte[] prk=mac.doFinal(material);
        try{
            mac.init(new SecretKeySpec(prk,"HmacSHA256"));
            mac.update(bytes("adb pairing_auth aes-128-gcm key"));mac.update((byte)1);
            byte[] expanded=mac.doFinal();
            try{return Arrays.copyOf(expanded,16);}finally{Arrays.fill(expanded,(byte)0);}
        }finally{Arrays.fill(prk,(byte)0);}
    }
    static byte[] gcm(int operation,byte[] key,byte[] data)throws Exception{
        // AOSP defines initial sequence/nonce as zero, exactly one encrypted peer info per direction.
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(operation,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,new byte[12]));
        return cipher.doFinal(data);
    }
    static byte[] clientPeer(RSAPublicKey key)throws IOException{
        require(key.getModulus().bitLength()==2048,"RSA2048 required");
        BigInteger modulus=key.getModulus(),two32=BigInteger.ONE.shiftLeft(32);
        ByteBuffer b=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64).putInt(two32.subtract(modulus.modInverse(two32)).intValue());
        little(b,modulus);little(b,BigInteger.ONE.shiftLeft(4096).mod(modulus));b.putInt(key.getPublicExponent().intValue());
        return peer(0,Base64.getEncoder().encodeToString(b.array())+" LiquidGlassTV-prototype");
    }
    static void little(ByteBuffer b,BigInteger n){for(int i=0;i<256;i++){b.put(n.byteValue());n=n.shiftRight(8);}}
    static byte[] peer(int type,String text)throws IOException{
        byte[] encoded=bytes(text),res=new byte[PEER_SIZE];
        require(encoded.length>0&&encoded.length<PEER_SIZE-1,"Peer info size");res[0]=(byte)type;
        System.arraycopy(encoded,0,res,1,encoded.length);return res;
    }
    static String readGuid(byte[] peer)throws IOException{
        require(peer.length==PEER_SIZE&&peer[0]==1,"Expected ADB_DEVICE_GUID peer type");
        int end=1;while(end<peer.length&&peer[end]!=0)end++;
        require(end>1&&end<=201,"Invalid GUID size");
        String guid=new String(peer,1,end-1,StandardCharsets.UTF_8);
        require(guid.matches("[A-Za-z0-9._-]{1,200}"),"Invalid GUID format");
        return guid;
    }
    static final class Paired implements Closeable {
        private SSLContext context;private final String guid;private final int pairingPort;private final RSAPublicKey key;
        private final Cancellation cancellation;
        private final ScheduledFuture<?> expiry;
        private final long created=System.nanoTime();private boolean used=false;
        private Paired(SSLContext context,String guid,int port,RSAPublicKey key,Cancellation cancellation){
            this.context=context;this.guid=guid;pairingPort=port;this.key=key;this.cancellation=cancellation;
            expiry=DEADLINES.schedule(this::close,120,TimeUnit.SECONDS);
        }
        private synchronized SSLContext claim(int connectPort)throws IOException{
            require(context!=null&&!used&&System.nanoTime()-created<120_000_000_000L,"Pairing expired or already used");
            checkPort(connectPort);require(connectPort!=pairingPort,"ADB connection and pairing ports must differ");
            cancellation.claimInventory();used=true;expiry.cancel(false);SSLContext selected=context;context=null;return selected;
        }
        Inventory readInventory(int connectPort,Identity expected)throws Exception{
            // The one-use claim is synchronized, but never hold a lock across network I/O.
            SSLContext selected=claim(connectPort);
            try{
                Socket owned=cancellation.open(connectPort,INVENTORY_TIMEOUT_MS);
                try(Socket socket=owned){
                    send(socket,CONNECT,VERSION,MAX,bytes("host::\0"));
                    Packet first=read(socket);
                    // Reject legacy AUTH, unauthenticated/cleartext CNXN, and arbitrary services.
                    require(first.cmd==STLS&&first.a==TLS_VERSION&&first.b==0&&first.data.length==0,"Secure STLS required, no fallback");
                    send(socket,STLS,TLS_VERSION,0,new byte[0]);
                    try(SSLSocket tls=upgrade(selected,socket,connectPort,cancellation)){
                        verifyClientIdentity(tls,key);
                        Packet connected=read(tls);
                        require(connected.cmd==CONNECT&&connected.a>=VERSION&&connected.b>=MAX,"No authenticated ADB connection");
                        ReadOnly reader=new ReadOnly(tls);
                        require("2000".equals(reader.shell(Command.UID)),"Not Android shell UID");
                        require("0".equals(reader.shell(Command.USER)),"Not owner user");
                        require("1".equals(reader.shell(Command.SECURE)),"Unsecured daemon");
                        require(Integer.toString(connectPort).equals(reader.shell(Command.PORT)),"Local TLS port mismatch");
                        require(guid.equals(reader.shell(Command.GUID)),"Paired GUID mismatch");
                        require(expected.model.equals(reader.shell(Command.MODEL))&&expected.device.equals(reader.shell(Command.DEVICE))
                                &&expected.fingerprint.equals(reader.shell(Command.FINGERPRINT))
                                &&Integer.toString(expected.sdk).equals(reader.shell(Command.SDK)),"Device identity mismatch");
                        Set<String> all=packages(reader.shell(Command.PACKAGES)),disabled=packages(reader.shell(Command.DISABLED)),
                                system=packages(reader.shell(Command.SYSTEM));
                        require(all.containsAll(disabled)&&all.containsAll(system),"Inconsistent package inventory");
                        cancellation.checkOpen();
                        return new Inventory(expected,all,disabled,system);
                    }
                }finally{cancellation.release(owned);}
            }finally{close();}
        }
        @Override public void close(){
            synchronized(this){context=null;used=true;expiry.cancel(false);}
            cancellation.close();
        }
    }
    static final class Identity {
        final String model,device,fingerprint;final int sdk;
        Identity(String model,String device,String fingerprint,int sdk){
            this.model=Objects.requireNonNull(model);this.device=Objects.requireNonNull(device);
            this.fingerprint=Objects.requireNonNull(fingerprint);this.sdk=sdk;
        }
    }
    static final class Inventory {
        final Identity identity;final Set<String> all,disabled,system;
        Inventory(Identity identity,Set<String> all,Set<String> disabled,Set<String> system){
            this.identity=identity;this.all=Collections.unmodifiableSet(all);
            this.disabled=Collections.unmodifiableSet(disabled);this.system=Collections.unmodifiableSet(system);
        }
        // Advisory only. No mutation method exists, even for this exact profile.
        Set<String> reviewCandidates(){
            Set<String> result=new TreeSet<>();
            if(Afmu0Profile.exact(identity))for(String pkg:all)
                if(system.contains(pkg)&&!disabled.contains(pkg)&&Afmu0Profile.optional(pkg))result.add(pkg);
            return result;
        }
    }
    static Set<String> packages(String output)throws IOException{
        Set<String> result=new TreeSet<>();
        if(output.isEmpty())return result;
        for(String line:output.split("\\r?\\n")){
            require(line.matches("package:[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*")&&line.length()<250,"Invalid package inventory");
            require(result.add(line.substring(8))&&result.size()<=5000,"Duplicate or excessive packages");
        }
        return result;
    }
    private enum Command {
        UID("id -u"),USER("am get-current-user"),SECURE("getprop ro.adb.secure"),PORT("getprop service.adb.tls.port"),GUID("getprop persist.adb.wifi.guid"),
        MODEL("getprop ro.product.model"),DEVICE("getprop ro.product.device"),
        FINGERPRINT("getprop ro.build.fingerprint"),SDK("getprop ro.build.version.sdk"),
        PACKAGES("pm list packages --user 0"),DISABLED("pm list packages -d --user 0"),
        SYSTEM("pm list packages -s --user 0");
        final String value;Command(String value){this.value=value;}
    }
    private static final class ReadOnly {
        final Socket s;int nextId=1;ReadOnly(Socket s){this.s=s;}
        String shell(Command command)throws IOException{
            int id=nextId++;send(s,OPEN,id,0,bytes("shell:"+command.value+"; printf '\\nLGT_EXIT:%s\\n' $?\0"));
            Packet p=read(s);require(p.cmd==OKAY&&p.a>0&&p.b==id,"Stream refused");
            int remote=p.a;ByteArrayOutputStream data=new ByteArrayOutputStream();
            long start=System.nanoTime();
            for(int n=0;n<128&&System.nanoTime()-start<15_000_000_000L;n++){
                p=read(s);require(p.a==remote&&p.b==id,"Unexpected stream");
                if(p.cmd==WRTE){
                    require(data.size()+p.data.length<=MAX_OUTPUT,"Inventory output exceeds bound");
                    data.write(p.data);send(s,OKAY,id,remote,new byte[0]);
                }else if(p.cmd==CLOSE){
                    send(s,CLOSE,id,remote,new byte[0]);
                    String raw=new String(data.toByteArray(),StandardCharsets.UTF_8);
                    String marker=raw.endsWith("\nLGT_EXIT:0\r\n")?"\nLGT_EXIT:0\r\n":"\nLGT_EXIT:0\n";
                    require(raw.endsWith(marker),"Read-only inventory failed");
                    return raw.substring(0,raw.length()-marker.length()).trim();
                }else throw new IOException("Unexpected stream packet");
            }
            throw new IOException("Inventory timed out");
        }
    }
    static final class Packet{
        final int cmd,a,b;final byte[] data;
        Packet(int cmd,int a,int b,byte[] data){this.cmd=cmd;this.a=a;this.b=b;this.data=data;}
    }
    static int checksum(byte[] b){int sum=0;for(byte data:b)sum+=data&255;return sum;}
    static void send(Socket s,int cmd,int a,int b,byte[] data)throws IOException{
        ByteBuffer h=ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(cmd).putInt(a).putInt(b).putInt(data.length).putInt(checksum(data)).putInt(cmd^-1);
        s.getOutputStream().write(h.array());s.getOutputStream().write(data);s.getOutputStream().flush();
    }
    static Packet read(Socket s)throws IOException{
        DataInputStream in=new DataInputStream(s.getInputStream());byte[] header=new byte[24];in.readFully(header);
        ByteBuffer h=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int cmd=h.getInt(),a=h.getInt(),b=h.getInt(),len=h.getInt(),checksum=h.getInt(),magic=h.getInt();
        require(magic==(cmd^-1)&&len>=0&&len<=MAX,"Malformed ADB packet");
        byte[] data=new byte[len];in.readFully(data);
        // API34 negotiates SKIP_CHECKSUM; zero is legitimate, otherwise verify.
        require(checksum==0||checksum==checksum(data),"Malformed checksum");
        return new Packet(cmd,a,b,data);
    }
}
