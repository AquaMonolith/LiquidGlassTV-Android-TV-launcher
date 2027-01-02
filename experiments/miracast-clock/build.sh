#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to API34 android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android build tools directory}"
mkdir -p build/classes build/dex
"$BUILD_TOOLS/aapt2" compile --dir res -o build/flat.zip
"$BUILD_TOOLS/aapt2" link --manifest AndroidManifest.xml -I "$ANDROID_JAR" -A assets -o build/resources.apk build/flat.zip
find src -name '*.java' -print > build/sources.txt
java -m jdk.compiler/com.sun.tools.javac.Main -g -source 8 -target 8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
if [[ -n "${D8_JAR:-}" ]]; then
  java -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 26 --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')
else
  "$BUILD_TOOLS/d8" --min-api 26 --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')
fi
cp build/resources.apk build/receiver-unsigned.apk
(cd build/dex && zip -q -0 ../receiver-unsigned.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 build/receiver-unsigned.apk build/receiver-aligned.apk
if [[ ! -f build/debug.jks ]]; then keytool -genkeypair -keystore build/debug.jks -storepass android -keypass android -alias debug -dname "CN=LiquidGlassTV Receiver prototype" -keyalg RSA -keysize 2048 -validity 365 >/dev/null 2>&1; fi
"$BUILD_TOOLS/apksigner" sign --ks build/debug.jks --ks-pass pass:android --key-pass pass:android --ks-key-alias debug --out build/liquidglasstv-receiver-debug.apk build/receiver-aligned.apk
"$BUILD_TOOLS/apksigner" verify --verbose build/liquidglasstv-receiver-debug.apk
