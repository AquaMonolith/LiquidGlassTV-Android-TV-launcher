"""Exercise the TV's real focused views; intended for an isolated debug emulator only."""
import re
import subprocess as sp
import time
import xml.etree.ElementTree as ET

PKG = 'com.liquidglasstv.launcher'
PREF = 'shared_prefs/liquidglasstv_settings.xml'


def adb(*args, input=None):
    return sp.check_output(['adb', *args], input=input, stderr=sp.STDOUT, timeout=45)


def key(code):
    adb('shell', 'input', 'keyevent', str(code))
    time.sleep(.35)


def dump():
    for _ in range(3):
        try:
            adb('shell', 'uiautomator', 'dump', '/sdcard/liquidglass-smoke.xml')
            return ET.fromstring(adb('exec-out', 'cat', '/sdcard/liquidglass-smoke.xml'))
        except (sp.SubprocessError, ET.ParseError):
            time.sleep(.5)
    raise AssertionError('Could not read real UI hierarchy')


def all_text(node):
    return ' '.join(n.get('text', '') + ' ' + n.get('content-desc', '') for n in node.iter('node'))


def focused(root):
    return next((n for n in root.iter('node') if n.get('focused') == 'true'), None)


def focus_label(root):
    n = focused(root)
    return '' if n is None else n.get('resource-id', '') + ' ' + all_text(n)


def wait_for(predicate, message):
    last = None
    for _ in range(8):
        last = dump()
        if predicate(last):
            return last
        time.sleep(.5)
    print(ET.tostring(last, encoding='unicode'))
    raise AssertionError(message)


def has_id(root, suffix):
    return any(n.get('resource-id', '').endswith('/' + suffix) for n in root.iter('node'))


def seek_focus(text, code=20, count=12):
    for _ in range(count):
        root = dump()
        if text in focus_label(root):
            return root
        key(code)
    raise AssertionError('Could not reach focus ' + text + ': ' + focus_label(dump()))


def read_clock():
    data = ET.fromstring(adb('exec-out', 'run-as', PKG, 'cat', PREF))
    return next((n.get('value') for n in data if n.get('name') == 'show_clock'), 'true')


def preview():
    key(23)
    wait_for(lambda x: 'Back' in all_text(x) and 'cancel' in all_text(x).lower(), 'Preview hint not visible')
    key(22)
    assert read_clock() == 'true', 'Draft was persisted before confirm'
    wait_for(lambda x: not has_id(x, 'clock'), 'Clock is still visible during the hide-clock preview')


def open_control_center():
    # Use the same D-pad selection as a television user; MENU may be intercepted by the OS.
    seek_focus('settingsButton', code=19, count=5)
    key(23)
    wait_for(lambda x: has_id(x, 'ccLauncher'), 'Control Center did not open')


def open_settings():
    open_control_center()
    wait_for(lambda x: 'ccLauncher' in focus_label(x), 'Launcher tile not focused')
    key(23)
    wait_for(lambda x: 'Home screen layout' in all_text(x) or 'Launcher settings' in all_text(x), 'Settings not opened')


# Isolated test data only: skip unrelated receiver/notification prompts, ensure English and low motion.
adb('shell', 'am', 'force-stop', PKG)
adb('shell', 'run-as', PKG, 'mkdir', '-p', 'shared_prefs')
xml = b'''<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>
<string name="app_lang">en</string><string name="performance_mode">lite</string><boolean name="receiver_install_asked_v1" value="true"/><boolean name="di_permission_prompted_v1" value="true"/><boolean name="show_clock" value="true"/><boolean name="show_weather" value="false"/><boolean name="new_year_garland" value="false"/><boolean name="new_year_tree" value="false"/><boolean name="ambient_on" value="false"/></map>'''
adb('shell', 'run-as', PKG, 'sh', '-c', "'cat > " + PREF + "'", input=xml)
# This is a throwaway GitHub Actions emulator, never a user's TV.
# The Google TV home package overrides the preferred activity on this image.
adb('shell', 'pm', 'disable-user', '--user', '0', 'com.google.android.tvlauncher')
try:
    print(adb('shell', 'cmd', 'role', 'add-role-holder', '--user', '0',
              'android.app.role.HOME', PKG).decode())
except sp.CalledProcessError as e:
    print(e.output.decode())
print(adb('shell', 'cmd', 'package', 'set-home-activity', '--user', '0',
          PKG+'/.MainActivity').decode())
resolved = adb('shell', 'cmd', 'package', 'resolve-activity', '--brief', '--user', '0',
               '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME').decode()
print('Resolved HOME:', resolved)
assert PKG in resolved, 'Test emulator has not selected LiquidGlassTV as HOME'
adb('shell', 'am', 'start', '-W', '-n', PKG+'/.MainActivity')
wait_for(lambda x: has_id(x, 'clock') and has_id(x, 'settingsButton'), 'Launcher home did not load')
open_settings()
key(22)
seek_focus('Show clock')
preview()
key(4)
wait_for(lambda x: 'Show clock' in focus_label(x), 'Back did not restore the edited row focus')
assert read_clock() == 'true', 'Cancel changed saved preference'
preview()
key(23)
wait_for(lambda x: 'Show clock' in focus_label(x), 'OK did not restore the edited row focus')
assert read_clock() == 'false', 'Confirm did not save changed clock visibility'
# Restore original setting via the same remote flow.
key(23); key(22); key(23)
wait_for(lambda x: 'Show clock' in focus_label(x), 'Second confirmation did not restore focus')
assert read_clock() == 'true', 'Restore failed'
print('PASS: remote opens home settings, draft remains transient, Back cancels, OK persists, focus returns')
key(21)
seek_focus('Apps', count=8)
key(22)
seek_focus('Open all apps', count=5)
key(23)
wait_for(lambda x: has_id(x, 'appsFilterAll'), 'Apps grid did not open')
key(4)
wait_for(lambda x: 'Open all apps' in all_text(x), 'Back did not return to apps settings')
print('PASS: settings navigation reaches apps grid and Back returns to settings')
key(3)
wait_for(lambda x: has_id(x, 'settingsButton') and not has_id(x, 'appsFilterAll'), 'Home did not close the settings and apps dialogs')
print('PASS: Home closes dialogs')
open_control_center()
root = wait_for(lambda x: has_id(x, 'ccUpdates'), 'Update tile missing from panel')
# Tap solely to open the software-update view, whose content and return path are under test.
n = next(n for n in root.iter('node') if n.get('resource-id', '').endswith('/ccUpdates'))
coords = list(map(int, re.findall(r'\d+', n.get('bounds', ''))))
assert len(coords) == 4
adb('shell', 'input', 'tap', str((coords[0]+coords[2])//2), str((coords[1]+coords[3])//2))
wait_for(lambda x: 'Software update' in all_text(x), 'Software update screen did not open')
key(4)
wait_for(lambda x: has_id(x, 'settingsButton'), 'Back did not return to home from software update')
print('PASS: update view opens and closes; signed OTA install not performed')
