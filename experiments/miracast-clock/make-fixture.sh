#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p res/raw
ffmpeg -v error -y -f lavfi -i testsrc2=s=1280x720:r=30 -f lavfi -i sine=frequency=440:sample_rate=48000 -t 3 -vf format=yuv420p -af volume=0.2 -c:v libx264 -profile:v baseline -level:v 3.1 -preset ultrafast -b:v 400k -maxrate 650k -bufsize 800k -g 30 -c:a aac -profile:a aac_low -b:a 96k -ac 2 -ar 48000 -muxrate 1000000 -f mpegts res/raw/wfd_selftest.ts
