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
if [[ -n "${SPAKE_SOURCE_TREE:-}" ]]; then
  # The recipient may rebuild against their own edited corresponding LGPL source.
  # This build is marked as replacement-only and must not be used with system pairing.
  spake_source="$(realpath "$SPAKE_SOURCE_TREE")"
  test -d "$spake_source/java/src/main/java"
  replacement=1
else
  bash "$here/prepare-spake-source.sh" "$deps/spake.tar.gz" "$work/spake-source"
  spake_source="$work/spake-source/spake2-java-3.0.0"
  replacement=0
fi
unzip -q "$deps/conscrypt-android.aar" -d conscrypt
mkdir -p classes dex assets lib
# Preserve the known notices inside the internal-only fixture. This is not a
# substitute for satisfying LGPL relink/installation and corresponding source obligations before distribution.
mkdir -p assets/third-party
cp -R "$here/third-party/notices" assets/third-party/
cp "$here/third-party/LICENSES.md" "$here/third-party/spake2-java-3.0.0.patch" assets/third-party/
project_license="$here/../../LICENSE"
if [[ -f "$here/PROJECT-LICENSE" ]]; then project_license="$here/PROJECT-LICENSE"; fi
cp "$project_license" assets/third-party/PROJECT-LICENSE
if [[ -n "${NDK_NOTICE_DIR:-}" ]]; then
  python3 "$here/fetch-ndk-notices.py" --verify "$NDK_NOTICE_DIR"
  cp -R "$NDK_NOTICE_DIR" assets/third-party/notices/ndk-r27d
fi
if (( replacement )); then printf 'replacement-only\n' > assets/spake-replacement.txt; fi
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
find "$spake_source/java/src/main/java" "$here/src" "$here/android-probe" -name '*.java' > java.txt
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${compiler[@]}" -source 8 -target 8 -cp "$android:conscrypt/classes.jar:$deps/junit.jar" -d classes @java.txt
(cd classes && zip -qr ../compiled.jar .)
if test -n "${R8_JAR:-}"; then dexer=(java -cp "$R8_JAR" com.android.tools.r8.D8); else dexer=("$tools/d8"); fi
"${dexer[@]}" --min-api 26 --lib "$android" --output dex compiled.jar conscrypt/classes.jar "$deps/junit.jar" "$deps/hamcrest.jar"
zip -j unsigned.apk dex/classes*.dex
zip -qr unsigned.apk lib
"$tools/zipalign" -f 4 unsigned.apk aligned.apk
if [[ -n "${PROBE_SIGNING_KEYSTORE:-}" ]]; then
  # Only use a separately generated, disposable user-controlled fixture key.
  signing="$(realpath "$PROBE_SIGNING_KEYSTORE")"
  test -f "$signing"
else
  signing="$work/signing.jks"
  keytool -genkeypair -keystore "$signing" -storepass android -keypass android -alias fixture -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Disposable ADB Probe APK"
fi
"$tools/apksigner" sign --ks "$signing" --ks-key-alias fixture --ks-pass pass:android --key-pass pass:android --out "$out/fixture.apk" aligned.apk
"$tools/apksigner" verify "$out/fixture.apk"
