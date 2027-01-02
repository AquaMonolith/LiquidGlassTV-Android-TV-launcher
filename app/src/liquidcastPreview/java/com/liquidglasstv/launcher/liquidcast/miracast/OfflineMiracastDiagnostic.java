package com.liquidglasstv.launcher.liquidcast.miracast;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.liquidglasstv.launcher.BuildConfig;
import com.liquidglasstv.launcher.R;

import java.io.IOException;
import java.io.InputStream;

/** Launcher-owned, offline-only diagnostic. No network, discovery, external Activity, or permissions. */
public final class OfflineMiracastDiagnostic {
    // UI-thread-owned guard: closing a dialog does not permit a second codec pipeline
    // until the first worker has released both decoders and audio focus.
    private static OfflineMiracastDiagnostic active;
    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Dialog dialog;
    private final TextView status;
    private final SurfaceView surface;
    private final Button start, stop;
    private volatile Session session;
    private boolean closed,registered;
    private final Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks(){
        public void onActivityCreated(Activity a, Bundle b){}
        public void onActivityStarted(Activity a){}
        public void onActivityResumed(Activity a){}
        public void onActivityPaused(Activity a){if(a==activity)close();}
        public void onActivityStopped(Activity a){if(a==activity)close();}
        public void onActivitySaveInstanceState(Activity a, Bundle b){}
        public void onActivityDestroyed(Activity a){if(a==activity)close();}
    };

