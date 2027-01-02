package com.liquidglasstv.launcher.liquidcast.miracast;

import android.media.*;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Narrow AAC-LC audio playback. No microphone, audio capture, offload or protected path. */
final class AacPlayer implements WfdDemux.Audio, AutoCloseable {
    private static final int RATE=AacAdts.RATE, CHANNELS=AacAdts.CHANNELS;
    private static final int MAX_PCM_BUFFER=96000, PCM_FRAME=4;
    // Last measured active stall: 277 ms; two AAC frames provide ~43 ms reserve.
    // Start with at least 320 ms of real PCM, request 360 ms, never exceed 500 ms.
    private static final int START_FRAMES=PcmPlayoutQueue.START_RESERVE_FRAMES;
    private static final int MIN_PCM_BUFFER=RATE*PcmPlayoutQueue.REQUESTED_BUFFER_MS/1000*PCM_FRAME, PRIME_BYTES=START_FRAMES*PCM_FRAME;
    private static final class PrimedPcm{
        final byte[] bytes;final long pts;
        PrimedPcm(byte[] bytes,long pts){this.bytes=bytes;this.pts=pts;}
    }
    private final java.util.ArrayDeque<PrimedPcm> primed=new java.util.ArrayDeque<>();
    private int primedBytes;
    private PrimedPcm blocked;
    private volatile boolean sinkRunning, producerEosComplete;
    private volatile RuntimeException sinkFailure;
    private Thread sinkWriter, sinkObserver;
    private volatile long sinkPumpGapNs, nativeWriteMaxNs, timestampQueryMaxNs, minReserveFrames=Long.MAX_VALUE, sinkStartFrames;
    private volatile int effectiveBufferFrames, effectiveStartFrames;
    private long lastSinkPumpNs;
    private final AudioTimestamp audioTimestamp=new AudioTimestamp();
    private long lastTimestampFrame=-1,maxAudioClockErrorNs,maxPlayingPumpGapNs,lastTimestampPollNs,maxAudioResidualNs,expectedNextPts=-1,initialAudioOffsetNs=PlayoutClock.INVALID;
    private int audioTimestampSamples;
    private final AacAdts adts=new AacAdts(this::frame);
    private final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    private final Runnable started;
    private final PlayoutClock clock;
    private final PcmPlayoutQueue pcmQueue=new PcmPlayoutQueue(true);
    private final EncodedInputQueue encoded=new EncodedInputQueue(64*1024,64);
    private final AudioManager manager;
    private final AudioFocusRequest focus;
    private boolean ownsFocus;
    private MediaCodec codec;
    private AudioTrack track;
    private boolean first=true, ending, eosSent, eosDecoded;
    private long lastSubmittedPts;
    volatile long pcmFramesQueued, playedFrames;
    long decodedFrames, maxPumpGapNs;
    private long lastPumpNs, trackWrittenBase;
    volatile int underrunsDuringWrites, trackStarts;
    volatile long playStartErrorNs=PlayoutClock.INVALID;
    int dropped, inputBusy, codecStarts, invalidTargets;
    AacPlayer(Context context,PlayoutClock clock,Runnable started,Runnable focusLost){
        this.clock=clock;this.started=started;
        manager=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setOnAudioFocusChangeListener(change->{if(change<0)focusLost.run();},new Handler(Looper.getMainLooper())).build();
    }
    private static MediaFormat aacFormat(){
        MediaFormat f=MediaFormat.createAudioFormat("audio/mp4a-latm",RATE,CHANNELS);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        // MPEG-4 AudioSpecificConfig: LC, sample rate index 3 (48000), stereo.
        f.setByteBuffer("csd-0",ByteBuffer.wrap(new byte[]{0x11,(byte)0x90}));
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,AacAdts.MAX_FRAME);
        return f;
    }
    static boolean supported(){
        try{
            int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
            return min>0&&min<=MAX_PCM_BUFFER&&new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(aacFormat())!=null;
        }catch(RuntimeException missing){return false;}
    }
    @Override public void accessUnit(byte[] bytes,long ptsUs){adts.feed(bytes,ptsUs);}
    private void frame(byte[] raw,long ptsUs){
        try{
            clock.observe(ptsUs,System.nanoTime());
            if(codec==null){
                MediaFormat format=aacFormat();
                String decoder=new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format);
                if(decoder==null)throw new IOException("Нет AAC-LC декодера");
                codec=MediaCodec.createByCodecName(decoder);codec.configure(format,null,null,0);codec.start();codecStarts++;
            }
            if(!encoded.offer(raw,ptsUs)){dropped++;throw new IllegalStateException("AAC input queue full; no silent input loss");}
        }catch(Exception e){closePipeline();throw new IllegalStateException("AAC: "+e.getMessage(),e);}
    }
    void prepare(){
        // Build/focus the known PCM sink before starting the transport clock. Decoder output
        // is still validated; a different format fails closed rather than changing the sink.
        createOutput(MediaFormat.createAudioFormat("audio/raw",RATE,CHANNELS));
    }
    private void createOutput(MediaFormat output){
        if(!ownsFocus){
            if(manager==null||manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw new IllegalStateException("Нет разрешения аудиофокуса");
            ownsFocus=true;
        }
        int rate=output.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int channels=output.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int encoding=output.containsKey(MediaFormat.KEY_PCM_ENCODING)?output.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
        if(rate!=RATE||channels!=CHANNELS||encoding!=AudioFormat.ENCODING_PCM_16BIT)
            throw new IllegalStateException("Неподдерживаемый формат PCM (требуется stereo 48 kHz, 16-bit)");
        if(track!=null)return;
        trackWrittenBase=pcmQueue.writtenFrames;
        int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_STEREO,encoding);
        if(min<=0||min>MAX_PCM_BUFFER)throw new IllegalStateException("Нет ограниченного PCM-буфера");
        int size=(Math.max(MIN_PCM_BUFFER,min)+PCM_FRAME-1)/PCM_FRAME*PCM_FRAME;
        if(size>MAX_PCM_BUFFER)throw new IllegalStateException("PCM-буфер превышает лимит");
        track=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(encoding).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(size).build();
        effectiveBufferFrames=track.getBufferSizeInFrames();
        if(track.getState()!=AudioTrack.STATE_INITIALIZED||effectiveBufferFrames<START_FRAMES||effectiveBufferFrames>MAX_PCM_BUFFER/PCM_FRAME)throw new IllegalStateException("Вывод звука недоступен");
        // Match the native and application pre-roll; don't call play on an underfilled sink.
        effectiveStartFrames=android.os.Build.VERSION.SDK_INT>=31
                ?track.setStartThresholdInFrames(START_FRAMES):effectiveBufferFrames;
        if(effectiveStartFrames<START_FRAMES||effectiveStartFrames>effectiveBufferFrames)
            throw new IllegalStateException("Invalid native PCM start threshold");
        startSinkWorkers(track);
    }
    private void startSinkWorkers(AudioTrack output){
        sinkFailure=null;sinkRunning=true;lastSinkPumpNs=0;
        sinkWriter=new Thread(()->{
            try{
                try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);}
                catch(RuntimeException ignored){/* no privilege needed */}
                while(sinkRunning){pumpPcm(output);Thread.sleep(3);}
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            catch(RuntimeException failure){sinkFailure=failure;sinkRunning=false;}
        },"lgt-liquidcast-pcm-writer");
        // Timestamp/position observations cannot hold up FIFO delivery, even when a native
        // timestamp query stalls. AudioTrack lifetime is owned by the codec worker after joins.
        sinkObserver=new Thread(()->{
            try{
                while(sinkRunning){observeSink(output);Thread.sleep(10);}
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            catch(RuntimeException failure){sinkFailure=failure;sinkRunning=false;}
        },"lgt-liquidcast-pcm-observer");
        sinkWriter.start();sinkObserver.start();
    }
    private void checkSink(){
        RuntimeException failure=sinkFailure;
        if(failure!=null)throw new IllegalStateException("PCM sink: "+failure.getMessage(),failure);
    }
    private void stopSinkWorkers(){
        sinkRunning=false;
        boolean interrupted=false;
        for(Thread t:new Thread[]{sinkWriter,sinkObserver}){
            if(t==null)continue;t.interrupt();
            while(t.isAlive()){
                try{t.join();}
                catch(InterruptedException cancelled){interrupted=true;}
            }
        }
        sinkWriter=null;sinkObserver=null;
        if(interrupted)Thread.currentThread().interrupt();
    }
    private void pumpPcm(AudioTrack output){
        long before=System.nanoTime();
        boolean playing=trackStarts>0;
        boolean active=!producerEosComplete||pcmQueue.pendingBytes()>0;
        if(lastSinkPumpNs!=0&&playing&&active)sinkPumpGapNs=Math.max(sinkPumpGapNs,before-lastSinkPumpNs);
        lastSinkPumpNs=before;
        // Count underruns while more PCM is expected, even when the queue is empty.
        // Once EOS and all data are accepted, a natural tail must not count as a future gap.
        if(playing&&active)underrunsDuringWrites=Math.max(underrunsDuringWrites,output.getUnderrunCount());
        long writtenBefore=pcmQueue.writtenFrames;
        pcmQueue.pump(before,(bytes,offset,count)->{
            long writeStart=System.nanoTime();
            int wrote=output.write(bytes,offset,count,AudioTrack.WRITE_NON_BLOCKING);
            nativeWriteMaxNs=Math.max(nativeWriteMaxNs,System.nanoTime()-writeStart);
            return wrote;
        });
        pcmFramesQueued=pcmQueue.writtenFrames;
        if(playing&&pcmFramesQueued>writtenBefore)underrunsDuringWrites=Math.max(underrunsDuringWrites,output.getUnderrunCount());
        long now=System.nanoTime(), firstTarget=pcmQueue.firstWrittenTargetNs;
        if(output.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING&&firstTarget!=PlayoutClock.INVALID
                &&now>=firstTarget&&(pcmFramesQueued-trackWrittenBase>=effectiveStartFrames||producerEosComplete)){
            sinkStartFrames=pcmFramesQueued-trackWrittenBase;
            playStartErrorNs=now-firstTarget;output.play();trackStarts++;
            if(first){first=false;started.run();}
        }
    }
    private void observeSink(AudioTrack output){
        if(output.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)return;
        long now=System.nanoTime(),firstTarget=pcmQueue.firstWrittenTargetNs;
        long written=pcmQueue.writtenFrames,head=trackWrittenBase+Integer.toUnsignedLong(output.getPlaybackHeadPosition());
        playedFrames=Math.max(playedFrames,head);
        if(!producerEosComplete||pcmQueue.pendingBytes()>0)
            minReserveFrames=Math.min(minReserveFrames,Math.max(0, written-head));
        if(now-lastTimestampPollNs>=(clock.audioMasterReady()?50_000_000L:30_000_000L)){
            lastTimestampPollNs=now;
            long queryStart=System.nanoTime();
            boolean available=output.getTimestamp(audioTimestamp);
            timestampQueryMaxNs=Math.max(timestampQueryMaxNs,System.nanoTime()-queryStart);
            if(available&&firstTarget!=PlayoutClock.INVALID&&audioTimestamp.framePosition>=1024
                    &&audioTimestamp.framePosition<=pcmQueue.writtenFrames-trackWrittenBase
                    &&audioTimestamp.framePosition>lastTimestampFrame&&audioTimestamp.nanoTime>0){
                long expected=firstTarget+audioTimestamp.framePosition*1_000_000_000L/RATE;
                long measured=audioTimestamp.nanoTime-expected;
                maxAudioClockErrorNs=Math.max(maxAudioClockErrorNs,Math.abs(measured));
                if(initialAudioOffsetNs==PlayoutClock.INVALID)initialAudioOffsetNs=measured;
                maxAudioResidualNs=Math.max(maxAudioResidualNs,Math.abs(clock.anchorAudio(expected,audioTimestamp.nanoTime)));
                lastTimestampFrame=audioTimestamp.framePosition;audioTimestampSamples++;
            }
        }
    }
    String finishEvidence(){
        stopSinkWorkers();
        if(track!=null&&trackStarts>0){
            try{playedFrames=Math.max(playedFrames,trackWrittenBase+Integer.toUnsignedLong(track.getPlaybackHeadPosition()));}
            catch(RuntimeException failure){if(sinkFailure==null)sinkFailure=failure;}
        }
        pcmFramesQueued=pcmQueue.writtenFrames;
        return evidence();
    }
    void verifySink(){checkSink();}
    int droppedTotal(){return dropped+pcmQueue.dropped;}
    String evidence(){
        return "decoded="+decodedFrames+" written="+pcmFramesQueued+" played="+playedFrames
                +" pendingBytes="+(pcmQueue.pendingBytes()+primedBytes+(blocked==null?0:blocked.bytes.length))+" encodedPending="+encoded.pendingUnits()
                +" invalidPts="+invalidTargets+" pcmLate="+pcmQueue.lateDrops+" pcmOverflow="+pcmQueue.overflowDrops
                +" dropped="+droppedTotal()+" busy="+inputBusy+" maxPumpGapMs="+(maxPumpGapNs/1_000_000)
                +" activePumpGapMs="+(maxPlayingPumpGapNs/1_000_000)+" audioTimestampSamples="+audioTimestampSamples+" audioClockErrorMs="+(maxAudioClockErrorNs/1_000_000)
                +" audioResidualMs="+(maxAudioResidualNs/1_000_000)+" initialAudioOffsetMs="+(initialAudioOffsetNs/1_000_000)
                +" sinkGapMs="+(sinkPumpGapNs/1_000_000)+" nativeWriteMaxMs="+(nativeWriteMaxNs/1_000_000)+" timestampQueryMaxMs="+(timestampQueryMaxNs/1_000_000)
                +" sinkStartFrames="+sinkStartFrames+" sinkThresholdFrames="+effectiveStartFrames+" sinkBufferFrames="+effectiveBufferFrames+" sinkMinReserveFrames="+(minReserveFrames==Long.MAX_VALUE?-1:minReserveFrames)
                +" pcmBackpressure="+pcmQueue.backpressureEvents+" pcmPeakBytes="+pcmQueue.peakAllocatedBytes
                +" audioRatePermille="+Math.round(clock.audioSlope()*1000)+" starts="+trackStarts+" startErrorMs="+(playStartErrorNs/1_000_000)
                +" underrunsDuringWrites="+underrunsDuringWrites+" eos="+(eosDecoded?1:0);
    }
    void pump(){
        long now=System.nanoTime();
        checkSink();
        if(lastPumpNs!=0){maxPumpGapNs=Math.max(maxPumpGapNs,now-lastPumpNs);
            if(trackStarts>0)maxPlayingPumpGapNs=Math.max(maxPlayingPumpGapNs,now-lastPumpNs);}
        lastPumpNs=now;
        if(codec==null)return;
        if(!drain())return;
        encoded.pump(16,(raw,pts)->{
            if(!clock.canSubmit(pts,System.nanoTime()))return false;
            int i=codec.dequeueInputBuffer(0);
            if(i<0){inputBusy++;return false;}
            ByteBuffer input=codec.getInputBuffer(i);
            if(input==null||input.capacity()<raw.length)throw new IllegalStateException("AAC кадр превышает буфер");
            input.clear();input.put(raw);codec.queueInputBuffer(i,0,raw.length,pts,0);lastSubmittedPts=pts;
            return true;
        });
        if(ending&&!eosSent&&encoded.pendingUnits()==0){
            int i=codec.dequeueInputBuffer(0);
            if(i>=0){codec.queueInputBuffer(i,0,0,lastSubmittedPts+1024_000_000L/RATE,MediaCodec.BUFFER_FLAG_END_OF_STREAM);eosSent=true;}
        }
        drain();checkSink();
    }
    boolean acceptsInput(){return blocked==null&&encoded.pendingUnits()<32&&encoded.pendingBytes()<32*1024;}
    void finishInput(){ending=true;}
    private boolean enqueuePcm(byte[] bytes,long pts){
        long t=clock.audioTarget(pts,System.nanoTime());
        if(t==PlayoutClock.INVALID){dropped++;invalidTargets++;throw new IllegalStateException("Invalid PCM timeline");}
        return pcmQueue.offerRetained(bytes,t);
    }
    private boolean flushPrimed(){
        if(!clock.started(System.nanoTime()))return true;
        while(!primed.isEmpty()){
            PrimedPcm unit=primed.peekFirst();if(!enqueuePcm(unit.bytes,unit.pts))return false;
            primed.removeFirst();primedBytes-=unit.bytes.length;
        }
        if(blocked!=null){if(!enqueuePcm(blocked.bytes,blocked.pts))return false;blocked=null;}
        if(eosDecoded)producerEosComplete=true;
        return true;
    }
    private boolean drain(){
        if(!flushPrimed())return false;
        for(int n=0;n<16;n++){
            // Retain only the bounded pre-roll; backpressure the decoder while AVC is priming.
            if(primedBytes>=PRIME_BYTES&&!clock.started(System.nanoTime()))return true;
            int i=codec.dequeueOutputBuffer(info,0);
            if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){createOutput(codec.getOutputFormat());continue;}
            if(i<0)break;
            try{
                boolean eos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                if(info.size==0||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0){
                    if(eos){eosDecoded=true;if(primedBytes>0)clock.decoderReady(true,System.nanoTime());}
                    continue;
                }
                if(track==null)createOutput(codec.getOutputFormat());
                ByteBuffer pcm=codec.getOutputBuffer(i);
                if(pcm==null||info.offset<0||info.size<0||info.offset>pcm.capacity()-info.size||info.size%PCM_FRAME!=0)
                    throw new IllegalStateException("Некорректный PCM-буфер");
                pcm.limit(info.offset+info.size);pcm.position(info.offset);
                decodedFrames+=info.size/PCM_FRAME;
                // A decoded PCM discontinuity is an explicit failure, not a skipped chunk.
                if(expectedNextPts>=0&&Math.abs(info.presentationTimeUs-expectedNextPts)>2000)
                    throw new IllegalStateException("PCM timestamp discontinuity");
                expectedNextPts=info.presentationTimeUs+(info.size/PCM_FRAME)*1_000_000L/RATE;
                if(info.size>PcmPlayoutQueue.MAX_BYTES){dropped++;throw new IllegalStateException("PCM output bound exceeded");}
                byte[] bytes=new byte[info.size];pcm.get(bytes);
                if(!clock.started(System.nanoTime())){
                    if(bytes.length>PcmPlayoutQueue.MAX_BYTES-primedBytes)throw new IllegalStateException("PCM pre-roll bound exceeded");
                    primed.addLast(new PrimedPcm(bytes,info.presentationTimeUs));primedBytes+=bytes.length;
                    if(primedBytes>=PRIME_BYTES||eos)clock.decoderReady(true,System.nanoTime());
                }else{
                    if(!flushPrimed()||!enqueuePcm(bytes,info.presentationTimeUs)){
                        blocked=new PrimedPcm(bytes,info.presentationTimeUs);if(eos)eosDecoded=true;return false;
                    }
                }
                if(eos)eosDecoded=true;
            }finally{codec.releaseOutputBuffer(i,false);}
        }
        return flushPrimed();
    }
    @Override public void gap(){adts.reset();closePipeline();}
    private void releaseTrack(){
        stopSinkWorkers();
        if(track!=null){
            try{track.pause();track.flush();}catch(RuntimeException ignored){}
            try{track.release();}catch(RuntimeException ignored){}track=null;
        }
    }
    private void closePipeline(){
        releaseTrack();
        dropped+=encoded.clear()+primed.size()+(blocked==null?0:1);primed.clear();primedBytes=0;blocked=null;pcmQueue.clear();eosSent=false;eosDecoded=false;producerEosComplete=false;expectedNextPts=-1;
        if(codec!=null){
            try{codec.stop();}catch(RuntimeException ignored){}
            try{codec.release();}catch(RuntimeException ignored){}codec=null;
        }
    }
    @Override public void close(){
        adts.reset();closePipeline();
        if(ownsFocus){ownsFocus=false;try{manager.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}}
    }
}
