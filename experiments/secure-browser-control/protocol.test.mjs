import test from 'node:test';
import assert from 'node:assert/strict';
import {makeBootstrap,verifyBootstrap,sealAnswer,openAnswer,sealPairingCode,openPairingCode,TvSession,
  encode,decode,b64,unb64,validateSdp,validateSignalUrl,assertTrusted,rtcConfig} from './protocol.mjs';
const SDP='v=0\r\nm=application 9 UDP/DTLS/SCTP webrtc-datachannel\r\na=fingerprint:sha-256 '+Array(32).fill('AA').join(':')+
  '\r\na=candidate:1 1 udp 2122260223 192.168.1.5 50001 typ host\r\n';
const T=1000000, options={current:T};
const bootstrap=()=>makeBootstrap(SDP,'http://192.168.1.5:8765/signal',options);
test('trusted HTTPS, local signaling and host-only ICE enforced',()=>{
  assertTrusted('https://static.example','https://static.example',true);
  assert.throws(()=>assertTrusted('https://static.example','http://static.example',true));
  assert.throws(()=>assertTrusted('https://static.example','https://evil.example',true));
  assert.throws(()=>assertTrusted('https://static.example','https://static.example',false));
  assert.deepEqual(rtcConfig().iceServers,[]);
  for(const u of ['https://192.168.1.5:8765/signal','http://evil.example:8765/signal',
    'http://8.8.8.8:8765/signal','http://192.168.1.5:8765/signal?evil=1',
    'http://192.168.1.5:8765/other','http://u@192.168.1.5:8765/signal']){
    assert.throws(()=>validateSignalUrl(u),undefined,u);
  }
  for(const s of [SDP.replace('typ host','typ relay'),SDP.replace('typ host','typ srflx'),
    SDP.replace('192.168.1.5','8.8.8.8'),SDP.replace('sha-256','sha-1'),SDP+'c=IN IP4 8.8.8.8\r\n',SDP+'m=audio 9 UDP/TLS/RTP/SAVPF 0\r\n']){
    assert.throws(()=>validateSdp(s,'offer'));
  }
});
test('authenticated encrypted SDP and code, no disclosure in HTTP envelope',async()=>{
  const qr=await bootstrap();await verifyBootstrap(decode(encode(qr)),options);
  const a=await sealAnswer(qr,SDP,T);assert.deepEqual(await openAnswer(qr,a,T),{type:'answer',sdp:SDP});
  const wire=encode(a);
  assert(!wire.includes(qr.secret));assert(!JSON.stringify(a).includes('candidate:'));
  const session=new TvSession(qr);await session.answer(a,T);
  const code=await sealPairingCode(qr,'314159',37001,37002,T);
  assert(!JSON.stringify(code).includes('314159'));assert(!JSON.stringify(code).includes(qr.secret));
  assert.equal((await session.control(code,T)).code,'314159');await assert.rejects(session.control(code,T));
  await assert.rejects(session.answer(a,T));
});
test('tampering, wrong QR secret, mismatched role/session/offer, expiry rejected',async()=>{
  const qr=await bootstrap(),a=await sealAnswer(qr,SDP,T),wrong=await bootstrap();
  const raw=unb64(a.cipher);raw[0]^=1;
  await assert.rejects(openAnswer(qr,{...a,cipher:b64(raw)},T));
  await assert.rejects(openAnswer({...qr,secret:wrong.secret},a,T));
  await assert.rejects(openAnswer(qr,{...a,id:wrong.id},T));
  await assert.rejects(openAnswer(qr,{...a,purpose:'control-phone-to-tv'},T));
  await assert.rejects(openAnswer(qr,{...a,expires:a.expires+1},T));
  await assert.rejects(openAnswer(qr,a,qr.expires));
  await assert.rejects(verifyBootstrap({...qr,offer:SDP.replace('50001','50002')},options));
  await assert.rejects(openAnswer(qr,{...a,iv:'AAAA'},T));
});
test('only paired channel, six ASCII digits, distinct nonlegacy ports and one-use control',async()=>{
  const qr=await bootstrap(),session=new TvSession(qr);
  const code=await sealPairingCode(qr,'314159',37001,37002,T);
  await assert.rejects(session.control(code,T));
  for(const [text,p,q] of [['12345',37001,37002],['abcdef',37001,37002],['123456',5555,37002],
    ['123456',37001,37001],['123456',0,37002],['123456',37001,'37002']]){
    await assert.rejects(sealPairingCode(qr,text,p,q,T));
  }
  const a=await sealAnswer(qr,SDP,T);await session.answer(a,T);
  const [one,two]=await Promise.allSettled([session.control(code,T),session.control(code,T)]);
  assert.equal([one,two].filter(x=>x.status==='fulfilled').length,1);
  // A control-purpose message cannot be decoded as or substituted for signaling.
  await assert.rejects(openAnswer(qr,code,T));await assert.rejects(openPairingCode(qr,a,T));
});
test('failed attempts bounded and closed session cannot reopen',async()=>{
  const qr=await bootstrap(),session=new TvSession(qr),a=await sealAnswer(qr,SDP,T);
  for(let i=0;i<4;i++)await assert.rejects(session.answer({...a,iv:'AAAA'},T));
  await assert.rejects(session.answer(a,T));
});
