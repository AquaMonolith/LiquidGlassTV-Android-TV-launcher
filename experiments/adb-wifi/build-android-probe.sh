#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="${1:?Usage: build-android-probe.sh OUT [DIRECTORY_WITH_PINNED_DEPS]}"
mkdir -p "$out"
out="$(cd "$out" && pwd)"
deps="${2:-$out/deps}"
mkdir -p "$deps"
deps="$(cd "$deps" && pwd)"
fetch(){
  local file="$1" digest="$2" url="$3"
  test -s "$deps/$file" || curl -fsSL --retry 2 --max-time 60 "$url" -o "$deps/$file"
  printf '%s  %s\n' "$digest" "$deps/$file" | sha256sum -c -
}
fetch conscrypt-android.aar ac0f6c1b6ae6625603b8f68bb1dd5b9120115d97f2428e98679bf97c3e520551 https://repo.maven.apache.org/maven2/org/conscrypt/conscrypt-android/2.10.0/conscrypt-android-2.10.0.aar
fetch spake.tar.gz fdd42db8e4945b4e1bbba41691ae469010961a94d3ce36869552b1a75415bdab https://codeload.github.com/MuntashirAkon/spake2-java/tar.gz/refs/tags/3.0.0
fetch junit.jar 8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3 https://repo.maven.apache.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar
fetch hamcrest.jar 66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9 https://repo.maven.apache.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
tar -xzf "$deps/spake.tar.gz"
cp -R spake2-java-3.0.0/java/src/main/java spake-safe
python3 - <<'PY'
from pathlib import Path
root=Path("spake-safe")
count=0
for p in root.rglob("*.java"):
    lines=p.read_text().splitlines(keepends=True)
    kept=[line for line in lines if "System.out.printf(" not in line and "System.out.println(" not in line]
    count+=len(lines)-len(kept);p.write_text("".join(kept))
assert count==6
for p in root.rglob("*.java"):
    assert not any(token in p.read_text() for token in ("System.out","System.err","printStackTrace"))
PY
unzip -q "$deps/conscrypt-android.aar" -d conscrypt
mkdir -p classes dex assets lib
for role in client server; do
 keytool -genkeypair -storetype PKCS12 -keystore "assets/$role.p12" -storepass testpass -keypass testpass \
    -alias fixture -keyalg RSA -keysize 2048 -validity 1 -dname "CN=Disposable ADB $role"
done
cp -R conscrypt/jni/* lib/
sdk="${ANDROID_HOME:?ANDROID_HOME required}"
android="${SMOKE_ANDROID_JAR:-$sdk/platforms/android-34/android.jar}"
tools="${SMOKE_BUILD_TOOLS:-$sdk/build-tools/34.0.0}"
"$tools/aapt2" link -I "$android" --manifest "$here/android-probe/AndroidManifest.xml" -A assets \
    --min-sdk-version 26 --target-sdk-version 34 --version-code 1 --version-name 1 -o unsigned.apk
find "$work/spake-safe" "$here/src" "$here/android-probe" -name '*.java' > java.txt
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${compiler[@]}" -source 8 -target 8 -cp "$android:conscrypt/classes.jar:$deps/junit.jar" -d classes @java.txt
(cd classes && zip -qr ../compiled.jar .)
if test -n "${R8_JAR:-}"; then dexer=(java -cp "$R8_JAR" com.android.tools.r8.D8); else dexer=("$tools/d8"); fi
"${dexer[@]}" --min-api 26 --lib "$android" --output dex compiled.jar conscrypt/classes.jar "$deps/junit.jar" "$deps/hamcrest.jar"
zip -j unsigned.apk dex/classes*.dex
zip -qr unsigned.apk lib
"$tools/zipalign" -f 4 unsigned.apk aligned.apk
keytool -genkeypair -keystore signing.jks -storepass android -keypass android -alias fixture -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Disposable ADB Probe APK"
"$tools/apksigner" sign --ks signing.jks --ks-key-alias fixture --ks-pass pass:android --key-pass pass:android --out "$out/fixture.apk" aligned.apk
"$tools/apksigner" verify "$out/fixture.apk"
