package com.liquidglasstv.receiver;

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
        PlayoutClock c=new PlayoutClock();
        equal(c.target(100,0),PlayoutClock.INVALID,"unarmed");
        c.observe(1_000_000,10*MS);
        equal(c.target(1_000_000,20*MS),170*MS,"first PTS stays anchored");
        equal(c.target(1_020_000,58*MS),190*MS,"audio delta");
        c.observe(7_000_000,70*MS);
        equal(c.target(1_060_000,70*MS),230*MS,"second observation cannot rebase");
        equal(c.target(40_000_000,80*MS),PlayoutClock.INVALID,"far future is not scheduled");
        equal(c.target(1_000_000,400*MS),PlayoutClock.INVALID,"excessively late frame dropped");
        PlayoutClock wrap=new PlayoutClock();
        wrap.observe(PlayoutClock.PERIOD_US-50_000,0);
        equal(wrap.target(10_000,60*MS),220*MS,"peer track starts after rollover");
        equal(wrap.target(PlayoutClock.PERIOD_US+10_000,60*MS),220*MS,"separate epoch representations");
        PlayoutClock reversed=new PlayoutClock();
        reversed.observe(10_000,0);
        equal(reversed.target(PlayoutClock.PERIOD_US-10_000,0),140*MS,"peer track starts before rollover");
    }
    static void queue(){
        PcmPlayoutQueue q=new PcmPlayoutQueue();
        byte[] payload=new byte[480*4];for(int i=0;i<payload.length;i++)payload[i]=(byte)i;
        ByteArrayOutputStream seen=new ByteArrayOutputStream();
        PcmPlayoutQueue.Sink sink=(bytes,off,len)->{int n=Math.min(40,len);seen.write(bytes,off,n);return n;};
        yes(q.offer(payload,100*MS),"initial offer");
        q.pump(10*MS,sink);equal(seen.size(),0,"future data retained");
        q.pump(70*MS,sink);equal(seen.size(),40,"partial write retained");
        // Each short write is retained at the exact remaining offset.
        for(int i=0;i<60&&q.pendingBytes()>0;i++)q.pump(90*MS,sink);
        yes(Arrays.equals(seen.toByteArray(),payload),"byte exact partial write without duplicate/flush");
        equal(q.writtenFrames,480,"PCM sample accounting");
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
        q.pump(460*MS,(b,o,n)->{equal(n,4,"output no more than currently due");return n;});
        equal(q.pendingBytes(),1916,"future samples not written early");
        q.clear();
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
    static void fixture(byte[] ts)throws Exception{
        PlayoutClock c=new PlayoutClock();long[] now={0};int[] counts=new int[4];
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
    public static void main(String[] args)throws Exception{
        clock();queue();compressedQueue();fixture(Files.readAllBytes(Paths.get(args[0])));
        System.out.println("PASS clock/PCM timing checks="+checks);
    }
}
