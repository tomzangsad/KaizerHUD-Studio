"""Lists the sets of sets.txt in the app (Menu from Template): id|name|pages|F full screen / M real mouse|text|needs|command"""
from pathlib import Path
R=Path(__file__).resolve();f=R.parents[2]/'ui/js/guistudio/gs_template_dialog.js';s=f.read_text(encoding='utf-8');t=''
for l in (R.parent/'sets.txt').read_text(encoding='utf-8').splitlines():
    if not l.strip():continue
    i,n,p,m,d,need,cmd=l.split('|')
    if f"id: '{i}'" in s:continue
    t+=f"        {{\n            id: '{i}',\n            name: '{n}',\n            pages: {p},\n            ownMotion: true,\n            badge: '{'Full screen' if m=='F' else 'Real mouse'} · Java + Bedrock · {p} Page{'' if p=='1' else 's'}',\n            desc: '{d} Needs {need}. Open with {cmd}'\n        }},\n"
f.write_text(s.replace("    const SETS = [\n","    const SETS = [\n"+t,1),encoding='utf-8')
print(t.count('id:'),'sets added')
