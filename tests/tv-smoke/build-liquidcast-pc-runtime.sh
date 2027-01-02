#!/usr/bin/env bash
set -euo pipefail
src="$(cd "$(dirname "$0")/liquidcast-pc-runtime" && pwd)"
out="${1:?fixture build directory}"
mkdir -p "$out/classes" "$out/dex" "$out/assets"
out="$(cd "$out" && pwd)"
: "${ANDROID_HOME:?SDK}"
: "${ZXING_JAR:?verified 3.5.3}"
: "${R8_JAR:?verified D8 8.3.37}"
: "${DEBUG_KEYSTORE:?ephemeral debug keystore from build}"
A="$ANDROID_HOME/platforms/android-34/android.jar"
B="$ANDROID_HOME/build-tools/34.0.0"
echo "8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82  $ZXING_JAR" | sha256sum -c -
echo "900dfbc649519969fc5a4c7520d6b7355338e565fa1249874e0190b8d61b1199  $R8_JAR" | sha256sum -c -
python3 - "$out/assets" <<'PY'
from pathlib import Path
from PIL import Image,ImageDraw
import sys
d=Path(sys.argv[1]);im=Image.new('RGB',(320,180),(20,30,50));ImageDraw.Draw(im).rectangle((25,30,295,150),fill=(104,160,215));im.save(d/'fixture.png')
PY
"${FFMPEG_BIN:-ffmpeg}" -hide_banner -loglevel error -y -f lavfi -i color=c=royalblue:s=320x180:r=25 -t 8 -c:v libx264 -pix_fmt yuv420p -movflags +faststart "$out/assets/fixture.mp4"
javac -source 8 -target 8 -bootclasspath "$A:$B/core-lambda-stubs.jar" -cp "$ZXING_JAR" -d "$out/classes" "$src/RuntimePc.java"
java -cp "$R8_JAR" com.android.tools.r8.D8 --min-api 26 --lib "$A" --output "$out/dex" $(find "$out/classes" -name '*.class') "$ZXING_JAR"
"$B/aapt2" link -o "$out/base.apk" --manifest "$src/AndroidManifest.xml" -I "$A" -A "$out/assets"
(cd "$out/dex" && zip -q ../base.apk classes.dex)
"$B/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
"$B/apksigner" sign --ks "$DEBUG_KEYSTORE" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$out/fixture.apk" "$out/aligned.apk"
"$B/apksigner" verify --verbose "$out/fixture.apk"
