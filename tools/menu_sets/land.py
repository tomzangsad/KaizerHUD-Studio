"""Land Office: /land, claims of GriefPrevention. A Real mouse set: oak, old paper and a model of your plot"""
from lib import *
S=Set('landoffice','land',12)
INK,DIM,CREAM='#3a2114','#7a5a3c','#fff0cc'
OAK=ramp('3a1e0e 5e3318 84501f a86c30 c88c48');PAP=ramp('c49a5c dcb878 efd6a0 f8e8c0 fff6dc');GR=ramp('1d5a24 2f8a30 58b43c 9adc58');GRS=ramp('2a6a34 46a03e 78c84a b4e868');SOIL=ramp('3e2214 5e3820 825030 a46c44')
def paper(w,h,seed=1):
    c=Cv(w,h);c.at(0,0);m=c.part([Pg((0,1),(w-1,0),(w,h-1),(1,h))],PAP,k=.16,bias=.12);r=noise(h,w,seed,2,5);q=m&(r>1.4);c.rgb[q]=c.rgb[q]*.95;return c
def plank(w,h,hv=0):
    c=Cv(w,h);c.at(0,0);c.part([rr(1,1,w-2,h-2,3)],OAK,k=.3,bias=.1 if hv else -.04)
    for y in range(5,h-4,5):c.flat([Ln(1,(5+(y*7)%9,y),(w-6-(y*5)%13,y))],'#6a3c1c' if not hv else '#84501f')
    return c
def key(w,h,hv,rm,ink):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,3)],INK);c.flat([rr(1,1,w-2,h-2,2)],rm[0]*1.1);m=c.flat([rr(1,1,w-2,h-5,2)],rm[2] if not hv else rm[2]*.45+rm[3]*.55);yy=np.mgrid[:h,:w][0];q=m&(yy+dither(h,w)*4>h*.55);c.rgb[q]=rm[1]*.45+rm[2]*.55 if not hv else rm[2];c.rgb[1,3:w-3]=rm[3];return c
GN=lambda w,h,m=0:key(w,h,m,GR,0);RD=lambda w,h,m=0:key(w,h,m,ramp('6b1020 a31c2a d8383a ff8a6c'),0);TN=lambda w,h,m=0:key(w,h,m,ramp('7a5a30 b8904c e4c484 fff0c0'),0)
def BT(n,x,y,w,h,acts,label,sc=1,f=GN,vis=(),tip=''):d=f is TN;return S.B(n,f(w,h),f(w,h,1),x,y,acts,label,INK if d else CREAM,sc,vis,tip,shadow=not d)
def put(c,k,x,y):
    m=k.a;c.rgb[y:y+k.h,x:x+k.w][m]=k.rgb[m];c.a[y:y+k.h,x:x+k.w]|=m
NAV=[('land_home','MY PLOT'),('land_people','PEOPLE'),('land_blocks','BLOCKS'),('land_guide','GUIDE')]
def tabk(m,w=72,h=27):
    c=Cv(w,h);c.at(0,0)
    if m=='on':c.part([Pg((1,27),(1,5),(5,1),(w-5,1),(w-1,5),(w-1,27))],PAP,k=.2,bias=.12)
    else:c.part([Pg((1,27),(1,8),(5,4),(w-5,4),(w-1,8),(w-1,27))],OAK,k=.25,bias=.12 if m else -.02)
    return c
def frame(cur,extra=None):
    c=Cv(388,216);c.at(0,0);c.part([rr(0,18,388,198,5)],OAK,k=.05,bias=-.1);put(c,paper(376,180,cur+3),6,30)
    if extra:extra(c)
    S.I('Desk',c,0,0)
    for k,(p,n) in enumerate(NAV):
        x=10+k*74
        if k==cur:S.I(n.title()+' tab',tabk('on'),x,5);S.T(n,x+2,15,68,9,INK,1,'center',True,shadow=False)
        else:S.B(n.title(),tabk(0),tabk(1),x,5-5,[CK,'open:'+p]);S.m['elements'][-1]['y']=0;S.T(n,x+2,12,68,9,CREAM,1,'center',True)
    BT('Close',316,0,66,18+9-9,['close'],'CLOSE',.95,RD)
