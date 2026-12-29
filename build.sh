#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="$ROOT/build"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
TOOLS="${BUILD_TOOLS:-$SDK/build-tools/34.0.0}"
PLATFORM="${SDK}/platforms/android-34/android.jar"
KEYSTORE="${KEYSTORE:-$ROOT/gospodin.jks}"
KEYALIAS="${KEYALIAS:-gospodin}"
KEYPASS="${KEYPASS:-android}"

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$TOOLS/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$OUT/compiled.zip"
ASSETS_ARG=()
if [ -d "$ROOT/app/src/main/assets" ]; then ASSETS_ARG=(-A "$ROOT/app/src/main/assets"); fi
"$TOOLS/aapt2" link \
  -I "$PLATFORM" \
  --auto-add-overlay \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -R "$OUT/compiled.zip" \
  "${ASSETS_ARG[@]}" \
  -o "$OUT/gen/base.apk" \
  --java "$OUT/gen"

find "$ROOT/app/src/main/java" "$OUT/gen" -name '*.java' -print0 | \
  xargs -0 javac -encoding UTF-8 -source 8 -target 8 \
  -cp "$PLATFORM" \
  -d "$OUT/classes"

(cd "$OUT/classes" && jar cf "$OUT/classes.jar" com)
D8="$TOOLS/d8"
[ -f "$D8" ] || D8="$TOOLS/d8.bat"
"$D8" --min-api 28 --output "$OUT/dex" "$OUT/classes.jar"

python3 - "$OUT/gen/base.apk" "$OUT/dex/classes.dex" "$OUT/base.apk" <<'PY'
import sys, zipfile
out, dex, dst = sys.argv[1:4]
with zipfile.ZipFile(out, 'r') as zin, zipfile.ZipFile(dst, 'w') as zout:
    for item in zin.infolist():
        zout.writestr(item, zin.read(item.filename))
    zout.write(dex, 'classes.dex')
PY

"$TOOLS/zipalign" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"
APKSIGNER="$TOOLS/apksigner"
[ -f "$APKSIGNER" ] || APKSIGNER="$TOOLS/apksigner.bat"
"$APKSIGNER" sign --ks "$KEYSTORE" \
  --ks-key-alias "$KEYALIAS" \
  --ks-pass "pass:$KEYPASS" \
  --key-pass "pass:$KEYPASS" \
  --out "$ROOT/LiquidGlassTV.apk" \
  "$OUT/aligned.apk"

echo "Built $ROOT/LiquidGlassTV.apk"
