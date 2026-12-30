#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
TOOLS="${BUILD_TOOLS:-$SDK/build-tools/34.0.0}"
KEYSTORE="${KEYSTORE:-$ROOT/gospodin.jks}"
KEYALIAS="${KEYALIAS:-gospodin}"
KEYPASS="${KEYPASS:-android}"

# Use the same Gradle build as CI, including version metadata and BuildConfig.
export ANDROID_HOME="$SDK"
(cd "$ROOT" && bash ./gradlew :app:assembleRelease --no-daemon)

APK="$ROOT/app/build/outputs/apk/release/app-release-unsigned.apk"
if [ ! -f "$APK" ]; then
  echo "Gradle did not produce $APK" >&2
  exit 1
fi

APKSIGNER="$TOOLS/apksigner"
[ -f "$APKSIGNER" ] || APKSIGNER="$TOOLS/apksigner.bat"
"$APKSIGNER" sign --ks "$KEYSTORE" \
  --ks-key-alias "$KEYALIAS" \
  --ks-pass "pass:$KEYPASS" \
  --key-pass "pass:$KEYPASS" \
  --out "$ROOT/LiquidGlassTV.apk" \
  "$APK"
"$APKSIGNER" verify "$ROOT/LiquidGlassTV.apk"

echo "Built $ROOT/LiquidGlassTV.apk"
