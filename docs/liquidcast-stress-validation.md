# LiquidCast long-stress validation (development only)

This workflow exercises the existing offline Miracast diagnostic on a **disposable
Android TV 14 emulator**. It does not open a casting connection, scan a network,
install anything on a real TV, prove audible physical sound, or produce a release.

## Evidence layers

* `generate_long_stress.py` generates an original moving test pattern and quiet
  997 Hz test signal, 30 seconds, 1280×720 / 30 fps AVC constrained baseline, stereo
  AAC-LC / 48 kHz, constant 1 Mbit/s TS to match the real diagnostic's pacer.
  FFprobe counts decoded access units and a separate FFmpeg decode counts exact PCM
  frames (including AAC padding). The TS SHA-256 and expected counts drive both gates.
* `WfdLongStressTest.java` uses the real demux, ADTS and bounded queue classes
  with a deterministic **simulated** decoder and 300 ms PCM sink. It simulates
  24 ms recurring source jitter, 180/220/250 ms source interruptions and 205/100 ms
  decoder-pump gaps. It verifies input sequence, exact PCM model bytes/counts,
  zero model underruns/drops, queue high-water marks and max timing error.
  No Android codec or AudioTrack is used in this layer.
* `stage_long_stress.py` modifies ONLY the disposable runner worktree to replace
  the preview raw resource and instrument the existing diagnostic. All source
  replacement markers must occur exactly once. It injects source-delivery jitter
  and stalls at nominal 5/13/22 s, retaining the original paced source clock.
  It adds 2-second audio/video telemetry and a final partial snapshot on failure.
  No native receiver or production algorithm source change is committed.
* `liquidcast_long_stress.py` goes through the actual launcher/D-pad/diagnostic
  entry. It checks generated fixture provenance, completion, rendered test
  pixels, EOS, **all** expected samples decoded/written/played, no drop/underrun,
  actual frame callback counts, audio timestamp coverage throughout, no codec
  restart, all source stalls observed and queues drained. Bound the maximum
  pre-update audio residual plus maximum video timing error to 100 ms; do not
  hide worst cases in an average. It also checks Back/reopen cleanup after failure.
  Android timestamp/playback-head counters are not the same as audible hardware
  sound or an independent physical lip-sync measurement. The emulator deliberately
  uses `-no-audio`; never claim its result proves actual TV sound.

Run the branch-specific workflow on `prototype/liquidcast-stress-rounds`.
For integrating experiments change the push branch filter to your own test branch.
Scripts never publish APKs, keys or the generated media. The workflow fails
unless BOTH the model and actual runtime gates pass; a model failure does not
prevent collecting the runtime evidence if building/booting remains possible.

The CI-only overlay assumes the existing `OfflineMiracastDiagnostic.Session`
source markers for `audioLoop` / `videoLoop` (pump/sleep), `run` (fixed
`sent*8/1000` source pacer, demux feed and final failure status) and existing
`audio.evidence()` / decoder metric fields. If integration refactors those fields,
the overlay must be adapted explicitly; do not weaken the gate or silently skip
the overlay. The script uses `liquidcast_combined_smoke` for current actual D-pad
entry and read-only emulator focus retries. It does not run other PC/TLS functionality.

The deliberately strict long gate supplements the existing short combined smoke;
it does not replace that smoke or the production/physical-device qualification.
