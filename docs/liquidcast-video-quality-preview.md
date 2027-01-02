# LiquidCast high-resolution runtime proof (development only)

This is a test of the existing target `WfdDemux` and `VideoDecoder` classes, not an AirPlay/Miracast network connection, not a release and not a test of audio or A/V synchronization.

* CI creates its own color quadrant, 2-pixel luma bar and time-dependent marker pictures. FFmpeg encodes exact three-second AVC/MPEG-TS fixtures at 1920×1080 and 3840×2160, 30 and 60 fps. All fixture assets reside only in a separate disposable instrumentation APK.
* The instrumentation runs in the exact signed-for-test preview target process. It selects only an exact profile actually offered by a known fixture, accepted by the existing SDK probe and active physical display mode. UHD is explicitly **skipped** on a 1080p display even if a decoder advertises UHD support.
* The actual target demux must return the expected complete ordered PES access units and timestamps. Its actual target decoder feeds a native-sized SurfaceView. A test-only render observer, on a dedicated callback looper, records MediaCodec's real frame-rendered events before the first pump, without changing decode/render scheduling.
* Actual MediaCodec output crop dimensions must equal the offered profile. PixelCopy of the native surface must match four original color quadrants and the 2-pixel stripe pattern (at least 28 transitions and 28/32 correct bars). This is separate evidence from declared dimensions.
* Real-time proof requires all expected source frames scheduled, zero reported decoder drops, one codec start, at least 90% actual frame timestamps, and lower-bound observed FPS at least 90% of offered cadence. Report both real callback count and lower-bound cadence. Android may omit callbacks; insufficient observations are **not** a pass. A timestamp callback is evidence of rendering, not evidence that a physical HDMI television displayed the frame.
* No confidential material, audio, external network traffic, receiver service, user package installation, production release, test APK publication, or production signing key is needed. A private GitHub Actions runner creates and discards both APKs and its ephemeral test signer.

CI only runs on `prototype/liquidcast-video-quality-rounds`. A successful local high-resolution run would establish this synthetic decode path under its exact emulator conditions, not a guarantee of native 4K casting or loss-free audiovisual playback on a Xiaomi.

## Round 7 — codec configuration and copy reduction

The follow-up retains the same frame and pixel gates. On Android API 29+ an exact-format, non-secure/non-tunneled hardware accelerated decoder is preferred where the SDK reports one; otherwise use the standard exact-format selector. Frame rate is explicit, operating-rate/realtime priority are hints, and low-latency is requested only if the decoder declares the API 30 feature. A single fallback re-creates the **unstarted** codec with the same exact format if optional hints are rejected. No performance is inferred from those hints.

AVC scanning inspects headers without copying large slice NALs (only bounded SPS/PPS copies). The host test exercises a 1 MB IDR and exact CSD bytes. Visible output crop must match the negotiated profile exactly; coded dimensions may include bounded alignment padding, never an unexplained smaller or stretched frame.

CI runs the same proof on the official TV1080p hardware profile and additionally on the official TV4K profile **only if avdmanager lists it**. Each actual mode is read from Display.Mode, not fabricated via wm override. Unsupported or unavailable UHD is printed as a skip. The full actual decode status remains separate from the SDK report and from stable release readiness.
