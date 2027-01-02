#!/usr/bin/env python3
"""Actual disposable Android TV D-pad for both separately validated developer adapters."""
import argparse
import re
import subprocess
import time
from pathlib import Path
import liquidcast_smoke as base
import smoke as ui

def stabilize_emulator_reads():
    # am start -W timed out during preview launch before audio was opened. Launch
    # once without waiting in ActivityManager, then retain the same input-focus,
    # screenshot and home-visible assertions in base.start.
    raw_shell=ui.shell
    def shell(*args):
        if tuple(args)==("am","start","-W","-n",ui.PKG+"/.MainActivity"):
            return raw_shell("am","start","-n",ui.PKG+"/.MainActivity")
        return raw_shell(*args)
    ui.shell=shell
    raw_adb=ui.adb
    def adb(*args,input=None):
        if tuple(args) not in (("shell","dumpsys","window"),("shell","dumpsys","input")):
            return raw_adb(*args,input=input)
        for attempt in range(5):
            try:return raw_adb(*args,input=input)
            except subprocess.CalledProcessError as e:
                if attempt==4:
                    print("Focus query failed:",e.output.decode(errors="replace") if e.output else "no output",flush=True)
                    raise
                time.sleep(1)
    ui.adb=adb

def center():
    root = ui.wait_for(lambda x: all(t in ui.all_text(x) for t in (
        "Built-in casting center", "AirPlay", "Miracast", "Photos and videos by QR",
        "File transfer from PC", "not yet integrated", "TLS test available",
        "Run offline video/audio test", "Open PC test")),
        "The combined center must show all 4 distinct statuses and both verified developer actions")
    text = ui.all_text(root)
    assert "Native reception and iPhone screen mirroring are not verified" in text, text
    assert ("Native discovery and reception are not verified" in text or
            "Wi-Fi Direct is unavailable on this device" in text), text
    assert "Physical LAN testing is still pending" in text, text
    assert "No phone connection is started" in text, text
    assert not any(n.get("text") == "Open receiver" for n in root.iter("node")), "Fake native readiness action"
    ui.wait_for(lambda x: "Close" in ui.focus_label(x), "Close did not get initial focus")
    ui.check_rendered()

def panel():
    ui.open_panel()
    ui.key(20); ui.seek_focus("ccSound", count=3)
    ui.key(22); ui.seek_focus("ccSleep", count=3)
    ui.key(20); ui.seek_focus("ccAirPlay", code=22, count=5)
    assert ui.focused(ui.dump()).get("content-desc") == "LiquidCast"
    ui.key(23); center()

