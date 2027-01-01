/* Exercise the actual embedded script, including +/- event handlers and serialized API requests.
 * A minimal DOM double avoids requiring a downloaded browser binary in Android CI environments. */
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {test} = require('node:test');

class Element {
    constructor(tag) {
        this.tagName = tag;
        this.children = [];
        this.attributes = {};
        this.listeners = {};
        this.disabled = false;
        this.value = '';
        this.classList = {add() {}, remove() {}, toggle() {}};
    }
    append(...children) { this.children.push(...children); }
    replaceChildren(...children) { this.children=children; }
    setAttribute(k,v) { this.attributes[k] = String(v); }
    removeAttribute(k) { delete this.attributes[k]; }
    addEventListener(name,fn) { this.listeners[name] = fn; }
    dispatch(event) { return this.listeners[event]?.({target:this}); }
    click() { if (!this.disabled) this.dispatch('click'); }
}
function find(root, predicate) {
    if (predicate(root)) return root;
    for (const child of root.children) {
        const match = find(child, predicate); if (match) return match;
    }
}
const script = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/web-settings.html'),'utf8')
    .split('<script>')[1].split('</script>')[0];

function setup(value, step=1, overrides={}) {
    const data = {id:'test_range',label:'Положение',group:'Clock',category:'Home',type:'range',min:0,max:100,step,suffix:'%',value,...overrides};
    const snapshot = {preview:'screen',settings:[data]};
    const nodes = new Map(), posts = [];
    let pending = null;
    const context = {
        navigator:{language:'ru-RU'},location:{hash:'#'+'a'.repeat(32),pathname:'/'},
        document:{documentElement:{},getElementById(id){if(!nodes.has(id))nodes.set(id,new Element('div'));return nodes.get(id);},createElement(tag){return new Element(tag);}},
        sessionStorage:{setItem(){},getItem(){return ''},removeItem(){}},history:{replaceState(){}},
        AbortController,setTimeout,clearTimeout,console,
        fetch:async(url,opts)=>{
            assert.equal(url,'/api/settings');assert.equal(opts.headers.Authorization,'Bearer '+'a'.repeat(32));
            assert.equal(opts.method,'POST');
            const update=JSON.parse(opts.body);posts.push(update);
            return new Promise(resolve=>{pending=()=>{data.value=update.value;resolve({status:200,ok:true,json:async()=>snapshot});};});
        }
    };
    vm.createContext(context);
    // Keep the embedded script's actual helpers, startup state and handlers; avoid its real page polling loop.
    const startup=script.lastIndexOf('(async()=>{');
    assert(startup>0);
    vm.runInContext(script.slice(0,startup)+'\nglobalThis.testAPI={render, stepRangeValue,presentText};',context);
    context.testAPI.render(snapshot);
    const controls=context.document.getElementById('controls');
    const minus=find(controls,n=>n.tagName==='button'&&n.textContent==='−');
    const plus=find(controls,n=>n.tagName==='button'&&n.textContent==='+');
    const thumb=find(controls,n=>n.tagName==='input'&&n.type==='range');
    const output=find(controls,n=>n.tagName==='output');
    const complete=async()=>{assert(pending);const done=pending;pending=null;done();await new Promise(r=>setImmediate(r));};
    return {minus,plus,thumb,output,posts,complete,controls,helpers:context.testAPI};
}

test('position plus and minus send exactly one percentage point and lock buttons while saving',async()=>{
    const s=setup(50);
    assert.equal(s.minus.attributes['aria-label'],'Уменьшить — Положение');
    assert.equal(s.plus.attributes['aria-controls'],'setting-test_range');
    assert.equal(s.thumb.step,1);
    s.plus.click();
    assert.deepEqual(s.posts,[{id:'test_range',value:51}]);
    assert.equal(s.output.textContent,'51%');
    assert.equal(s.minus.disabled,true);assert.equal(s.plus.disabled,true);
    s.plus.click();assert.equal(s.posts.length,1);
    await s.complete();
    assert.equal(s.minus.disabled,false);assert.equal(s.plus.disabled,false);
    s.minus.click();assert.deepEqual(s.posts.at(-1),{id:'test_range',value:50});
    await s.complete();
    assert.equal(s.output.textContent,'50%');
});

