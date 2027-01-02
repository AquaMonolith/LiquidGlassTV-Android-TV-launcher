#!/usr/bin/env python3
"""Real remote entry, no screenshot of protected QR, no default HOME assignment."""
import argparse
import liquidcast_smoke as base
import smoke as ui

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--default-apk",required=True);p.add_argument("--preview-apk",required=True);p.add_argument("--probe-apk",required=True)
    a=p.parse_args()
    if ui.shell("getprop","ro.kernel.qemu")!="1" or ui.shell("getprop","ro.build.version.sdk")!="34": raise ui.EnvironmentError("Requires disposable Android TV 14 emulator")
    ui.adb("install","-r",a.probe_apk);ui.PROBE_AVAILABLE=True
    base.start(a.default_apk,False);base.general()
    legacy=ui.seek_focus("Receiver name",count=12)
    assert "LiquidCast" not in ui.all_text(legacy),"Flag-off preview exposed"
    print("PASS flag-off default legacy path",flush=True)
    ui.adb("uninstall",ui.PKG)
    base.start(a.preview_apk,True)
    ui.open_panel();ui.key(20);ui.seek_focus("ccSound",count=3)
    ui.key(22);ui.seek_focus("ccSleep",count=3);ui.key(20);ui.seek_focus("ccAirPlay",code=22,count=5)
    assert ui.focused(ui.dump()).get("content-desc")=="LiquidCast"
    ui.key(23);base.expect_center()
    # The center starts with Close focused. Move upward to the test-only PC action.
    ui.key(19);ui.seek_focus("Open PC test",code=19,count=6)
    ui.key(23);ui.wait_input_focus()
    root=ui.wait_for(lambda x:"LiquidCast · PC receiver" in ui.all_text(x) and "Start receiving" in ui.all_text(x),"Embedded PC activity not opened")
    assert "PcCastActivity" in ui.focus_evidence()[0],"Wrong window"
    assert "Waiting 120 seconds" not in ui.all_text(root),"Unexpected auto-start"
    assert "Start receiving" in ui.focus_label(root),"Initial remote focus"
    ui.key(23)
    ui.wait_for(lambda x:"Waiting 120 seconds" in ui.all_text(x),"Explicit PC QR session did not start")
    ui.key(22);ui.seek_focus("Stop",code=22,count=3);ui.key(23)
    ui.wait_for(lambda x:"Receiver stopped" in ui.all_text(x),"Stop did not cancel session")
    assert not ui.shell("run-as",ui.PKG,"find","cache/liquidcast-pc","-type","f"),"Temporary media remains"
    # No captures while FLAG_SECURE session screen active.
    ui.key(4);ui.wait_for(ui.home_visible,"Back did not return to launcher")
    print("PASS remote control center -> PC test -> explicit QR -> Stop -> Back",flush=True)
    base.general();ui.seek_focus("LiquidCast",count=12);ui.key(23);base.expect_center()
    ui.key(19);ui.seek_focus("Open PC test",code=19,count=6);ui.key(23)
    ui.wait_for(lambda x:"LiquidCast · PC receiver" in ui.all_text(x),"Settings entry did not open same native activity")
    ui.key(4)
    root=ui.wait_for(lambda x:"LiquidCast · PC receiver" not in ui.all_text(x),"Back did not close PC activity")
    for _ in range(3):
        if ui.home_visible(ui.dump()): break
        ui.key(4)
    ui.wait_for(ui.home_visible,"Back did not return from settings")
    base.no_legacy_side_effect()
    print("PASS settings -> same embedded PC activity; no external receiver/download",flush=True)
if __name__=="__main__":main()
