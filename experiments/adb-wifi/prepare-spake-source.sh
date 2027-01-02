#!/usr/bin/env bash
# Materialize the exact modified LGPL library source used by disposable fixtures.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
archive="$(realpath "${1:?Usage: prepare-spake-source.sh PINNED_ARCHIVE EMPTY_DIRECTORY}")"
target="${2:?Usage: prepare-spake-source.sh PINNED_ARCHIVE EMPTY_DIRECTORY}"
printf '%s  %s\n' fdd42db8e4945b4e1bbba41691ae469010961a94d3ce36869552b1a75415bdab "$archive" | sha256sum -c -
mkdir -p "$target"
test -z "$(ls -A "$target")"
tar -xzf "$archive" -C "$target"
tree="$target/spake2-java-3.0.0"
(cd "$tree" && patch --batch --fuzz=0 -p1 < "$here/third-party/spake2-java-3.0.0.patch")
if grep -R -n -E 'System\.out|System\.err|printStackTrace' "$tree/java/src/main/java" "$tree/java/src/test/java"; then
  echo 'Unexpected SPAKE2 output call: review required' >&2; exit 1
fi
printf 'Modified source tree preserved at %s\n' "$tree"
