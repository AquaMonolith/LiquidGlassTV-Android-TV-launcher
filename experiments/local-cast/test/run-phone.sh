#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build
test -f build/fixture.jpg && test -f build/fixture.png && test -f build/fixture.mp4
java -m jdk.compiler/com.sun.tools.javac.Main -d build src/com/liquidglasstv/localcast/CastProtocol.java src/com/liquidglasstv/localcast/PhoneCastProtocol.java test/PhoneFixture.java
PYTHONDONTWRITEBYTECODE=1 python3 test/phone_check.py
PYTHONDONTWRITEBYTECODE=1 python3 test/browser_check.py
