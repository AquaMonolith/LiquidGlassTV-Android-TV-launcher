#!/usr/bin/env python3
"""Real Android TV input smoke; run only on a fresh isolated debug emulator."""
import argparse
import json
import os
from pathlib import Path
import re
import struct
import subprocess as sp
import time
import xml.etree.ElementTree as ET

PKG = "com.liquidglasstv.launcher"
FIXTURE = "com.liquidglasstv.smokefixture"
PREF = "shared_prefs/liquidglasstv_settings.xml"
TITLE = "Smoke Fixture Title"
LISTENER = PKG + "/.system.MediaIslandListener"
PROBE = "com.liquidglasstv.smokeprobe/.SnapshotInstrumentation"
HIERARCHY = "/sdcard/liquidglass-smoke.xml"
PROBE_AVAILABLE = False
PREFER_PROBE = False


class EnvironmentError(RuntimeError):
    """The emulator cannot deliver real input; not evidence of an application regression."""


def adb(*args, input=None):
    return sp.check_output(["adb", *args], input=input, stderr=sp.STDOUT, timeout=45)


def shell(*args):
    return adb("shell", *args).decode(errors="replace").strip()


def cli_hierarchy():
    # A failed uiautomator dump can exit successfully without creating a new
    # file. Never parse the old file: live media redraws may prevent its idle wait.
    adb("shell", "rm", "-f", HIERARCHY)
    status = adb("shell", "uiautomator", "dump", HIERARCHY).decode(errors="replace")
    if "dumped to" not in status.lower() or "error" in status.lower():
        raise EnvironmentError("UiAutomator did not create a fresh hierarchy: " + status.strip())
    return ET.fromstring(adb("exec-out", "cat", HIERARCHY))


def parse_probe_hierarchy(output):
    match = re.search(r"INSTRUMENTATION_RESULT: tree=(<hierarchy>.*?</hierarchy>)",
                      output, re.DOTALL)
    if not match or not re.search(r"(?m)^INSTRUMENTATION_CODE: -1\s*$", output):
        raise EnvironmentError("Fresh hierarchy probe did not return a successful snapshot")
    tree = ET.fromstring(match.group(1))
    if tree.find("node") is None:
        raise EnvironmentError("Fresh hierarchy has no active window")
    return tree


def probe_hierarchy():
    output = shell("am", "instrument", "-w", "-r", PROBE)
    tree = parse_probe_hierarchy(output)
    # Keep the actual fresh tree available to CI's existing evidence collection.
    adb("shell", "sh", "-c", "'cat > " + HIERARCHY + "'", input=ET.tostring(tree, encoding="utf-8"))
    return tree


def dump():
    global PREFER_PROBE
    for _ in range(3):
        try:
            if PREFER_PROBE:
                return probe_hierarchy()
            return cli_hierarchy()
        except (sp.SubprocessError, ET.ParseError, EnvironmentError) as error:
            if PROBE_AVAILABLE and not PREFER_PROBE:
                print("Fresh UiAutomator dump unavailable; using isolated non-idle snapshot:", error, flush=True)
                PREFER_PROBE = True
            time.sleep(.5)
    raise EnvironmentError("Unable to read a fresh Android UI hierarchy")


def parse_focus_evidence(windows, input_state):
    current = re.search(r"(?m)^[ \t]*mCurrentFocus[ \t]*=[ \t]*(.+)", windows)
    match = re.search(r"(?m)^([ \t]*)FocusedWindow(?:s)?:([^\n]*)", input_state)
    focus = ""
    if match:
        # Android 11 and older use singular FocusedWindow, newer releases a per-display list.
        focus = match.group(2).strip()
        base_indent = len(match.group(1).replace("\n", ""))
        for line in input_state[match.end():].splitlines():
            if not line.strip():
                continue
            if len(line) - len(line.lstrip()) <= base_indent:
                break
            focus += "\n" + line.strip()
    return current.group(1).strip() if current else "", focus.strip()


def focus_evidence():
    # On official API 30/34, the windows-only dump excludes display focus.
    return parse_focus_evidence(shell("dumpsys", "window"), shell("dumpsys", "input"))


def wait_input_focus(package=PKG, timeout=40):
    """A focused accessibility View alone does not establish InputDispatcher window focus."""
    end = time.monotonic() + timeout
    current, real = "", ""
    while time.monotonic() < end:
        current, real = focus_evidence()
        if current and current not in ("null", "none") and real and real not in ("null", "none", "<none>"):
            if package in current and package in real:
                return
            # A dialog can use a non-package title. Verify the actual window title reported
            # by InputDispatcher and the focused UI's package, rather than send a blind key.
            window_title = re.search(r"Window\{\S+ u\d+ (.*?)\}", current)
            if window_title and window_title.group(1) and window_title.group(1) in real:
                root = dump()
                if any(n.get("package") == package and n.get("focused") == "true"
                       for n in root.iter("node")):
                    return
        time.sleep(1)
    raise EnvironmentError(f"No actual input focus for {package}: window={current!r}; input={real!r}")


