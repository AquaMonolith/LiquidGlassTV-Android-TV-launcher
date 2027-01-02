package com.liquidglasstv.localcast;

import android.app.Activity;
import android.os.*;
import android.graphics.*;
import android.net.*;
import android.content.Context;
import android.security.keystore.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

public final class MainActivity extends Activity {
    private LinearLayout pane;
    private TextView status;
    private ImageView image;
    private VideoView video;
    private File media;
    private Session session;
    private int generation;
    private final SecureRandom rng = new SecureRandom();
    private static final class Session {
        final String alias;
        final KeyStore ks;
        final Closeable protocol;
        Session(String a,KeyStore k,Closeable p){alias=a;ks=k;protocol=p;}
        void close(){try{protocol.close();}catch(Exception ignored){} if(ks!=null)try{ks.deleteEntry(alias);}catch(Exception ignored){}}
    }
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // pairing secret must not leak via screenshots
        // On process restart purge only this prototype's previous temporary media.
        File[] old=getCacheDir().listFiles((d,n)->n.startsWith("lgt-receive-"));
        if(old!=null)for(File f:old)f.delete();
        pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);pane.setPadding(dp(24),dp(16),dp(24),dp(16)); pane.setBackgroundColor(Color.rgb(12,21,33));
        TextView heading=new TextView(this);heading.setText("LiquidGlassTV Local Cast • 0.2-dev");heading.setTextSize(23);heading.setTextColor(Color.WHITE);pane.addView(heading);
        status=new TextView(this);status.setText("Локальная передача файла. Не AirPlay и не зеркалирование.\nПК — TLS с проверкой сертификата. Телефон — одноразовый зашифрованный QR-тест.");status.setTextColor(Color.WHITE);status.setTextSize(16);pane.addView(status);
        LinearLayout bar=new LinearLayout(this); Button start=new Button(this);start.setText("Приём с ПК");start.setOnClickListener(v->start());bar.addView(start);
        Button phone=new Button(this);phone.setText("Фото/видео с телефона • тест");phone.setOnClickListener(v->startPhone());bar.addView(phone);
        Button stop=new Button(this);stop.setText("Остановить");stop.setOnClickListener(v->stop("Приём остановлен"));bar.addView(stop);pane.addView(bar);
        image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);pane.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        video=new VideoView(this);video.setVisibility(View.GONE);pane.addView(video,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(pane);start.requestFocus();
    }
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private InetAddress localAddress() throws Exception {
        ConnectivityManager cm=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);
        Network nw=cm.getActiveNetwork();
        if(nw==null)throw new IOException("No active LAN");
        NetworkCapabilities c=cm.getNetworkCapabilities(nw);
        if(c==null || c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
           !(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))
            throw new IOException("Not LAN");
        LinkProperties lp=cm.getLinkProperties(nw);
        if(lp!=null) for(LinkAddress a:lp.getLinkAddresses()) if(CastProtocol.privateV4(a.getAddress())) return a.getAddress();
        throw new IOException("No LAN address");
    }
    private void start() {
        stop("Подготовка локального подключения…");
        final int id=generation;
        new Thread(()->{
            Session s=null; String alias=null; KeyStore ks=null;
            try{
                // TLS private key stays in AndroidKeyStore and is unique per visible session.
                InetAddress address=localAddress(); alias="lgt.cast."+UUID.randomUUID();
                ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
                // Remove this app's expired one-hour certificates left by a killed process.
                for(Enumeration<String> names=ks.aliases();names.hasMoreElements();) {
                    String stale=names.nextElement();
                    if(!stale.startsWith("lgt.cast."))continue;
                    java.security.cert.Certificate old=ks.getCertificate(stale);
                    if(old instanceof X509Certificate && ((X509Certificate)old).getNotAfter().before(new Date()))ks.deleteEntry(stale);
                }
                KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore");
                // TLS signs the handshake digest using the ephemeral non-exportable key;
                // AndroidKeyStore must permit NONEwithECDSA in addition to certificate digests.
                gen.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                    .setCertificateSubject(new javax.security.auth.x500.X500Principal("CN=LiquidGlassTV Local Cast"))
                    .setCertificateNotBefore(new Date(System.currentTimeMillis()-60000))
                    .setCertificateNotAfter(new Date(System.currentTimeMillis()+3600000)).build());
                gen.generateKeyPair();
                final PrivateKey key=(PrivateKey)ks.getKey(alias,null);
                final X509Certificate certificate=(X509Certificate)ks.getCertificate(alias);
                X509ExtendedKeyManager km=new X509ExtendedKeyManager(){
                    public String chooseServerAlias(String type,java.security.Principal[] issuers,Socket so){return (type.equals("EC")||type.startsWith("ECDSA"))?"local":null;}
                    public String chooseEngineServerAlias(String type,java.security.Principal[] issuers,SSLEngine e){return chooseServerAlias(type,issuers,null);}
                    public String[] getServerAliases(String type,java.security.Principal[] issuers){return (type.equals("EC")||type.startsWith("ECDSA"))?new String[]{"local"}:null;}
                    public String chooseClientAlias(String[] t,java.security.Principal[] i,Socket s){return null;}
                    public String[] getClientAliases(String t,java.security.Principal[] i){return null;}
                    public X509Certificate[] getCertificateChain(String a){return "local".equals(a)?new X509Certificate[]{certificate}:null;}
                    public PrivateKey getPrivateKey(String a){return "local".equals(a)?key:null;}
                };
                SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(new KeyManager[]{km},null,rng);
                byte[] token=new byte[32];rng.nextBytes(token);
                CastProtocol p=new CastProtocol(ssl,address,token,getCacheDir(),120000,new CastProtocol.Listener(){
                    public void received(File f,int kind){runOnUiThread(()->{if(id==generation)show(f,kind);else f.delete();});}
                    public void failed(String reason){runOnUiThread(()->{if(id==generation)stop(reason);});}
                });
                s=new Session(alias,ks,p);final Session ready=s;
                String certPin=hex(MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
                String qr="lgtcast://pair?v=1&host="+address.getHostAddress()+"&port="+p.port()+"&pin="+certPin+"&token="+hex(token);
                Arrays.fill(token,(byte)0);
                final Bitmap bm=qr(qr);
                runOnUiThread(()->{
                    if(id!=generation || isFinishing()){ready.close();return;}
                    session=ready; image.setImageBitmap(bm);
                    status.setText("Ожидание 120 секунд • только один файл\nОтсканируйте QR в совместимом клиенте Local Cast.");
                });
                p.serve();
            }catch(Exception e){
                if(s==null && ks!=null && alias!=null)try{ks.deleteEntry(alias);}catch(Exception ignored){}
                runOnUiThread(()->{if(id==generation)stop("Не удалось запустить локальный TLS-приёмник. Проверьте подключение по Wi-Fi/ Ethernet.");});
            }finally {if(s!=null)s.close();}
        },"LgtLocalCast").start();
    }
    private void startPhone() {
        stop("Подготовка локального подключения…");
        final int id=generation;
        new Thread(()->{
            Session s=null;byte[] secret=new byte[32],sid=new byte[16];
            try{
                InetAddress address=localAddress();rng.nextBytes(secret);rng.nextBytes(sid);
                PhoneCastProtocol p=new PhoneCastProtocol(address,sid,secret,getCacheDir(),120000,new CastProtocol.Listener(){
                    public void received(File f,int kind){runOnUiThread(()->{if(id==generation)show(f,kind);else f.delete();});}
                    public void failed(String reason){runOnUiThread(()->{if(id==generation)stop(reason);});}
                });
                s=new Session(null,null,p);final Session ready=s;
                final Bitmap bm=qr(PhoneCastProtocol.WEB+"#v=1&h="+address.getHostAddress()+"&p="+p.port()+"&s="+hex(sid)+"&k="+hex(secret));
                Arrays.fill(secret,(byte)0);Arrays.fill(sid,(byte)0);
                runOnUiThread(()->{
                    if(id!=generation||isFinishing()){ready.close();return;}
                    session=ready;image.setImageBitmap(bm);
                    status.setText("120 секунд • один файл. Отсканируйте QR камерой телефона.\nТестовый HTTPS-отправитель должен быть предварительно развёрнут; не AirPlay.");
                });
                p.serve();
            }catch(Exception e){runOnUiThread(()->{if(id==generation)stop("Не удалось запустить локальный QR-тест.");});}
            finally{Arrays.fill(secret,(byte)0);Arrays.fill(sid,(byte)0);if(s!=null)s.close();}
        },"LgtPhoneCast").start();
    }
    private void show(File f,int kind) {
        if(isFinishing()){f.delete();return;}
        image.setImageDrawable(null);media=f;
        if(kind==CastProtocol.MP4){
            video.setVisibility(View.VISIBLE);image.setVisibility(View.GONE);
            video.setOnErrorListener((mp,w,e)->{stop("Файл не поддерживается телевизором");return true;});
            video.setOnCompletionListener(mp->stop("Воспроизведение завершено"));
            video.setVideoPath(f.getAbsolutePath());video.start();status.setText("Получено видео");return;
        }
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);
        if(o.outWidth<=0||o.outHeight<=0||o.outWidth>12000||o.outHeight>12000){stop("Неподдерживаемое изображение");return;}
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while((long)Math.ceil((double)o.outWidth/o.inSampleSize)*Math.ceil((double)o.outHeight/o.inSampleSize)>4000000)o.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);
        if(b==null){stop("Неподдерживаемое изображение");return;}
        image.setImageBitmap(b);status.setText("Получено изображение");
    }
    private void stop(String text) {
        generation++;
        Session s=session;session=null;if(s!=null)s.close();
        video.stopPlayback();video.setVisibility(View.GONE);image.setVisibility(View.VISIBLE);image.setImageDrawable(null);
        if(media!=null){media.delete();media=null;}
        status.setText(text);
    }
    @Override protected void onStop(){stop("Приём остановлен");super.onStop();}
    @Override protected void onDestroy(){stop("Приём остановлен");super.onDestroy();}
    static String hex(byte[] b){StringBuilder s=new StringBuilder(2*b.length);for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    private Bitmap qr(String data) throws WriterException {
        BitMatrix m=new QRCodeWriter().encode(data,BarcodeFormat.QR_CODE,512,512);
        Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
        int[] pixels=new int[512*512];for(int y=0;y<512;y++)for(int x=0;x<512;x++)pixels[y*512+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
        b.setPixels(pixels,0,512,0,0,512,512);return b;
    }
}
