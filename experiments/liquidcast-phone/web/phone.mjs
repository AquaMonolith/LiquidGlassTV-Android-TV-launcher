const encode = new TextEncoder();
const $ = id => document.getElementById(id);
const media = $('media'), prepare = $('prepare'), send = $('send'), form = $('handoff'), status = $('status');
const MAX_IMAGE=4*1024*1024, MAX_VIDEO=8*1024*1024;
let session=null, prepared=false, submitting=false;
function hex(bytes){return Array.from(bytes,x=>x.toString(16).padStart(2,'0')).join('')}
function unhex(text,n){if(!new RegExp('^[0-9a-f]{'+(n*2)+'}$').test(text))throw new Error('invalid QR');return Uint8Array.from(text.match(/../g),x=>parseInt(x,16))}
function privateHost(h) {
  const p=h.split('.'); if(p.length!==4||!p.every(x=>/^(0|[1-9][0-9]{0,2})$/.test(x)&&Number(x)<=255))return false;
  const [a,b]=p.map(Number); return a===10||a===192&&b===168||a===172&&b>=16&&b<=31;
}
function parse(fragment) {
  const q=new URLSearchParams(fragment);
  const keys=['v','h','p','s','k'];
  if([...q].length!==keys.length||keys.some(k=>q.getAll(k).length!==1)||q.get('v')!=='1')throw new Error('invalid QR');
  const host=q.get('h'),port=q.get('p');
  if(!privateHost(host)||!/^[1-9][0-9]{3,4}$/.test(port)||Number(port)<1024||Number(port)>65535)throw new Error('invalid TV');
  return {authority:host+':'+port,sid:unhex(q.get('s'),16),key:unhex(q.get('k'),32)};
}
function b64url(bytes) {
  // Chunk boundaries are divisible by three, so only the final chunk can have padding.
  let result=''; const chunk=24576;
  for(let p=0;p<bytes.length;p+=chunk)result+=btoa(String.fromCharCode(...bytes.subarray(p,p+chunk)));
  return result.replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
}
function fileKind(bytes) {
  if(bytes.length<12)return 0;
  if(bytes[0]===255&&bytes[1]===216&&bytes[2]===255)return 1;
  if([137,80,78,71,13,10,26,10].every((x,i)=>bytes[i]===x))return 2;
  if(bytes[4]===102&&bytes[5]===116&&bytes[6]===121&&bytes[7]===112&&new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength).getUint32(0)>=8)return 3;
  return 0;
}
function destroySession() {
  if(session)session.key.fill(0);session=null;prepared=false;submitting=false;
  media.value='';media.disabled=true;prepare.disabled=true;send.disabled=true;
  for(const name of ['s','n','c'])form.elements.namedItem(name).value='';
  form.removeAttribute('action');
}
function openPair() {
  destroySession();
  try {
    const fragment=location.hash.slice(1), hadQuery=Boolean(location.search);
    // Never send the QR fragment to a server. Remove from visible URL/history immediately.
    history.replaceState(null,'',location.pathname);
    if(location.protocol!=='https:'||!isSecureContext||!crypto.subtle||hadQuery)throw new Error('secure context');
    session=parse(fragment);
    media.disabled=false;status.textContent='Выберите один файл. Запрос действителен до окончания таймера на ТВ.';
  } catch {
    destroySession();status.textContent='Откройте страницу по новому QR с телевизора. Требуется HTTPS.';
  }
}
openPair();
window.addEventListener('hashchange',openPair);
media.addEventListener('change',()=>{
  prepare.disabled=!session||media.files.length!==1;
  if(!prepare.disabled)status.textContent='Файл выбран. Нажмите «Зашифровать файл».';
});
prepare.addEventListener('click',async()=>{
  if(!session||media.files.length!==1||prepared)return;
  const current=session, file=media.files[0]; prepare.disabled=true;media.disabled=true;
  let bytes=null, clear=null, ciphertext=null;
  try{
    if(file.size<12||file.size>MAX_VIDEO)throw new Error('size');
    bytes=new Uint8Array(await file.arrayBuffer());
    const kind=fileKind(bytes);
    if(!kind||bytes.length>(kind===3?MAX_VIDEO:MAX_IMAGE))throw new Error('format');
    clear=new Uint8Array(bytes.length+1);clear[0]=kind;clear.set(bytes,1);bytes.fill(0);bytes=null;
    const material=await crypto.subtle.importKey('raw',current.key,'HKDF',false,['deriveKey']);
    const key=await crypto.subtle.deriveKey({name:'HKDF',hash:'SHA-256',salt:current.sid,info:encode.encode('LGT-BROWSER-CAST-v1')},material,{name:'AES-GCM',length:256},false,['encrypt']);
    current.key.fill(0);
    const nonce=crypto.getRandomValues(new Uint8Array(12));
    const aad=encode.encode('LGCAST02\n'+hex(current.sid)+'\n'+current.authority+'\n'+location.origin);
    ciphertext=new Uint8Array(await crypto.subtle.encrypt({name:'AES-GCM',iv:nonce,additionalData:aad,tagLength:128},key,clear));
    if(session!==current)throw new Error('cancelled');
    form.action='http://'+current.authority+'/receive';
    form.elements.namedItem('s').value=hex(current.sid);
    form.elements.namedItem('n').value=b64url(nonce);
    form.elements.namedItem('c').value=b64url(ciphertext);
    media.value='';prepared=true;send.disabled=false;
    status.textContent='Файл зашифрован. Нажмите «Отправить на ТВ». Содержимое передаётся только в виде шифротекста. Если браузер покажет предупреждение или заблокирует переход, остановитесь и не отключайте защиту.';
  }catch{
    if(session===current){destroySession();status.textContent='Файл не удалось подготовить. Выберите поддерживаемый формат и отсканируйте новый QR.';}
  }finally{if(bytes)bytes.fill(0);if(clear)clear.fill(0);if(ciphertext)ciphertext.fill(0);current.key.fill(0);}
});
form.addEventListener('submit',event=>{
  if(!prepared||!session||submitting||form.action!=='http://'+session.authority+'/receive'){event.preventDefault();return;}
  submitting=true;send.disabled=true;status.textContent='Передаётся зашифрованный файл. Проверьте экран телевизора.';
});
// Drop pending browser data on actual navigation/closing; never auto-send or retry.
window.addEventListener('pagehide',()=>{destroySession();});
window.addEventListener('pageshow',event=>{if(event.persisted){destroySession();status.textContent='Сканируйте новый QR.';}});
