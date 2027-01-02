package com.liquidglasstv.receiver;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** No LAN, device or external content. Real loopback TCP/UDP plus synthetic A/V TS fixture. */
public final class WfdAvTest {
    static int tests;
    static void yes(boolean value,String name){if(!value)throw new AssertionError(name);}
    static void pass(String s){tests++;System.out.println("PASS "+s);}
    static final class Capture implements WfdDemux.Video,WfdDemux.Audio{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        int packets,gaps;
        long previous=-1;
        public void accessUnit(byte[] b,long pts){
            yes(pts>=0,"PTS nonnegative");previous=pts;packets++;data.write(b,0,b.length);
        }
        public void gap(){gaps++;}
    }
    static final class AudioFrames {
        ByteArrayOutputStream adts=new ByteArrayOutputStream();
        int frames;
        long previous=-1;
        final AacAdts parser=new AacAdts(this::raw);
        void raw(byte[] raw,long pts){
            yes(pts>=0,"AAC timestamp");yes(raw.length>0&&raw.length<=8184,"AAC bounded");
            previous=pts;frames++;
            int n=raw.length+7;
            byte[] h={(byte)0xff,(byte)0xf1,0x4c,(byte)(0x80|(n>>11)),(byte)(n>>3),(byte)(((n&7)<<5)|0x1f),(byte)0xfc};
            adts.write(h,0,h.length);adts.write(raw,0,raw.length);
        }
    }
    static final class Audio implements WfdDemux.Audio{
        final AudioFrames frames=new AudioFrames();int gaps,pes;
        public void accessUnit(byte[] b,long pts){pes++;frames.parser.feed(b,pts);}
        public void gap(){gaps++;frames.parser.reset();}
    }
    static byte[] rtp(byte[] ts,int offset,int len,int seq){
        return WfdHostTest.rtp(ts,offset,len,seq,7);
    }
    static String request(String method,int seq,String body){return WfdHostTest.request(method,seq,body);}
    static String response(int seq,String headers){return WfdHostTest.response(seq,headers);}
    static String selection(String audio){
        return "wfd_video_formats: "+WfdSession.VIDEO+"\r\nwfd_presentation_URL: rtsp://127.0.0.1/wfd1.0/streamid=0 none\r\nwfd_content_protection: none\r\nwfd_audio_codecs: "+audio+"\r\n";
    }
    static void write(OutputStream out,String s)throws IOException{out.write(s.getBytes(StandardCharsets.US_ASCII));out.flush();}
    static void rejected(String audio,boolean capable)throws Exception{
        String script=request("OPTIONS",1,"")+response(1,"")+request("SET_PARAMETER",2,selection(audio));
        try{
            new WfdSession(new ByteArrayInputStream(script.getBytes(StandardCharsets.US_ASCII)),new ByteArrayOutputStream(),"127.0.0.1",19000,capable,x->{throw new AssertionError("Unauthorized PLAY");}).run();
            throw new AssertionError("accepted "+audio);
        }catch(IOException expected){}
    }
    static void testNegotiation()throws Exception{
        rejected("AAC 00000001 00",false);
        rejected("AAC 00000003 00",true);rejected("LPCM 00000002 00",true);rejected("AC3 00000001 00",true);
        rejected("AAC 00000001 00, LPCM 00000002 00",true);
        pass("AAC only when locally supported, rejects unsupported/multiple modes");
    }
    static void testAdtsSplits(Audio source)throws Exception{
        byte[] bytes=source.frames.adts.toByteArray();
        AudioFrames split=new AudioFrames();
        // Deliberately split every header/body, including many single-byte feeds.
        for(int p=0;p<bytes.length;){int n=Math.min(1+(p%13),bytes.length-p);split.parser.feed(Arrays.copyOfRange(bytes,p,p+n),0);p+=n;}
        yes(Arrays.equals(bytes,split.adts.toByteArray()),"fragmented ADTS reassembly");
        AudioFrames timing=new AudioFrames();timing.parser.feed(bytes,1000000);
        yes(timing.previous==1000000+(long)(timing.frames-1)*1024*1000000/48000,"PCM frame PTS cadence");
        byte[] header=Arrays.copyOf(bytes,7);
        header[2]=0x50; // another sample rate
        try{new AacAdts((a,p)->{}).feed(header,0);throw new AssertionError("invalid type accepted");}
        catch(IllegalArgumentException expected){}
        header=Arrays.copyOf(bytes,7);header[6]|=1;
        try{new AacAdts((a,p)->{}).feed(header,0);throw new AssertionError("multi-block accepted");}
        catch(IllegalArgumentException expected){}
        int firstLen=((bytes[3]&3)<<11)|((bytes[4]&255)<<3)|((bytes[5]&255)>>5);
        byte[] crcVariant=new byte[firstLen+2];System.arraycopy(bytes,0,crcVariant,0,7);
        crcVariant[1]=(byte)((crcVariant[1]|8)&~1); // MPEG-2 ID, CRC present
        int total=crcVariant.length;crcVariant[3]=(byte)((crcVariant[3]&252)|(total>>11));
        crcVariant[4]=(byte)(total>>3);crcVariant[5]=(byte)((crcVariant[5]&31)|((total&7)<<5));
        System.arraycopy(bytes,7,crcVariant,9,firstLen-7);
        AudioFrames variant=new AudioFrames();variant.parser.feed(crcVariant,0);
        yes(Arrays.equals(Arrays.copyOf(bytes,firstLen),variant.adts.toByteArray()),"MPEG-2 ADTS CRC header stripping");
        pass("Incremental ADTS, exact bytes, MPEG-2 and CRC header, frame PTS and unsupported header rejection");
    }
    static void loopback(byte[] ts,Capture video,Audio audio)throws Exception{
        InetAddress local=InetAddress.getByName("127.0.0.1");
        CountDownLatch sent=new CountDownLatch(1),received=new CountDownLatch(1);
        AtomicReference<Throwable> error=new AtomicReference<>();
        try(ServerSocket server=new ServerSocket(0,1,local);DatagramSocket udp=new DatagramSocket(new InetSocketAddress(local,0))){
            udp.setReceiveBufferSize(1024*1024);udp.setSoTimeout(4000);server.setSoTimeout(4000);
            int port=udp.getLocalPort();
            Thread sender=new Thread(()->{
                try(Socket peer=server.accept();DatagramSocket stream=new DatagramSocket(new InetSocketAddress(local,0))){
                    peer.setSoTimeout(4000);
                    InputStream input=peer.getInputStream();OutputStream out=peer.getOutputStream();
                    write(out,request("OPTIONS",1,""));
                    yes(WfdSession.read(input).first.startsWith("RTSP/1.0 200"),"RTSP M1");
                    yes(WfdSession.read(input).first.startsWith("OPTIONS"),"RTSP M2");
                    write(out,response(1,""));
                    write(out,request("GET_PARAMETER",2,"wfd_audio_codecs\r\nwfd_content_protection\r\nwfd_client_rtp_ports\r\n"));
                    String caps=WfdSession.read(input).body;
                    yes(caps.contains("wfd_audio_codecs: "+WfdSession.AUDIO)&&caps.contains("wfd_content_protection: none"),"real caps");
                    write(out,request("SET_PARAMETER",3,selection(WfdSession.AUDIO)));
                    yes(WfdSession.read(input).first.startsWith("RTSP/1.0 200"),"RTSP M4");
                    write(out,request("SET_PARAMETER",4,"wfd_trigger_method: SETUP\r\n"));
                    yes(WfdSession.read(input).first.startsWith("RTSP/1.0 200"),"M5");
                    WfdSession.Packet setup=WfdSession.read(input);
                    yes(setup.first.startsWith("SETUP")&&setup.header("transport").contains("client_port="+port),"M6 port");
                    write(out,response(2,"Session: fixture-1\r\n"));
                    yes(WfdSession.read(input).first.startsWith("PLAY"),"M7");
                    write(out,response(3,""));
                    yes(sent.await(4,TimeUnit.SECONDS),"sink playing callback");
                    byte[] last=null;int seq=65520;
                    for(int p=0;p<ts.length;){
                        int len=Math.min(ts.length-p,7*188);byte[] packet=rtp(ts,p,len,seq++);
                        stream.send(new DatagramPacket(packet,packet.length,local,port));
                        // exact duplicate and late duplicate exercise, including RTP seq wrap
                        stream.send(new DatagramPacket(packet,packet.length,local,port));
                        if(last!=null&&p%14==0)stream.send(new DatagramPacket(last,last.length,local,port));
                        last=packet;p+=len;
                        Thread.sleep(1);
                    }
                    yes(received.await(8,TimeUnit.SECONDS),"sink received original TS");
                    write(out,request("TEARDOWN",5,""));
                    yes(WfdSession.read(input).first.startsWith("RTSP/1.0 200"),"teardown");
                }catch(Throwable t){error.set(t);}
            },"test-sender");
            sender.start();
            try(Socket tcp=new Socket(local,server.getLocalPort())){
                tcp.setSoTimeout(10000);
                WfdDemux demux=new WfdDemux(video,audio);
                Thread media=new Thread(()->{
                    try{
                        yes(sent.await(4,TimeUnit.SECONDS),"M7 before RTP");
                        byte[] bytes=new byte[8192];int unique=0,last=-1,expected=(ts.length+7*188-1)/(7*188);
                        while(unique<expected){
                            DatagramPacket p=new DatagramPacket(bytes,bytes.length);udp.receive(p);
                            int seq=WfdDemux.u16(bytes,2),delta=(seq-last)&65535;
                            if(last<0||(delta>0&&delta<32768)){unique++;last=seq;}
                            demux.rtp(bytes,p.getLength());
                        }
                        demux.flush();received.countDown();
                    }catch(Throwable t){error.compareAndSet(null,t);}
                },"test-media");
                media.start();
                new WfdSession(tcp.getInputStream(),tcp.getOutputStream(),"127.0.0.1",port,true,selected->{yes(selected,"M4 AAC selected");sent.countDown();}).run();
                media.join(9000);yes(!media.isAlive(),"media thread done");
            }
            sender.join(9000);yes(!sender.isAlive(),"sender thread done");
            if(error.get()!=null)throw new AssertionError("loopback failed",error.get());
        }
    }
    public static void main(String[] args)throws Exception{
        byte[] ts=Files.readAllBytes(Paths.get(args[0]));
        testNegotiation();
        Capture video=new Capture();Audio audio=new Audio();
        loopback(ts,video,audio);
        yes(video.packets>=80&&audio.frames.frames>=130&&video.gaps==0&&audio.gaps==0,"both tracks intact "+video.packets+"/"+audio.frames.frames+" gaps "+video.gaps+"/"+audio.gaps);
        Files.write(Paths.get(args[1]),video.data.toByteArray());
        Files.write(Paths.get(args[2]),audio.frames.adts.toByteArray());
        pass("Live loopback RTSP M1–M7 + UDP/RTP + duplicate/late/wrap: AVC="+video.packets+" AAC="+audio.frames.frames);
        testAdtsSplits(audio);
        Capture lostVideo=new Capture();Audio lostAudio=new Audio();
        WfdDemux damaged=new WfdDemux(lostVideo,lostAudio);
        boolean dropped=false;
        // FFmpeg fixture audio PID is 0x101; assert it by inspecting stream start id, then drop a continuation.
        int audioPid=-1;
        for(int p=0;p<ts.length;p+=188){
            int pid=((ts[p+1]&31)<<8)|(ts[p+2]&255),control=(ts[p+3]>>4)&3,pos=p+4;
            if(control==3)pos+=1+(ts[pos]&255);
            if((control&1)!=0&&(ts[p+1]&64)!=0&&pos+4<=p+188&&ts[pos]==0&&ts[pos+1]==0&&ts[pos+2]==1&&(ts[pos+3]&0xe0)==0xc0)audioPid=pid;
            if(!dropped&&audioPid>0&&pid==audioPid&&(ts[p+1]&64)==0&&(control&1)!=0){dropped=true;continue;}
            damaged.feed(ts,p,188);
        }
        damaged.flush();
        yes(dropped&&lostAudio.gaps>0&&lostVideo.gaps==0&&lostVideo.packets==video.packets,"audio-only TS loss must not reset AVC");
        yes(Arrays.equals(lostVideo.data.toByteArray(),video.data.toByteArray()),"AVC unaffected");
        pass("Independent TS continuity: audio-only loss preserves every AVC byte");
        Capture onlyVideo=new Capture();WfdDemux noAudio=new WfdDemux(onlyVideo);
        noAudio.feed(ts,0,ts.length);noAudio.flush();
        yes(Arrays.equals(onlyVideo.data.toByteArray(),video.data.toByteArray()),"video-only fallback");
        pass("Video-only fallback ignores unselected audio");
        // Malformed PSI, TS scrambling and RTP gap guards.
        Capture gapVideo=new Capture();Audio gapAudio=new Audio();WfdDemux gap=new WfdDemux(gapVideo,gapAudio);
        int seq=1;
        for(int p=0;p<ts.length;){int len=Math.min(7*188,ts.length-p);if(seq==35){p+=len;seq++;continue;}byte[] pkt=rtp(ts,p,len,seq++);gap.rtp(pkt,pkt.length);p+=len;}
        gap.flush();yes(gapVideo.gaps>0&&gapAudio.gaps>0,"RTP missing packet invalidates incomplete PES in both tracks");pass("RTP loss resets incomplete A/V rather than decoding corrupt bytes");
        byte[] encrypted=Arrays.copyOfRange(ts,0,188);encrypted[3]|=(byte)0x80;
        try{new WfdDemux(new Capture(),new Audio()).feed(encrypted,0,188);throw new AssertionError("scrambled accepted");}
        catch(IOException expected){}
        pass("Reject scrambled multiplex with audio enabled");
        System.out.println("PASS A/V total="+tests);
    }
}
