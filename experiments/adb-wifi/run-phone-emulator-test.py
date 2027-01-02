#!/usr/bin/env python3
"""Actual AOSP pairing on an official disposable Android 14 PHONE emulator.

Not evidence of Android TV or physical AFMU0 compatibility. All system
changes are confined to the separate disposable image's Settings UI and
restored/cleaned up. No secret, raw hierarchy, logcat or inventory is published.
"""
import argparse
import importlib.util
import os
from pathlib import Path
import re
import sys
import time

spec=importlib.util.spec_from_file_location("tv_runner",Path(__file__).with_name("run-system-emulator-test.py"))
r=importlib.util.module_from_spec(spec);spec.loader.exec_module(r)
PHONE_SETTINGS={"com.android.settings"}
CONSENT=PHONE_SETTINGS|{"com.android.systemui"}
SWITCH="Use wireless debugging"

def require_phone():
    if not r.SERIAL or not r.SERIAL.startswith("emulator-") or r.shell("getprop","ro.kernel.qemu")!="1" or r.shell("getprop","ro.hardware") not in {"ranchu","goldfish"} or r.shell("getprop","ro.build.version.sdk")!="34":
        raise RuntimeError("Separate disposable API34 phone emulator required")
    features=r.shell("pm","list","features")
    if "android.hardware.type.television" in features or "android.hardware.telephony" not in features:
        raise RuntimeError("Refusing non-phone or Android TV image")

def select_phone():
    rows=[line.split() for line in r.adb("devices").decode().splitlines()[1:] if line.strip()]
    candidates=[x[0] for x in rows if len(x)>=2 and x[1]=="device" and x[0].startswith("emulator-")]
    selected=os.environ.get("ANDROID_SERIAL")
    if selected:
        if selected not in candidates:raise RuntimeError("ANDROID_SERIAL must name connected emulator")
    elif len(candidates)==1:selected=candidates[0]
    else:raise RuntimeError("Select one disposable emulator")
    r.SERIAL=selected
    require_phone()

def is_phone_settings(root):
    return any(n.get("package") in PHONE_SETTINGS for n in r.nodes(root))

