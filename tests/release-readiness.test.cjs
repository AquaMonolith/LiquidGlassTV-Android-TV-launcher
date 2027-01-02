const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const android = fs.readFileSync('.github/workflows/android.yml', 'utf8');
const helper = fs.readFileSync('.github/workflows/updater-release.yml', 'utf8');

test('only official main can enter production signing', () => {
    for (const workflow of [android, helper]) {
        assert.match(workflow, /if: github\.repository == 'AquaMonolith\/LiquidGlassTV-Android-TV-launcher' && github\.ref == 'refs\/heads\/main'/);
        assert.match(workflow, /Production signing requires the official main branch/);
        assert.doesNotMatch(workflow, /^\s+tags:/m);
    }
});
test('launcher publishes only explicitly requested, matching stable main version', () => {
    assert.match(android, /\[ -n "\$PUBLISH_VERSION" \]/);
    assert.match(android, /\[ "\$PUBLISH_VERSION" != "\$VERSION_NAME" \]/);
    assert.match(android, /\[ "\$PUBLISH_VERSION" != "\$\(cat \.github\/release-version\)" \]/);
    assert.match(android, /if: env\.PUBLISH_RELEASE == 'true' && github\.ref == 'refs\/heads\/main'/);
    assert.match(android, /prerelease: false\n\s+make_latest: true/);
    assert.match(android, /apksigner" verify --print-certs/);
    assert.match(android, /sha256sum "\$OUT"/);
    assert.doesNotMatch(android, /refs\/tags\/\*/);
});
