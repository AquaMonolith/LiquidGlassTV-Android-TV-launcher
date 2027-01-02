package com.liquidglasstv.launcher.liquidcast.pc;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Byte-derived format selection, shared by host and Android. An extension/MIME is never proof of type. */
final class PhoneMediaKind {
    static final int JPEG=1, PNG=2, MP4=3, HEIF=4, MOV=5;
    static boolean video(int kind){return kind==MP4||kind==MOV;}
    static String extension(int kind){
        switch(kind){case JPEG:return ".jpg";case PNG:return ".png";case MP4:return ".mp4";case HEIF:return ".heic";case MOV:return ".mov";default:throw new IllegalArgumentException("Invalid media kind");}
    }
    private static long u32(byte[] b,int i){return ((long)(b[i]&255)<<24)|((long)(b[i+1]&255)<<16)|((long)(b[i+2]&255)<<8)|(b[i+3]&255);}
    private static String four(byte[] b,int i){return new String(b,i,4,StandardCharsets.US_ASCII);}
    private static boolean mp4Brand(String x){return x.equals("isom")||x.matches("iso[2-9]")||x.equals("mp41")||x.equals("mp42")||x.equals("avc1")||x.equals("M4V ")||x.equals("M4VH")||x.equals("M4VP");}
    private static boolean heifBrand(String x){return x.equals("heic")||x.equals("heix")||x.equals("mif1")||x.equals("heim")||x.equals("heis");}
    private static boolean unsupportedImageBrand(String x){return x.equals("avif")||x.equals("avis")||x.equals("hevc")||x.equals("hevx")||x.equals("msf1")||x.equals("hevm")||x.equals("hevs");}
    static int detect(byte[] b,int off,int len) {
        if(b==null||off<0||len<12||off>b.length-len)return 0;
        if((b[off]&255)==255&&(b[off+1]&255)==216&&(b[off+2]&255)==255)return JPEG;
        if(Arrays.equals(Arrays.copyOfRange(b,off,off+8),new byte[]{(byte)137,80,78,71,13,10,26,10}))return PNG;
        // ISO-BMFF or modern QuickTime: validate bounded top-level boxes, not only "ftyp".
        // Required media boxes distinguish still image from timed movie. Unsupported sequence and AVIF brands are rejected.
        int p=off,end=off+len,boxes=0;boolean ftyp=false,moov=false,mdat=false,meta=false;
        int kind=0;
        while(p<end){
            if(++boxes>256||end-p<8)return 0;
            long size=u32(b,p);String type=four(b,p+4);int header=8;
            if(size==1){
                if(end-p<16||u32(b,p+8)!=0)return 0;
                size=u32(b,p+12);header=16; // bounded input < 2^32
            } else if(size==0)size=end-p;
            if(size<header||size>end-p)return 0;
            int payload=p+header, next=p+(int)size;
            if(type.equals("ftyp")){
                if(ftyp||next-payload<8||(next-payload-8)%4!=0||(next-payload-8)/4>64)return 0;
                boolean quicktime=false,heif=false,mp4=false,badImage=false;
                String major=four(b,payload);
                for(int q=payload;q<next;q+=4){if(q==payload+4)continue;String brand=four(b,q);
                    quicktime|=brand.equals("qt  ");heif|=heifBrand(brand);mp4|=mp4Brand(brand);badImage|=unsupportedImageBrand(brand);}
                if(badImage||quicktime&&heif||heif&&mp4)return 0;
                if(quicktime&&!major.equals("qt  "))return 0;
                kind=quicktime?MOV:heif?HEIF:mp4?MP4:0;
                if(kind==0)return 0;
                ftyp=true;
            }else if(type.equals("moov")){if(moov||next-payload<8)return 0;moov=true;}
            else if(type.equals("mdat")){if(next<=payload)return 0;mdat=true;}
            else if(type.equals("meta")){if(meta||next-payload<12)return 0;meta=true;}
            else if(!ftyp&&!type.equals("free")&&!type.equals("skip")&&!type.equals("wide"))return 0;
            p=next;
        }
        if(!ftyp)return 0;
        return kind==HEIF?(meta&&!moov&&mdat?HEIF:0):(moov&&mdat?kind:0);
    }
}
