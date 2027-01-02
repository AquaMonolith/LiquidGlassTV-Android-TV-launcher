#!/usr/bin/env python3
"""Stage a disposable CI-only preview build; do not commit generated media or patched Java."""
import argparse
import hashlib
import json
from pathlib import Path

def exactly_once(text, old, new):
    if text.count(old)!=1:
        raise ValueError("stress overlay marker did not occur exactly once: "+old[:100])
    return text.replace(old,new,1)

def patch_java(text):
    text=exactly_once(text,"volatile boolean running=true, shutdown, inputEnded;",
        """volatile boolean running=true, shutdown, inputEnded;
        // Test-only instrumentation in disposable CI workspace. No runtime source file is committed.
        volatile long stressSent, stressStarted;
        int stressStalls;
        long stressMaxDelayMs;""")
    text=exactly_once(text,"boolean ended=false;\n                while(active()){",
        "boolean ended=false;\n                long nextStressLog=stressStarted+2000;\n                while(active()){")
    text=exactly_once(text,"audio.pump();\n                    Thread.sleep(4);",
        """audio.pump();
                    long stressNow=SystemClock.elapsedRealtime();
                    if(stressNow>=nextStressLog){
                        android.util.Log.i("LiquidCastStress","AUDIO elapsedMs="+(stressNow-stressStarted)+" sentBytes="+stressSent+" "+audio.evidence());
                        nextStressLog=stressNow+2000;
                    }
                    Thread.sleep(4);""")
    text=exactly_once(text,"void videoLoop(){\n            try{\n                while(active()){",
        """void videoLoop(){
            try{
                long nextStressLog=stressStarted+2000;
                while(active()){""")
    text=exactly_once(text,"decoder.pump();\n                    Thread.sleep(4);",
        """decoder.pump();
                    long stressNow=SystemClock.elapsedRealtime();
                    if(stressNow>=nextStressLog){
                        android.util.Log.i("LiquidCastStress","VIDEO elapsedMs="+(stressNow-stressStarted)+" rendered="+decoder.rendered
                                +" dropped="+decoder.dropped+" timestampSamples="+decoder.actualRenderSamples.get()
                                +" maxErrorMs="+decoder.maxVideoClockErrorNs.get()/1_000_000);
                        nextStressLog=stressNow+2000;
                    }
                    Thread.sleep(4);""")
    text=exactly_once(text,"String result;\n            boolean finished=false;",
        "String result;\n            boolean finished=false;\n            stressStarted=SystemClock.elapsedRealtime();")
    text=exactly_once(text,"long start=SystemClock.elapsedRealtime(),sent=0;",
        "long start=SystemClock.elapsedRealtime(),sent=0;\n                    final long[] stallStart={5000,13000,22000}, stallLength={180,220,250};")
    text=exactly_once(text,"long due=start+sent*8/1000;",
        """long sourceMs=sent*8/1000;
                        long due=start+sourceMs;
                        // Nominal source jitter and three source delivery outages.
                        // Preserve the original source clock and catch-up pacing after each stall.
                        if(sourceMs>2000&&sourceMs%1000<24)due=Math.max(due,start+(sourceMs/1000)*1000+24);
                        for(int i=0;i<stallStart.length;i++){
                            if(sourceMs>=stallStart[i]&&sourceMs<stallStart[i]+stallLength[i]){
                                due=Math.max(due,start+stallStart[i]+stallLength[i]);
                                if((stressStalls&(1<<i))==0){
                                    stressStalls|=1<<i;
                                    android.util.Log.i("LiquidCastStress","STALL sourceMs="+sourceMs+" targetMs="+stallStart[i]+" durationMs="+stallLength[i]
                                            +" actualWaitMs="+Math.max(0,due-SystemClock.elapsedRealtime()));
                                }
                            }
                        }
                        stressMaxDelayMs=Math.max(stressMaxDelayMs,Math.max(0,due-SystemClock.elapsedRealtime()));""")
    text=exactly_once(text,"demux.feed(packet,0,count);sent+=count;",
        "demux.feed(packet,0,count);sent+=count;stressSent=sent;")
    text=exactly_once(text,"if(failure!=null)result=activity.getString",
        """android.util.Log.i("LiquidCastStress","FINAL finished="+(finished?1:0)+" failure="+(failure==null?0:1)
                    +" elapsedMs="+(SystemClock.elapsedRealtime()-stressStarted)+" sentBytes="+stressSent+" stallMask="+stressStalls
                    +" maxSourceWaitMs="+stressMaxDelayMs+" videoRendered="+decoder.rendered+" videoDropped="+decoder.dropped
                    +" videoInvalid="+decoder.invalidTargets+" videoCodecStarts="+decoder.codecStarts
                    +" videoTimestampSamples="+decoder.actualRenderSamples.get()+" videoClockErrorMs="+decoder.maxVideoClockErrorNs.get()/1_000_000
                    +" audioCodecStarts="+(audio==null?0:audio.codecStarts)+" "+(audioEvidence==null?"audioEvidenceUnavailable=1":audioEvidence));
            if(failure!=null)android.util.Log.i("LiquidCastStress","FAIL_REASON "+failure.getClass().getSimpleName()+": "+failure.getMessage());
            if(failure!=null)result=activity.getString""")
    return text

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--fixture",required=True,type=Path)
    p.add_argument("--manifest",required=True,type=Path)
    a=p.parse_args()
    meta=json.loads(a.manifest.read_text())
    ts=a.fixture.read_bytes()
    assert hashlib.sha256(ts).hexdigest()==meta["sha256"]
    root=Path("app/src/liquidcastPreview")
    raw=root/"res/raw/liquidcast_wfd_selftest.ts"
    src=root/"java/com/liquidglasstv/launcher/liquidcast/miracast/OfflineMiracastDiagnostic.java"
    original=src.read_text()
    modified=patch_java(original)
    raw.write_bytes(ts);src.write_text(modified)
    print("STRESS_WORKSPACE_ONLY",meta["sha256"],"source markers verified, fixture and telemetry staged; no production commit")
if __name__=="__main__":main()
