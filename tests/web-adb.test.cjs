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
function setup(data,language='ru-RU'){
 const posts=[],gets=[],nodes=new Map(),storage=new Map();
 const ctx={navigator:{language},location:{hash:'#'+'a'.repeat(32),pathname:'/'},
  document:{documentElement:{},getElementById(id){if(!nodes.has(id))nodes.set(id,new Element('div'));return nodes.get(id);},createElement(tag){return new Element(tag);}},
  sessionStorage:{setItem(k,v){storage.set(k,v)},getItem(k){return storage.get(k)||''},removeItem(k){storage.delete(k)}},
  history:{replaceState(){}},AbortController,setTimeout,clearTimeout,console,confirm:()=>true,
  fetch:async(url,opts)=>{
   assert.equal(url,'/api/adb');assert.equal(opts.headers.Authorization,'Bearer '+'a'.repeat(32));
   if(opts.method==='POST')posts.push(JSON.parse(opts.body));else gets.push(url);
   return {status:200,ok:true,json:async()=>data};
  }};
 vm.createContext(ctx);
 vm.runInContext(script.slice(0,script.lastIndexOf('(async()=>{'))+'\nglobalThis.testAPI={loadAdb,adbRequest,renderAdb};',ctx);
 return {ctx,posts,gets,nodes,rows:()=>nodes.get('adbRows')};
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

function textTree(node){return [node.textContent||'',...node.children.map(textTree)].join(' ');}
test('Android 14 uses honest bilingual status; details and package IDs are help-only',async()=>{
 const data={sdk:34,model:'MiTV-AFMU0',firmware:'UKG3.250826.001.V816.0.11.0.UZFAABX',supported:false,connected:false,busy:false,nonce:'n',packages:[pkg]};
 for(const [language,status,mode,refresh] of [
  ['ru-RU','Сопряжение пока недоступно','Только просмотр','Обновить статус ADB'],
  ['en-US','Pairing is not available yet','Read-only','Refresh ADB status']]){
  const s=setup(data,language);await s.ctx.testAPI.loadAdb();
  assert.equal(s.nodes.get('adbStatus').textContent,status);
  assert.equal(s.nodes.get('adbMode').textContent,mode);
  assert.equal(s.nodes.get('adbDevice').textContent,'MiTV-AFMU0 · Android 14');
  assert.equal(s.nodes.get('adbRefresh').attributes['aria-label'],refresh);
  assert.match(textTree(s.nodes.get('adbInfoBody')),/UKG3.*com\.miui\.tv\.analytics/);
  assert.doesNotMatch(textTree(s.rows()),/UKG3|com\.miui\.tv\.analytics/);
  assert.equal(s.rows().buttons().length,0);
  assert.deepEqual(s.gets,['/api/adb']);assert.equal(s.posts.length,0);
 }
});
test('modern Android stays read-only even with incorrectly advertised legacy support',async()=>{
 const s=setup({sdk:34,model:'MiTV-AFMU0',firmware:'unknown',supported:true,connected:false,busy:false,nonce:'n',packages:[pkg]});
 await s.ctx.testAPI.loadAdb();assert.equal(s.rows().buttons().length,0);
 await s.ctx.testAPI.adbRequest('connect');await s.ctx.testAPI.adbRequest('prepare_disable',pkg.package);assert.equal(s.posts.length,0);
});
test('supported legacy profile retains explicit connect and short warning',async()=>{
 const s=setup({sdk:28,model:'MIBOX3',firmware:'PI.3934',supported:true,connected:false,busy:false,status:'idle',nonce:'n',packages:[pkg]});
 await s.ctx.testAPI.loadAdb();assert.equal(s.nodes.get('adbMode').textContent,'Эксперимент');
 const buttons=s.rows().buttons();assert.equal(buttons.length,1);assert.equal(buttons[0].textContent,'Подключить ADB');
 assert.match(textTree(s.rows()),/Подтвердите на ТВ/);assert.match(textTree(s.nodes.get('adbInfoBody')),/разрешите временный ключ/);
 await s.ctx.testAPI.adbRequest('connect');assert.deepEqual(s.posts,[{action:'connect',confirm:true,nonce:'n'}]);
});

test('disconnecting and prior-session operation stay busy with no action buttons',async()=>{
 for(const [language,status,expected] of [
  ['ru-RU','disconnecting','Отключение после проверки результата'],
  ['en-US','disconnecting','Disconnect requested · waiting for verification'],
  ['ru-RU','operation_pending','Ещё проверяется другая операция с пакетом'],
  ['en-US','operation_pending','Another package change is still being verified']]){
  const s=setup({sdk:28,model:'MIBOX3',firmware:'PI.3934',supported:true,connected:status==='disconnecting',busy:true,status,nonce:'n',packages:[pkg]},language);
  await s.ctx.testAPI.loadAdb();assert.equal(s.nodes.get('adbStatus').textContent,expected);
  assert.equal(s.rows().buttons().length,0);
  await s.ctx.testAPI.adbRequest('disconnect');await s.ctx.testAPI.adbRequest('connect');await s.ctx.testAPI.adbRequest('prepare_disable',pkg.package);
  assert.equal(s.posts.length,0);
 }
});