LEFT,CNT='%griefprevention_remainingclaims%','%griefprevention_claims%'
V={'land_cmd_build':'trust','land_cmd_chest':'containertrust','land_cmd_door':'accesstrust','land_cmd_remove':'untrust','land_price':'1','land_right':'build','land_n':'100','land_who':'','land_sure':'0'}
def iso(cx,cy,s):return lambda x,y,z=0:(cx+(x-y)*s,cy+(x+y)*s*.5-z*s)
def plot(c,cx,cy,s,n=5,build=True):
    """a piece of land cut out of the ground, flags and rope round it"""
    P=iso(cx,cy,s);c.at(0,0);d=1.5
    c.part([Pg(P(0,n),P(n,n),P(n,n,-d),P(0,n,-d))],SOIL,k=.2,tex=.12);c.part([Pg(P(n,0),P(n,n),P(n,n,-d),P(n,0,-d))],SOIL,k=.2,bias=-.16,tex=.12)
    c.part([Pg(P(0,0),P(n,0),P(n,n),P(0,n))],GRS,k=.12,bias=.02,tex=.1)
    for a,b in(((0,n),(n,n)),((n,0),(n,n))):
        for k in range(12):t=k/11;q=(a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t);x,y=P(*q);c.flat([Pg((x-2,y),(x+2,y),(x,y+3+k%3))],GRS[1])
    f=.3
    def rope(a,b):
        for z in(.9,):c.flat([Ln(1.2,*[(lambda u:(u[0],u[1]+2*math.sin(math.pi*t)))(P(a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,z)) for t in np.linspace(0,1,9)])],'#f0bb3c')
    def flag(x,y):
        u=P(x,y);c.at(*u);c.part([Ln(2,(0,1),(0,-20))],'wood');c.part([Pg((1,-20),(13,-17),(1,-12))],'blood');c.at(0,0)
    rope((f,f),(n-f,f));rope((f,f),(f,n-f));flag(f,f)
    if build:
        a=P(n*.36,n*.36);x,y=a;tree(c,*P(n*.18,n*.62),1.1);house(c,x+4,y+10,1.7);tree(c,*P(n*.8,n*.24),1.25)
        for k in range(3):
            u=P(n*.45,n*(.72+k*.08));c.at(*u);c.part([Pg((-13,0),(0,-5),(15,2),(2,7))],SOIL,k=.3);[c.flat([Ln(1.2,(q,2+q*.3-1),(q,-4+q*.3))],'#ffd85a') for q in range(-8,12,4)]
        chest(c,*P(n*.8,n*.62),.9)
    flag(n-f,f);flag(f,n-f);rope((n-f,f),(n-f,n-f));rope((f,n-f),(n-f,n-f));flag(n-f,n-f)
# 1 my plot
S.page('land_home','Land','land',V,mouse=True)
def ex(c):plot(c,104,66,17)
frame(0,ex)
def tag(w,h):
    c=Cv(w,h);c.at(0,0);c.part([rr(1,1,w-2,h-2,4)],OAK,k=.14,bias=-.02);c.flat([rr(4,4,w-8,h-8,2)],INK);put(c,paper(w-10,h-10,4),5,5);return c
