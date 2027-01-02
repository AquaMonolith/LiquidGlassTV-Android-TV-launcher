# LiquidCast — development-only built-in casting center

The launcher owns the UI, not an external receiver APK. This is **not a receiver release**.

`./gradlew :app:assembleDebug -PliquidCastPreview=true --no-daemon`

The flag defaults to false; release configuration cannot enable it with this property.
When explicitly enabled in development, both the Control Center cast tile and
Settings → General → LiquidCast open the same in-app screen. The cast tile is
available even without Wi-Fi Direct so the screen can explain capability status.
The existing third-party startup prompt, prefetch, deferred install and launch
route are not used in the preview. The normal build retains its prior behavior.

Four independent modes are listed in the combined developer preview:

* **AirPlay** — native reception and screen mirroring are not verified.
* **Miracast** — Wi-Fi Direct presence is only a hardware indication; the device
  cannot be marked ready based on it. Firmware/system native discovery remains
  a separate gate.
* **Photos and videos by QR** — a different, own transport, not AirPlay or video
  mirroring. Receiver module integration and physical Safari/TV validation are
  still pending; no test site or APK is published.
* **File transfer from PC** — separate experimental pinned TLS receiver. Its
  native Android runtime is tested; physical cross-device LAN testing remains pending.

Unverified modes are informational text, not fake launch/connect buttons. An
explicitly ready in-process receiver adapter can later supply its own native
session UI through `LiquidCastCapabilities.Receiver` (`isReady`, `open`).
The enum registry is copied at creation; unavailable modes, adapter exceptions
and readiness changes fail closed. The only registered receiver adapter is the
independent PC development test, never native AirPlay/Miracast/phone readiness.
The Miracast offline diagnostic callback adds a clearly-labelled local decoder
test without declaring receive readiness.
The adapter contract does not establish any transport capability or permission,
and must not be implemented by redirecting users to an unrelated APK.

The scoped branch workflow builds flag-off and flag-on debug APKs, checks both
actual remote entry points with input/window evidence in disposable Android TV 14,
verifies the two distinct developer actions and no legacy package/download,
and captures only safe UI screenshots before PC connection. No APK, key or
PC pairing screenshot is uploaded. Tests use an explicit activity entry, not
default HOME or any native AirPlay/Miracast session. See [the combined preview](liquidcast-combined-preview.md).

Do not merge or release this experimental branch as casting support without
verified in-app adapters and separate real-device tests and authorization.

## Embedded offline Miracast diagnostic

This independent module integrates the already-tested 0.4.2-dev **offline decoder
path** from native receiver source commit `245e8d75a231d87c97c0f68ec12bcc5f5e79d61068f7244017a16dc8c1f76753`
(source archive SHA256 `bdd73a4788af3558f5661d1d91e03dab78ff75cd5a128abf6e15069be9e5a3be`).
The namespace-only copies of AAC/PTS/queues/PES demux retain the verified code;
the extracted native AVC decoder now accepts a Surface and callback, without
an Activity or networking. Licenses and original synthetic pattern/tone are
retained. Native Wi-Fi discovery, RTSP, RTP sockets, AirPlay and external
receiver packages are not registered or started. A local test is not a Ready
Miracast capability and never alters that status.

Both `debug` without the property and `release` even with the property compile
only a no-op provider; decoder sources, fixture and licenses are included only
in opt-in debug. The offline module itself adds no manifest Activity or new
permission, system setting, signing material, or release workflow. The
diagnostic opens a launcher-owned full-screen Dialog over the existing cast
center. Start requires an explicit user action and available Surface. Back,
Stop, Home/pause, destruction, surface loss and audio-focus loss cancel the
worker; worker finally releases both codecs and AudioTrack, and a UI-thread
session guard blocks overlapping diagnostics until cleanup completes. No real
network activity, location, third-party app, or phone connection involved.
The standalone hardware discovery gate (firmware WFD role/privileged permission)
remains unchanged.

CI asserts the fixture and classes are absent from flag-off/release APKs,
re-runs the 327 host timing checks, and opens the diagnostic in the actual
launcher Control Center UI. Real Android TV 14 runtime must report at least
60 video releases, 96,000 PCM frames with one AAC and one AVC codec start,
and actual colored Surface pixels; then check active Back and reacquisition.
No APK/key upload, no main change, no version bump, no stable release.
