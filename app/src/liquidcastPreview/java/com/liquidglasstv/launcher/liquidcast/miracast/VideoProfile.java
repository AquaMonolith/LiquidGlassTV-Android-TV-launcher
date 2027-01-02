package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.Arrays;
import java.util.List;

/** Choose a common, measured-safe mode, never manufacture a source offer.
 * Preview bounds are UHD/60; actual protocol advertisements must come from the transport.
 */
final class VideoProfile {
    final int width,height,fps;
    VideoProfile(int width,int height,int fps){
        if(width<16||height<16||width>3840||height>2160||fps<1||fps>60)
            throw new IllegalArgumentException("Video profile outside preview safety bounds");
        this.width=width;this.height=height;this.fps=fps;
    }
    static final VideoProfile HD_30=new VideoProfile(1280,720,30);
    static final List<VideoProfile> CANDIDATES=java.util.Collections.unmodifiableList(Arrays.asList(
            new VideoProfile(3840,2160,60),new VideoProfile(3840,2160,30),
            new VideoProfile(2560,1440,60),new VideoProfile(2560,1440,30),
            new VideoProfile(1920,1080,60),new VideoProfile(1920,1080,30),
            new VideoProfile(1280,720,60),HD_30,new VideoProfile(640,480,30)));
    interface Allows { boolean supports(VideoProfile p); }
    long pixels(){return (long)width*height;}
    long pixelRate(){return pixels()*fps;}
    boolean within(int displayWidth,int displayHeight,float displayFps){
        return width<=displayWidth&&height<=displayHeight&&fps<=Math.ceil(displayFps)
                &&displayWidth>0&&displayHeight>0&&displayFps>0;
    }
    /** Source modes are exact negotiated offers, budget is a separate measured transport/CPU limit.
     * Prefer native detail, then frame rate. Null is no mutually safe mode.
     */
    static VideoProfile choose(Iterable<VideoProfile> source,int displayW,int displayH,float displayFps,
                               Allows decoder,Allows budget){
        VideoProfile best=null;
        for(VideoProfile p:source){
            if(p==null||!p.within(displayW,displayH,displayFps)||!decoder.supports(p)||!budget.supports(p))continue;
            if(best==null||p.pixels()>best.pixels()||(p.pixels()==best.pixels()&&p.fps>best.fps))best=p;
        }
        return best;
    }
    @Override public String toString(){return width+" × "+height+" / "+fps+" fps";}
}
