const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const {test}=require('node:test');
class Element{
 constructor(tag){this.tagName=tag;this.children=[];this.attributes={};this.listeners={};this.disabled=false;this.classList={add(){},remove(){},toggle(){}};}
 append(...nodes){this.children.push(...nodes);}replaceChildren(...nodes){this.children=nodes;}
 setAttribute(k,v){this.attributes[k]=String(v);}removeAttribute(k){delete this.attributes[k];}
 addEventListener(k,v){this.listeners[k]=v;}querySelectorAll(){return [];}
 buttons(){return this.children.flatMap(c=>[...(c.tagName==='button'?[c]:[]),...c.buttons()]);}
}
const script=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/web-settings.html'),'utf8').split('<script>')[1].split('</script>')[0];
function setup(data){
 const posts=[],nodes=new Map(),storage=new Map();
 const ctx={navigator:{language:'ru-RU'},location:{hash:'#'+'a'.repeat(32),pathname:'/'},
  document:{documentElement:{},getElementById(id){if(!nodes.has(id))nodes.set(id,new Element('div'));return nodes.get(id);},createElement(tag){return new Element(tag);}},
  sessionStorage:{setItem(k,v){storage.set(k,v)},getItem(k){return storage.get(k)||''},removeItem(k){storage.delete(k)}},
  history:{replaceState(){}},AbortController,setTimeout,clearTimeout,console,confirm:()=>true,
  fetch:async(url,opts)=>{
   assert.equal(url,'/api/adb');assert.equal(opts.headers.Authorization,'Bearer '+'a'.repeat(32));
   if(opts.method==='POST')posts.push(JSON.parse(opts.body));
   return {status:200,ok:true,json:async()=>data};
  }};
 vm.createContext(ctx);
 vm.runInContext(script.slice(0,script.lastIndexOf('(async()=>{'))+'\nglobalThis.testAPI={loadAdb,adbRequest,renderAdb};',ctx);
 return {ctx,posts,rows:()=>nodes.get('adbRows')};
}
const pkg={package:'com.miui.tv.analytics',label:'Analytics',enabled:true,canDisable:true,canRestore:true};
test('unsupported Android 11/14 firmware remains read-only even with errant package flags',async()=>{
 for(const sdk of [30,34]){
  const s=setup({sdk,model:'Android TV',firmware:'unknown',supported:false,connected:false,busy:false,nonce:'n',packages:[pkg]});
  await s.ctx.testAPI.loadAdb();
  assert.equal(s.rows().buttons().length,0);
  await s.ctx.testAPI.adbRequest('connect');await s.ctx.testAPI.adbRequest('prepare_disable',pkg.package);
  assert.equal(s.posts.length,0);
 }
});
test('prepared copy requires explicit download UI before mutation and protocol nonce',async()=>{
 const data={sdk:28,model:'MIBOX3',firmware:'PI.3934',supported:true,connected:true,busy:false,nonce:'n',
  packages:[pkg],prepared:{package:pkg.package,action:'disable'}};
 const s=setup(data);await s.ctx.testAPI.loadAdb();
 const buttons=s.rows().buttons();
 assert(buttons.some(b=>/Скачать копию/.test(b.textContent)));
 assert(buttons.find(b=>/Файл сохранён/.test(b.textContent)).disabled);
 await s.ctx.testAPI.adbRequest('disable',pkg.package);assert.equal(s.posts.length,0);
 await s.ctx.testAPI.adbRequest('shell',pkg.package);assert.equal(s.posts.length,0);
 await s.ctx.testAPI.adbRequest('prepare_disable',pkg.package);
 assert.deepEqual(s.posts,[{action:'prepare_disable',confirm:true,nonce:'n',package:pkg.package}]);
});
