package com.liquidglasstv.receiver;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public class WfdHostTest {
    private static int passed;
    static void yes(boolean value,String what){if(!value)throw new AssertionError(what);}
    static void pass(String name){passed++;System.out.println("PASS "+name);}
    static String request(String method,int seq,String body){return method+" * RTSP/1.0\r\nCSeq: "+seq+"\r\nContent-Length: "+body.length()+"\r\n\r\n"+body;}
    static String response(int seq,String headers){return "RTSP/1.0 200 OK\r\nCSeq: "+seq+"\r\n"+headers+"\r\n";}
    static void run(String messages,ByteArrayOutputStream out,boolean[] play)throws Exception{
        new WfdSession(new ByteArrayInputStream(messages.getBytes(StandardCharsets.US_ASCII)),out,"192.168.49.1",19000,()->play[0]=true).run();
    }
    static void denied(String messages,String name)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();boolean[] play={false};
        try{run(messages,out,play);throw new AssertionError("not denied: "+name);}catch(IOException ok){}
        yes(!play[0],"playing forbidden");pass(name);
    }
    static byte[] rtp(byte[] ts,int offset,int len,int seq,int ssrc){
        byte[] packet=new byte[len+12];packet[0]=(byte)0x80;packet[1]=33;packet[2]=(byte)(seq>>8);packet[3]=(byte)seq;packet[11]=(byte)ssrc;
        System.arraycopy(ts,offset,packet,12,len);return packet;
    }
    public static void main(String[] args)throws Exception{
        String m1=request("OPTIONS",1,"");
        String m3=request("GET_PARAMETER",2,"wfd_video_formats\r\nwfd_client_rtp_ports\r\nwfd_content_protection\r\nwfd_audio_codecs\r\n");
        String m4=request("SET_PARAMETER",3,"wfd_video_formats: "+WfdSession.VIDEO+"\r\nwfd_presentation_URL: rtsp://192.168.49.1/wfd1.0/streamid=0 none\r\nwfd_content_protection: none\r\nwfd_audio_codecs: none\r\n");
        String m5=request("SET_PARAMETER",4,"wfd_trigger_method: SETUP\r\n");
        ByteArrayOutputStream out=new ByteArrayOutputStream();boolean[] play={false};
        run(m1+response(1,"")+m3+m4+m5+response(2,"Session: abc-123;timeout=60\r\n")+response(3,"")+request("TEARDOWN",5,""),out,play);
        String wire=out.toString("US-ASCII");
        yes(play[0],"M7 reached");yes(wire.contains("wfd_content_protection: none"),"No protected capability");
        yes(wire.contains("SETUP rtsp://192.168.49.1/wfd1.0/streamid=0")&&wire.contains("client_port=19000")&&wire.contains("PLAY rtsp://192.168.49.1/wfd1.0/streamid=0"),"M6/M7 output");pass("RTSP M1–M7, teardown");
        denied(m1+request("SET_PARAMETER",5,"wfd_content_protection: HDCP2.1 port=1234\r\n"),"Reject protected negotiation");
        denied(m1+request("SET_PARAMETER",5,"wfd_uibc_setting: enable\r\n"),"Reject UIBC");
        denied(m1+request("SET_PARAMETER",5,"wfd_presentation_URL: rtsp://192.168.1.1/wfd1.0/streamid=0\r\n"),"Reject another endpoint");
        denied(m1+m5,"Reject SETUP before selected format");
        denied("OPTIONS * RTSP/1.0\r\nCSeq: 1\r\nContent-Length: 2147483647\r\n\r\n","Reject oversized length");
        denied("OPTIONS * RTSP/1.0\r\nCSeq: 1\r\nCSeq: 2\r\n\r\n","Reject duplicate CSeq");
        byte[] ts=Files.readAllBytes(Paths.get(args[0]));ByteArrayOutputStream elementary=new ByteArrayOutputStream();int[] count={0}, gaps={0};
        WfdDemux demux=new WfdDemux(new WfdDemux.Video(){public void accessUnit(byte[] a,long pts){yes(pts>=0,"pts");count[0]++;elementary.write(a,0,a.length);}public void gap(){gaps[0]++;}});
        int seq=65520;
        for(int p=0;p<ts.length;){int len=Math.min(7*188,ts.length-p);byte[] packet=rtp(ts,p,len,seq++,1);demux.rtp(packet,packet.length);demux.rtp(packet,packet.length);p+=len;}
        demux.flush();yes(count[0]>=25&&gaps[0]==0&&elementary.size()>0,"Video PES decoded: "+count[0]+" gaps="+gaps[0]);
        Files.write(Paths.get(args[1]),elementary.toByteArray());pass("Actual FFmpeg AVC MPEG-TS over synthetic RTP + duplicate and sequence wrap, units="+count[0]);
        byte[] packet=rtp(ts,0,188,1,2);try{demux.rtp(packet,packet.length);throw new AssertionError("SSRC accepted");}catch(IOException ok){}pass("Reject foreign RTP SSRC");
        byte[] encrypted=Arrays.copyOfRange(ts,0,188);encrypted[3]|=(byte)0x80;
        try{new WfdDemux(new WfdDemux.Video(){public void accessUnit(byte[] a,long pts){} public void gap(){}}).feed(encrypted,0,188);throw new AssertionError("scrambled accepted");}catch(IOException ok){}
        pass("Reject scrambled TS");
        System.out.println("PASS total="+passed);
    }
}
