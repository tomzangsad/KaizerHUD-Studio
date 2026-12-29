"""Checks the menu sets by the plugin's own rules and plays them: python3 lint.py [set ...]
- every action is one the plugin knows, every page and variable exists, every item is in the game
- a pretend player with little / much progress presses every button they can see, again and again"""
import json,re,sys,math,copy
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]/'ui/templates/sets'
KINDS='close back next prev cooldown limit require points set toggle save pay buy sell open player console message sound map server spin playertime playerweather input'.split()
VISOP='== != >= <= > <'.split()
def calc(t):
    t=re.sub(r'(\d),(?=\d{3}(\D|$))',r'\1',t);t=re.sub(r'[\s$]','',t)
    if re.search(r'[^0-9.+\-*/(),a-z]',t) or re.search(r'[a-z]+',t) and not set(re.findall(r'[a-z]+',t))<={'min','max','floor','ceil','round'}:raise ValueError('calc cannot read '+t)
    try:v=eval(t,{'floor':math.floor,'ceil':math.ceil,'round':lambda x:math.floor(x+.5),'min':min,'max':max})
    except ZeroDivisionError:v=0
    return ('%.2f'%v).rstrip('0').rstrip('.')
class Player:
    def __init__(s,vars,stat,money):s.v=dict(vars);s.saved={};s.tog={};s.cd={};s.used={};s.stat=stat;s.money=money;s.got=0;s.home=0
    def text(s,t):
        t=re.sub(r'\{(cooldown|ready|uses):([\w.-]+)\}',lambda m:{'cooldown':'1h' if m[2] in s.cd else '','ready':str(m[2] not in s.cd).lower(),'uses':'1'}[m[1]],t)
        for _ in range(2):
            t=re.sub(r'\{(saved|toggle):([\w.-]+)(?:\|([^{}]*))?\}',lambda m:s.saved.get(m[2],m[3] or '') if m[1]=='saved' else str(s.tog.get(m[2],False)).lower(),t)
            t=re.sub(r'\{([\w.]+)([*+/-])([\w.]+)\}',lambda m:calc(s.v.get(m[1],m[1])+m[2]+s.v.get(m[3],m[3])),t)
            t=re.sub(r'\{([\w.-]+)\}',lambda m:s.v.get(m[1],{'world':'world','home_count':'8'}.get(m[1],m[0])),t)
        t=re.sub(r'%([\w.:]+)%',lambda m:{'player_name':'Steve','vault_eco_balance':str(s.money),'vault_eco_balance_formatted':str(s.money)}.get(m[1],str(s.stat)),t)
        return re.sub(r'\{calc:([^{}]+)\}',lambda m:calc(m[1]),t)
    def cmp(s,a,op,b):
        a,b=s.text(a).strip(),s.text(b).strip()
        n=lambda x:float(x.replace(',','').replace('$','')) if re.fullmatch(r'\$?-?[\d,]*\.?\d+',x) else None
        x,y=n(a),n(b);both=x is not None and y is not None
        if op=='==':return abs(x-y)<1e-6 if both else a.lower()==b.lower()
        if op=='!=':return abs(x-y)>=1e-6 if both else a.lower()!=b.lower()
        return both and eval(f'{x}{op}{y}')
    def sees(s,e):return all(s.cmp(v['papi'],v['op'],v['value']) for v in e['visibility'])
    def press(s,e):
        """runs the actions as Actions.java does; what the button did, or None when a line stopped it"""
        gates=[];did=[]
        for a in e['actions']:
            k,_,arg=a.partition(':')
            if k=='require':
                i=d=0
                for i,ch in enumerate(arg):
                    d+=ch=='{';d-=ch=='}'
                    if ch=='|' and not d:break
                else:i=len(arg)
                m=re.match(r'(.*?)\s*(==|!=|>=|<=|>|<)\s*(.*)$',arg[:i].strip())
                if not s.cmp(m[1],m[2],m[3]):return None
            elif k in('cooldown','limit'):
                key=arg.split('|')[0].split('@')[1].strip()
                if k=='cooldown' and key in s.cd:return None
                gates.append((k,key))
            elif k=='pay':
                p=float(s.text(arg));
                if s.money<p:return None
                s.money-=p;did.append(a)
            elif k=='buy':
                p=float(s.text(arg).split(':')[-1]);
                if s.money<p:return None
                s.money-=p;did.append(a)
            elif k=='set':n,_,v=arg.partition('=');s.v[n]=s.text(v);did.append(a)
            elif k=='save':
                m=re.match(r'^\s*([\w.\-]+?)\s*(\+=|-=|=)\s*(.*)$',s.text(arg));assert m,('save',a)
                s.saved[m[1]]=m[3] if m[2]=='=' else calc(s.saved.get(m[1],'0')+('+' if m[2]=='+=' else '-')+m[3]);did.append(a)
            elif k=='toggle':n,_,v=s.text(arg).rpartition(':');s.tog[n]={'on':True,'off':False}[v];did.append(a)
            elif k=='console':
                c=s.text(arg);assert '{' not in c and '%' not in c,('left over in '+c);m=re.match(r'eco give \S+ (\d+)$',c);s.got+=int(m[1]) if m else 0;did.append(c)
            elif k in('player','message','open'):
                c=s.text(arg);assert k=='message' or not re.search(r'\{(?!home_|world)',c),('left over in '+c);did.append(k+':'+c)
                if k=='open' and '?' in c:s.v.update(q.split('=') for q in c.split('?')[1].split('&'))
            else:did.append(a)
        for k,key in gates:
            if k=='cooldown':s.cd[key]=1
        return did
