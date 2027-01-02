#!/usr/bin/env bash
# Test-only pinned Chromium and Playwright packages, no install scripts, no deployment.
set -euo pipefail
out="${1:?Usage: install-test-browser.sh OUTPUT_DIRECTORY}"
mkdir -p "$out/node_modules/playwright" "$out/node_modules/playwright-core" "$out/sparticuz"
out="$(cd "$out" && pwd)"
cd "$out"
fetch(){ curl -fsSL --retry 2 --max-time 120 "$1" -o "$2"; }
fetch https://registry.npmjs.org/@sparticuz/chromium/-/chromium-158.0.1.tgz chromium.tgz
printf '%s  %s\n' 7501f4d7659320a25c86568246c2ca87f5517860fb4af0e165d67c2e940fb84e chromium.tgz | sha256sum -c -
tar -xzf chromium.tgz -C sparticuz
node -e "const fs=require('fs'),z=require('zlib'),s=require('stream/promises');s.pipeline(fs.createReadStream('sparticuz/package/bin/chromium.br'),z.createBrotliDecompress(),fs.createWriteStream('chromium'))"
printf '%s  %s\n' 78af8b346e62fd075f14f898754c867a217302095cac0efb5560f9307aff3121 chromium | sha256sum -c -
chmod +x chromium
fetch https://registry.npmjs.org/playwright/-/playwright-1.62.1.tgz playwright.tgz
fetch https://registry.npmjs.org/playwright-core/-/playwright-core-1.62.1.tgz playwright-core.tgz
node - <<'JS'
const {createHash}=require('node:crypto'),fs=require('node:fs'),assert=require('node:assert/strict');
for(const [file,expected] of [
 ['playwright.tgz','0M+L3LAD8/nm554LOla9Ayx0j0tmFZ0FBcoQ7F1VuVHpM/XpiC8RcDzBQB8W5+hA8L22THxELzeF+2WcUzvcLg=='],
 ['playwright-core.tgz','wPYSwEBJY9GHraISXqyqtx0na0LpO3XEX7jNDhntbex7tzUS7kLnZsOlFruFJB4Hi/rhDMjXGqHewDZ68nYZVw==']
]){
 assert.equal(createHash('sha512').update(fs.readFileSync(file)).digest('base64'),expected,file+' digest');
}
JS
tar -xzf playwright.tgz -C node_modules/playwright --strip-components=1
tar -xzf playwright-core.tgz -C node_modules/playwright-core --strip-components=1
"$out/chromium" --version
