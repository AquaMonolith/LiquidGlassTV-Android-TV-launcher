const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const root = path.resolve(__dirname, '..');
const read = name => fs.readFileSync(path.join(root, name));
const asset = name => read('app/src/main/assets/licenses/' + name);
const sha = bytes => crypto.createHash('sha256').update(bytes).digest('hex');

test('packaged Outfit font exactly matches verified upstream and full OFL notice', () => {
    assert.equal(sha(read('app/src/main/res/font/outfit.ttf')),
        'fc7287273e66929776e2ba54f144fe699080bec29f61bf649d70d871468aeade');
    assert.equal(sha(asset('Outfit-OFL.txt')),
        'c676351bf8576b9aba743cd5eaa8c0e7ee0d51f805d720447b4df4ddb6a2e416');
});

test('packaged MIT notices match original project and profile copyright files verbatim', () => {
    assert.deepEqual(asset('LiquidGlassTV-MIT.txt'), read('LICENSE'));
    assert.deepEqual(asset('CleanYourTV-MIT.txt'), read('docs/adb-profile-LICENSE.txt'));
});
