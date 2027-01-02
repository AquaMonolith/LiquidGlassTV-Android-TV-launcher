# Android TV smoke (isolated debug emulator)

This diagnostic uses real Android D-pad input, window focus, views and a separate,
test-only APK with an actual framework MediaSession. It never uses a production
signing key, publishes a release or changes a physical TV.

On a **fresh, disposable official Android TV emulator** (prefer API 30 or 34;
API 36 can be attempted if its compositor and SystemUI are healthy), install the
Android 34 SDK and build-tools 34.0.0, then run:

```sh
./gradlew :app:assembleDebug --no-daemon
python3 -m unittest discover -s tests/tv-smoke -p 'test_*.py'
bash tests/tv-smoke/build-fixture.sh /tmp/liquidglass-tv-fixture
bash tests/tv-smoke/build-fixture.sh /tmp/liquidglass-tv-probe tests/tv-smoke/probe
python3 tests/tv-smoke/smoke.py \
  --launcher-apk app/build/outputs/apk/debug/app-debug.apk \
  --fixture-apk /tmp/liquidglass-tv-fixture/fixture.apk \
  --probe-apk /tmp/liquidglass-tv-probe/fixture.apk
```

The smoke first selects HOME through the platform package/role commands. If
the resolver still selects exactly `com.google.android.tvlauncher`, it rechecks
that this is an emulator, disables only that stock launcher for user 0, and
retries selection. Never use this disposable-image test on a physical TV;
SystemUI and all other system components remain enabled. If selection still
fails, a narrower Back-only run is attempted with explicit NOT TESTED notices
and exit status 2; it never counts as passing real HOME or media-return tests.

On Android TV 14, the live elapsed timeline can keep UiAutomator from reaching
its one-second idle window. The smoke deletes the old XML before every normal
dump and uses a separate self-targeted instrumentation APK for a fresh active
window snapshot if the normal tool times out. That probe never starts or stops
the launcher or media fixture; actual D-pad input, window focus and callback
assertions remain mandatory.

It refuses to send input unless the operating system reports a focused window
in both WindowManager and InputDispatcher, and rejects an all-black framebuffer.
Exit status 2 indicates an invalid test environment. Exit status 1 indicates an
assertion failure (preserve logcat, screenshot, window and input dumps).

Coverage: Control Center opens and closes with Back/Home; an unrelated
unprivileged fixture UID cannot close it through a forged broadcast; real
settings preview stays transient until OK, Back/Home cancel, focus returns;
Apps grid and the update screen open and close; a genuine test session publishes
title and actual elapsed/total timeline; whole-card focus and OK in app-only/history,
remote previous/next/play/pause callbacks, Back to card, UP/RIGHT to panel,
no arrow, no overlap with the default greeting; selected-app history survives
session disappearance. CI preserves separate active/history/app-only screenshots. The title
is deliberately a test-only name; no launcher metadata/history is injected.

No signed OTA is installed and no actual TV, firmware or Kinopoisk behavior is
verified by this test. Use independent physical-device verification before release.

## Android TV 9 media-only smoke (explicit Activity return)

The API 28 official TV image may keep the stock launcher as its default HOME.
The media-only route below does **not** assign or press system HOME. It
explicitly resumes the launcher Activity, grants notification access on the
fresh disposable emulator, and tests the real listener binding, selected
MediaSession metadata, remote controls, title-only history and notification
token discovery. The isolated ADB crypto test remains a separate prerequisite.

```sh
python3 tests/tv-smoke/smoke.py --explicit-media-resume \
  --launcher-apk app/build/outputs/apk/debug/app-debug.apk \
  --fixture-apk "$RUNNER_TEMP/fixture/fixture.apk" \
  --probe-apk "$RUNNER_TEMP/probe/fixture.apk"
```

A pass proves the media workflow with explicit Activity return on API 28,
not native HOME behavior or physical Xiaomi compatibility.

## Signed OTA smoke (manual, isolated CI)

Use a fresh official API 30 Android TV emulator. Build the candidate source with
temporary versionName **0.13.24** and versionCode **215**, sign locally with the
existing official production signing configuration, and do not upload this
low-version test APK or signing material. Restore the build version afterwards.
The target must still be the latest published **0.13.25/216**. Download the
official helper from its published release:

```sh
curl -fL 'https://github.com/AquaMonolith/LiquidGlassTV-Android-TV-launcher/releases/download/updater-2/LiquidGlassTV_Update_2.apk' -o "$RUNNER_TEMP/official-helper.apk"
python3 tests/tv-smoke/ota_smoke.py \
  --launcher-apk "$RUNNER_TEMP/signed-ota-source.apk" \
  --helper-apk "$RUNNER_TEMP/official-helper.apk"
```

The test validates the exact package names, source/companion versions and pinned
production certificate, provisions unknown-sources only for the helper on the
verified disposable emulator, declines optional first-run prompts via D-pad,
and opens the actual Control Center update UI. No run-as or direct update APK
installation is used. It requires independently observed helper foreground,
Android's native confirmation UI, target version code/name and automatic return
to the updated launcher without an explicit shell launch. The app itself must
discover, download, verify and install the real published update. No change to
GitHub latest, trust pins, or release metadata is needed. The unknown-sources
permission UI itself is not covered; physical hardware remains unverified.

### ADB runtime fixture

Build the isolated test-only APK (it compiles the exact production LegacyAdb and policy source):

```sh
bash tests/tv-smoke/build-adb-probe.sh "$RUNNER_TEMP/adb-probe"
python3 tests/tv-smoke/adb_runtime_smoke.py --adb-probe-apk "$RUNNER_TEMP/adb-probe/fixture.apk"
```

Run on disposable Android emulators, ideally API 28/30/34, to exercise the actual Android RSA provider, RSA challenge response, public-key format, stream handling, and refusal of an unauthenticated peer. The fixture binds an ephemeral loopback port and does not connect to real adbd or change any packages.

After the normal launcher TV smoke, an optional real paired endpoint test opens the phone settings UI, decodes the rendered QR screenshot, and calls the actual web API from a separate instrumentation UID. It confirms token authentication, unknown-device read-only inventory, rejected connect/prepare operations, and ending the session. Requires OpenCV for QR decoding on the runner.

```sh
python3 -m pip install opencv-python-headless
python3 tests/tv-smoke/adb_runtime_smoke.py --adb-probe-apk "$RUNNER_TEMP/adb-probe/fixture.apk" --pairing --hierarchy-probe
```

The pairing probe sends only negative mutation requests to an unsupported emulator. It does not enable debugging or connect to a real ADB daemon. The real authorized legacy connection on the exact Xiaomi profile still requires physical-device validation.

For CI, prefer the real QR test on a fresh emulator before the long playback/navigation smoke, rather than after hundreds of UI snapshots. Pass the debug launcher and hierarchy fixture APK; the subsequent regular smoke can reinstall/reset its own standard preferences.

```sh
python3 tests/tv-smoke/adb_runtime_smoke.py --adb-probe-apk "$RUNNER_TEMP/adb-probe/fixture.apk" --pairing \
  --launcher-apk app/build/outputs/apk/debug/app-debug.apk \
  --hierarchy-probe-apk "$RUNNER_TEMP/probe/fixture.apk"
```

Actual consent still comes from the visible TV UI. After clicking Launcher only, the test decodes fresh screenshots directly instead of requiring a transient accessibility root; endpoint checks remain unchanged. No QR token is read from private app state.
