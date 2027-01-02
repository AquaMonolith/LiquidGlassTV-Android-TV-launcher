#!/usr/bin/env bash
# Standalone experiment only; the dependencies and fixture keys never enter the product APK.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
fetch() {
  local url="$1" file="$2" digest="$3"
  curl -fsSL --retry 2 --max-time 60 "$url" -o "$file"
  printf '%s  %s\n' "$digest" "$file" | sha256sum -c -
}
fetch "https://repo.maven.apache.org/maven2/org/conscrypt/conscrypt-openjdk-uber/2.10.0/conscrypt-openjdk-uber-2.10.0.jar" conscrypt.jar 69bf993353dd86d493b3bf07152aa124a5de0adad92bec11ee77c10f9d78e59b
fetch "https://codeload.github.com/MuntashirAkon/spake2-java/tar.gz/refs/tags/3.0.0" spake.tar.gz fdd42db8e4945b4e1bbba41691ae469010961a94d3ce36869552b1a75415bdab
fetch "https://repo.maven.apache.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar" junit.jar 8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3
fetch "https://repo.maven.apache.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar" hamcrest.jar 66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9
tar -xzf spake.tar.gz
cp -R spake2-java-3.0.0/java/src/main/java spake-safe
python3 - <<'PY'
# Upstream's unaudited pure Java version prints private random SPAKE material and DH values.
# Never compile it with those statements. Preserve original source/archive and license in this
# temporary workspace; this narrow removal is the only dependency modification in the experiment.
from pathlib import Path
root = Path("spake-safe")
count = 0
for p in root.rglob("*.java"):
    lines = p.read_text().splitlines(keepends=True)
    kept = [line for line in lines if "System.out.printf(" not in line and "System.out.println(" not in line]
    count += len(lines) - len(kept)
    p.write_text("".join(kept))
assert count == 6, "Unexpected upstream source: review required"
for p in root.rglob("*.java"):
    assert not any(token in p.read_text() for token in ("System.out", "System.err", "printStackTrace"))
PY
for role in client server; do
  keytool -genkeypair -storetype PKCS12 -keystore "$role.p12" -storepass testpass -keypass testpass \
    -alias fixture -keyalg RSA -keysize 2048 -validity 1 -dname "CN=Disposable ADB $role"
done
find "$work/spake-safe" "$here/src" -name '*.java' > java.txt
mkdir classes
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${compiler[@]}" -source 8 -target 8 -cp conscrypt.jar:junit.jar -d classes @java.txt
java -Dfixture.client="$work/client.p12" -Dfixture.server="$work/server.p12" \
  -cp classes:conscrypt.jar:junit.jar:hamcrest.jar org.junit.runner.JUnitCore com.liquidglasstv.experimental.LocalWifiAdbTest
