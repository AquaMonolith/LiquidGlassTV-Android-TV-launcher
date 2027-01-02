#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="${1:?Usage: build-adb-probe.sh OUTPUT_DIRECTORY}"
mkdir -p "$out"
out="$(cd "$out" && pwd)"
mkdir -p "$out/source"
cp "$here/adb-probe/"* "$out/source/"
# Compile the exact production protocol and policy into a separate test-only APK.
cp "$here/../../app/src/main/java/com/liquidglasstv/launcher/web/"{LegacyAdb,AdbOptimizerPolicy}.java "$out/source/"
bash "$here/build-fixture.sh" "$out" "$out/source"
