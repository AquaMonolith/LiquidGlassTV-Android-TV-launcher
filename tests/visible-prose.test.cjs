const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {test} = require('node:test');
const root = path.join(__dirname, '..');

// Only separators in displayed prose: neither Markdown syntax nor word-internal hyphens.
const badSeparator = /[\p{Zs}\t]+[-–][\p{Zs}\t]+/u;
const badPlaceholder = /(^|:\s+)(?:--?|–)$/u;

function filesUnder(dir) {
    return fs.readdirSync(dir, {withFileTypes:true}).flatMap(entry => {
        const name = path.join(dir, entry.name);
        return entry.isDirectory() ? filesUnder(name) : [name];
    });
}

test('launcher and updater resources use real dashes in displayed prose',()=>{
    for (const app of ['app','updater']) {
        for(const file of filesUnder(path.join(root,app,'src/main/res'))){
            if(!file.endsWith('.xml'))continue;
            const source=fs.readFileSync(file,'utf8');
            // Check string/array text and literal text attributes, not XML comments,
            // resource names or layout dimensions.
            const texts=[...source.matchAll(/<(?:string|item)\b[^>]*>([^<>]+)<\/(?:string|item)>/gu),
                ...source.matchAll(/android:(?:text|contentDescription|hint)="([^"]+)"/gu)];
            for(const [,value] of texts){
                assert(!badSeparator.test(value)&&!badPlaceholder.test(value.trim()),file+': '+value);
            }
        }
    }
});

test('project descriptions and release prose retain proper punctuation',()=>{
    for(const name of ['README.md','README.en.md']){
        let fenced=false;
        for(const line of fs.readFileSync(path.join(root,name),'utf8').split(/\r?\n/)){
            if(line.trimStart().startsWith('```')) {fenced=!fenced;continue;}
            if(fenced)continue;
            const prose=line.replace(/^\s*[-*+]\s+/, '');
            assert(!badSeparator.test(prose),name+': '+line);
        }
    }
    const workflow=fs.readFileSync(path.join(root,'.github/workflows/android.yml'),'utf8');
    const notes=workflow.split('          body: |\n')[1].split('          files: |')[0].trim();
    assert(notes.includes('• '));
    for(const line of notes.split(/\r?\n/)){
        const prose=line.trim();
        assert(!prose.startsWith('- '),prose);
        assert(!badSeparator.test(prose),prose);
    }
});
