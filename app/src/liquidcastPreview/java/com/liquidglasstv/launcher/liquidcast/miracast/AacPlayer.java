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
    private static final int MIN_PCM_BUFFER=19200;
    private final AacAdts adts=new AacAdts(this::frame);
    private final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    private final Runnable started;
    private final PlayoutClock clock;
    private final PcmPlayoutQueue pcmQueue=new PcmPlayoutQueue();
    private final EncodedInputQueue encoded=new EncodedInputQueue(64*1024,64);
    private final AudioManager manager;
    private final AudioFocusRequest focus;
    private boolean ownsFocus;
    private MediaCodec codec;
    private AudioTrack track;
    private boolean first=true;
    long pcmFramesQueued;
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
                codec=MediaCodec.createByCodecName(decoder);codec.configure(format,null,null,0);codec.start();codecStarts++;clock.decoderReady(true,System.nanoTime());
            }
            if(!encoded.offer(raw,ptsUs)){dropped++;return;}
        }catch(Exception e){closePipeline();throw new IllegalStateException("AAC: "+e.getMessage(),e);}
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
        pcmQueue.clear();releaseTrack();
        int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_STEREO,encoding);
        if(min<=0||min>MAX_PCM_BUFFER)throw new IllegalStateException("Нет ограниченного PCM-буфера");
        int size=(Math.max(MIN_PCM_BUFFER,min)+PCM_FRAME-1)/PCM_FRAME*PCM_FRAME;
        if(size>MAX_PCM_BUFFER)throw new IllegalStateException("PCM-буфер превышает лимит");
        track=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(encoding).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(size).build();
        if(track.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("Вывод звука недоступен");
        // Delay starting the PCM sink until the first due sample is written.
    }
    private void pumpPcm(){
        if(track==null)return;
        pcmQueue.pump(System.nanoTime(),(bytes,offset,count)->{
            int wrote=track.write(bytes,offset,count,AudioTrack.WRITE_NON_BLOCKING);
            if(wrote>0&&track.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)track.play();
            return wrote;
        });
        pcmFramesQueued=pcmQueue.writtenFrames;
        if(pcmFramesQueued>0&&first){first=false;started.run();}
    }
    int droppedTotal(){return dropped+pcmQueue.dropped;}
    void pump(){
        pumpPcm();
        if(codec==null)return;
        if(clock.started(System.nanoTime()))drain();
        encoded.pump(16,(raw,pts)->{
            if(!clock.canSubmit(pts,System.nanoTime()))return false;
            int i=codec.dequeueInputBuffer(0);
            if(i<0){inputBusy++;return false;}
            ByteBuffer input=codec.getInputBuffer(i);
            if(input==null||input.capacity()<raw.length)throw new IllegalStateException("AAC кадр превышает буфер");
            input.clear();input.put(raw);codec.queueInputBuffer(i,0,raw.length,pts,0);
            return true;
        });
        if(clock.started(System.nanoTime()))drain();
        pumpPcm();
    }
    private void drain(){
        for(int n=0;n<16;n++){
            int i=codec.dequeueOutputBuffer(info,0);
            if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){createOutput(codec.getOutputFormat());continue;}
            if(i<0)break;
            try{
                if(info.size==0||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0)continue;
                if(track==null)createOutput(codec.getOutputFormat());
                ByteBuffer pcm=codec.getOutputBuffer(i);
                if(pcm==null||info.offset<0||info.size<0||info.offset>pcm.capacity()-info.size||info.size%PCM_FRAME!=0)
                    throw new IllegalStateException("Некорректный PCM-буфер");
                pcm.limit(info.offset+info.size);pcm.position(info.offset);
                if(info.size>PcmPlayoutQueue.MAX_BYTES){dropped++;continue;}
                long target=clock.target(info.presentationTimeUs,System.nanoTime());
                if(target==PlayoutClock.INVALID){dropped++;invalidTargets++;continue;}
                byte[] bytes=new byte[info.size];pcm.get(bytes);
                pcmQueue.offer(bytes,target);
            }finally{codec.releaseOutputBuffer(i,false);}
        }
    }
    @Override public void gap(){adts.reset();closePipeline();}
    private void releaseTrack(){
        if(track!=null){
            try{track.pause();track.flush();}catch(RuntimeException ignored){}
            try{track.release();}catch(RuntimeException ignored){}track=null;
        }
    }
    private void closePipeline(){
        dropped+=encoded.clear();pcmQueue.clear();releaseTrack();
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
