#!/usr/bin/env python3
"""Disposable API34 TV emulator only. Real Android Settings UI and read-only Wi-Fi ADB probe."""
import argparse
import os
import re
import subprocess as sp
import time
import xml.etree.ElementTree as ET

PKG = "com.liquidglasstv.experimental.wifiadbprobe"
PROBE = PKG + "/com.liquidglasstv.experimental.AndroidRuntimeProbe"
HIERARCHY = "/sdcard/lgtv-wifi-pair-probe.xml"
SETTINGS = {"com.android.tv.settings", "com.google.android.tv.settings", "com.android.settings"}
SERIAL = None


def adb(*args, timeout=30):
    # Never print command args or raw failures: an ephemeral pairing code can be present.
    command = ["adb"]
    if SERIAL:
        command += ["-s", SERIAL]
    try:
        return sp.check_output(command + list(args), stderr=sp.PIPE, timeout=timeout)
    except sp.SubprocessError:
        raise RuntimeError("ADB test command failed") from None


def shell(*args):
    return adb("shell", *args).decode(errors="replace").strip()


def select_emulator():
    global SERIAL
    rows = [line.split() for line in adb("devices").decode().splitlines()[1:] if line.strip()]
    candidates = [r[0] for r in rows if len(r) >= 2 and r[1] == "device" and r[0].startswith("emulator-")]
    selected = os.environ.get("ANDROID_SERIAL")
    if selected:
        if selected not in candidates:
            raise RuntimeError("ANDROID_SERIAL must name a connected emulator")
    elif len(candidates) == 1: selected = candidates[0]
    else: raise RuntimeError("Select exactly one disposable emulator")
    SERIAL = selected
    require_disposable_emulator()


def require_disposable_emulator():
    if not SERIAL or not SERIAL.startswith("emulator-") or shell("getprop","ro.kernel.qemu")!="1" or shell("getprop","ro.hardware") not in {"ranchu","goldfish"} \
            or shell("getprop","ro.build.version.sdk")!="34":
        raise RuntimeError("Refusing non-disposable or non-API34 device")
    if "android.hardware.type.television" not in shell("pm","list","features"):
        raise RuntimeError("Official Android TV emulator required")


def snapshot():
    # A fresh UI hierarchy, never print its contents (contains temporary pairing code).
    for _ in range(5):
        try:
            adb("shell","rm","-f",HIERARCHY)
            reply=adb("shell","uiautomator","dump",HIERARCHY,timeout=20).decode(errors="replace")
            if "dumped to" not in reply.lower() or "error" in reply.lower():
                time.sleep(.5);continue
            xml=adb("exec-out","cat",HIERARCHY)
            root=ET.fromstring(xml)
            if root.find("node") is not None:return root
        except (RuntimeError,ET.ParseError):
            time.sleep(.7)
    raise RuntimeError("Unable to capture fresh Settings UI on emulator")


def nodes(root):
    return list(root.iter("node"))


def strings(root):
    return [n.get("text","") or n.get("content-desc","") for n in nodes(root)]


def in_settings(root):
    return any(n.get("package") in SETTINGS for n in nodes(root))


def wait_for(predicate, message, timeout=30):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        root=snapshot()
        if predicate(root):return root
        time.sleep(.5)
    raise RuntimeError(message)


