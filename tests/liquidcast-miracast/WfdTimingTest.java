package com.liquidglasstv.launcher.liquidcast.miracast;

import java.nio.file.*;
import java.util.Arrays;
import java.io.ByteArrayOutputStream;

/** Deterministic clock/queue checks, plus timing of the packaged original unprotected fixture. */
public final class WfdTimingTest{
    static final long MS=1_000_000L;
    static int checks;
    static void equal(long actual,long expected,String name){
        if(actual!=expected)throw new AssertionError(name+": "+actual+" != "+expected);
        checks++;
    }
    static void yes(boolean value,String name){if(!value)throw new AssertionError(name);checks++;}
    static void clock(){
        PlayoutClock c=new PlayoutClock(false);
        equal(c.target(100,0),PlayoutClock.INVALID,"unarmed");
        c.observe(1_000_000,10*MS);c.decoderReady(false,10*MS);
        equal(c.target(1_000_000,20*MS),170*MS,"first PTS stays anchored");
        equal(c.target(1_020_000,58*MS),190*MS,"audio delta");
        c.observe(7_000_000,70*MS);
        equal(c.target(1_060_000,70*MS),230*MS,"second observation cannot rebase");
        equal(c.target(40_000_000,80*MS),PlayoutClock.INVALID,"far future is not scheduled");
        equal(c.target(1_000_000,400*MS),PlayoutClock.INVALID,"excessively late frame dropped");
        PlayoutClock wrap=new PlayoutClock(false);
        wrap.observe(PlayoutClock.PERIOD_US-50_000,0);wrap.decoderReady(false,0);
        equal(wrap.target(10_000,60*MS),220*MS,"peer track starts after rollover");
        equal(wrap.target(PlayoutClock.PERIOD_US+10_000,60*MS),220*MS,"separate epoch representations");
        PlayoutClock reversed=new PlayoutClock(false);
        reversed.observe(10_000,0);reversed.decoderReady(false,0);
        equal(reversed.target(PlayoutClock.PERIOD_US-10_000,0),140*MS,"peer track starts before rollover");
    }
    static void startup(){
        PlayoutClock slow=new PlayoutClock(true);
        slow.observe(1_000_000,0);
        slow.decoderReady(false,600*MS);
        yes(!slow.started(700*MS),"selected audio codec not ready");
        yes(slow.canSubmit(1_020_000,700*MS),"bounded codec initialization may receive inputs");
        slow.decoderReady(true,720*MS);
        equal(slow.target(1_000_000,720*MS),880*MS,"one shared clock armed after both decoders");
        yes(!slow.canSubmit(1_500_000,720*MS),"valid future compressed bytes wait rather than dropping output");
        yes(slow.canSubmit(1_500_000,1030*MS),"future compressed input becomes eligible");
        slow.decoderReady(false,1050*MS);slow.decoderReady(true,1060*MS);
        equal(slow.target(1_500_000,1100*MS),1380*MS,"codec restart does not rebase");
        PlayoutClock missingAudio=new PlayoutClock(true);
        missingAudio.observe(200_000,0);
        missingAudio.decoderReady(false,500*MS);
        yes(!missingAudio.started(999*MS),"startup wait bounded");
        equal(missingAudio.target(200_000,1000*MS),1160*MS,"deadline releases stalled selected audio");
        missingAudio.decoderReady(true,1050*MS);
        equal(missingAudio.target(200_000,1050*MS),1160*MS,"late audio keeps shared clock");
        PlayoutClock verySlow=new PlayoutClock(true);
        verySlow.observe(0,100*MS);
        verySlow.decoderReady(false,1600*MS);
        equal(verySlow.target(450_000,1600*MS),1710*MS,"delayed pump cannot shift startup by more than cap");
    }
    static void strictPriming(){
        PlayoutClock c=new PlayoutClock(true,true);c.observe(1_000_000,0);
        c.decoderReady(false,100*MS);yes(!c.started(600*MS),"AVC output alone cannot arm strict clock");
        c.decoderReady(true,700*MS);equal(c.target(1_000_000,700*MS),860*MS,"shared timeline starts after real pre-roll");
        equal(c.presentationErrorNs(1_000_000,865*MS),5*MS,"actual presentation error uses the same clock");
        PlayoutClock stalled=new PlayoutClock(true,true);stalled.observe(500_000,0);stalled.decoderReady(false,100*MS);
        boolean failed=false;try{stalled.started(1001*MS);}catch(IllegalStateException expected){failed=true;}
        yes(failed,"strict audio mode fails closed rather than starting without PCM");
    }
    static void audioMaster(){
        PlayoutClock c=new PlayoutClock(true,true);c.observe(1_000_000,0);c.decoderReady(false,100*MS);c.decoderReady(true,300*MS);
        yes(!c.audioMasterReady(),"nominal clock is not measured audio clock");
        long nominal=c.target(1_000_000,300*MS);equal(nominal,460*MS,"nominal pre-roll start");
        equal(c.anchorAudio(460*MS,530*MS),0,"first audio timestamp establishes master");
        yes(c.audioMasterReady(),"audio timing measured");
        equal(c.target(1_000_000,350*MS),530*MS,"video follows measured audio offset");
        equal(c.audioTarget(1_000_000,950*MS),nominal,"late PCM retains nominal sample order instead of discarding");
        equal(c.anchorAudio(560*MS,640*MS),10*MS,"measure prior prediction residual");
        equal(c.target(1_000_000,500*MS),530*MS,"historical audio anchor stays coherent");
        equal(c.target(1_200_000,500*MS),750*MS,"video follows measured sample clock rate");
        equal(c.anchorAudio(660*MS,750*MS),0,"linear drift predicted without fixed correction lag");
        boolean fail=false;try{c.anchorAudio(800*MS,1301*MS);}catch(IllegalStateException expected){fail=true;}
        yes(fail,"unbounded audio lag fails closed");
        PcmPlayoutQueue q=new PcmPlayoutQueue(true);
        byte[] pcm=new byte[4096];Arrays.fill(pcm,(byte)47);q.offer(pcm,100*MS);q.offer(pcm,121*MS);
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        q.pump(300*MS,(b,o,n)->0);equal(q.pendingBytes(),8192,"full sink retains PCM despite late wall clock");
        q.pump(505*MS,(b,o,n)->{out.write(b,o,n);return n;});
        equal(q.writtenFrames,2048,"205 ms pump stall retains all sequential PCM frames");
        equal(q.dropped,0,"continuous PCM not skipped to catch wall clock");
        byte[] expected=new byte[8192];Arrays.fill(expected,(byte)47);yes(Arrays.equals(expected,out.toByteArray()),"exact PCM byte continuity");
    }
    static void retainedQueue()throws Exception{
        PcmPlayoutQueue q=new PcmPlayoutQueue(true);
        byte[] full=new byte[PcmPlayoutQueue.MAX_BYTES],extra={1,2,3,4};
        yes(q.offerRetained(full,100*MS),"retained full allocation");
        yes(!q.offerRetained(extra,500*MS),"retained block waits rather than lost on full allocation");
        q.pump(100*MS,(b,o,len)->4);
        yes(!q.offerRetained(extra,500*MS),"partially accepted allocation remains owned");
        q.pump(100*MS,(b,o,len)->len);
        yes(q.offerRetained(extra,500*MS),"same held block resumes after capacity opens");
        q.pump(500*MS,(b,o,len)->len);
        equal(q.writtenFrames,(full.length+extra.length)/4,"no lost retained sample");
        equal(q.dropped,0,"backpressure is not a drop");
        equal(q.backpressureEvents,2,"backpressure separately measured");
        equal(q.peakAllocatedBytes,PcmPlayoutQueue.MAX_BYTES,"FIFO allocation cap");
        PcmPlayoutQueue concurrent=new PcmPlayoutQueue(true);
        yes(concurrent.offerRetained(extra,100*MS),"concurrency fixture first block");
        java.util.concurrent.CountDownLatch writing=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Throwable> error=new java.util.concurrent.atomic.AtomicReference<>();
        Thread consumer=new Thread(()->{
            try{concurrent.pump(100*MS,(b,o,len)->{
                writing.countDown();
                try{if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("test release timeout");}
                catch(InterruptedException e){throw new AssertionError(e);}
                return len;
            });}catch(Throwable t){error.set(t);}
        });
        consumer.start();
        yes(writing.await(5,java.util.concurrent.TimeUnit.SECONDS),"consumer enters native-write model");
        java.util.concurrent.CountDownLatch appended=new java.util.concurrent.CountDownLatch(1);
        Thread producer=new Thread(()->{
            try{if(!concurrent.offerRetained(extra,101*MS))throw new AssertionError("concurrent producer rejected");}
            catch(Throwable t){error.set(t);}
            finally{appended.countDown();}
        });
        producer.start();
        boolean appendWhileSinkBlocked=appended.await(2,java.util.concurrent.TimeUnit.SECONDS);
        release.countDown();consumer.join(5000);producer.join(5000);
        yes(appendWhileSinkBlocked,"producer not locked out while sink native call stalls");
        yes(!consumer.isAlive()&&!producer.isAlive()&&error.get()==null,"concurrent ownership workers terminate");
        equal(concurrent.writtenFrames,2,"both blocks accepted exactly once");
    }
    static void sustainedPcm(){
        // 60.01 s of exact sequential PCM, finite 360 ms hardware sink,
        // recurring 277 ms producer or consumer stalls and independent worker progress.
        final int blocks=2813,framesPerBlock=1024,capacity=PcmPlayoutQueue.RATE*PcmPlayoutQueue.REQUESTED_BUFFER_MS/1000;
        final long total=(long)blocks*framesPerBlock;
        PcmPlayoutQueue q=new PcmPlayoutQueue(true);
        long[] written={0},played={0};long produced=0,minReserve=Long.MAX_VALUE;
        byte[] retained=null;
        PcmPlayoutQueue.Sink sink=(bytes,offset,count)->{
            int writable=(int)Math.min(count/4,capacity-(written[0]-played[0]))*4;
            if(writable<0)throw new AssertionError("virtual sink overfilled");
            for(int i=0;i<writable;i++){
                byte want=(byte)((written[0]*4+i)*31+7);
                if(bytes[offset+i]!=want)throw new AssertionError("PCM byte continuity at "+(written[0]*4+i));
            }
            written[0]+=writable/4;
            return writable;
        };
        int underruns=0;
        for(int ms=0;ms<62_000&&played[0]<total;ms++){
            boolean producerStall=(ms>=3000&&ms<3277)||(ms>=17000&&ms<17277)||(ms>=47000&&ms<47277);
            boolean writerStall=(ms>=8000&&ms<8277)||(ms>=32000&&ms<32277)||(ms>=53000&&ms<53277);
            long availableBlocks=Math.min(blocks,((long)(ms+PcmPlayoutQueue.START_RESERVE_MS)*PcmPlayoutQueue.RATE/1000)/framesPerBlock);
            if(!producerStall){
                for(int limit=0;limit<24&&produced/framesPerBlock<availableBlocks;limit++){
                    if(retained==null){
                        retained=new byte[framesPerBlock*4];
                        for(int i=0;i<retained.length;i++)retained[i]=(byte)((produced*4+i)*31+7);
                    }
                    if(!q.offerRetained(retained,100*MS+produced*1_000_000_000L/PcmPlayoutQueue.RATE))break;
                    produced+=framesPerBlock;retained=null;
                }
            }
            if(!writerStall&&ms%4==0)q.pump(ms*MS,sink);
            if(ms==0)equal(written[0],PcmPlayoutQueue.START_RESERVE_FRAMES,"real start reserve matches 277ms + two AAC frames");
            long demand=Math.min(48,total-played[0]);
            if(produced<total)minReserve=Math.min(minReserve,written[0]-played[0]);
            if(written[0]-played[0]<demand){underruns++;break;}
            played[0]+=demand;
        }
        equal(produced,total,"60 s producer exact sample count");
        equal(written[0],total,"60 s exact sink write count");
        equal(played[0],total,"60 s actual virtual sink playback count");
        equal(q.dropped,0,"60 s zero lost PCM blocks");
        equal(underruns,0,"60 s zero virtual sink underruns across 277ms stalls");
        equal(q.pendingBytes(),0,"60 s drained FIFO");
        yes(q.peakAllocatedBytes<=PcmPlayoutQueue.MAX_BYTES,"60 s fixed FIFO memory bound");
        System.out.println("Sustained 60s model: frames="+played[0]+" underruns="+underruns+" minReserveFrames="+minReserve+" pkQueueBytes="+q.peakAllocatedBytes+" backpressure="+q.backpressureEvents);
    }
    static void framePacingAndHistoricalTiming(){
        VideoFramePacer p=new VideoFramePacer();
        equal(p.plan(1000*MS,1100*MS),1100*MS,"overdue frame gets a render slot");
        p.submitted(1100*MS);
        long second=p.plan(1033*MS,1100*MS);
        equal(second,1100*MS+VideoFramePacer.MIN_SLOT_NS,"overdue frame never shares a VSYNC slot");
        p.submitted(second);
        equal(p.plan(1066*MS,1100*MS),VideoFramePacer.WAIT,"third overdue frame waits rather than queueing same-vsync burst");
        long third=p.plan(1066*MS,1105*MS);
        equal(third,second+VideoFramePacer.MIN_SLOT_NS,"bounded catch-up preserves spacing");
        p.submitted(third);
        equal(p.plan(900*MS,1105*MS),VideoFramePacer.DROP,"genuinely late video still fails");
        equal(p.plan(1500*MS,1105*MS),VideoFramePacer.WAIT,"future output waits");
        equal(p.plan(2501*MS,1105*MS),VideoFramePacer.DROP,"impossible future timestamp remains bounded");
        p.clear();
        equal(p.plan(1200*MS,1190*MS),1200*MS,"new codec has no old release slot");
        PlayoutClock c=new PlayoutClock(true,true);c.observe(1_000_000,0);c.decoderReady(false,100*MS);c.decoderReady(true,300*MS);
        c.anchorAudio(460*MS,530*MS);
        equal(c.measuredPresentationErrorNs(1_050_000,590*MS,false),PlayoutClock.INVALID,"wait for audio bracket");
        c.anchorAudio(560*MS,640*MS);c.anchorAudio(660*MS,750*MS);c.anchorAudio(760*MS,880*MS);
        equal(c.measuredPresentationErrorNs(1_050_000,590*MS,false),5*MS,"delayed callback uses historical actual audio bracket");
        equal(c.measuredPresentationErrorNs(1_200_000,750*MS,false),0,"exact audio anchor");
        equal(c.measuredPresentationErrorNs(1_320_000,908*MS,false),PlayoutClock.INVALID,"future sample not painted as measured");
        equal(c.measuredPresentationErrorNs(1_320_000,908*MS,true),2*MS,"bounded final extrapolation from real neighboring anchors");
        equal(c.measuredPresentationErrorNs(1_550_000,1200*MS,true),PlayoutClock.INVALID,"unobserved future audio cannot be claimed");
    }
    static void queue(){
        PcmPlayoutQueue q=new PcmPlayoutQueue();
        byte[] payload=new byte[480*4];for(int i=0;i<payload.length;i++)payload[i]=(byte)i;
        ByteArrayOutputStream seen=new ByteArrayOutputStream();
        PcmPlayoutQueue.Sink sink=(bytes,off,len)->{int n=Math.min(40,len);seen.write(bytes,off,n);return n;};
        yes(q.offer(payload,200*MS),"initial offer");
        q.pump(10*MS,sink);equal(seen.size(),0,"future data retained");
        q.pump(90*MS,sink);equal(seen.size(),40,"partial write retained");
        // Each short write is retained at the exact remaining offset.
        for(int i=0;i<60&&q.pendingBytes()>0;i++)q.pump(90*MS,sink);
        yes(Arrays.equals(seen.toByteArray(),payload),"byte exact partial write without duplicate/flush");
        equal(q.writtenFrames,480,"PCM sample accounting");
        equal(q.firstWrittenTargetNs,200*MS,"sink anchor is first accepted frame, not pump time");
        equal(q.pendingBytes(),0,"drained queue");
        yes(q.offer(new byte[4],100*MS),"late frame offered");
        q.pump(251*MS,(b,o,n)->{throw new AssertionError("late PCM output");});
        equal(q.dropped,1,"stale sample removed");
        yes(q.offer(new byte[PcmPlayoutQueue.MAX_BYTES],400*MS),"exact byte capacity");
        yes(!q.offer(new byte[4],400*MS),"reject overflow");
        equal(q.pendingBytes(),PcmPlayoutQueue.MAX_BYTES,"bounded capacity");
        q.pump(400*MS,(b,o,n)->40);
        yes(q.pendingBytes()<PcmPlayoutQueue.MAX_BYTES,"partial bytes consumed");
        yes(!q.offer(new byte[4],400*MS),"retained allocation still counts against byte cap");
        q.clear();equal(q.pendingBytes(),0,"stop/loss clears backlog");
        for(int i=0;i<PcmPlayoutQueue.MAX_CHUNKS;i++)yes(q.offer(new byte[4],500*MS),"chunk capacity "+i);
        yes(!q.offer(new byte[4],500*MS),"reject chunk overflow");
        q.clear();
        yes(q.offer(new byte[480*4],500*MS),"due pacing");
        q.pump(380*MS,(b,o,n)->{equal(n,4,"output no more than currently due");return n;});
        equal(q.pendingBytes(),1916,"future samples not written early");
        q.clear();equal(q.firstWrittenTargetNs,PlayoutClock.INVALID,"new sink session has no old anchor");
        yes(!q.offer(new byte[4],PlayoutClock.INVALID),"invalid target rejected");
    }
    static void compressedQueue(){
        EncodedInputQueue q=new EncodedInputQueue(12,3);
        byte[] a={1,2,3,4},b={5,6,7,8},c={9,10,11,12};
        yes(q.offer(a,100),"first encoded access unit");
        yes(q.offer(b,200),"next encoded access unit");
        equal(q.pump(8,(data,pts)->false),0,"temporary codec starvation does not discard input");
        equal(q.pendingUnits(),2,"both blocked units retained");
        yes(q.offer(c,300),"queue accepts another unit below cap");
        yes(!q.offer(new byte[1],400),"encoded queue capacity enforced");
        equal(q.pendingBytes(),12,"compressed bytes bounded");
        int[] seen={0};byte[][] original={a,b,c};
        EncodedInputQueue.Consumer consumer=(data,pts)->{
            equal(pts,100L*(seen[0]+1),"exact input timestamp after retries");
            yes(data==original[seen[0]],"exact input bytes and order");
            seen[0]++;return true;
        };
        equal(q.pump(1,consumer),1,"codec pump bounded");
        equal(q.pendingBytes(),8,"accepted input released");
        equal(q.pump(8,(data,pts)->false),0,"second transient starvation preserves remaining units");
        equal(q.pump(8,consumer),2,"remaining input consumed in order");
        equal(q.pendingBytes(),0,"all input released without restart");
        yes(q.offer(a,500),"new access unit after drain");
        equal(q.clear(),1,"loss/stop clears queued compressed input");
        yes(!q.offer(new byte[13],600),"oversize access unit rejected");
    }
    static void mailbox(){
        DecoderMailbox m=new DecoderMailbox(4,2);
        byte[] data={1,2,3,4};m.offer(data,123);
        m.offer(null,0);
        boolean overflow=false;try{m.offer(new byte[]{5},456);}catch(IllegalStateException expected){overflow=true;}
        yes(overflow,"mailbox bound rejects instead of silent packet loss");
        DecoderMailbox.Unit first=m.poll();yes(first.bytes==data,"mailbox exact ownership");equal(first.pts,123,"mailbox preserves timestamps");
        yes(m.poll().bytes==null,"gap follows preceding data");yes(m.empty(),"mailbox drained");
        m.offer(data,999);m.clear();yes(m.empty(),"cancelling discards mailbox");
    }
    static void fixture(byte[] ts)throws Exception{
        PlayoutClock c=new PlayoutClock(false);c.decoderReady(false,0);long[] now={0};int[] counts=new int[4];
        long[] firstVideo={-1},firstAudio={-1};
        PcmPlayoutQueue q=new PcmPlayoutQueue();
        WfdDemux.Video video=new WfdDemux.Video(){
            public void accessUnit(byte[] b,long pts){
                c.observe(pts,now[0]);long target=c.target(pts,now[0]);counts[0]++;
                if(target!=PlayoutClock.INVALID){counts[1]++;if(firstVideo[0]<0)firstVideo[0]=target;}
            }
            public void gap(){throw new AssertionError("fixture video gap");}
        };
        AacAdts adts=new AacAdts((b,pts)->{
            c.observe(pts,now[0]);long target=c.target(pts,now[0]);counts[2]++;
            if(target!=PlayoutClock.INVALID){counts[3]++;if(firstAudio[0]<0)firstAudio[0]=target;q.offer(new byte[1024*4],target);}
        });
        WfdDemux.Audio audio=new WfdDemux.Audio(){
            public void accessUnit(byte[] b,long pts){adts.feed(b,pts);}
            public void gap(){throw new AssertionError("fixture audio gap");}
        };
        WfdDemux demux=new WfdDemux(video,audio);
        for(int p=0;p<ts.length;){int n=Math.min(188*7,ts.length-p);now[0]=p*8_000L;
            demux.feed(ts,p,n);q.pump(now[0],(b,o,len)->len);p+=n;
        }
        demux.flush();
        for(int i=0;i<70;i++){now[0]+=10*MS;q.pump(now[0],(b,o,n)->n);}
        System.out.println("Fixture timeline AVC "+counts[1]+"/"+counts[0]+", AAC "+counts[3]+"/"+counts[2]+", PCM frames "+q.writtenFrames+", queue drops "+q.dropped+", first PTS delta "+((firstVideo[0]-firstAudio[0])/MS)+" ms");
        yes(counts[0]==90&&counts[2]==142,"original fixture frame counts");
        equal(counts[1],counts[0],"all video targets valid at source mux pace");
        equal(counts[3],counts[2],"all audio targets valid at source mux pace");
        equal(q.writtenFrames,(long)counts[2]*1024,"all simulated PCM output");
        equal(q.dropped,0,"no fixture PCM drops");
        equal(q.pendingBytes(),0,"fixture drains");
    }
    static void slowStartupFixture(byte[] ts)throws Exception{
        PlayoutClock c=new PlayoutClock(true);long[] now={0};int[] submitted={0,0},invalid={0};
        EncodedInputQueue videoIn=new EncodedInputQueue(2*WfdDemux.MAX_PES,48);
        EncodedInputQueue audioIn=new EncodedInputQueue(64*1024,64);
        PcmPlayoutQueue q=new PcmPlayoutQueue();
        WfdDemux.Video video=new WfdDemux.Video(){
            public void accessUnit(byte[] b,long pts){c.observe(pts,now[0]);yes(videoIn.offer(b,pts),"bounded video startup backlog");}
            public void gap(){throw new AssertionError("fixture video gap");}
        };
        AacAdts adts=new AacAdts((b,pts)->{c.observe(pts,now[0]);yes(audioIn.offer(b,pts),"bounded audio startup backlog");});
        WfdDemux.Audio audio=new WfdDemux.Audio(){
            public void accessUnit(byte[] b,long pts){adts.feed(b,pts);}
            public void gap(){throw new AssertionError("fixture audio gap");}
        };
        WfdDemux demux=new WfdDemux(video,audio);
        Runnable pump=()->{
            // Simulate the codec startup delay observed on Android, not a measured decoder.
            if(now[0]>=600*MS)c.decoderReady(false,now[0]);
            if(now[0]>=720*MS)c.decoderReady(true,now[0]);
            if(c.started(now[0])){
                videoIn.pump(8,(b,pts)->{
                    if(!c.canSubmit(pts,now[0]))return false;
                    if(c.target(pts,now[0])==PlayoutClock.INVALID)invalid[0]++;else submitted[0]++;
                    return true;
                });
                audioIn.pump(16,(b,pts)->{
                    if(!c.canSubmit(pts,now[0]))return false;
                    long target=c.target(pts,now[0]);
                    if(target==PlayoutClock.INVALID)invalid[0]++;else{submitted[1]++;q.offer(new byte[4096],target);}
                    return true;
                });
            }
            q.pump(now[0],(b,o,n)->n);
        };
        for(int p=0;p<ts.length;){int n=Math.min(1316,ts.length-p);now[0]=p*8000L;demux.feed(ts,p,n);pump.run();p+=n;}
        demux.flush();
        for(int i=0;i<165;i++){now[0]+=10*MS;pump.run();}
        System.out.println("Simulated 720 ms startup fixture AVC "+submitted[0]+", AAC "+submitted[1]+", rejected "+invalid[0]+", PCM "+q.writtenFrames+", PCM drops "+q.dropped);
        equal(submitted[0],90,"all AVC accepted after bounded startup");
        equal(submitted[1],142,"all AAC accepted after bounded startup");
        equal(invalid[0],0,"future units held instead of decoded and rejected");
        equal(q.writtenFrames,145408,"all simulated PCM written after startup");
        equal(q.dropped,0,"no simulated PCM overflow");
        equal(videoIn.pendingUnits()+audioIn.pendingUnits()+q.pendingBytes(),0,"startup simulation drains all queues");
    }
    public static void main(String[] args)throws Exception{
        clock();startup();strictPriming();audioMaster();framePacingAndHistoricalTiming();retainedQueue();sustainedPcm();queue();compressedQueue();mailbox();byte[] ts=Files.readAllBytes(Paths.get(args[0]));fixture(ts);slowStartupFixture(ts);
        System.out.println("PASS clock/PCM timing checks="+checks);
    }
}
