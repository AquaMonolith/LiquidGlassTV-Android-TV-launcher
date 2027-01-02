package com.liquidglasstv.launcher.liquidcast.miracast;

import java.io.*;

/** Bounded MPEG-TS AVC and optional AAC-LC PES reassembly from an authorized PT33 RTP source. */
final class WfdDemux {
    interface Video {void accessUnit(byte[] data,long ptsUs);void gap();}
    interface Audio {void accessUnit(byte[] data,long ptsUs);void gap();}
    static final int MAX_PES=1024*1024;
    static final int MAX_AUDIO_PES=64*1024;
    private static final long PTS_MOD=1L<<33, PTS_HALF=PTS_MOD/2;
    private final Track video, audio;
    private int pmt=-1,program=-1,rtpSeq=-1,ssrc;
    private boolean haveSsrc;
    WfdDemux(Video out){this(out,null);}
    WfdDemux(Video out,Audio sound){
        video=new Track(MAX_PES,true,out::accessUnit,out::gap);
        audio=sound==null?null:new Track(MAX_AUDIO_PES,false,sound::accessUnit,sound::gap);
    }
    static int u(byte[] a,int i){return a[i]&255;}
    static int u16(byte[] a,int i){return (u(a,i)<<8)|u(a,i+1);}
    static int u32(byte[] a,int i){return (u16(a,i)<<16)|u16(a,i+2);}
    void rtp(byte[] a,int n)throws IOException{
        if(n<12||n>a.length||(u(a,0)>>6)!=2||(u(a,1)&127)!=33)return;
        int offset=12+(u(a,0)&15)*4;if(offset>n)return;
        int end=n;if((u(a,0)&32)!=0){int pad=u(a,n-1);if(pad==0||pad>end-offset)return;end-=pad;}
        if((u(a,0)&16)!=0){if(offset+4>end)return;int words=u16(a,offset+2);offset+=4+words*4;if(offset>end)return;}
        if(end<=offset||(end-offset)%188!=0)return;
        int seq=u16(a,2), id=u32(a,8);
        if(haveSsrc&&ssrc!=id)throw new IOException("Unexpected RTP sender identity");
        haveSsrc=true;ssrc=id;
        if(rtpSeq>=0){
            int advance=(seq-rtpSeq)&65535;
            if(advance==0||advance>32767)return; // Ignore duplicate/late packets, never replay media.
            if(advance!=1)gapAll();
        }
        rtpSeq=seq;
        feed(a,offset,end-offset);
    }
    private void gapAll(){video.loss();if(audio!=null)audio.loss();}
    void feed(byte[] a,int offset,int len)throws IOException{
        if(offset<0||len<0||offset>a.length-len||len%188!=0)throw new IOException("Invalid TS bounds");
        for(int s=offset;s+188<=offset+len;s+=188){
            if(u(a,s)!=0x47)throw new IOException("Invalid TS sync");
            int h=u(a,s+3); if((h&0xc0)!=0)throw new IOException("Scrambled TS is unsupported");
            int packetPid=((u(a,s+1)&31)<<8)|u(a,s+2), control=(h>>4)&3;
            Track track=packetPid==video.pid?video:audio!=null&&packetPid==audio.pid?audio:null;
            if((u(a,s+1)&0x80)!=0){if(track!=null)track.loss();else if(packetPid==0||packetPid==pmt)gapAll();continue;}
            boolean start=(u(a,s+1)&64)!=0;
            if(control==0)continue;
            int pos=s+4,end=s+188;
            if((control&2)!=0){
                int adap=u(a,pos);
                if(pos+1+adap>end){if(track!=null)track.loss();continue;}
                if(adap>0&&(u(a,pos+1)&0x80)!=0&&track!=null)track.loss();
                pos+=1+adap;
            }
            if((control&1)==0||pos>=end)continue;
            if((packetPid==0||packetPid==pmt)&&start){
                int pointer=u(a,pos);
                int section=pos+1+pointer;
                if(section+3>end)continue;
                int sectionLen=((u(a,section+1)&15)<<8)|u(a,section+2);
                int limit=section+3+sectionLen;
                // Small single-packet tables only. CRC and current_next prevent using corrupt/stale tables.
                if(sectionLen<9||sectionLen>1021||limit>end||!crcOk(a,section,limit)
                    ||(u(a,section+1)&0x80)==0||(u(a,section+5)&1)==0)continue;
                int bound=limit-4;
                if(packetPid==0&&u(a,section)==0){
                    int newPmt=-1,newProgram=-1;
                    for(int e=section+8;e+4<=bound;e+=4){if(u16(a,e)!=0){int candidate=u16(a,e+2)&8191;if(candidate>=16&&candidate<8191){newProgram=u16(a,e);newPmt=candidate;break;}}}
                    if(newPmt!=pmt||newProgram!=program){pmt=newPmt;program=newProgram;video.select(-1);if(audio!=null)audio.select(-1);}
                }else if(packetPid==pmt&&u(a,section)==2&&u16(a,section+3)==program&&section+12<=bound){
                    int q=section+12+(u16(a,section+10)&4095), videoPid=-1,audioPid=-1;
                    if(q>bound)continue;
                    boolean valid=true;
                    while(q<bound){
                        if(q+5>bound){valid=false;break;}
                        int type=u(a,q),newPid=u16(a,q+1)&8191,desc=u16(a,q+3)&4095;
                        if(q+5+desc>bound){valid=false;break;}
                        if(newPid>=16&&newPid<8191&&newPid!=pmt){
                            if(type==0x1b&&videoPid<0)videoPid=newPid;
                            if(type==0x0f&&audioPid<0)audioPid=newPid;
                        }
                        q+=5+desc;
                    }
                    if(valid&&(videoPid<0||videoPid!=audioPid)){video.select(videoPid);if(audio!=null)audio.select(audioPid);}
                }
                continue;
            }
            if(track!=null)track.packet(a,pos,end,h&15,start);
        }
    }
    private static boolean crcOk(byte[] a,int from,int to){
        int crc=-1;
        for(int i=from;i<to;i++){
            crc^=u(a,i)<<24;
            for(int bit=0;bit<8;bit++)crc=(crc<<1)^((crc<0)?0x04c11db7:0);
        }
        return crc==0;
    }
    void flush(){video.flush();if(audio!=null)audio.flush();}
    private interface Unit{void accept(byte[] b,long pts);}
    private static final class Track{
        final int max;final boolean video;
        final Unit output;final Runnable gap;
        final ByteArrayOutputStream buffer;
        int pid=-1,last=-1,expected=-1;
        long pts,lastTicks=-1,tickEpoch;
        boolean pending;
        Track(int max,boolean video,Unit output,Runnable gap){
            this.max=max;this.video=video;this.output=output;this.gap=gap;buffer=new ByteArrayOutputStream(Math.min(65536,max));
        }
        void select(int newPid){
            if(pid==newPid)return;
            if(pid>=0)loss();else discard();
            lastTicks=-1;tickEpoch=0;pid=newPid;last=-1;
        }
        void loss(){discard();last=-1;if(pid>=0)gap.run();}
        void packet(byte[] a,int pos,int end,int seq,boolean start)throws IOException{
            if(seq==last)return;
            if(last>=0&&seq!=((last+1)&15))loss();
            last=seq;
            if(start){
                flush();
                if(pos+9>end||u(a,pos)!=0||u(a,pos+1)!=0||u(a,pos+2)!=1)return;
                int streamId=u(a,pos+3);
                if(video?(streamId&0xf0)!=0xe0:(streamId&0xe0)!=0xc0)return;
                int packetLength=u16(a,pos+4),optional=u(a,pos+8);
                if((u(a,pos+6)&0x30)!=0)throw new IOException("Scrambled PES is unsupported");
                int ptsDts=(u(a,pos+7)>>6)&3;
                if((u(a,pos+6)&0xf0)!=0x80||pos+9+optional>end||
                    (ptsDts!=2&&ptsDts!=3)||optional<(ptsDts==3?10:5))return;
                int p=pos+9;
                if((u(a,p)>>4)!=ptsDts||(u(a,p)&1)==0||(u(a,p+2)&1)==0||(u(a,p+4)&1)==0)return;
                long ticks=((long)(u(a,p)&14)<<29)|((long)u(a,p+1)<<22)|((long)(u(a,p+2)&254)<<14)|((long)u(a,p+3)<<7)|((u(a,p+4)&254)>>1);
                if(lastTicks>=0&&lastTicks-ticks>PTS_HALF)tickEpoch+=PTS_MOD;
                else if(lastTicks>=0&&ticks-lastTicks>PTS_HALF)return; // late pre-wrap PES
                lastTicks=ticks;pts=(ticks+tickEpoch)*1000/90;
                expected=packetLength==0?-1:packetLength-3-optional;
                if((packetLength>0&&expected<=0)||(!video&&expected<0)||expected>max)return;
                pending=true;pos+=9+optional;
            }
            if(!pending||pos>=end)return;
            int count=end-pos;if(expected>=0)count=Math.min(count,expected-buffer.size());
            if(count<0||buffer.size()+count>max){loss();return;}
            buffer.write(a,pos,count);if(expected>=0&&buffer.size()==expected)flush();
        }
        void flush(){
            if(pending&&buffer.size()>0&&(expected<0||buffer.size()==expected)){
                byte[] bytes=buffer.toByteArray();long time=pts;discard();output.accept(bytes,time);
            }else{
                boolean incomplete=pending;discard();if(incomplete)gap.run();
            }
        }
        private void discard(){buffer.reset();pending=false;expected=-1;}
    }
}
