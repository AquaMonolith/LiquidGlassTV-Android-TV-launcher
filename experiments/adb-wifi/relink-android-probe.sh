#!/usr/bin/env bash
# Build two disposable fixtures using the same user-controlled test key.
# The second contains an actual source substitution, not binary rewriting.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="${1:?Usage: relink-android-probe.sh EMPTY_OUTPUT_DIR [PINNED_DEPS]}"
mkdir -p "$out"
out="$(realpath "$out")"
test -z "$(ls -A "$out")"
deps="${2:-$out/deps}"
mkdir -p "$deps"
deps="$(realpath "$deps")"
export PROBE_SIGNING_KEYSTORE="$out/user-fixture-signing.jks"
keytool -genkeypair -keystore "$PROBE_SIGNING_KEYSTORE" -storepass android -keypass android -alias fixture \
  -keyalg RSA -keysize 2048 -validity 30 -dname "CN=User controlled disposable ADB probe"
# The baseline build downloads/checks pinned dependencies and makes a normal fixture.
bash "$here/build-android-probe.sh" "$out/original" "$deps"
bash "$here/prepare-spake-source.sh" "$deps/spake.tar.gz" "$out/edited"
export SPAKE_SOURCE_TREE="$out/edited/spake2-java-3.0.0"
python3 - "$SPAKE_SOURCE_TREE" <<'PY'
from pathlib import Path
import sys
p=next((Path(sys.argv[1])/'java/src/main/java').rglob('Spake2Context.java'))
s=p.read_text()
i=s.rfind('}')
assert i!=-1
# Innocuous API addition used only to prove the modified library ran.
p.write_text(s[:i]+'    public static String lgtRelinkExercise() { return "LGT_RELINK_EXERCISE"; }\n'+s[i:])
PY
bash "$here/build-android-probe.sh" "$out/relinked" "$deps"
unset SPAKE_SOURCE_TREE
# Compare actual certificate fingerprints, not just names or exit status.
tools="${SMOKE_BUILD_TOOLS:-${ANDROID_HOME:?}/build-tools/34.0.0}"
for kind in original relinked; do
  "$tools/apksigner" verify --print-certs "$out/$kind/fixture.apk" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' > "$out/$kind/signer.sha256"
  grep -Eq '^[a-f0-9]{64}$' "$out/$kind/signer.sha256"
done
cmp "$out/original/signer.sha256" "$out/relinked/signer.sha256"
! cmp -s "$out/original/fixture.apk" "$out/relinked/fixture.apk"
echo 'PASS: two different APKs built from source under the same recipient-controlled disposable signing key.'
echo 'Runtime replacement still needs installing both on an official disposable API34 emulator.'
