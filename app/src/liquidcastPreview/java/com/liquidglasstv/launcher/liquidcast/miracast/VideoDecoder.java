package com.liquidglasstv.launcher.liquidcast.miracast;

import android.media.*;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;

final class VideoDecoder implements WfdDemux.Video{
        final Surface surface;final PlayoutClock clock;final Runnable started;final VideoProfile profile;MediaCodec codec;byte[] sps,pps;boolean awaitKey=true,first=true;int rendered,dropped,inputBusy,codecStarts,invalidTargets;
        boolean realtimeHints,lowLatencyHint;
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        private int primedOutput=-1;private long primedPts;
        final java.util.concurrent.atomic.AtomicInteger actualRenderSamples=new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicLong maxVideoClockErrorNs=new java.util.concurrent.atomic.AtomicLong();
        final EncodedInputQueue encoded=new EncodedInputQueue(2*WfdDemux.MAX_PES,48);
        VideoDecoder(Surface surface,PlayoutClock clock,Runnable started,VideoProfile profile){this.surface=surface;this.clock=clock;this.started=started;this.profile=profile;}
        @Override public void accessUnit(byte[] data,long pts){
            AvcAccessUnit.Scan nal=AvcAccessUnit.scan(data);
            if(nal.sps!=null)sps=nal.sps;if(nal.pps!=null)pps=nal.pps;
            if(awaitKey&&!nal.key)return;
            try{
                if(codec==null){
                    if(sps==null||pps==null||!surface.isValid())return;
                    clock.observe(pts,System.nanoTime());
                    MediaFormat base=VideoCodecConfiguration.format(profile,sps,pps,false,false);
                    MediaCodecList list=new MediaCodecList(MediaCodecList.REGULAR_CODECS);
                    String name=VideoCodecConfiguration.decoder(list,base);if(name==null)throw new IOException("No AVC decoder for "+profile);
                    codec=MediaCodec.createByCodecName(name);
                    lowLatencyHint=VideoCodecConfiguration.lowLatency(codec.getCodecInfo());realtimeHints=true;
                    try{codec.configure(VideoCodecConfiguration.format(profile,sps,pps,true,lowLatencyHint),surface,null,0);}
                    catch(RuntimeException unsupportedHints){
                        // Some vendor components reject optional real-time hints. Re-create the
                        // unstarted codec once, with the same exact mode and no optional hints.
                        try{codec.release();}finally{codec=null;}
                        if(!surface.isValid())throw unsupportedHints;
                        realtimeHints=false;lowLatencyHint=false;
                        codec=MediaCodec.createByCodecName(name);codec.configure(base,surface,null,0);
                    }
                    codec.start();codecStarts++;
                    codec.setOnFrameRenderedListener((owner,presentationTimeUs,nanoTime)->{
                        long e=clock.presentationErrorNs(presentationTimeUs,nanoTime);
                        if(e!=PlayoutClock.INVALID){actualRenderSamples.incrementAndGet();maxVideoClockErrorNs.accumulateAndGet(Math.abs(e),Math::max);}
                    },new android.os.Handler(android.os.Looper.getMainLooper()));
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
        private void drain(){
            if(primedOutput>=0){
                if(!clock.started(System.nanoTime()))return;
                int output=primedOutput;primedOutput=-1;render(output,primedPts);
            }
            for(int n=0;n<8;n++){
                int output=codec.dequeueOutputBuffer(info,0);
                if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=codec.getOutputFormat();
                    VideoCodecConfiguration.validateOutput(f,profile);
                    continue;
                }
                if(output<0)break;
                if((info.size==0&&(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0){codec.releaseOutputBuffer(output,false);continue;}
                long now=System.nanoTime();
                if(!clock.started(now)){
                    primedOutput=output;primedPts=info.presentationTimeUs;
                    clock.decoderReady(false,now);
                    if(!clock.started(now))return;
                    primedOutput=-1;
                }
                render(output,info.presentationTimeUs);
            }
        }
        @Override public void gap(){awaitKey=true;close();}
        void close(){dropped+=encoded.clear();if(primedOutput>=0){dropped++;primedOutput=-1;}if(codec!=null){try{codec.stop();}catch(RuntimeException ignored){}try{codec.release();}catch(RuntimeException ignored){}codec=null;}}
    }