def assert_rendered_pixels(raw):
    """Reject the black framebuffer observed on the broken API 36 TV emulator."""
    if len(raw) < 12:
        raise EnvironmentError("Empty emulator framebuffer")
    width, height, fmt = struct.unpack_from("<III", raw)
    # RGBA_8888 / RGBX_8888 / RGB_888 / RGB_565; newer releases add a data-space header.
    channels = {1: 4, 2: 4, 3: 3, 4: 2}.get(fmt)
    if not channels or not (1 <= width <= 8192 and 1 <= height <= 8192):
        raise EnvironmentError(f"Unknown framebuffer layout {width}x{height}, format {fmt}")
    size = width * height * channels
    if len(raw) < size + 12:
        raise EnvironmentError("Truncated emulator framebuffer")
    pixels = memoryview(raw)[-size:]
    rgb = min(channels, 3)
    # Check every pixel's color bytes, ignoring the opaque alpha in a black RGBA screenshot.
    if not any(any(pixels[i::channels]) for i in range(rgb)):
        raise EnvironmentError("Emulator framebuffer is entirely black; input smoke is invalid")


def check_rendered():
    # Window focus can become available before the emulator presents its first
    # composited frame. Retry the observation, never send keys to a black screen.
    deadline = time.monotonic() + 20
    last = None
    while time.monotonic() < deadline:
        try:
            assert_rendered_pixels(adb("exec-out", "screencap"))
            return
        except EnvironmentError as error:
            last = error
        time.sleep(1)
    raise EnvironmentError(f"Emulator did not render a valid framebuffer: {last}")


def key(code, package=PKG):
    wait_input_focus(package)
    adb("shell", "input", "keyevent", str(code))
    time.sleep(.4)


def all_text(node):
    return " ".join(n.get("text", "") + " " + n.get("content-desc", "") for n in node.iter("node"))


def focused(root):
    return next((n for n in root.iter("node") if n.get("focused") == "true"), None)


def focus_label(root):
    n = focused(root)
    return "" if n is None else n.get("resource-id", "") + " " + all_text(n)


def has_id(root, suffix):
    return any(n.get("resource-id", "").endswith("/" + suffix) for n in root.iter("node"))


def has_desc(root, description):
    return any(n.get("content-desc") == description for n in root.iter("node"))


def wait_for(predicate, message, timeout=30):
    end = time.monotonic() + timeout
    last = None
    while time.monotonic() < end:
        last = dump()
        if predicate(last):
            return last
        time.sleep(.5)
    print("Window/input focus:", focus_evidence(), flush=True)
    if last is not None:
        print(ET.tostring(last, encoding="unicode"), flush=True)
    raise AssertionError(message)


def seek_focus(text, code=20, count=12):
    for _ in range(count):
        root = dump()
        if text in focus_label(root):
            return root
        key(code)
    raise AssertionError("Could not reach focus " + text + ": " + focus_label(dump()))


def read_pref(file, name, default=None):
    try:
        data = ET.fromstring(adb("exec-out", "run-as", PKG, "cat", file))
    except sp.CalledProcessError:
        return default
    node = next((n for n in data if n.get("name") == name), None)
    if node is None:
        return default
    return node.get("value", node.text)


def write_test_preferences():
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "run-as", PKG, "mkdir", "-p", "shared_prefs")
    xml = b"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>
