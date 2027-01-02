// Standalone feasibility protocol, not production. Uses browser WebCrypto only.
const enc = new TextEncoder(), dec = new TextDecoder('utf-8', { fatal: true });
const fail = msg => { throw new Error(msg); };
const ensure = (ok, msg) => { if (!ok) fail(msg); };
const object = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const shape = (value, names) => object(value) && Object.keys(value).sort().join(',') === names.slice().sort().join(',');
const now = () => Date.now();
const random = size => crypto.getRandomValues(new Uint8Array(size));

export function b64(data) {
  return btoa(String.fromCharCode(...new Uint8Array(data))).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
}
export function unb64(value, max=16384) {
  ensure(typeof value==='string' && value.length<=Math.ceil(max*4/3)+4 && /^[A-Za-z0-9_-]+$/.test(value), 'Invalid base64url');
  const raw=Uint8Array.from(atob(value.replace(/-/g,'+').replace(/_/g,'/')), c=>c.charCodeAt(0));
  ensure(raw.length<=max && b64(raw)===value, 'Noncanonical base64url');return raw;
}
export function encode(value) { return b64(enc.encode(JSON.stringify(value))); }
export function decode(value,max=16384) { return JSON.parse(dec.decode(unb64(value,max))); }
function digestText(text){return crypto.subtle.digest('SHA-256',enc.encode(text)).then(b64);}
function validPrivateHost(host, allowTestLoopback=false){
  if(allowTestLoopback&&host==='127.0.0.1')return true;
  if(!/^(?:0|[1-9]\d{0,2})(?:\.(?:0|[1-9]\d{0,2})){3}$/.test(host))return false;
  const [a,b,c,d]=host.split('.').map(Number);
  return [a,b,c,d].every(n=>n>=0&&n<=255) &&
    (a===10 || a===192&&b===168 || a===172&&b>=16&&b<=31 || a===169&&b===254);
}
export function validateSignalUrl(raw,allowTestLoopback=false){
  const u=new URL(raw);
  ensure(u.protocol==='http:'&&validPrivateHost(u.hostname,allowTestLoopback)&&Number(u.port)>=1024&&
    u.pathname==='/signal'&&!u.username&&!u.password&&!u.search&&!u.hash,'Only explicit local signaling page');
  return u.href;
}
function hostCandidateAddress(address){
  return /^[a-f0-9]+(?:-[a-f0-9]+)+\.local$/i.test(address)||/^[A-Za-z0-9-]{1,63}\.local$/i.test(address)||
    validPrivateHost(address,true)||/^::1$/i.test(address)||/^(?:fe[89ab][0-9a-f]|f[cd][0-9a-f]{2}):[0-9a-f:]+$/i.test(address);
}
export function validateSdp(sdp,type){
  ensure(typeof sdp==='string'&&sdp.length>0&&sdp.length<=12000&&!sdp.includes('\0'),'Invalid SDP');
  const lines=sdp.split(/\r?\n/),media=lines.filter(x=>x.startsWith('m='));
  ensure(media.length===1&&/^m=application \d+ UDP\/DTLS\/SCTP webrtc-datachannel$/.test(media[0]),'Only DTLS DataChannel media');
  const fingerprints=[...new Set(lines.filter(x=>x.startsWith('a=fingerprint:')))];
  ensure(fingerprints.length===1&&/^a=fingerprint:sha-256 (?:[A-Fa-f0-9]{2}:){31}[A-Fa-f0-9]{2}$/.test(fingerprints[0]),'Required SHA-256 DTLS fingerprint');
  for(const connection of lines.filter(x=>x.startsWith('c='))){
    const address=connection.trim().split(/\s+/).pop();
    ensure(address==='0.0.0.0'||address==='::'||hostCandidateAddress(address),'Reject public SDP connection address');
  }
  const candidates=lines.filter(x=>x.startsWith('a=candidate:'));
  ensure(candidates.length>0&&candidates.length<=32,'Require bounded local host candidates');
  for(const candidate of candidates){
    const p=candidate.trim().split(/\s+/);
    ensure(p.length>=8&&p[6]==='typ'&&p[7]==='host'&&hostCandidateAddress(p[4]),'Reject public/STUN/TURN ICE candidates');
  }
  ensure(type==='offer'||type==='answer','Invalid SDP role'); return sdp;
}
export function assertTrusted(expectedOrigin, actual = globalThis.location?.origin, secure = globalThis.isSecureContext){
  ensure(secure===true&&actual===expectedOrigin&&expectedOrigin.startsWith('https://'),'Trusted HTTPS frontend required');
}
function validateDeadline(expires,current=now()){
  ensure(Number.isSafeInteger(expires)&&expires>current&&expires-current<=120000,'Expired/invalid QR lifetime');
}
function sessionFields(bootstrap,current=now()){
  ensure(shape(bootstrap,['v','id','expires','secret','offer','offerHash','signal'])&&bootstrap.v===1,'Invalid QR fields');
  ensure(unb64(bootstrap.id,16).length===16&&unb64(bootstrap.secret,32).length===32&&unb64(bootstrap.offerHash,32).length===32,'Invalid QR identifiers');
  validateDeadline(bootstrap.expires,current);
  validateSdp(bootstrap.offer,'offer');
}
export async function makeBootstrap(offer,signal,{allowTestLoopback=false,current=now()}={}){
  validateSdp(offer,'offer');
  return {v:1,id:b64(random(16)),expires:current+120000,secret:b64(random(32)),offer,
    offerHash:await digestText(offer),signal:validateSignalUrl(signal,allowTestLoopback)};
}
export async function verifyBootstrap(bootstrap,{allowTestLoopback=false,current=now()}={}){
  sessionFields(bootstrap,current);
  ensure(await digestText(bootstrap.offer)===bootstrap.offerHash,'QR offer hash mismatch');
  validateSignalUrl(bootstrap.signal,allowTestLoopback);
  return bootstrap;
}
function header(bootstrap,purpose){return {v:1,id:bootstrap.id,expires:bootstrap.expires,offerHash:bootstrap.offerHash,purpose};}
function aad(h){return enc.encode(JSON.stringify([h.v,h.id,h.expires,h.offerHash,h.purpose]));}
async function keyFor(bootstrap,purpose){
  const raw=unb64(bootstrap.secret,32);
  try{
    const material=await crypto.subtle.importKey('raw',raw,'HKDF',false,['deriveKey']);
    return await crypto.subtle.deriveKey({name:'HKDF',hash:'SHA-256',salt:unb64(bootstrap.id,16),
      info:enc.encode('LiquidGlassTV-local-control-v1:'+purpose)},material,{name:'AES-GCM',length:256},false,['encrypt','decrypt']);
  }finally{raw.fill(0);}
}
async function seal(bootstrap,purpose,payload,current=now()){
  sessionFields(bootstrap,current);
  const h=header(bootstrap,purpose),iv=random(12),key=await keyFor(bootstrap,purpose);
  const plaintext=enc.encode(JSON.stringify(payload));
  ensure(plaintext.length<=14000,'Oversize payload');
  try{
    const cipher=await crypto.subtle.encrypt({name:'AES-GCM',iv,additionalData:aad(h),tagLength:128},key,plaintext);
    return {...h,iv:b64(iv),cipher:b64(cipher)};
  }finally{plaintext.fill(0);}
}
async function open(bootstrap,purpose,envelope,current=now()){
  sessionFields(bootstrap,current);
  ensure(shape(envelope,['v','id','expires','offerHash','purpose','iv','cipher']),'Malformed envelope');
  const h=header(bootstrap,purpose);
  for(const k of Object.keys(h))ensure(envelope[k]===h[k],'Envelope session/purpose mismatch');
  const iv=unb64(envelope.iv,12),cipher=unb64(envelope.cipher,14016);
  ensure(iv.length===12&&cipher.length>=16,'Malformed encrypted frame');
  const key=await keyFor(bootstrap,purpose);
  const plaintext=new Uint8Array(await crypto.subtle.decrypt({name:'AES-GCM',iv,additionalData:aad(h),tagLength:128},key,cipher));
  try{return JSON.parse(dec.decode(plaintext));}
  finally{plaintext.fill(0);}
}
export async function sealAnswer(bootstrap,sdp,current=now()){
  validateSdp(sdp,'answer');return seal(bootstrap,'answer',{type:'answer',sdp},current);
}
export async function openAnswer(bootstrap,envelope,current=now()){
  const data=await open(bootstrap,'answer',envelope,current);
  ensure(shape(data,['type','sdp'])&&data.type==='answer','Expected answer');
  validateSdp(data.sdp,'answer');return data;
}
function validPorts(p,q){return [p,q].every(n=>Number.isSafeInteger(n)&&n>=1024&&n<=65535&&n!==5555)&&p!==q;}
function validateCode(payload){
  ensure(shape(payload,['type','code','pairPort','connectPort'])&&payload.type==='pairing-code'&&
    typeof payload.code==='string'&&/^\d{6}$/.test(payload.code)&&validPorts(payload.pairPort,payload.connectPort),
    'Only explicit pairing code and separate nonlegacy ports allowed');
}
export async function sealPairingCode(bootstrap,code,pairPort,connectPort,current=now()){
  const data={type:'pairing-code',code,pairPort,connectPort};validateCode(data);
  return seal(bootstrap,'control-phone-to-tv',data,current);
}
export async function openPairingCode(bootstrap,envelope,current=now()){
  const data=await open(bootstrap,'control-phone-to-tv',envelope,current);validateCode(data);return data;
}

