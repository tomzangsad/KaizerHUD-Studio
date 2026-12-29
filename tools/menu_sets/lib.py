"""Shared drawing pieces and the writer of a menu set (ui/templates/sets/*.json)."""
from art import *
import json,base64,io
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
W,H=480,270
def bricks(c,rm,seed,bw=13,bh=7):
    r=np.random.RandomState(seed)
    for j in range(c.h//bh+1):
        for i in range(-1,c.w//bw+2):
            x=i*bw+(j%2)*bw//2+0;y=j*bh;v=r.choice([1,1,1,2,0]) 
            if r.rand()<.05: v=3
            X0,X1=max(x,0),min(x+bw-1,c.w);Y1=min(y+bh-1,c.h)
            if X1<=X0:continue
            c.rgb[y:Y1,X0:X1]=rm[v]*r.uniform(.93,1.05)
            c.rgb[y:y+1,X0:X1]=rm[min(v+1,3)]*.92
    g=c.rgb.sum(2)==0;c.rgb[g]=rm[0]*.55;c.a[:]=True
def torch(c,x,y):
    c.at(x,y);c.part([Pg((-2,0),(2,0),(1,8),(-1,8))],'wood');c.part([Pg((-3,-1),(3,-1),(2,2),(-2,2))],'iron')
    c.flat([Sm((-3.2,-1),(-3,-5),(0,-11),(2,-6),(3.4,-3),(2.4,-1))],'#ff7a1c',1);c.flat([Sm((-1.5,-1),(-1.4,-4),(.4,-7),(1.6,-3),(1,-1))],'#ffe28a',1)
def web(c,x,y,sx,sy,r):
    c.at(x,y);col='#75708f'
    A=[0,.42,.8,1.18,1.57]
    P=lambda a,q:(sx*q*math.cos(a),sy*q*math.sin(a))
    for a in A:c.flat([Ln(.8,(0,0),P(a,r*(1 if a in(0,1.57) else .85)))],col)
    for q in(.35,.62,.86):
        for a,b in zip(A,A[1:]):c.flat([Ln(.8,P(a,r*q),P((a+b)/2,r*q*.88),P(b,r*q))],col)
def light(c,L,amb,k):
    yy,xx=np.mgrid[:c.h,:c.w];f=np.zeros((c.h,c.w,3))+np.array(amb)
    for x,y,r,col,s in L:
        q=np.clip(1-np.hypot(xx-x,(yy-y)*1.1)/r,0,1)**.9
        q=np.floor(q*7+BAY[yy%4,xx%4]*.9+.5)/7
        f+=np.clip(q,0,1)[...,None]*np.array(col)*s*k
    c.rgb=np.maximum(np.minimum(c.rgb*np.minimum(f,1.35),255),c.em)
def cave(w,h,seed):
    r=np.random.RandomState(seed);m=np.zeros((h,w),bool);n=lambda L:np.round(np.interp(np.arange(L),np.linspace(0,L,L//7+2),r.uniform(0,3.4,L//7+2))).astype(int)
    t,l,rr=n(w),n(h),n(h)
    for y in range(h):m[y,l[y]:w-rr[y]]=True
    for x in range(w):
        e=min(x,w-1-x);m[:t[x]+max(0,int(7-math.sqrt(max(0,49-(7-min(e,7))**2)))),x]=False
    m[h-13:]=True;m[h-13:,:1]=m[h-13:,-1:]=False
    return m
def skull(c,x,y,s,rm='bone',eye='#14101a'):
    c.at(x,y,s);c.part([Sm((-5,-3),(-4,-8),(0,-9.5),(4,-8),(5,-3),(3,0),(2.6,3),(-2.6,3),(-3,0))],rm);c.flat([E_(-2.1,-3.4,1.5),E_(2.1,-3.4,1.5)],eye);c.flat([Pg((0,-1.6),(1,.2),(-1,.2))],eye)
def plate(w,h,rm,hov=False,press=False,cut=3):
    c=Cv(w,h);P=lambda g,o=0:Pg((cut+g,g),(w-cut-g,g),(w-g,cut+g),(w-g,h-cut-g-o),(w-cut-g,h-g-o),(cut+g,h-g-o),(g,h-cut-g-o),(g,cut+g))
    c.flat([P(0)],R[rm][0]*.5);f=0 if press else 3
    c.flat([P(1)],R[rm][1]*.85);n=len(R[rm])
    m=c.flat([P(1,f)],R[rm][2 if not hov else 3]*(1 if not hov else .88))
    e=m&~nd.binary_erosion(m);yy=np.mgrid[:h,:w][0];top=e&(yy<h//2);c.rgb[top]=R[rm][3 if not hov else 4]*(.95);c.rgb[e&~top]=R[rm][1]
    return c
def lock():
    c=Cv(11,13,5.5,6);c.part([Ln(1.8,(-2.6,1),(-2.6,-2.4),(0,-4.4),(2.6,-2.4),(2.6,1))],'iron',bias=.2);c.part([Pg((-4.4,0),(4.4,0),(4.4,6),(-4.4,6))],'gold');c.flat([E_(0,2.6,1),Ln(1,(0,2.6),(0,4.4))],'#2a1408');return c.img()
def closeb(h):
    c=plate(20,20,'blood',h);c.flat([Ln(2.2,(6.5,5.5),(13.5,12.5)),Ln(2.2,(13.5,5.5),(6.5,12.5))],'#f5ecd0');return c.img()
def icon(c,kind,rm,rm2='gold'):
    P=c.part
    if kind in('Blade','Fang'):
        P([Pg((-3,3),(7,-10),(11,-11),(10,-7),(-1,6))] if kind=='Blade' else [Sm((-3,3),(3,-5),(11,-10),(8,-2),(0,6))],rm);P([Ln(2.6,(-6,-1),(2,7))],rm2);P([Ln(2.6,(-4,4),(-9,9))],'wood');P([E_(-10,10,1.8)],rm2)
    if kind=='Crown':crown(c,0,3,10,12,{'gold':'#d8383a'}.get(rm,'#ffffff'));
    if kind=='Crown' and rm!='gold':P([Pg((-10,3),(-11,-6.6),(-5,-2),(0,-9),(5,-2),(11,-6.6),(10,3))],rm);P([Pg((-10.5,3),(10.5,3),(10,6),(-10,6))],rm,bias=.1);c.flat([E_(0,-1.5,1.5)],'#f6e6ff')
    if kind in('Jelly','Venom'):
        P([Sm((-3,-5),(3,-5),(9,3),(6,10),(-6,10),(-9,3))],'silk');P([Sm((-7,2),(7,2),(7,6),(5,9),(-5,9),(-7,6))],rm,out=False);P([Pg((-3,-9),(3,-9),(3,-4),(-3,-4))],'silk');P([Pg((-3.4,-12),(3.4,-12),(2.6,-8),(-2.6,-8))],'wood');c.flat([E_(-4,1,1,1.6)],'#ffffff')
    if kind=='Cloak':P([Sm((-5,-10),(5,-10),(9,0),(11,10),(4,8),(0,11),(-4,8),(-11,10),(-9,0))],rm);c.flat([Ln(1,(-3,-4),(-5,7)),Ln(1,(3,-4),(5,7))],'#8d8aa2');P([E_(0,-8.4,2.4)],'gold')
    if kind=='Shield':P([Sm((-9,-9),(0,-11),(9,-9),(8,2),(0,11),(-8,2))],rm);P([Pg((-1.6,-10),(1.6,-10),(1.6,9),(-1.6,9)),Pg((-8,-3),(8,-3),(8,0),(-8,0))],'ice',out=False)
    if kind=='Heart':P([Pg((0,10),(-10,-1),(-8,-8),(-4,-9.5),(0,-6),(4,-9.5),(8,-8),(10,-1))],rm);c.flat([Ln(1,(0,-5),(-3,0),(0,9))],'#eaffff')
    if kind=='Hammer':P([Ln(3,(-9,10),(3,-3))],'wood');P([Pg((-5,-8),(3,-13),(12,-1),(5,5))],'basalt');c.flat([Ln(1.2,(-1,-8),(3,-4),(3,0),(7,1))],'#ffb52c')
    if kind=='Core':P([E_(0,0,10)],'basalt');P([E_(0,0,6)],'lava',bias=.1);c.flat([Ln(1.3,(-9,-3),(-4,-2)),Ln(1.3,(5,3),(9,5)),Ln(1.3,(2,-9),(1,-5)),Ln(1.3,(-4,8),(-2,5))],'#ff8416')
    if kind=='Ring':
        P([E_(0,3,8.6)],'gold');h=c.mask([E_(0,3,5)]);c.a[h]=False;P([Pg((-5,-8),(0,-12),(5,-8),(0,-3))],'lava')
    if kind=='Staff':P([Ln(2.4,(-9,11),(4,-4))],'iron',bias=.1);P([Pg((2,-6),(5,-12),(11,-12),(10,-5),(5,-2))],rm)
    if kind=='Skull':skull(c,c.ox,c.oy+4,1.75)

CK='sound:minecraft:ui.button.click;0.5;1.2'
OK='sound:minecraft:entity.experience_orb.pickup;0.6;1.3'
NO='sound:minecraft:entity.villager.no;0.8;1'
BX={"frames":[],"fps":8,"boxBg":"","boxBgAlpha":.94,"boxBorder":"","boxBorderWidth":1.5,"hoverBorder":"","group":"","detail":1}
def mo(h='none',p='none',loop='none',ms=0,amt=1):return {"intro":"auto","introMs":0,"introDelay":0,"loop":loop,"loopMs":ms,"loopAmount":amt,"hover":h,"hoverMs":0,"press":p}
class Set:
    def __init__(s,ns,pre,slot):s.ns,s.pre,s.slot,s.images,s.menus,s.n,s.seen=ns,pre,slot,{},[],0,{}
    def img(s,name,im):
        res=getattr(im,'res',1)
        if isinstance(im,Cv) or res>1:im=im.img()
        b=io.BytesIO();im.save(b,'PNG',optimize=True);raw=b.getvalue()
        if raw in s.seen:return s.seen[raw]
        k=f'{s.pre}{len(s.images)+1}';s.seen[raw]=k
        s.images[k]={'name':name,'data':'data:image/png;base64,'+base64.b64encode(raw).decode(),'w':im.width,'h':im.height,'res':res};return k
    def page(s,id,title,command='',vars=None,backdrop='#000000',mouse=False,w=None,h=None):
        src=json.loads((ROOT/'ui/templates/sets/kaizer_play.json').read_text())
        m={k:v for k,v in src['menus'][0].items() if k not in('vars','elements')}
        s.src=src;m.update(id=id,title=title,command=command,vars=dict(vars or {}),backdrop=backdrop,elements=[])
        if mouse:m.update(javaMode='mouse',width=w or 388,height=h or 216,backdropAlpha=.55,backdrop='#000000',bedrockBackdrop=False,hideVanillaHud=False)
        elif w:m.update(width=w,height=h)
        s.menus.append(m);s.m=m;return m
    def el(s,t,name,x,y,w,h,vis,motion):
        s.n+=1;e={"id":f"{s.pre[:3]}{s.n:04d}","type":t,"name":name,"x":x,"y":y,"w":w,"h":h,"rotation":0,"opacity":1,"parent":"","fanGroup":"","hidden":False,"locked":False,"scrollGroup":"","visibility":[dict(papi=a,op=o,value=str(v),invert=False) for a,o,v in (vis or ())],"motion":motion}
        s.m['elements'].append(e);return e
    def key(s,name,k):return k if isinstance(k,str) else s.img(name,k)
    def I(s,name,k,x,y,vis=(),**m):
        k=s.key(name,k);q=s.images[k];d=q['res'];e=s.el('image',name,x,y,q['w']//d,q['h']//d,vis,mo(**m));e.update(image=k,**dict(BX,detail=d));return e
    def T(s,t,x,y,w,h,col,sc=1,al='left',big=False,vis=(),shadow=True,name=None):
        e=s.el('text',name or t[:28],x,y,w,h,vis,mo());e.update(text=t,color=col,scale=sc,shadow=shadow,align=al,live='%' in t or '{' in t,group='')
        if big:e['font']='big'
        return e
    def B(s,name,k,hk,x,y,acts,label='',col='#ffffff',sc=1,vis=(),tip='',grow=False,big=True,shadow=True):
        k=s.key(name,k);hk=s.key(name+' hover',hk) if hk is not None else None;q=s.images[k]
        d=q['res'];e=s.el('button',name,x,y,q['w']//d,q['h']//d,vis,mo('grow' if grow else 'none','squish' if acts else 'none'));e.update(image=k,hoverImage=hk,**dict(BX,detail=d))
        e.update(label=label,labelColor=col,labelScale=sc,labelShadow=shadow,live='{' in label or '%' in label,actions=acts,hoverActions=[],unhoverActions=[],closeOnClick=False,hoverSound='',tooltip=tip,toggleVar='',togglePapi='',toggleOnValue='',toggleDefault=True,offImage=None,offHoverImage=None,onActions=[],offActions=[])
        if big:e['labelFont']='big'
        return e
    def IN(s,name,var,x,y,w,h,hint,fg,bg,bd,vis=(),mx=16):
        e=s.el('input',name,x,y,w,h,vis,mo());e.update(varName=var,inputType='text',defaultValue='',min=1,max=mx,step=1,prefix='',suffix='',promptTitle=name,placeholder=hint,textColor=fg,bgColor=bg,borderColor=bd,scale=1,shadow=False,align='left',actions=[],tooltip='',bedrockInline=True,group='');return e
    def HEAD(s,x,y,n,who='%player_name%',vis=()):
        e=s.el('player_head','Player head',x,y,n,n,vis,mo());e.update(player=who,hat=True,dollSize=None,dollOffset=None,tooltip='',group='');return e
    def MODEL(s,x,y,w,h,vis=(),angle=-18,pose='standing'):
        e=s.el('player_model','Player',x,y,w,h,vis,mo());e.update(player='%player_name%',hat=True,dollSize=None,dollOffset=None,tooltip='',java3d=True,outfit='own',pose=pose,turn='mouse',angle=angle,spinSpeed=45,bedrockRenderer='auto',group='');return e
    def IT(s,item,x,y,n,vis=(),tip='',**m):
        e=s.el('item','Item '+item,x,y,n,n,vis,mo(**m));e.update(item=item if ':' in item or '{' in item else 'minecraft:'+item,glint=False,look='flat',spin=False,bedrockTexture='',tooltip=tip,group='');return e
    def MAP(s,x,y,n,frame,bg,step=4,tiles=3):
        e=s.el('map','World map',x,y,n,n,(),mo());e.update(mapMode='world',mapViewCells=24,mapCenter='player',mapWorld='{world}',mapX=0,mapZ=0,mapBlocksPerCell=step,mapShape='square',mapBgColor=bg,mapBgAlpha=.8,mapBorder=True,mapBorderColor=frame,mapJavaTiles=tiles,tooltip='',group='');return e
    def SW(s,name,var,x,y,w,h,on,off,vis=(),kind='switch',accent='#3c8527',bg='#1f2025',fg='#ffffff',bd='#4a4b52',default='off',remember=True,**k):
        e=s.el('control',name,x,y,w,h,vis,mo());e.update(controlKind=kind,skin='pixel',remember=remember,applyOnJoin=False,onActions=on,offActions=off,varName=var,defaultValue=default,min=0,max=100,step=10,unit='',showArrows=True,showValue=True,choices=['Low','Med','High'],onLabel='On',offLabel='Off',accentColor=accent,bgColor=bg,textColor=fg,borderColor=bd,actions=[],tooltip='',group='');e.update(k);return e
    def save(s,file):
        o={k:s.src[k] for k in('kind','version')};st=dict(s.src['settings'],bedrockFormSlot=s.slot)
        o.update(namespace=s.ns,menus=s.menus,images=s.images,cursor=s.src['cursor'],settings=st,packVersion=s.src['packVersion'])
        (ROOT/f'ui/templates/sets/{file}.json').write_text(json.dumps(o,separators=(',',':'),ensure_ascii=False)+'\n',encoding='utf-8')
        print(file,'pages',len(s.menus),'elements',[len(m['elements']) for m in s.menus],'images',len(s.images))
def grow(m,n=1):return nd.binary_dilation(m,iterations=n)
def shrink(m,n=1):return nd.binary_erosion(m,iterations=n)
def dither(h,w):
    yy,xx=np.mgrid[:h,:w];return BAY[yy%4,xx%4]
def vgrad(c,rm,y0=0,y1=None,k=1.1):
    """bands of a ramp from y0 to y1, dithered where they meet"""
    y1=y1 or c.h;yy=np.mgrid[:c.h,:c.w][0];n=len(rm)
    i=np.clip((yy-y0)/(y1-y0)*n+dither(c.h,c.w)*k,0,n-1).astype(int);m=(yy>=y0)&(yy<y1);c.rgb[m]=rm[i][m];c.a[m]=True
def noise(h,w,seed,sy,sx):
    n=nd.gaussian_filter(np.random.RandomState(seed).randn(h,w),(sy,sx),mode='wrap');return n/n.std()
def rr(x,y,w,h,r):
    """rounded box"""
    r=min(r,w/2,h/2);P=[]
    for cx,cy,a in((x+w-r,y+r,-90),(x+w-r,y+h-r,0),(x+r,y+h-r,90),(x+r,y+r,180)):P+=[(cx+r*math.cos(math.radians(a+t)),cy+r*math.sin(math.radians(a+t))) for t in range(0,91,15)]
    return ('p',P)
def pill(w,h,edge,foot,face,shine,r=8,f=3,press=False):
    """soft button: outline, a foot below, a face and a light line on top"""
    c=Cv(w,h);c.at(0,0);g=0 if press else f
    c.flat([rr(0,0,w,h,r)],edge);c.flat([rr(1,1,w-2,h-2,r-1)],foot);m=c.flat([rr(1,1,w-2,h-2-g,r-1)],face)
    t=m&~np.roll(m,1,0);c.rgb[t]=hx(shine);return c
def bush(c,x,y,s=1,rm='leaf'):
    c.at(x,y,s);c.part([E_(-5,-4,5),E_(4,-4,5),E_(0,-8,5)],rm)
def tree(c,x,y,s=1,rm=None):
    rm=ramp('1d5a34 2f8a3c 55b046 8fd65a') if rm is None else rm;c.at(x,y,s);c.part([Pg((-2,1),(-1.6,-12),(1.6,-12),(2.4,1))],'wood');c.part([E_(-6,-16,6),E_(6,-16,6),E_(0,-22,8),E_(0,-14,6)],rm)
def house(c,x,y,s=1,wall=None,roof='blood'):
    c.at(x,y,s);c.part([Pg((-12,1),(-12,-13),(12,-13),(12,1))],ramp('8a6a48 c8a878 e8d0a0 f8ecc8') if wall is None else wall,k=.15);c.part([Pg((-15,-12),(-9,-23),(9,-23),(15,-12))],roof,k=.4)
    c.part([Pg((-3,1),(-3,-8),(3,-8),(3,1))],'wood',k=.4)
    for q in(-8,8):c.flat([Pg((q-2.4,-10),(q+2.4,-10),(q+2.4,-5),(q-2.4,-5))],'#5a3018');c.flat([Pg((q-1.5,-9.2),(q+1.5,-9.2),(q+1.5,-5.8),(q-1.5,-5.8))],'#ffe08a')
def cloud(c,x,y,s=1,rm=None):
    c.at(x,y,s);c.part([E_(-14,0,10,7),E_(0,-6,13,11),E_(14,-1,11,8),Pg((-22,1),(22,1),(18,7),(-18,7))],ramp('a8cdf0 cfe6fa f2faff ffffff') if rm is None else rm,out=False,bias=.12)
def star(c,x,y,r,rm='gold',out=True):
    c.at(x,y);c.part([Pg(*[(r*(1 if k%2==0 else .46)*math.sin(math.pi*k/5),-r*(1 if k%2==0 else .46)*math.cos(math.pi*k/5)) for k in range(10)])],rm,out=out)
def arrowl(c,x,y,col,w=2.2):c.at(x,y);c.flat([Ln(w,(3,-5),(-2,0),(3,5))],col)
def cross(c,x,y,col,r=3.6,w=2.2):c.at(x,y);c.flat([Ln(w,(-r,-r),(r,r)),Ln(w,(r,-r),(-r,r))],col)
def chest(c,x,y,s=1):
    c.at(x,y,s);c.part([Pg((-8,0),(-8,-7),(8,-7),(8,0))],'wood');c.part([Sm((-8,-7),(-7,-12),(7,-12),(8,-7))],'wood',bias=.1);c.part([Pg((-1.6,-9),(1.6,-9),(1.6,-5),(-1.6,-5))],'gold')
class Kit:
    """the buttons of one set: p main, s second, d stop, g good, each a ramp of five"""
    def __init__(k,S,p,s,d='6a1220 a02030 d84040 ff7a60 ffc0a8',g='1c4a20 2f7a30 54b044 8ade64 ccf8a0',ink='#1c1008',light='#fff4dc',shape='r',r=4,dark='ps'):
        k.S=S;k.R={'p':ramp(p),'s':ramp(s),'d':ramp(d),'g':ramp(g),'x':ramp('3a3a40 54545c 74747e 94949e b8b8c0')};k.ink,k.light,k.shape,k.r,k.dark=ink,light,shape,r,dark
    def f(k,w,h,t='p',m=0):
        rm=k.R[t] if isinstance(t,str) else t;c=Cv(w,h);c.at(0,0);r=k.r
        P=(lambda g,b=0:rr(g,g,w-2*g,h-2*g-b,max(1,r-g))) if k.shape=='r' else (lambda g,b=0:Pg((r+g,g),(w-r-g,g),(w-g,r+g),(w-g,h-r-g-b),(w-r-g,h-g-b),(r+g,h-g-b),(g,h-r-g-b),(g,r+g)))
        c.flat([P(0)],k.ink);c.flat([P(1)],rm[0]);q=c.flat([P(1,3)],rm[2] if not m else rm[3]);yy=np.mgrid[:h,:w][0];l=q&(yy+dither(h,w)*5>h*.5);c.rgb[l]=rm[1]*.35+rm[2]*.65 if not m else rm[2];t_=q&~np.roll(q,1,0);c.rgb[t_]=rm[4];return c
    def B(k,n,x,y,w,h,acts,t,sc=1,f='p',vis=(),tip='',grow=False):
        d=isinstance(f,str) and f in k.dark;return k.S.B(n,k.f(w,h,f),k.f(w,h,f,1),x,y,acts,t,k.ink if d else k.light,sc,vis,tip,grow,shadow=not d)
    def off(k,n,x,y,w,h,t,sc=.9,vis=()):k.S.I(n,k.f(w,h,'x'),x,y,vis);k.S.T(t,x+2,y+h//2-6,w-4,10,'#dcdce4',sc,'center',True,vis)
    def close(k,x=452,y=6,n=22):
        z=[]
        for m in(0,1):c=k.f(n,n,'d',m);cross(c,n/2,n/2-1,k.light,n*.16);z.append(c)
        k.S.B('Close',z[0],z[1],x,y,['close'])
    def back(k,to,x=6,y=6,n=22,f='s'):
        z=[]
        for m in(0,1):c=k.f(n,n,f,m);arrowl(c,n/2-.5,n/2-1,k.ink if f in k.dark else k.light);z.append(c)
        k.S.B('Back',z[0],z[1],x,y,[CK,'open:'+to])
def put(c,k,x,y):
    x0,y0=max(0,-x),max(0,-y);h,w=min(k.h,c.h-y),min(k.w,c.w-x);m=k.a[y0:h,x0:w];c.rgb[y+y0:y+h,x+x0:x+w][m]=k.rgb[y0:h,x0:w][m];c.a[y+y0:y+h,x+x0:x+w]|=m
def solid(w,h,col='#000000'):c=Cv(w,h);c.a[:]=True;c.rgb[:]=hx(col);return c
