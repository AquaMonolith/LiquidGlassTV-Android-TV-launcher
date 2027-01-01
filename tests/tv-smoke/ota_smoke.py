#!/usr/bin/env python3
"""Exercise the actual production-signed launcher -> helper -> Android OTA path.

Only use a fresh disposable emulator. No debug preferences, injected metadata,
direct PackageInstaller sessions, or shell installs of the target update.
"""
import argparse
import os
import re
import subprocess as sp
import time

from smoke import (EnvironmentError, PKG, adb, shell, dump, focus_label, all_text,
                   key, seek_focus, wait_for, wait_input_focus, check_rendered,
                   home_visible, choose_home, open_panel, focus_evidence)

HELPER = "com.liquidglasstv.updater"
PIN = "ef92e2e60bf6fb1191ee82c23789ca4e41790aa3fe059053561386f318e1db21"
OLD_CODE, OLD_VERSION = 215, "0.13.24"
NEW_CODE, NEW_VERSION = 216, "0.13.25"
INSTALLERS = ("com.google.android.packageinstaller", "com.android.packageinstaller")


def verify_apk(path, package, code, version, tools):
    certs = sp.check_output([os.path.join(tools, "apksigner"), "verify", "--print-certs", path], text=True)
    digests = re.findall(r"(?m)^Signer #\d+ certificate SHA-256 digest: (\w+)$", certs)
    if digests != [PIN]:
        raise EnvironmentError("APK must have the official pinned signer, not a debug certificate")
    badging = sp.check_output([os.path.join(tools, "aapt"), "dump", "badging", path], text=True)
    if not re.search(r"^package: name='" + re.escape(package) + r"' versionCode='" + str(code)
                     + r"' versionName='" + re.escape(version) + r"'", badging, re.M):
        raise EnvironmentError("Incorrect package or version for OTA smoke")


def installed(code, version):
    package = shell("dumpsys", "package", PKG)
    return bool(re.search(r"(?m)^\s*versionCode=" + str(code) + r"\b", package)
                and re.search(r"(?m)^\s*versionName=" + re.escape(version) + r"[ \t]*$", package))


def exact_button(labels, package=PKG):
    # Confirm only a visibly labelled, focused action; never send blind OK.
    for direction in (None, 21, 22, 22, 21, 21, 20, 19):
        if direction is not None:
            key(direction, package)
        node = next((node for node in dump().iter("node") if node.get("focused") == "true"), None)
        if node is not None and node.get("package") == package and node.get("text") in labels:
            key(23, package)
            return
    raise AssertionError("Could not focus expected action " + repr(labels))


def dismiss_optional_prompts():
    # Normal onboarding: decline optional AirPlay and notification access in UI.
    end = time.monotonic() + 60
    stable = 0
    while time.monotonic() < end:
        ui = dump()
        text = all_text(ui)
        if "AirPlay / Miracast receiver" in text or "Приёмник AirPlay / Miracast" in text:
            exact_button(("Later", "LATER", "Позже", "ПОЗЖЕ"))
            stable = 0
        elif "Dynamic Island" in text and ("Open settings" in text or "Открыть настройки" in text):
            key(4)
            stable = 0
        elif home_visible(ui):
            stable += 1
            if stable >= 3:
                return
        else:
            stable = 0
        time.sleep(1)
    raise EnvironmentError("First-run prompts did not settle to the launcher")


def open_update():
    open_panel()
    key(20)
    seek_focus("ccSound", count=3)
    key(22)
    seek_focus("ccSleep", count=3)
    key(20)
    seek_focus("ccUpdates", count=4)
    key(23)
    wait_for(lambda x: any(t in all_text(x) for t in ("Software update", "Обновление ПО")),
             "Software update did not open")
    end = time.monotonic() + 90
    started_check = False
    while time.monotonic() < end:
        ui = dump()
        text = all_text(ui)
        if any(t in text for t in ("Version 0.13.25 is available", "Доступна версия 0.13.25")):
            exact_button(("Download and install", "Скачать и установить"))
            return
        if not started_check and any(t in text for t in ("Check for updates", "Проверить обновления",
                                                        "Retry check", "Повторить проверку")):
            exact_button(("Check for updates", "Проверить обновления", "Retry check", "Повторить проверку"))
            started_check = True
        time.sleep(1)
    raise EnvironmentError("Published 0.13.25 not confirmed by the real updater (network/latest may differ)")


