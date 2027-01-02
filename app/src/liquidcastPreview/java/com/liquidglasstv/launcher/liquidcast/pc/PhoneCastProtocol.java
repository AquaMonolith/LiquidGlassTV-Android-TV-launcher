package com.liquidglasstv.launcher.liquidcast.pc;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/**
 * One-shot encrypted browser media handoff. HTTP is a transport for ciphertext only.
 * The QR's secret authenticates the exact receiving session and address; HTTP responses
 * are not trusted as proof of success. The phone checks the TV display independently.
 */
final class PhoneCastProtocol implements Closeable {
    static final int MAX_IMAGE = 4 * 1024 * 1024;
    static final int MAX_VIDEO = 8 * 1024 * 1024;
    static final int MAX_BODY = ((MAX_VIDEO + 1 + 16 + 2) / 3) * 4 + 128;
    static final String WEB = "https://studio-preview-production-67765e7d.up.railway.app/cast-test-v2";
    static final byte[] INFO = "LGT-BROWSER-CAST-v1".getBytes(StandardCharsets.US_ASCII);
    static final byte[] OK = ("<!doctype html><html lang=ru><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Local Cast</title><h1>Проверьте телевизор</h1><p>Только экран ТВ подтверждает получение.</p></html>").getBytes(StandardCharsets.UTF_8);
    static final byte[] FAIL = "Проверьте телевизор. Передача не подтверждена.".getBytes(StandardCharsets.UTF_8);
    private final ServerSocket server;
    private final byte[] sid, key;
    private final File dir;
    private final String authority, origin;
    private final java.util.function.Predicate<InetAddress> allowed;
    private final long expires;
    private final CastProtocol.Listener listener;
    private volatile boolean closed;
    private volatile Socket client;
    private volatile boolean consumed;

