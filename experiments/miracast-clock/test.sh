#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/host
ffmpeg -v error -y -f lavfi -i testsrc2=s=1280x720:r=30 -t 1.1 -c:v libx264 -profile:v baseline -preset ultrafast -g 15 -an -f mpegts build/test.ts
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -d build/host src/com/liquidglasstv/receiver/WfdSession.java src/com/liquidglasstv/receiver/WfdDemux.java tests/WfdHostTest.java src/com/liquidglasstv/receiver/WfdDiagnostic.java tests/WfdDiagnosticTest.java src/com/liquidglasstv/receiver/AacAdts.java tests/WfdAvTest.java src/com/liquidglasstv/receiver/PlayoutClock.java src/com/liquidglasstv/receiver/PcmPlayoutQueue.java src/com/liquidglasstv/receiver/EncodedInputQueue.java tests/WfdTimingTest.java
java -cp build/host com.liquidglasstv.receiver.WfdHostTest build/test.ts build/test.h264
java -cp build/host com.liquidglasstv.receiver.WfdDiagnosticTest
ffmpeg -v error -xerror -f h264 -i build/test.h264 -f null -
echo "PASS extracted stream decoded by FFmpeg"

# Exact packaged original A/V fixture exercises both paths over local TCP and UDP.
java -cp build/host com.liquidglasstv.receiver.WfdAvTest res/raw/wfd_selftest.ts build/test-av.h264 build/test-av.aac
ffmpeg -v error -xerror -f h264 -i build/test-av.h264 -f null -
ffmpeg -v error -xerror -f aac -i build/test-av.aac -f s16le -acodec pcm_s16le -y build/extracted.pcm
ffmpeg -v error -xerror -i res/raw/wfd_selftest.ts -map 0:a:0 -f s16le -acodec pcm_s16le -y build/reference.pcm
cmp build/extracted.pcm build/reference.pcm
echo "PASS extracted AAC decodes to bit-identical PCM ($(wc -c < build/extracted.pcm) bytes)"

java -cp build/host com.liquidglasstv.receiver.WfdTimingTest res/raw/wfd_selftest.ts
