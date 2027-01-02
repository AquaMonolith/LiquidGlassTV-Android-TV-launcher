package com.liquidglasstv.launcher.liquidcast.pc;

import com.liquidglasstv.launcher.BuildConfig;
import com.liquidglasstv.launcher.R;

import android.app.Activity;
import android.os.*;
import android.graphics.*;
import android.net.*;
import android.content.Context;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;

/** Preview-only local encrypted browser file handoff. No native mirroring. */
public final class PhoneCastActivity extends Activity {
    private LinearLayout pane;
    private TextView status;
    private ImageView image;
    private VideoView video;
    private File media;
    private PhoneCastProtocol session;
    private volatile int generation;
    private File receiveDirectory;
    private final SecureRandom rng = new SecureRandom();
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if(!BuildConfig.LIQUID_CAST_PREVIEW){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // pairing secret must not leak via screenshots
        // Private directory and alias prefix avoid touching any existing launcher files/keys.
        receiveDirectory=new File(getCacheDir(),"liquidcast-phone");
        if(!receiveDirectory.isDirectory()&&!receiveDirectory.mkdirs()){finish();return;}
        File[] old=receiveDirectory.listFiles((d,n)->n.startsWith("lgt-receive-"));
        if(old!=null)for(File f:old)f.delete();
        pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);pane.setPadding(dp(24),dp(16),dp(24),dp(16)); pane.setBackgroundColor(Color.rgb(12,21,33));
        TextView heading=new TextView(this);heading.setText(R.string.liquidcast_phone_title);heading.setTextSize(23);heading.setTextColor(Color.WHITE);pane.addView(heading);
        status=new TextView(this);status.setText(R.string.liquidcast_phone_intro);status.setTextColor(Color.WHITE);status.setTextSize(16);pane.addView(status);
        LinearLayout bar=new LinearLayout(this);
        Button start=new Button(this);start.setText(R.string.liquidcast_phone_start);start.setAllCaps(false);start.setOnClickListener(v->start());bar.addView(start);
        Button stop=new Button(this);stop.setText(R.string.liquidcast_pc_stop);stop.setAllCaps(false);stop.setOnClickListener(v->stop(R.string.liquidcast_pc_stopped));bar.addView(stop);
        Button close=new Button(this);close.setText(R.string.close);close.setAllCaps(false);close.setOnClickListener(v->finish());bar.addView(close);
        pane.addView(bar);
        image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);pane.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        video=new VideoView(this);video.setVisibility(View.GONE);pane.addView(video,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(pane);start.requestFocus();
    }
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    public static boolean hasPrivateNetwork(Context context){
        try{return localAddress(context)!=null;}catch(Exception unavailable){return false;}
    }
    private static InetAddress localAddress(Context context) throws Exception {
        ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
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
        if(!BuildConfig.LIQUID_CAST_PREVIEW||receiveDirectory==null||isFinishing())return;
        stop(R.string.liquidcast_pc_preparing);
        final int id=generation;
        new Thread(()->{
            PhoneCastProtocol protocol=null;
            byte[] secret=new byte[32],sid=new byte[16];
            try {
                InetAddress address=localAddress(this);
                rng.nextBytes(secret);rng.nextBytes(sid);
                protocol=new PhoneCastProtocol(address,sid,secret,receiveDirectory,120000,new CastProtocol.Listener(){
                    public void received(File f,int kind){runOnUiThread(()->{if(id==generation)show(f,kind);else f.delete();});}
                    public void failed(String reason){runOnUiThread(()->{if(id==generation)stop(R.string.liquidcast_pc_receive_failed);});}
                });
                final PhoneCastProtocol ready=protocol;
                final Bitmap bm=qr(PhoneCastProtocol.WEB+"#v=2&h="+address.getHostAddress()+"&p="+ready.port()+"&s="+hex(sid)+"&k="+hex(secret));
                Arrays.fill(secret,(byte)0);Arrays.fill(sid,(byte)0);
                runOnUiThread(()->{
                    if(id!=generation||isFinishing()){ready.close();return;}
                    session=ready;image.setImageBitmap(bm);
                    status.setText(R.string.liquidcast_phone_waiting);
                });
                if(id==generation)ready.serve();
            } catch(Exception e){
                runOnUiThread(()->{if(id==generation)stop(R.string.liquidcast_pc_error);});
            } finally {
                Arrays.fill(secret,(byte)0);Arrays.fill(sid,(byte)0);
                if(protocol!=null)protocol.close();
            }
        },"LgtPhoneCast").start();
    }
    private void show(File f,int kind) {
        if(isFinishing()){f.delete();return;}
        image.setImageDrawable(null);media=f;
        if(PhoneMediaKind.video(kind)){
            video.setVisibility(View.VISIBLE);image.setVisibility(View.GONE);
            video.setOnErrorListener((mp,w,e)->{stop(kind==PhoneMediaKind.MOV?R.string.liquidcast_phone_mov_unsupported:R.string.liquidcast_pc_bad_media);return true;});
            video.setOnCompletionListener(mp->stop(R.string.liquidcast_pc_complete));
            try{video.setVideoPath(f.getAbsolutePath());video.start();status.setText(R.string.liquidcast_pc_video);}
            catch(RuntimeException e){stop(kind==PhoneMediaKind.MOV?R.string.liquidcast_phone_mov_unsupported:R.string.liquidcast_pc_bad_media);return;}
            final int id=generation;new Handler(Looper.getMainLooper()).postDelayed(()->{if(id==generation)stop(R.string.liquidcast_pc_complete);},120000);return;
        }
        if(kind==PhoneMediaKind.HEIF){
            if(Build.VERSION.SDK_INT<28){stop(R.string.liquidcast_phone_heif_unsupported);return;}
            try{
                Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(decoder,info,source)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    if(w<=0||h<=0||w>12000||h>12000||(long)w*h>60000000L)throw new IllegalArgumentException("Image dimensions");
                    int sample=1;while((long)Math.ceil((double)w/sample)*Math.ceil((double)h/sample)>4000000)sample*=2;
                    decoder.setTargetSampleSize(sample);decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                image.setImageBitmap(b);status.setText(R.string.liquidcast_pc_image);
            }catch(IOException|RuntimeException|OutOfMemoryError e){stop(R.string.liquidcast_phone_heif_unsupported);}
            return;
        }
        try {
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);
            if(o.outWidth<=0||o.outHeight<=0||o.outWidth>12000||o.outHeight>12000||(long)o.outWidth*o.outHeight>60000000L){stop(R.string.liquidcast_pc_bad_media);return;}
            o.inJustDecodeBounds=false;o.inSampleSize=1;
            while((long)Math.ceil((double)o.outWidth/o.inSampleSize)*Math.ceil((double)o.outHeight/o.inSampleSize)>4000000)o.inSampleSize*=2;
            Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);
            if(b==null){stop(R.string.liquidcast_pc_bad_media);return;}
            image.setImageBitmap(b);status.setText(R.string.liquidcast_pc_image);
        }catch(RuntimeException|OutOfMemoryError e){stop(R.string.liquidcast_pc_bad_media);}
    }
    private void stop(int text) {
        generation++;
        PhoneCastProtocol s=session;session=null;if(s!=null)s.close();
        if(video!=null){video.stopPlayback();video.setVisibility(View.GONE);}
        if(image!=null){image.setVisibility(View.VISIBLE);image.setImageDrawable(null);}
        if(media!=null){media.delete();media=null;}
        if(status!=null)status.setText(text);
    }
    @Override protected void onStop(){stop(R.string.liquidcast_pc_stopped);super.onStop();}
    @Override protected void onDestroy(){stop(R.string.liquidcast_pc_stopped);super.onDestroy();}
    static String hex(byte[] b){StringBuilder s=new StringBuilder(2*b.length);for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    private Bitmap qr(String data) throws WriterException {
        BitMatrix m=new QRCodeWriter().encode(data,BarcodeFormat.QR_CODE,512,512);
        Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
        int[] pixels=new int[512*512];for(int y=0;y<512;y++)for(int x=0;x<512;x++)pixels[y*512+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
        b.setPixels(pixels,0,512,0,0,512,512);return b;
    }
}
