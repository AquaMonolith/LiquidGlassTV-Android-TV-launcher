#!/usr/bin/env python3
"""Actual 30s LiquidCast offline Android TV playback, not proof of physical sound or phone reception."""
import argparse
import json
from pathlib import Path
import re
import time

def parse_fields(line):
    return {k:int(n) for k,n in re.findall(r"(\w+)=(-?\d+)",line)}

def validate(meta, final, audio_windows, video_windows, stalls, colors):
    errors=[]
    def check(ok,msg):
        if not ok: errors.append(msg)
    def exact(k,value):
        check(final.get(k)==value,f"{k}: {final.get(k)} != {value}")
    for k,value in dict(finished=1,failure=0,stallMask=7,sentBytes=meta["bytes"],
                        decoded=meta["pcm_frames"],written=meta["pcm_frames"],played=meta["pcm_frames"],
                        dropped=0,pcmLate=0,pcmOverflow=0,invalidPts=0,underrunsDuringWrites=0,
                        pendingBytes=0,encodedPending=0,eos=1,starts=1,audioCodecStarts=1,
                        videoCodecStarts=1,videoRendered=meta["video_frames"],
                        videoDropped=0,videoInvalid=0).items():exact(k,value)
    check(final.get("elapsedMs",0)>=30_000, "continuous actual run shorter than 30s")
    check(0<=final.get("startErrorMs",-1)<=80,"audio start error >80ms or missing")
    check(abs(final.get("initialAudioOffsetMs",501))<=500,"initial actual audio offset outside bound")
    check(final.get("audioTimestampSamples",0)>=90,"less than 3 audio timestamp samples/sec over 30s")
    check(final.get("videoTimestampSamples",0)>=(2*meta["video_frames"]+2)//3,
          "actual MediaCodec frame callbacks below 2/3 source frames")
    check(final.get("audioResidualMs",101)+final.get("videoClockErrorMs",101)<=100,
          "worst pre-update audio residual plus worst actual video timestamp error >100ms")
    # Require each planned source interruption to be observed, with real waiting
    # rather than claiming stress solely because a branch of the pacer executed.
    for target,duration in ((5000,180),(13000,220),(22000,250)):
        sample=next((x for x in stalls if x.get("targetMs")==target),{})
        check(sample.get("durationMs")==duration and sample.get("actualWaitMs",0)>=duration-50,
              f"source stall at {target}ms not evidenced (actual wait {sample.get('actualWaitMs')})")
    # Timestamp coverage throughout, not a good initial sample and blind remaining stream.
    for name,windows,key in (("audio",audio_windows,"audioTimestampSamples"),
                              ("video",video_windows,"timestampSamples")):
        check(len(windows)>=12, f"{name} periodic telemetry missing (need >=12 windows)")
        check(bool(windows) and windows[-1].get("elapsedMs",0)>=28000, f"{name} missing late-stream evidence")
        for a,b in zip(windows,windows[1:]):
            if a.get("elapsedMs",0)>=4000 and b.get("elapsedMs",0)<=28000:
                check(b.get("elapsedMs",0)-a.get("elapsedMs",0)<=4000,
                      f"{name} telemetry gap >4s")
                check(b.get(key,-1)>a.get(key,-1),f"{name} no actual timestamp progress in a 2s window")
    check(len(colors)>=2 and max(colors[1:])>=max(40,colors[0]+30),"no visible synthetic playback pixels")
    return errors

def selftest():
    meta={"bytes":3754924,"pcm_frames":1441792,"video_frames":900}
    final=dict(finished=1,failure=0,stallMask=7,sentBytes=meta["bytes"],
        decoded=meta["pcm_frames"],written=meta["pcm_frames"],played=meta["pcm_frames"],
        dropped=0,pcmLate=0,pcmOverflow=0,invalidPts=0,underrunsDuringWrites=0,
        pendingBytes=0,encodedPending=0,eos=1,starts=1,audioCodecStarts=1,videoCodecStarts=1,
        videoRendered=900,videoDropped=0,videoInvalid=0,elapsedMs=32000,startErrorMs=22,
        initialAudioOffsetMs=30,audioTimestampSamples=150,videoTimestampSamples=700,
        audioResidualMs=45,videoClockErrorMs=40)
    audio=[dict(elapsedMs=i*2000,audioTimestampSamples=i*10) for i in range(1,16)]
    video=[dict(elapsedMs=i*2000,timestampSamples=i*40) for i in range(1,16)]
    stalls=[dict(targetMs=t,durationMs=d,actualWaitMs=d-10) for t,d in [(5000,180),(13000,220),(22000,250)]]
    assert validate(meta,final,audio,video,stalls,[0,1000])==[]
    for k,val in [("played",1441791),("underrunsDuringWrites",1),("audioResidualMs",61),
                  ("videoTimestampSamples",599),("failure",1),("videoDropped",1),("stallMask",3)]:
        assert validate(meta,{**final,k:val},audio,video,stalls,[0,1000]),k
    assert validate(meta,final,audio[:1],video,stalls,[0,1000])
    assert validate(meta,final,audio,video,[{**stalls[0],"actualWaitMs":0},*stalls[1:]],[0,1000])
    assert validate(meta,final,audio,video,stalls,[0,2])
    print("PASS strict stress gate positive + 10 negative cases (synthetic counters only)")

