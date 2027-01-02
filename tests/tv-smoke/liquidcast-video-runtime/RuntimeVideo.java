package com.liquidglasstv.liquidcastvideoruntime;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.Display;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Test-only original picture + real target demux/decoder. No cast transport, audio or user content. */
public final class RuntimeVideo extends Instrumentation {
    private static final String TARGET="com.liquidglasstv.launcher";
    private static final String PREFIX=TARGET+".liquidcast.miracast.";
    private static final int SECONDS=3;
    private static final class Frame {
        final byte[] bytes;final long pts;
        Frame(byte[] bytes,long pts){this.bytes=bytes;this.pts=pts;}
    }
    private Activity activity;
    private Dialog dialog;
    private SurfaceView surfaceView;
    private ClassLoader loader;
    private Class<?> profileType,clockType,decoderType,demuxType,videoType,allowsType;
    private Method supports,choose;
    private MediaCodecInfo[] codecInfos;
    private int displayW,displayH;
    private float displayFps;
    private int passed,failed,skipped;
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void report(String text){Bundle b=new Bundle();b.putString("stream",text+"\n");sendStatus(0,b);}
    private static void require(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static Object invoke(Method m,Object receiver,Object... args)throws Exception{
        try{return m.invoke(receiver,args);}catch(InvocationTargetException e){
            Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;
            if(cause instanceof Error)throw (Error)cause;throw e;
        }
    }
    private Method method(Class<?> cls,String name,Class<?>... params)throws Exception{
        Method m=cls.getDeclaredMethod(name,params);m.setAccessible(true);return m;
    }
    private Object make(Class<?> cls,Class<?>[] sig,Object... args)throws Exception{
        Constructor<?> c=cls.getDeclaredConstructor(sig);c.setAccessible(true);return c.newInstance(args);
    }
    private Object get(Object obj,String name)throws Exception{
        Field f=obj.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(obj);
    }
    private int val(Object obj,String name)throws Exception{return ((Number)get(obj,name)).intValue();}
    private void initialize()throws Exception{
        loader=getTargetContext().getClassLoader();
        profileType=loader.loadClass(PREFIX+"VideoProfile");clockType=loader.loadClass(PREFIX+"PlayoutClock");
        decoderType=loader.loadClass(PREFIX+"VideoDecoder");demuxType=loader.loadClass(PREFIX+"WfdDemux");
        videoType=loader.loadClass(PREFIX+"WfdDemux$Video");allowsType=loader.loadClass(PREFIX+"VideoProfile$Allows");
        supports=method(loader.loadClass(PREFIX+"VideoProfileProbe"),"supports",MediaCodecInfo[].class,profileType,boolean.class);
        choose=method(profileType,"choose",Iterable.class,int.class,int.class,float.class,allowsType,allowsType);
        codecInfos=new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        Intent intent=new Intent(Intent.ACTION_MAIN).setClassName(TARGET,TARGET+".MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=startActivitySync(intent);waitForIdleSync();
        AtomicReference<Display.Mode> mode=new AtomicReference<>();
        runOnMainSync(()->mode.set(activity.getWindowManager().getDefaultDisplay().getMode()));
        require(mode.get()!=null,"actual display mode unavailable");displayW=mode.get().getPhysicalWidth();displayH=mode.get().getPhysicalHeight();displayFps=mode.get().getRefreshRate();
        report("LGT_VIDEO_DISPLAY width="+displayW+" height="+displayH+" fps="+displayFps);
    }
    private Object profile(int w,int h,int fps)throws Exception{return make(profileType,new Class<?>[]{int.class,int.class,int.class},w,h,fps);}
    private boolean sdkSupported(Object profile,boolean hardware)throws Exception{return (Boolean)invoke(supports,null,codecInfos,profile,hardware);}
    private boolean negotiated(Object profile)throws Exception{
        Object decoder=Proxy.newProxyInstance(loader,new Class<?>[]{allowsType},(p,m,a)->sdkSupported(a[0],false));
        // Fixture has no real-time LAN or sender; only the known exact synthetic offer is allowed.
        // This is a local decode test, not a verified transport budget.
        Object budget=Proxy.newProxyInstance(loader,new Class<?>[]{allowsType},(p,m,a)->true);
        Object chosen=invoke(choose,null,Collections.singletonList(profile),displayW,displayH,displayFps,decoder,budget);
        return chosen==profile;
    }
    private List<Frame> packets(String asset,int expected,int fps)throws Exception{
        List<Frame> frames=new ArrayList<>();AtomicInteger gaps=new AtomicInteger();
        Object video=Proxy.newProxyInstance(loader,new Class<?>[]{videoType},(p,m,a)->{
            if(m.getName().equals("accessUnit")){frames.add(new Frame((byte[])a[0],(Long)a[1]));return null;}
            if(m.getName().equals("gap")){gaps.incrementAndGet();return null;}
            throw new AssertionError("unexpected demux method "+m.getName());
        });
        Object demux=make(demuxType,new Class<?>[]{videoType},video);
        Method feed=method(demuxType,"feed",byte[].class,int.class,int.class),flush=method(demuxType,"flush");
        try(InputStream in=getContext().getAssets().open(asset)){
            byte[] buf=new byte[188*7];
            for(;;){
                int n=0,r;while(n<buf.length&&(r=in.read(buf,n,buf.length-n))>0)n+=r;
                if(n==0)break;
                require(n%188==0,"TS packet alignment");invoke(feed,demux,buf,0,n);
            }
        }
        invoke(flush,demux);
        require(gaps.get()==0&&frames.size()==expected,"source demux count="+frames.size()+" gaps="+gaps.get());
        long first=frames.get(0).pts;
        for(int i=0;i<frames.size();i++){
            long pts=frames.get(i).pts;
            require(pts>=0&&(i==0||pts>frames.get(i-1).pts),"nonmonotonic source PTS");
            require(Math.abs(pts-first-Math.round(i*1_000_000.0/fps))<=24,"source cadence");
        }
        return frames;
    }
    private Surface surface(int w,int h)throws Exception{
        CountDownLatch ready=new CountDownLatch(1);
        runOnMainSync(()->{
            dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
            FrameLayout box=new FrameLayout(activity);box.setBackgroundColor(Color.BLACK);
            surfaceView=new SurfaceView(activity);
            SurfaceHolder holder=surfaceView.getHolder();holder.setFixedSize(w,h);
            holder.addCallback(new SurfaceHolder.Callback(){
                public void surfaceCreated(SurfaceHolder h){}
                public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){if(width==w&&height==h&&holder.getSurface().isValid())ready.countDown();}
                public void surfaceDestroyed(SurfaceHolder h){}
            });
            box.addView(surfaceView,new FrameLayout.LayoutParams(-1,-1));
            dialog.setContentView(box);dialog.show();
            dialog.getWindow().setLayout(-1,-1);dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
        require(ready.await(8,TimeUnit.SECONDS),"native surface "+w+"x"+h+" not ready");
        Surface s=surfaceView.getHolder().getSurface();require(s.isValid(),"invalid native surface");return s;
    }
    private void closeSurface(){if(dialog!=null){runOnMainSync(()->dialog.dismiss());dialog=null;surfaceView=null;}}
    private int pixelEvidence(Surface s,int w,int h,Handler handler)throws Exception{
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try{
            CountDownLatch copied=new CountDownLatch(1);AtomicInteger result=new AtomicInteger(-1);
            PixelCopy.request(s,b,code->{result.set(code);copied.countDown();},handler);
            require(copied.await(5,TimeUnit.SECONDS)&&result.get()==PixelCopy.SUCCESS,"PixelCopy result="+result.get());
            int a=b.getPixel(w/4,h/4),g=b.getPixel(3*w/4,h/4),blue=b.getPixel(w/4,3*h/4),y=b.getPixel(3*w/4,3*h/4);
            require(Color.red(a)>180&&Color.green(a)<75&&Color.blue(a)<75,"red quadrant pixels");
            require(Color.green(g)>180&&Color.red(g)<75&&Color.blue(g)<75,"green quadrant pixels");
            require(Color.blue(blue)>180&&Color.red(blue)<75&&Color.green(blue)<75,"blue quadrant pixels");
            require(Color.red(y)>170&&Color.green(y)>170&&Color.blue(y)<75,"yellow quadrant pixels");
            // Original 2-pixel-wide luma lines, read in the native-sized surface.
            int transitions=0,expected=0,previous=-1;
            for(int i=0;i<32;i++){
                int c=b.getPixel(w/2-32+i*2+1,h/2),level=Color.red(c)>128?1:0;
                if(i==0||level!=previous){if(i>0)transitions++;}previous=level;
                if(level==(i%2))expected++;
            }
            require(transitions>=28&&expected>=28,"native 2-pixel detail transitions="+transitions+" matched="+expected);
            return transitions;
        }finally{b.recycle();}
    }
    private static int crop(MediaFormat f,String edge1,String edge2,String raw){
        return f.containsKey(edge1)&&f.containsKey(edge2)?f.getInteger(edge2)-f.getInteger(edge1)+1:f.getInteger(raw);
    }
    private void playback(Object profile,int w,int h,int fps)throws Exception{
        int expected=SECONDS*fps;String label=w+"x"+h+"@"+fps;
        List<Frame> frames=packets("video-"+w+"x"+h+"-"+fps+".ts",expected,fps);
        report("LGT_VIDEO_DEMUX profile="+label+" frames="+frames.size()+" duration_ms="+(frames.get(frames.size()-1).pts-frames.get(0).pts)/1000);
        Surface renderSurface=surface(w,h);
        Object clock=make(clockType,new Class<?>[]{boolean.class,boolean.class},false,true);
        Object decoder=make(decoderType,new Class<?>[]{Surface.class,clockType,Runnable.class,profileType},renderSurface,clock,(Runnable)()->{},profile);
        Method access=method(decoderType,"accessUnit",byte[].class,long.class),pump=method(decoderType,"pump"),close=method(decoderType,"close");
        HandlerThread thread=new HandlerThread("lgt-video-fixture-callback");thread.start();Handler handler=new Handler(thread.getLooper());
        Map<Long,Long> rendered=Collections.synchronizedMap(new TreeMap<>());
        Set<Long> wanted=new HashSet<>();for(Frame f:frames)wanted.add(f.pts);
        AtomicInteger callbackOther=new AtomicInteger();
        int submitted=0,outputW=0,outputH=0,detail=0,scheduled=0,dropped=0,starts=0,invalid=0,busy=0;
        double lowerFps=0;long startedNs=0,firstTime=0,lastTime=0;
        String codecName="unknown";
        try{
            Frame first=frames.get(0);invoke(access,decoder,first.bytes,first.pts);submitted++;
            // Install independent callback before the first pump, on a dedicated looper.
            // Production input/EOS/render scheduling stays exactly as in the target VideoDecoder.
            MediaCodec codec=(MediaCodec)get(decoder,"codec");require(codec!=null,"target decoder did not initialize");codecName=codec.getName();
            codec.setOnFrameRenderedListener((owner,pts,ns)->{
                if(wanted.contains(pts)&&ns>0){synchronized(rendered){rendered.putIfAbsent(pts,ns);}}
                else callbackOther.incrementAndGet();
            },handler);
            startedNs=System.nanoTime();
            for(int i=1;i<frames.size();i++){
                Frame f=frames.get(i);long due=startedNs+(f.pts-first.pts)*1000;
                while(System.nanoTime()<due){invoke(pump,decoder);Thread.sleep(2);}
                invoke(access,decoder,f.bytes,f.pts);submitted++;invoke(pump,decoder);
            }
            long deadline=SystemClock.elapsedRealtime()+2500;
            while(SystemClock.elapsedRealtime()<deadline){
                invoke(pump,decoder);
                if(val(decoder,"rendered")>=expected&&rendered.size()>=expected)break;
                Thread.sleep(4);
            }
            Thread.sleep(200);
            scheduled=val(decoder,"rendered");dropped=val(decoder,"dropped");starts=val(decoder,"codecStarts");invalid=val(decoder,"invalidTargets");busy=val(decoder,"inputBusy");
            MediaCodec current=(MediaCodec)get(decoder,"codec");require(current!=null&&current==codec,"decoder reset");
            MediaFormat f=current.getOutputFormat();
            outputW=crop(f,"crop-left","crop-right",MediaFormat.KEY_WIDTH);outputH=crop(f,"crop-top","crop-bottom",MediaFormat.KEY_HEIGHT);
            synchronized(rendered){
                if(rendered.size()>=2){
                    for(long time:rendered.values()){if(firstTime==0||time<firstTime)firstTime=time;if(time>lastTime)lastTime=time;}
                    if(lastTime>firstTime)lowerFps=(rendered.size()-1)*1_000_000_000.0/(lastTime-firstTime);
                }
            }
            report(String.format(Locale.ROOT,"LGT_VIDEO_DECODE profile=%s codec=%s output=%dx%d source=%d submitted=%d scheduled=%d dropped=%d starts=%d invalid_targets=%d input_busy=%d realtime_hints=%s low_latency_hint=%s frame_callbacks=%d observed_lower_fps=%.2f",label,codecName,outputW,outputH,expected,submitted,scheduled,dropped,starts,invalid,busy,get(decoder,"realtimeHints"),get(decoder,"lowLatencyHint"),rendered.size(),lowerFps));
            require(outputW==w&&outputH==h,"actual decoder output "+outputW+"x"+outputH+" instead of "+w+"x"+h);
            detail=pixelEvidence(renderSurface,w,h,handler);
            report(String.format(Locale.ROOT,"LGT_VIDEO_METRICS profile=%s sdk_hw=%s codec=%s output=%dx%d source=%d submitted=%d scheduled=%d dropped=%d starts=%d invalid_targets=%d input_busy=%d realtime_hints=%s low_latency_hint=%s frame_callbacks=%d other_callbacks=%d observed_lower_fps=%.2f actual_span_ms=%d detail_transitions=%d",
                    label,sdkSupported(profile,true),codecName,outputW,outputH,expected,submitted,scheduled,dropped,starts,invalid,busy,get(decoder,"realtimeHints"),get(decoder,"lowLatencyHint"),rendered.size(),callbackOther.get(),lowerFps,(lastTime-firstTime)/1_000_000,detail));
            require(submitted==expected&&scheduled==expected&&dropped==0&&starts==1,"actual target scheduling loss/reset");
            // Android may omit render callbacks under contention. Require enough real observations
            // to substantiate smoothness; do not treat scheduled release count as rendered proof.
            require(rendered.size()>=Math.ceil(expected*0.90)&&lowerFps>=fps*0.90,"insufficient actual frame/timing evidence");
        }finally{
            try{invoke(close,decoder);}finally{thread.quitSafely();thread.join(500);closeSurface();}
        }
    }
    private void check(int w,int h,int fps)throws Exception{
        Object p=profile(w,h,fps);String label=w+"x"+h+"@"+fps;
        if(!negotiated(p)){report("LGT_VIDEO_SKIP profile="+label+" display="+displayW+"x"+displayH+"@"+displayFps+" sdk_supported="+sdkSupported(p,false)+" reason=no_exact_common_mode");skipped++;return;}
        try{playback(p,w,h,fps);passed++;report("LGT_VIDEO_PASS profile="+label);}
        catch(Throwable e){failed++;report("LGT_VIDEO_FAIL profile="+label+" "+e.getClass().getSimpleName()+": "+e.getMessage());closeSurface();}
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        int code=Activity.RESULT_CANCELED;
        try{
            initialize();
            check(1920,1080,30);check(1920,1080,60);check(3840,2160,30);check(3840,2160,60);
            require(passed>0&&failed==0,"no verified common high-resolution playback or failed supported profile");
            result.putString("stream","LGT_HIGHRES_PASS passed="+passed+" failed="+failed+" skipped="+skipped+"\n");
            code=Activity.RESULT_OK;
        }catch(Throwable failure){
            result.putString("stream","LGT_HIGHRES_FAIL passed="+passed+" failed="+failed+" skipped="+skipped+" "+failure.getClass().getSimpleName()+": "+failure.getMessage()+"\n");
            code=Activity.RESULT_CANCELED;
        }finally{closeSurface();if(activity!=null)runOnMainSync(()->activity.finish());}
        finish(code,result);
    }
}
