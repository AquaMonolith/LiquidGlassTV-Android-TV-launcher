package com.liquidglasstv.launcher.liquidcast.miracast;

import java.nio.file.Files;
import java.nio.file.Paths;

/** 30s deterministic paced TS, real demux and bounded queues; simulated decoder/sink are explicitly not AudioTrack. */
public final class WfdLongStressTest {
    private static final long MS=1_000_000L, TICK=4*MS;
    private static final int PCM_PER_AAC=1024, FRAME_BYTES=4, SINK_CAPACITY=14400;
    private static long now, audioFirst=-1, audioLast=-1, videoLast=-1, played, decoded;
    private static int aacCount, videoCount, videoSubmitted, videoInvalid, audioInvalid, encodedDrops, underruns;
    private static int maxAudioEncoded, maxVideoEncoded, maxPcm, maxSink, maxAudioUnits, maxVideoUnits;
    private static long maxPlaybackError, playStart=-1, expectedSamples, firstTarget=-1;
    private static final PcmPlayoutQueue PCM=new PcmPlayoutQueue(true);
    private static final EncodedInputQueue AUDIO=new EncodedInputQueue(64*1024,64);
    private static final EncodedInputQueue VIDEO=new EncodedInputQueue(2*WfdDemux.MAX_PES,48);
    private static final PlayoutClock CLOCK=new PlayoutClock(true,true);
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static boolean window(long t,long start,long duration){return t>=start*MS&&t<(start+duration)*MS;}
    private static boolean sourceStall(long t){
        // Repeated short jitter plus independent late-stream 180/220/250 ms interruptions.
        return (t>2_000*MS&&t%(1_000*MS)<24*MS)||window(t,5000,180)||window(t,13000,220)||window(t,22000,250);
    }
    private static boolean pumpStall(long t){return window(t,8000,205)||window(t,17000,100);}
    private static byte sample(long byteIndex){
        // Full ordinal bytes repeated within each simulated decoded block. Any reordering or loss is detectable.
        long block=byteIndex/(PCM_PER_AAC*FRAME_BYTES), offset=byteIndex%(PCM_PER_AAC*FRAME_BYTES);
        return (byte)(block>>>(8*(offset&7)));
    }
    private static final PcmPlayoutQueue.Sink SINK=(bytes,offset,count)->{
        int available=(int)Math.max(0,SINK_CAPACITY-(PCM.writtenFrames-played));
        int take=Math.min(count,available*FRAME_BYTES);
        long origin=PCM.writtenFrames*FRAME_BYTES;
        for(int i=0;i<take;i++)require(bytes[offset+i]==sample(origin+i),"simulated PCM bytes reordered, skipped or duplicated at "+(origin+i));
        return take;
    };
    private static void maxima(){
        maxAudioEncoded=Math.max(maxAudioEncoded,AUDIO.pendingBytes());
        maxVideoEncoded=Math.max(maxVideoEncoded,VIDEO.pendingBytes());
        maxAudioUnits=Math.max(maxAudioUnits,AUDIO.pendingUnits());
        maxVideoUnits=Math.max(maxVideoUnits,VIDEO.pendingUnits());
        maxPcm=Math.max(maxPcm,PCM.pendingBytes());
        maxSink=Math.max(maxSink,(int)(PCM.writtenFrames-played));
    }
    private static void pump(){
        if(now>=600*MS)CLOCK.decoderReady(false,now);
        if(now>=720*MS)CLOCK.decoderReady(true,now);
        if(!CLOCK.started(now))return;
        if(!pumpStall(now)){
            PCM.pump(now,SINK);
            VIDEO.pump(8,(bytes,pts)->{
                if(!CLOCK.canSubmit(pts,now))return false;
                if(CLOCK.target(pts,now)==PlayoutClock.INVALID)videoInvalid++;
                else videoSubmitted++;
                return true;
            });
            AUDIO.pump(16,(bytes,pts)->{
                if(!CLOCK.canSubmit(pts,now))return false;
                long target=CLOCK.audioTarget(pts,now);
                if(target==PlayoutClock.INVALID){audioInvalid++;return true;}
                byte[] pcm=new byte[PCM_PER_AAC*FRAME_BYTES];
                long base=decoded*FRAME_BYTES;
                for(int i=0;i<pcm.length;i++)pcm[i]=sample(base+i);
                decoded+=PCM_PER_AAC;
                PCM.offer(pcm,target);
                maxima();
                return true;
            });
            PCM.pump(now,SINK);
        }
        maxima();
        if(playStart<0&&PCM.firstWrittenTargetNs!=PlayoutClock.INVALID&&now>=PCM.firstWrittenTargetNs
                &&PCM.writtenFrames>=11520){
            playStart=now;firstTarget=PCM.firstWrittenTargetNs;
        }else if(playStart>=0&&played<expectedSamples){
            long requested=Math.min(192,expectedSamples-played);
            long available=PCM.writtenFrames-played;
            if(available<requested)underruns++;
            played+=Math.min(requested,available);
            long nominal=firstTarget+played*1_000_000_000L/48000;
            maxPlaybackError=Math.max(maxPlaybackError,Math.abs(now-nominal));
        }
    }
    private static void run(byte[] ts,int expectedVideo,int expectedAac,long expectedPcm)throws Exception{
        expectedSamples=expectedPcm;
        WfdDemux.Video video=new WfdDemux.Video(){
            public void accessUnit(byte[] bytes,long pts){
                CLOCK.observe(pts,now);
                if(videoLast>=0)require(Math.abs((pts-videoLast)-33333)<=2,"non-contiguous 30fps input PTS");
                videoLast=pts;videoCount++;
                if(!VIDEO.offer(bytes,pts))encodedDrops++;
                maxima();
            }
            public void gap(){throw new AssertionError("fixture AVC continuity gap");}
        };
        AacAdts adts=new AacAdts((raw,pts)->{
            CLOCK.observe(pts,now);
            if(audioFirst<0)audioFirst=pts;
            if(audioLast>=0)require(Math.abs((pts-audioLast)-21333)<=2000,"non-contiguous AAC input PTS");
            audioLast=pts;aacCount++;
            if(!AUDIO.offer(raw,pts))encodedDrops++;
            maxima();
        });
        WfdDemux.Audio audio=new WfdDemux.Audio(){
            public void accessUnit(byte[] bytes,long pts){adts.feed(bytes,pts);}
            public void gap(){throw new AssertionError("fixture AAC continuity gap");}
        };
        WfdDemux demux=new WfdDemux(video,audio);
        int p=0;boolean flushed=false;
        long deadline=ts.length*8000L+3000*MS;
        for(now=0;now<=deadline;now+=TICK){
            if(!sourceStall(now)){
                while(p<ts.length&&p*8000L<=now){
                    int n=Math.min(1316,ts.length-p);demux.feed(ts,p,n);p+=n;
                }
                if(p==ts.length&&!flushed){demux.flush();flushed=true;}
            }
            pump();
            if(flushed&&AUDIO.pendingUnits()==0&&VIDEO.pendingUnits()==0&&PCM.pendingBytes()==0&&played==expectedPcm)break;
        }
        long startError=playStart<0?Long.MAX_VALUE:(playStart-firstTarget)/MS;
        System.out.println("LONG_MODEL sourceVideo="+videoCount+" sourceAac="+aacCount+" videoSubmitted="+videoSubmitted
                +" decoded="+decoded+" written="+PCM.writtenFrames+" played="+played+" underruns="+underruns
                +" encodedDrops="+encodedDrops+" pcmDrops="+PCM.dropped+" audioInvalid="+audioInvalid+" videoInvalid="+videoInvalid
                +" maxAudioEncodedBytes="+maxAudioEncoded+" maxVideoEncodedBytes="+maxVideoEncoded
                +" maxAudioUnits="+maxAudioUnits+" maxVideoUnits="+maxVideoUnits+" maxPcmBytes="+maxPcm+" maxSimulatedSinkFrames="+maxSink
                +" startErrorMs="+startError+" maxSimulatedPlaybackErrorMs="+maxPlaybackError/MS
                +" pendingAudio="+AUDIO.pendingUnits()+" pendingVideo="+VIDEO.pendingUnits()+" pendingPcm="+PCM.pendingBytes());
        require(videoCount==expectedVideo&&aacCount==expectedAac,"transport counts match independent ffprobe");
        require(decoded==expectedPcm&&PCM.writtenFrames==expectedPcm&&played==expectedPcm,"simulated PCM continuity/exact counts");
        require(underruns==0&&PCM.dropped==0&&encodedDrops==0&&audioInvalid==0&&videoInvalid==0,"no simulated gaps or schedule drops");
        require(videoSubmitted==expectedVideo,"all video accepted by model (not rendered)");
        require(maxAudioEncoded<=64*1024&&maxVideoEncoded<=2*WfdDemux.MAX_PES&&maxPcm<=PcmPlayoutQueue.MAX_BYTES
                &&maxAudioUnits<=64&&maxVideoUnits<=48&&maxSink<=SINK_CAPACITY,"bounded queue capacities");
        require(AUDIO.pendingUnits()+VIDEO.pendingUnits()+PCM.pendingBytes()==0,"all queues drained");
        require(startError>=0&&startError<=80&&maxPlaybackError<=100*MS,"simulated startup/playout error bound");
        System.out.println("PASS long-form demux/queue model (codec and audio sink simulated; not physical audio or Android playback)");
    }
    public static void main(String[] args)throws Exception{
        byte[] ts=Files.readAllBytes(Paths.get(args[0]));
        require(ts.length%188==0&&ts.length*8.0/1_000_000>=30,"valid 30s constant-rate fixture");
        run(ts,Integer.parseInt(args[1]),Integer.parseInt(args[2]),Long.parseLong(args[3]));
    }
}