def logs(ui):
    return ui.adb("logcat","-d","-s","LiquidCastStress:I","LiquidCastAudio:I","*:S").decode(errors="replace")

def run(a):
    import smoke as ui
    import liquidcast_smoke as base
    import liquidcast_combined_smoke as combined
    meta=json.loads(a.manifest.read_text())
    assert ui.shell("getprop","ro.kernel.qemu")=="1" and ui.shell("getprop","ro.build.version.sdk")=="34"
    combined.stabilize_emulator_reads()
    ui.adb("install","-r",a.probe);ui.PROBE_AVAILABLE=True
    base.start(a.apk,True);combined.panel()
    ui.seek_focus("Run offline video/audio test",code=19,count=8);ui.key(23)
    ui.wait_for(lambda x:"offline Miracast test" in ui.all_text(x) and "Start test" in ui.focus_label(x),
                "Stress diagnostic did not open")
    a.report.mkdir(parents=True,exist_ok=True)
    colors=[base.capture_color(a.report/"stress-before.png")]
    ui.adb("logcat","-c")
    ui.key(23)
    start=time.monotonic(); terminal=None; captured=set()
    try:
        # Logs are only synthetic counters. Avoid continuous screen/XML polling during playback.
        while time.monotonic()-start<90:
            current=logs(ui)
            finals=[l for l in current.splitlines() if "LiquidCastStress: FINAL " in l]
            if finals:
                terminal=finals[-1];break
            elapsed=time.monotonic()-start
            for second in (3,15,27):
                if elapsed>=second and second not in captured:
                    colors.append(base.capture_color(a.report/f"stress-{second:02d}s.png"))
                    captured.add(second)
            time.sleep(2)
    finally:
        all_logs=logs(ui)
        print(all_logs,flush=True)
        a.report.joinpath("stress-runtime.txt").write_text(all_logs)
    if terminal is None: raise AssertionError("Long test did not reach a terminal diagnostic state")
    root=ui.wait_for(lambda x:any(t in ui.all_text(x) for t in
        ("Offline test: video","Offline test did not complete","Offline test stopped.")),
        "Long test terminal status missing",timeout=30)
    status=ui.all_text(root)
    final=parse_fields(terminal)
    aw=[parse_fields(x) for x in all_logs.splitlines() if "LiquidCastStress: AUDIO " in x]
    vw=[parse_fields(x) for x in all_logs.splitlines() if "LiquidCastStress: VIDEO " in x]
    stalls=[parse_fields(x) for x in all_logs.splitlines() if "LiquidCastStress: STALL " in x]
    errors=validate(meta,final,aw,vw,stalls,colors)
    print("STRESS_UI_RESULT",status,flush=True)
    print("STRESS_METRICS",json.dumps(final,sort_keys=True),"colors",colors,flush=True)
    # Back and reopening must still release native resources, even on an earlier failure.
    ui.key(4)
    ui.wait_for(lambda x:"Built-in casting center" in ui.all_text(x) and "offline Miracast test" not in ui.all_text(x),
                "Back did not return after stress result")
    ui.seek_focus("Run offline video/audio test",code=19,count=8);ui.key(23)
    ui.wait_for(lambda x:"Start test" in ui.focus_label(x),"Stress decoder guard did not release")
    ui.key(4)
    ui.wait_for(lambda x:"Built-in casting center" in ui.all_text(x),"Reopen Back failed")
    base.no_legacy_side_effect()
    print("PASS: stress-session cleanup and reopen",flush=True)
    if errors:
        print("STRICT_STRESS_FAILURES",json.dumps(errors,ensure_ascii=False),flush=True)
        raise AssertionError("; ".join(errors))
    print("PASS: 30s Android TV offline A/V under source jitter; counters and timestamps, no physical sound claim")

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--selftest",action="store_true")
    p.add_argument("--apk");p.add_argument("--probe")
    p.add_argument("--manifest",type=Path);p.add_argument("--report",type=Path)
    a=p.parse_args()
    if a.selftest:selftest()
    else:
        assert all((a.apk,a.probe,a.manifest,a.report))
        run(a)
if __name__=="__main__":main()