    public static void open(Activity activity) {
        if(!BuildConfig.LIQUID_CAST_PREVIEW||activity.isFinishing()||activity.isDestroyed())return;
        if(active!=null){
            if(active.closed)Toast.makeText(activity,R.string.cast_diag_releasing,Toast.LENGTH_SHORT).show();
            return;
        }
        OfflineMiracastDiagnostic next=null;
        try{
            next=new OfflineMiracastDiagnostic(activity);active=next;next.show();
        }catch(RuntimeException unavailable){
            if(next!=null)next.close();
            if(!activity.isFinishing()&&!activity.isDestroyed())Toast.makeText(activity,R.string.cast_diag_unavailable,Toast.LENGTH_SHORT).show();
        }
    }
    private OfflineMiracastDiagnostic(Activity activity) {
        this.activity=activity;
        dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
        dialog.setCancelable(true);
        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24),dp(16),dp(24),dp(16));root.setBackgroundColor(0xff101923);
        TextView title=new TextView(activity);title.setText(R.string.cast_diag_title);title.setTextColor(Color.WHITE);title.setTextSize(24);root.addView(title);
        TextView intro=new TextView(activity);intro.setText(R.string.cast_diag_intro);intro.setTextColor(0xffbdd6e9);intro.setTextSize(16);root.addView(intro);
        status=new TextView(activity);status.setText(R.string.cast_diag_wait_surface);status.setTextColor(Color.WHITE);status.setTextSize(16);root.addView(status);
        LinearLayout row=new LinearLayout(activity);
        start=button(R.string.cast_diag_start);start.setEnabled(false);row.addView(start);
        stop=button(R.string.cast_diag_stop);stop.setEnabled(false);row.addView(stop);
        Button back=button(R.string.close);row.addView(back);
        root.addView(row);
        surface=new SurfaceView(activity);root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        surface.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder h){if(!closed&&session==null){start.setEnabled(true);status.setText(R.string.cast_diag_idle);start.requestFocus();}}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
            public void surfaceDestroyed(SurfaceHolder h){start.setEnabled(false);cancel();}
        });
        start.setOnClickListener(v->begin());
        stop.setOnClickListener(v->cancel());
        back.setOnClickListener(v->close());
        dialog.setContentView(root);
        dialog.setOnDismissListener(d->close());
    }
    private Button button(int label){Button b=new Button(activity);b.setText(label);b.setAllCaps(false);return b;}
    private int dp(int n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private void show(){
        activity.getApplication().registerActivityLifecycleCallbacks(lifecycle);registered=true;
        dialog.show();
        if(dialog.getWindow()!=null){
            dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }
    private void begin(){
        Surface target=surface.getHolder().getSurface();
        if(closed||session!=null||!target.isValid())return;
        Session current=new Session(target);session=current;
        start.setEnabled(false);stop.setEnabled(true);stop.requestFocus();
        status.setText(R.string.cast_diag_running);current.worker.start();
    }
    private void cancel(){Session current=session;if(current!=null){current.running=false;stop.setEnabled(false);}}
    private void close(){
        if(closed)return;
        closed=true;cancel();
        try{
            if(registered){registered=false;activity.getApplication().unregisterActivityLifecycleCallbacks(lifecycle);}
        }catch(RuntimeException unavailable){/* Activity teardown */}finally{
            try{if(dialog.isShowing())dialog.dismiss();}catch(RuntimeException unavailable){/* stale window during Activity teardown */}
            if(session==null&&active==this)active=null;
        }
    }
    private void update(Session current,int message){
        main.post(()->{if(!closed&&session==current&&current.running)status.setText(message);});
    }
    private void finish(Session current,String result){
        main.post(()->{
            if(session!=current)return;
            session=null;
            if(closed){if(active==this)active=null;return;}
            status.setText(result);stop.setEnabled(false);
            start.setEnabled(surface.getHolder().getSurface().isValid());
            if(start.isEnabled())start.requestFocus();
        });
    }

    /** Same original fixture and scheduling loop as the tested 0.4.2 standalone entry;
     * worker owns the native codecs and performs cleanup even after dismiss, Home or focus loss. */
    private final class Session {
        volatile boolean running=true;
        final Surface target;
        final Thread worker=new Thread(this::run,"lgt-liquidcast-offline");
        Session(Surface target){this.target=target;}
        void run(){
            PlayoutClock clock=new PlayoutClock(true);
            VideoDecoder decoder=new VideoDecoder(target,clock,()->update(this,R.string.cast_diag_video));
            AacPlayer audio=null;String result;
            try{
                if(!running||!target.isValid())throw new IOException("Test cancelled");
                if(!AacPlayer.supported())throw new IOException("AAC-LC / stereo PCM unsupported");
                audio=new AacPlayer(activity,clock,()->update(this,R.string.cast_diag_audio),()->running=false);
                audio.prepare();
                WfdDemux demux=new WfdDemux(decoder,audio);
                try(InputStream in=activity.getResources().openRawResource(R.raw.liquidcast_wfd_selftest)){
                    byte[] packet=new byte[188*7];
                    long start=SystemClock.elapsedRealtime(),sent=0;
                    while(running&&target.isValid()){
                        int count=0,n;
                        while(count<packet.length&&(n=in.read(packet,count,packet.length-count))>0)count+=n;
                        if(count==0)break;
                        if(count%188!=0)throw new IOException("Invalid offline MPEG-TS");
                        long due=start+sent*8/1000;
                        while(running&&target.isValid()&&SystemClock.elapsedRealtime()<due){
                            audio.pump();decoder.pump();audio.pump();
                            Thread.sleep(Math.max(1,Math.min(10,due-SystemClock.elapsedRealtime()+1)));
                        }
                        if(!running||!target.isValid())break;
                        demux.feed(packet,0,count);sent+=count;audio.pump();decoder.pump();audio.pump();
                    }
                }
                if(running&&target.isValid()){
                    demux.flush();audio.finishInput();
                    for(int i=0;i<165&&running&&target.isValid();i++){
                        audio.pump();decoder.pump();audio.pump();Thread.sleep(10);
                    }
                }
                if(running&&target.isValid())android.util.Log.i("LiquidCastAudio",audio.evidence()+" videoRendered="+decoder.rendered+" videoInvalid="+decoder.invalidTargets);
                result=running&&target.isValid()
                        ?activity.getString(R.string.cast_diag_result,decoder.rendered,audio.pcmFramesQueued,audio.droppedTotal(),decoder.dropped,audio.codecStarts,decoder.codecStarts)
                        :activity.getString(R.string.cast_diag_stopped);
            }catch(Exception failure){
                result=running?activity.getString(R.string.cast_diag_error,failure.getMessage()==null?"codec":failure.getMessage()):activity.getString(R.string.cast_diag_stopped);
            }finally{
                decoder.close();if(audio!=null)audio.close();
            }
            finish(this,result);
        }
    }
}
