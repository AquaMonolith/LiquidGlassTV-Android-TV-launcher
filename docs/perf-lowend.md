# Low-end Android TV performance follow-up

Baseline: LiquidGlassTV 0.14.1 (build 221), commit
`25d7c869b599cb62d7f16c613d36c37f9a9d52f25b91f6283a97bf09f153f77e`.

## Audit and narrow optimization

The seasonal effects are optional but 0.14.1 unconditionally creates both views on cold startup,
including decoding their photographs and shared atlases and generating the tinsel and glow
bitmaps. Hiding a freshly constructed view does not undo that allocation. The new lazy layer
policy creates only enabled decorations; settings previews that enable a decoration allocate it
on demand and reuse the instance on subsequent toggles. Existing attached/background
animation checks, effect timing, focus, draw order, imagery and placement are retained. The
layers are intentionally retained after their first activation to avoid repeated decoding during
a settings preview; this is a cold-start memory saving, not a guarantee of reclaiming memory
immediately after a live toggle.

When both decorations are off on initial launch, the following bitmap pixel allocations can be
avoided. Calculated from the actual resource dimensions and ARGB_8888 pixel format (not
measured process PSS, allocator overhead, or GPU texture size):

| Bitmap | Dimensions | Pixel bytes |
|---|---:|---:|
| Garland | 1672 × 202 | 1,350,976 |
| Tree | 496 × 800 | 1,587,200 |
| LED atlas | 320 × 224 | 286,720 |
| Ornaments | 640 × 128 | 327,680 |
| Gifts | 640 × 316 | 808,960 |
| Generated tinsel | 372 × 600 | 892,800 |
| Ten generated glows | 28 × 28 × 10 | 31,360 |
| **Total** | | **5,285,696 (~5.04 MiB)** |

When decorations are enabled, the original reflection construction on each layout repeatedly
calls Bitmap.getPixel() for each valid texel of each lamp's 28 × 28 masked reflection. The
batched raster now reads each distinct sampled row once, with a scratch row bounded by the
photo width (at most 6,688 bytes for these photos), and reuses the 784-pixel output buffer.
Android creates a separate immutable bitmap for each lamp as before. No full photo is copied.

The unit reference tests count accesses for **all 85 real lamp anchors**, using the actual
photo dimensions at 1280 × 720, 1920 × 1080 and compact geometry. They compare every output
ARGB int against the original per-pixel loop using deterministic varied color/alpha inputs.
An independent host run also passed with the two photographs decoded to RGBA pixels.
All three geometry scales yielded 52,352 point reads in the reference versus 2,379 bulk row
reads in the new code (95.5% fewer bitmap-read invocations). This is an observed operation
count from the equivalent raster test, **not** a measured 95.5% device-time reduction.
The two draw passes also reuse one intensity calculation: 85 instead of 170 lamp
cosines per combined redraw when every lamp is visible. The star pulse is unchanged.

Other audit notes: wallpaper loading is already asynchronous with a byte-budgeted cache;
the catalog now reuses presentation on unchanged HOME returns. Graphics modes are explicit
user choices and were not altered, even on low-memory hardware. Further tuning of the weather
view's tree traversal on pre-draw and root layout/focus callbacks should wait for real trace
measurements rather than changing the approved interface based on assumptions.

## Repeatable disposable-emulator benchmark

Build a debug APK from the baseline commit and one from the candidate. Start a **fresh,
isolated, booted official Android TV API 28 emulator** with identical resolution, density,
CPU/memory and animation scale for both builds. A low-memory/2-core AVD is a reasonable
stress case, not an actual Mi TV Stick. The script refuses physical-device serials, requires
QEMU/ranchu or goldfish/TV/API28 markers, explicit confirmation and no installed launcher.
It changes only the disposable emulator's launcher install, its test preferences and
default HOME selection. It does not tune system settings or disable other applications.
Do not run it against a real TV or a non-disposable emulator.

```sh
python3 tests/tv-smoke/perf_compare.py --serial emulator-5554 --disposable-emulator \
  --baseline-apk /path/to/0.14.1-debug.apk --candidate-apk /path/to/candidate-debug.apk \
  --mode lite --iterations 5 --idle-seconds 8 > lowend-report.json
```

The two test scenarios use unchanged lite graphics settings, weather hidden, and seasonal
decorations respectively off/on. Each build has fresh app state, a discarded warm-up, then
repeated cold starts (`am start -W` TotalTime), a verified warm return from TV Settings with the
same launcher PID, a settled idle sample, and process PSS and `gfxinfo` statistics.
If permitted, the script reads process CPU ticks per second from `/proc/PID/stat`; missing
metrics remain null. The host roundtrip to window focus includes ADB/polling overhead, not
first-pixel or animation latency. Preserve full samples and medians; do not compare a
missing metric or a changed emulator environment as if they were real performance gains.

The current cloud executor lacks a local Android TV emulator/ADB/KVM; the comparison
script's guards, parsers and unit tests were exercised, but the live benchmark and
physical-device startup, frame time, CPU and PSS remain unmeasured. Use GitHub TV emulator
CI and then validate on a real low-end TV before making device-performance claims.

### Dedicated CI benchmark (exact 0.14.1 release vs PR29)

The separate branch `perf/api28-comparison` adds a push-only workflow
(`.github/workflows/perf-api28-comparison.yml`). It has read-only repository access,
no release signing/publishing, no external device connection and no global Android tuning.
It builds both exact source revisions as debug APKs on the same runner, verifies the
64-character checkout hashes, and uses one fresh two-core/1536 MiB API28 Android TV
emulator with software graphics. This constrained setup is not a real Mi TV Stick.

The comparison pins published 0.14.1
`0ee27ea1da973efb06d0d152c7129de91ebd878da1dcb497323027c3ee61602d`
and draft PR29
`f6f1c69a7e36f3095793c47636db4937c3490dafc84aeb29d36e948c0770c51b`.
It runs the off/start-on version blocks in the original order, then reverses the entire
order (`--crossover`). Each block has a new app installation, discarded initial launch,
and three samples. There are six measured trials per build per festive scenario, 24
in all. Before timing, a fresh install of each exact build tries the supported platform HOME
selector, polls the actual resolver, and verifies a real launcher start. Both installs are
removed before the measured blocks. If either resolver does not select LiquidGlassTV
(Android TV 9 can retain stock HOME despite the preferred-activity command), the entire
comparison uniformly uses explicit activity resume from TV Settings instead. The report
then sets `home_metric_available` false and `home_focus_roundtrip_ms` null for all samples.
The distinctly named `activity_resume_focus_roundtrip_ms` includes the explicit start
command and window-focus polling; it is not HOME latency. Any launcher start, focus, or
same-PID failure still fails the benchmark; no stock application is disabled.
It checks the fixture settings after
startup and suppresses scheduled update checks for the short test through identical fresh
app preferences—not by changing the network. Every sample is logged as it completes.
The artifact `api28-perf-comparison` contains raw blocks, medians, exact revision and APK
hashes, the AVD configuration, host/device traits and diagnostic logs. A missing metric
or unsuccessful run is not evidence of improvement. Compare block dispersion before
interpreting the aggregate medians; the fresh process start is not a whole-device boot,
and debug builds, emulated GPU and host load limit absolute timing comparability.
