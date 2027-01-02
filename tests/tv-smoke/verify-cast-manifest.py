#!/usr/bin/env python3
"""Check merged RELEASE manifest, not just source XML or preview-only build."""
import re
import sys
from pathlib import Path
lines=Path(sys.argv[1]).read_text().splitlines()
sections=[]
for i,line in enumerate(lines):
    m=re.match(r"^(\s*)E: activity(?:\s|$)",line)
    if not m:continue
    indent=len(m.group(1));block=[]
    for nxt in lines[i+1:]:
        if nxt.lstrip().startswith("E: ") and len(nxt)-len(nxt.lstrip())<=indent:break
        block.append(nxt)
    sections.append("\n".join(block))
receiver=[x for x in sections if "PhoneCastActivity" in x]
assert len(receiver)==1,"one embedded receiver Activity required"
assert re.search(r"android:exported[^\n]*\(type 0x12\)0x0(?:\s|$)",receiver[0]),"receiver must be nonexported"
assert "android.intent.action.MAIN" not in receiver[0] and "android.intent.category.HOME" not in receiver[0] and "android.intent.category.LEANBACK_LAUNCHER" not in receiver[0],"embedded receiver must not own an intent filter"
assert len([x for x in sections if "MainActivity" in x and "android.intent.category.HOME" in x])==1,"main HOME contract changed"
assert not any("PcCastActivity" in x or "MiracastReceiver" in x for x in sections),"unrelated experimental Activity shipped"
print("PASS release contains one private embedded PhoneCastActivity and original HOME")
