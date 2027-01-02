#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_JAR:?SDK 34 android.jar}"
: "${BUILD_TOOLS:?build-tools path}"
: "${R8_JAR:?D8 jar}"
: "${ZXING_JAR:?ZXing core 3.5.3}"
A=$(realpath "$ANDROID_JAR"); B=$(realpath "$BUILD_TOOLS"); R=$(realpath "$R8_JAR"); Z=$(realpath "$ZXING_JAR")
test -s build/test-only.jks
mkdir -p build/runtime/classes build/runtime/dex build/runtime/assets
python3 - <<'PY'
from PIL import Image,ImageDraw
im=Image.new('RGB',(320,180),(20,30,50));d=ImageDraw.Draw(im);d.rectangle((25,30,295,150),fill=(104,160,215))
im.save('build/runtime/assets/fixture.png');im.save('build/runtime/assets/fixture.jpg', quality=95, subsampling=0)
PY
"${FFMPEG_BIN:-ffmpeg}" -hide_banner -loglevel error -y -f lavfi -i color=c=royalblue:s=320x180:r=25 -t 8 -c:v libx264 -pix_fmt yuv420p -movflags +faststart build/runtime/assets/fixture.mp4
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -bootclasspath "$A:$B/core-lambda-stubs.jar" -cp "$Z" -d build/runtime/classes $(find test/runtime/src -name '*.java')
java -cp "$R" com.android.tools.r8.D8 --min-api 26 --lib "$A" --output build/runtime/dex $(find build/runtime/classes -name '*.class') "$Z"
"$B/aapt2" link -o build/runtime/base.apk --manifest test/runtime/AndroidManifest.xml -I "$A" -A build/runtime/assets
(cd build/runtime/dex && zip -q ../base.apk classes.dex)
"$B/zipalign" -f 4 build/runtime/base.apk build/runtime/aligned.apk
"$B/apksigner" sign --ks build/test-only.jks --ks-pass pass:local-test-only --key-pass pass:local-test-only --out build/runtime/runtime-test.apk build/runtime/aligned.apk
"$B/apksigner" verify --verbose build/runtime/runtime-test.apk
