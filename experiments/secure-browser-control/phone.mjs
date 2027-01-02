import {assertTrusted,decode,encode,verifyBootstrap,sealAnswer,sealPairingCode,rtcConfig,gather,validateSdp} from './protocol.mjs';
// Fixture origin is compile-time configuration, never supplied by QR. A production build
// must pin the verified static HTTPS project origin instead; no insecure fallback.
const TRUSTED_FIXTURE_ORIGIN='https://127.0.0.1:9443';
const status=document.getElementById('status'),form=document.getElementById('pairing'),link=document.getElementById('signal');
let bootstrap=null,peer=null,channel=null,expiry=null,sent=false;
function close(){clearTimeout(expiry);channel?.close();peer?.close();bootstrap=null;form.hidden=true;link.hidden=true;link.removeAttribute('href');}
window.addEventListener('pagehide',close);
try{
  assertTrusted(TRUSTED_FIXTURE_ORIGIN);
  const payload=location.hash.slice(1);
  // Remove QR secret from history/address immediately, before any interaction.
  history.replaceState(null,'',location.pathname);
  bootstrap=await verifyBootstrap(decode(payload),{allowTestLoopback:true});
  expiry=setTimeout(()=>{close();status.textContent='Session expired';},bootstrap.expires-Date.now());
  peer=new RTCPeerConnection(rtcConfig());
  peer.ondatachannel=event=>{
    channel=event.channel;
    if(channel.label!=='local-control'){close();status.textContent='Unexpected channel';return;}
    channel.onopen=()=>{link.hidden=true;link.removeAttribute('href');form.hidden=false;status.textContent='Authenticated local channel open';};
    channel.onclose=()=>{close();};
  };
  await peer.setRemoteDescription({type:'offer',sdp:bootstrap.offer});
  await peer.setLocalDescription(await peer.createAnswer());await gather(peer);
  validateSdp(peer.localDescription.sdp,'answer');
  const answer=await sealAnswer(bootstrap,peer.localDescription.sdp);
  // Local HTTP signaling receives encrypted answer only. No secret/code in this URL.
  link.href=bootstrap.signal+'#'+encode(answer);link.hidden=false;status.textContent='Encrypted signaling ready';
  form.addEventListener('submit',async event=>{
    event.preventDefault();
    if(sent||!bootstrap||channel?.readyState!=='open')return;
    const input=document.getElementById('code');
    const code=input.value;input.value='';
    try{
      const envelope=await sealPairingCode(bootstrap,code,Number(document.getElementById('pairPort').value),
        Number(document.getElementById('connectPort').value));
      if(sent||!bootstrap||channel.readyState!=='open')return;
      sent=true;channel.send(JSON.stringify(envelope));form.hidden=true;status.textContent='Encrypted proof sent';
    }catch{status.textContent='Invalid or expired request';}
  });
}catch{close();status.textContent='QR or HTTPS validation failed';}
