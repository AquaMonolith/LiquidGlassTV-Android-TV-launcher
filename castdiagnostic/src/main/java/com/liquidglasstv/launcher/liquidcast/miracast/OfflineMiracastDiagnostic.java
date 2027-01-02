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
import com.liquidglasstv.castdiagnostic.R;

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
    private final TextView status,videoProfileStatus;
    private final SurfaceView surface;
    private final Button start, startLong, stop;
    private volatile Session session;
    private boolean closed,registered,probeDone;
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
        if(activity.isFinishing()||activity.isDestroyed())return;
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
        TextView device=new TextView(activity); device.setText(android.os.Build.MODEL+" · Android "+android.os.Build.VERSION.RELEASE+" · SDK "+android.os.Build.VERSION.SDK_INT); device.setTextColor(Color.WHITE); root.addView(device);
        TextView intro=new TextView(activity);intro.setText(R.string.cast_diag_intro);intro.setTextColor(0xffbdd6e9);intro.setTextSize(16);root.addView(intro);
        videoProfileStatus=new TextView(activity);videoProfileStatus.setText(R.string.cast_profile_checking);videoProfileStatus.setTextColor(0xffbdd6e9);videoProfileStatus.setTextSize(14);root.addView(videoProfileStatus);
        status=new TextView(activity);status.setText(R.string.cast_diag_wait_surface);status.setTextColor(Color.WHITE);status.setTextSize(16);root.addView(status);
        LinearLayout row=new LinearLayout(activity);
        start=button(R.string.cast_diag_start);start.setEnabled(false);row.addView(start);
        startLong=button(R.string.cast_diag_start_long);startLong.setEnabled(false);row.addView(startLong);
        stop=button(R.string.cast_diag_stop);stop.setEnabled(false);row.addView(stop);
        Button back=button(R.string.close);row.addView(back);
        root.addView(row);
        surface=new SurfaceView(activity);root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        surface.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder h){if(!closed&&session==null&&probeDone){start.setEnabled(true);startLong.setEnabled(true);status.setText(R.string.cast_diag_idle);start.requestFocus();}}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
            public void surfaceDestroyed(SurfaceHolder h){start.setEnabled(false);startLong.setEnabled(false);cancel();}
        });
        start.setOnClickListener(v->begin(R.raw.liquidcast_wfd_selftest));
        startLong.setOnClickListener(v->begin(R.raw.liquidcast_wfd_long));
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
        inspectVideoProfiles();
        if(dialog.getWindow()!=null){
            dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }
    private void inspectVideoProfiles(){
        android.view.Display.Mode display=activity.getWindowManager().getDefaultDisplay().getMode();
        int w=display.getPhysicalWidth(),h=display.getPhysicalHeight();float fps=display.getRefreshRate();
        new Thread(()->{
            String result;
            try{
                VideoProfileProbe.Result p=VideoProfileProbe.inspect(w,h,fps);
                String unknown=activity.getString(R.string.cast_profile_unknown);
                result=activity.getString(R.string.cast_profile_result,w,h,p.reported==null?unknown:p.reported.toString(),p.hardware==null?unknown:p.hardware.toString());
            }catch(RuntimeException failure){result=activity.getString(R.string.cast_profile_unavailable);}
            String message=result;main.post(()->{if(!closed){videoProfileStatus.setText(message);probeDone=true;
                if(session==null&&surface.getHolder().getSurface().isValid()){start.setEnabled(true);startLong.setEnabled(true);status.setText(R.string.cast_diag_idle);start.requestFocus();}
            }});
        },"lgt-video-capabilities").start();
    }
    private void begin(int fixture){
        Surface target=surface.getHolder().getSurface();
        if(closed||session!=null||!probeDone||!target.isValid())return;
        Session current=new Session(target,fixture);session=current;
        start.setEnabled(false);startLong.setEnabled(false);stop.setEnabled(true);stop.requestFocus();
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
            if(!activity.isFinishing()&&!activity.isDestroyed())activity.finish();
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
            start.setEnabled(surface.getHolder().getSurface().isValid());startLong.setEnabled(start.isEnabled());
            if(start.isEnabled())start.requestFocus();
        });
    }

    /** Demux, video codec and audio codec are independent bounded workers.
     * The shared PTS clock remains anchored in source order. No codec calls hold a mailbox lock. */
    private final class Session {
        volatile boolean running=true, shutdown, inputEnded;
        volatile Exception failure;
        final Surface target;
        final int fixture;
        final long started=SystemClock.elapsedRealtime();
        final Thread worker=new Thread(this::run,"lgt-liquidcast-offline");
        final java.util.concurrent.CountDownLatch audioReady=new java.util.concurrent.CountDownLatch(1);
        final DecoderMailbox videoInput=new DecoderMailbox(2*WfdDemux.MAX_PES,48);
        final DecoderMailbox audioInput=new DecoderMailbox(2*WfdDemux.MAX_AUDIO_PES,64);
        final PlayoutClock clock=new PlayoutClock(true,true);
        final VideoDecoder decoder;
        AacPlayer audio;
        String audioEvidence;
        final Thread videoWorker=new Thread(this::videoLoop,"lgt-liquidcast-video");
        final Thread audioWorker=new Thread(this::audioLoop,"lgt-liquidcast-audio");
        Session(Surface target,int fixture){
            this.target=target;this.fixture=fixture;
            decoder=new VideoDecoder(target,clock,()->update(this,R.string.cast_diag_video),VideoProfile.HD_30);
        }
        boolean active(){return running&&!shutdown&&target.isValid();}
        void failed(Exception e){if(failure==null)failure=e;running=false;}
        void audioLoop(){
            try{
                try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);}
                catch(RuntimeException ignored){/* normal priority remains usable */}
                if(!active())return;
                audio=new AacPlayer(activity,clock,()->update(this,R.string.cast_diag_audio),()->running=false);
                audio.prepare();
                audioReady.countDown();
                boolean ended=false;
                while(active()){
                    for(int i=0;i<4&&audio.acceptsInput();i++){
                        DecoderMailbox.Unit unit=audioInput.poll();
                        if(unit==null)break;
                        if(unit.bytes==null)audio.gap();else audio.accessUnit(unit.bytes,unit.pts);
                    }
                    if(inputEnded&&!ended&&audioInput.empty()){audio.finishInput();ended=true;}
                    audio.pump();
                    Thread.sleep(4);
                }
            }catch(Exception e){failed(e);}
            finally{
                audioReady.countDown();
                if(audio!=null){
                    try{audioEvidence=audio.finishEvidence();audio.verifySink();}
                    catch(RuntimeException e){failed(e);}
                    finally{audio.close();}
                }
            }
        }
        void videoLoop(){
            try{
                while(active()){
                    for(int i=0;i<2;i++){
                        DecoderMailbox.Unit unit=videoInput.poll();
                        if(unit==null)break;
                        if(unit.bytes==null)decoder.gap();else decoder.accessUnit(unit.bytes,unit.pts);
                    }
                    decoder.pump();
                    Thread.sleep(4);
                }
            }catch(Exception e){failed(e);}
            finally{decoder.close();}
        }
        void run(){
            String result;
            boolean finished=false;
            try{
                if(!active())throw new IOException("Test cancelled");
                if(!AacPlayer.supported())throw new IOException("AAC-LC / stereo PCM unsupported");
                audioWorker.start();
                if(!audioReady.await(3,java.util.concurrent.TimeUnit.SECONDS)||!active()||audio==null)
                    throw new IOException("PCM preparation did not complete");
                videoWorker.start();
                WfdDemux demux=new WfdDemux(new WfdDemux.Video(){
                    public void accessUnit(byte[] data,long pts){
                        clock.observe(pts,System.nanoTime());videoInput.offer(data,pts);
                    }
                    public void gap(){videoInput.offer(null,0);}
                },new WfdDemux.Audio(){
                    public void accessUnit(byte[] data,long pts){
                        clock.observe(pts,System.nanoTime());audioInput.offer(data,pts);
                    }
                    public void gap(){audioInput.offer(null,0);}
                });
                try(InputStream in=activity.getResources().openRawResource(fixture)){
                    byte[] packet=new byte[188*7];
                    long start=SystemClock.elapsedRealtime(),sent=0;
                    while(active()){
                        int count=0,n;
                        while(count<packet.length&&(n=in.read(packet,count,packet.length-count))>0)count+=n;
                        if(count==0)break;
                        if(count%188!=0)throw new IOException("Invalid offline MPEG-TS");
                        long due=start+sent*8/1000;
                        while(active()&&SystemClock.elapsedRealtime()<due)
                            Thread.sleep(Math.max(1,Math.min(5,due-SystemClock.elapsedRealtime()+1)));
                        if(!active())break;
                        demux.feed(packet,0,count);sent+=count;
                    }
                }
                if(active()){
                    demux.flush();inputEnded=true;
                    // Existing bounded tail drain, now independent of video/PCM blocking calls.
                    for(int i=0;i<165&&active();i++)Thread.sleep(10);
                    finished=active();
                }
            }catch(Exception e){
                if(running)failed(e);
            }finally{
                shutdown=true;
                // Keep the session guard until both native pipelines have actually released.
                // Never release a codec from a competing thread.
                try{audioWorker.join();videoWorker.join();}
                catch(InterruptedException interrupted){Thread.currentThread().interrupt();failed(interrupted);}
                videoInput.clear();audioInput.clear();
            }
            if(failure!=null){
                // Synthetic offline fixture diagnostics: preserve measured counters even when
                // the clock or sink fails closed. Never mark failure as successful playback.
                if(audioEvidence!=null)android.util.Log.i("LiquidCastAudio",audioEvidence+" videoRendered="+decoder.rendered+" videoInvalid="+decoder.invalidTargets+" videoTimestampSamples="+decoder.actualRenderSamples.get()+" videoClockErrorMs="+(decoder.maxVideoClockErrorNs.get()/1_000_000)+" rawVideoCallbacks="+decoder.rawRenderCallbacks.get()+" unmeasuredVideoCallbacks="+decoder.unmeasuredRenderSamples.get()+" videoPredictionErrorMs="+(decoder.maxVideoPredictionErrorNs.get()/1_000_000)+" failed=1");
                result=activity.getString(R.string.cast_diag_error,failure.getMessage()==null?"codec":failure.getMessage());
            }
            else if(finished&&running&&target.isValid()&&audio!=null){
                android.util.Log.i("LiquidCastAudio",audioEvidence+" videoRendered="+decoder.rendered+" videoInvalid="+decoder.invalidTargets+" videoTimestampSamples="+decoder.actualRenderSamples.get()+" videoClockErrorMs="+(decoder.maxVideoClockErrorNs.get()/1_000_000)+" rawVideoCallbacks="+decoder.rawRenderCallbacks.get()+" unmeasuredVideoCallbacks="+decoder.unmeasuredRenderSamples.get()+" videoPredictionErrorMs="+(decoder.maxVideoPredictionErrorNs.get()/1_000_000));
                result=activity.getString(R.string.cast_diag_result,decoder.rendered,audio.pcmFramesQueued,
                        audio.droppedTotal(),decoder.dropped,audio.codecStarts,decoder.codecStarts);
            }else result=activity.getString(R.string.cast_diag_stopped);
            String evidence=activity.getString(R.string.cast_diag_evidence,
                    SystemClock.elapsedRealtime()-started,decoder.rendered,decoder.actualRenderSamples.get(),decoder.dropped,decoder.invalidTargets,
                    decoder.maxVideoClockErrorNs.get()/1_000_000);
            String sound=audio==null?activity.getString(R.string.cast_diag_no_audio):
                activity.getString(R.string.cast_diag_pcm,audio.pcmFramesQueued,audio.playedFrames,audio.droppedTotal(),audio.underrunsDuringWrites);
            android.util.Log.i("LiquidCastDiagnostic",result+" "+evidence+" "+sound+" "+audioEvidence);
            finish(this,result+"\n"+evidence+"\n"+sound);
        }
    }
}