def swipe_up():
    size=r.shell("wm","size")
    matches=re.findall(r"(\d+)x(\d+)",size)
    if not matches:raise RuntimeError("No phone display size available")
    w,h=map(int,matches[-1])
    if not 480<=w<=2000 or not 800<=h<=4000:raise RuntimeError("Unexpected phone display geometry")
    r.shell("input","swipe",str(w//2),str(h*4//5),str(w//2),str(h//3),"300")

def find_phone_label(labels,limit=25):
    for _ in range(limit):
        root=r.snapshot()
        if not is_phone_settings(root):raise RuntimeError("Phone Settings not active")
        for label in labels:
            if any((n.get("text","") or n.get("content-desc",""))==label and n.get("package") in PHONE_SETTINGS for n in r.nodes(root)):
                return root,label
        swipe_up();time.sleep(.3)
    raise RuntimeError("Required phone Settings row not visible")

def ensure_wifi():
    require_phone()
    if r.wifi_connected():
        print("Disposable phone has actual Wi-Fi association");return
    r.shell("am","start","-W","-a","android.settings.WIFI_SETTINGS")
    root=r.wait_for(is_phone_settings,"Phone Wi-Fi Settings unavailable")
    if "AndroidWifi" not in r.strings(root) and "Use Wi-Fi" in r.strings(root):
        # Never toggle an already checked switch; only when status confirms OFF.
        if "Wifi is disabled" in r.shell("cmd","wifi","status"):
            r.tap(root,"Use Wi-Fi",PHONE_SETTINGS)
    root=r.wait_for(lambda q:is_phone_settings(q) and "AndroidWifi" in r.strings(q),
                    "Official virtual AndroidWifi absent from phone Settings",timeout=20)
    r.tap(root,"AndroidWifi",PHONE_SETTINGS)
    until=time.monotonic()+30
    # Open network may expose a genuine Connect button. Only accept it in the
    # visible AndroidWifi-specific Settings screen and at most once.
    clicked=False
    while time.monotonic()<until:
        if r.wifi_connected():
            print("Disposable phone associated with virtual Wi-Fi via Settings");return
        root=r.snapshot()
        if not clicked and is_phone_settings(root) and "AndroidWifi" in r.strings(root) and "Connect" in r.strings(root):
            r.tap(root,"Connect",PHONE_SETTINGS);clicked=True
        time.sleep(.6)
    raise RuntimeError("Phone emulator cannot associate with official AndroidWifi; no platform pairing attempted")

def enter_settings_action(action):
    # Public Android Settings intent only. Return the observed display state;
    # never print raw activity or hierarchy contents.
    response=r.shell("am","start","-W","-a",action)
    if "Error:" in response or "Exception" in response:
        return False
    try:
        r.wait_for(is_phone_settings,"Official phone Settings activity not visible",timeout=12)
        return True
    except RuntimeError:return False


def unlock_phone_developer_ui():
    require_phone()
    if r.shell("settings","get","global","development_settings_enabled")=="1":return
    # Genuine public About Phone route; if the specific action is absent,
    # use the ordinary Settings list and its exact About phone row.
    if not enter_settings_action("android.settings.DEVICE_INFO_SETTINGS"):
        if not enter_settings_action("android.settings.SETTINGS"):
            raise RuntimeError("Official About Phone/Settings UI unavailable")
        root,label=find_phone_label(("About phone",),limit=15)
        r.tap(root,label,PHONE_SETTINGS)
        r.wait_for(is_phone_settings,"About phone row did not open")
    root,label=find_phone_label(("Build number",),limit=16)
    # Drive seven ordinary taps on the exact visible Build number row. No
    # credential, lock bypass, developer-menu flag write or hidden API.
    for count in range(1,8):
        if not is_phone_settings(root) or label not in r.strings(root):
            raise RuntimeError("About Phone Build number vanished or credential gate appeared")
        r.tap(root,label,PHONE_SETTINGS)
        time.sleep(.35)
        if r.shell("settings","get","global","development_settings_enabled")=="1":
            print("Developer options enabled via actual About Phone Build number taps:",count)
            return
        if count<7:root=r.snapshot()
    raise RuntimeError("About Phone Build number seven genuine taps did not enable developer options")


def launch_wireless_debugging():
    if not enter_settings_action("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"):
        # Genuine alternate navigation through Settings → System → Developer options.
        # Do not synthesize the menu or launch a hidden fragment.
        if not enter_settings_action("android.settings.SETTINGS"):
            raise RuntimeError("Phone developer options and ordinary Settings unavailable")
        root,label=find_phone_label(("System",),limit=15)
        r.tap(root,label,PHONE_SETTINGS)
        r.wait_for(is_phone_settings,"Phone System section unavailable")
        root,label=find_phone_label(("Developer options",),limit=12)
        r.tap(root,label,PHONE_SETTINGS)
        r.wait_for(is_phone_settings,"Phone developer options unavailable through System")
    root,label=find_phone_label(("Wireless debugging",))
    # In AOSP Settings the PrimarySwitchPreference title opens its details;
    # the separate right-side switch is not clicked here.
    r.tap(root,label,PHONE_SETTINGS)
    return r.wait_for(lambda q:is_phone_settings(q) and SWITCH in r.strings(q),
                      "Phone Wireless debugging detail page unavailable")

def extract_phone_pair(root):
    # The AOSP AdbWirelessDialogController uses these exact resource ids.
    # Isolate the modal's pairing IP from the parent's data-port summary.
    values={}
    for n in r.nodes(root):
        if n.get("package") not in PHONE_SETTINGS:continue
        resource=n.get("resource-id","")
        if resource in {"com.android.settings:id/pairing_code","com.android.settings:id/ip_addr"}:
            values.setdefault(resource,set()).add(n.get("text",""))
    codes=values.get("com.android.settings:id/pairing_code",set())
    ips=values.get("com.android.settings:id/ip_addr",set())
    if len(codes)!=1 or len(ips)!=1:raise RuntimeError("Actual phone pairing modal fields not available")
    code=next(iter(codes));ip=next(iter(ips))
    if not re.fullmatch(r"\d{6}",code):raise RuntimeError("Actual six-digit phone pairing code absent")
    match=re.fullmatch(r"(?:\d{1,3}\.){3}\d{1,3}:(\d{4,5})",ip)
    if not match or not 1024<=int(match.group(1))<=65535 or int(match.group(1))==5555:
        raise RuntimeError("Actual phone pairing port invalid")
    return code,int(match.group(1))

def actual():
    require_phone()
    if r.shell("settings","get","global","adb_wifi_enabled")=="1":
        raise RuntimeError("Use a fresh phone image with wireless debugging initially off")
    original=r.shell("settings","get","global","development_settings_enabled")
    try:
        ensure_wifi()
        if original!="1":unlock_phone_developer_ui()
        root=launch_wireless_debugging()
        if not r.enabled(root):
            r.tap(root,SWITCH,PHONE_SETTINGS)
        # Authorize one network on the actual system prompt, never its
        # Always allow checkbox. Package and text must both match the UI.
        accepted=False
        until=time.monotonic()+30
        root=None
        while time.monotonic()<until:
            root=r.snapshot()
            if is_phone_settings(root) and r.enabled(root) and r.has_port(root):break
            words=r.strings(root)
            if not accepted and "Allow" in words and any("wireless debugging" in x.lower() for x in words):
                if any(n.get("package") in CONSENT and n.get("text")=="Allow" for n in r.nodes(root)):
                    r.tap(root,"Allow",CONSENT);accepted=True
            time.sleep(.5)
        else:
            print("Phone radio diagnostic: Wi-Fi associated="+str(r.wifi_connected())+"; system flag enabled="+str(r.shell("settings","get","global","adb_wifi_enabled")=="1"))
            raise RuntimeError("Actual phone Settings debugging radio/data port unavailable")
        connect_port=r.extract_port(root)
        r.tap(root,"Pair device with pairing code",PHONE_SETTINGS)
        pair=None
        until=time.monotonic()+20
        while time.monotonic()<until:
            root=r.snapshot()
            try:pair=extract_phone_pair(root);break
            except RuntimeError: time.sleep(.4)
        if pair is None:raise RuntimeError("Phone Settings pairing modal never supplied a code/port")
        code,pair_port=pair
        if pair_port==connect_port:raise RuntimeError("Phone pairing and data ports must differ")
        # Leave public Settings dialog in foreground; self-targeted Android
        # instrumentation uses only the ephemeral local AOSP pairing endpoint.
        r.run_probe("system",(code,pair_port,connect_port))
        code=None;pair=None
        print("PASS: independent official Android API34 PHONE adbd; not an Android TV proof")
    finally:
        require_phone()
        try:
            if r.shell("settings","get","global","adb_wifi_enabled")=="1":
                try:
                    r.shell("input","keyevent","KEYCODE_BACK")
                    root=r.snapshot()
                    if is_phone_settings(root) and SWITCH in r.strings(root):r.tap(root,SWITCH,PHONE_SETTINGS);time.sleep(1)
                except RuntimeError:pass
            if r.shell("settings","get","global","adb_wifi_enabled")=="1":
                r.shell("settings","put","global","adb_wifi_enabled","0")
            if r.shell("settings","get","global","adb_wifi_enabled")=="1":raise RuntimeError("Phone Wi-Fi debugging cleanup failed")
        finally:
            try:
                if original=="null":r.shell("settings","delete","global","development_settings_enabled")
                elif original=="0":r.shell("settings","put","global","development_settings_enabled","0")
            finally:r.adb("shell","rm","-f",r.HIERARCHY)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--probe-apk",required=True)
    args=p.parse_args()
    select_phone()
    r.adb("install","-r",args.probe_apk)
    r.run_probe()
    actual()
if __name__=="__main__":
    try:main()
    except RuntimeError as err:
        print("BLOCKED:",err);sys.exit(2)
