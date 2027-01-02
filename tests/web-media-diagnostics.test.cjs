const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const {test}=require('node:test');
class Element{
 constructor(tag){this.tagName=tag;this.children=[];this.attributes={};this.listeners={};this.disabled=false;this.open=true;this.classList={add(){},remove(){},toggle(){}};}
 append(...nodes){this.children.push(...nodes);}replaceChildren(...nodes){this.children=nodes;}
 setAttribute(k,v){this.attributes[k]=String(v);}removeAttribute(k){delete this.attributes[k];}
 addEventListener(k,v){this.listeners[k]=v;}querySelectorAll(){return [];}
}
const script=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/web-settings.html'),'utf8').split('<script>')[1].split('</script>')[0];
function setup(language='ru-RU'){
 const calls=[],nodes=new Map(),storage=new Map(),downloads=[],timers=new Map();let response='Kinopoisk\nreal title: yes';let timer=0,resolvePending=null;
 const ctx={navigator:{language},location:{hash:'#'+'a'.repeat(32),pathname:'/'},
  document:{documentElement:{},listeners:{},addEventListener(k,v){this.listeners[k]=v;},getElementById(id){if(!nodes.has(id))nodes.set(id,new Element('div'));return nodes.get(id);},createElement(tag){const x=new Element(tag);if(tag==='a')x.click=()=>downloads.push({href:x.href,name:x.download});return x;}},
  sessionStorage:{setItem(k,v){storage.set(k,v)},getItem(k){return storage.get(k)||''},removeItem(k){storage.delete(k)}},
  history:{replaceState(){}},AbortController,Blob,URL:{createObjectURL(blob){downloads.push(blob);return 'blob:report'},revokeObjectURL(){}},setTimeout(fn,ms){timers.set(++timer,{fn,ms});return timer},clearTimeout(i){timers.delete(i)},console,confirm:()=>true,
  fetch:async(url,opts)=>{calls.push({url,opts});if(response===null)await new Promise(r=>resolvePending=r);return {status:200,ok:true,json:async()=>({report:response})};}};
 vm.createContext(ctx);
 vm.runInContext(script.slice(0,script.lastIndexOf('(async()=>{'))+'\nglobalThis.testAPI={requestMediaDiagnostics,end,clearDiagnosticsView,showWebTab};',ctx);
 return{ctx,nodes,storage,calls,downloads,timers,setResponse(r){response=r;},release(r){response=r;resolvePending();}};
}
test('no automatic diagnostic requests; explicit click uses protected API, plain text only, no storage',async()=>{
 for(const language of ['ru-RU','en-US']){
  const s=setup(language);assert.equal(s.calls.length,0);
  s.setResponse('<img src=x onerror=alert(1)>\nflags only');
  await s.nodes.get('mediaDiagnosticsRefresh').listeners.click();
  assert.equal(s.calls.length,1);const {url,opts}=s.calls[0];assert.equal(url,'/api/media-diagnostics');assert.equal(opts.method,'POST');assert.equal(opts.headers.Authorization,'Bearer '+'a'.repeat(32));assert.equal(opts.cache,'no-store');assert.equal(opts.body,'{}');
  assert.equal(s.nodes.get('mediaDiagnosticsReport').textContent,'<img src=x onerror=alert(1)>\nflags only');assert.equal(s.nodes.get('mediaDiagnosticsReport').innerHTML,undefined);
  assert.equal(s.storage.size,1);assert.equal(s.storage.has('tv-session'),true);
  const timer=[...s.timers.values()].find(x=>x.ms===60000);assert(timer);timer.fn();assert.equal(s.nodes.get('mediaDiagnosticsReport').textContent,'');
 }
});
test('download always requests fresh report; no old selection snapshot survives session end',async()=>{
 const s=setup();await s.nodes.get('mediaDiagnosticsRefresh').listeners.click();
 s.setResponse('VK Video\nflags only');await s.nodes.get('mediaDiagnosticsDownload').listeners.click();
 assert.equal(s.calls.length,2);assert.equal(await s.downloads[0].text(),'VK Video\nflags only');assert.equal(s.downloads[1].name,'LiquidGlassTV-media-diagnostics.txt');
 s.setResponse('');await s.nodes.get('mediaDiagnosticsRefresh').listeners.click();assert.equal(s.nodes.get('mediaDiagnosticsReport').textContent,'');assert.match(s.nodes.get('mediaDiagnosticsStatus').textContent,/Отчёта нет/);
 s.setResponse(null);const pending=s.nodes.get('mediaDiagnosticsRefresh').listeners.click();s.ctx.testAPI.end('offline');s.release('should not render');await pending;assert.equal(s.nodes.get('mediaDiagnosticsReport').textContent,'');assert.equal(s.nodes.get('mediaDiagnosticsRefresh').disabled,true);
});

test('closing the card and hiding the document clear the report and invalidate pending responses',async()=>{
 const s=setup();await s.nodes.get('mediaDiagnosticsRefresh').listeners.click();
 s.nodes.get('mediaDiagnosticsCard').open=false;s.nodes.get('mediaDiagnosticsCard').listeners.toggle();assert.equal(s.nodes.get('mediaDiagnosticsReport').textContent,'');
 s.nodes.get('mediaDiagnosticsCard').open=true;s.setResponse(null);const p=s.nodes.get('mediaDiagnosticsRefresh').listeners.click();s.ctx.document.hidden=true;s.ctx.document.listeners.visibilitychange();s.release('late response');await p;assert.equal(s.nodes.get('mediaDiagnosticsReport').textContent,'');
});
