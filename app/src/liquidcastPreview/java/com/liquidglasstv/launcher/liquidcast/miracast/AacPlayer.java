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
    private static final int MIN_PCM_BUFFER=57600, PRIME_BYTES=57600;
    private static final class PrimedPcm{
        final byte[] bytes;final long pts;
        PrimedPcm(byte[] bytes,long pts){this.bytes=bytes;this.pts=pts;}
    }
    private final java.util.ArrayDeque<PrimedPcm> primed=new java.util.ArrayDeque<>();
    private int primedBytes;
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
    long pcmFramesQueued, decodedFrames, playedFrames, maxPumpGapNs;
    private long lastPumpNs, trackWrittenBase;
    int underrunsDuringWrites, trackStarts;
    long playStartErrorNs=PlayoutClock.INVALID;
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
            if(!encoded.offer(raw,ptsUs)){dropped++;return;}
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
        if(track.getState()!=AudioTrack.STATE_INITIALIZED||track.getBufferSizeInFrames()<RATE*240/1000||track.getBufferSizeInFrames()>MAX_PCM_BUFFER/PCM_FRAME)throw new IllegalStateException("Вывод звука недоступен");
        // Android 12+ normally waits for a full buffer. Use a small bounded start threshold
        // after pre-filling; older releases keep their native threshold.
        if(android.os.Build.VERSION.SDK_INT>=31){
            int threshold=Math.min(track.getBufferSizeInFrames(),RATE*240/1000);
            if(threshold>0)track.setStartThresholdInFrames(threshold);
        }
    }
    private void pumpPcm(){
        if(track==null)return;
        pcmQueue.pump(System.nanoTime(),(bytes,offset,count)->{
            int wrote=track.write(bytes,offset,count,AudioTrack.WRITE_NON_BLOCKING);
            if(wrote>0&&track.getPlayState()==AudioTrack.PLAYSTATE_PLAYING)
                underrunsDuringWrites=Math.max(underrunsDuringWrites,track.getUnderrunCount());
            return wrote;
        });
        pcmFramesQueued=pcmQueue.writtenFrames;
        long now=System.nanoTime(), firstTarget=pcmQueue.firstWrittenTargetNs;
        if(track.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING&&firstTarget!=PlayoutClock.INVALID
                &&now>=firstTarget&&(pcmFramesQueued-trackWrittenBase>=RATE*240/1000||eosDecoded)){
            playStartErrorNs=now-firstTarget;track.play();trackStarts++;
            if(first){first=false;started.run();}
        }
        if(track.getPlayState()==AudioTrack.PLAYSTATE_PLAYING){
            playedFrames=Math.max(playedFrames,trackWrittenBase+Integer.toUnsignedLong(track.getPlaybackHeadPosition()));
            if(now-lastTimestampPollNs>=(clock.audioMasterReady()?50_000_000L:30_000_000L)){lastTimestampPollNs=now;
            if(track.getTimestamp(audioTimestamp)&&audioTimestamp.framePosition>=1024
                    &&audioTimestamp.framePosition<=pcmFramesQueued-trackWrittenBase
                    &&audioTimestamp.framePosition>lastTimestampFrame&&audioTimestamp.nanoTime>0){
                long expected=firstTarget+audioTimestamp.framePosition*1_000_000_000L/RATE;
                long measured=audioTimestamp.nanoTime-expected;
                maxAudioClockErrorNs=Math.max(maxAudioClockErrorNs,Math.abs(measured));
                if(initialAudioOffsetNs==PlayoutClock.INVALID)initialAudioOffsetNs=measured;
                maxAudioResidualNs=Math.max(maxAudioResidualNs,Math.abs(clock.anchorAudio(expected,audioTimestamp.nanoTime)));
                lastTimestampFrame=audioTimestamp.framePosition;audioTimestampSamples++;
            }}
        }
    }
    int droppedTotal(){return dropped+pcmQueue.dropped;}
    String evidence(){
        return "decoded="+decodedFrames+" written="+pcmFramesQueued+" played="+playedFrames
                +" pendingBytes="+(pcmQueue.pendingBytes()+primedBytes)+" encodedPending="+encoded.pendingUnits()
                +" invalidPts="+invalidTargets+" pcmLate="+pcmQueue.lateDrops+" pcmOverflow="+pcmQueue.overflowDrops
                +" dropped="+droppedTotal()+" busy="+inputBusy+" maxPumpGapMs="+(maxPumpGapNs/1_000_000)
                +" activePumpGapMs="+(maxPlayingPumpGapNs/1_000_000)+" audioTimestampSamples="+audioTimestampSamples+" audioClockErrorMs="+(maxAudioClockErrorNs/1_000_000)
                +" audioResidualMs="+(maxAudioResidualNs/1_000_000)+" initialAudioOffsetMs="+(initialAudioOffsetNs/1_000_000)
                +" audioRatePermille="+Math.round(clock.audioSlope()*1000)+" starts="+trackStarts+" startErrorMs="+(playStartErrorNs/1_000_000)
                +" underrunsDuringWrites="+underrunsDuringWrites+" eos="+(eosDecoded?1:0);
    }
    void pump(){
        long now=System.nanoTime();
        if(lastPumpNs!=0){maxPumpGapNs=Math.max(maxPumpGapNs,now-lastPumpNs);
            if(trackStarts>0)maxPlayingPumpGapNs=Math.max(maxPlayingPumpGapNs,now-lastPumpNs);}
        lastPumpNs=now;
        pumpPcm();
        if(codec==null)return;
        drain();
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
        drain();
        pumpPcm();
    }
    void finishInput(){ending=true;}
    private void enqueuePcm(byte[] bytes,long pts){
        long t=clock.audioTarget(pts,System.nanoTime());
        if(t==PlayoutClock.INVALID){dropped++;invalidTargets++;return;}
        pcmQueue.offer(bytes,t);
    }
    private void flushPrimed(){
        if(!clock.started(System.nanoTime()))return;
        while(!primed.isEmpty()){
            PrimedPcm unit=primed.removeFirst();primedBytes-=unit.bytes.length;enqueuePcm(unit.bytes,unit.pts);
        }
    }
    private void drain(){
        flushPrimed();
        for(int n=0;n<16;n++){
            // Retain only the bounded pre-roll; backpressure the decoder while AVC is priming.
            if(primedBytes>=PRIME_BYTES&&!clock.started(System.nanoTime()))return;
            int i=codec.dequeueOutputBuffer(info,0);
            if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){createOutput(codec.getOutputFormat());continue;}
            if(i<0)break;
            try{
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0){eosDecoded=true;if(primedBytes>0)clock.decoderReady(true,System.nanoTime());}
                if(info.size==0||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0)continue;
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
                if(info.size>PcmPlayoutQueue.MAX_BYTES){dropped++;continue;}
                byte[] bytes=new byte[info.size];pcm.get(bytes);
                if(!clock.started(System.nanoTime())){
                    if(bytes.length>PcmPlayoutQueue.MAX_BYTES-primedBytes)throw new IllegalStateException("PCM pre-roll bound exceeded");
                    primed.addLast(new PrimedPcm(bytes,info.presentationTimeUs));primedBytes+=bytes.length;
                    if(primedBytes>=PRIME_BYTES||eosDecoded)clock.decoderReady(true,System.nanoTime());
                }else{
                    flushPrimed();enqueuePcm(bytes,info.presentationTimeUs);
                }
            }finally{codec.releaseOutputBuffer(i,false);}
        }
        flushPrimed();
    }
    @Override public void gap(){adts.reset();closePipeline();}
    private void releaseTrack(){
        if(track!=null){
            try{track.pause();track.flush();}catch(RuntimeException ignored){}
            try{track.release();}catch(RuntimeException ignored){}track=null;
        }
    }
    private void closePipeline(){
        dropped+=encoded.clear()+primed.size();primed.clear();primedBytes=0;pcmQueue.clear();releaseTrack();eosSent=false;eosDecoded=false;expectedNextPts=-1;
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