    PhoneCastProtocol(InetAddress bind, byte[] sid, byte[] secret, File dir, long sessionMillis,
                      CastProtocol.Listener listener) throws Exception {
        this(bind,sid,secret,dir,sessionMillis,listener,CastProtocol::privateV4,new URI(WEB).getScheme()+"://"+new URI(WEB).getAuthority());
    }
    // Fixture-only injection; production uses current private IPv4 and fixed sender origin.
    PhoneCastProtocol(InetAddress bind, byte[] sid, byte[] secret, File dir, long sessionMillis,
                      CastProtocol.Listener listener, java.util.function.Predicate<InetAddress> allowed, String origin) throws Exception {
        if (sid.length!=16 || secret.length!=32 || !allowed.test(bind) || sessionMillis<=0 || sessionMillis>120000 ||
            !origin.startsWith("https://") || !origin.equals(new URI(origin).getScheme()+"://"+new URI(origin).getAuthority()))
            throw new IllegalArgumentException("Invalid session");
        this.allowed=allowed; this.sid=sid.clone(); this.dir=dir; this.listener=listener; this.origin=origin;
        key=derive(secret,sid);
        expires=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(sessionMillis);
        server=new ServerSocket();
        try { server.bind(new InetSocketAddress(bind,0),2); }
        catch(IOException|RuntimeException e){Arrays.fill(key,(byte)0);server.close();throw e;}
        authority=bind.getHostAddress()+":"+server.getLocalPort();
    }
    int port(){return server.getLocalPort();}
    String authority(){return authority;}
    static byte[] derive(byte[] secret,byte[] sid)throws GeneralSecurityException {
        Mac m=Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(sid,"HmacSHA256"));
        byte[] prk=m.doFinal(secret);
        try {
            m.init(new SecretKeySpec(prk,"HmacSHA256"));
            m.update(INFO);m.update((byte)1);return m.doFinal();
        }finally{Arrays.fill(prk,(byte)0);}
    }
    private static String hex(byte[] bytes){
        char[] alphabet="0123456789abcdef".toCharArray(); char[] chars=new char[bytes.length*2];
        for(int i=0;i<bytes.length;i++){int x=bytes[i]&255;chars[2*i]=alphabet[x>>>4];chars[2*i+1]=alphabet[x&15];}
        return new String(chars);
    }
    private byte[] aad(){return ("LGCAST02\n"+hex(sid)+"\n"+authority+"\n"+origin).getBytes(StandardCharsets.US_ASCII);}
    private int remain(long end)throws IOException {
        long ms=TimeUnit.NANOSECONDS.toMillis(end-System.nanoTime());
        if(closed||ms<=0)throw new InterruptedIOException("Expired");
        return (int)Math.max(1,Math.min(ms,5000));
    }
    private String line(Socket s,InputStream in,long end,int cap)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        while(out.size()<=cap){
            s.setSoTimeout(remain(end));int c=in.read();
            if(c==-1)throw new EOFException();
            if(c==13){s.setSoTimeout(remain(end));if(in.read()!=10)throw new IOException("Invalid line ending");return out.toString("US-ASCII");}
            if(c<32||c>126)throw new IOException("Invalid header");
            out.write(c);
        }
        throw new IOException("Header too large");
    }
    private static int contentLength(String raw)throws IOException{
        if(raw==null||!raw.matches("[1-9][0-9]{0,7}"))throw new IOException("Length required");
        int n=Integer.parseInt(raw);if(n>MAX_BODY||n<95)throw new IOException("Length limit");return n;
    }
    private int headers(Socket s,InputStream in,long end)throws IOException {
        if(!"POST /receive HTTP/1.1".equals(line(s,in,end,100)))throw new IOException("Method");
        Map<String,String> h=new HashMap<>();int total=0;
        for(int i=0;i<36;i++){
            String l=line(s,in,end,4096); total+=l.length()+2;
            if(total>8192)throw new IOException("Header limit");
            if(l.isEmpty()){
                if(!authority.equals(h.get("host")) || h.containsKey("transfer-encoding") || h.containsKey("expect") ||
                        !"application/x-www-form-urlencoded".equalsIgnoreCase(h.get("content-type")))throw new IOException("Invalid headers");
                // HTTPS->HTTP navigation can strip Origin or send "null". Neither is authentication.
                String o=h.get("origin");if(o!=null && !"null".equals(o) && !origin.equals(o))throw new IOException("Unexpected origin");
                return contentLength(h.get("content-length"));
            }
            int p=l.indexOf(':');if(p<1)throw new IOException("Invalid header");
            String name=l.substring(0,p).toLowerCase(Locale.ROOT);String value=l.substring(p+1).trim();
            if(!name.matches("[a-z0-9-]{1,64}")||h.put(name,value)!=null)throw new IOException("Duplicate header");
        }
        throw new IOException("Header count");
    }
    private byte[] body(Socket s,InputStream in,int length,long end)throws IOException{
        byte[] result=new byte[length];int p=0;
        try{
            while(p<length){s.setSoTimeout(remain(end));int n=in.read(result,p,length-p);if(n<0)throw new EOFException();if(n>0)p+=n;}
            return result;
        }catch(IOException e){Arrays.fill(result,(byte)0);throw e;}
    }
    private static boolean prefix(byte[] b,int offset,String expected){
        if(offset<0||b.length-offset<expected.length())return false;
        int mismatch=0;for(int i=0;i<expected.length();i++)mismatch|=b[offset+i]^expected.charAt(i);return mismatch==0;
    }
    private static boolean b64(byte[] b,int offset,int length){
        if(length%4==1||offset<0||b.length-offset<length)return false;
        for(int i=offset;i<offset+length;i++){int x=b[i];if(!((x>='A'&&x<='Z')||(x>='a'&&x<='z')||(x>='0'&&x<='9')||x=='-'||x=='_'))return false;}
        return true;
    }
    private byte[] authenticate(byte[] b)throws GeneralSecurityException,IOException{
        // Exactly three form fields; no URL escaping or arbitrary parameters accepted.
        final String p="s="+hex(sid)+"&n="; final int no=p.length(), co=no+16+3;
        if(!prefix(b,0,p)||!prefix(b,no+16,"&c=")||!b64(b,no,16)||!b64(b,co,b.length-co))throw new IOException("Invalid envelope");
        ByteBuffer nonceBuf=Base64.getUrlDecoder().decode(ByteBuffer.wrap(b,no,16));
        byte[] nonce=new byte[nonceBuf.remaining()];nonceBuf.get(nonce);
        ByteBuffer ct=Base64.getUrlDecoder().decode(ByteBuffer.wrap(b,co,b.length-co));
        byte[] cipherText=new byte[ct.remaining()];ct.get(cipherText);
        try{
            if(nonce.length!=12||cipherText.length<29||cipherText.length>MAX_VIDEO+17)throw new IOException("Ciphertext limit");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(aad());
            byte[] clear=cipher.doFinal(cipherText);
            consumed=true;Arrays.fill(key,(byte)0);
            return clear;
        }finally{Arrays.fill(nonce,(byte)0);Arrays.fill(cipherText,(byte)0);if(ct.hasArray())Arrays.fill(ct.array(),(byte)0);}
    }
    private void reply(Socket socket,boolean accepted)throws IOException {
        byte[] data=accepted?OK:FAIL;
        String header="HTTP/1.1 "+(accepted?"200 OK":"400 Bad Request")+"\r\nContent-Type: "+(accepted?"text/html":"text/plain")+"; charset=utf-8\r\nContent-Length: "+data.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nContent-Security-Policy: default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'\r\n\r\n";
        socket.getOutputStream().write(header.getBytes(StandardCharsets.US_ASCII));socket.getOutputStream().write(data);socket.getOutputStream().flush();
    }
    void serve(){
        ScheduledExecutorService watch=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"LgtPhoneCastDeadline");t.setDaemon(true);return t;});
        watch.schedule(this::close,Math.max(0,expires-System.nanoTime()),TimeUnit.NANOSECONDS);
        String failure="Время подключения истекло";
        try{
            for(int attempt=0;attempt<4&&!closed&&!consumed;){
                try{
                    server.setSoTimeout(remain(expires));
                    Socket s=server.accept();attempt++;client=s;
                    File file=null;byte[] body=null,clear=null;
                    try(Socket c=s){
                        if(closed||!allowed.test(c.getInetAddress()))continue;
                        try{
                            long authEnd=Math.min(expires,System.nanoTime()+TimeUnit.SECONDS.toNanos(8));
                            InputStream in=new BufferedInputStream(c.getInputStream());
                            int len=headers(c,in,authEnd);
                            long bodyEnd=Math.min(expires,System.nanoTime()+TimeUnit.SECONDS.toNanos(45));
                            body=body(c,in,len,bodyEnd);clear=authenticate(body);
                            Arrays.fill(body,(byte)0);body=null;
                            int kind=clear[0]&255, size=clear.length-1;
                            if(kind<PhoneMediaKind.JPEG||kind>PhoneMediaKind.MOV||size<12||size>(PhoneMediaKind.video(kind)?MAX_VIDEO:MAX_IMAGE)||
                                    PhoneMediaKind.detect(clear,1,size)!=kind)throw new IOException("Media format");
                            if(closed)throw new IOException("Cancelled");
                            file=File.createTempFile("lgt-receive-",PhoneMediaKind.extension(kind),dir);
                            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){out.write(clear,1,size);}
                            if(closed)throw new IOException("Cancelled");
                        }catch(IOException|GeneralSecurityException|IllegalArgumentException e){
                            failure=consumed?"Формат файла не поддерживается":"Проверка подключения не пройдена";
                            try{reply(c,false);}catch(IOException ignored){}continue;
                        }
                        // The local HTTP answer is never proof of successful decoding.
                        try{reply(c,true);}catch(IOException ignored){}
                        if(closed)throw new IOException("Cancelled");
                        listener.received(file,clear[0]&255);file=null;return;
                    }catch(IOException e){failure="Передача прервана";}
                    finally{client=null;if(file!=null)file.delete();if(body!=null)Arrays.fill(body,(byte)0);if(clear!=null)Arrays.fill(clear,(byte)0);}
                }catch(SocketTimeoutException ignored){}
            }
        }catch(IOException e){failure="Подключение завершено";}
        finally{close();watch.shutdownNow();}
        listener.failed(failure);
    }
    @Override public void close(){
        closed=true;try{server.close();}catch(IOException ignored){}
        Socket s=client;if(s!=null)try{s.close();}catch(IOException ignored){}
        Arrays.fill(key,(byte)0);
    }
}