/** TV session owns the QR secret; accepts one authenticated answer and one control frame. */
export class TvSession {
  #bootstrap; #answerUsed=false; #controlUsed=false; #closed=false; #failed=0;
  constructor(bootstrap){this.#bootstrap=bootstrap;}
  async answer(envelope,current=now()){
    ensure(!this.#closed&&!this.#answerUsed&&this.#failed<4,'Answer session closed/replayed');
    try{
      const data=await openAnswer(this.#bootstrap,envelope,current);
      ensure(!this.#answerUsed&&!this.#closed,'Concurrent replay');this.#answerUsed=true;return data;
    }catch(error){if(++this.#failed>=4)this.close();throw error;}
  }
  async control(envelope,current=now()){
    ensure(!this.#closed&&this.#answerUsed&&!this.#controlUsed,'Control not authorized/replayed');
    try{
      const data=await openPairingCode(this.#bootstrap,envelope,current);
      ensure(!this.#closed&&!this.#controlUsed,'Concurrent replay');this.#controlUsed=true;return data;
    }catch(error){this.close();throw error;}
  }
  close(){this.#closed=true;this.#bootstrap=null;}
}
export function rtcConfig(){return {iceServers:[],iceTransportPolicy:'all',bundlePolicy:'max-bundle'};}
export async function gather(peer){
  if(peer.iceGatheringState==='complete')return;
  await new Promise((resolve,reject)=>{
    const timer=setTimeout(()=>{peer.removeEventListener('icegatheringstatechange',changed);reject(new Error('ICE gathering timeout'));},10000);
    function changed(){if(peer.iceGatheringState==='complete'){clearTimeout(timer);peer.removeEventListener('icegatheringstatechange',changed);resolve();}}
    peer.addEventListener('icegatheringstatechange',changed);changed();
  });
}
