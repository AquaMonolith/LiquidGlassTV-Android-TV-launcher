package com.liquidglasstv.launcher.liquidcast.miracast;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;

/** Read-only SDK capability probe. Declared limits are NOT actual playback/reception evidence. */
final class VideoProfileProbe {
    private static final String MIME="video/avc";
    static final class Result {
        final VideoProfile reported,hardware;
        Result(VideoProfile reported,VideoProfile hardware){this.reported=reported;this.hardware=hardware;}
    }
    static Result inspect(int displayW,int displayH,float displayFps){
        MediaCodecInfo[] infos=new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        return new Result(
                VideoProfile.choose(VideoProfile.CANDIDATES,displayW,displayH,displayFps,p->supports(infos,p,false),p->true),
                VideoProfile.choose(VideoProfile.CANDIDATES,displayW,displayH,displayFps,p->supports(infos,p,true),p->true));
    }
    private static boolean supports(MediaCodecInfo[] infos,VideoProfile p,boolean requireHardware){
        for(MediaCodecInfo info:infos){
            if(info.isEncoder())continue;
            if(requireHardware&&(Build.VERSION.SDK_INT<29||!info.isHardwareAccelerated()||info.isSoftwareOnly()))continue;
            try{
                MediaCodecInfo.CodecCapabilities cap=info.getCapabilitiesForType(MIME);
                if(cap.isFeatureRequired(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback)
                        ||cap.isFeatureRequired(MediaCodecInfo.CodecCapabilities.FEATURE_TunneledPlayback))continue;
                MediaCodecInfo.VideoCapabilities video=cap.getVideoCapabilities();
                if(video!=null&&video.areSizeAndRateSupported(p.width,p.height,p.fps))return true;
            }catch(RuntimeException unsupported){/* No compatibility assumption for unknown codecs. */}
        }
        return false;
    }
}