for k,(t,v) in enumerate((('BLOCKS LEFT',LEFT),('YOUR PLOTS',CNT))):S.I('Board',tag(84,45),206+k*88,36);S.T(t,210+k*88,44,76,9,DIM,.85,'center',True,shadow=False);S.T(v,210+k*88,57,76,16,INK,1.8,'center',True,shadow=False)
S.I('Row',tag(172,37),206,84);S.IT('golden_shovel',214,90,24);S.T('CLAIM TOOL',244,92,70,9,INK,.95,big=True,shadow=False);S.T('Click two corners',244,104,70,9,DIM,.7,shadow=False);BT('Get the tool',318,90,54,25+2,['sound:minecraft:entity.villager.yes;0.6;1','buy:minecraft:golden_shovel:1:50'],'$50',1.1)
BT('Who may come in',206,126,84,27,[CK,'close','player:trustlist'],'WHO IS IN',.95,TN,tip='&fWho may use the plot you stand on');BT('My plots',294,126,84,27,[CK,'close','player:claimslist'],'LIST PLOTS',.95,TN,tip='&fWhere your plots are')
n=[('{land_sure}','==',0)];y=[('{land_sure}','==',1)]
S.T('Give back the plot you stand on?',206,159,172,9,DIM,.85,'center',shadow=False,vis=n);S.T('Then everybody can build here. Sure?',206,159,172,9,'#a31c2a',.78,'center',shadow=False,vis=y)
BT('Give back',242,171,100,27,[CK,'set:land_sure=1'],'GIVE BACK',1,TN,n);BT('No',242,171,46,27,[CK,'set:land_sure=0'],'NO',1.1,TN,y);BT('Yes',292,171,50,27,[CK,'set:land_sure=0','close','player:abandonclaim'],'YES',1.1,RD,y)
# 2 people: three keys on hooks
S.page('land_people','People','',{},mouse=True)
def ex(c):c.at(0,0);c.part([Pg((14,40),(222,40),(222,46),(14,46))],OAK,k=.5,bias=.1)
frame(1,ex)
def keyart(k,on):
    c=Cv(68,81);c.at(0,0)
    if on:c.part([rr(1,1,66,79,5)],PAP,k=.12,bias=.2);e=c.a&~nd.binary_erosion(c.a,iterations=2);c.rgb[e]=hx('2f8a30')
    rm=['gold','steel',ramp('4a2210 80441c b46a34 e0a068')][k];c.at(34,8);c.part([Ln(2,(0,-6),(0,2))],'iron');c.part([E_(0,9,9.5)],rm,k=.5);c.flat([E_(0,9,4.6)],'#f8e8c0' if on else '#efd6a0')
    c.part([Pg((-2.4,17),(2.4,17),(2.4,45),(-2.4,45))],rm);c.part([Pg((2,28),(9,28),(9,32),(2,32))] if k==2 else [Pg((2,34),(10,34),(10,38),(2,38)),Pg((2,41),(8,41),(8,45),(2,45))],rm)
    if k==0:c.part([Pg((2,27),(9,27),(9,31),(2,31))],rm);c.flat([E_(0,2,1.8)],'#d8383a')
    return c
for k,(v,t,d) in enumerate((('build','BUILD','everything'),('chest','CHESTS','and animals'),('door','DOORS','and buttons'))):
    x=14+k*70;S.B(t.title(),keyart(k,0),keyart(k,1),x,45,[CK,'set:land_right='+v],vis=[('{land_right}','!=',v)]);S.I(t.title()+' chosen',keyart(k,1),x,45,[('{land_right}','==',v)]);S.T(t,x+2,101,64,9,INK,1,'center',True,shadow=False);S.T(d,x+2,112,64,9,DIM,.8,'center',shadow=False)
S.T('Choose a key, then write who gets it.',14,133,212,9,DIM,.85,'center',shadow=False)
S.I('Row',tag(148,162),232,36);S.T('WHO?',240,47,132,12,INK,1.4,'center',True,shadow=False);S.IN('Player name','land_who',242,63,128,18,'Player name',INK,'#fff6dc','#84501f')
nm='require:{land_who}x != x|&eWrite a player name first.'
for v,t in(('build','GIVE THE GOLD KEY'),('chest','GIVE THE IRON KEY'),('door','GIVE THE COPPER KEY')):BT('Give key '+v,242,90,128,36,[nm,OK,'player:{land_cmd_%s} {land_who}'%v],t,.95,GN,[('{land_right}','==',v)])
BT('Take back',242,135,128,27,[nm,CK,'player:{land_cmd_remove} {land_who}'],'TAKE ALL KEYS',.95,RD)
S.T('Stand on your plot.',240,170,132,9,DIM,.85,'center',shadow=False);S.T('Keys work there only.',240,181,132,9,DIM,.85,'center',shadow=False)
S.HEAD(108,150,24,'{land_who}',[('{land_who}x','!=','x')]);S.T('{land_who}',40,179,160,9,INK,1,'center',shadow=False,vis=[('{land_who}x','!=','x')])
# 3 blocks
S.page('land_blocks','Claim blocks','',{},mouse=True);frame(2)
def heap(k):
    c=Cv(170,120);P=iso(85,30,12)
    for x_,y_,z in [(0,0,0),(1,0,0),(0,1,0),(2,0,0),(0,2,0),(1,1,0),(2,1,0),(1,2,0),(2,2,0),(0,0,1),(1,0,1),(0,1,1),(1,1,1),(0,0,2)][:[1,5,9,14][k]]:
        P=iso(85,42+(10 if k==0 else 0),16);a=lambda x,y,q:P(x_+x-(1 if k else 0),y_+y-(0 if k else 0),z+q);c.at(0,0)
        c.part([Pg(a(0,1,1),a(1,1,1),a(1,1,0),a(0,1,0))],SOIL,k=.15,tex=.15);c.part([Pg(a(1,0,1),a(1,1,1),a(1,1,0),a(1,0,0))],SOIL,k=.15,bias=-.18,tex=.15);c.part([Pg(a(0,0,1),a(1,0,1),a(1,1,1),a(0,1,1))],GRS,k=.15,tex=.1)
        c.flat([Pg(a(0,1,1),a(1,1,1),a(1,1,.76),a(.5,1,.7),a(0,1,.76))],GRS[1]);c.flat([Pg(a(1,0,1),a(1,1,1),a(1,1,.76),a(1,.5,.7),a(1,0,.76))],GRS[0])
    return c
