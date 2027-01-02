// Untrusted HTTP courier. Its only payload is an authenticated ciphertext sealed by
// the trusted HTTPS page. It never has the QR secret or pairing code.
const status=document.getElementById('status');
try{
  const opaque=location.hash.slice(1);
  history.replaceState(null,'',location.pathname);
  if(!/^[A-Za-z0-9_-]{1,24000}$/.test(opaque))throw new Error('Bad signaling envelope');
  const response=await fetch('/answer',{method:'POST',headers:{'Content-Type':'text/plain'},body:opaque,cache:'no-store'});
  if(!response.ok)throw new Error('Forwarding failed');
  status.textContent='Encrypted signaling forwarded. Return to secure tab.';
}catch{status.textContent='Signaling failed';}
