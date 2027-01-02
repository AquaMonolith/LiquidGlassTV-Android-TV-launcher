#!/usr/bin/env bash
set -euo pipefail
src="$(cd "$(dirname "$0")/liquidcast-video-runtime" && pwd)"
out="${1:?fixture build directory}"
mkdir -p "$out/classes" "$out/dex" "$out/assets"
out="$(cd "$out" && pwd)"
: "${ANDROID_HOME:?SDK}"
: "${DEBUG_KEYSTORE:?ephemeral test key}"
A="$ANDROID_HOME/platforms/android-34/android.jar"
B="$ANDROID_HOME/build-tools/34.0.0"
python3 - "$out" <<'PY'
from pathlib import Path
from PIL import Image,ImageDraw
import os,subprocess,sys
out=Path(sys.argv[1])
ffmpeg=os.environ.get('FFMPEG_BIN','ffmpeg')
for w,h in ((1920,1080),(3840,2160)):
    # Our own deterministic quadrants and native two-pixel luma detail target.
    im=Image.new('RGB',(w,h),(235,25,25))
    d=ImageDraw.Draw(im)
    d.rectangle((w//2,0,w-1,h//2-1),fill=(25,235,25))
    d.rectangle((0,h//2,w//2-1,h-1),fill=(25,25,235))
    d.rectangle((w//2,h//2,w-1,h-1),fill=(220,220,25))
    for k in range(32):
        color=(255,255,255) if k%2 else (0,0,0)
        x=w//2-32+k*2
        d.rectangle((x,h//2-32,x+1,h//2+31),fill=color)
    png=out/f'pattern-{w}x{h}.png';im.save(png)
    for fps in (30,60):
        dest=out/'assets'/f'video-{w}x{h}-{fps}.ts'
        # A time-dependent marker plus fixed color/detail fields proves actual video, not a title.
        marker=f"drawbox=x=12:y=12:w=96:h=96:color=white:thickness=fill:enable='lt(mod(n,{fps}),{fps//2})'"
        subprocess.run([ffmpeg,'-hide_banner','-loglevel','error','-y','-threads','2','-loop','1','-framerate',str(fps),'-i',str(png),'-vf',marker,
            '-frames:v',str(fps*3),'-an','-c:v','libx264','-preset','ultrafast','-tune','zerolatency','-crf','12','-threads','2','-pix_fmt','yuv420p',
            '-g',str(fps),'-keyint_min',str(fps),'-sc_threshold','0','-bf','0','-x264-params','repeat-headers=1:aud=1',
            '-f','mpegts',str(dest)],check=True)
        assert 0<dest.stat().st_size<12_000_000 and dest.stat().st_size%188==0,dest
        print(f'PASS original synthetic fixture {w}x{h}@{fps} {fps*3} frames {dest.stat().st_size} bytes')
    png.unlink()
PY
javac -source 8 -target 8 -bootclasspath "$A:$B/core-lambda-stubs.jar" -d "$out/classes" "$src/RuntimeVideo.java"
"$B/d8" --min-api 26 --lib "$A" --output "$out/dex" $(find "$out/classes" -name '*.class')
"$B/aapt2" link -o "$out/base.apk" --manifest "$src/AndroidManifest.xml" -I "$A" -A "$out/assets"
(cd "$out/dex" && zip -q ../base.apk classes.dex)
"$B/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
"$B/apksigner" sign --ks "$DEBUG_KEYSTORE" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$out/fixture.apk" "$out/aligned.apk"
"$B/apksigner" verify --verbose "$out/fixture.apk"
