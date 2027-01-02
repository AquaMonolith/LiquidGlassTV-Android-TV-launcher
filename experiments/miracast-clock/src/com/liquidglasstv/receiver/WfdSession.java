package com.liquidglasstv.receiver;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Foreground-only unprotected WFD RTSP sink. No external URL resolution or UIBC. */
final class WfdSession {
    static final int MAX_HEADER=8192, MAX_BODY=16384;
    static final int RTP_PORT=7236;
    static final String AUDIO="AAC 00000001 00";
    static final String VIDEO="00 00 01 04 00000020 00000000 00000000 00 0000 0000 00 none none";
    private final InputStream input;
    private final OutputStream output;
    private final String peer;
    private final int udp;
    private final boolean audioCapable;
    private final java.util.function.Consumer<Boolean> playing;
    private boolean audioAccepted;
    private int state=0, outgoing=0, setupSeq=-1, playSeq=-1;
    private String presentation, session;
    private boolean ended;
    private boolean formatAccepted;
    WfdSession(InputStream input,OutputStream output,String peer,int udp,Runnable playing){
        this(input,output,peer,udp,false,ignored->playing.run());
    }
    WfdSession(InputStream input,OutputStream output,String peer,int udp,boolean audioCapable,java.util.function.Consumer<Boolean> playing){
        this.input=input;this.output=output;this.peer=peer;this.udp=udp;this.audioCapable=audioCapable;this.playing=playing;
    }
    static class Packet{
        final String first,body; final Map<String,String> headers;
        Packet(String first,String body,Map<String,String> headers){this.first=first;this.body=body;this.headers=headers;}
        String header(String name){return headers.get(name.toLowerCase(Locale.ROOT));}
    }
    static Packet read(InputStream input)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        int tail=0;
        while(b.size()<MAX_HEADER){
            int c=input.read();if(c<0){if(b.size()==0)return null;throw new EOFException("RTSP header");}
            b.write(c);tail=(tail<<8)|c;
            if(tail==0x0d0a0d0a)break;
        }
        if(tail!=0x0d0a0d0a)throw new IOException("Oversized RTSP header");
        String[] lines=new String(b.toByteArray(),StandardCharsets.US_ASCII).split("\r\n");
        if(lines.length==0||lines[0].length()>1024)throw new IOException("Malformed RTSP");
        Map<String,String> h=new HashMap<>();
        for(int i=1;i<lines.length;i++){
            int sep=lines[i].indexOf(':');if(sep<=0)throw new IOException("Malformed header");
            String key=lines[i].substring(0,sep).trim().toLowerCase(Locale.ROOT);
            if(h.put(key,lines[i].substring(sep+1).trim())!=null)throw new IOException("Duplicate header");
        }
        int n=0;try{if(h.get("content-length")!=null)n=Integer.parseInt(h.get("content-length"));}catch(NumberFormatException e){throw new IOException("Bad length");}
        if(n<0||n>MAX_BODY)throw new IOException("Oversized body");
        byte[] body=new byte[n];new DataInputStream(input).readFully(body);
        return new Packet(lines[0],new String(body,StandardCharsets.US_ASCII),h);
    }
    static Map<String,String> params(String body)throws IOException{
        Map<String,String> p=new HashMap<>();
        for(String line:body.split("\r\n")){
            if(line.trim().isEmpty())continue;
            int k=line.indexOf(':');String key=(k>=0?line.substring(0,k):line).trim().toLowerCase(Locale.ROOT);
            if(!key.matches("[a-z0-9_]+")||p.put(key,k>=0?line.substring(k+1).trim():"")!=null)throw new IOException("Malformed parameters");
        }return p;
    }
    void run()throws IOException{
        for(int i=0;i<512&&!ended;i++){
            Packet p=read(input);if(p==null)return;handle(p);
        }
    }
    void handle(Packet p)throws IOException{
        String raw=p.header("cseq");if(raw==null||!raw.matches("[0-9]{1,9}"))throw new IOException("Missing CSeq");
        int cseq=Integer.parseInt(raw);
        if(p.first.startsWith("RTSP/1.0 ")){
            if(!p.first.startsWith("RTSP/1.0 200 "))throw new IOException("Source rejected RTSP");
            if(state==3&&cseq==setupSeq){
                String s=p.header("session");if(s==null)throw new IOException("Missing session");
                session=s.split(";")[0].trim();
                if(!session.matches("[A-Za-z0-9_.-]{1,80}"))throw new IOException("Invalid session");
                playSeq=++outgoing;state=4;write("PLAY "+presentation+" RTSP/1.0\r\nCSeq: "+playSeq+"\r\nSession: "+session+"\r\n\r\n");
            }else if(state==4&&cseq==playSeq){state=5;playing.accept(audioAccepted);}
            return;
        }
        String[] request=p.first.split(" ");
        if(request.length!=3||!"RTSP/1.0".equals(request[2]))throw new IOException("Invalid request");
        switch(request[0]){
            case "OPTIONS":
                if(state!=0)throw new IOException("Repeated negotiation");
                ok(cseq,"Public: org.wfa.wfd1.0, GET_PARAMETER, SET_PARAMETER\r\n","");
                state=1;write("OPTIONS * RTSP/1.0\r\nCSeq: "+(++outgoing)+"\r\nRequire: org.wfa.wfd1.0\r\n\r\n");break;
            case "GET_PARAMETER":
                if(state<1)throw new IOException("Unexpected GET_PARAMETER");
                if(p.body.trim().isEmpty()){ok(cseq,"","");break;}
                Map<String,String> wanted=params(p.body);
                StringBuilder body=new StringBuilder();
                Map<String,String> caps=new LinkedHashMap<>();
                caps.put("wfd_video_formats",VIDEO);caps.put("wfd_audio_codecs",audioCapable?AUDIO:"none");
                caps.put("wfd_content_protection","none");caps.put("wfd_client_rtp_ports","RTP/AVP/UDP;unicast "+udp+" 0 mode=play");
                caps.put("wfd_display_edid","none");caps.put("wfd_uibc_capability","none");caps.put("wfd_connector_type","05");
                for(String key:wanted.keySet())if(caps.containsKey(key))body.append(key).append(": ").append(caps.get(key)).append("\r\n");
                ok(cseq,"Content-Type: text/parameters\r\n",body.toString());break;
            case "SET_PARAMETER":{
                if(state<1)throw new IOException("Unexpected SET_PARAMETER");
                Map<String,String> map=params(p.body);
                String cp=map.get("wfd_content_protection");
                if(cp!=null&&!"none".equalsIgnoreCase(cp)){reject(cseq);throw new IOException("Protected streaming not supported");}
                if(map.containsKey("wfdx_video_formats")||map.containsKey("wfd2_video_formats")||map.containsKey("microsoft_custom_video_formats")){reject(cseq);throw new IOException("Only legacy AVC format supported");}
                String f=map.get("wfd_video_formats");
                if(f!=null){
                    String[] fields=f.split("\\s+");if(fields.length<7||!fields[4].equalsIgnoreCase("00000020")||!fields[2].equalsIgnoreCase("01")){reject(cseq);throw new IOException("Unsupported format");}
                    formatAccepted=true;
                }
                String audio=map.get("wfd_audio_codecs");
                if(audio!=null){
                    if(state!=1||(!"none".equalsIgnoreCase(audio)&&(!audioCapable||!AUDIO.equalsIgnoreCase(audio.replaceAll("\\s+"," "))))){
                        reject(cseq);throw new IOException("Unsupported audio selection");
                    }
                    audioAccepted=!"none".equalsIgnoreCase(audio);
                }
                if(map.containsKey("wfd_uibc_setting")&&!"disable".equalsIgnoreCase(map.get("wfd_uibc_setting"))){reject(cseq);throw new IOException("Remote input unsupported");}
                if(map.containsKey("wfd_presentation_url")){
                    String url=map.get("wfd_presentation_url").split("\\s+")[0];
                    try{URI u=new URI(url);if(!"rtsp".equals(u.getScheme())||!peer.equals(u.getHost())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=RTP_PORT)||u.getRawQuery()!=null||u.getRawFragment()!=null||u.getRawPath()==null||!u.getRawPath().matches("/[a-zA-Z0-9_./=/-]{1,128}"))throw new IOException("Invalid source URL");}
                    catch(URISyntaxException e){throw new IOException("Invalid source URL");}
                    presentation=url;
                }
                String trigger=map.get("wfd_trigger_method");
                if("TEARDOWN".equals(trigger)){ok(cseq,"","");ended=true;break;}
                if("SETUP".equals(trigger)){
                    if(state!=1||!formatAccepted||presentation==null){reject(cseq);throw new IOException("Incomplete selection");}
                    ok(cseq,"","");setupSeq=++outgoing;state=3;
                    write("SETUP "+presentation+" RTSP/1.0\r\nCSeq: "+setupSeq+"\r\nTransport: RTP/AVP/UDP;unicast;client_port="+udp+"\r\n\r\n");break;
                }
                ok(cseq,"","");break;
            }
            case "TEARDOWN":ok(cseq,"","");ended=true;break;
            default:reject(cseq);throw new IOException("Unsupported RTSP request");
        }
    }
    private void ok(int cseq,String extra,String body)throws IOException{
        byte[] bytes=body.getBytes(StandardCharsets.US_ASCII);
        write("RTSP/1.0 200 OK\r\nCSeq: "+cseq+"\r\n"+extra+"Content-Length: "+bytes.length+"\r\n\r\n"+body);
    }
    private void reject(int cseq)throws IOException{write("RTSP/1.0 403 Forbidden\r\nCSeq: "+cseq+"\r\nContent-Length: 0\r\n\r\n");}
    private void write(String s)throws IOException{output.write(s.getBytes(StandardCharsets.US_ASCII));output.flush();}
}
