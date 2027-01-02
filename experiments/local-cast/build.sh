#!/usr/bin/env bash
# Build test-only APK; no production signing keys may be supplied.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?set Android SDK 34 android.jar path}"
: "${BUILD_TOOLS:?set Android build-tools directory}"
: "${R8_JAR:?set Android R8 jar path}"
: "${ZXING_JAR:?set ZXing core 3.5.3 jar path}"
A=$(realpath "$ANDROID_JAR"); B=$(realpath "$BUILD_TOOLS"); R=$(realpath "$R8_JAR"); Z=$(realpath "$ZXING_JAR")
echo "8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82  $Z" | sha256sum -c -
mkdir -p build/classes build/dex
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -bootclasspath "$A:$B/core-lambda-stubs.jar" -cp "$Z" -d build/classes $(find src -name '*.java')
java -cp "$R" com.android.tools.r8.D8 --min-api 26 --lib "$A" --output build/dex $(find build/classes -name '*.class') "$Z"
"$B/aapt2" compile --dir res -o build/res.zip
"$B/aapt2" link -o build/base.apk --manifest AndroidManifest.xml -I "$A" -A assets build/res.zip
(cd build/dex && zip -q ../base.apk classes.dex)
"$B/zipalign" -f 4 build/base.apk build/aligned.apk
if [ ! -f build/test-only.jks ]; then
  keytool -genkeypair -alias local-test -keyalg RSA -keysize 2048 -dname 'CN=LiquidGlassTV Local Cast Test' -validity 3650 -keystore build/test-only.jks -storepass local-test-only -keypass local-test-only
fi
"$B/apksigner" sign --ks build/test-only.jks --ks-pass pass:local-test-only --key-pass pass:local-test-only --out LGT-Local-Cast-0.2-dev.apk build/aligned.apk
"$B/apksigner" verify --verbose --print-certs LGT-Local-Cast-0.2-dev.apk
"$B/aapt" dump badging LGT-Local-Cast-0.2-dev.apk | head -15
sha256sum LGT-Local-Cast-0.2-dev.apk
