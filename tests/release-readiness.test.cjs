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

const os = require('node:os');
const path = require('node:path');
const cp = require('node:child_process');

// Exercise the actual production shell source with inert stub tools and temporary data.
// No production key, GitHub token, network request, real APK or publication action is used.
const begin = android.indexOf('        run: |\n', android.indexOf('      - name: Sign release APK'));
const end = android.indexOf('\n      - name: Create GitHub release', begin);
assert.ok(begin >= 0 && end > begin);
const signScript = android.slice(begin + '        run: |\n'.length, end)
    .split('\n').map(line => line.replace(/^ {10}/, '')).join('\n');
const cert = 'ef92e2e60bf6fb1191ee82c23789ca4e41790aa3fe059053561386f318e1db21';

function simulateSign(overrides = {}, marker = '0.15') {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'lgt-release-guard-'));
    try {
        const toolsDir = path.join(dir,'sdk','build-tools','34.0.0');
        const apkDir = path.join(dir,'app','build','outputs','apk','release');
        const bin = path.join(dir,'bin');
        for (const p of [toolsDir, apkDir, bin, path.join(dir,'.github')])
            fs.mkdirSync(p,{recursive:true});
        fs.writeFileSync(path.join(dir,'.github','release-version'), marker + '\n');
        fs.writeFileSync(path.join(apkDir,'app-release-unsigned.apk'),'mock build only');
        fs.writeFileSync(path.join(dir,'fake-key.jks'),'inert fake key');
        fs.writeFileSync(path.join(dir,'github-env'),'');
        const stub = (name, body) => fs.writeFileSync(name,'#!/bin/bash\nset -eu\n'+body+'\n',{mode:0o700});
        stub(path.join(toolsDir,'aapt2'), "printf \"package: name='com.liquidglasstv.launcher' versionCode='222' versionName='0.15'\\n\"");
        stub(path.join(toolsDir,'apksigner'), `if [ "$1" = sign ]; then
  while [ "$#" -gt 0 ]; do
    if [ "$1" = --out ]; then shift; printf 'inert signed test payload' > "$1"; touch "$RUNNER_TEMP/signed"; exit 0; fi
    shift
  done
  exit 1
fi
printf 'Signer #1 certificate SHA-256 digest: %s\\n' "$MOCK_CERT"`);
        stub(path.join(bin,'git'),'exit "$MOCK_GIT_STATUS"');
        const env = {
            PATH:bin+path.delimiter+process.env.PATH,
            GITHUB_REPOSITORY:'AquaMonolith/LiquidGlassTV-Android-TV-launcher',
            GITHUB_REF:'refs/heads/main',
            GITHUB_EVENT_NAME:'workflow_dispatch',
            GITHUB_ENV:path.join(dir,'github-env'),
            PUBLISH_VERSION:'0.15',
            KEYSTORE_PATH:path.join(dir,'fake-key.jks'),
            KEYSTORE_PASS:'fake',KEY_ALIAS:'fake',KEY_PASS:'fake',
            ANDROID_HOME:path.join(dir,'sdk'),RUNNER_TEMP:dir,
            MOCK_CERT:cert,MOCK_GIT_STATUS:'2',
            ...overrides
        };
        const run=cp.spawnSync('bash',['-c',signScript],{cwd:dir,env,encoding:'utf8'});
        assert.ifError(run.error);
        return {
            status:run.status,
            output:run.stdout+run.stderr,
            env:fs.readFileSync(path.join(dir,'github-env'),'utf8'),
            signed:fs.existsSync(path.join(dir,'signed')),
            digest:fs.existsSync(path.join(dir,'LiquidGlassTV_0.15.apk.sha256'))
        };
    } finally { fs.rmSync(dir,{recursive:true,force:true}); }
}
test('exact manual and push marker stable paths prepare release with digest', () => {
    for (const e of [{}, {GITHUB_EVENT_NAME:'push',PUBLISH_VERSION:''}]) {
        const r=simulateSign(e);
        assert.equal(r.status,0,r.output);
        assert.equal(r.signed,true);
        assert.equal(r.digest,true);
        assert.match(r.env,/^PUBLISH_RELEASE=true$/m);
        assert.match(r.env,/^RELEASE_VERSION=0\.15$/m);
        assert.match(r.env,/^RELEASE_CODE=222$/m);
    }
});
test('manual build-only path signs without publication flag', () => {
    const r=simulateSign({PUBLISH_VERSION:''});
    assert.equal(r.status,0,r.output);
    assert.equal(r.signed,true);
    assert.doesNotMatch(r.env,/PUBLISH_RELEASE/);
});
test('tag, preview branch, foreign repository, mismatched marker/version and existing tag fail before signing', () => {
    for (const [e,marker] of [
        [{GITHUB_REF:'refs/tags/0.15'},'0.15'],
        [{GITHUB_REF:'refs/heads/prototype/liquidcast'},'0.15'],
        [{GITHUB_REPOSITORY:'foreign/repo'},'0.15'],
        [{PUBLISH_VERSION:'0.16'},'0.15'],
        [{},'0.14.1'],
        [{MOCK_GIT_STATUS:'0'},'0.15'],
        [{MOCK_GIT_STATUS:'1'},'0.15']
    ]) {
        const r=simulateSign(e,marker);
        assert.notEqual(r.status,0,r.output);
        assert.equal(r.signed,false,r.output);
        assert.doesNotMatch(r.env,/PUBLISH_RELEASE/);
    }
});
test('wrong certificate cannot set publication flag or digest', () => {
    const r=simulateSign({MOCK_CERT:'bad'});
    assert.notEqual(r.status,0,r.output);
    assert.doesNotMatch(r.env,/PUBLISH_RELEASE/);
    assert.equal(r.digest,false);
});

test('inactive 0.14.2 publication template has two syntactically valid bash blocks', () => {
    const template=fs.readFileSync('docs/liquidcast-0142-prerelease-workflow.yml.txt','utf8');
    assert.match(template,/^# TEMPLATE ONLY/);
    const lines=template.split('\n'), scripts=[];
    for (let i=0;i<lines.length;i++) {
        if (lines[i] !== '        run: |') continue;
        const script=[];
        for (i++;i<lines.length && (lines[i].startsWith('          ')||!lines[i]);i++)
            script.push(lines[i].slice(10));
        i--;
        scripts.push(script.join('\n')+'\n');
    }
    assert.equal(scripts.length,2);
    for(const script of scripts) {
        const r=cp.spawnSync('bash',['-n'],{input:script,encoding:'utf8'});
        assert.ifError(r.error);
        assert.equal(r.status,0,r.stderr);
    }
});
