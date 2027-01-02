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
  if([...q].length!==keys.length||keys.some(k=>q.getAll(k).length!==1)||q.get('v')!=='2')throw new Error('invalid QR');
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
// Use byte-derived type, not MIME or filename; iOS Photos/Safari can report empty or generic MIME.
function fileKind(bytes) {
  if(bytes.length<12)return 0;
  if(bytes[0]===255&&bytes[1]===216&&bytes[2]===255)return 1;
  if([137,80,78,71,13,10,26,10].every((x,i)=>bytes[i]===x))return 2;
  const view=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  const u32=i=>view.getUint32(i), four=i=>String.fromCharCode(...bytes.subarray(i,i+4));
  const mp4Brand=x=>x==='isom'||/^iso[2-9]$/.test(x)||['mp41','mp42','avc1','M4V ','M4VH','M4VP'].includes(x);
  const heifBrand=x=>['heic','heix','mif1','heim','heis'].includes(x);
  const unsupported=x=>['avif','avis','hevc','hevx','msf1','hevm','hevs'].includes(x);
  let p=0, boxes=0, ftyp=false,moov=false,mdat=false,meta=false,kind=0;
  while(p<bytes.length){
    if(++boxes>256||bytes.length-p<8)return 0;
    let size=u32(p),type=four(p+4),header=8;
    if(size===1){
      if(bytes.length-p<16||u32(p+8)!==0)return 0;
      size=u32(p+12);header=16;
    }else if(size===0)size=bytes.length-p;
    if(size<header||size>bytes.length-p)return 0;
    const payload=p+header,next=p+size;
    if(type==='ftyp'){
      if(ftyp||next-payload<8||(next-payload-8)%4!==0||(next-payload-8)/4>64)return 0;
      let quicktime=false,heif=false,mp4=false,badImage=false;
      const major=four(payload);
      for(let q=payload;q<next;q+=4){
        if(q===payload+4)continue;const brand=four(q);
        quicktime||=brand==='qt  ';heif||=heifBrand(brand);mp4||=mp4Brand(brand);badImage||=unsupported(brand);
      }
      if(badImage||quicktime&&heif||heif&&mp4||quicktime&&major!=='qt  ')return 0;
      kind=quicktime?5:heif?4:mp4?3:0;
      if(!kind)return 0;
      ftyp=true;
    }else if(type==='moov'){if(moov||next-payload<8)return 0;moov=true;}
    else if(type==='mdat'){if(next<=payload)return 0;mdat=true;}
    else if(type==='meta'){if(meta||next-payload<12)return 0;meta=true;}
    else if(!ftyp&&!['free','skip','wide'].includes(type))return 0;
    p=next;
  }
  if(!ftyp)return 0;
  return kind===4?(meta&&!moov&&mdat?4:0):(moov&&mdat?kind:0);
}
function isVideo(kind){return kind===3||kind===5;}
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
    if(!kind||bytes.length>(isVideo(kind)?MAX_VIDEO:MAX_IMAGE))throw new Error('format');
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
