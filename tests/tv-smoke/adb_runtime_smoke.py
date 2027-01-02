#!/usr/bin/env python3
"""Actual Android runtime crypto against a disposable peer; optional real QR web pairing."""
import argparse
import re
import subprocess as sp
import time
from urllib.parse import urlparse
import smoke

INSTRUMENTATION = "com.liquidglasstv.adbruntimeprobe/com.liquidglasstv.launcher.web.AdbRuntimeInstrumentation"


def run_probe(expected, pairing=None):
    cmd = ["am", "instrument", "-w", "-r"]
    if pairing:
        cmd.extend(["-e", "pairing_url", pairing])
    cmd.append(INSTRUMENTATION)
    try:
        # Never log an ADB command containing the QR token, including on failure.
        output = smoke.adb("shell", *cmd).decode(errors="replace")
    except sp.SubprocessError:
        raise AssertionError("ADB runtime instrumentation did not complete") from None
    if not re.search(r"(?m)^INSTRUMENTATION_CODE: -1\s*$", output) or expected not in output:
        sanitized = re.findall(r"(?m)^INSTRUMENTATION_RESULT: (?:probe_error|assertion)=([^\r\n]*)", output)
        raise AssertionError("ADB probe failed: " + "; ".join(sanitized))
    print("PASS:", expected, flush=True)


def enable_pairing_hierarchy_recovery():
    original = smoke.dump
    def recovered_dump():
        deadline = time.monotonic() + 30
        last = None
        while time.monotonic() < deadline:
            try:
                return original()
            except (smoke.EnvironmentError, sp.SubprocessError) as error:
                last = error
                # During dialog transitions, UiAutomation can briefly have no active root.
                # Retry a fresh hierarchy using the other capture path instead of stale XML.
                if smoke.PROBE_AVAILABLE:
                    smoke.PREFER_PROBE = not smoke.PREFER_PROBE
                time.sleep(.7)
        raise smoke.EnvironmentError("Unable to recover a fresh pairing hierarchy") from last
    smoke.dump = recovered_dump


def click_visible_text(label):
    root = smoke.wait_for(lambda x: any(n.get("text") == label for n in x.iter("node")),
                          "Actual visible control not found: " + label)
    for n in root.iter("node"):
        if n.get("text") != label:
            continue
        coords = [int(x) for x in re.findall(r"\d+", n.get("bounds", ""))]
        if len(coords) == 4:
            smoke.wait_input_focus()
            smoke.adb("shell", "input", "tap", str((coords[0]+coords[2])//2),
                      str((coords[1]+coords[3])//2))
            return
    raise AssertionError("Visible control has no usable bounds")


def decode_pairing_qr():
    import cv2
    import numpy as np
    detector = cv2.QRCodeDetector()
    # Read the screen the user would scan. Never inspect launcher internals or tokens.
    deadline = time.monotonic() + 35
    while time.monotonic() < deadline:
        try:
            raw = smoke.adb("exec-out", "screencap", "-p")
        except sp.SubprocessError:
            # A fresh screenshot must actually succeed; never reuse old QR credentials.
            time.sleep(.7)
            continue
        frame = cv2.imdecode(np.frombuffer(raw, np.uint8), cv2.IMREAD_COLOR)
        if frame is not None:
            h, w = frame.shape[:2]
            for image in (frame, frame[h//12:11*h//12, w//5:4*w//5]):
                value, _, _ = detector.detectAndDecode(image)
                if value:
                    parsed = urlparse(value)
                    if parsed.scheme == "http" and parsed.path == "/" and parsed.hostname and parsed.port \
                            and re.fullmatch(r"[A-Za-z0-9_-]{32}", parsed.fragment):
                        return value
        time.sleep(.5)
    raise AssertionError("Could not decode real pairing QR from the TV screen")


def check_readonly_pairing():
    # Open settings by the real launcher UI. Probe runs in its own UID, so this is not
    # a debug endpoint, permission grant, or read of the launcher's private storage.
    smoke.shell("am", "start", "-W", "-n", smoke.PKG + "/.MainActivity")
    smoke.wait_input_focus()
    smoke.wait_for(smoke.home_visible, "Home not visible for phone settings")
    smoke.open_settings()
    if "Home screen" not in smoke.focus_label(smoke.dump()):
        smoke.key(21)
    smoke.seek_focus("General", count=12)
    smoke.key(22)
    smoke.seek_focus("Settings on your phone", count=16)
    smoke.key(23)
    smoke.wait_for(lambda x: "Launcher only" in smoke.all_text(x), "Phone settings consent dialog absent")
    click_visible_text("Launcher only")
    opened = True
    try:
        # Consent has already been clicked on the real visible dialog. The QR itself
        # proves that the paired session started; avoid a fragile extra accessibility
        # read while Android switches windows. A valid new screenshot is still required.
        pairing = decode_pairing_qr()
        run_probe("ADB_READONLY_PAIRING_PASS", pairing)
        opened = False  # Probe explicitly revoked the paired session on success.
    finally:
        if opened:
            try:
                # Close actual QR session on failure as well, so diagnostic artifacts
                # cannot expose a live pairing token.
                click_visible_text("End session")
            except Exception:
                smoke.adb("shell", "am", "force-stop", smoke.PKG)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb-probe-apk", required=True)
    parser.add_argument("--pairing", action="store_true", help="Run real on-screen QR read-only test; needs installed launcher and OpenCV")
    parser.add_argument("--hierarchy-probe", action="store_true", help="Use already-installed non-idle accessibility hierarchy fixture")
    parser.add_argument("--hierarchy-probe-apk", help="Install hierarchy fixture before a fresh pairing run")
    parser.add_argument("--launcher-apk", help="Install debug launcher and seed standard test preferences before the full remote smoke")
    args = parser.parse_args()
    if smoke.shell("getprop", "ro.kernel.qemu") != "1":
        raise RuntimeError("Only a disposable Android emulator is permitted")
    smoke.adb("install", "-r", args.adb_probe_apk)
    run_probe("ADB_RUNTIME_CRYPTO_PASS")
    if args.pairing:
        if args.hierarchy_probe_apk:
            smoke.adb("install", "-r", args.hierarchy_probe_apk)
        if args.launcher_apk:
            smoke.adb("install", "-r", args.launcher_apk)
            smoke.write_test_preferences()
        smoke.PROBE_AVAILABLE = bool(args.hierarchy_probe or args.hierarchy_probe_apk)
        # A fresh launcher has no continuously updating media. Prefer ordinary
        # UiAutomator, falling back to the isolated capture when necessary.
        smoke.PREFER_PROBE = bool(args.hierarchy_probe and not args.launcher_apk)
        enable_pairing_hierarchy_recovery()
        check_readonly_pairing()


if __name__ == "__main__":
    main()
