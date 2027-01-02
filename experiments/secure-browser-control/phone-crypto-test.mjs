// TEST-ONLY fallback when the sandbox has no ICE interfaces. Never claims RTC
// connectivity and never sends an ADB code or command over HTTP.
import {assertTrusted,decode,encode,verifyBootstrap,sealAnswer,sealPairingCode} from './protocol.mjs';
const status=document.getElementById('status'),link=document.getElementById('signal');
try{
  assertTrusted('https://127.0.0.1:9443');
  const hash=location.hash.slice(1);history.replaceState(null,'',location.pathname);
  const bootstrap=await verifyBootstrap(decode(hash),{allowTestLoopback:true});
  // Deliberately synthetic answer; browser WebCrypto is real, RTC is not exercised here.
  const answer=await sealAnswer(bootstrap,bootstrap.offer);
  link.href=bootstrap.signal+'#'+encode(answer);link.hidden=false;status.textContent='Encrypted signaling ready';
  // Test harness emulates the channel in-process; no code travels via local HTTP.
  window.cryptoFixture={mockControl:()=>sealPairingCode(bootstrap,'314159',37001,37002)};
}catch{status.textContent='QR or HTTPS validation failed';}
