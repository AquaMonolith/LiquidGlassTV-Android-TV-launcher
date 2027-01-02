#!/usr/bin/env python3
"""Explicit Activity entry only; real D-pad, not a default HOME or cast session test."""
import argparse
from pathlib import Path
import smoke as ui

def start(apk, preview):
    ui.adb("install", "-r", apk)
    ui.write_test_preferences()
    if preview:
        # Do not suppress the legacy install prompt via preferences. The build gate
        # must suppress it itself, including background download.
        raw = ui.adb("exec-out", "run-as", ui.PKG, "cat", ui.PREF)
        previous = b'<boolean name="receiver_install_asked_v1" value="true"/>'
        assert previous in raw
        ui.adb("shell", "run-as", ui.PKG, "sh", "-c", "'cat > " + ui.PREF + "'",
               input=raw.replace(previous, b'<boolean name="receiver_install_asked_v1" value="false"/>'))
    ui.shell("am", "start", "-W", "-n", ui.PKG + "/.MainActivity")
    ui.wait_input_focus()
    ui.check_rendered()
    ui.wait_for(ui.home_visible, "Launcher home did not load")

def general():
    ui.open_settings()
    ui.key(21)
    ui.seek_focus("General", count=10)
    ui.key(22)

def expect_center():
    root = ui.wait_for(lambda x: all(t in ui.all_text(x) for t in (
        "LiquidCast", "AirPlay", "Miracast", "Photos and videos by QR", "not verified", "not yet integrated")),
        "LiquidCast center did not expose separate unverified receiver statuses")
    text = ui.all_text(root)
    assert "Native reception and iPhone screen mirroring are not verified" in text, text
    assert ("Native discovery and reception are not verified" in text or
            "Wi-Fi Direct is unavailable on this device" in text), text
    assert not any(n.get("text") == "Open receiver" for n in root.iter("node")), "Fake ready action"
    ui.wait_for(lambda x: "Close" in ui.focus_label(x), "Close did not get initial remote focus")
    ui.check_rendered()

def no_legacy_side_effect():
    packages = ui.shell("pm", "list", "packages", "top.jast.miracastreceiver")
    assert "top.jast.miracastreceiver" not in packages, packages
    ui.shell("run-as", ui.PKG, "test", "!", "-e", "files/receiver.apk")
    assert ui.read_pref(ui.PREF, "receiver_install_asked_v1") == "false", "Preview touched legacy preferences"

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--default-apk", required=True)
    parser.add_argument("--preview-apk", required=True)
    parser.add_argument("--probe-apk", required=True)
    parser.add_argument("--screenshot", required=True)
    args=parser.parse_args()
    if ui.shell("getprop", "ro.kernel.qemu") != "1":
        raise ui.EnvironmentError("Refusing to run on a physical TV")
    ui.adb("install", "-r", args.probe_apk)
    ui.PROBE_AVAILABLE = True
    start(args.default_apk, False)
    general()
    legacy = ui.seek_focus("Receiver name", count=12)
    assert "LiquidCast" not in ui.all_text(legacy), "Default build exposes a preview"
    print("PASS: default debug keeps legacy settings; preview not exposed", flush=True)
    ui.adb("uninstall", ui.PKG)

    start(args.preview_apk, True)
    ui.open_panel()
    ui.key(20)
    ui.seek_focus("ccSound", count=3)
    ui.key(22)
    ui.seek_focus("ccSleep", count=3)
    ui.key(20)
    ui.seek_focus("ccAirPlay", code=22, count=5)
    tile = ui.focused(ui.dump())
    assert tile is not None and tile.get("content-desc") == "LiquidCast", "Unbranded cast tile"
    ui.key(23)
    expect_center()
    Path(args.screenshot).write_bytes(ui.adb("exec-out", "screencap", "-p"))
    ui.key(4)
    ui.wait_for(ui.home_visible, "Back did not return from cast center to launcher")
    print("PASS: actual control tile opens the launcher-owned center, Back returns", flush=True)

    general()
    ui.seek_focus("LiquidCast", count=12)
    ui.key(23)
    expect_center()
    ui.key(23)  # actual Close selection
    ui.wait_for(lambda x: "LiquidCast" in ui.focus_label(x) and
                "Built-in casting center" not in ui.all_text(x), "Close did not return to settings row")
    ui.key(4)
    if not ui.home_visible(ui.dump()):
        ui.key(4)
    ui.wait_for(ui.home_visible, "Settings Back did not return to home")
    no_legacy_side_effect()
    print("PASS: settings entry, Close/focus restoration, no external receiver installed or downloaded", flush=True)

if __name__ == "__main__":
    main()
