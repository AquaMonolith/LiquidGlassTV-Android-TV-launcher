#!/usr/bin/env python3
"""Compare two debug builds on an explicitly disposable Android TV API 28 emulator.

No physical-TV support; no global setting, power, or package-optimization operations.
This is comparative instrumentation, not a Mi TV Stick hardware benchmark.
"""
import argparse
from xml.sax.saxutils import escape
import hashlib
import json
from pathlib import Path
import re
import statistics
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.liquidglasstv.launcher"
COMPONENT = PACKAGE + "/.MainActivity"
PREF = "shared_prefs/liquidglasstv_settings.xml"
WEATHER_COORDS = "0.0,0.0"  # synthetic fixture only, not any person's location
WEATHER_CACHE = json.dumps({
    "current": {"weather_code": 3, "is_day": 1, "temperature_2m": 30},
    "daily": {"temperature_2m_max": [31, 32, 33, 34],
              "temperature_2m_min": [20, 21, 22, 23],
              "weather_code": [3, 3, 3, 3],
              "time": ["2027-01-02", "2027-01-03", "2027-01-04", "2027-01-05"]}},
    separators=(",", ":"))
WEATHER_MARKERS = {"31°", "32°", "33°", "34°"}
PROBE = "com.liquidglasstv.smokeprobe/.SnapshotInstrumentation"


class Adb:
    def __init__(self, serial):
        self.serial = serial

    def command(self, *args, data=None, check=True):
        result = subprocess.run(["adb", "-s", self.serial, *args], input=data,
                                capture_output=True, timeout=60, check=False)
        if check and result.returncode:
            raise RuntimeError(f"ADB failed: {args[:3]}: {result.stderr.decode(errors='replace')}")
        return result.stdout.decode(errors="replace").strip()

    def shell(self, *args, data=None, check=True):
        return self.command("shell", *args, data=data, check=check)


def require_disposable(adb, confirmed):
    # Check serial before even reading a device property. Never use an implicit adb target.
    if not confirmed or not re.fullmatch(r"emulator-\d+", adb.serial):
        raise RuntimeError("Refusing non-explicit disposable emulator target")
    get = lambda prop: adb.shell("getprop", prop)
    if get("ro.kernel.qemu") != "1" or get("ro.hardware") not in ("ranchu", "goldfish"):
        raise RuntimeError("Refusing device without Android Emulator hardware markers")
    if get("ro.build.version.sdk") != "28" or get("sys.boot_completed") != "1":
        raise RuntimeError("Booted API 28 emulator required")
    features = adb.shell("pm", "list", "features")
    if not any(x in features.splitlines() for x in
               ("feature:android.software.leanback", "feature:android.hardware.type.television")):
        raise RuntimeError("Official Android TV emulator required")
    # Do not silently overwrite an existing launcher even on an emulator.
    if adb.shell("pm", "path", PACKAGE, check=False):
        raise RuntimeError("Launcher already installed; start a fresh disposable emulator")


def parse_start_ms(output):
    match = re.search(r"(?m)^TotalTime:\s*(\d+)\s*$", output)
    if not match or not re.search(r"(?m)^Status:\s*ok\s*$", output):
        raise RuntimeError("am start -W did not report a drawn activity and TotalTime")
    return int(match.group(1))


def parse_pss_kib(output):
    # Android 9 uses a TOTAL row; later versions may print TOTAL PSS instead.
    match = re.search(r"(?m)^\s*TOTAL PSS:\s*(\d+)", output)
    if not match:
        match = re.search(r"(?m)^\s*TOTAL\s+(\d+)(?:\s|$)", output)
    return int(match.group(1)) if match else None


def parse_gfx(output):
    def metric(name):
        match = re.search(r"(?m)^\s*" + name + r":\s*(\d+)", output)
        return int(match.group(1)) if match else None

    frames, jank = metric("Total frames rendered"), metric("Janky frames")
    return {
        "idle_frames": frames,
        "idle_janky_frames": jank,
        "idle_jank_percent": 100.0*jank/frames if frames and jank is not None else None,
        "idle_frame_p50_ms": metric("50th percentile"),
        "idle_frame_p95_ms": metric("95th percentile"),
    }


def parse_cpu_ticks(raw):
    # /proc/PID/stat's comm may contain a space or parenthesis.
    try:
        tail = raw[raw.rindex(")") + 1:].split()
        # Fields 14 and 15 are utime/stime; tail starts at field 3.
        return int(tail[11]) + int(tail[12])
    except (ValueError, IndexError):
        return None


