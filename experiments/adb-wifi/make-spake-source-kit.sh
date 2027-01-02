#!/usr/bin/env bash
# Corresponding library source checkpoint for internal review. Never includes a fixture APK/key.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
archive="$(realpath "${1:?Usage: make-spake-source-kit.sh PINNED_ARCHIVE EMPTY_DIRECTORY}")"
target="${2:?Usage: make-spake-source-kit.sh PINNED_ARCHIVE EMPTY_DIRECTORY}"
mkdir -p "$target"
target="$(realpath "$target")"
test -z "$(ls -A "$target")"
bash "$here/prepare-spake-source.sh" "$archive" "$target/modified-source"
cp "$archive" "$target/spake2-java-3.0.0-original.tar.gz"
cp -R "$here/third-party" "$target/"
mkdir -p "$target/experiment"
cp -R "$here/src" "$here/android-probe" "$here/run-mock-tests.sh" "$here/build-android-probe.sh" "$here/prepare-spake-source.sh" "$here/make-spake-source-kit.sh" "$here/run-system-emulator-test.py" "$here/README.md" "$target/experiment/"
cp -R "$here/third-party" "$target/experiment/"
echo 'Source kit ready for compliance review; not a redistribution approval.'
