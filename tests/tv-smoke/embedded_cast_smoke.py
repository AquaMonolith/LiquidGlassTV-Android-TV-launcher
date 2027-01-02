#!/usr/bin/env python3
"""Real D-pad on a disposable Android TV using the ephemeral-signed RELEASE APK."""
import sys
import time
import subprocess as sp
from pathlib import Path
import smoke as s

def focus(id):
    return s.wait_for(lambda root: id in s.focus_label(root), f"Focus did not reach {id}", timeout=15)

def startup():
    s.shell("am", "start", "-W", "-n", s.PKG + "/.MainActivity")
    s.wait_input_focus()
    s.check_rendered()
    # Optional notification access is unrelated to LiquidCast. Dismiss, never grant.
    end=time.monotonic()+35
    while time.monotonic()<end:
        root=s.dump()
        label=s.all_text(root)
        assert not ("Download and install the screen receiver" in label or
                    "Скачать и установить приёмник экрана" in label), "unexpected foreign APK prompt"
        if ("Dynamic Island" in label and
                any(n.get("resource-id")=="android:id/button1" for n in root.iter("node"))):
            s.key(4)
        elif s.has_id(root,"settingsButton"):
            # Allow the first-launch prompt to arrive, if scheduled.
            time.sleep(2.5)
            root=s.dump()
            if "Dynamic Island" in s.all_text(root) and any(n.get("resource-id")=="android:id/button1" for n in root.iter("node")):
                s.key(4)
            return s.wait_for(s.home_visible,"launcher home")
        time.sleep(.5)
    raise AssertionError("home never loaded")

def open_cast():
    s.open_panel()
    time.sleep(.35)
    for code, expected in [(22,"ccWifi"),(20,"ccBluetooth"),(20,"ccSleep"),(20,"ccUpdates"),(22,"ccAirPlay")]:
        s.key(code);focus(expected)
    root=s.dump()
    assert "LiquidCast" in s.focus_label(root),"Cast tile mislabeled"
    s.key(23)
    root=s.wait_for(lambda root:s.has_id(root,"liquidcast_phone_start_button"),"built-in LiquidCast screen",timeout=30)
    assert "PhoneCastActivity" in s.focus_evidence()[0],"not in-package receiver"
    focus("liquidcast_phone_start_button")
    return root

def run(apk,probe):
    if s.shell("getprop","ro.kernel.qemu")!="1":
        raise RuntimeError("Only disposable emulator allowed")
    s.adb("install","-r",apk)
    s.adb("install","-r",probe)
    s.PROBE_AVAILABLE=True
    # Fresh active accessibility root may be temporarily null during popup reveal.
    # Alternate ordinary and non-idle snapshots with bounded retries; never reuse stale XML.
    s.PREFER_PROBE=False
    original_dump=s.dump
    def resilient_dump():
        for attempt in range(8):
            try:return original_dump()
            except s.EnvironmentError:
                s.PREFER_PROBE=not s.PREFER_PROBE
                time.sleep(1)
        raise s.EnvironmentError("No fresh UI hierarchy after bounded normal/probe retries")
    s.dump=resilient_dump
    # Exported=false must prevent even the adb shell from launching the QR Activity directly.
    try:
        direct=s.shell("am","start","-W","-n",s.PKG+"/.liquidcast.pc.PhoneCastActivity")
    except sp.CalledProcessError as e:
        direct=e.output.decode(errors="replace")
    assert "Permission Denial" in direct or "not exported" in direct, "external activity unexpectedly accessible"
    s.choose_home()
    startup()
    print("PASS fresh launcher starts without foreign APK install prompt; receiver not exported",flush=True)
    open_cast()
    print("PASS actual D-pad Control Center opens built-in LiquidCast",flush=True)
    # First action is Start. No implicit networking or pairing on the initial screen.
    s.key(23)
    root=s.wait_for(lambda r:"120" in s.all_text(r),
                   "QR pairing ready after explicit OK",timeout=20)
    # Do not log, screenshot, or extract QR content. Secure bitmap is tested with a disposable
    # fixture-origin APK in the browser integration job instead.
    s.key(4)
    s.wait_for(s.home_visible,"Back did not restore the launcher",timeout=35)
    focus("settingsButton")
    print("PASS explicit pairing then Back returns to original Control Center shortcut",flush=True)
    open_cast()
    # A return into the screen must be idle and focused at Start, not a lingering session.
    s.key(4)
    s.wait_for(s.home_visible,"Back did not restore the launcher",timeout=35)
    focus("settingsButton")
    print("LIQUIDCAST_EMBEDDED_DPAD_PASS",flush=True)

if __name__=="__main__":
    if len(sys.argv)!=3:raise SystemExit("usage: embedded_cast_smoke.py RELEASE_APK PROBE_APK")
    try: run(*sys.argv[1:])
    except Exception as e:
        # Never dump the actual QR bitmap or any session key.
        print("LIQUIDCAST_EMBEDDED_FAIL",type(e).__name__,str(e),flush=True)
        raise