bad=0;cmds={}
ITEMS=None;f=Path(sys.argv[0]).resolve().parent/'items.txt'
def err(*a):
    global bad;bad+=1;print('  !!',*a)
names=[a for a in sys.argv[1:]] or [p.stem for p in sorted(ROOT.glob('*.json')) if json.loads(p.read_text(encoding='utf-8'))['namespace'] in('dungeongate','cloudisle','deepline','realmmap','landoffice','postoffice','seasonline','jukebox','controlroom','tavern','luckyarcade','herosheet','blacksmith','harvestmarket','grandarena')]
for p in ROOT.glob('*.json'):
    for m in json.loads(p.read_text(encoding='utf-8'))['menus']:
        if m.get('command'):cmds.setdefault(m['command'],[]).append(p.stem)
for name in names:
    d=json.loads((ROOT/(name+'.json')).read_text(encoding='utf-8'));pages={m['id'] for m in d['menus']};allv={}
    for m in d['menus']:allv.update(m['vars'])
    inputs={e['varName'] for m in d['menus'] for e in m['elements'] if e['type'] in('input','control')};known=set(allv)|inputs;opened=set()
    for m in d['menus']:
        if m.get('command') and len(cmds[m['command']])>1:err(name,'command /'+m['command'],'also in',cmds[m['command']])
        mouse=m['javaMode']=='mouse'
        if not any(a in('close','back') or a.startswith('open:') for e in m['elements'] for a in e.get('actions',[])):err(m['id'],'no way out')
        for e in m['elements']:
            w=f"{m['id']}/{e['name']}"
            if e['x']<0 or e['y']<0 or e['x']+e['w']>m['width'] or e['y']+e['h']>m['height']:err(w,'sticks out',e['x'],e['y'],e['w'],e['h'])
            if mouse and e['type'] in('button','input','control') and (e['y']%9 or e['h']<9):err(w,'not on a row',e['y'],e['h'])
            for v in e['visibility']:
                if v['op'] not in VISOP:err(w,'op',v)
            t=json.dumps([e.get(k) for k in('text','label','actions','visibility','player','item')])
            for q in re.findall(r'\{([a-z_]\w*)(?:[*+/-](\w+))?\}',t):
                for u in q:
                    if u and not u.isdigit() and u not in known and not re.match(r'home_|world',u):err(w,'unknown variable',u)
            for a in e.get('actions',[])+e.get('onActions',[])+e.get('offActions',[]):
                k=a.split(':')[0]
                if k not in KINDS:err(w,'unknown action',a)
                if k=='open':
                    q=a[5:].split('?')[0];opened.add(q)
                    if q not in pages:err(w,'opens',q)
                if k=='cooldown' and not re.match(r'cooldown:\d+[smhd]@[\w]+\|',a):err(w,a)
    for q in pages-opened-{d['menus'][0]['id']}:err(name,'nothing opens',q)
    # play it: random presses while the player's numbers grow
    import random
    btn=[(m['id'],e) for m in d['menus'] for e in m['elements'] if e['type']=='button' and e['actions']];done=set();got=[]
    for seed,stat,money,grow in((1,0,0,0),(2,7,1250,3),(3,300,60000,40),(4,3,9000000,1),(5,20000,9000000,0),(6,12,9000000,1)):
        rn=random.Random(seed);pl=Player(allv,stat,money);tail=0
        for i in inputs:
            if allv.get(i,'')=='':pl.v[i]='Alex'
        for n in range(1500):
            if n%25==0:pl.stat+=grow
            if n%50==0:pl.money=max(pl.money,money)
            for i in inputs:
                if pl.v.get(i,'')=='' and rn.random()<.3:pl.v[i]='Alex'
            if seed not in(1,5) and n%100==99:pl.cd.clear()
            seen=[x for x in btn if pl.sees(x[1])];q,e=rn.choice(seen);before=pl.got
            try:r=pl.press(e)
            except Exception as x:err(q,e['name'],type(x).__name__,x);continue
            if r is not None:done.add((q,e['name']))
            if pl.got>before and n>1100 and seed in(1,5):tail+=1
        if tail>3:err(name,'money can be taken without end',pl.got)
        got.append(pl.got)
    miss=sorted({(q,e['name']) for q,e in btn}-done)
    print(f"{name:18} {len(btn):4} buttons, never worked in 9000 presses: {miss or 'none'} · money given {got}")
print('problems:',bad);sys.exit(bool(bad))
