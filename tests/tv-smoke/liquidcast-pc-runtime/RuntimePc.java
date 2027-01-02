package com.liquidglasstv.liquidcastpcruntime;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.security.keystore.KeyInfo;
import android.security.keystore.KeyProperties;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.*;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import javax.crypto.*;
import javax.crypto.spec.*;
import javax.net.ssl.*;

public final class RuntimePc extends Instrumentation {
    private Activity activity;
    private ImageView image;
    private VideoView video;
    private TextView status;
    private Button pc,stop;
    private String stage="bootstrap";
    private int checks=0;
    private static final String TARGET="com.liquidglasstv.launcher";
    @Override public void onCreate(Bundle a){super.onCreate(a);start();}
    private void report(String label){Bundle b=new Bundle();b.putString("stream","PASS "+label+"\n");sendStatus(0,b);checks++;}
    private static void require(boolean b,String label){if(!b)throw new AssertionError(label);}
    private void waitFor(BooleanSupplier c,long millis,String label)throws Exception{
        long end=SystemClock.elapsedRealtime()+millis;while(SystemClock.elapsedRealtime()<end){if(c.getAsBoolean())return;Thread.sleep(100);}throw new AssertionError(label);
    }
    private boolean ui(BooleanSupplier c){AtomicBoolean r=new AtomicBoolean();runOnMainSync(()->r.set(c.getAsBoolean()));return r.get();}
    private void click(Button b){runOnMainSync(()->require(b.performClick(),"button"));}
    private String label(String name){int id=getTargetContext().getResources().getIdentifier(name,"string",TARGET);require(id!=0,"resource");return getTargetContext().getString(id);}
    private void walk(View v){
        if(v instanceof Button){Button b=(Button)v;String t=b.getText().toString();if(t.equals(label("liquidcast_pc_start")))pc=b;if(t.equals(label("liquidcast_pc_stop")))stop=b;}
        else if(v instanceof TextView){TextView t=(TextView)v;if(t.getText().toString().equals(label("liquidcast_pc_intro")))status=t;}
        else if(v instanceof ImageView)image=(ImageView)v;else if(v instanceof VideoView)video=(VideoView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)walk(g.getChildAt(i));}
    }
    private String qr(Button b,String text)throws Exception{
        click(b);waitFor(()->ui(()->status.getText().toString().contains(text)&&image.getDrawable() instanceof BitmapDrawable),15000,"QR not ready");
        AtomicReference<Bitmap> bm=new AtomicReference<>();runOnMainSync(()->bm.set(((BitmapDrawable)image.getDrawable()).getBitmap()));
        Bitmap m=bm.get();int w=m.getWidth(),h=m.getHeight();int[] px=new int[w*h];m.getPixels(px,0,w,0,0,w,h);
        return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,px)))).getText();
    }
    private static byte[] unhex(String s,int len){require(s!=null&&s.length()==len*2&&s.matches("[a-f0-9]+"),"hex");byte[] out=new byte[len];for(int i=0;i<len;i++)out[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);return out;}
    private static String hex(byte[] v){StringBuilder s=new StringBuilder(v.length*2);for(byte b:v)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    private static String b64(byte[] b){return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    private static boolean privateV4(String h)throws Exception{
        if(h==null||!h.matches("[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+"))return false;
        byte[] a=InetAddress.getByName(h).getAddress();if(a.length!=4)return false;int x=a[0]&255,y=a[1]&255;
        return x==10||x==172&&y>=16&&y<=31||x==192&&y==168;
    }
    private byte[] fixture(String filename)throws IOException{
        try(InputStream in=getContext().getAssets().open(filename);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();
        }
    }
    private void sendPc(String qr,int kind,byte[] payload,boolean wrongPin)throws Exception{
        Uri u=Uri.parse(qr);require("lgtcast".equals(u.getScheme())&&"pair".equals(u.getAuthority())&&"1".equals(u.getQueryParameter("v")),"PC QR");
        String host=u.getQueryParameter("host");int port=Integer.parseInt(u.getQueryParameter("port"));require(privateV4(host)&&port>=1024&&port<=65535,"private endpoint");
        byte[] pin=unhex(u.getQueryParameter("pin"),32),secret=unhex(u.getQueryParameter("token"),32);
        if(wrongPin)pin[0]^=1;
        SSLContext ctx=SSLContext.getInstance("TLS");AtomicBoolean pinned=new AtomicBoolean(),pinRejected=new AtomicBoolean();
        ctx.init(null,new TrustManager[]{new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] chain,String t)throws CertificateException{throw new CertificateException("client auth");}
            public void checkServerTrusted(X509Certificate[] chain,String t)throws CertificateException{
                try{if(chain==null||chain.length!=1)throw new CertificateException("chain");if(!MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded()),pin)){pinRejected.set(true);throw new CertificateException("pin mismatch");}chain[0].checkValidity();pinned.set(true);}
                catch(GeneralSecurityException e){throw new CertificateException("pin validation",e);}
            }
        }},new SecureRandom());
        try(Socket raw=new Socket()){
            raw.connect(new InetSocketAddress(host,port),5000);
            try(SSLSocket c=(SSLSocket)ctx.getSocketFactory().createSocket(raw,host,port,true)){
                c.setSoTimeout(12000);c.startHandshake();require(!wrongPin&&pinned.get(),"certificate checked before token");
                OutputStream out=c.getOutputStream();InputStream in=c.getInputStream();out.write("LGCAST01".getBytes(StandardCharsets.US_ASCII));out.write(secret);out.flush();
                require(in.read()==1,"token rejected");out.write(kind);out.write(ByteBuffer.allocate(8).putLong(payload.length).array());out.write(payload);out.flush();require(in.read()==2,"file rejected");
            }
        }catch(SSLHandshakeException e){if(!(wrongPin&&pinRejected.get()&&!pinned.get()))throw e;}finally{Arrays.fill(secret,(byte)0);Arrays.fill(pin,(byte)0);}
    }
    private void checkImage()throws Exception{
        waitFor(()->ui(()->status.getText().toString().equals(label("liquidcast_pc_image"))&&image.getDrawable() instanceof BitmapDrawable),12000,"image decode");
        runOnMainSync(()->{Bitmap b=((BitmapDrawable)image.getDrawable()).getBitmap();require(b.getWidth()==320&&b.getHeight()==180,"image dimensions");int c=b.getPixel(100,80);require(Math.abs(Color.red(c)-104)<=4&&Math.abs(Color.green(c)-160)<=4&&Math.abs(Color.blue(c)-215)<=4,"image pixel");});
    }
    private boolean cacheEmpty(){File[] n=new File(getTargetContext().getCacheDir(),"liquidcast-pc").listFiles((d,x)->x.startsWith("lgt-receive-"));return n!=null&&n.length==0;}
    private void checkStop()throws Exception{click(stop);waitFor(()->ui(()->image.getDrawable()==null&&video.getVisibility()==View.GONE&&!video.isPlaying())&&cacheEmpty(),8000,"media cleanup");}
    private boolean keyGone(){try{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);for(Enumeration<String> n=ks.aliases();n.hasMoreElements();)if(n.nextElement().startsWith("lgt.cast.pc."))return false;return true;}catch(Exception e){return false;}}
    private void rawTlsSign()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        String chosen=null;for(Enumeration<String> n=ks.aliases();n.hasMoreElements();){String a=n.nextElement();if(a.startsWith("lgt.cast.pc.")){require(chosen==null,"multiple receiver keys");chosen=a;}}
        require(chosen!=null,"missing receiver key");PrivateKey k=(PrivateKey)ks.getKey(chosen,null);
        require(k.getEncoded()==null,"ephemeral private key exportable");
        KeyInfo info=KeyFactory.getInstance("EC","AndroidKeyStore").getKeySpec(k,KeyInfo.class);
        require(info.getPurposes()==KeyProperties.PURPOSE_SIGN&&Arrays.asList(info.getDigests()).contains(KeyProperties.DIGEST_NONE),"unexpected key authorization");
        byte[] digest=MessageDigest.getInstance("SHA-256").digest("synthetic TLS runtime check".getBytes(StandardCharsets.US_ASCII));
        Signature sig=Signature.getInstance("NONEwithECDSA");sig.initSign(k);sig.update(digest);byte[] bytes=sig.sign();
        try{Signature check=Signature.getInstance("NONEwithECDSA");check.initVerify(ks.getCertificate(chosen).getPublicKey());check.update(digest);require(check.verify(bytes),"raw ECDSA verification");}
        finally{Arrays.fill(digest,(byte)0);Arrays.fill(bytes,(byte)0);}
    }
    private void checkCache(byte[] expected)throws Exception{
        File[] f=new File(getTargetContext().getCacheDir(),"liquidcast-pc").listFiles((d,n)->n.startsWith("lgt-receive-"));
        require(f!=null&&f.length==1&&f[0].length()==expected.length,"cache file size/count");
        require(MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(expected),MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(f[0].toPath()))),"cache file content");
    }
    private String safeError(Throwable e){
        StringBuilder s=new StringBuilder(stage);
        for(int i=0;i<4&&e!=null;i++,e=e.getCause())s.append("/").append(e.getClass().getSimpleName());
        return s.toString();
    }
    private void runPc()throws Exception{
        stage="PC TLS raw key";String pngQr=qr(pc,label("liquidcast_pc_waiting"));rawTlsSign();report("AndroidKeyStore non-exportable raw ECDSA signing verified");
        stage="PC TLS image";byte[] png=fixture("fixture.png");
        sendPc(pngQr,2,png,true);report("Android wrong certificate pin rejected before token");sendPc(pngQr,2,png,false);checkImage();checkCache(png);report("AndroidKeyStore pinned TLS + PNG exact bytes/pixel/dimensions");
        stage="PC image cleanup";checkStop();waitFor(this::keyGone,5000,"TLS key cleanup");report("PC stop clears image, file and key");
        stage="PC TLS video";String videoQr=qr(pc,label("liquidcast_pc_waiting"));AtomicBoolean rendered=new AtomicBoolean();runOnMainSync(()->video.setOnInfoListener((m,w,e)->{if(w==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)rendered.set(true);return false;}));
        byte[] mp4=fixture("fixture.mp4");sendPc(videoQr,3,mp4,false);waitFor(()->rendered.get()&&ui(()->video.getVisibility()==View.VISIBLE&&video.isPlaying()&&video.getCurrentPosition()>0),15000,"video render-start and progress");checkCache(mp4);report("MediaPlayer video rendering start, advancement and exact bytes");
        stage="PC video cleanup";checkStop();waitFor(this::keyGone,5000,"video key cleanup");report("PC stop clears video, file and key");
    }
    private void testLifecycle()throws Exception{
        stage="leave pending receiver";qr(pc,label("liquidcast_pc_waiting"));
        runOnMainSync(()->activity.finish());
        waitFor(()->cacheEmpty()&&keyGone(),8000,"cleanup onStop");
        report("leaving pending embedded receiver clears its own key and cache");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();List<String> errors=new ArrayList<>();
        try{
            Intent intent=new Intent(Intent.ACTION_MAIN).setClassName(TARGET,"com.liquidglasstv.launcher.liquidcast.pc.PcCastActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=startActivitySync(intent);waitForIdleSync();runOnMainSync(()->{walk(activity.getWindow().getDecorView());require(pc!=null&&stop!=null&&image!=null&&video!=null&&status!=null,"UI controls");require((activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"FLAG_SECURE");});
            report("receiver controls and FLAG_SECURE");
            try{runPc();}catch(Throwable e){errors.add(safeError(e));stage="PC failure cleanup";checkStop();}
            try{testLifecycle();}catch(Throwable e){errors.add(safeError(e));}
        }catch(Throwable e){errors.add(safeError(e));}
        if(errors.isEmpty()&&checks==8){result.putString("stream","LGT_EMBEDDED_PC_PASS checks="+checks+"\n");finish(Activity.RESULT_OK,result);}
        else{result.putString("stream","LGT_EMBEDDED_PC_FAIL checks="+checks+" stages="+String.join(",",errors)+"\n");finish(Activity.RESULT_CANCELED,result);}
    }
}
