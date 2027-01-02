#!/usr/bin/env bash
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
source_tree="$(cd "${1:?Usage: build-weather-probe.sh CHECKOUT OUTPUT}" && pwd)"
out="${2:?Output directory required}"
mkdir -p "$out"
out="$(cd "$out" && pwd)"
sdk="${ANDROID_HOME:?ANDROID_HOME must point to Android SDK}"
android="${SMOKE_ANDROID_JAR:-$sdk/platforms/android-34/android.jar}"
tools="${SMOKE_BUILD_TOOLS:-$sdk/build-tools/34.0.0}"
main="$source_tree/app/src/main"
java_src="$main/java/com/liquidglasstv/launcher"
mkdir -p "$out/source/perf" "$out/source/ui" "$out/res/drawable-nodpi" "$out/generated" "$out/classes" "$out/dex"
cp "$here/weather-probe/"*.java "$out/source/"
# Copy exact production source and resources from the pinned revision under test.
cp "$java_src/"{WeatherFxView,WeatherFxArt,WeatherFxMotion,WeatherEffectPolicy}.java "$out/source/"
cp "$java_src/perf/"{DeviceProfile,FramePacer}.java "$out/source/perf/"
cp "$java_src/ui/AnimPolicy.java" "$out/source/ui/"
cp "$main/res/drawable-nodpi/"weather_{cloud,fog,storm}_{0,1}.webp "$out/res/drawable-nodpi/"
sha256sum "$out/source/"WeatherFxView.java > "$out/production-view-sha256.txt"
# Identical counter insertion for both exact sources. Counters exist only in
# this synthetic probe and never enter the application APK/performance samples.
python3 - "$out/source/WeatherFxView.java" <<'PY'
from pathlib import Path
import sys
p = Path(sys.argv[1])
s = p.read_text()
for before, mark in [
    ('private void updateTextBounds() {', 'passes'),
    ('private void collectTextBounds(View view, float parentX, float parentY) {', 'visits'),
    ('private final ViewTreeObserver.OnPreDrawListener textLayoutListener = () -> {', 'preDraw'),
    ('@Override public void doFrame(long nanos) {', 'callbacks'),
    ('if (framePacer.shouldDraw(nanos, DeviceProfile.get(getContext()).targetFps())) {', 'updates'),
    ('@Override protected void onDraw(Canvas canvas) {', 'draws'),
]:
    if s.count(before) != 1:
        raise SystemExit(f"Unexpected source for counter {mark}")
    s = s.replace(before, before + f'\n        WeatherProbeCounters.{mark}++;')
p.write_text(s)
PY
"$tools/aapt2" compile --dir "$out/res" -o "$out/resources.zip"
"$tools/aapt2" link -I "$android" --manifest "$here/weather-probe/AndroidManifest.xml" \
    --custom-package com.liquidglasstv.launcher --java "$out/generated" \
    --min-sdk-version 26 --target-sdk-version 34 --version-code 1 --version-name 1 \
    -o "$out/unsigned.apk" "$out/resources.zip"
javac -source 8 -target 8 -classpath "$android" -d "$out/classes" \
    "$out/source/"*.java "$out/source/perf/"*.java "$out/source/ui/"*.java \
    "$out/generated/com/liquidglasstv/launcher/R.java"
(cd "$out/classes" && zip -qr "$out/classes.jar" .)
"$tools/d8" --min-api 26 --lib "$android" --output "$out/dex" "$out/classes.jar"
zip -j "$out/unsigned.apk" "$out/dex/classes.dex"
"$tools/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/test-only.jks" -storepass android -keypass android \
    -alias fixture -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Weather geometry test fixture"
"$tools/apksigner" sign --ks "$out/test-only.jks" --ks-key-alias fixture \
    --ks-pass pass:android --key-pass pass:android --out "$out/fixture.apk" "$out/aligned.apk"
"$tools/apksigner" verify "$out/fixture.apk"
