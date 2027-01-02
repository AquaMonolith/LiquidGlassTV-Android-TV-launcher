// TEST ONLY. In real product this role belongs to trusted native Android code,
// NOT to JavaScript served on an unauthenticated HTTP page.
import {makeBootstrap,encode,decode,TvSession,rtcConfig,gather,validateSdp} from './protocol.mjs';
const status=document.getElementById('status');
const peer=new RTCPeerConnection(rtcConfig()),channel=peer.createDataChannel('local-control',{ordered:true});
let session=null,qr=null,expiry=null,poll=null,proof=false,hostPair=false;
function close(){clearInterval(poll);clearTimeout(expiry);session?.close();session=null;qr=null;channel.close();peer.close();}
window.addEventListener('pagehide',close);
await peer.setLocalDescription(await peer.createOffer());await gather(peer);
validateSdp(peer.localDescription.sdp,'offer');
let bootstrap=await makeBootstrap(peer.localDescription.sdp,location.origin+'/signal',{allowTestLoopback:true});
session=new TvSession(bootstrap);
qr='https://127.0.0.1:9443/#'+encode(bootstrap);
expiry=setTimeout(close,bootstrap.expires-Date.now());bootstrap=null;status.textContent='QR ready';
async function checkHostPair(){
  const stats=await peer.getStats();
  for(const item of stats.values())if(item.type==='transport'&&item.selectedCandidatePairId){
    const pair=stats.get(item.selectedCandidatePairId),local=stats.get(pair?.localCandidateId),remote=stats.get(pair?.remoteCandidateId);
    hostPair=local?.candidateType==='host'&&remote?.candidateType==='host';
  }
  if(!hostPair)for(const item of stats.values())if(item.type==='candidate-pair'&&item.nominated&&item.state==='succeeded'){
    hostPair=stats.get(item.localCandidateId)?.candidateType==='host'&&stats.get(item.remoteCandidateId)?.candidateType==='host';
  }
  return hostPair;
}
channel.onopen=()=>{status.textContent='Local encrypted channel open';};
channel.onmessage=async event=>{
  try{
    if(!session||proof)return;
    const data=await session.control(JSON.parse(event.data));
    // Fixture proof only: no ADB API, no shell, no live device, no secret logged.
    proof=data.code==='314159'&&data.pairPort===37001&&data.connectPort===37002;
    status.textContent=proof?'Encrypted mock proof accepted':'Invalid mock proof';data.code='';
    session.close();qr=null;channel.close();
  }catch{status.textContent='Rejected control frame';}
};
poll=setInterval(async()=>{
  if(!session)return;
  try{
    const response=await fetch('/pending',{cache:'no-store'});
    if(response.status===204)return;
    const opaque=await response.text();
    const answer=await session.answer(decode(opaque));
    clearInterval(poll);qr=null;await peer.setRemoteDescription(answer);
  }catch{status.textContent='Rejected signaling envelope';}
},250);
// Test harness simulates scanning the native TV QR; never serve QR on HTTP in production.
window.tvFixture={qr:()=>qr,proof:()=>proof,hostPair:checkHostPair,close};
