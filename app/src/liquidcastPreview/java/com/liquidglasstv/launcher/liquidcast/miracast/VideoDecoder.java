package com.liquidglasstv.launcher.liquidcast.miracast;

import android.media.*;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;

final class VideoDecoder implements WfdDemux.Video{
        final Surface surface;final PlayoutClock clock;final Runnable started;MediaCodec codec;byte[] sps,pps;boolean awaitKey=true,first=true;int rendered,dropped,inputBusy,codecStarts,invalidTargets;
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        private int primedOutput=-1;private long primedPts;
        private android.os.HandlerThread frameThread;
        private android.os.Handler frameHandler;
        private boolean prioritySet;
        private final VideoFramePacer pacer=new VideoFramePacer();
        private final Object renderLock=new Object();
        private final LinkedHashMap<Long,Long> renderObservations=new LinkedHashMap<>();
        private final LinkedHashSet<Long> seenRenderPts=new LinkedHashSet<>();
        final java.util.concurrent.atomic.AtomicInteger rawRenderCallbacks=new java.util.concurrent.atomic.AtomicInteger(),unmeasuredRenderSamples=new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicLong maxVideoPredictionErrorNs=new java.util.concurrent.atomic.AtomicLong();
        final java.util.concurrent.atomic.AtomicInteger actualRenderSamples=new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicLong maxVideoClockErrorNs=new java.util.concurrent.atomic.AtomicLong();
        final EncodedInputQueue encoded=new EncodedInputQueue(2*WfdDemux.MAX_PES,48);
        VideoDecoder(Surface surface,PlayoutClock clock,Runnable started){this.surface=surface;this.clock=clock;this.started=started;}
        private List<byte[]> units(byte[] a){
            List<byte[]> out=new ArrayList<>();int start=-1,startCode=0;
            for(int i=0;i+3<a.length;i++){
                int length=a[i]==0&&a[i+1]==0&&a[i+2]==1?3:(a[i]==0&&a[i+1]==0&&a[i+2]==0&&a[i+3]==1?4:0);
                if(length==0)continue;
                if(start>=0&&i>start+startCode)out.add(Arrays.copyOfRange(a,start+startCode,i));
                start=i;startCode=length;i+=length-1;
            }
            if(start>=0&&a.length>start+startCode)out.add(Arrays.copyOfRange(a,start+startCode,a.length));return out;
        }
        private byte[] csd(byte[] nal){byte[] a=new byte[nal.length+4];a[3]=1;System.arraycopy(nal,0,a,4,nal.length);return a;}
        @Override public void accessUnit(byte[] data,long pts){
            boolean key=false;
            for(byte[] nal:units(data)){if(nal.length==0)continue;int type=nal[0]&31;if(type==7&&nal.length<4096)sps=csd(nal);else if(type==8&&nal.length<4096)pps=csd(nal);else if(type==5)key=true;}
            if(awaitKey&&!key)return;
            try{
                if(!prioritySet){
                    prioritySet=true;
                    try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);}
                    catch(RuntimeException ignored){/* device policy may retain normal priority */}
                }
                if(codec==null){
                    if(sps==null||pps==null||!surface.isValid())return;
                    clock.observe(pts,System.nanoTime());
                    MediaFormat format=MediaFormat.createVideoFormat("video/avc",1280,720);
                    format.setByteBuffer("csd-0",ByteBuffer.wrap(sps));format.setByteBuffer("csd-1",ByteBuffer.wrap(pps));
                    format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,WfdDemux.MAX_PES);
                    MediaCodecList list=new MediaCodecList(MediaCodecList.REGULAR_CODECS);
                    String name=list.findDecoderForFormat(format);if(name==null)throw new IOException("Нет AVC-декодера 720p");
                    codec=MediaCodec.createByCodecName(name);codec.configure(format,surface,null,0);
                    frameThread=new android.os.HandlerThread("lgt-video-render-time");frameThread.start();
                    frameHandler=new android.os.Handler(frameThread.getLooper());
                    codec.setOnFrameRenderedListener((owner,presentationTimeUs,nanoTime)->observeRender(presentationTimeUs,nanoTime),frameHandler);
                    codec.start();codecStarts++;
                }
                clock.observe(pts,System.nanoTime());
                if(!encoded.offer(data,pts)){dropped++;gap();return;}
                awaitKey=false;
            }catch(Exception e){throw new IllegalStateException(e);}
        }
        void pump(){
            if(codec==null)return;
            measureRenderObservations(false);
            drain();
            encoded.pump(8,(data,pts)->{
                if(!clock.canSubmit(pts,System.nanoTime()))return false;
                int i=codec.dequeueInputBuffer(0);
                if(i<0){inputBusy++;return false;}
                ByteBuffer buffer=codec.getInputBuffer(i);
                if(buffer==null||buffer.capacity()<data.length)throw new IllegalStateException("Кадр больше буфера");
                buffer.clear();buffer.put(data);codec.queueInputBuffer(i,0,data.length,pts,0);return true;
            });
            drain();
        }
        private void observeRender(long pts,long actualNs){
            if(pts<0||actualNs<=0){unmeasuredRenderSamples.incrementAndGet();return;}
            long predictionError=clock.presentationErrorNs(pts,actualNs);
            if(predictionError!=PlayoutClock.INVALID)maxVideoPredictionErrorNs.accumulateAndGet(Math.abs(predictionError),Math::max);
            synchronized(renderLock){
                // Only count unique, actual callbacks. No scheduled buffer is a rendered-frame sample.
                if(!seenRenderPts.add(pts))return;
                rawRenderCallbacks.incrementAndGet();
                while(seenRenderPts.size()>512){Iterator<Long> it=seenRenderPts.iterator();it.next();it.remove();}
                if(renderObservations.size()>=256){Iterator<Long> it=renderObservations.keySet().iterator();it.next();it.remove();unmeasuredRenderSamples.incrementAndGet();}
                renderObservations.put(pts,actualNs);
            }
        }
        private void measureRenderObservations(boolean finishing){
            synchronized(renderLock){
                Iterator<Map.Entry<Long,Long>> it=renderObservations.entrySet().iterator();
                while(it.hasNext()){
                    Map.Entry<Long,Long> item=it.next();
                    long error=clock.measuredPresentationErrorNs(item.getKey(),item.getValue(),finishing);
                    if(error!=PlayoutClock.INVALID){
                        actualRenderSamples.incrementAndGet();
                        maxVideoClockErrorNs.accumulateAndGet(Math.abs(error),Math::max);
                        it.remove();
                    }else if(finishing){unmeasuredRenderSamples.incrementAndGet();it.remove();}
                }
            }
        }
        private boolean renderWhenReady(int output,long pts){
            long now=System.nanoTime(),target=clock.videoTarget(pts,now);
            long slot=pacer.plan(target,now);
            if(slot==VideoFramePacer.WAIT)return false;
            if(slot==VideoFramePacer.DROP){codec.releaseOutputBuffer(output,false);dropped++;invalidTargets++;return true;}
            // MediaCodec's timed release can coalesce same-vsync buffers. This slot is distinct
            // from the previous release, even if the worker woke after several frames became due.
            codec.releaseOutputBuffer(output,slot);pacer.submitted(slot);rendered++;
            if(first){first=false;started.run();}
            return true;
        }
        private void drain(){
            if(primedOutput>=0){
                if(!renderWhenReady(primedOutput,primedPts))return;
                primedOutput=-1;
            }
            for(int n=0;n<8;n++){
                int output=codec.dequeueOutputBuffer(info,0);
                if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=codec.getOutputFormat();
                    if(f.getInteger(MediaFormat.KEY_WIDTH)>1280||f.getInteger(MediaFormat.KEY_HEIGHT)>720)throw new IllegalStateException("Неразрешённое разрешение");
                    continue;
                }
                if(output<0)break;
                if((info.size==0&&(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0){codec.releaseOutputBuffer(output,false);continue;}
                long now=System.nanoTime();
                if(!clock.started(now))clock.decoderReady(false,now);
                if(!renderWhenReady(output,info.presentationTimeUs)){
                    primedOutput=output;primedPts=info.presentationTimeUs;return;
                }
            }
        }
        @Override public void gap(){awaitKey=true;close();}
        void close(){
            dropped+=encoded.clear();if(primedOutput>=0){dropped++;primedOutput=-1;}
            if(codec!=null){
                // On API34 render callbacks are only guaranteed while the codec is still executing.
                // Allow a recent scheduled slot to be presented and drain already-enqueued callbacks
                // before stopping; cancellation is bounded to 150 ms, never wait on codec callbacks indefinitely.
                long last=pacer.lastSubmitted(),now=System.nanoTime();
                if(last!=PlayoutClock.INVALID&&rawRenderCallbacks.get()<rendered){
                    long waitMs=Math.min(100,Math.max(0,(last+80_000_000L-now+999_999L)/1_000_000L));
                    try{if(waitMs>0)Thread.sleep(waitMs);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
                }
                if(frameHandler!=null){java.util.concurrent.CountDownLatch barrier=new java.util.concurrent.CountDownLatch(1);
                    if(frameHandler.post(barrier::countDown))try{barrier.await(50,java.util.concurrent.TimeUnit.MILLISECONDS);}
                    catch(InterruptedException interrupted){Thread.currentThread().interrupt();}}
                try{codec.stop();}catch(RuntimeException ignored){}try{codec.release();}catch(RuntimeException ignored){}codec=null;
            }
            if(frameThread!=null){frameThread.quitSafely();try{frameThread.join(150);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}frameThread=null;frameHandler=null;}
            measureRenderObservations(true);pacer.clear();
        }
    }
