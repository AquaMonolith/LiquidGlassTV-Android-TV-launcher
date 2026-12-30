const assert=require('node:assert/strict');
const fs=require('node:fs');const path=require('node:path');const vm=require('node:vm');const {test}=require('node:test');
class Element{
 constructor(tag){this.tagName=tag;this.children=[];this.attributes={};this.listeners={};this.disabled=false;this.classList={add(){},remove(){},toggle(){}};}
 append(...nodes){this.children.push(...nodes);}replaceChildren(...nodes){this.children=nodes;}
 setAttribute(k,v){this.attributes[k]=String(v);}removeAttribute(k){delete this.attributes[k];}
 addEventListener(k,v){this.listeners[k]=v;}querySelectorAll(){return [];}
}
const script=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/web-settings.html'),'utf8').split('<script>')[1].split('</script>')[0];
const backup=id=>({kind:'liquidglasstv-settings-backup',id,createdAt:1700000000000,settings:{show_clock:true},system:null,normalized:[]});
function setup(){
 const posts=[],nodes=new Map(),storage=new Map();let response;
 const ctx={navigator:{language:'ru-RU'},location:{hash:'#'+'a'.repeat(32),pathname:'/'},
  document:{documentElement:{},getElementById(id){if(!nodes.has(id))nodes.set(id,new Element('div'));return nodes.get(id);},createElement(tag){return new Element(tag);}},
  sessionStorage:{setItem(k,v){storage.set(k,v)},getItem(k){return storage.get(k)||''},removeItem(k){storage.delete(k)}},
  history:{replaceState(){}},AbortController,setTimeout,clearTimeout,console,confirm:()=>true,
  fetch:async(url,opts)=>{
   assert.equal(opts.headers.Authorization,'Bearer '+'a'.repeat(32));
   if(opts.method==='POST'){
    const body=JSON.parse(opts.body);posts.push({url,body});
    if(url==='/api/settings')return new Promise(resolve=>{response=()=>resolve({status:200,ok:true,json:async()=>({settings:[],preview:'screen',backup:backup('server-before'),currentBackup:backup('after')})});});
    if(body.action==='verify')return {status:200,ok:true,json:async()=>({valid:true,normalized:0,hasSystem:false})};
    if(body.action==='restore')return {status:200,ok:true,json:async()=>({restored:true,backup:backup('restore-before')})};
    throw Error('Unexpected');
   }
   return {status:200,ok:true,json:async()=>({settings:[],preview:'screen',backup:backup('restore-before'),currentBackup:backup('after-restore')})};
  }};
 vm.createContext(ctx);
 vm.runInContext(script.slice(0,script.lastIndexOf('(async()=>{'))+'\nglobalThis.testAPI={saveBackupResponse,send,verifyBackup,restoreBackup,end};',ctx);
 return {ctx,posts,storage,complete:()=>{assert(response);response();}};
}
test('phone caches pre-change backup before POST and exact server-prior backup after response',async()=>{
 const s=setup();
 s.ctx.testAPI.saveBackupResponse({currentBackup:backup('cached-before')});
 const task=s.ctx.testAPI.send('show_clock',false);
 assert.equal(JSON.parse(s.storage.get('tv-last-backup')).id,'cached-before');
 assert.equal(s.posts[0].url,'/api/settings');s.complete();await task;
 assert.equal(JSON.parse(s.storage.get('tv-last-backup')).id,'server-before');
 s.ctx.testAPI.end('offline');
 assert.equal(s.ctx.document.getElementById('backupDownloadLast').disabled,false);
 assert.equal(s.ctx.document.getElementById('backupApply').disabled,true);
});
test('import verifies before any restore and sends explicit confirmation',async()=>{
 const s=setup(),copy=backup('imported');
 await s.ctx.testAPI.verifyBackup({size:100,text:async()=>JSON.stringify(copy)});
 assert.equal(s.posts.length,1);assert.equal(s.posts[0].body.action,'verify');
 assert.equal(s.ctx.document.getElementById('backupApply').disabled,false);
 await s.ctx.testAPI.restoreBackup(copy);
 assert.equal(s.posts[1].body.action,'restore');assert.equal(s.posts[1].body.confirm,true);
 assert.equal(JSON.parse(s.storage.get('tv-last-backup')).id,'restore-before');
});
test('oversize import never sends network request',async()=>{
 const s=setup();await s.ctx.testAPI.verifyBackup({size:49*1024,text:async()=>'{x}'});
 assert.equal(s.posts.length,0);assert.equal(s.ctx.document.getElementById('backupApply').disabled,true);
});
