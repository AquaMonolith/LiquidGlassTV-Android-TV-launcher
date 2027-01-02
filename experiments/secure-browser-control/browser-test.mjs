import http from 'node:http';
import https from 'node:https';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {execFileSync} from 'node:child_process';
import {X509Certificate,createHash} from 'node:crypto';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
import {decode,encode,unb64,b64,makeBootstrap,TvSession} from './protocol.mjs';

const require=createRequire(import.meta.url);
const {chromium}=require('playwright');
const here=path.dirname(fileURLToPath(import.meta.url));
const dir=await fs.mkdtemp(path.join(os.tmpdir(),'lgtv-browser-fixture-'));
let browser,secureServer,localServer;
const traffic=[],pending=[];
const fixedHeaders={
  'Cache-Control':'no-store','Referrer-Policy':'no-referrer','X-Content-Type-Options':'nosniff',
  'X-Frame-Options':'DENY','Permissions-Policy':'camera=(), microphone=(), geolocation=()',
  'Cross-Origin-Opener-Policy':'same-origin'
};
const secureCsp="default-src 'none'; script-src 'self'; connect-src 'none'; img-src 'none'; style-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";
const localCsp="default-src 'none'; script-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";
const secureFiles={'/':'phone.html','/phone.mjs':'phone.mjs','/protocol.mjs':'protocol.mjs'};
const cryptoOnly=process.env.CRYPTO_ONLY==='1';
if(cryptoOnly){secureFiles['/crypto']='phone-crypto-test.html';secureFiles['/phone-crypto-test.mjs']='phone-crypto-test.mjs';}
const localFiles={'/tv':'tv-mock.html','/tv-mock.mjs':'tv-mock.mjs','/signal':'signal.html','/signal.mjs':'signal.mjs','/protocol.mjs':'protocol.mjs'};
function send(res,code,body='',type='text/plain',csp=localCsp){
  res.writeHead(code,{...fixedHeaders,'Content-Type':type+'; charset=utf-8','Content-Security-Policy':csp});res.end(body);
}
function listen(server,port){return new Promise((resolve,reject)=>{server.once('error',reject);server.listen(port,'127.0.0.1',resolve);});}
async function serveFile(req,res,files,csp){
  const pathname=new URL(req.url,'http://127.0.0.1').pathname;
  const file=files[pathname];
  if(req.method!=='GET'||!file){send(res,404,'Not found','text/plain',csp);return;}
  send(res,200,await fs.readFile(path.join(here,file)),file.endsWith('.html')?'text/html':'text/javascript',csp);
}
try{
  execFileSync('openssl',['req','-x509','-newkey','rsa:2048','-sha256','-nodes','-days','1',
    '-keyout',path.join(dir,'fixture.key'),'-out',path.join(dir,'fixture.crt'),'-subj','/CN=Disposable Browser Fixture',
    '-addext','subjectAltName=IP:127.0.0.1'],{stdio:'ignore'});
  const cert=await fs.readFile(path.join(dir,'fixture.crt'));
  const pin=createHash('sha256').update(new X509Certificate(cert).publicKey.export({type:'spki',format:'der'})).digest('base64');
  secureServer=https.createServer({key:await fs.readFile(path.join(dir,'fixture.key')),cert},(req,res)=>{
    traffic.push({origin:'secure',path:req.url,headers:req.headers});serveFile(req,res,secureFiles,secureCsp).catch(()=>send(res,500));
  });
  localServer=http.createServer((req,res)=>{
    const pathname=new URL(req.url,'http://127.0.0.1').pathname,entry={origin:'local',path:req.url,headers:req.headers};
    traffic.push(entry);
    if(req.method==='POST'&&pathname==='/answer'){
      let body='';
      req.on('data',chunk=>{body+=chunk;if(body.length>24000)req.destroy();});
      req.on('end',()=>{entry.body=body;if(!/^[A-Za-z0-9_-]{1,24000}$/.test(body)){send(res,400);return;}
        pending.push(body);send(res,202,'Accepted');});return;
    }
    if(req.method==='GET'&&pathname==='/pending'){
      const body=pending.shift();send(res,body?200:204,body||'');return;
    }
    serveFile(req,res,localFiles,localCsp).catch(()=>send(res,500));
  });
  await listen(secureServer,9443);await listen(localServer,9444);
  browser=await chromium.launch({...(process.env.CHROMIUM?{executablePath:process.env.CHROMIUM}:{}),headless:true,
    args:['--no-sandbox','--disable-background-networking','--disable-sync','--no-default-browser-check',
      '--ignore-certificate-errors-spki-list='+pin, '--allow-loopback-in-peer-connection',
      ...(process.env.TEST_DIRECT_ICE==='1'?['--disable-features=WebRtcHideLocalIpsWithMdns']:[])]});
  const context=await browser.newContext();
  const requests=[];
  context.on('request',req=>requests.push(req.url()));
  // The actual browser run is local only, in addition to the page's strict CSP.
  await context.route('**/*', route=>{
    const url=route.request().url();
    if(url.startsWith('http://127.0.0.1:9444/')||url.startsWith('https://127.0.0.1:9443/'))return route.continue();
    return route.abort();
  });
  let tv,qr,fixtureSession;
  if(cryptoOnly){
    const fixtureSdp='v=0\r\nm=application 9 UDP/DTLS/SCTP webrtc-datachannel\r\na=fingerprint:sha-256 '+
      Array(32).fill('AA').join(':')+'\r\na=candidate:1 1 udp 2122260223 127.0.0.1 50001 typ host\r\n';
    const bootstrap=await makeBootstrap(fixtureSdp,'http://127.0.0.1:9444/signal',{allowTestLoopback:true});
    fixtureSession=new TvSession(bootstrap);qr='https://127.0.0.1:9443/crypto#'+encode(bootstrap);
  }else{
    tv=await context.newPage();tv.on('pageerror',e=>console.log('TV fixture error:',e.name,e.message));
    await tv.goto('http://127.0.0.1:9444/tv');
    await tv.waitForFunction(()=>window.tvFixture?.qr());
    qr=await tv.evaluate(()=>window.tvFixture.qr());
  }
  const qrData=decode(new URL(qr).hash.slice(1));
  assert(qr.startsWith('https://127.0.0.1:9443/'+(cryptoOnly?'crypto#':'#')));
  const phone=await context.newPage();phone.on('pageerror',e=>console.log('Phone fixture error:',e.name,e.message));try{await phone.goto(qr);}catch{throw new Error('Trusted frontend navigation failed');}
  await phone.waitForFunction(()=>document.getElementById('status').textContent==='Encrypted signaling ready');
  assert.equal(await phone.evaluate(()=>window.isSecureContext),true);
  assert(!new URL(phone.url()).hash,'QR fragment was not cleared');
  // Browser CSP must block dynamically inserted inline script execution.
  await phone.evaluate(()=>{const s=document.createElement('script');s.textContent='window.inlineInjected=true';document.body.append(s);});
  assert.equal(await phone.evaluate(()=>window.inlineInjected===true),false);
  const signal=await phone.locator('#signal').getAttribute('href');
  assert(signal.startsWith('http://127.0.0.1:9444/signal#'));
  assert(!signal.includes(qrData.secret));assert(!signal.includes('314159'));
  // An HTTP on-path attacker who can rewrite/forward signaling cannot forge a new answer.
  const a=decode(new URL(signal).hash.slice(1)),bytes=unb64(a.cipher);bytes[0]^=1;
  const tampered=encode({...a,cipher:b64(bytes)});
  await context.request.post('http://127.0.0.1:9444/answer',{data:tampered,headers:{'Content-Type':'text/plain'}});
  if(cryptoOnly)await assert.rejects(fixtureSession.answer(decode(pending.shift())));
  else await tv.waitForFunction(()=>document.getElementById('status').textContent==='Rejected signaling envelope');
  // Actual separate HTTP courier tab, opened with noopener/noreferrer.
  const popupPromise=context.waitForEvent('page');
  await phone.locator('#signal').click();
  const courier=await popupPromise;
  await courier.waitForFunction(()=>document.getElementById('status').textContent.includes('forwarded'));
  assert.equal(await courier.evaluate(()=>window.opener===null),true);
  await courier.close();
  if(cryptoOnly){
    const opaque=pending.shift(),answer=decode(opaque);
    await fixtureSession.answer(answer);await assert.rejects(fixtureSession.answer(answer));
    // No RTC transport in this explicitly labeled fallback: the test harness
    // conveys the opaque browser-encrypted mock control object in-process only.
    const encryptedControl=await phone.evaluate(()=>window.cryptoFixture.mockControl());
    const proof=await fixtureSession.control(encryptedControl);
    assert.equal(proof.code,'314159');assert.equal(proof.pairPort,37001);proof.code='';
    fixtureSession.close();
  }else{
    await phone.waitForFunction(()=>document.getElementById('status').textContent==='Authenticated local channel open',{},{timeout:20000});
    await tv.waitForFunction(async()=>await window.tvFixture.hostPair(),{},{timeout:15000});
    await phone.locator('#code').fill('314159');await phone.locator('#pairPort').fill('37001');await phone.locator('#connectPort').fill('37002');
    await phone.locator('form button').click();
    await tv.waitForFunction(()=>window.tvFixture.proof());
    assert.equal(await phone.locator('#code').inputValue(),'');
  }
  assert(!JSON.stringify(traffic).includes(qrData.secret),'QR secret leaked in HTTP traffic');
  assert(!JSON.stringify(traffic).includes('314159'),'Dummy pairing code leaked in HTTP traffic');
  assert(!JSON.stringify(traffic.filter(x=>x.origin==='secure')).includes('cipher'),'Cloud/frontend origin received signaling data');
  assert(requests.every(url=>url.startsWith('http://127.0.0.1:9444')||url.startsWith('https://127.0.0.1:9443')),'Unexpected browser HTTP request');
  console.log('PASS: pinned local HTTPS secure context; injected inline script blocked; encrypted signaling tamper rejected; actual noopener HTTP courier; no secret/code in HTTP traffic.');
  console.log(cryptoOnly?'MOCK ONLY: browser WebCrypto control proof was transferred in-process; ICE/RTC not tested.':'PASS: real DTLS DataChannel host-host ICE and dummy proof reached TV.');
  console.log('QR simulated payload bytes:',Buffer.byteLength(qr));
  if(tv)await tv.evaluate(()=>window.tvFixture.close());
}finally{
  await browser?.close();
  await Promise.all([secureServer,localServer].filter(Boolean).map(s=>new Promise(r=>s.close(r))));
  await fs.rm(dir,{recursive:true,force:true});
}