def wait_focus(adb, target, timeout=15):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        windows = adb.shell("dumpsys", "window")
        focus = re.search(r"(?m)^\s*mCurrentFocus\s*=\s*(.+)", windows)
        if focus and target in focus.group(1):
            return
        time.sleep(.15)
    raise RuntimeError(f"Actual focus did not return to {target}")


def seed_preferences(adb, enabled, mode):
    adb.shell("am", "force-stop", PACKAGE)
    adb.shell("run-as", PACKAGE, "mkdir", "-p", "shared_prefs")
    value = "true" if enabled else "false"
    # Both versions use the same local update schedule; avoid a live network request
    # or an update popup during the test without changing system network settings.
    now = int(adb.shell("date", "+%s")) * 1000 - 120_000
    xml = f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>
<string name="app_lang">en</string><string name="performance_mode">{mode}</string><string name="home_layout">cinematic</string>
<boolean name="receiver_install_asked_v1" value="true"/><boolean name="di_permission_prompted_v1" value="true"/>
<boolean name="show_clock" value="true"/><boolean name="show_weather" value="{value}"/>
<string name="weather_style">strip</string><string name="weather_mode">city</string>
<string name="weather_value">{WEATHER_COORDS}</string><string name="weather_label">Synthetic weather fixture</string>
<string name="weather_cache">{escape(WEATHER_CACHE)}</string>
<string name="weather_cache_coords">{WEATHER_COORDS}</string><long name="weather_cache_time" value="{now}"/>
<boolean name="show_wifi" value="false"/><boolean name="show_control_panel" value="true"/>
<boolean name="new_year_garland" value="false"/><boolean name="new_year_tree" value="false"/>
<boolean name="ambient_on" value="false"/>
<string name="update_check_result">LATEST</string><long name="update_last_attempt" value="{now}"/>
</map>""".encode()
    adb.shell("run-as", PACKAGE, "sh", "-c", "'cat > " + PREF + "'", data=xml)


def verify_preferences(adb, enabled, mode):
    # Reject a sample if startup migration reset the test configuration.
    root = ET.fromstring(adb.shell("run-as", PACKAGE, "cat", PREF))
    values = {item.attrib["name"]: item.get("value", item.text) for item in root}
    value = "true" if enabled else "false"
    expected = {"new_year_garland": "false", "new_year_tree": "false",
                "performance_mode": mode, "home_layout": "cinematic",
                "show_weather": value, "ambient_on": "false", "weather_style": "strip",
                "weather_cache_coords": WEATHER_COORDS, "weather_cache": WEATHER_CACHE}
    for key, wanted in expected.items():
        if values.get(key) != wanted:
            raise RuntimeError(f"Unexpected benchmark preference: {key}")


def verify_weather_ui(adb, enabled):
    # Existing self-targeted hierarchy probe bypasses standard UiAutomator's
    # idle wait. Each fresh root is obtained outside the timed measurements.
    last_error = "no snapshot"
    for _ in range(3):
        output = adb.shell("am", "instrument", "-w", "-r", PROBE)
        match = re.search(r"INSTRUMENTATION_RESULT: tree=(<hierarchy>.*?</hierarchy>)",
                          output, re.DOTALL)
        if not match or not re.search(r"(?m)^INSTRUMENTATION_CODE: -1\s*$", output):
            last_error = "fresh probe did not return successful snapshot"
        else:
            try:
                root = ET.fromstring(match.group(1))
            except ET.ParseError as malformed:
                last_error = str(malformed)
            else:
                nodes = [node for node in root.iter("node") if node.get("package") == PACKAGE]
                if nodes:
                    labels = {node.get("text", "") for node in nodes}
                    markers = labels & WEATHER_MARKERS
                    if (enabled and markers == WEATHER_MARKERS) or (not enabled and not markers):
                        return
                    last_error = f"enabled={enabled}, observed markers={markers}"
                else:
                    last_error = "snapshot did not contain launcher window"
        time.sleep(.5)
    raise RuntimeError(f"Synthetic forecast visibility not verified: {last_error}")


def start_cold(adb):
    adb.shell("am", "force-stop", PACKAGE)
    output = adb.shell("am", "start", "-W", "-n", COMPONENT)
    start_ms = parse_start_ms(output)
    wait_focus(adb, PACKAGE)
    return start_ms


def warm_return(adb, original_pid, return_method):
    # Both methods leave the launcher for actual system Settings and demand focus
    # back on the same launcher PID; an explicit start is NEVER called HOME.
    if return_method not in ("home", "explicit_activity"):
        raise ValueError(f"Unknown return method: {return_method}")
    adb.shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    wait_focus(adb, "settings")
    started = time.monotonic()
    if return_method == "home":
        adb.shell("input", "keyevent", "3")  # actual HOME
    else:
        # Same component as the cold trial, but intentionally no force-stop.
        adb.shell("am", "start", "-n", COMPONENT)
    wait_focus(adb, PACKAGE)
    elapsed = round((time.monotonic() - started) * 1000, 1)
    if adb.shell("pidof", PACKAGE) != original_pid:
        raise RuntimeError(f"Warm {return_method} restarted the launcher; not a warm sample")
    return elapsed


def measure_once(adb, idle_seconds, return_method, enabled):
    cold = start_cold(adb)
    # Let the wallpaper decode and any initialization settle before the warm trial.
    time.sleep(2)
    original_pid = adb.shell("pidof", PACKAGE)
    if not original_pid.isdigit():
        raise RuntimeError("Expected one launcher process")

    return_ms = warm_return(adb, original_pid, return_method)

    verify_weather_ui(adb, enabled)
    time.sleep(1)
    adb.shell("dumpsys", "gfxinfo", PACKAGE, "reset")
    # Same application UID via run-as tolerates restrictive /proc mount options.
    before = parse_cpu_ticks(adb.shell("run-as", PACKAGE, "cat", f"/proc/{original_pid}/stat", check=False))
    idle_start = time.monotonic()
    time.sleep(idle_seconds)
    after = parse_cpu_ticks(adb.shell("run-as", PACKAGE, "cat", f"/proc/{original_pid}/stat", check=False))
    elapsed = time.monotonic() - idle_start
    if adb.shell("pidof", PACKAGE) != original_pid:
        raise RuntimeError("Launcher process changed during idle measurement")
    gfx = parse_gfx(adb.shell("dumpsys", "gfxinfo", PACKAGE))
    pss = parse_pss_kib(adb.shell("dumpsys", "meminfo", PACKAGE))
    verify_weather_ui(adb, enabled)
    return {"cold_start_am_total_ms": cold,
            "home_focus_roundtrip_ms": return_ms if return_method == "home" else None,
            "activity_resume_focus_roundtrip_ms": return_ms if return_method == "explicit_activity" else None,
            "idle_seconds_actual": round(elapsed, 2),
            "idle_cpu_ticks_per_sec": round((after-before)/elapsed, 2)
                if before is not None and after is not None and after >= before else None,
            "settled_pss_kib": pss, **gfx}


def install_debug(adb, apk):
    installed = adb.command("install", str(apk))
    if "Success" not in installed:
        raise RuntimeError("Debug APK installation did not succeed")


def select_default_home(adb, tries=8):
    # Supported platform selection only. Some Android TV 9 images keep their stock
    # HOME despite replacing the preferred activity. Never disable a stock app.
    try:
        selection = adb.shell("cmd", "package", "set-home-activity", "--user", "0", COMPONENT)
    except RuntimeError as error:
        # A working device with an unsupported HOME selection may still provide
        # comparable cold/resume/idle metrics. Require the subsequent resolver to work.
        selection = str(error)
    for attempt in range(tries):
        resolved = adb.shell("cmd", "package", "resolve-activity", "--brief", "--user", "0",
                             "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
        if any(line.strip().startswith(PACKAGE + "/") for line in resolved.splitlines()):
            return {"available": True, "selection": selection, "resolver": resolved}
        if attempt + 1 < tries:
            time.sleep(.5)
    return {"available": False, "selection": selection, "resolver": resolved}


def choose_return_method(adb, apks, mode):
    # Select one method for the entire report BEFORE timing either variant.
    # Both receive the same install, preference seed, cold-launch verification and
    # bounded HOME resolution check, then are uninstalled before measured blocks.
    checks = {}
    for label, apk in apks.items():
        install_debug(adb, apk)
        try:
            seed_preferences(adb, False, mode)
            checks[label] = select_default_home(adb)
            print(f"HOME preflight {label}: {json.dumps(checks[label])}", file=sys.stderr, flush=True)
            start_cold(adb)  # genuine launch failure must not be hidden by fallback
            time.sleep(2)
            verify_preferences(adb, False, mode)
            verify_weather_ui(adb, False)
        finally:
            adb.command("uninstall", PACKAGE)
    return ("home" if all(check["available"] for check in checks.values()) else "explicit_activity",
            checks)


def run_case(adb, apk, enabled, mode, iterations, idle_seconds, return_method):
    install_debug(adb, apk)
    try:
        seed_preferences(adb, enabled, mode)
        if return_method == "home":
            # Never switch measurement methods midway through a run.
            check = select_default_home(adb)
            if not check["available"]:
                raise RuntimeError(f"Real default HOME was lost after preflight: {check}")
        start_cold(adb)  # discard first run with migrations/onboarding
        time.sleep(2)
        verify_preferences(adb, enabled, mode)
        samples = []
        for index in range(iterations):
            sample = measure_once(adb, idle_seconds, return_method, enabled)
            # Refuse any sample overwritten by a live observation.
            verify_preferences(adb, enabled, mode)
            print(f"sample {index + 1}/{iterations}: {json.dumps(sample)}", file=sys.stderr, flush=True)
            samples.append(sample)
        return samples
    finally:
        adb.command("uninstall", PACKAGE)


def medians(samples):
    return {key: statistics.median(values) if values else None
            for key in samples[0]
            for values in [[sample[key] for sample in samples if sample[key] is not None]]}


def checksum(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024*1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def case_order(crossover):
    order = [(False, "baseline"), (False, "candidate"),
             (True, "candidate"), (True, "baseline")]
    # AB/BA per scenario, second half reverses scenario order as well.
    # Each block starts from a fresh install and discards its first cold launch.
    return order + list(reversed(order)) if crossover else order


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Explicit emulator-NNNN serial")
    parser.add_argument("--disposable-emulator", action="store_true", help="Confirm fresh emulator may be changed")
    parser.add_argument("--baseline-apk", type=Path, required=True)
    parser.add_argument("--candidate-apk", type=Path, required=True)
    parser.add_argument("--iterations", type=int, default=5)
    parser.add_argument("--idle-seconds", type=float, default=8)
    parser.add_argument("--crossover", action="store_true",
                        help="Measure the reversed block order as well; iterations per fresh install")
    parser.add_argument("--mode", choices=("lite", "balanced", "ultra"), default="lite")
    args = parser.parse_args()
    if args.iterations < 3 or args.idle_seconds < 3:
        parser.error("Use at least three samples and three idle seconds")
    apks = {"baseline": args.baseline_apk, "candidate": args.candidate_apk}
    if not all(path.is_file() for path in apks.values()):
        parser.error("Both debug APKs must exist")
    hashes = {name: checksum(path) for name, path in apks.items()}
    if hashes["baseline"] == hashes["candidate"]:
        parser.error("Baseline and candidate APK are identical")
    adb = Adb(args.serial)
    require_disposable(adb, args.disposable_emulator)
    report = {"scope": "disposable Android TV API 28 emulator; not physical TV",
              "mode": args.mode, "weather_fixture": "offline synthetic cached cloud forecast, strip style; decorations off",
              "wm_size": adb.shell("wm", "size"),
              "wm_density": adb.shell("wm", "density"), "apk_sha256": hashes, "cases": {}}
    return_method, preflight = choose_return_method(adb, apks, args.mode)
    report["return_method"] = return_method
    report["home_preflight"] = preflight
    report["home_metric_available"] = return_method == "home"
    if return_method == "explicit_activity":
        report["home_metric_unavailable_reason"] = (
            "At least one debug build could not become default HOME using the API28 system resolver; "
            "both builds use explicitly started activity resume, not HOME.")
        print(report["home_metric_unavailable_reason"], file=sys.stderr, flush=True)
    report["iterations_per_install"] = args.iterations
    report["blocks"] = []
    # Each block is a fresh app install. Retain the block order and medians so that
    # host drift, JIT warm-up, and disk cache effects aren't hidden by aggregate medians.
    for enabled, label in case_order(args.crossover):
        scenario = "weather_on" if enabled else "weather_off"
        print(f"block {len(report['blocks']) + 1}: {scenario}/{label}", file=sys.stderr, flush=True)
        samples = run_case(adb, apks[label], enabled, args.mode, args.iterations,
                           args.idle_seconds, return_method)
        report["blocks"].append({"scenario": scenario, "variant": label,
                                 "samples": samples, "median": medians(samples)})
        case = report["cases"].setdefault(scenario, {})
        variant = case.setdefault(label, {"samples": []})
        variant["samples"].extend(samples)
        variant["median"] = medians(variant["samples"])
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
