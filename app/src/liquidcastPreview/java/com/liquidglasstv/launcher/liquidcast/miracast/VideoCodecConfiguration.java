package com.liquidglasstv.launcher.liquidcast.miracast;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.os.Build;
import java.nio.ByteBuffer;

/** Exact negotiated dimensions and frame rate; optional Android real-time hints, not performance claims. */
final class VideoCodecConfiguration {
    static final String MIME="video/avc";
    static MediaFormat format(VideoProfile profile,byte[] sps,byte[] pps,boolean realtime,boolean lowLatency){
        MediaFormat f=MediaFormat.createVideoFormat(MIME,profile.width,profile.height);
        f.setInteger(MediaFormat.KEY_FRAME_RATE,profile.fps);
        f.setByteBuffer("csd-0",ByteBuffer.wrap(sps));f.setByteBuffer("csd-1",ByteBuffer.wrap(pps));
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,WfdDemux.MAX_PES);
        if(realtime){
            f.setInteger(MediaFormat.KEY_PRIORITY,0);
            f.setFloat(MediaFormat.KEY_OPERATING_RATE,profile.fps);
            if(Build.VERSION.SDK_INT>=30&&lowLatency)f.setInteger(MediaFormat.KEY_LOW_LATENCY,1);
        }
        return f;
    }
    static String decoder(MediaCodecList list,MediaFormat format){
        if(Build.VERSION.SDK_INT>=29){
            for(MediaCodecInfo info:list.getCodecInfos()){
                if(info.isEncoder()||!info.isHardwareAccelerated()||info.isSoftwareOnly())continue;
                try{
                    MediaCodecInfo.CodecCapabilities c=info.getCapabilitiesForType(MIME);
                    if(!c.isFeatureRequired(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback)
                            &&!c.isFeatureRequired(MediaCodecInfo.CodecCapabilities.FEATURE_TunneledPlayback)
                            &&c.isFormatSupported(format))return info.getName();
                }catch(RuntimeException unsupported){/* continue to another exact format match */}
            }
        }
        return list.findDecoderForFormat(format);
    }
    static boolean lowLatency(MediaCodecInfo info){
        if(Build.VERSION.SDK_INT<30)return false;
        try{return info.getCapabilitiesForType(MIME).isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency);}
        catch(RuntimeException unsupported){return false;}
    }
    static void validateOutput(MediaFormat f,VideoProfile profile){
        int w=f.getInteger(MediaFormat.KEY_WIDTH),h=f.getInteger(MediaFormat.KEY_HEIGHT);
        int l=f.containsKey("crop-left")?f.getInteger("crop-left"):0;
        int t=f.containsKey("crop-top")?f.getInteger("crop-top"):0;
        int r=f.containsKey("crop-right")?f.getInteger("crop-right"):w-1;
        int b=f.containsKey("crop-bottom")?f.getInteger("crop-bottom"):h-1;
        // Vendor-coded stride can be larger than visible size (e.g. 1088 -> 1080).
        // Validate the visible crop, while still bounding coded allocations conservatively.
        if(w<=0||h<=0||w>aligned64(profile.width)||h>aligned64(profile.height)
                ||l<0||t<0||r>=w||b>=h||r<l||b<t
                ||r-l+1!=profile.width||b-t+1!=profile.height)
            throw new IllegalStateException("Output does not match negotiated profile "+profile);
    }
    private static int aligned64(int n){return (n+63)&~63;}
}
