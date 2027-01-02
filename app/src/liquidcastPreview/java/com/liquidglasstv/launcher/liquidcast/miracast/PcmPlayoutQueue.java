package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.ArrayDeque;

/** Bounded, non-blocking FIFO of decoded PCM with monotonic presentation targets. */
final class PcmPlayoutQueue {
    static final int RATE=48000, BYTES_PER_FRAME=4, MAX_BYTES=96_000, MAX_CHUNKS=24;
    static final long EARLY_NS=120_000_000L;
    interface Sink { int write(byte[] bytes,int offset,int count); }
    private static final class Chunk {
        final byte[] bytes; final long targetNs; int offset;
        Chunk(byte[] bytes,long targetNs){this.bytes=bytes;this.targetNs=targetNs;}
        long nextNs(){return targetNs+(offset/BYTES_PER_FRAME)*1_000_000_000L/RATE;}
    }
    private final ArrayDeque<Chunk> queue=new ArrayDeque<>();
    private final boolean continuous;
    PcmPlayoutQueue(){this(false);}
    PcmPlayoutQueue(boolean continuous){this.continuous=continuous;}
    private int queuedBytes,allocatedBytes;
    long writtenFrames;
    long firstWrittenTargetNs=PlayoutClock.INVALID;
    int lateDrops, overflowDrops;
    int dropped;
    boolean offer(byte[] pcm,long targetNs){
        if(pcm.length==0||pcm.length%BYTES_PER_FRAME!=0||targetNs==PlayoutClock.INVALID
                ||pcm.length>MAX_BYTES-allocatedBytes||queue.size()>=MAX_CHUNKS){dropped++;overflowDrops++;return false;}
        queue.addLast(new Chunk(pcm,targetNs));queuedBytes+=pcm.length;allocatedBytes+=pcm.length;return true;
    }
    void pump(long nowNs,Sink output){
        for(int n=0;n<MAX_CHUNKS;n++){
            Chunk next=queue.peekFirst();if(next==null)return;
            long until=next.nextNs()-nowNs;
            if(!continuous&&until< -PlayoutClock.LATE_LIMIT_NS){lateDrops++;discardFirst();continue;}
            if(!continuous&&until>EARLY_NS)return;
            // Never fill the hardware buffer with far-future samples.
            long dueFrames=(EARLY_NS-until)*RATE/1_000_000_000L+1;
            int count=continuous?next.bytes.length-next.offset:(int)Math.min(next.bytes.length-next.offset,dueFrames*BYTES_PER_FRAME);
            int wrote=output.write(next.bytes,next.offset,count);
            if(wrote<0||wrote>count||wrote%BYTES_PER_FRAME!=0)throw new IllegalStateException("Некорректный вывод PCM");
            if(wrote>0&&firstWrittenTargetNs==PlayoutClock.INVALID)firstWrittenTargetNs=next.nextNs();
            next.offset+=wrote;queuedBytes-=wrote;writtenFrames+=wrote/BYTES_PER_FRAME;
            if(next.offset==next.bytes.length){queue.removeFirst();allocatedBytes-=next.bytes.length;}
            else if(wrote<count||wrote==0)return; // Retain partial output until the next pump.
        }
    }
    private void discardFirst(){Chunk lost=queue.removeFirst();queuedBytes-=lost.bytes.length-lost.offset;allocatedBytes-=lost.bytes.length;dropped++;}
    void clear(){while(!queue.isEmpty())discardFirst();firstWrittenTargetNs=PlayoutClock.INVALID;}
    int pendingBytes(){return queuedBytes;}
}
