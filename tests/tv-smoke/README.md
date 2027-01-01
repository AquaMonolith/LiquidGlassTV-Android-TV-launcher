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
python3 tests/tv-smoke/smoke.py \
  --launcher-apk app/build/outputs/apk/debug/app-debug.apk \
  --fixture-apk /tmp/liquidglass-tv-fixture/fixture.apk
```

The smoke first selects HOME through the platform package/role commands. If
the resolver still selects exactly `com.google.android.tvlauncher`, it rechecks
that this is an emulator, disables only that stock launcher for user 0, and
retries selection. Never use this disposable-image test on a physical TV;
SystemUI and all other system components remain enabled. If selection still
fails, a narrower Back-only run is attempted with explicit NOT TESTED notices
and exit status 2; it never counts as passing real HOME or media-return tests.

It refuses to send input unless the operating system reports a focused window
in both WindowManager and InputDispatcher, and rejects an all-black framebuffer.
Exit status 2 indicates an invalid test environment. Exit status 1 indicates an
assertion failure (preserve logcat, screenshot, window and input dumps).

Coverage: Control Center opens and closes with Back/Home; an unrelated
unprivileged fixture UID cannot close it through a forged broadcast; real
settings preview stays transient until OK, Back/Home cancel, focus returns;
Apps grid and the update screen open and close; a genuine test session publishes
title and actions, remote transport controls receive callbacks, UP/RIGHT route
to the panel and selected-app history survives session disappearance. The title
is deliberately a test-only name; no launcher metadata/history is injected.

No signed OTA is installed and no actual TV, firmware or Kinopoisk behavior is
verified by this test. Use independent physical-device verification before release.
