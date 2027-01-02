import {readFileSync} from 'node:fs';
import assert from 'node:assert/strict';
import vm from 'node:vm';
const root=new URL('../',import.meta.url);
const source=readFileSync(new URL('web/phone.mjs',root),'utf8');
const start=source.indexOf('function fileKind('),end=source.indexOf('function destroySession',start);
const detect=vm.runInNewContext(source.slice(start,end)+';fileKind');
const get=name=>new Uint8Array(readFileSync(new URL('build/'+name,root)));
for(const [file,kind] of [['fixture.jpg',1],['fixture.png',2],['fixture.mp4',3],['fixture.heic',4],['fixture.mov',5]]){assert.equal(detect(get(file)),kind,file);console.log('PASS JS byte detection',file);}
const heic=get('fixture.heic'),mov=get('fixture.mov');
assert.equal(detect(heic.slice(0,-1)),0);assert.equal(detect(mov.slice(0,-1)),0);
const avif=heic.slice();avif.set(new TextEncoder().encode('avif'),8);assert.equal(detect(avif),0);
assert.equal(detect(Uint8Array.from([0,0,0,20,102,116,121,112,104,101,105,99,0,0,0,0,109,105,102,49])),0);
assert.equal(detect(Uint8Array.from([0,0,0,1,102,116,121,112,0,0,0,1,0,0,0,0,0,0,0,0])),0);
console.log('PASS JS malformed/truncated/unsupported ISO BMFF rejection');
