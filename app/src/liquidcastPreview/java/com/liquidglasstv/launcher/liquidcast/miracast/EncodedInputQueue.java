package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.ArrayDeque;

/** Keep ownership of compressed units until the platform actually accepts a codec input buffer. */
final class EncodedInputQueue {
    interface Consumer { boolean submit(byte[] bytes,long ptsUs); }
    private static final class Unit{
        final byte[] bytes;final long ptsUs;
        Unit(byte[] bytes,long ptsUs){this.bytes=bytes;this.ptsUs=ptsUs;}
    }
    private final ArrayDeque<Unit> units=new ArrayDeque<>();
    private final int maxBytes,maxUnits;
    private int bytes;
    EncodedInputQueue(int maxBytes,int maxUnits){this.maxBytes=maxBytes;this.maxUnits=maxUnits;}
    boolean offer(byte[] data,long ptsUs){
        if(data.length==0||data.length>maxBytes-bytes||units.size()>=maxUnits)return false;
        units.addLast(new Unit(data,ptsUs));bytes+=data.length;return true;
    }
    int pump(int limit,Consumer output){
        int count=0;
        while(count<limit&&!units.isEmpty()){
            Unit unit=units.peekFirst();
            if(!output.submit(unit.bytes,unit.ptsUs))break; // Input unavailable: retain exact unit and timestamp.
            units.removeFirst();bytes-=unit.bytes.length;count++;
        }
        return count;
    }
    int clear(){int count=units.size();units.clear();bytes=0;return count;}
    int pendingUnits(){return units.size();}
    int pendingBytes(){return bytes;}
}
