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
                if(codec==null){
                    if(sps==null||pps==null||!surface.isValid())return;
                    clock.observe(pts,System.nanoTime());
                    MediaFormat format=MediaFormat.createVideoFormat("video/avc",1280,720);
                    format.setByteBuffer("csd-0",ByteBuffer.wrap(sps));format.setByteBuffer("csd-1",ByteBuffer.wrap(pps));
                    format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,WfdDemux.MAX_PES);
                    MediaCodecList list=new MediaCodecList(MediaCodecList.REGULAR_CODECS);
                    String name=list.findDecoderForFormat(format);if(name==null)throw new IOException("Нет AVC-декодера 720p");
                    codec=MediaCodec.createByCodecName(name);codec.configure(format,surface,null,0);codec.start();codecStarts++;
                    frameThread=new android.os.HandlerThread("lgt-video-render-time");frameThread.start();
                    codec.setOnFrameRenderedListener((owner,presentationTimeUs,nanoTime)->{
                        long e=clock.presentationErrorNs(presentationTimeUs,nanoTime);
                        if(e!=PlayoutClock.INVALID){actualRenderSamples.incrementAndGet();maxVideoClockErrorNs.accumulateAndGet(Math.abs(e),Math::max);}
                    },new android.os.Handler(frameThread.getLooper()));
                }
                clock.observe(pts,System.nanoTime());
                if(!encoded.offer(data,pts)){dropped++;gap();return;}
                awaitKey=false;
            }catch(Exception e){throw new IllegalStateException(e);}
        }
        void pump(){
            if(codec==null)return;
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
        private void render(int output,long pts){
            long now=System.nanoTime(),target=clock.target(pts,now);
            if(target==PlayoutClock.INVALID){codec.releaseOutputBuffer(output,false);dropped++;invalidTargets++;return;}
            codec.releaseOutputBuffer(output,Math.max(now,target));rendered++;
            if(first){first=false;started.run();}
        }
        private boolean readyToRender(long pts){
            long now=System.nanoTime();
            if(!clock.started(now)||!clock.audioMasterReady())return false;
            long t=clock.target(pts,now);
            // Hold only the next output buffer. This avoids submitting video far ahead of
            // the measured audio clock, while compressed input remains bounded.
            return t==PlayoutClock.INVALID||t-now<=30_000_000L;
        }
        private void drain(){
            if(primedOutput>=0){
                if(!readyToRender(primedPts))return;
                int output=primedOutput;primedOutput=-1;render(output,primedPts);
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
                if(!readyToRender(info.presentationTimeUs)){
                    primedOutput=output;primedPts=info.presentationTimeUs;return;
                }
                render(output,info.presentationTimeUs);
            }
        }
        @Override public void gap(){awaitKey=true;close();}
        void close(){dropped+=encoded.clear();if(primedOutput>=0){dropped++;primedOutput=-1;}if(codec!=null){try{codec.stop();}catch(RuntimeException ignored){}try{codec.release();}catch(RuntimeException ignored){}codec=null;}if(frameThread!=null){frameThread.quitSafely();try{frameThread.join(500);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}frameThread=null;}}
    }
