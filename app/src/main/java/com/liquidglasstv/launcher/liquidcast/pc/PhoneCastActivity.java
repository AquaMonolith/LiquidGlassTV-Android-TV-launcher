package com.liquidglasstv.launcher.liquidcast.pc;

import com.liquidglasstv.launcher.R;
import com.liquidglasstv.launcher.compat.DeviceQuirks;

import android.app.Activity;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.content.res.ColorStateList;
import android.app.AlertDialog;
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

/** Built-in local encrypted browser file handoff. No native mirroring. */
public final class PhoneCastActivity extends Activity {
    private LinearLayout pane, guide;
    private FrameLayout stage, imageFrame;
    private TextView status, placeholderTitle, placeholderHint;
    private LinearLayout placeholder;
    private Button startButton, stopButton, infoButton, closeButton;
    private ImageView image;
    private VideoView video;
    // Match the launcher theme: cool glass, pale edge, bright whole-tile focus.
    private static final int TEXT=0xfff4f7fc, SECONDARY=0xffb7c8db, ACCENT=0xffa6d9fc;
    private File media;
    private PhoneCastProtocol session;
    private volatile int generation;
    private File receiveDirectory;
    private final SecureRandom rng = new SecureRandom();
    private final Handler mainHandler=new Handler(Looper.getMainLooper());
    private final Runnable playbackDeadline=()->stop(R.string.liquidcast_pc_complete);
    @Override protected void attachBaseContext(Context base) {
        try {
            String lang=base.getSharedPreferences("liquidglasstv_settings",Context.MODE_PRIVATE).getString("app_lang","system");
            if("ru".equals(lang)||"en".equals(lang)){
                android.content.res.Configuration config=new android.content.res.Configuration(base.getResources().getConfiguration());
                config.setLocale(new Locale(lang));
                base=base.createConfigurationContext(config);
            }
        } catch(RuntimeException ignored) {}
        super.attachBaseContext(base);
    }
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // pairing secret must not leak via screenshots
        // Private directory and alias prefix avoid touching any existing launcher files/keys.
        receiveDirectory=new File(getCacheDir(),"liquidcast-phone");
        if(!receiveDirectory.isDirectory()&&!receiveDirectory.mkdirs()){finish();return;}
        File[] old=receiveDirectory.listFiles((d,n)->n.startsWith("lgt-receive-"));
        if(old!=null)for(File f:old)f.delete();
        buildScreen();
        presentation(R.string.liquidcast_phone_intro);
        setContentView(pane);
        startButton.requestFocus();
    }
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable glass(int fill,int edge,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp((int)radius));
        if(edge!=0)d.setStroke(dp(1),edge);return d;
    }
    private TextView label(int text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return t;
    }
    private Button action(int id,int text,boolean prominent){
        Button b=new Button(this);b.setId(id);b.setText(text);b.setAllCaps(false);b.setTextSize(16);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setMinHeight(dp(52));b.setMinimumHeight(dp(52));
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),0,dp(12),0);b.setFocusable(true);
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_focused},new int[]{}},
            new int[]{0xff9aaabd,0xff101b2c,prominent?0xff172d43:TEXT}));
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},glass(0x181b2a3b,0x334b617a,16));
        states.addState(new int[]{android.R.attr.state_pressed},glass(0xffc7e5ff,Color.WHITE,16));
        states.addState(new int[]{android.R.attr.state_focused},glass(0xffe6f4ff,Color.WHITE,16));
        states.addState(new int[]{},glass(prominent?0xffa6d9fc:0x30384d65,prominent?0xffccecff:0x66758aa3,16));
        b.setBackground(states);b.setElevation(0f);return b;
    }
    private void addAction(LinearLayout bar,Button button,float weight,boolean first){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),weight);
        if(!first)lp.leftMargin=dp(10);bar.addView(button,lp);
    }
    private void addStep(LinearLayout parent,int number,int text){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView n=new TextView(this);n.setText(Integer.toString(number));n.setTextSize(15);
        n.setTextColor(ACCENT);n.setGravity(Gravity.CENTER);n.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        n.setBackground(glass(0x334c779b,0x559ac9ee,12));
        row.addView(n,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView body=label(text,16,TEXT,false);
        LinearLayout.LayoutParams bodyLp=new LinearLayout.LayoutParams(0,-2,1);bodyLp.leftMargin=dp(12);row.addView(body,bodyLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);parent.addView(row,lp);
    }
    private void buildScreen(){
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        DeviceQuirks.applyImmersive(getWindow());
        pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);pane.setPadding(dp(28),dp(16),dp(28),dp(16));
        pane.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff172a43,0xff0e1828,0xff0a1320}));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout name=new LinearLayout(this);name.setOrientation(LinearLayout.VERTICAL);
        TextView heading=label(R.string.liquidcast_title,28,TEXT,true);name.addView(heading);
        TextView subtitle=label(R.string.liquidcast_phone_screen_subtitle,14,SECONDARY,false);
        LinearLayout.LayoutParams subtitleLp=new LinearLayout.LayoutParams(-2,-2);subtitleLp.topMargin=dp(4);name.addView(subtitle,subtitleLp);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView badge=label(R.string.liquidcast_phone_local,14,ACCENT,true);badge.setPadding(dp(14),dp(8),dp(14),dp(8));
        badge.setBackground(glass(0x2a365d83,0x556c9ac4,18));header.addView(badge);
        pane.addView(header,new LinearLayout.LayoutParams(-1,-2));

        status=label(R.string.liquidcast_phone_intro,16,TEXT,false);status.setId(R.id.liquidcast_phone_status);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(dp(14),dp(10),dp(14),dp(10));status.setBackground(glass(0x22334b69,0x447f98b3,14));
        LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(-1,-2);statusLp.topMargin=dp(12);pane.addView(status,statusLp);

        stage=new FrameLayout(this);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.HORIZONTAL);content.setGravity(Gravity.CENTER_VERTICAL);
        imageFrame=new FrameLayout(this);imageFrame.setBackground(glass(0x26374d68,0x66778fac,22));
        image=new ImageView(this);image.setId(R.id.liquidcast_phone_image);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setPadding(dp(14),dp(14),dp(14),dp(14));imageFrame.addView(image,new FrameLayout.LayoutParams(-1,-1));
        placeholder=new LinearLayout(this);placeholder.setOrientation(LinearLayout.VERTICAL);placeholder.setGravity(Gravity.CENTER);
        TextView qrMark=label(R.string.liquidcast_phone_qr_mark,24,ACCENT,true);qrMark.setGravity(Gravity.CENTER);
        qrMark.setBackground(glass(0x334c779b,0x559ac9ee,20));placeholder.addView(qrMark,new LinearLayout.LayoutParams(dp(76),dp(76)));
        placeholderTitle=label(R.string.liquidcast_phone_placeholder_title,21,TEXT,true);placeholderTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);titleLp.topMargin=dp(14);placeholder.addView(placeholderTitle,titleLp);
        placeholderHint=label(R.string.liquidcast_phone_placeholder_hint,15,SECONDARY,false);placeholderHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp=new LinearLayout.LayoutParams(-1,-2);hintLp.topMargin=dp(6);placeholder.addView(placeholderHint,hintLp);
        placeholder.setPadding(dp(12),dp(12),dp(12),dp(12));
        imageFrame.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
        content.addView(imageFrame,new LinearLayout.LayoutParams(0,-1,1.05f));

        guide=new LinearLayout(this);guide.setOrientation(LinearLayout.VERTICAL);guide.setGravity(Gravity.CENTER_VERTICAL);
        guide.setPadding(dp(24),dp(16),dp(16),dp(16));
        TextView steps=label(R.string.liquidcast_phone_steps,21,TEXT,true);guide.addView(steps);
        addStep(guide,1,R.string.liquidcast_phone_step_one);addStep(guide,2,R.string.liquidcast_phone_step_two);addStep(guide,3,R.string.liquidcast_phone_step_three);
        TextView foot=label(R.string.liquidcast_phone_privacy,14,SECONDARY,false);
        LinearLayout.LayoutParams footLp=new LinearLayout.LayoutParams(-1,-2);footLp.topMargin=dp(16);guide.addView(foot,footLp);
        LinearLayout.LayoutParams guideLp=new LinearLayout.LayoutParams(0,-1,1.1f);guideLp.leftMargin=dp(12);content.addView(guide,guideLp);
        stage.addView(content,new FrameLayout.LayoutParams(-1,-1));
        video=new VideoView(this);video.setId(R.id.liquidcast_phone_video);video.setContentDescription(getString(R.string.liquidcast_phone_video_description));
        video.setVisibility(View.GONE);video.setFocusable(false);
        stage.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        LinearLayout.LayoutParams stageLp=new LinearLayout.LayoutParams(-1,0,1);stageLp.topMargin=dp(12);pane.addView(stage,stageLp);

        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        startButton=action(R.id.liquidcast_phone_start_button,R.string.liquidcast_phone_start,true);startButton.setOnClickListener(v->start());
        stopButton=action(R.id.liquidcast_phone_stop_button,R.string.liquidcast_pc_stop,false);stopButton.setOnClickListener(v->stop(R.string.liquidcast_pc_stopped));
        infoButton=action(R.id.liquidcast_phone_info_button,R.string.liquidcast_phone_info,false);infoButton.setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle(R.string.liquidcast_phone_info).setMessage(R.string.liquidcast_phone_help).setPositiveButton(R.string.close,null).show());
        closeButton=action(R.id.liquidcast_phone_close_button,R.string.close,false);closeButton.setOnClickListener(v->finish());
        addAction(bar,startButton,1.4f,true);addAction(bar,stopButton,1.2f,false);addAction(bar,infoButton,1f,false);addAction(bar,closeButton,1f,false);
        LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(-1,-2);barLp.topMargin=dp(12);pane.addView(bar,barLp);
    }
    /** Keep state and focus on whole controls, never on a QR pixel or the playback surface. */
    private void presentation(int text){
        if(status==null)return;
        status.setText(text);
        boolean error=text==R.string.liquidcast_pc_error||text==R.string.liquidcast_pc_receive_failed||text==R.string.liquidcast_pc_bad_media||text==R.string.liquidcast_phone_heif_unsupported||text==R.string.liquidcast_phone_mov_unsupported;
        status.setTextColor(error?0xffffd6cd:TEXT);
        status.setBackground(error?glass(0x443b2429,0x88af665d,14):glass(0x22334b69,0x447f98b3,14));
        boolean pending=text==R.string.liquidcast_pc_preparing;
        boolean waiting=text==R.string.liquidcast_phone_waiting;
        boolean showing=text==R.string.liquidcast_pc_image||text==R.string.liquidcast_pc_video;
        boolean active=pending||waiting||showing;
        boolean stopFocused=stopButton.hasFocus(),startFocused=startButton.hasFocus();
        guide.setVisibility(showing?View.GONE:View.VISIBLE);
        placeholder.setVisibility(waiting||showing?View.GONE:View.VISIBLE);
        placeholderTitle.setText(pending?R.string.liquidcast_phone_preparing_title:R.string.liquidcast_phone_placeholder_title);
        placeholderHint.setVisibility(pending?View.GONE:View.VISIBLE);
        image.setPadding(dp(waiting?14:0),dp(waiting?14:0),dp(waiting?14:0),dp(waiting?14:0));
        image.setContentDescription(getString(waiting?R.string.liquidcast_phone_qr_description:R.string.liquidcast_phone_image_description));
        imageFrame.setBackground(showing?glass(0xff08101b,0x44778fac,22):glass(0x26374d68,0x66778fac,22));
        startButton.setEnabled(!active);stopButton.setEnabled(active);
        startButton.setNextFocusRightId(active?R.id.liquidcast_phone_stop_button:R.id.liquidcast_phone_info_button);
        stopButton.setNextFocusRightId(R.id.liquidcast_phone_info_button);
        infoButton.setNextFocusLeftId(active?R.id.liquidcast_phone_stop_button:R.id.liquidcast_phone_start_button);
        infoButton.setNextFocusRightId(R.id.liquidcast_phone_close_button);
        closeButton.setNextFocusLeftId(R.id.liquidcast_phone_info_button);
        startButton.setNextFocusLeftId(R.id.liquidcast_phone_start_button);
        stopButton.setNextFocusLeftId(R.id.liquidcast_phone_stop_button);
        closeButton.setNextFocusRightId(R.id.liquidcast_phone_close_button);
        if(active&&startFocused)stopButton.requestFocus();
        else if(!active&&stopFocused)startButton.requestFocus();
    }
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
        if(receiveDirectory==null||isFinishing())return;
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
                    presentation(R.string.liquidcast_phone_waiting);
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
            try{video.setVideoPath(f.getAbsolutePath());video.start();presentation(R.string.liquidcast_pc_video);}
            catch(RuntimeException e){stop(kind==PhoneMediaKind.MOV?R.string.liquidcast_phone_mov_unsupported:R.string.liquidcast_pc_bad_media);return;}
            mainHandler.postDelayed(playbackDeadline,120000);return;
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
                image.setImageBitmap(b);presentation(R.string.liquidcast_pc_image);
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
            image.setImageBitmap(b);presentation(R.string.liquidcast_pc_image);
        }catch(RuntimeException|OutOfMemoryError e){stop(R.string.liquidcast_pc_bad_media);}
    }
    private void stop(int text) {
        generation++;
        mainHandler.removeCallbacks(playbackDeadline);
        PhoneCastProtocol s=session;session=null;if(s!=null)s.close();
        if(video!=null){try{video.stopPlayback();}catch(RuntimeException ignored){}video.setVisibility(View.GONE);}
        if(image!=null){image.setVisibility(View.VISIBLE);image.setImageDrawable(null);}
        if(media!=null){media.delete();media=null;}
        presentation(text);
    }
    @Override protected void onPause(){stop(R.string.liquidcast_pc_stopped);super.onPause();}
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