<string name="app_lang">en</string><string name="performance_mode">lite</string><string name="home_layout">cinematic</string>
<boolean name="receiver_install_asked_v1" value="true"/><boolean name="di_permission_prompted_v1" value="true"/>
<boolean name="show_clock" value="true"/><boolean name="show_weather" value="false"/>
<boolean name="show_wifi" value="false"/><boolean name="show_control_panel" value="true"/>
<boolean name="new_year_garland" value="false"/><boolean name="new_year_tree" value="false"/><boolean name="ambient_on" value="false"/>
</map>"""
    adb("shell", "run-as", PKG, "sh", "-c", "'cat > " + PREF + "'", input=xml)
    # Seed only the user's opt-in selection; title/state/history must come from the MediaSession.
    media_xml = ('<?xml version="1.0" encoding="utf-8"?><map><set name="selected_apps">'
                 f'<string>{FIXTURE}</string></set></map>').encode()
    adb("shell", "run-as", PKG, "sh", "-c", "'cat > shared_prefs/local_media_history_v1.xml'", input=media_xml)


def home_resolved():
    return shell("cmd", "package", "resolve-activity", "--brief", "--user", "0",
                 "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")


def try_command(*args):
    try:
        print(shell(*args), flush=True)
    except sp.CalledProcessError as e:
        print(e.output.decode(errors="replace"), flush=True)


def has_resolved_component(result, package):
    return any(line.strip().startswith(package + "/") for line in result.splitlines())


def choose_home():
    # Exercise the platform's real app selection before any emulator-only fallback.
    def select():
        try_command("cmd", "package", "set-home-activity", "--user", "0", PKG + "/.MainActivity")
        if not has_resolved_component(home_resolved(), PKG):
            try_command("cmd", "role", "add-role-holder", "--user", "0", "android.app.role.HOME", PKG)
            try_command("cmd", "package", "set-home-activity", "--user", "0", PKG + "/.MainActivity")
            time.sleep(2)

    select()
    result = home_resolved()
    print("Resolved HOME:", result, flush=True)
    stock = "com.google.android.tvlauncher"
    if has_resolved_component(result, stock):
        # The official TV image can retain its stock HOME despite successful role commands.
        # Only in the disposable emulator, disable this exact competing launcher; never
        # disable SystemUI, other packages, or anything on a physical device.
        if shell("getprop", "ro.kernel.qemu") != "1":
            raise EnvironmentError("Refusing to disable a launcher on a physical device")
        print("Emulator-only HOME fallback: disabling " + stock, flush=True)
        try_command("pm", "disable-user", "--user", "0", stock)
        select()
        result = home_resolved()
        print("Resolved HOME after emulator fallback:", result, flush=True)
    return has_resolved_component(result, PKG)


def home_visible(root):
    return has_id(root, "settingsButton") and not has_id(root, "ccLauncher")


def open_panel():
    seek_focus("settingsButton", code=19, count=7)
    key(23)
    wait_for(lambda x: has_id(x, "ccLauncher"), "Control Center did not open")
    wait_for(lambda x: "ccLauncher" in focus_label(x), "Launcher tile did not receive focus")


def open_settings():
    open_panel()
    key(23)
    wait_for(lambda x: "Home screen layout" in all_text(x) or "Launcher settings" in all_text(x),
             "Launcher Settings did not open")


def preview():
    key(23)
    wait_for(lambda x: "Back" in all_text(x) and "cancel" in all_text(x).lower(),
             "Preview hint not visible")
    key(22)
    assert read_pref(PREF, "show_clock", "true") == "true", "Draft persisted before confirm"
    wait_for(lambda x: not has_id(x, "clock"), "Clock remained visible during hide-clock preview")


def check_preview(default_home):
    open_settings()
    key(22)
    seek_focus("Show clock")
    preview()
    key(4)
    wait_for(lambda x: "Show clock" in focus_label(x), "Back did not restore edited row focus")
    assert read_pref(PREF, "show_clock") == "true", "Cancel changed saved preference"
    preview()
    key(23)
    wait_for(lambda x: "Show clock" in focus_label(x), "OK did not restore edited row focus")
    assert read_pref(PREF, "show_clock") == "false", "Confirm did not save visibility"
    key(23); key(22); key(23)
    wait_for(lambda x: "Show clock" in focus_label(x), "Second OK did not restore focus")
    assert read_pref(PREF, "show_clock") == "true", "Restore failed"
    if default_home:
        preview()
        key(3)
        wait_for(home_visible, "Home did not close the active draft")
        assert read_pref(PREF, "show_clock") == "true", "Home persisted a cancelled draft"
        open_settings(); key(22); seek_focus("Show clock")
    key(21)
    # Apps is farther down in the section list; do not activate any external app.
    seek_focus("Apps", count=10)
    key(22)
    seek_focus("Open all apps", count=5)
    key(23)
    wait_for(lambda x: has_id(x, "appsFilterAll"), "Apps grid did not open")
    key(4)
    wait_for(lambda x: "Open all apps" in all_text(x), "Back did not return to Apps settings")
    if default_home:
        key(3)
        wait_for(home_visible, "Home did not close the settings dialog stack")
    else:
        key(4); key(4)
        wait_for(home_visible, "Back did not return to launcher")
    print("PASS: real settings navigation, transient preview, Back/OK and focus restoration", flush=True)


def screen_region(raw, bounds):
    # Actual screenshot evidence within the dialog scroll viewport, ignoring
    # system/Home background and any button outside the viewport.
    assert_rendered_pixels(raw)
    width, height, fmt = struct.unpack_from("<III", raw)
    channels = {1: 4, 2: 4, 3: 4, 4: 2}[fmt]
    left, top, right, bottom = bounds
    assert 0 <= left < right <= width and 0 <= top < bottom <= height, "Invalid license viewport"
    pixels = memoryview(raw)[-(width * height * channels):]
    return b"".join(pixels[(y * width + left) * channels:(y * width + right) * channels]
                    for y in range(top, bottom))


def byte_difference(a, b):
    assert len(a) == len(b) and a, "Incompatible screenshot crops"
    return sum(x != y for x, y in zip(a, b)) / len(a)


def check_license_notices(default_home):
    open_settings()
    # Initial focus is the selected section in the wide TV layout.
    seek_focus("About", count=12)
    key(22)
    seek_focus("Licenses", count=8)
    key(23)
    def license_focused(root):
        return has_id(root, "licenseNoticeScroll") and "licenseNoticeScroll" in focus_label(root)
    shown = wait_for(lambda x: license_focused(x) and "The Outfit Project Authors" in all_text(x),
                     "Licenses dialog did not show actual local Outfit notice and focus scroll view")
    bounds = view_bounds(shown, "licenseNoticeScroll")
    assert bounds is not None
    before = screen_region(adb("exec-out", "screencap"), bounds)
    key(20)
    wait_for(license_focused, "D-pad Down left the license scroll viewport")
    after = screen_region(adb("exec-out", "screencap"), bounds)
    changed = byte_difference(before, after)
    assert changed > .005, f"D-pad Down did not visibly scroll the license viewport ({changed:.4f})"
    key(19)
    wait_for(license_focused, "D-pad Up left the license scroll viewport")
    restored = screen_region(adb("exec-out", "screencap"), bounds)
    difference = byte_difference(before, restored)
    assert difference < changed * .65, f"D-pad Up did not return toward initial scroll ({difference:.4f} vs {changed:.4f})"
    key(4)
    wait_for(lambda x: not has_id(x, "licenseNoticeScroll") and "Licenses" in focus_label(x),
             "Back from licenses did not restore the exact About row")
    if default_home:
        key(3)
        wait_for(home_visible, "Home did not close About after license dialog")
    else:
        key(4); key(4)
        wait_for(home_visible, "Back did not close About after license dialog")
    print(f"PASS: About Licenses real D-pad scroll Down/Up ({changed:.3f}/{difference:.3f}), Back restored row focus", flush=True)


def check_panel(default_home, fixture_installed):
    open_panel()
    if fixture_installed:
        # This command executes in a separate fixture UID without system permissions.
        result = shell("am", "broadcast", "-n", FIXTURE + "/.HomeBroadcastProbe",
                       "-a", FIXTURE + ".PROBE")
        print(result, flush=True)
        assert re.search(r"result=(1|2)\b", result), "Unprivileged receiver probe did not execute"
        time.sleep(1)
        assert has_id(dump(), "ccLauncher"), "An unprivileged close-dialog broadcast dismissed the panel"
    key(4)
    wait_for(home_visible, "Back did not close Control Center")
    if default_home:
        open_panel()
        key(3)
        wait_for(home_visible, "Real Home key did not close Control Center")
        print("PASS: default HOME launcher opens Control Center, Back and Home close it", flush=True)
    else:
        print("PASS: Control Center opens and Back closes it (not default HOME)", flush=True)


def check_update():
    open_panel()
    key(20)
    seek_focus("ccSound", count=3)
    key(22)
    seek_focus("ccSleep", count=3)
    key(20)
    seek_focus("ccUpdates", count=4)
    key(23)
    wait_for(lambda x: "Software update" in all_text(x), "Software update screen did not open")
    key(4)
    wait_for(home_visible, "Back from update screen did not return to launcher")
    print("PASS: actual update UI opens/closes, no OTA install performed", flush=True)


def has_live_listener(notification_dump):
    # ManagedServices prints approved/enabled components separately from live
    # binders. Check only the live notification listeners section, and user 0.
    section = re.search(r"(?mi)^([ \t]*)Live notification listeners \(\d+\):[ \t]*$", notification_dump)
    if not section:
        return False
    indent = len(section.group(1))
    full = PKG + "/" + PKG + ".system.MediaIslandListener"
    for line in notification_dump[section.end():].splitlines():
        if not line.strip():
            continue
        if len(line) - len(line.lstrip()) <= indent:
            break
        if any("{" + name + "}" in line for name in (LISTENER, full)) and "(user 0)" in line:
            return True
    return False


def require_fixture_selection(stage):
    path = "shared_prefs/local_media_history_v1.xml"
    selected = ET.fromstring(adb("exec-out", "run-as", PKG, "cat", path)).find("./set[@name='selected_apps']")
    if selected is None or {n.text for n in selected.findall("string")} != {FIXTURE}:
        raise EnvironmentError("Unexpected history opt-in at " + stage)
    print("Verified exact fixture history opt-in:", stage, flush=True)


def check_listener_status_in_settings(use_home=True):
    # A live framework binding alone does not establish that the launcher
    # itself recognizes the grant through NotificationManager.
    open_settings()
    key(21)
    seek_focus("Home screen", code=19, count=10)
    key(22)
    for _ in range(28):
        ui = dump()
        label = focus_label(ui)
        if "notification access" in label.lower():
            print("Launcher notification permission UI:", label, flush=True)
            assert "Access enabled" in label, "Launcher does not recognize the granted listener"
            break
        key(20)
    else:
        raise EnvironmentError("Could not reach Dynamic Island permission row")
    if use_home:
        key(3)
    else:
        key(4)
        # On API28 Back from the right content intentionally returns to the
        # left settings section. Close only after that exact intermediate UI.
        intermediate = dump()
        if not home_visible(intermediate):
            assert "Launcher settings" in all_text(intermediate) and "Home screen" in focus_label(intermediate), \
                "Back did not restore settings section focus"
            key(4)
    wait_for(home_visible, "Home or Back did not leave permission status settings")


def view_bounds(root, suffix):
    for node in root.iter("node"):
        if node.get("resource-id", "").endswith("/" + suffix):
            values = [int(n) for n in re.findall(r"\d+", node.get("bounds", ""))]
            if len(values) == 4:
                return values
    return None


def assert_island_geometry(root):
    island = view_bounds(root, "dynamicIsland")
    greeting = view_bounds(root, "greeting")
    assert island is not None, "Island bounds not visible"
    _, _, right, bottom = island
    raw = adb("exec-out", "screencap")
    width, height, _ = struct.unpack_from("<III", raw)
    assert 0 <= island[0] < right <= width and 0 <= island[1] < bottom <= height, "Island clips beyond the screen"
    if greeting is not None:
        overlap = (max(island[0], greeting[0]) < min(right, greeting[2])
                   and max(island[1], greeting[1]) < min(bottom, greeting[3]))
        assert not overlap, "Default home greeting overlaps the island: " + repr((island, greeting))


def save_media_screenshot(name):
    if os.environ.get("RUNNER_TEMP"):
        (Path(os.environ["RUNNER_TEMP"]) / name).write_bytes(adb("exec-out", "screencap", "-p"))


def return_from_fixture(use_home=True):
    if use_home:
        key(3, FIXTURE)
    else:
        # API28 stock resolver cannot be assumed to honor the launcher as
        # HOME. Never label an explicit Activity resume as a Home press.
        wait_input_focus(FIXTURE)
        shell("am", "start", "-W", "-n", PKG + "/.MainActivity")
        wait_input_focus()


def check_app_only_island(use_home=True):
    # Before granting notification access, intentionally launch the opted-in
    # player from the real dock. With no authorized media metadata, only the
    # fact of opening the app may be shown.
    seek_focus("settingsButton", code=19, count=8)
    key(20)
    seek_focus("Open TV smoke player", code=22, count=12)
    key(23)
    wait_input_focus(FIXTURE)
    return_from_fixture(use_home)
    wait_for(lambda x: "Recently opened" in all_text(x) and "TV smoke player" in all_text(x),
             "Selected app opening was not shown without media access")
    seek_focus("settingsButton", code=19, count=8)
    key(20)
    card = wait_for(lambda x: "/dynamicIsland" in focus_label(x), "App-only tile did not get whole-card focus")
    assert TITLE not in all_text(card) and not has_desc(card, "Pause") and not has_desc(card, "Open app"), \
        "App-only fallback showed unauthorized media data or a separate arrow"
    assert_island_geometry(card)
    save_media_screenshot("tv-island-app-only.png")
    key(23)
    wait_input_focus(FIXTURE)
    return_from_fixture(use_home)
    wait_input_focus()
    adb("shell", "am", "force-stop", FIXTURE)
    print("PASS: recently opened whole card, no media inferred, OK returns to app", flush=True)


def fixture_session_state(session_dump, state, title, active=True):
    # Confirm the fixture's own actual framework session, not a title from a
    # stale accessibility tree or another player's state.
    match = re.search(r"(?m)^([ \t]*)LiquidGlassTVSmokeSession\s+" + re.escape(FIXTURE)
                      + r"/[^\n]*$", session_dump)
    if not match:
        return False
    indent = len(match.group(1))
    lines = []
    for line in session_dump[match.end():].splitlines():
        if not line.strip():
            continue
        if len(line) - len(line.lstrip()) <= indent:
            break
        lines.append(line)
    entry = "\n".join(lines)
    return (("active=true" if active else "active=false") in entry and title in entry
            and re.search(r"\bstate=(?:[A-Z_]+\()?" + str(state) + r"(?:\)|,|\s)", entry) is not None)


def wait_fixture_state(state, title, active=True):
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        if fixture_session_state(shell("dumpsys", "media_session"), state, title, active):
            return
        time.sleep(.5)
    raise AssertionError("Fixture real MediaSession did not reach expected playback state/title")


def check_media(use_home=True):
    if shell("getprop", "ro.kernel.qemu") != "1":
        raise EnvironmentError("Refusing to grant a listener on a physical device")
    require_fixture_selection("before notification grant")
    check_app_only_island(use_home)
    try_command("cmd", "notification", "allow_listener", LISTENER)
    # API 34 can bind the granted listener immediately while the deprecated
    # Settings.Secure string remains stale. Require a live framework binding.
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        if has_live_listener(shell("dumpsys", "notification")):
            print("Notification listener: live system binding for user 0", flush=True)
            break
        time.sleep(1)
    else:
        raise EnvironmentError("Notification listener did not establish a live system binding")
    require_fixture_selection("after notification grant")
    check_listener_status_in_settings(use_home)
    shell("am", "start", "-W", "-n", FIXTURE + "/.PlayerActivity")
    wait_input_focus(FIXTURE)
    check_rendered()
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        session = shell("dumpsys", "media_session")
        if FIXTURE in session and TITLE in session:
            break
        time.sleep(1)
    else:
        raise EnvironmentError("Fixture foreground service did not publish a real MediaSession")
    # Require the selected-app opt-in still present before the actual playback test.
    require_fixture_selection("before " + ("Home" if use_home else "explicit Activity return"))
    return_from_fixture(use_home)
    wait_input_focus()
    print("Fixture session after " + ("Home" if use_home else "explicit Activity return") + ":", shell("dumpsys", "media_session"), flush=True)
    wait_for(lambda x: TITLE in all_text(x) and has_desc(x, "Pause"),
             "Actual media data/controls did not appear after return to launcher")
    wait_fixture_state(3, TITLE)
    # Verify a real title, duration, all three reported transport actions,
    # full-capsule focus and no separate open-arrow button.
    media = wait_for(lambda x: TITLE in all_text(x) and has_desc(x, "Previous track")
                     and has_desc(x, "Next track") and re.search(r"\d+:\d+ / 2:00", all_text(x)),
                     "Media title, real timeline or reported skip actions missing")
    assert not has_desc(media, "Open app"), "Separate arrow action was not removed"
    # Panel ↓ island ↓ dock, dock ↑ island ↑ panel.
    seek_focus("settingsButton", code=19, count=8)
    key(20)
    card = wait_for(lambda x: "/dynamicIsland" in focus_label(x), "Down from panel did not focus whole island")
    assert_island_geometry(card)
    save_media_screenshot("tv-island-focused.png")
    key(20)
    wait_for(lambda x: "dockItem" in focus_label(x) or "All apps" in focus_label(x),
             "Down from media did not focus dock")
    key(19)
    wait_for(lambda x: "/dynamicIsland" in focus_label(x), "Up from dock did not focus whole island")
    key(23)
    wait_for(lambda x: "Pause" in focus_label(x) and "/dynamicIsland" not in focused(x).get("resource-id", ""),
             "OK on capsule did not enter real playback controls")
    save_media_screenshot("tv-island-controls.png")
    key(23)
    wait_for(lambda x: has_desc(x, "Play"), "Media toggle did not pause the real fixture session")
    wait_fixture_state(2, TITLE)
    key(23)
    wait_for(lambda x: has_desc(x, "Pause"), "Media toggle did not resume the real fixture session")
    wait_fixture_state(3, TITLE)
    key(22)
    wait_for(lambda x: "Next track" in focus_label(x), "Right did not reach next track control")
    key(23)
    wait_for(lambda x: "Smoke Fixture Other Track" in all_text(x), "Next did not switch genuine media metadata")
    wait_fixture_state(3, "Smoke Fixture Other Track")
    key(21)
    key(21)
    wait_for(lambda x: "Previous track" in focus_label(x), "Left did not reach previous track control")
    key(23)
    wait_for(lambda x: TITLE in all_text(x), "Previous did not switch genuine media metadata")
    wait_fixture_state(3, TITLE)
    key(4)
    wait_for(lambda x: "/dynamicIsland" in focus_label(x), "Back from controls did not restore whole capsule focus")
    key(19)
    wait_for(lambda x: "settingsButton" in focus_label(x), "Up from whole island did not focus panel")
    key(20)
    wait_for(lambda x: "/dynamicIsland" in focus_label(x), "Down from panel did not restore whole capsule focus")
    key(22)
    wait_for(lambda x: "settingsButton" in focus_label(x), "Right from whole island did not focus panel")
    key(20); key(23); key(22); key(22)
    wait_for(lambda x: "settingsButton" in focus_label(x), "Right from last transport button did not focus panel")
    # Destroy the real framework session. Only actual metadata captured by the launcher
    # should remain in the selected-app history; there must be no active playback buttons.
    adb("shell", "am", "force-stop", FIXTURE)
    wait_for(lambda x: TITLE in all_text(x) and "Last media" in all_text(x)
             and not has_desc(x, "Pause") and not has_desc(x, "Play"),
             "Selected media history did not survive the real session's disappearance")
    key(20)
    history = wait_for(lambda x: "/dynamicIsland" in focus_label(x), "Whole history tile could not receive focus")
    assert not has_desc(history, "Return to app"), "History still exposes a separate open arrow"
    assert_island_geometry(history)
    save_media_screenshot("tv-island-history.png")
    key(23)
    wait_input_focus(FIXTURE)
    print("PASS: whole island, real timeline and skip/play callbacks, Back/Up/Right routes, history OK opens app", flush=True)


def check_delayed_title_history(use_home=True):
    # Normal test ended after actually opening this opted-in package from its
    # history tile. Now exercise two short real sessions that provide the title
    # only after PAUSED (no positive resume point), plus a mismatching item.
    return_from_fixture(use_home)
    wait_input_focus()
    adb("shell", "am", "force-stop", FIXTURE)
    for mode, expected in (("zero", "Smoke Late Zero"), ("unknown", "Smoke Late Unknown"),
                           ("brief", "Smoke Brief Paused"), ("conflict", "Smoke Brief Paused"),
                           ("display", "Smoke Real Title"), ("generic", "Smoke Real Title"),
                           ("none", "Smoke Terminal NONE"), ("null", "Smoke Terminal Null"),
                           ("none-detached", "Smoke Terminal Detached"),
                           ("none-conflict", "Smoke Terminal Detached"),
                           ("none-missing", "Smoke Terminal Detached"),
                           ("terminal-only", "Smoke Terminal Detached"),
                           ("sparse-seed", "Smoke Sparse Paused"),
                           ("sparse-paused", "Smoke Sparse Paused"),
                           ("sparse-detached", "Smoke Sparse Paused")):
        shell("am", "start", "-W", "-n", FIXTURE + "/.PlayerActivity", "--es", "late_mode", mode)
        wait_input_focus(FIXTURE)
        if mode == "brief":
            wait_fixture_state(2, "Smoke Brief Paused")
        elif mode in ("display", "generic"):
            # Framework's summary favors DISPLAY_TITLE; launcher must distinguish the
            # real TITLE in display mode and never save the app-label-only generic mode.
            wait_fixture_state(2, "TV smoke player")
        elif mode == "sparse-seed":
            wait_fixture_state(3, expected)
        elif mode.startswith("none") or mode == "null" or mode.startswith("sparse"):
            wait_fixture_state(3, "TV smoke player")
        elif mode == "terminal-only":
            wait_fixture_state(0, "Smoke Unobserved Terminal")
        return_from_fixture(use_home)
        wait_input_focus()
        # The service emits real delayed metadata and releases the session itself.
        time.sleep(3)
        deadline = time.monotonic() + 10
        while time.monotonic() < deadline:
            if "LiquidGlassTVSmokeSession " + FIXTURE not in shell("dumpsys", "media_session"):
                break
            time.sleep(.5)
        else:
            raise AssertionError("Late-title fixture did not release its real media session")
        result = wait_for(lambda x: expected in all_text(x) and "Last media" in all_text(x)
                          and not has_desc(x, "Play") and not has_desc(x, "Pause"),
                          "Late title history not preserved or conflicting item replaced real history: " + mode)
        island = next(n for n in result.iter("node") if n.get("resource-id", "").endswith("/dynamicIsland"))
        saved = json.loads(read_pref("shared_prefs/local_media_history_v1.xml", "last") or "{}")
        assert saved.get("package") == FIXTURE and saved.get("title") == expected, \
            "Late title was not saved as genuine history"
        if mode == "sparse-seed":
            assert saved.get("position", -1) > 0 and saved.get("duration") == 120000 and saved.get("artwork"), \
                "The initial same-title fixture must seed real progress/duration/artwork"
        else:
            assert "Position" not in all_text(island) and not re.search(r"\d+:\d+ /", all_text(island)), \
                "Unknown/zero terminal position must not be invented as progress"
            assert saved.get("position") == -1, "Late title was not saved as title-only history"
            if mode.startswith("none") or mode in ("null", "terminal-only") or mode.startswith("sparse"):
                assert saved.get("duration") == -1 and not saved.get("artwork"), \
                    "A title-only sample must not borrow a timeline or artwork, even for the same title"
        adb("shell", "am", "force-stop", FIXTURE)
    print("PASS: delayed/brief paused titles, current sparse PAUSED, terminal NONE/null title-only, detached callback, conflicting/missing IDs and new-token reuse rejected", flush=True)


def check_notification_token_discovery(use_home=True):
    # A real selected-media token only advertised by a notification, not active
    # in MediaSessionManager. The same token later publishes real video metadata.
    shell("am", "start", "-W", "-n", FIXTURE + "/.PlayerActivity", "--es", "late_mode", "notification-only")
    wait_input_focus(FIXTURE)
    return_from_fixture(use_home)
    wait_input_focus()
    wait_fixture_state(3, "Smoke Notification Video", active=False)
    media = wait_for(lambda x: "Smoke Notification Video" in all_text(x) and has_desc(x, "Pause")
                     and re.search(r"\d+:\d+ / 2:00", all_text(x)),
                     "Selected notification-token-only real video title/timeline missing")
    assert "NOT MEDIA METADATA" not in all_text(media), "Notification text was mistaken for real media metadata"
    adb("shell", "am", "force-stop", FIXTURE)
    wait_for(lambda x: "Smoke Notification Video" in all_text(x) and "Last media" in all_text(x)
             and not has_desc(x, "Pause"), "Notification-token video history was lost")
    print("PASS: same-token MediaStyle publication exposes real video metadata from an inactive session, not notification text", flush=True)


CATALOG_FIXTURE = "com.liquidglasstv.catalogfixture"


def open_catalog_grid():
    seek_focus("settingsButton", code=19, count=8)
    key(20)
    seek_focus("All apps", code=22, count=18)
    key(23)
    wait_for(lambda x: has_id(x, "appsFilterAll"), "All apps did not open")


def check_catalog_refresh(fixture_apk, update_apk):
    """Observe actual installed activities in an already running launcher on a disposable emulator."""
    launcher_pid = shell("pidof", PKG)
    assert launcher_pid, "Launcher was not running"
    open_catalog_grid()
    wait_for(lambda x: has_id(x, "appsGrid") and "000 Catalog v1" not in all_text(x),
             "Fresh fixture was unexpectedly visible before installation")
    adb("install", fixture_apk)
    first = wait_for(lambda x: has_id(x, "appsGrid") and "000 Catalog v1" in all_text(x),
                     "Installing a launchable activity did not refresh the open app grid")
    assert "000 Catalog non-launchable" not in all_text(first), "Non-launchable activity leaked into the grid"
    adb("install", "-r", update_apk)
    wait_for(lambda x: has_id(x, "appsGrid") and "000 Catalog v2" in all_text(x)
             and "000 Catalog v1" not in all_text(x),
             "Replacing the same package did not refresh its visible identity")
    adb("uninstall", CATALOG_FIXTURE)
    wait_for(lambda x: has_id(x, "appsGrid") and "000 Catalog v2" not in all_text(x),
             "Uninstalling the package did not remove the tile")
    key(4)
    wait_for(home_visible, "Back did not close the refreshed app grid")
    assert shell("pidof", PKG) == launcher_pid, "Launcher process restarted during install/update/remove"

    # A user can also install from another app while the HOME task is in the background.
    shell("am", "start", "-W", "-n", FIXTURE + "/.PlayerActivity")
    wait_input_focus(FIXTURE)
    adb("install", fixture_apk)
    key(3, FIXTURE)
    wait_input_focus()
    adb("shell", "am", "force-stop", FIXTURE)
    open_catalog_grid()
    wait_for(lambda x: has_id(x, "appsGrid") and "000 Catalog v1" in all_text(x),
             "Installing while backgrounded did not reconcile the grid on HOME")
    assert shell("pidof", PKG) == launcher_pid, "HOME reconciliation restarted the launcher"
    adb("uninstall", CATALOG_FIXTURE)
    wait_for(lambda x: has_id(x, "appsGrid") and "000 Catalog v1" not in all_text(x),
             "Background-install fixture did not disappear from the refreshed grid")
    key(4)
    wait_for(home_visible, "Back did not restore HOME after catalog smoke")
    print("PASS: live catalog install, replace, remove, no-launch-intent exclusion and background install/Home, same launcher PID", flush=True)


def main():
    global PROBE_AVAILABLE
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--launcher-apk", required=True)
    parser.add_argument("--fixture-apk")
    parser.add_argument("--probe-apk", help="Isolated non-idle hierarchy instrumentation APK")
    parser.add_argument("--catalog-fixture-apk", help="Disposable launchable app, not installed before catalog test")
    parser.add_argument("--catalog-update-apk", help="Same fixture package upgraded with a different label")
    parser.add_argument("--explicit-media-resume", action="store_true",
                        help="Media-only Android 9 runtime smoke, explicit Activity return; no HOME claim")
    args = parser.parse_args()
    if shell("getprop", "ro.kernel.qemu") != "1":
        raise EnvironmentError("Refusing to alter a physical device: test requires a disposable emulator")
    api = shell("getprop", "ro.build.version.sdk")
    print("Android SDK:", api, flush=True)
    if args.explicit_media_resume and (api != "28" or not args.fixture_apk or not args.probe_apk):
        raise EnvironmentError("Explicit media resume requires disposable Android 9, media fixture and hierarchy probe")
    adb("install", "-r", args.launcher_apk)
    if args.fixture_apk:
        adb("install", "-r", args.fixture_apk)
    if args.probe_apk:
        adb("install", "-r", args.probe_apk)
        PROBE_AVAILABLE = True
    write_test_preferences()
    if args.explicit_media_resume:
        print("Android 9: explicit Activity return; system HOME NOT TESTED", flush=True)
        shell("am", "start", "-W", "-n", PKG + "/.MainActivity")
        wait_input_focus()
        check_rendered()
        wait_for(lambda x: has_id(x, "clock") and has_id(x, "settingsButton"), "Launcher home did not load")
        check_media(False)
        check_delayed_title_history(False)
        check_notification_token_discovery(False)
        print("PASS: Android 9 real media listener, metadata, controls and history with explicit Activity return; no system HOME claim", flush=True)
        return
    default_home = choose_home()
    if not default_home:
        print("NOT TESTED: default HOME; running basic panel, Back and preview only", flush=True)
    shell("am", "start", "-W", "-n", PKG + "/.MainActivity")
    wait_input_focus()
    check_rendered()
    wait_for(lambda x: has_id(x, "clock") and has_id(x, "settingsButton"), "Launcher home did not load")
    check_panel(default_home, bool(args.fixture_apk))
    check_preview(default_home)
    check_license_notices(default_home)
    check_update()
    if args.catalog_fixture_apk and args.catalog_update_apk and args.fixture_apk and default_home:
        check_catalog_refresh(args.catalog_fixture_apk, args.catalog_update_apk)
    if args.fixture_apk and default_home:
        check_media()
        check_delayed_title_history()
        check_notification_token_discovery()
    elif args.fixture_apk:
        print("NOT TESTED: media return via real Home; image refused default HOME", flush=True)
    if not default_home:
        raise EnvironmentError("Basic smoke completed, but real HOME/media coverage remains unverified")


if __name__ == "__main__":
    try:
        main()
    except EnvironmentError as error:
        print("EMULATOR ENVIRONMENT BLOCKED:", error, flush=True)
        raise SystemExit(2)
