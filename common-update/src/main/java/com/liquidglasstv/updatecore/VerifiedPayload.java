package com.liquidglasstv.updatecore;

import android.os.SystemClock;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;

/** HTTPS-only bounded release asset download; caller checks exact package and signer before install. */
public final class VerifiedPayload {
    public interface Listener { boolean cancelled(); void percent(int progress); }
    private VerifiedPayload() {}
    public static boolean download(String url, String sha, long size, File dest, Listener listener) throws IOException {
        if (!BridgeContract.validDigest(sha) || size <= 0L || size > BridgeContract.MAX_BYTES) return false;
        long deadline=SystemClock.elapsedRealtime()+180000L;
        File part=new File(dest.getAbsolutePath()+".part");
        dest.delete(); part.delete();
        HttpsURLConnection conn=null;
        try {
            URL current=new URL(url);
            for (int tries=0; tries<5;tries++) {
                if (!allowed(current) || listener.cancelled()) return false;
                conn=(HttpsURLConnection)current.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(10000);conn.setReadTimeout(20000);
                conn.setRequestProperty("Accept","application/octet-stream");
                int response=conn.getResponseCode();
                if (response>=300 && response<400) {
                    String target=conn.getHeaderField("Location");conn.disconnect();conn=null;
                    if(target==null)return false;
                    current=new URL(current,target);continue;
                }
                if(response!=200)return false;
                long declared=conn.getContentLengthLong();
                if(declared>0L && declared!=size)return false;
                long total=0L;int last=-1;
                try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(part)){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))>0){
                        if(listener.cancelled() || SystemClock.elapsedRealtime()>deadline)return false;
                        total+=n;if(total>size)return false;
                        out.write(buf,0,n);
                        int pct=(int)(total*100/size);
                        if(pct!=last){last=pct;listener.percent(pct);}
                    }
                    out.getFD().sync();
                }
                if(total!=size || listener.cancelled() || !TrustedPackage.matchesSha(part,sha))return false;
                return part.renameTo(dest);
            }
            return false;
        } finally {
            if(conn!=null)conn.disconnect();
            part.delete();
        }
    }
    private static boolean allowed(URL url) {
        String host=url.getHost().toLowerCase(java.util.Locale.ROOT);
        return "https".equals(url.getProtocol()) && (url.getPort()==-1 || url.getPort()==443)
            && url.getUserInfo()==null && ("github.com".equals(host)
            || "release-assets.githubusercontent.com".equals(host) || "objects.githubusercontent.com".equals(host));
    }
}
