/* Exercise the embedded UI's actual action handler without needing an Android TV/browser binary. */
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const {test}=require('node:test');
class Element{
 constructor(tag){this.tagName=tag;this.children=[];this.attributes={};this.listeners={};this.disabled=false;this.classList={add(){},remove(){},toggle(){}};}
 append(...nodes){this.children.push(...nodes);}
 replaceChildren(...nodes){this.children=nodes;}
 setAttribute(k,v){this.attributes[k]=String(v);}
 removeAttribute(k){delete this.attributes[k];}
 addEventListener(k,v){this.listeners[k]=v;}
 querySelectorAll(){const out=[];for(const c of this.children){if(c.tagName==='button'&&c.attributes['data-opt-action'])out.push(c);out.push(...c.querySelectorAll());}return out;}
}
const script=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/web-settings.html'),'utf8').split('<script>')[1].split('</script>')[0];
function setup(approved){
 const posts=[],prompts=[],nodes=new Map();
 const data={recommended:[{package:'com.google.android.feedback',label:'Feedback',enabled:true,actions:['disable']}],
  manual:[{package:'com.vendor.unknown',label:'Unknown',enabled:true,actions:['disable']}],
  protected:[{package:'com.google.android.gms',label:'Play services',enabled:true,actions:['disable']}],
  history:[],pending:null,checksComplete:true};
 const context={navigator:{language:'ru-RU'},location:{hash:'#'+'a'.repeat(32),pathname:'/'},
  document:{documentElement:{},getElementById(id){if(!nodes.has(id))nodes.set(id,new Element('div'));return nodes.get(id);},createElement(tag){return new Element(tag);}},
  sessionStorage:{setItem(){},getItem(){return ''},removeItem(){}},history:{replaceState(){}},
  AbortController,setTimeout,clearTimeout,console,
  confirm(text){prompts.push(text);return approved;},
  fetch:async(url,opts)=>{
   assert.equal(url,'/api/optimization');assert.equal(opts.headers.Authorization,'Bearer '+'a'.repeat(32));
   if(opts.method==='POST'){posts.push(JSON.parse(opts.body));data.pending={package:'com.google.android.feedback'};return {status:200,ok:true,json:async()=>({status:'opened'})};}
   return {status:200,ok:true,json:async()=>data};
  }};
 vm.createContext(context);
 vm.runInContext(script.slice(0,script.lastIndexOf('(async()=>{'))+'\nglobalThis.testAPI={optimizerGroup,loadOptimizer,openOptimizerCard};',context);
 return {context,data,posts,prompts};
}
test('manual and protected groups never expose mutation buttons even if metadata erroneously includes actions',()=>{
 const s=setup(false),ui=s.context.testAPI;
 assert.equal(ui.optimizerGroup('manual',s.data.manual,'manual',true).querySelectorAll().length,0);
 assert.equal(ui.optimizerGroup('protected',s.data.protected,'protected',true).querySelectorAll().length,0);
 assert.equal(ui.optimizerGroup('recommended',s.data.recommended,'recommended',true).querySelectorAll().length,1);
});
test('user-app group exposes only separate uninstall action; system group cannot offer uninstall',()=>{
 const s=setup(false),ui=s.context.testAPI;
 const item={package:'com.example.player',label:'Player',enabled:true,actions:['disable','uninstall']};
 assert.equal(ui.optimizerGroup('user',[item],'user',true).querySelectorAll().length,1);
 assert.equal(ui.optimizerGroup('recommended',[item],'recommended',true).querySelectorAll()[0].attributes['data-opt-action'],'disable');
});
test('phone confirmation is per exact action and canceled request never sends POST',async()=>{
 const s=setup(false);
 await s.context.testAPI.loadOptimizer();
 await s.context.testAPI.openOptimizerCard(s.data.recommended[0],'disable');
 assert.equal(s.posts.length,0);assert.match(s.prompts[0],/com\.google\.android\.feedback/);
 await s.context.testAPI.openOptimizerCard(s.data.recommended[0],'shell');
 assert.equal(s.posts.length,0);
});
test('confirmed request opens one system card, waits for return and prevents another request',async()=>{
 const s=setup(true);
 await s.context.testAPI.loadOptimizer();
 await s.context.testAPI.openOptimizerCard(s.data.recommended[0],'disable');
 await new Promise(r=>setImmediate(r));
 assert.deepEqual(s.posts,[{package:'com.google.android.feedback',action:'disable',confirm:true}]);
 const status=s.context.document.getElementById('optimizerStatus').textContent;
 assert.match(status,/не подтверждено/);
 await s.context.testAPI.openOptimizerCard(s.data.recommended[0],'disable');
 assert.equal(s.posts.length,1);
});