def tap(root,label,allowed=SETTINGS):
    for n in nodes(root):
        if (n.get("text","") or n.get("content-desc",""))!=label or n.get("package") not in allowed:
            continue
        coords=[int(x) for x in re.findall(r"\d+",n.get("bounds",""))]
        if len(coords)==4 and coords[0]<coords[2] and coords[1]<coords[3]:
            shell("input","tap",str((coords[0]+coords[2])//2),str((coords[1]+coords[3])//2))
            return
    raise RuntimeError("Expected visible Settings control absent")


def focused_label(root,label,allowed=SETTINGS):
    # On Android TV the focusable item is often the ancestor of its text node.
    parents={child:parent for parent in nodes(root) for child in parent if child.tag=="node"}
    for n in nodes(root):
        if (n.get("text","") or n.get("content-desc",""))!=label or n.get("package") not in allowed:
            continue
        row=n
        while row is not None and row.get("package") in allowed:
            if row.get("focused")=="true":return True
            if row.get("focusable")=="true":
                return any(x.get("focused")=="true" for x in row.iter("node"))
            row=parents.get(row)
    return False


def activate_label(root,label,allowed=SETTINGS,limit=16):
    # Real D-pad activation: tapping TV Preference labels may not click their
    # focusable parent. Never press OK on a different row or click twice.
    if not any(n.get("package") in allowed and
               (n.get("text","") or n.get("content-desc",""))==label for n in nodes(root)):
        raise RuntimeError("Expected visible Settings control absent")
    if focused_label(root,label,allowed):
        shell("input","keyevent","KEYCODE_DPAD_CENTER");return
    for direction in ("KEYCODE_DPAD_DOWN","KEYCODE_DPAD_UP"):
        for _ in range(limit):
            shell("input","keyevent",direction);time.sleep(.2)
            root=snapshot()
            if not any(n.get("package") in allowed for n in nodes(root)):
                raise RuntimeError("Unexpected UI during D-pad selection")
            if focused_label(root,label,allowed):
                shell("input","keyevent","KEYCODE_DPAD_CENTER");return
    raise RuntimeError("Expected Settings control not focusable via D-pad")


def wifi_connected():
    # Read-only classification from the disposable OS; never log SSID/BSSID/MAC.
    status=shell("cmd","wifi","status")
    return bool(re.search(r"(?im)^Wifi is connected to\b",status))


def ensure_disposable_wifi():
    require_disposable_emulator()
    if wifi_connected():
        print("Disposable emulator has an associated Wi-Fi network")
        return
    # AOSP AdbDebuggingManager rejects Ethernet-only network, even when
    # TV Settings displays the enabling radio. Try the documented virtual
    # AndroidWifi network through real Settings first; do not scan a LAN,
    # supply a password, spoof BSSID, or force adb_wifi_enabled.
    shell("am","start","-W","-a","android.settings.WIFI_SETTINGS")
    root=wait_for(in_settings,"Wi-Fi Settings unavailable on disposable TV emulator")
    label=next((x for x in ("Wi-Fi","Wireless network") if x in strings(root)),None)
    if label and "AndroidWifi" not in strings(root):
        try:activate_label(root,label)
        except RuntimeError:pass
    try:
        root=wait_for(lambda r: in_settings(r) and "AndroidWifi" in strings(r),
                      "Official emulator Wi-Fi network AndroidWifi unavailable",timeout=15)
        activate_label(root,"AndroidWifi")
    except RuntimeError:
        if wifi_connected():
            print("Disposable emulator Wi-Fi associated during Settings setup");return
        raise RuntimeError("AOSP gate requires actual Wi-Fi association; virtual AndroidWifi is unavailable")
    until=time.monotonic()+20
    while time.monotonic()<until:
        if wifi_connected():
            print("Disposable emulator associated with its virtual Wi-Fi via Settings")
            return
        time.sleep(1)
    raise RuntimeError("AOSP gate requires actual Wi-Fi association; virtual AndroidWifi did not connect")


def find_and_open(labels,limit=45):
    # Bounded physical D-pad scrolling; never enter a different control.
    for _ in range(limit):
        root=snapshot()
        if not in_settings(root):raise RuntimeError("Settings is not active")
        for label in labels:
            if label in strings(root):
                activate_label(root,label);return
        shell("input","keyevent","KEYCODE_DPAD_DOWN")
        time.sleep(.25)
    raise RuntimeError("Required Wireless debugging control not reachable on this image")


def enabled(root):
    return any("Pair device with pairing code"==x for x in strings(root))


def extract_port(root):
    values=set()
    for x in strings(root):
        for m in re.finditer(r"(?<![\d.])(?:\d{1,3}\.){3}\d{1,3}:(\d{4,5})(?!\d)",x):
            p=int(m.group(1))
            if 1024<=p<=65535 and p!=5555:values.add(p)
    if len(values)!=1:raise RuntimeError("No unambiguous system-displayed Wi-Fi port")
    return values.pop()


def has_port(root):
    try:extract_port(root);return True
    except RuntimeError:return False


def extract_pair(root):
    code_nodes=[n.get("text","") for n in nodes(root)
                if n.get("resource-id","").endswith("/pairing_code") and re.fullmatch(r"\d{6}",n.get("text",""))]
    if not code_nodes:
        code_nodes=[x for x in strings(root) if re.fullmatch(r"\d{6}",x)]
    if not in_settings(root) or len(set(code_nodes))!=1:
        raise RuntimeError("No unambiguous code on actual Settings pairing screen")
    return code_nodes[0],extract_port(root)


def run_probe(mode=None, pair=None, relink=False):
    cmd=["am","instrument","-w","-r"]
    if mode=="system":
        code,pair_port,connect_port=pair
        cmd+=["-e","mode","system","-e","code",code,"-e","pair_port",str(pair_port),"-e","connect_port",str(connect_port)]
    if relink:cmd+=["-e","expect_relinked","1"]
    cmd+=[PROBE]
    output=adb("shell",*cmd,timeout=180).decode(errors="replace")
    marker="ADB_WIFI_SYSTEM_READONLY_PASS" if mode=="system" else "ADB_WIFI_ANDROID_TLS_MOCK_PASS"
    if marker not in output or not re.search(r"(?m)^INSTRUMENTATION_CODE: -1\s*$",output):
        # Error category only, no raw command or Android Settings log/SDP.
        error=re.search(r"(?m)^INSTRUMENTATION_RESULT: error=([A-Za-z0-9_]+)",output)
        phase=re.search(r"(?m)^INSTRUMENTATION_RESULT: phase=([A-Za-z0-9_]+)",output)
        raise RuntimeError("Runtime probe failed: "+(phase.group(1)+":" if phase else "")+
                           (error.group(1) if error else "unknown fixture result"))
    if mode=="system":
        count=re.search(r"(?m)^INSTRUMENTATION_RESULT: package_count=(\d+)",output)
        if count is None or int(count.group(1))<=0:raise RuntimeError("No real package inventory returned")
        print("PASS: actual AOSP wireless pairing and verified read-only inventory; package count",int(count.group(1)))
    else:
        tests=re.search(r"(?m)^INSTRUMENTATION_RESULT: tests=(\d+)",output)
        if tests is None or int(tests.group(1))<=0:raise RuntimeError("No Android runtime test count")
        if relink and "SPAKE_REPLACEMENT_EXECUTED" not in output:
            raise RuntimeError("Modified SPAKE library did not execute")
        print("PASS: Android runtime TLS/PAKE mock suite",int(tests.group(1)),
              "(modified SPAKE source executed)" if relink else "(original pinned source)")


def disable_wifi_debug():
    # Prefer the visible Settings toggle. If UI is unavailable, the fallback below
    # applies only to the same already-verified disposable qemu emulator.
    try:
        shell("input","keyevent","KEYCODE_BACK")
        root=snapshot()
        if in_settings(root) and "Wireless debugging" in strings(root):
            for label in ["Disabled","Off"]:
                if label in strings(root):
                    tap(root,label);time.sleep(1);break
    except RuntimeError:
        pass
    if shell("settings","get","global","adb_wifi_enabled")=="1":
        require_disposable_emulator()
        # Cleanup only, never automatic enable. No launcher, package or role changes.
        shell("settings","put","global","adb_wifi_enabled","0")
    if shell("settings","get","global","adb_wifi_enabled")=="1":
        raise RuntimeError("Failed to turn off disposable Wi-Fi debugging")


def unlock_developer_ui_if_needed():
    if shell("settings","get","global","development_settings_enabled")=="1":return
    shell("am","start","-W","-a","android.settings.DEVICE_INFO_SETTINGS")
    wait_for(in_settings,"Android About screen unavailable; cannot unlock developer options via UI")
    labels=["Android TV OS build","Android OS build","Build number"]
    for _ in range(35):
        root=snapshot()
        if not in_settings(root):raise RuntimeError("About Settings not active")
        label=next((x for x in labels if x in strings(root)),None)
        if label:
            # Developer options are unlocked by repeated physical clicks on this exact row.
            for _ in range(7):
                tap(root,label);time.sleep(.15);root=snapshot()
            if shell("settings","get","global","development_settings_enabled")!="1":
                raise RuntimeError("Developer options did not unlock via Android About UI")
            return
        shell("input","keyevent","KEYCODE_DPAD_DOWN");time.sleep(.25)
    raise RuntimeError("Android build number row not reachable")


def actual():
    if shell("settings","get","global","adb_wifi_enabled")=="1":
        raise RuntimeError("Use a fresh emulator with wireless debugging initially off")
    original_developer_flag=shell("settings","get","global","development_settings_enabled")
    try:
        try:
            unlock_developer_ui_if_needed()
        except RuntimeError:
            # The API34 TV CI image's About UI did not unlock on seven build-row taps.
            # Seed the developer menu ONLY in this verified disposable test environment.
            # This does not enable debugging or authorize any connection. The real radio
            # choice, network consent, and short-lived code still have to appear in Settings.
            require_disposable_emulator()
            if shell("settings","get","global","adb_wifi_enabled")=="1":
                raise RuntimeError("Wireless debugging unexpectedly enabled before consent")
            shell("settings","put","global","development_settings_enabled","1")
            if shell("settings","get","global","development_settings_enabled")!="1":
                raise RuntimeError("Unable to seed disposable developer menu")
            print("Developer menu seeded on verified disposable emulator after About UI unlock failed")
        ensure_disposable_wifi()
        shell("am","start","-W","-a","android.settings.APPLICATION_DEVELOPMENT_SETTINGS")
        wait_for(in_settings,"Developer options unavailable; unlock via About UI manually if needed")
        find_and_open(["Wireless debugging","Wi-Fi debugging"])
        # AOSP TV initially hides all preferences until Wi-Fi or Ethernet is connected.
        # Wait for the actual radio control rather than accepting the fragment title alone.
        root=wait_for(lambda r: in_settings(r) and (enabled(r) or any(x in strings(r) for x in ["Enabled","On"])),
                      "Wireless debugging screen has no enable control; connected Wi-Fi/Ethernet may be required")
        if not enabled(root):
            label=next((x for x in ["Enabled","On"] if x in strings(root)),None)
            if not label:raise RuntimeError("No explicit Wi-Fi debugging enable choice")
            activate_label(root,label)
            # If Android prompts to trust the current emulator network, click only Allow,
            # never check an always-allow box. This script never enables USB debugging.
            for _ in range(16):
                root=snapshot()
                if enabled(root):break
                if "Allow" in strings(root) and any("wireless debugging" in x.lower() or "wi-fi debugging" in x.lower() for x in strings(root)):
                    activate_label(root,"Allow",SETTINGS|{"com.android.systemui"},limit=8)
                time.sleep(.5)
            else:
                print("Disposable radio diagnostic: Wi-Fi associated="+str(wifi_connected())+
                      "; system flag enabled="+str(shell("settings","get","global","adb_wifi_enabled")=="1"))
                raise RuntimeError("Wi-Fi debugging not enabled by real Settings after D-pad choice and network consent")
        root=wait_for(lambda r: in_settings(r) and enabled(r) and has_port(r),
                      "System Wi-Fi debugging has no displayed data port")
        connect_port=extract_port(root)
        activate_label(root,"Pair device with pairing code")
        pair=None
        for _ in range(10):
            root=snapshot()
            try:pair=extract_pair(root);break
            except RuntimeError:time.sleep(.4)
        if pair is None:raise RuntimeError("The Android pairing-code screen did not show a usable code/port")
        code,pair_port=pair
        if pair_port==connect_port:raise RuntimeError("Pair and connection ports not distinct")
        # Keep Settings visible. Instrumentation is self-targeted, no Activity launched.
        run_probe("system",(code,pair_port,connect_port))
        code=None;pair=None
    finally:
        try:disable_wifi_debug()
        finally:
            try:
                # Restore only the developer-menu setup flag, not any other global setting.
                require_disposable_emulator()
                if original_developer_flag=="null":
                    shell("settings","delete","global","development_settings_enabled")
                elif original_developer_flag=="0":
                    shell("settings","put","global","development_settings_enabled","0")
            finally:adb("shell","rm","-f",HIERARCHY)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--probe-apk",required=True)
    parser.add_argument("--relinked-apk",help="Install same-signer modified-library fixture, verify runtime and restore original before system pairing")
    parser.add_argument("--actual",action="store_true",help="Attempt real system Settings pairing on disposable emulator")
    args=parser.parse_args()
    select_emulator()
    adb("install","-r",args.probe_apk)
    run_probe()
    if args.relinked_apk:
        adb("install","-r",args.relinked_apk)
        run_probe(relink=True)
        # Restore the exact pinned original rather than running real pairing
        # using source modifications made only for the relinking exercise.
        adb("install","-r",args.probe_apk)
        run_probe()
    if args.actual:actual()


if __name__=="__main__":
    try:main()
    except RuntimeError as err:
        # Our errors are sanitized, not raw dumps or command lines.
        print("BLOCKED:",err)
        raise SystemExit(2)
