#!/usr/bin/env python3
"""Check only device-reported profiles, not audio/AVC runtime readiness."""
import argparse
import re
import subprocess
import time
import smoke as ui
import liquidcast_smoke as base
import liquidcast_combined_smoke as combined

def permit_transient_focus_read_retry():
    # Only retry read-only dumpsys commands when the disposable Android window
    # service returns a transient nonzero exit; never repeat D-pad actions.
    raw=ui.adb
    def read_retry(*args,input=None):
        if tuple(args) not in (("shell","dumpsys","window"),("shell","dumpsys","input")):
            return raw(*args,input=input)
        for attempt in range(5):
            try:return raw(*args,input=input)
            except subprocess.CalledProcessError as e:
                if attempt==4:
                    print("Focus query failed:",e.output.decode(errors="replace") if e.output else "no output",flush=True)
                    raise
                time.sleep(1)
    ui.adb=read_retry

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--apk",required=True)
    parser.add_argument("--probe",required=True)
    a=parser.parse_args()
    assert ui.shell("getprop","ro.kernel.qemu")=="1"
    permit_transient_focus_read_retry()
    ui.adb("install","-r",a.probe);ui.PROBE_AVAILABLE=True
    base.start(a.apk,True);combined.panel()
    ui.seek_focus("Run offline video/audio test",code=19,count=8);ui.key(23)
    root=ui.wait_for(lambda x:"Reported AVC ceiling:" in ui.all_text(x) and "Start test" in ui.focus_label(x),
                     "Real capability probe did not render")
    label=ui.all_text(root)
    m=re.search(r"Active display: (\d+) × (\d+) · Reported AVC ceiling: (.*?) · Hardware: (.*?)\. This is a capability estimate",label)
    assert m,label
    w,h=int(m[1]),int(m[2])
    for result in (m[3],m[4]):
        if result=="not reported":continue
        p=re.fullmatch(r"(\d+) × (\d+) / (\d+) fps",result)
        assert p and 0<int(p[1])<=min(3840,w) and 0<int(p[2])<=min(2160,h) and 0<int(p[3])<=60,result
    assert "offline test remains 720p" in label and "Actual reception is not verified" in label,label
    print("Device-reported capability, not actual playback:",m.group(0),flush=True)
    ui.key(4);ui.wait_for(lambda x:"Built-in casting center" in ui.all_text(x),"Back did not restore center")
    base.no_legacy_side_effect()
    print("PASS actual Android TV SDK capability probe; no casting session started",flush=True)

if __name__=="__main__":main()
