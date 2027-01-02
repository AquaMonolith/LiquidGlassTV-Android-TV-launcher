#!/usr/bin/env bash
set -euo pipefail

src="$(cd "${2:-$(dirname "$0")/fixture}" && pwd)"
out="${1:?Usage: build-fixture.sh OUTPUT_DIRECTORY [SOURCE_DIRECTORY]}"
mkdir -p "$out"
out="$(cd "$out" && pwd)"
sdk="${ANDROID_HOME:?ANDROID_HOME must point to Android SDK}"
android="${SMOKE_ANDROID_JAR:-$sdk/platforms/android-34/android.jar}"
tools="${SMOKE_BUILD_TOOLS:-$sdk/build-tools/34.0.0}"

mkdir -p "$out/classes" "$out/dex"
"$tools/aapt2" link -I "$android" --manifest "$src/AndroidManifest.xml" \
    --min-sdk-version 26 --target-sdk-version 34 --version-code "${SMOKE_VERSION_CODE:-1}" --version-name "${SMOKE_VERSION_CODE:-1}" \
    -o "$out/unsigned.apk"
if command -v javac >/dev/null; then
    compiler=(javac)
else
    compiler=(java -m jdk.compiler/com.sun.tools.javac.Main)
fi
"${compiler[@]}" -source 8 -target 8 -classpath "$android" -d "$out/classes" "$src/"*.java
(cd "$out/classes" && zip -qr "$out/classes.jar" .)
"$tools/d8" --min-api 26 --lib "$android" --output "$out/dex" "$out/classes.jar"
zip -j "$out/unsigned.apk" "$out/dex/classes.dex"
"$tools/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
if ! test -s "$out/test-only.jks"; then
    keytool -genkeypair -keystore "$out/test-only.jks" -storepass android -keypass android \
        -alias fixture -keyalg RSA -keysize 2048 -validity 30 -dname "CN=TV smoke fixture"
fi
"$tools/apksigner" sign --ks "$out/test-only.jks" --ks-key-alias fixture \
    --ks-pass pass:android --key-pass pass:android --out "$out/fixture.apk" "$out/aligned.apk"
"$tools/apksigner" verify "$out/fixture.apk"
