#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build
: "${ZXING_JAR:?set ZXing core 3.5.3 jar path}"
python3 - <<'PY'
from PIL import Image,ImageDraw
im=Image.new('RGB',(320,180),(20,30,50));d=ImageDraw.Draw(im);d.rectangle((25,30,295,150),fill=(104,160,215));d.text((40,80),'LGT transport fixture',fill=(0,0,0));im.save('build/fixture.png');im.save('build/fixture.jpg')
PY
ffmpeg -hide_banner -loglevel error -y -f lavfi -i color=c=royalblue:s=320x180:r=25 -t 1 -c:v libx264 -pix_fmt yuv420p -movflags +faststart build/fixture.mp4
if [ ! -f build/fixture.p12 ]; then keytool -genkeypair -alias local -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA -dname 'CN=LGT fixture' -validity 1 -storetype PKCS12 -keystore build/fixture.p12 -storepass local-test;fi
java -m jdk.compiler/com.sun.tools.javac.Main -d build src/com/liquidglasstv/localcast/CastProtocol.java test/Fixture.java
PYTHONDONTWRITEBYTECODE=1 python3 test/check.py
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$ZXING_JAR" -d build test/QrFixture.java
java -cp "build:$ZXING_JAR" QrFixture
