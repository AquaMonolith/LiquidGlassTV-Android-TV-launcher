package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.ArrayDeque;

/** Bounded producer/consumer mailbox. Native codec calls always happen outside its lock. */
final class DecoderMailbox {
    static final class Unit {
        final byte[] bytes;
        final long pts;
        Unit(byte[] bytes,long pts){this.bytes=bytes;this.pts=pts;}
    }
    private final ArrayDeque<Unit> units=new ArrayDeque<>();
    private final int maxBytes,maxUnits;
    private int bytes;
    DecoderMailbox(int maxBytes,int maxUnits){this.maxBytes=maxBytes;this.maxUnits=maxUnits;}
    synchronized void offer(byte[] data,long pts){
        int size=data==null?0:data.length;
        if(size>maxBytes-bytes||units.size()>=maxUnits)
            throw new IllegalStateException("Decoder mailbox capacity exceeded");
        units.addLast(new Unit(data,pts));bytes+=size;
    }
    synchronized Unit poll(){
        Unit unit=units.pollFirst();
        if(unit!=null&&unit.bytes!=null)bytes-=unit.bytes.length;
        return unit;
    }
    synchronized boolean empty(){return units.isEmpty();}
    synchronized void clear(){units.clear();bytes=0;}
}