def await_system_install():
    # The helper is an independent foreground activity; it must own the handoff.
    wait_input_focus(HELPER)
    check_rendered()
    print("PASS: verified launcher handed off to independent official helper", flush=True)
    end = time.monotonic() + 180
    while time.monotonic() < end:
        current, dispatcher = focus_evidence()
        package = next((p for p in INSTALLERS if p in current and p in dispatcher), None)
        if package:
            # Android's real install UI must show the update to our app.
            root = dump()
            if "LiquidGlassTV" not in all_text(root):
                raise AssertionError("Package installer did not identify expected launcher")
            exact_button(("Install", "INSTALL", "Update", "UPDATE", "Установить", "Обновить"), package)
            print("PASS: confirmed the actual Android installation dialog", flush=True)
            return
        if PKG in current and installed(NEW_CODE, NEW_VERSION):
            raise AssertionError("Target installed without observing real confirmation")
        if HELPER in current:
            text = all_text(dump())
            if any(t in text for t in ("Could not verify the update", "Update cancelled",
                                       "Installation was not confirmed", "Не удалось подтвердить обновление")):
                raise AssertionError("Official helper reported failure: " + text)
        time.sleep(1)
    raise EnvironmentError("Real Android confirmation did not appear (network/helper/installer unavailable)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--launcher-apk", required=True, help="Local signed PR code, 0.13.24/215; never upload")
    parser.add_argument("--helper-apk", required=True, help="Official published updater-2 APK")
    parser.add_argument("--build-tools", default=os.path.join(os.environ.get("ANDROID_HOME", ""), "build-tools", "34.0.0"))
    args = parser.parse_args()
    if shell("getprop", "ro.kernel.qemu") != "1":
        raise EnvironmentError("This test may only run on a disposable emulator")
    if shell("getprop", "ro.build.version.sdk") != "30":
        raise EnvironmentError("This OTA smoke targets the validated Android TV API 30 image")
    # pm path can return a nonzero status for a missing package. List the
    # installed package names once instead of treating expected absence as an error.
    packages = set(shell("pm", "list", "packages", "--user", "0").splitlines())
    if any("package:" + package in packages for package in (PKG, HELPER)):
        raise EnvironmentError("Expected a fresh emulator with no previous launcher or helper")
    verify_apk(args.helper_apk, HELPER, 2, "2.0", args.build_tools)
    verify_apk(args.launcher_apk, PKG, OLD_CODE, OLD_VERSION, args.build_tools)
    # Signature permission definition must already exist when launcher is installed.
    adb("install", args.helper_apk)
    adb("install", args.launcher_apk)
    if not installed(OLD_CODE, OLD_VERSION):
        raise AssertionError("Incorrect initial launcher version")
    # Test-only provisioning of the normal unknown-sources permission. This does
    # not skip Android's separate per-install confirmation or verification.
    shell("cmd", "appops", "set", HELPER, "REQUEST_INSTALL_PACKAGES", "allow")
    if not re.search(r"REQUEST_INSTALL_PACKAGES:\s*allow\b",
                     shell("cmd", "appops", "get", HELPER, "REQUEST_INSTALL_PACKAGES")):
        raise EnvironmentError("Could not provision helper unknown-sources permission")
    if not choose_home():
        raise EnvironmentError("Could not select the test launcher as default HOME")
    shell("am", "start", "-W", "-n", PKG + "/.MainActivity")
    wait_input_focus()
    check_rendered()
    dismiss_optional_prompts()
    open_update()
    await_system_install()
    # Do not manually launch the launcher or press Home after confirmation.
    # Require the helper's automatic return to the actual updated app.
    end = time.monotonic() + 120
    while time.monotonic() < end:
        if installed(NEW_CODE, NEW_VERSION):
            wait_input_focus(timeout=30)
            check_rendered()
            print("PASS: published 0.13.25/216 installed, the updated launcher regained actual window and input focus without Home or manual launch", flush=True)
            # A fresh test install may still show its optional permission prompt.
            # Only dismiss that real launcher dialog, then verify the home UI.
            dismiss_optional_prompts()
            wait_for(home_visible, "Updated launcher did not restore its home screen")
            print("PASS: actual signed 0.13.24 -> published 0.13.25 install, automatic return to launcher", flush=True)
            return
        time.sleep(1)
    raise AssertionError("Android did not install the published 0.13.25/216 package")


if __name__ == "__main__":
    try:
        main()
    except EnvironmentError as error:
        print("OTA ENVIRONMENT BLOCKED:", error, flush=True)
        raise SystemExit(2)