def pc_test(start_session=True):
    ui.key(19)
    ui.seek_focus("Open PC test", code=19, count=6)
    ui.key(23)
    root = ui.wait_for(lambda x: "LiquidCast · PC receiver" in ui.all_text(x) and
                       "Start receiving" in ui.focus_label(x), "PC Activity or initial focus is wrong")
    assert "PcCastActivity" in ui.focus_evidence()[0], "Unexpected Activity"
    assert "Waiting 120 seconds" not in ui.all_text(root), "PC receiver auto-started"
    if start_session:
        ui.key(23)
        ui.wait_for(lambda x: "Waiting 120 seconds" in ui.all_text(x), "Explicit PC QR session did not start")
        ui.key(22); ui.seek_focus("Stop", code=22, count=3); ui.key(23)
        ui.wait_for(lambda x: "Receiver stopped" in ui.all_text(x), "Stop did not cancel PC session")
        assert not ui.shell("run-as", ui.PKG, "find", "cache/liquidcast-pc", "-type", "f"), "Temporary media remains"
    # Never capture screenshots while FLAG_SECURE or a PC QR session is active.
    ui.key(4)
    ui.wait_for(lambda x: "LiquidCast · PC receiver" not in ui.all_text(x), "PC Activity did not close")

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--default-apk",required=True); p.add_argument("--preview-apk",required=True)
    p.add_argument("--probe-apk",required=True);p.add_argument("--report",required=True)
    a=p.parse_args(); report=Path(a.report)
    assert ui.shell("getprop","ro.kernel.qemu")=="1" and ui.shell("getprop","ro.build.version.sdk")=="34", "Requires disposable TV14"
    stabilize_emulator_reads()
    ui.adb("install","-r",a.probe_apk);ui.PROBE_AVAILABLE=True
    base.start(a.default_apk,False);base.general()
    legacy=ui.seek_focus("Receiver name",count=12)
    assert "LiquidCast" not in ui.all_text(legacy),"Flag-off preview exposed"
    ui.adb("uninstall",ui.PKG)
    print("PASS: default debug remains unchanged",flush=True)

    base.start(a.preview_apk,True)
    panel()
    # Both safe screenshots are taken before any QR exists in the PC Activity.
    (report/"liquidcast-combined.png").write_bytes(ui.adb("exec-out","screencap","-p"))
    ui.key(19);ui.wait_for(lambda x:"Open PC test" in ui.focus_label(x),"Up from Close did not reach PC test")
    ui.key(19);ui.wait_for(lambda x:"Run offline video/audio test" in ui.focus_label(x),"Up from PC test did not reach decoder test")
    (report/"liquidcast-offline-focus.png").write_bytes(ui.adb("exec-out","screencap","-p"))
    ui.adb('logcat','-c') # disposable emulator, synthetic fixture only
    try:
        base.offline_diagnostic(report)
    finally:
        audio_log=ui.adb('logcat','-d','-s','LiquidCastAudio:I','*:S').decode(errors='replace')
        print(audio_log,flush=True)
    samples=re.findall(r'decoded=\d+ written=.*?videoInvalid=\d+ videoTimestampSamples=\d+ videoClockErrorMs=\d+', audio_log)
    assert samples, 'No synthetic playback-head and drop evidence'
    v={k:int(n) for k,n in re.findall(r'(\w+)=(-?\d+)',samples[0])}
    # Stricter than the original 96k submitted-frame gate. A clean stream needs
    # the entire decoded fixture, no loss, actual playback-head progress, and EOS.
    assert v['decoded']==145408 and v['written']==v['decoded'],v
    assert v['written']-1024<=v['played']<=v['written'] and v['dropped']==0 and v['underrunsDuringWrites']==0,v
    assert v['sinkStartFrames']>=v['sinkThresholdFrames']>=15360 and v['sinkThresholdFrames']<=v['sinkBufferFrames']<=24000 and v['pcmPeakBytes']<=96000,v
    assert v['encodedPending']==v['pendingBytes']==0 and v['eos']==1 and v['starts']==1,v
    assert 0<=v['startErrorMs']<=80,v
    # Playback-head accounting alone is not A/V sync evidence. Timestamp real AudioTrack and rendered AVC against the audio-master PTS anchor.
    # The conservative sum of prediction residual and actual video error must not exceed 100 ms.
    assert v['audioTimestampSamples']>=3 and v['videoTimestampSamples']>=60,v
    assert abs(v['initialAudioOffsetMs'])<=500,v
    # The audio hardware timestamp is the master. Measure prediction residual before
    # each bounded correction, plus actual video-render error against that master.
    assert v['audioResidualMs']+v['videoClockErrorMs']<=100,v
    print('PASS: all AAC fixture samples written; playback head, no underrun/drop, EOS',flush=True)
    ui.key(4);ui.wait_for(ui.home_visible,"Back from combined center did not return home")
    print("PASS: combined native-unverified statuses, both actions reachable; WFD offline playback/cleanup",flush=True)

    panel();pc_test()
    ui.wait_for(ui.home_visible,"Back from PC test did not return launcher")
    print("PASS: PC developer test explicitly starts and stops; Back returns",flush=True)

    base.general();ui.seek_focus("LiquidCast",count=12);ui.key(23);center()
    ui.key(23)
    ui.wait_for(lambda x:"LiquidCast" in ui.focus_label(x) and "Built-in casting center" not in ui.all_text(x),
                "Close did not restore settings row focus")
    ui.key(23);center();pc_test(False)
    for _ in range(3):
        if ui.home_visible(ui.dump()):break
        ui.key(4)
    ui.wait_for(ui.home_visible,"Settings Back did not restore launcher")
    base.no_legacy_side_effect()
    print("PASS: combined settings entry and Close return; no external receiver/download",flush=True)

if __name__=="__main__":main()
