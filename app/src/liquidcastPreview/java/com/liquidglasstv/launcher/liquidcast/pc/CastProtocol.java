package com.liquidglasstv.launcher.liquidcast.pc;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.*;
import javax.net.ssl.*;

final class CastProtocol implements Closeable {
    static final byte[] MAGIC = "LGCAST01".getBytes(StandardCharsets.US_ASCII);
    static final int TOKEN_BYTES = 32, MAX_ATTEMPTS = 4;
    static final long MAX_IMAGE = 8 * 1024L * 1024L, MAX_VIDEO = 32 * 1024L * 1024L;
    static final int JPEG = 1, PNG = 2, MP4 = 3;
    interface Listener {
        /** On success caller owns the file. */
        void received(File f, int kind);
        void failed(String reason);
    }
    private final SSLServerSocket server;
    private final byte[] token;
    private final File dir;
    private final java.util.function.Predicate<InetAddress> allowed;
    private final Listener listener;
    private final long expires;
    private volatile boolean closed;
    private volatile SSLSocket client;

    CastProtocol(SSLContext ctx, InetAddress bind, byte[] secret, File dir, long sessionMillis, Listener listener) throws IOException {
        this(ctx,bind,secret,dir,sessionMillis,listener,CastProtocol::privateV4);
    }
    // Injectable local address policy lets tests use loopback without exposing a LAN socket.
    CastProtocol(SSLContext ctx, InetAddress bind, byte[] secret, File dir, long sessionMillis, Listener listener, java.util.function.Predicate<InetAddress> allowed) throws IOException {
        this.allowed=allowed;
        if (secret.length != TOKEN_BYTES || !allowed.test(bind) || sessionMillis <= 0 || sessionMillis > 120000)
            throw new IllegalArgumentException("Invalid local session");
        this.dir = dir; this.listener = listener; this.token = secret.clone();
        expires = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(sessionMillis);
        server = (SSLServerSocket)ctx.getServerSocketFactory().createServerSocket();
        try {
            String[] supported = server.getSupportedProtocols();
            server.setEnabledProtocols(Arrays.asList(supported).contains("TLSv1.3") ?
                new String[]{"TLSv1.3","TLSv1.2"} : new String[]{"TLSv1.2"});
            server.setNeedClientAuth(false);
            server.bind(new InetSocketAddress(bind, 0), 2);
        } catch (RuntimeException|IOException e) { server.close(); throw e; }
    }
    int port() { return server.getLocalPort(); }
    static boolean privateV4(InetAddress a) {
        byte[] b = a.getAddress();
        if (b.length != 4) return false;
        int x=b[0]&255,y=b[1]&255;
        return x==10 || (x==172 && y>=16 && y<=31) || (x==192 && y==168);
    }
    private int remaining(long end) throws IOException {
        long millis=TimeUnit.NANOSECONDS.toMillis(end-System.nanoTime());
        if (closed || millis <= 0) throw new InterruptedIOException("Session expired");
        return (int)Math.max(1,Math.min(millis,5000));
    }
    private void timedRead(SSLSocket s, InputStream in, byte[] buf, int limit, long end) throws IOException {
        int p=0;
        while (p<limit) {
            s.setSoTimeout(remaining(end));
            int n=in.read(buf,p,limit-p);
            if (n<0) throw new EOFException();
            if (n>0) p+=n;
        }
    }
    void serve() {
        // Absolute session watchdog also bounds a peer that drip-feeds TLS handshake bytes.
        ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"LgtCastDeadline");t.setDaemon(true);return t;});
        watchdog.schedule(this::close,Math.max(0,expires-System.nanoTime()),TimeUnit.NANOSECONDS);
        String fail="Не получен файл";
        boolean consumed=false;
        try {
            for (int attempt=0; attempt<MAX_ATTEMPTS && !closed; ) {
                try {
                    // Poll closure/deadline without counting an idle interval as a sender.
                    server.setSoTimeout(remaining(expires));
                    SSLSocket s=(SSLSocket) server.accept(); attempt++;
                    client=s;
                    File f=null;
                    try (SSLSocket conn=s) {
                        if (closed || !allowed.test(s.getInetAddress())) continue;
                        long authEnd=Math.min(expires,System.nanoTime()+TimeUnit.SECONDS.toNanos(8));
                        s.setSoTimeout(remaining(authEnd)); s.startHandshake();
                        InputStream in=s.getInputStream();
                        byte[] header=new byte[MAGIC.length+TOKEN_BYTES];
                        timedRead(s,in,header,header.length,authEnd);
                        boolean valid=MessageDigest.isEqual(MAGIC,Arrays.copyOfRange(header,0,MAGIC.length)) &&
                          MessageDigest.isEqual(token,Arrays.copyOfRange(header,MAGIC.length,header.length));
                        Arrays.fill(header,(byte)0);
                        if (!valid) { s.getOutputStream().write(0); continue; }
                        if (closed) throw new IOException("Cancelled");
                        consumed=true; Arrays.fill(token,(byte)0);
                        // Consume before body so no retry/replay of a partially received upload.
                        s.getOutputStream().write(1); s.getOutputStream().flush();
                        byte[] meta=new byte[9];
                        timedRead(s,in,meta,meta.length,authEnd);
                        int kind=meta[0]&255;
                        long len=java.nio.ByteBuffer.wrap(meta,1,8).getLong();
                        if (kind<JPEG || kind>MP4 || len<12 || len>(kind==MP4?MAX_VIDEO:MAX_IMAGE))
                            throw new IOException("Unsupported payload");
                        long transferEnd=Math.min(expires,System.nanoTime()+TimeUnit.SECONDS.toNanos(45));
                        final byte[] prefix=new byte[12];
                        timedRead(s,in,prefix,prefix.length,transferEnd);
                        if (!matches(kind,prefix)) throw new IOException("Invalid media signature");
                        f=File.createTempFile("lgt-receive-",kind==JPEG?".jpg":kind==PNG?".png":".mp4",dir);
                        try (OutputStream out=new BufferedOutputStream(new FileOutputStream(f))) {
                            out.write(prefix);
                            byte[] buf=new byte[32768]; long left=len-prefix.length;
                            while(left>0){ int n=(int)Math.min(left,buf.length); timedRead(s,in,buf,n,transferEnd);out.write(buf,0,n);left-=n; }
                        }
                        // No further messages accepted, even while the UI decodes.
                        s.getOutputStream().write(2); s.getOutputStream().flush();
                        if (closed) throw new IOException("Cancelled");
                        listener.received(f,kind); f=null; return;
                    } catch (IOException e) { fail=consumed?"Передача прервана или формат не поддерживается":"Проверка подключения не пройдена"; }
                    finally { client=null; if (f!=null) f.delete(); }
                    if(consumed) break;
                } catch (SocketTimeoutException ignored) {
                    if(System.nanoTime()>=expires){fail="Время подключения истекло";break;}
                }
            }
        } catch(IOException e) { fail="Подключение завершено"; }
        finally { close(); watchdog.shutdownNow(); }
        listener.failed(fail);
    }
    static boolean matches(int kind,byte[] b) {
        return b.length>=12 && (kind==JPEG && (b[0]&255)==255 && (b[1]&255)==216 && (b[2]&255)==255 ||
                kind==PNG && Arrays.equals(Arrays.copyOf(b,8),new byte[]{(byte)137,80,78,71,13,10,26,10}) ||
                kind==MP4 && b[4]=='f' && b[5]=='t' && b[6]=='y' && b[7]=='p' && java.nio.ByteBuffer.wrap(b,0,4).getInt()>=8);
    }
    public void close() {
        closed=true;
        try{server.close();}catch(IOException ignored){}
        SSLSocket s=client; if(s!=null) try{s.close();}catch(IOException ignored){}
        Arrays.fill(token,(byte)0);
    }
}
