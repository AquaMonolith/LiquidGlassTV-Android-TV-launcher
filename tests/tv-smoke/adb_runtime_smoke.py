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
    for _ in range(8):
        raw = smoke.adb("exec-out", "screencap", "-p")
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
        smoke.wait_for(lambda x: "End session" in smoke.all_text(x)
                       and "http://" in smoke.all_text(x), "Phone pairing QR not shown")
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
    args = parser.parse_args()
    if smoke.shell("getprop", "ro.kernel.qemu") != "1":
        raise RuntimeError("Only a disposable Android emulator is permitted")
    smoke.adb("install", "-r", args.adb_probe_apk)
    run_probe("ADB_RUNTIME_CRYPTO_PASS")
    if args.pairing:
        smoke.PROBE_AVAILABLE = args.hierarchy_probe
        smoke.PREFER_PROBE = args.hierarchy_probe
        check_readonly_pairing()


if __name__ == "__main__":
    main()
