package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.ArrayDeque;

/** Bounded single-consumer FIFO. Producer and sink never hold the queue lock during a native write. */
final class PcmPlayoutQueue {
    static final int RATE=48000, BYTES_PER_FRAME=4, MAX_BYTES=96_000, MAX_CHUNKS=24;
    static final int START_RESERVE_MS=320, REQUESTED_BUFFER_MS=360;
    static final int START_RESERVE_FRAMES=RATE*START_RESERVE_MS/1000;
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
    volatile long writtenFrames;
    volatile long firstWrittenTargetNs=PlayoutClock.INVALID;
    volatile int lateDrops, overflowDrops, dropped;
    volatile int backpressureEvents, peakAllocatedBytes;
    private boolean valid(byte[] pcm,long targetNs){
        return pcm.length>0&&pcm.length%BYTES_PER_FRAME==0&&pcm.length<=MAX_BYTES&&targetNs!=PlayoutClock.INVALID;
    }
    private boolean hasRoom(int size){return size<=MAX_BYTES-allocatedBytes&&queue.size()<MAX_CHUNKS;}
    private void append(byte[] pcm,long targetNs){
        queue.addLast(new Chunk(pcm,targetNs));queuedBytes+=pcm.length;allocatedBytes+=pcm.length;
        peakAllocatedBytes=Math.max(peakAllocatedBytes,allocatedBytes);
    }
    synchronized boolean offer(byte[] pcm,long targetNs){
        if(!valid(pcm,targetNs)||!hasRoom(pcm.length)){dropped++;overflowDrops++;return false;}
        append(pcm,targetNs);return true;
    }
    // The decoder keeps ownership when the sink is backpressured. This is not a lost block.
    synchronized boolean offerRetained(byte[] pcm,long targetNs){
        if(!valid(pcm,targetNs))throw new IllegalArgumentException("Invalid retained PCM block");
        if(!hasRoom(pcm.length)){backpressureEvents++;return false;}
        append(pcm,targetNs);return true;
    }
    void pump(long nowNs,Sink output){
        for(int n=0;n<MAX_CHUNKS;n++){
            final Chunk next; final int count,offset;
            synchronized(this){
                next=queue.peekFirst();if(next==null)return;
                long until=next.nextNs()-nowNs;
                if(!continuous&&until< -PlayoutClock.LATE_LIMIT_NS){lateDrops++;discardFirst();continue;}
                if(!continuous&&until>EARLY_NS)return;
                long dueFrames=(EARLY_NS-until)*RATE/1_000_000_000L+1;
                offset=next.offset;
                count=continuous?next.bytes.length-offset:(int)Math.min(next.bytes.length-offset,dueFrames*BYTES_PER_FRAME);
            }
            // Exactly one consumer. A producer can append while AudioTrack is in a native call.
            int wrote=output.write(next.bytes,offset,count);
            if(wrote<0||wrote>count||wrote%BYTES_PER_FRAME!=0)throw new IllegalStateException("Некорректный вывод PCM");
            synchronized(this){
                if(queue.peekFirst()!=next||next.offset!=offset)throw new IllegalStateException("Concurrent PCM consumption");
                if(wrote>0&&firstWrittenTargetNs==PlayoutClock.INVALID)firstWrittenTargetNs=next.nextNs();
                next.offset+=wrote;queuedBytes-=wrote;writtenFrames+=wrote/BYTES_PER_FRAME;
                if(next.offset==next.bytes.length){queue.removeFirst();allocatedBytes-=next.bytes.length;}
                else if(wrote<count||wrote==0)return; // Retain partial output until the next pump.
            }
        }
    }
    private void discardFirst(){Chunk lost=queue.removeFirst();queuedBytes-=lost.bytes.length-lost.offset;allocatedBytes-=lost.bytes.length;dropped++;}
    // Caller joins the sink before clearing. It must not release a block in flight.
    synchronized void clear(){while(!queue.isEmpty())discardFirst();firstWrittenTargetNs=PlayoutClock.INVALID;}
    synchronized int pendingBytes(){return queuedBytes;}
}