test('bounds clamp and disable only the unavailable direction once save finishes',async()=>{
    const s=setup(0);
    assert.equal(s.minus.disabled,true);s.minus.click();assert.equal(s.posts.length,0);
    s.plus.click();await s.complete();assert.equal(s.minus.disabled,false);
    const upper=setup(99);
    upper.plus.click();assert.equal(upper.posts.at(-1).value,100);await upper.complete();
    assert.equal(upper.plus.disabled,true);assert.equal(upper.minus.disabled,false);
    upper.plus.click();assert.equal(upper.posts.length,1);
});

test('glass keeps five-point steps; legacy off-grid values align in the requested direction',async()=>{
    const s=setup(80,5);assert.equal(s.thumb.step,5);
    s.plus.click();assert.equal(s.posts.at(-1).value,85);await s.complete();
    s.minus.click();assert.equal(s.posts.at(-1).value,80);await s.complete();
    assert.equal(s.helpers.stepRangeValue(78,0,100,5,1),80);
    assert.equal(s.helpers.stepRangeValue(78,0,100,5,-1),75);
    assert.equal(s.helpers.stepRangeValue(100,0,100,5,1),100);
});

test('range thumb is retained and changes continue through authenticated update path',async()=>{
    const s=setup(40);
    s.thumb.value=62;s.thumb.dispatch('input');assert.equal(s.output.textContent,'62%');
    assert.equal(s.posts.length,0);
    s.thumb.dispatch('change');assert.deepEqual(s.posts,[{id:'test_range',value:62}]);
    await s.complete();
    assert.equal(s.output.textContent,'62%');
});

test('phone settings expose the same named categories and keep controls in their group',()=>{
    const s=setup(50);
    const category=find(s.controls,n=>n.className==='category');
    const nav=find(s.controls,n=>n.className==='category-nav');
    assert(category);assert(nav);
    assert(find(category,n=>n.tagName==='h2'&&n.textContent==='Home'));
    assert(find(category,n=>n.tagName==='h3'&&n.textContent==='Clock'));
    assert(find(nav,n=>n.tagName==='button'&&n.textContent==='Home'));
    assert(find(category,n=>n===s.thumb));
});

test('display punctuation uses em dash and true minus without changing IDs or signed numeric API values',async()=>{
    const s=setup(-25,1,{min:-100,label:'Положение - экрана'});
    assert.equal(s.minus.attributes['aria-label'],'Уменьшить — Положение — экрана');
    assert.equal(s.output.textContent,'−25%');
    const label=find(s.controls,n=>n.tagName==='label'&&n.textContent==='Положение — экрана');
    assert(label);
    assert.equal(s.helpers.presentText('Wi-Fi, QR-код, com.example.app-1'),'Wi-Fi, QR-код, com.example.app-1');
    assert.equal(s.helpers.presentText('A – B'),'A — B');
    assert.equal(s.helpers.presentText('-'),'—');
    s.minus.click();assert.deepEqual(s.posts.at(-1),{id:'test_range',value:-26});
    await s.complete();
    assert.equal(s.output.textContent,'−26%');
});

test('screensaver choice renders both presentation modes and explanatory hint, not hardware types',async()=>{
    const data=setup("oled",1,{id:'display_type',type:'choice',label:'Поведение заставки',
        hint:'Для OLED рекомендуется анимация',options:[{label:'Статичная',value:'standard'},
            {label:'С анимацией',value:'oled'}]});
    const select=find(data.controls,n=>n.tagName==='select');
    assert(select);
    assert.deepEqual(select.children.map(n=>n.textContent),['Статичная','С анимацией']);
    assert.equal(select.value,'"oled"');
    const hint=find(data.controls,n=>n.className==='setting-hint');
    assert.equal(hint.textContent,'Для OLED рекомендуется анимация');
    assert.equal(select.attributes['aria-describedby'],hint.id);
    select.value='"standard"';select.dispatch('change');
    assert.deepEqual(data.posts.at(-1),{id:'display_type',value:'standard'});
    await data.complete();
    assert.equal(select.value,'"standard"');
});