ST=[0,500,1000,5000]
for k in range(4):S.I('Heap',heap(k),14,60,[('{land_n}','>=',ST[k])]+([('{land_n}','<',ST[k+1])] if k<3 else []))
S.T('YOU HAVE',14,40,170,9,DIM,.95,'center',True,shadow=False);S.T(LEFT,14,50,170,14,INK,1.8,'center',True,shadow=False);S.T('One block of land takes one claim block.',14,186,176,9,DIM,.75,'center',shadow=False)
S.I('Row',tag(182,162),196,36);S.T('HOW MANY MORE?',204,46,166,10,INK,1.2,'center',True,shadow=False)
for k,q in enumerate((100,500,1000,5000)):x=206+k*41;BT(f'{q} blocks',x,63,39,27,[CK,f'set:land_n={q}'],f'{q}',.95,TN,[('{land_n}','!=',q)]);S.B(f'{q} chosen',GN(39,27),None,x,63,[CK],f'{q}',CREAM,.95,[('{land_n}','==',q)])
e=S.IN('Amount','land_n',206,99,162,18,'Amount',INK,'#fff6dc','#84501f',mx=100000);e.update(inputType='number',defaultValue='100',min=1,max=100000,align='center')
S.T('Together',208,125,70,9,DIM,1,shadow=False);S.T('${land_n*land_price}',270,124,98,11,'#2a7a28',1.4,'right',True,shadow=False)
BT('Buy blocks',206,144,102,45,[OK,'player:buyclaimblocks {land_n}'],'BUY',1.8);BT('Sell blocks',312,144,56,45,[CK,'player:sellclaimblocks {land_n}'],'SELL',1.1,TN)
# 4 guide: four drawings
S.page('land_guide','Guide','',{},mouse=True)
def ex(c):
    for k in range(4):
        x,y=14+k%2*182,37+k//2*84;put(c,tag(178,80),x,y);t=Cv(66,62);t.at(0,0);z=t.flat([rr(0,0,66,62,2)],'#a8dcfa');t.flat([Pg((0,34),(66,34),(66,62),(0,62))],'#78c84a',clip=z);put(c,t,x+8,y+9);c.at(0,0)
        if k in(1,2):
            c.part([Pg((x+16,y+58),(x+41,y+45),(x+66,y+58),(x+41,y+70))],GRS if k==1 else ramp('58b43c 8ad84a c4f078 f0ffb8'),k=.1)
            for u,v_ in (((16,58),) if k==1 else ((16,58),(66,58),(41,45),(41,70))):c.part([Pg((x+u-4,y+v_),(x+u-4,y+v_-7),(x+u+4,y+v_-7),(x+u+4,y+v_))],'gold')
        if k==3:house(c,x+34,y+58,1.3);c.at(x+61,y+60);c.part([Pg((-4,0),(-4,-9),(4,-9),(4,0))],ramp('17407a 2560b4 3f8ae0 8ac4ff'));c.part([Pg((-4,-9),(-4,-17),(4,-17),(4,-9))],PAP)
frame(3,ex)
for k,(t,a,b,it) in enumerate((('TAKE THE TOOL','A golden shovel.','Buy it on MY PLOT.','golden_shovel'),('FIRST CORNER','Right-click the ground','where it begins.',None),('OTHER CORNER','Click across from it.','Now it is yours.',None),('LET FRIENDS IN','Give them a key','on PEOPLE.',None))):
    x,y=14+k%2*182,37+k//2*84;S.T(f'{k+1}. {t}',x+80,y+16,94,9,INK,.95,big=True,shadow=False);S.T(a,x+80,y+34,94,9,DIM,.76,shadow=False);S.T(b,x+80,y+46,94,9,DIM,.76,shadow=False)
    if it:S.IT(it,x+19,y+17,44)
S.save('kaizer_land')
