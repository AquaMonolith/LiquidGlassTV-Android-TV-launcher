package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.Arrays;

/** Incremental, bounded AAC-LC/48 kHz/stereo ADTS parser. One raw AAC block per frame. */
final class AacAdts {
    interface Frame {void accept(byte[] raw,long ptsUs);}
    static final int MAX_FRAME=8191;
    static final int RATE=48000, CHANNELS=2, SAMPLES=1024;
    private final Frame output;
    private final byte[] frame=new byte[MAX_FRAME];
    private int used,total,header;
    private long anchor,frames;
    AacAdts(Frame output){this.output=output;}
    void reset(){used=total=header=0;frames=0;}
    void feed(byte[] pes,long ptsUs){
        if(used==0){anchor=ptsUs;frames=0;}
        int pos=0;
        while(pos<pes.length){
            if(used<7){
                int n=Math.min(7-used,pes.length-pos);
                System.arraycopy(pes,pos,frame,used,n);used+=n;pos+=n;
                if(used<7)return;
                int b1=frame[1]&255,b2=frame[2]&255,b3=frame[3]&255,b4=frame[4]&255,b5=frame[5]&255,b6=frame[6]&255;
                // Both MPEG-2 and MPEG-4 ADTS are used by WFD senders.
                int channels=((b2&1)<<2)|(b3>>6);
                header=(b1&1)==0?9:7;total=((b3&3)<<11)|(b4<<3)|(b5>>5);
                if((frame[0]&255)!=255||(b1&0xf6)!=0xf0||(b2>>6)!=1||((b2>>2)&15)!=3||
                    channels!=CHANNELS||(b6&3)!=0||total<=header||total>MAX_FRAME){
                    reset();throw new IllegalArgumentException("Only AAC-LC stereo 48 kHz single-block ADTS is supported");
                }
            }
            int n=Math.min(total-used,pes.length-pos);
            System.arraycopy(pes,pos,frame,used,n);used+=n;pos+=n;
            if(used==total){
                byte[] raw=Arrays.copyOfRange(frame,header,total);
                long time=anchor+frames*SAMPLES*1000000L/RATE;frames++;
                used=total=header=0;output.accept(raw,time);
            }
        }
    }
}
