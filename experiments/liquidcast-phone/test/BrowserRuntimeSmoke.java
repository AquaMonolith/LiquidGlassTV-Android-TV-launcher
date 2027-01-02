package com.liquidglasstv.launcher.test;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.liquidglasstv.launcher.R;
import com.google.zxing.common.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Test-only QR exchange through private cache, relay through emulator NAT. No QR data in logs. */
public final class BrowserRuntimeSmoke extends Instrumentation {
    private Activity activity;
    private Button start,stop;
    private TextView status;
    private ImageView image;
    private VideoView video;
    private File cache,media;
    private int checks;
    private String stage="launch";
    public void onCreate(Bundle b){super.onCreate(b);start();}
    private void check(boolean yes,String msg){if(!yes)throw new AssertionError(msg);}
    private void report(String msg){Bundle b=new Bundle();b.putString("stream","PASS "+msg+"\n");sendStatus(0,b);checks++;}
    /** Propagate UI-test assertions to instrumentation instead of crashing the app main thread. */
    private void uiSync(Runnable action){
        AtomicReference<Throwable> failure=new AtomicReference<>();
        super.runOnMainSync(()->{try{action.run();}catch(Throwable e){failure.set(e);}});
        Throwable e=failure.get();
        if(e instanceof Error)throw (Error)e;
        if(e instanceof RuntimeException)throw (RuntimeException)e;
        if(e!=null)throw new RuntimeException(e);
    }
    private boolean ui(BooleanSupplier c){AtomicBoolean r=new AtomicBoolean();uiSync(()->r.set(c.getAsBoolean()));return r.get();}
    private void waitFor(BooleanSupplier c,long millis,String msg)throws Exception{
        long end=SystemClock.elapsedRealtime()+millis;while(SystemClock.elapsedRealtime()<end){if(c.getAsBoolean())return;Thread.sleep(100);}throw new IOException(msg);
    }
    private void controls(){
        start=activity.findViewById(R.id.liquidcast_phone_start_button);
        stop=activity.findViewById(R.id.liquidcast_phone_stop_button);
        status=activity.findViewById(R.id.liquidcast_phone_status);
        image=activity.findViewById(R.id.liquidcast_phone_image);
        video=activity.findViewById(R.id.liquidcast_phone_video);
    }
    private void click(Button b){uiSync(()->check(b.performClick(),"click"));}
    private String qr()throws Exception{
        click(start);waitFor(()->ui(()->status.getText().toString().startsWith("120 ")&&image.getDrawable() instanceof BitmapDrawable),15000,"QR ready");
        AtomicReference<Bitmap> ref=new AtomicReference<>();uiSync(()->ref.set(((BitmapDrawable)image.getDrawable()).getBitmap()));
        Bitmap m=ref.get();int w=m.getWidth(),h=m.getHeight(),px[]=new int[w*h];m.getPixels(px,0,w,0,0,w,h);
        return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,px)))).getText();
    }
    private static void copy(Socket from,Socket to){
        try{byte[] b=new byte[32768];InputStream in=from.getInputStream();OutputStream out=to.getOutputStream();int n;while((n=in.read(b))>=0){out.write(b,0,n);out.flush();}to.shutdownOutput();}
        catch(IOException ignored){}
    }
    /** adb forward maps host localhost to emulator localhost; relay sends to exact private target.
      * Browser sees real private destination and unmodified HTTP bytes, TLS remains fixture-trusted. */
    private static final class Relay implements Closeable {
        final ServerSocket server;
        final Thread worker;
        volatile Socket peer,target;
        Relay(String host,int port)throws IOException{
            server=new ServerSocket(0,2,InetAddress.getByName("127.0.0.1"));
            worker=new Thread(()->{
                try(Socket a=server.accept();Socket b=new Socket()){
                    peer=a;target=b;a.setSoTimeout(60000);b.setSoTimeout(60000);b.connect(new InetSocketAddress(host,port),5000);
                    Thread back=new Thread(()->copy(b,a),"browser-relay-response");back.start();copy(a,b);back.join(60000);
                }catch(Exception ignored){}
            },"browser-relay");worker.start();
        }
        public void close(){try{server.close();}catch(IOException ignored){}try{if(peer!=null)peer.close();}catch(IOException ignored){}try{if(target!=null)target.close();}catch(IOException ignored){}}
    }
    private Relay announce(int round)throws Exception{
        String raw=qr();Uri u=Uri.parse(raw);check("https".equals(u.getScheme())&&"localhost".equals(u.getHost())&&u.getPort()==18443&&"/cast-test-v2".equals(u.getPath()),"fixture sender origin");
        Uri q=Uri.parse("https://x/?"+u.getEncodedFragment());
        check("2".equals(q.getQueryParameter("v")),"QR capability version");
        String host=q.getQueryParameter("h");int port=Integer.parseInt(q.getQueryParameter("p"));
        byte[] address=InetAddress.getByName(host).getAddress();int a=address[0]&255,b=address[1]&255;
        check(address.length==4&&(a==10||a==192&&b==168||a==172&&b>=16&&b<=31),"RFC1918 endpoint");
        Relay relay=new Relay(host,port);
        File tmp=new File(cache,"phone-ci-"+round+".tmp"),ready=new File(cache,"phone-ci-"+round);
        try(OutputStream out=new FileOutputStream(tmp)){out.write((raw+"\n"+relay.server.getLocalPort()+"\n").getBytes(StandardCharsets.US_ASCII));}
        check(tmp.renameTo(ready),"announce QR");return relay;
    }
    private boolean empty(){File[] a=media.listFiles((d,n)->n.startsWith("lgt-receive-"));return a!=null&&a.length==0;}
    private void exact(String name)throws Exception{
        File[] a=media.listFiles((d,n)->n.startsWith("lgt-receive-"));check(a!=null&&a.length==1,"one private file");
        byte[] want;try(InputStream in=getContext().getAssets().open(name);ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[32768];int n;while((n=in.read(b))>=0)o.write(b,0,n);want=o.toByteArray();}
        byte[] got=java.nio.file.Files.readAllBytes(a[0].toPath());
        check(MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(want),MessageDigest.getInstance("SHA-256").digest(got)),"exact file bytes");
    }
    private void cleanup()throws Exception{click(stop);waitFor(()->ui(()->image.getDrawable()==null&&video.getVisibility()==View.GONE&&!video.isPlaying())&&empty(),8000,"media cleanup");}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            cache=getTargetContext().getCacheDir();media=new File(cache,"liquidcast-phone");
            Intent intent=new Intent(Intent.ACTION_MAIN).setClassName("com.liquidglasstv.launcher","com.liquidglasstv.launcher.liquidcast.pc.PhoneCastActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=startActivitySync(intent);waitForIdleSync();
            uiSync(()->{controls();check(start!=null&&stop!=null&&status!=null&&image!=null&&video!=null,"UI controls");check((activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"secure QR");});
            report("integrated phone receiver controls and FLAG_SECURE");
            stage="PNG";
            try(Relay relay=announce(1)){
                waitFor(()->ui(()->(status.getText().toString().equals("Image received.")||status.getText().toString().equals("Получено изображение."))&&image.getDrawable() instanceof BitmapDrawable),100000,"PNG receive");
                exact("fixture.png");uiSync(()->{Bitmap b=((BitmapDrawable)image.getDrawable()).getBitmap();check(b.getWidth()==320&&b.getHeight()==180,"PNG dimensions");check(b.getPixel(100,80)==Color.rgb(104,160,215),"PNG pixel");});
                report("browser ciphertext received on Android private listener, exact PNG bytes/pixel/dimensions");
            }
            cleanup();report("Stop removes private file and image");
            stage="MP4";
            AtomicBoolean rendered=new AtomicBoolean();
            uiSync(()->video.setOnInfoListener((mp,w,e)->{if(w==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)rendered.set(true);return false;}));
            try(Relay relay=announce(2)){
                waitFor(()->rendered.get()&&ui(()->video.getVisibility()==View.VISIBLE&&video.isPlaying()&&video.getCurrentPosition()>200),100000,"MP4 render/time");
                exact("fixture.mp4");report("browser MP4 exact bytes, Android MediaPlayer rendered and position advanced");
            }
            cleanup();report("Stop removes private video and file");
            stage="HEIC";
            try(Relay relay=announce(3)){
                waitFor(()->ui(()->(status.getText().toString().equals("Image received.")||status.getText().toString().equals("Получено изображение."))&&image.getDrawable() instanceof BitmapDrawable),100000,"HEIC decode");
                exact("fixture.heic");uiSync(()->{Bitmap b=((BitmapDrawable)image.getDrawable()).getBitmap();check(b.getWidth()==320&&b.getHeight()==180,"HEIC dimensions");int px=b.getPixel(100,80);check(Math.abs(Color.red(px)-104)<20&&Math.abs(Color.green(px)-160)<20&&Math.abs(Color.blue(px)-215)<20,"HEIC pixel");});
                report("browser HEIC exact bytes, Android ImageDecoder dimensions/pixel");
            }
            cleanup();report("Stop removes private HEIC and image");
            stage="MOV";rendered.set(false);
            uiSync(()->video.setOnInfoListener((mp,w,e)->{if(w==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)rendered.set(true);return false;}));
            try(Relay relay=announce(4)){
                waitFor(()->rendered.get()&&ui(()->video.getVisibility()==View.VISIBLE&&video.isPlaying()&&video.getCurrentPosition()>200),100000,"MOV render/time");
                exact("fixture.mov");report("browser QuickTime MOV exact bytes, Android MediaPlayer rendered and position advanced");
            }
            cleanup();report("Stop removes private MOV and file");
            stage="exit";uiSync(()->activity.finish());waitFor(this::empty,8000,"exit cleanup");report("exit retains no private media");
            result.putString("stream","PHONE_BROWSER_ANDROID_PASS checks="+checks+"\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){String m=e.getMessage();String detail=java.util.Arrays.asList("UI controls","secure QR","QR ready","fixture sender origin","QR capability version","RFC1918 endpoint","announce QR","exact file bytes","one private file","PNG receive","PNG dimensions","PNG pixel","MP4 render/time","media cleanup","HEIC decode","HEIC dimensions","HEIC pixel","MOV render/time","exit cleanup").contains(m)?m:"redacted";result.putString("stream","PHONE_BROWSER_ANDROID_FAIL stage="+stage+" type="+e.getClass().getSimpleName()+" detail="+detail+"\n");finish(Activity.RESULT_CANCELED,result);}
        finally{if(cache!=null)for(int i=1;i<=4;i++){new File(cache,"phone-ci-"+i).delete();new File(cache,"phone-ci-"+i+".tmp").delete();}}
    }
}
