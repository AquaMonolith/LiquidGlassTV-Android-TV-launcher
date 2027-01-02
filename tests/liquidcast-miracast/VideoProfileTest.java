package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.Arrays;
import java.util.Collections;

public final class VideoProfileTest {
    private static void same(VideoProfile actual,VideoProfile expected,String label){
        if(actual!=expected)throw new AssertionError(label+": "+actual+" != "+expected);
    }
    public static void main(String[] args) {
        VideoProfile uhd60=new VideoProfile(3840,2160,60),uhd30=new VideoProfile(3840,2160,30);
        VideoProfile fhd60=new VideoProfile(1920,1080,60),fhd30=new VideoProfile(1920,1080,30);
        VideoProfile hd=VideoProfile.HD_30;
        java.util.List<VideoProfile> source=Arrays.asList(hd,fhd30,uhd30,fhd60,uhd60);
        same(VideoProfile.choose(source,3840,2160,60,p->true,p->true),uhd60,"full quality");
        same(VideoProfile.choose(source,3840,2160,60,p->p!=uhd60,p->true),uhd30,"decoder limits 4K frame rate");
        same(VideoProfile.choose(source,1920,1080,60,p->true,p->true),fhd60,"display limit");
        same(VideoProfile.choose(source,3840,2160,60,p->true,p->p.pixelRate()<=fhd60.pixelRate()),fhd60,"measured pixel-rate budget");
        same(VideoProfile.choose(source,1920,1080,30,p->true,p->true),fhd30,"active refresh-rate limit");
        same(VideoProfile.choose(Arrays.asList(uhd60,hd),3840,2160,60,p->p!=uhd60,p->true),hd,"no invented 4K30 source offer");
        same(VideoProfile.choose(Collections.emptyList(),3840,2160,60,p->true,p->true),null,"no source cannot advertise readiness");
        same(VideoProfile.choose(source,3840,2160,60,p->false,p->true),null,"no decoder");
        same(VideoProfile.choose(source,3840,2160,60,p->true,p->false),null,"no measured budget");
        same(VideoProfile.choose(source,0,0,0,p->true,p->true),null,"unknown display");
        same(VideoProfile.choose(source,3840,2160,59.94f,p->true,p->true),uhd60,"fractional TV refresh");
        boolean bounded=false;try{new VideoProfile(7680,4320,60);}catch(IllegalArgumentException ex){bounded=true;}
        if(!bounded)throw new AssertionError("unvalidated 8K outside preview bound");
        System.out.println("PASS: 12 source/display/decoder/budget selection checks; no invented source modes");
    }
}
