"""Dungeon Gate: /dungeons"""
from lib import *
LV=[5,10,20,30,45];KEY=['cellar','gallery','vault','forge','throne']
HALL=['MOSS CELLAR','SILK GALLERY','FROZEN VAULT','EMBER FORGE','HOLLOW THRONE']
NAME=['OLD GULP','MOTHER SILK','SIR RIME','CINDERJAW','THE HOLLOW KING']
LINE=['Swallows first, asks later.','She felt you on the stairs.','Frozen on guard, still awake.','Do not stand near its fists.','He kept the seat warm for you.']
TEAM=['1-4','1-4','2-4','2-5','3-5'];TIME=['10 min','15 min','20 min','25 min','40 min'];FEE=[0,50,150,300,1000]
ACC=['#a0e25a','#c98cf0','#7fe6ff','#ff9a2c','#c890ff']
LOOT=[('Crown','Blade','Jelly'),('Fang','Cloak','Venom'),('Blade','Shield','Heart'),('Hammer','Core','Ring'),('Crown','Staff','Skull')]
RECT=[(8,42,128,64),(144,42,154,64),(8,112,154,66),(170,112,128,66),(8,184,290,80)]
WALL=[ramp('16241f 20342a 2b4636 385843'),ramp('1b1428 281d3a 37294d 463661'),ramp('16283f 21405e 2f5a7d 41769b'),ramp('26120f 3c1c16 54291e 6d3a28'),ramp('140f24 201838 2f2450 3f326a')]
def scenery(i,c,fy):
    """walls, props; returns lights (x,y,radius,colour,strength)"""
    w=c.w;m=w/2;bricks(c,WALL[i],i+3);L=[]
    fl=R[['leaf','chit','ice','basalt','throne'][i]]
    def floor(rm,bias=0):
        c.at(0,0)
        for x in range(-4,w,15):c.part([Pg((x,fy-5),(x+14,fy-5),(x+14,fy+9),(x,fy+9))],rm,bias=bias-.05,k=.35)
    if i==0:
        floor('stone',.02)
        for x in(13,24):c.at(x,fy-3);c.part([Sm((-6,0),(-7,-7),(-5.5,-14),(5.5,-14),(7,-7),(6,0))],'wood');[c.part([Ln(1.4,(-6.4,q),(6.4,q))],'iron',out=False) for q in(-3.5,-11)]
        c.at(19,fy-18);c.part([Sm((-6,0),(-6.5,-6),(-5,-12),(5,-12),(6.5,-6),(6,0))],'wood');c.part([Ln(1.4,(-6,-6),(6,-6))],'iron',out=False)
        for x,l in((36,14),(43,22),(50,11),(84,12),(92,20),(98,9)):
            c.at(x,0);c.part([Ln(3,(0,0),(1,l*.6),(0,l))],'leaf',out=False)
            for q in range(4,l,4):c.flat([E_(2,q,1.1)],'#5a9a3c')
        for x,s in((w-13,1),(w-21,.65),(w-6,.6)):c.at(x,fy-3,s);c.part([Pg((-2,0),(-1.6,-8),(1.6,-8),(2,0))],'bone');c.part([Sm((-8,-7),(-5,-13),(0,-15),(5,-13),(8,-7),(0,-6))],'blood');c.flat([E_(-3,-10.5,1.4),E_(2.6,-11.5,1.2)],'#ffe0c0')
        torch(c,w-20,21);L=[(w-20,14,62,(1.15,.85,.5),1),(m,fy-20,58,(.75,1.05,.6),.75)]
    if i==1:
        for x in(24,w-24):c.at(x,fy-4);c.flat([Sm((-9,0),(-9,-26),(0,-38),(9,-26),(9,0))],'#120b1e');c.flat([Ln(1,(0,0),(0,-36)),Ln(1,(-9,-15),(9,-15))],'#3d2850')
        floor('chit',.04)
        web(c,0,0,1,1,48);web(c,w-1,0,-1,1,48)
        for x,y,s in((13,20,1),(w-12,16,.9),(w-29,10,.6),(31,8,.55)):
            c.at(x,0);c.flat([Ln(.8,(0,0),(0,y))],'#a5a1ba');c.at(x,y,s);c.part([Sm((0,-2),(5,5),(5,14),(0,22),(-5,14),(-5,5))],'silk')
            for q in(5,9,13,17):c.flat([Ln(.8,(-4,q),(4,q-2))],'#8d8aa2')
        for x in(38,w-40):c.at(x,fy-2);[c.part([Sm((q-3,0),(q-3,-5),(q,-7),(q+3,-5),(q+3,0))],'silk') for q in(-5,1,6)]
        L=[(m,fy-26,78,(1.05,.75,1.2),1),(10,20,30,(.8,.75,1),.5),(w-10,20,30,(.8,.75,1),.5)]
    if i==2:
        floor('ice',-.1)
        for x,s in((14,1),(w-15,1.05),(32,.6),(w-35,.65)):
            c.at(x,fy-2,s);c.part([Pg((-9,0),(-8,-26),(-3,-38),(0,-30),(1,0))],'ice');c.part([Pg((-1,0),(0,-22),(5,-29),(9,-18),(9,0))],'ice',bias=-.08)
        c.at(0,0)
        for x,l in((5,12),(12,20),(19,9),(33,14),(47,8),(w-49,9),(w-38,16),(w-24,10),(w-14,22),(w-5,11)):c.part([Pg((x-3,-2),(x+3,-2),(x,l))],'ice')
        c.at(w-51,fy-1);c.part([Pg((-9,0),(-9,-8),(9,-8),(9,0))],'wood');c.part([Sm((-9,-8),(-8,-13),(8,-13),(9,-8))],'wood');c.part([Pg((-2,-10),(2,-10),(2,-6),(-2,-6))],'gold')
        L=[(m,fy-30,84,(.85,1.1,1.25),1)]
    if i==3:
        c.at(m,fy);c.flat([Sm((-30,0),(-30,-34),(0,-52),(30,-34),(30,0))],'#1a0806');c.flat([Sm((-25,0),(-25,-28),(0,-44),(25,-28),(25,0))],'#7a200a',.6);c.flat([Sm((-20,0),(-19,-16),(-8,-28),(0,-20),(9,-31),(19,-14),(20,0))],'#d8500e',.75)
        floor('basalt',.08)
        c.at(0,0)
        for x in(10,w-11):
            for y in range(0,26,5):c.part([E_(x,y,1.8,2.8)],'iron');c.flat([E_(x,y,.6,1.4)],'#0c0608')
            c.at(x,27);c.part([Ln(2.2,(0,0),(3,4),(0,8),(-4,5))],'iron');c.at(0,0)
        c.flat([Pg((0,fy-1),(20,fy-3),(22,fy+9),(0,fy+9)),Pg((w-20,fy-3),(w,fy-1),(w,fy+9),(w-22,fy+9))],'#ff8416',1);c.flat([Ln(1.2,(0,fy+1),(9,fy),(17,fy+1)),Ln(1.2,(w-17,fy+2),(w-8,fy),(w,fy+1))],'#ffe28a',1)
        L=[(m,fy-14,64,(1.3,.85,.5),1),(4,fy,42,(1.4,.7,.3),.9),(w-4,fy,42,(1.4,.7,.3),.9)]
    if i==4:
        for x in(44,88,w-88,w-44):
            c.at(x,fy-8);c.flat([Sm((-13,0),(-13,-36),(0,-52),(13,-36),(13,0))],'#0b0716')
            c.flat([Ln(1,(0,0),(0,-48)),Ln(1,(-13,-20),(13,-20))],'#3a2d5c')
        floor('throne',.1)
        for x in(20,66,w-66,w-20):
            c.at(x,fy-3);c.part([Pg((-5,0),(-5,-70),(5,-70),(5,0))],'throne',bias=.05);c.part([Pg((-8,1),(-8,-5),(8,-5),(8,1))],'throne',bias=.12);c.part([Pg((-8,-52),(-6,-46),(6,-46),(8,-52))],'throne',bias=.12)
        for x in(44,w-44):
            c.at(x,0);c.part([Pg((-10,2),(10,2),(10,34),(0,43),(-10,34))],'robe');c.part([Ln(2,(-12,2),(12,2))],'gold');crown(c,0,19,5.5,7,'#a35cf0');c.flat([Ln(1,(-8,33),(0,40),(8,33))],'#c98322')
        c.at(m,fy)
        for k,(q,y) in enumerate(((46,2),(38,-3))):c.part([Pg((-q,y+6),(-q,y),(q,y),(q,y+6))],'throne',bias=.14,k=.4)
        for x in(88,97,105,w-88,w-97,w-105):
            h=8+(x*7)%6;c.at(x,fy-2);c.part([Pg((-2,0),(-2,-h),(2,-h),(2,0))],'bone');c.flat([Sm((-1.6,-h-1),(0,-h-7),(1.6,-h-1))],'#c890ff',1)
        for x,s in((31,.8),(w-32,.8),(8,.6)):
            c.at(x,fy+1,s);c.part([Ln(2.4,(-9,-1),(8,-3))],'bone');c.part([Sm((-5,-5),(-3,-11),(3,-11),(5,-5),(3,-1),(-3,-1))],'bone');c.flat([E_(-1.8,-5.6,1.3),E_(2,-5.6,1.3)],'#1a0c2e')
        L=[(m,fy-34,92,(1,.8,1.3),1),(97,fy-10,48,(1,.7,1.3),.75),(w-97,fy-10,48,(1,.7,1.3),.75),(44,18,34,(.9,.7,1.2),.4),(w-44,18,34,(.9,.7,1.2),.4)]
    return L
SC=[1,.98,.93,.92,.93]
def room(i,mode):
    _,_,w,h=RECT[i];c=Cv(w,h);fy=h-17;L=scenery(i,c,fy)
    c.at(w/2,fy+2 if i<4 else fy-2,SC[i]);BOSS[i](c)
    amb,k={'dim':((.36,.37,.46),.16),'hover':((.5,.5,.56),.5),'lit':((.52,.52,.58),.72)}[mode]
    light(c,L,amb,k)
    m=cave(w,h,i*3+1)
    # shade below the rock edge
    d=nd.distance_transform_edt(np.pad(m,1))[1:-1,1:-1];c.rgb[d<=1]*=.35;c.rgb[(d>1)&(d<=2.5)]*=.7
    # name lip
    c.at(0,0);y=h-13;rm=R['slab']
    c.part([Pg((1,y+1),(w-1,y+1),(w-1,h-1),(1,h-1))],rm,k=.25,bias={'dim':-.22,'hover':-.12,'lit':-.12}[mode],out=False)
    c.rgb[y]=rm[1 if mode=='dim' else 3]*(.9)
    c.rgb[h-1]=rm[0]*.5
    if mode!='dim':
        col=hx(ACC[i])*(1 if mode=='lit' else .62);edge=m&~nd.binary_erosion(m,border_value=0);c.rgb[edge]=col
        if mode=='lit':
            e2=nd.binary_erosion(m,border_value=0);e2&=~nd.binary_erosion(e2,border_value=0);c.rgb[e2]=c.rgb[e2]*.45+col*.35
    c.a=m
    return c.img()
def backdrop():
    c=Cv(W,H);r=np.random.RandomState(5);yy,xx=np.mgrid[:H,:W]
    sky=ramp('0d0c1c 15142b 201d3c 302a50 463a62');G=36
    t=np.clip((yy/G*4+BAY[yy%4,xx%4]*1.1),0,4).astype(int);c.rgb[:]=sky[t];c.a[:]=True
    for _ in range(46):x,y=r.randint(0,W),r.randint(0,24);c.rgb[y,x]=hx('9a93c0')*r.uniform(.5,1)
    c.at(150,14);c.flat([E_(0,0,10)],'#2a2647');c.flat([E_(0,0,8.4)],'#e9dfc0');c.flat([E_(-2.5,-2,2),E_(3,2.4,1.5),E_(1.6,-4,1)],'#c9bc9c')
    c.flat([Ln(1,(-22,5),(16,5)),Ln(1,(-12,7),(24,7))],'#3b3459')
    # dead trees, graves, gate
    def tree(x,s):
        c.at(x,G+1,s);c.flat([Ln(2.6,(0,0),(1,-12)),Ln(1.6,(1,-12),(-6,-21),(-11,-23)),Ln(1.5,(1,-12),(5,-23),(11,-27)),Ln(1,(-6,-21),(-5,-28)),Ln(1,(5,-20),(13,-20)),Ln(1,(1,-8),(8,-13))],'#0b0914')
    tree(118,.9);tree(226,.75);tree(296,.95)
    def gate(x):
        c.at(x,G+1);c.part([Pg((-15,0),(-15,-23),(-8,-23),(-8,0)),Pg((8,0),(8,-19),(15,-19),(15,0))],'stone',tex=.1);c.part([Pg((-17,-22),(-13,-27),(6,-27),(4,-21))],'stone');c.flat([Pg((-7,0),(-7,-20),(7,-18),(7,0))],'#07060d');c.flat([E_(-2.4,-9,.9),E_(2.4,-9,.9)],'#ff5a3a')
    gate(184)
    for x,h in((156,7),(163,5),(208,6),(243,7),(280,5)):
        c.at(x,G+1);c.part([Sm((-3,0),(-3,-h),(0,-h-2),(3,-h),(3,0))],'stone',bias=-.1)
    # rock
    rock=ramp('0f0f17 16161f 1e1e2a 292937');n=nd.gaussian_filter(r.randn(H,W),(2.2,7));n/=n.std();n2=nd.gaussian_filter(r.randn(H,W),1);n2/=n2.std()
    q=np.clip((1.35+n*.55+n2*.25+BAY[yy%4,xx%4]*.5-(yy-G)/260),0,3).astype(int)
    top=G+np.round(nd.gaussian_filter1d(r.randn(W),5)*4).astype(int);m=yy>=top[None];c.rgb[m]=rock[q][m]
    # layered stones
    for _ in range(150):
        x,y=r.randint(0,W),r.randint(G+8,H);s=r.uniform(2,5.5);c.at(x,y);c.part([Sm((-s,0),(-s*.7,-s*.7),(s*.6,-s*.6),(s,0),(s*.5,s*.6),(-s*.6,s*.5))],rock,bias=-.12)
    for x in range(W):
        y=top[x];c.rgb[y]=hx('3d5a3a');c.rgb[y+1]=hx('263c2a');
        if r.rand()<.4:c.rgb[y-1,x]=hx('4d6e44')
        c.rgb[:,x][y]=hx('466a40');c.rgb[y+1:y+3,x]=hx('233627')
        if r.rand()<.3:c.rgb[y+3:y+5,x]=hx('233627')
    return c
def shaft(c,x,y,h):
    c.at(x,y);c.flat([Pg((-6,-2),(6,-2),(6,h+3),(-6,h+3))],'#08080e')
    c.part([Ln(1.4,(-3.5,-2),(-3.5,h+3)),Ln(1.4,(3.5,-2),(3.5,h+3))],'wood',out=False)
    for q in range(0,h+2,3):c.flat([Ln(1,(-3.5,q),(3.5,q))],'#66392a')
SX,SY,SW,SH=306,3,168,264
def slab_shape(g=0):
    a=SX+g;b=SX+SW-g;t=SY+g
    arch=[(320+g+ (140-2*g)*(1-math.cos(math.pi*k/24))/2, 24-(20-g*.9)*math.sin(math.pi*k/24)) for k in range(25)]
    return ('p',[(a,SY+SH-g),(a,26+g),(a+4,23+g),(320+g,23+g)]+arch+[(b-4,23+g),(b,26+g),(b,SY+SH-g)])
def slab(c):
    c.at(0,0)
    sh=nd.binary_dilation(c.mask([slab_shape()]),iterations=3);c.rgb[sh]*=.45
    m=c.part([slab_shape()],'slab',tex=.16,k=.06,bias=-.2)
    # carved line
    a=c.mask([slab_shape(4)]);b=nd.binary_erosion(a);c.rgb[a&~b]=hx('14151e');b2=np.roll(a&~b,(1,1),(0,1))&m;c.rgb[b2&~(a&~b)]=hx('565c70')
    for p in([(308,150),(313,158),(311,166),(316,174)],[(472,205),(466,212),(468,220)],[(340,264),(346,258),(344,250)]):c.flat([Ln(1,*p)],'#0d0e15')
    r=np.random.RandomState(9)
    for x in list(range(307,344,3))+list(range(446,474,3)):
        y=266-r.randint(0,7);c.part([E_(x,y,r.uniform(2,4),r.uniform(1.6,3))],'leaf',out=False,bias=-.12)
    for y in(48,54,61,66):c.part([E_(307,y,2,3)],'leaf',out=False,bias=-.15)
    c.at(0,0)
    for y in(172,):
        c.flat([Pg((316,y),(464,y),(464,y+1),(316,y+1))],'#14151e');c.flat([Pg((316,y+1),(464,y+1),(464,y+2),(316,y+2))],'#565c70')
NX,NY,NW,NH=318,13,144,86
def niche(i):
    c=Cv(NW,NH);fy=NH-10;L=scenery(i,c,fy)
    s=[1.42,1.4,1.2,1.24,1.05][i];c.at(NW/2,fy+4,s);BOSS[i](c)
    light(c,[(NW/2,NH*.45,105,L[0][3] if i else (.9,1.1,.75),1)]+[q for q in L[1:] if i==4],(.44,.44,.5),.75)
    z=Cv(NW,NH);A=[(NW*(1-math.cos(math.pi*k/30))/2,22-22*math.sin(math.pi*k/30)) for k in range(31)]
    m=z.mask([('p',[(0,NH),(0,22)]+A+[(NW,22),(NW,NH)])])
    d=nd.distance_transform_edt(np.pad(m,1))[1:-1,1:-1];c.rgb[d<=1.1]=hx('0a0a10');c.rgb[(d>1.1)&(d<=2.2)]=hx(ACC[i])*.55;c.rgb[(d>2.2)&(d<=4)]*=.5
    c.a=m;return c.img()
def skulls_btn(n,on,hov=False):
    c=plate(48,28,'blood' if on else 'iron',hov,on)
    for k in range(n):skull(c,24+(k-(n-1)/2)*11,11.5,.82,'bone' if on or hov else ramp('2a2c38 4a4e5e 757b8d 9aa0b2'))
    return c.img()
def enter(st):
    if st=='locked':
        c=plate(152,34,'iron')
        for x in(-1,):
            for q in range(0,38,5):
                for sx in(0,1):
                    X=q if not sx else 152-q;c.at(0,0);c.part([E_(X,4+q*.62,3,2)],'iron',bias=.15);c.part([E_(X,29-q*.62,3,2)],'iron',bias=.15)
        m=nd.binary_erosion(np.ones((34,152),bool));c.a&=m|c.a
        return c.img()
    c=plate(152,34,'blood',st=='hover')
    for x in(17,135):skull(c,x,19,1.35)
    return c.img()
def lootimg(i,k):
    c=plate(48,38,'iron');m=c.mask([Pg((4,3),(44,3),(44,26),(4,26))]);c.rgb[m]=hx('0f1017')
    rm={0:['gold','slime','slime'],1:['bone','silk','violet'],2:['ice','steel','ice'],3:[0,0,0],4:['violet','violet','bone']}[i][k]
    yy,xx=np.mgrid[:38,:48];g=np.clip(1-np.hypot(xx-24,yy-14)/19,0,1);g=np.floor(g*4+BAY[yy%4,xx%4]+.5)/4;c.rgb[m]+=(np.clip(g,0,1)[...,None]*hx(ACC[i])*.36)[m]
    c.at(24,14.5,.92);icon(c,LOOT[i][k],rm);return c.img()
def small(k):
    c=Cv(11,11,5.5,5.5)
    if k=='team':c.part([Sm((-4,5),(-4,1),(0,-1),(4,1),(4,5))],'steel');c.part([E_(0,-2.4,2.4)],'bone')
    if k=='time':c.part([Pg((-3,-4),(3,-4),(.6,0),(3,4),(-3,4),(-.6,0))],'silk');c.part([Ln(1.5,(-4,-4),(4,-4)),Ln(1.5,(-4,4),(4,4))],'wood');c.flat([Pg((0,1.4),(2,3.4),(-2,3.4))],'#f0bb3c')
    if k=='fee':c.part([E_(0,0,4.2)],'gold');c.flat([Ln(1,(0,-1.6),(0,1.6))],'#8a4a16')
    return c.img()


# ---------------- the pages ----------------
S=Set('dungeongate','dungeon',10);VAR={}
def pk(i):return [('{dg_pick}','==',i+1)]
BONE,GREY='#f5ecd0','#c3c6d4'
MODE=['normal','hard','nightmare'];ML=['NORMAL','HARD','NIGHTMARE']
NAV=[('Team','dungeon_team'),('Supplies','dungeon_supplies'),('Souls','dungeon_souls'),('Trophies','dungeon_trophies')]
def navpic(c,k,x,y,s=1):
    c.at(x,y,s)
    if k==0:c.part([Ln(2,(-5,8),(-5,-8))],'wood');c.part([Pg((-4,-8),(8,-8),(5,-3.5),(8,1),(-4,1))],'blood')
    if k==1:c.at(x,y+1,s*.72);icon(c,'Venom','blood')
    if k==2:c.flat([Sm((-6,3),(-5,-3),(0,-10),(4,-4),(6,2),(4,7),(-4,7))],'#6a2cc0');c.flat([Sm((-3.5,4),(-3,0),(0,-5),(3,1),(3,5),(0,7))],'#c890ff');c.flat([Sm((-1.4,5),(0,0),(1.6,4),(0,6.6))],'#f6e6ff')
    if k==3:c.part([Sm((-5,-8),(5,-8),(4,0),(0,3),(-4,0))],'gold');c.part([Pg((-1.4,2),(1.4,2),(1.6,6),(-1.6,6))],'gold');c.part([Pg((-4,5),(4,5),(4,8),(-4,8))],'wood');c.flat([Ln(1.2,(-5,-6),(-8,-5),(-5,-1)),Ln(1.2,(5,-6),(8,-5),(5,-1))],'#c98322')
def navbtn(k,h):
    c=plate(26,24,'iron',h,cut=2);navpic(c,k,13,11.5,.95);return c.img()
def hall(seed,lights,amb=(.42,.42,.52),floor=None,extra=None):
    c=Cv(W,H);bricks(c,ramp('15131f 1d1a2a 28243a 353049'),seed,22,11)
    if floor:
        c.at(0,0)
        for x in range(-10,W,30):c.part([Pg((x,floor),(x+29,floor),(x+29,floor+16),(x,floor+16))],'stone',k=.3,bias=-.08)
        vgrad(c,ramp('15161f 101118 0c0d13'),floor+16)
    if extra:extra(c)
    light(c,lights,amb,.75);return c
def topbar(c):
    c.at(0,0);c.part([Pg((-3,-3),(W+3,-3),(W+3,29),(-3,29))],'slab',tex=.14,k=.1,bias=-.2);c.flat([Pg((-1,30),(W+1,30),(W+1,32),(-1,32))],'#07070c')
def panel(c,x,y,w,h,line=True):
    c.at(x,y);c.part([Pg((3,0),(w-3,0),(w,3),(w,h-3),(w-3,h),(3,h),(0,h-3),(0,3))],'slab',tex=.13,k=.12,bias=-.22)
    if line:c.flat([Ln(1,(4,4),(w-4,4),(w-4,h-4),(4,h-4),(4,4))],'#171822')
def frame(title,cur):
    S.B('Back',S.img('Back',back(0)),S.img('Back hover',back(1)),5,4,[CK,'open:dungeon_home']);S.T(title,31,8,130,14,BONE,1.8,big=True)
    for k,(n,p) in enumerate(NAV):
        x=196+k*64;w=62
        if k==cur:S.I(n+' tab',tab(1),x,3);S.T(n.upper(),x+1,11,w-2,9,'#ffffff',.9,'center',True)
        else:S.B(n+' tab',tab(0),tab(2),x,3,[CK,'open:'+p],n.upper(),GREY,.9)
    S.B('Close',S.img('Close',closeb(0)),S.img('Close hover',closeb(1)),456,4,['close'])
def tab(m):return plate(62,24,'blood' if m==1 else 'iron',m==2,m==1)
def back(h):
    c=plate(20,20,'iron',h);c.flat([Ln(2.2,(12,4.5),(7.5,9),(12,13.5))],'#f5ecd0');return c.img()
def btn(w,h=20,rm='blood',hv=0):return plate(w,h,rm,hv)
def BT(name,x,y,w,h,acts,label,sc=1,rm='blood',vis=(),col='#fff6dc',tip=''):return S.B(name,btn(w,h,rm),btn(w,h,rm,1),x,y,acts,label,col,sc,vis,tip)

# 1 home
V={'dg_pick':'1','dg_mode':'normal','dg_mult':'1'}
for i in range(5):V[f'dg_lv_{i+1}']=str(LV[i]);V[f'dg_fee_{i+1}']=str(FEE[i]);V[f'dg_go_{i+1}']='warp '+KEY[i]
S.page('dungeon_home','Dungeons','dungeons',V,'#0d0c1c')
bg=backdrop()
for x,y,h in((66,104,10),(200,104,10),(120,176,10),(236,176,10)):shaft(bg,x,y,h)
bg.at(0,0);bg.flat([Pg((133,82),(147,82),(147,94),(133,94)),Pg((159,152),(173,152),(173,164),(159,164))],'#08080e')
bg.part([Pg((132,92),(148,92),(148,95),(132,95))],'wood');bg.part([Pg((158,162),(174,162),(174,165),(158,165))],'wood')
bg.at(184,36);bg.flat([Pg((-5,0),(5,0),(5,9),(-5,9))],'#07060d')
slab(bg);S.I('Backdrop',bg,0,0);S.T('DUNGEONS',10,9,112,16,BONE,2,big=True)
ROOMS=[[S.img(f'{HALL[i].title()} {m}',room(i,m)) for m in('dim','hover','lit')] for i in range(5)]
LK=S.img('Lock',lock())
for i in range(5):
    x,y,w,h=RECT[i];p=str(i+1);d,hv,l=ROOMS[i];no=[('{dg_pick}','!=',p)]
    S.B(f'Look at {HALL[i].title()}',d,hv,x,y,[CK,f'set:dg_pick={p}'],vis=no);S.I(HALL[i].title()+' open',l,x,y,pk(i))
    ty=y+h-11;S.T(HALL[i],x+6,ty,w-66,9,'#b9bccb',1,big=True,vis=no);S.T(HALL[i],x+6,ty,w-66,9,'#ffffff',1,big=True,vis=pk(i))
    lv='{dg_lv_%s}'%p
    S.T('Level '+lv,x+w-56,ty,50,9,'#a0e25a',1,'right',vis=[('%player_level%','>=',lv)]);S.T('Level '+lv,x+w-56,ty,50,9,'#ff8a7a',1,'right',vis=[('%player_level%','<',lv)])
    S.I('Lock',LK,x+w-60,y+h-14,[('%player_level%','<',lv)])
for k,(n,p) in enumerate(NAV):S.B(n,S.img(n+' button',navbtn(k,0)),S.img(n+' button hover',navbtn(k,1)),192+k*28,5,[CK,'open:'+p],tip='&f'+n)
def modes(x0,y):
    for k in range(3):
        x=x0+k*52;on=[('{dg_mode}','==',MODE[k])];off=[('{dg_mode}','!=',MODE[k])]
        S.B(ML[k].title(),skulls_btn(k+1,False),skulls_btn(k+1,False,True),x,y,[CK,'set:dg_mode='+MODE[k],f'set:dg_mult={[1,2,4][k]}'],vis=off);S.I(ML[k].title()+' chosen',skulls_btn(k+1,True),x,y,on)
        S.T(ML[k],x+1,y+16,46,8,GREY,.8,'center',True,off);S.T(ML[k],x+1,y+16,46,8,'#ffffff',.8,'center',True,on)
def go(x,y):
    for i in range(5):
        lv='{dg_lv_%d}'%(i+1);say=f'&cLevel {lv} needed for this hall.';fee='{dg_fee_%d*dg_mult}'%(i+1)
        S.B('Enter '+HALL[i].title(),enter('n'),enter('hover'),x,y,[f'require:%player_level% >= {lv}|{say}','pay:'+fee,'close','sound:minecraft:block.iron_door.open;0.9;0.6','player:{dg_go_%d}_{dg_mode}'%(i+1)],'ENTER','#fff6dc',2,pk(i)+[('%player_level%','>=',lv)],grow=True)
        S.B('Too low for '+HALL[i].title(),enter('locked'),None,x,y,['sound:minecraft:block.chain.place;0.9;0.7',f'message:{say} You are level %player_level%.'],f'LEVEL {lv} NEEDED','#ffb0a4',1.1,pk(i)+[('%player_level%','<',lv)])
def lootrow(x0,y):
    for i in range(5):
        for k in range(3):S.I(LOOT[i][k],lootimg(i,k),x0+k*52,y,pk(i));S.T(LOOT[i][k],x0+1+k*52,y+27,46,8,'#dfe1ea',.9,'center',vis=pk(i))
for i in range(5):
    z=niche(i);S.B('About '+NAME[i].title(),z,None,NX,NY,[CK,'open:dungeon_boss'],vis=pk(i),tip='&fAbout '+NAME[i].title())
    S.T(NAME[i],312,103,156,11,BONE,1.4,'center',True,pk(i));S.T(LINE[i],310,115,160,9,GREY,.9,'center',vis=pk(i))
modes(314,127)
for x,k in((316,'team'),(361,'time'),(418,'fee')):S.I('Icon '+k,small(k),x,159)
for i in range(5):
    S.T(TEAM[i],329,160,28,9,'#ffffff',vis=pk(i));S.T(TIME[i],374,160,42,9,'#ffffff',vis=pk(i))
    S.T('${dg_fee_%d*dg_mult}'%(i+1),431,160,36,9,'#f0bb3c',vis=pk(i)+[('{dg_fee_%d}'%(i+1),'>',0)]);S.T('Free',431,160,36,9,'#a0e25a',vis=pk(i)+[('{dg_fee_%d}'%(i+1),'<=',0)])
lootrow(314,178);go(314,224)
S.B('Close',S.img('Close',closeb(0)),S.img('Close hover',closeb(1)),456,3,['close'])

# 2 boss
def stage(i):
    w,h=286,176;c=Cv(w,h);fy=h-20;L=scenery(i,c,fy);s=[2.75,2.7,2.35,2.45,2.05][i];c.at(w/2,fy+8,s);BOSS[i](c)
    light(c,[(w/2,h*.45,190,L[0][3] if i else (.9,1.1,.75),1)]+L[1:],(.42,.42,.48),.8)
    z=np.ones((h,w),bool);d=nd.distance_transform_edt(np.pad(z,1))[1:-1,1:-1];c.rgb[d<=1]=hx('07070c');c.rgb[(d>1)&(d<=2)]=hx(ACC[i])*.6;c.rgb[(d>2)&(d<=4)]*=.5;return c.img()
MOVES=[[('Belly flop','Jump away when he crouches.'),('Slime spit','Slows you. Keep moving.'),('Split','Three small ones. Hit fast.')],
 [('Web shot','Bring a sword to cut free.'),('Drop','Watch for her shadow.'),('Brood','Eggs hatch at half health.')],
 [('Ice sweep','Stand behind him.'),('Frost breath','Hide behind a pillar.'),('Oath','Heals once. Break the ice.')],
 [('Double fist','Leave the red ring.'),('Lava crack','Never stand on orange.'),('Overheat','Hit the open chest.')],
 [('Soul bolt','Step left, then right.'),('Call guards','Kill the guards first.'),('Last order','Reach a candle in time.')]]
WEAK=['Fire','Light','Heat','Water','Holy light'];HP=['500','900','1,600','2,400','5,000']
def movei(i,k):
    c=plate(24,24,'iron',cut=2);c.at(12,11.5,1)
    [lambda:(c.part([Pg((-3,-8),(3,-8),(3,0),(7,0),(0,8),(-7,0),(-3,0))],'blood')),
     lambda:(c.part([E_(3,-1,5)],{0:'slime',1:'silk',2:'ice',3:'lava',4:'violet'}[i]),c.flat([Ln(1.4,(-8,5),(-3,2)),Ln(1.4,(-8,0),(-4,-1)),Ln(1.4,(-5,8),(-1,5))],ACC[i])),
     lambda:(skull(c,12,14,1.05))][k]();return c.img()
S.page('dungeon_boss','Boss','',{},'#0d0c1c')
c=hall(3,[(145,120,220,(.8,.75,1),1),(400,90,130,(1,.8,.6),.7)]);topbar(c);panel(c,302,38,172,226);S.I('Hall',c,0,0)
frame('BOSS',9)
for i in range(5):
    S.I(NAME[i].title(),stage(i),8,38,pk(i));S.T(NAME[i],308,46,160,13,BONE,1.5,'center',True,pk(i));S.T('Health '+HP[i],312,62,76,9,'#ff8a7a',vis=pk(i));S.T('Weak: '+WEAK[i],386,62,80,9,'#f0bb3c',1,'right',vis=pk(i))
    for k in range(3):S.I('Move',movei(i,k),311,77+k*30,pk(i));S.T(MOVES[i][k][0].upper(),340,79+k*30,128,9,'#ffffff',.95,big=True,vis=pk(i));S.T(MOVES[i][k][1],340,90+k*30,132,9,GREY,.8,vis=pk(i))
def head(i,m):
    w,h=52,46;c=Cv(w,h);bricks(c,WALL[i],i);c.at(w/2,[58,62,82,76,72][i],[1.35,1.4,1.55,1.5,1.35][i]);BOSS[i](c);light(c,[(w/2,20,50,(1,1,1.1),1)],(.4,.4,.46) if m!='on' else (.6,.6,.6),{'on':.6,'off':.1,'hv':.4}[m])
    d=nd.distance_transform_edt(np.pad(np.ones((h,w),bool),1))[1:-1,1:-1];c.rgb[d<=1]=hx('07070c');c.rgb[(d>1)&(d<=2)]=hx(ACC[i])*{'on':1,'off':.3,'hv':.7}[m];return c.img()
for i in range(5):
    x=8+int(i*58.5);S.B('See '+NAME[i].title(),head(i,'off'),head(i,'hv'),x,218,[CK,f'set:dg_pick={i+1}'],vis=[('{dg_pick}','!=',i+1)]);S.I('Chosen '+NAME[i].title(),head(i,'on'),x,218,pk(i))
S.T('DROPS',311,168,80,9,BONE,.95,big=True);lootrow(312,178);BT('Choose this hall',312,226,152,30,[CK,'open:dungeon_home'],'CHOOSE THIS HALL',1.15)
# 3 team
S.page('dungeon_team','Team','',{'dg_friend':''},'#0d0c1c')
def ex(c):
    for x,s in((62,1),(178,1),(294,1),(410,1)):
        c.at(x,150);c.part([Pg((-40,0),(-34,-8),(34,-8),(40,0),(40,10),(-40,10))],'stone',k=.2)
        c.at(x,33);c.part([Pg((-30,0),(30,0),(30,60),(0,76),(-30,60))],'blood',bias=-.1,k=.15);c.flat([Ln(1,(-26,2),(-26,57),(0,71),(26,57),(26,2))],'#c98322')
        skull(c,x,62,1.7,'gold');
    for x in(120,236,352):torch(c,x,84);
c=hall(5,[(120,80,95,(1.2,.85,.55),1),(236,80,95,(1.2,.85,.55),1),(352,80,95,(1.2,.85,.55),1)],floor=152,extra=ex);topbar(c);panel(c,8,176,296,88);panel(c,312,176,160,88);S.I('Hall',c,0,0);frame('TEAM',0)
def shade():
    c=Cv(44,76);c.at(22,74);c.part([Pg((-6,-2),(-6,-26),(6,-26),(6,-2),(.8,-2),(.8,-22),(-.8,-22),(-.8,-2)),Pg((-13,-26),(-13,-50),(13,-50),(13,-26))],ramp('171722 20202e 2a2a3b'));c.part([Pg((-10,-50),(-10,-71),(10,-71),(10,-50))],ramp('1a1a26 252535 303043'));c.flat([Ln(2.4,(0,-44),(0,-32)),Ln(2.4,(-6,-38),(6,-38))],'#8a91a3');return c.img()
S.MODEL(40,66,44,78);S.T('You',22,150,80,9,'#ffffff',1,'center')
for x in(178,294,410):S.I('Free place',shade(),x-22,68);S.T('Free place',x-40,150,80,9,GREY,1,'center')
S.T('CALL A FRIEND',18,184,130,10,BONE,1.1,big=True);S.T('Write the name, then call them to you.',18,197,270,9,GREY,.9)
S.IN('Name of a friend','dg_friend',18,209,276,18,'Player name','#ffffff','#101119','#596175')
nm='require:{dg_friend}x != x|&eWrite a name first.'
BT('Call them here',18,233,136,24,[nm,OK,'player:tpahere {dg_friend}'],'CALL THEM HERE',1);BT('Go to them',160,233,134,24,[nm,OK,'close','player:tpa {dg_friend}'],'GO TO THEM',1,'iron')
S.T('SOMEBODY CALLED?',322,184,140,10,BONE,1.1,big=True);S.T('Answer the last call you got.',322,197,146,9,GREY,.9)
BT('Accept',322,211,140,22,[OK,'close','player:tpaccept'],'ACCEPT',1.1);BT('Refuse',322,237,140,20,[CK,'player:tpdeny'],'REFUSE',1,'iron')
# 4 supplies
S.page('dungeon_supplies','Supplies','',{},'#0d0c1c')
GOODS=[('cooked_beef',16,90,'Steak'),('arrow',64,80,'Arrows'),('golden_apple',2,220,'Gold apples'),('shield',1,60,'Shield'),('torch',32,40,'Torches'),('ender_pearl',4,180,'Pearls'),('milk_bucket',1,30,'Milk'),('totem_of_undying',1,2500,'Totem')]
def merchant(c,x,y,s):
    c.at(x,y,s);c.part([Sm((-22,2),(-21,-22),(-12,-36),(12,-36),(21,-22),(22,2))],'robe',bias=-.05);c.part([Sm((-13,-32),(-12,-50),(0,-60),(12,-50),(13,-32),(0,-26))],'robe');c.flat([Sm((-8,-34),(-8,-47),(0,-52),(8,-47),(8,-34),(0,-30))],'#0c0716');c.flat([E_(-3.4,-42,1.7,1.3),E_(3.4,-42,1.7,1.3)],'#ffd45a',1)
    c.sym([Sm((8,-28),(18,-26),(17,-12),(6,-13))],'robe',bias=.08);c.sym([E_(6,-12,3.4,2.6)],'bone');c.part([Pg((-1.5,-26),(1.5,-26),(1.5,-23),(-1.5,-23))],'gold')
def ex(c):
    c.at(74,120);c.flat([Sm((-58,130),(-58,-30),(0,-78),(58,-30),(58,130))],'#0b0914')
    merchant(c,74,206,2.1);c.at(0,0);c.part([Pg((6,204),(142,204),(142,214),(6,214))],'wood',k=.4,bias=.1);c.part([Pg((12,214),(136,214),(136,262),(12,262))],'wood',k=.12,bias=-.1);[c.flat([Ln(1,(x,215),(x,261))],'#24120e') for x in range(28,136,18)]
    c.at(26,203);c.part([Pg((-4,0),(-4,-12),(4,-12),(4,0))],'bone');c.flat([Sm((-2,-13),(0,-21),(2,-13))],'#ffb52c',1);c.at(122,203,.9);icon(c,'Skull','bone')
    c.at(0,0);[c.part([Pg((152,y),(474,y),(474,y+5),(152,y+5))],'wood',bias=.05) for y in(142,256)]
c=hall(8,[(26,182,120,(1.3,.9,.5),1),(310,90,230,(1.1,.85,.65),.9),(74,150,70,(.7,.5,1),.5)],extra=ex);topbar(c);S.I('Shop',c,0,0);frame('SUPPLIES',1)
def card(h):
    c=plate(76,100,'iron',0,cut=3);c.at(0,0);c.flat([Pg((5,16),(71,16),(71,62),(5,62))],'#0f1017');m=c.mask([Pg((5,16),(71,16),(71,62),(5,62))]);yy,xx=np.mgrid[:100,:76];g=np.floor(np.clip(1-np.hypot(xx-38,yy-40)/34,0,1)*4+dither(100,76)+.5)/4;c.rgb[m]+=(np.clip(g,0,1)[...,None]*hx('ffb060')*.3)[m];return c.img()
for k,(it,n,pr,nm_) in enumerate(GOODS):
    x=154+k%4*80;y=40+k//4*114;S.I('Card',card(0),x,y);S.T(nm_,x+2,y+5,72,9,'#ffffff',.9,'center');S.IT(it,x+22,y+22,32);S.T(f'x{n}',x+40,y+52,28,9,BONE,1,'right')
    BT('Buy '+nm_,x+5,y+66,66,24,['sound:minecraft:entity.villager.yes;0.6;1',f'buy:minecraft:{it}:{n}:{pr}'],f'${pr}',1.1)
S.I('Coin',small('fee'),20,222);S.T('%vault_eco_balance_formatted%',36,223,96,9,'#f0bb3c',1.1);S.T('Take what you need.',18,240,112,9,GREY,.9,'center')
# 5 souls
S.page('dungeon_souls','Souls','',{},'#0d0c1c')
SOUL='{calc:floor(%statistic_mob_kills%/5)-{saved:dg_spent|0}}'
BOON=[('strength','Strength',20,'More damage'),('resistance','Stone skin',20,'Less damage'),('speed','Swift feet',12,'Run faster'),('regeneration','Mending',25,'Heals slowly'),('night_vision','Cat eyes',8,'See in the dark'),('fire_resistance','Fireproof',15,'Walk in lava')]
def ex(c):
    for x in(24,216):c.at(x,226);c.part([Pg((-9,0),(-9,-196),(9,-196),(9,0))],'throne',bias=.05);c.part([Pg((-14,2),(-14,-9),(14,-9),(14,2))],'throne',bias=.1)
    c.at(120,222);c.part([Pg((-66,8),(-58,-4),(58,-4),(66,8))],'throne',bias=.15,k=.4);c.part([Pg((-46,-4),(-40,-14),(40,-14),(46,-4))],'throne',bias=.15,k=.4)
    c.part([Sm((-14,-14),(-9,-34),(-26,-44),(26,-44),(9,-34),(14,-14))],'throne',bias=.18);c.part([Pg((-31,-52),(31,-52),(26,-42),(-26,-42))],'gold')
    for a,col in((1,'#3a1470'),(.8,'#6a2cc0'),(.58,'#a35cf0'),(.34,'#e0bcff')):c.flat([Sm(*[(x*a,-52+y*a) for x,y in((-24,0),(-27,-22),(-14,-44),(-12,-62),(0,-94),(8,-66),(18,-48),(27,-24),(24,0),(0,4))])],col,1)
    c.flat([E_(-5,-68,3,4),E_(5,-68,3,4)],'#1a0c2e');c.flat([Sm((-4,-58),(0,-60),(4,-58),(2,-54),(-2,-54))],'#1a0c2e')
    for x,y,s in((58,96,.8),(182,82,.9),(68,60,.6),(176,132,.6),(52,150,.6),(190,176,.7)):c.at(x,y,s);c.flat([Sm((-4,2),(-2,-4),(3,-12),(4,-2),(3,4),(-2,5))],'#8a4ae0',1);c.flat([E_(.4,.6,2)],'#e8ccff',1)
c=hall(11,[(120,130,170,(1,.7,1.45),1.1),(350,140,200,(.75,.6,1),.7)],floor=228,extra=ex);topbar(c);panel(c,240,38,234,226);S.I('Altar',c,0,0);frame('SOULS',2)
S.T('Five defeated monsters bring one soul.',8,250,226,9,GREY,.9,'center');S.T('YOUR SOULS',252,47,100,10,BONE,1.1,big=True);S.T(SOUL,360,44,102,16,'#d6a4ff',2,'right',True)
c=Cv(216,1);c.flat([Pg((0,-1),(216,-1),(216,2),(0,2))],'#565c70')
def slot(m):return plate(218,30,'iron',m,cut=2)
for k,(ef,nm_,co,de) in enumerate(BOON):
    y=66+k*32;S.I('Row',slot(0),248,y);S.IT({'strength':'blaze_powder','resistance':'iron_chestplate','speed':'sugar','regeneration':'ghast_tear','night_vision':'golden_carrot','fire_resistance':'magma_cream'}[ef],253,y+4,20)
    S.T(nm_.upper(),279,y+5,100,9,'#ffffff',.95,big=True);S.T(de+', 10 min',279,y+16,108,9,GREY,.85)
    acts=[f'require:{SOUL} >= {co}|&cNot enough souls.',f'save:dg_spent+={co}','sound:minecraft:block.respawn_anchor.charge;0.7;1.2',f'console:minecraft:effect give %player_name% minecraft:{ef} 600 0 true']
    BT('Take '+nm_,392,y+3,70,22,acts,f'{co} SOULS',.95,vis=[(SOUL,'>=',co)]);S.B('Too few for '+nm_,btn(70,22,'iron'),None,392,y+3,[NO,'message:&cNot enough souls.'],f'{co} SOULS','#8a91a3',.95,[(SOUL,'<',co)])
# 6 trophies
TR=[(25,150,'Rat catcher'),(150,500,'Bone breaker'),(500,1500,'Night guard'),(1500,4000,'Monster bane'),(5000,12000,'King slayer')]
def trophy(i,on):
    c=Cv(84,92);c.at(42,88);rm=['wood','steel','gold','ice','violet'][i] if on else ramp('12121a 1c1c27 272735');P=c.part
    P([Pg((-22,0),(-22,-9),(22,-9),(22,0))],'wood' if on else rm);P([Pg((-15,-9),(-12,-15),(12,-15),(15,-9))],'gold' if on else rm)
    if on:
        c.at(42,72,[.98,.98,.98,.9,.86][i]);BOSS[i](c)
        # the boss as a little statue in one metal
        m=np.zeros_like(c.a);m[:74]=c.a[:74];lum=c.rgb.mean(2)/255;r=R[rm] if isinstance(rm,str) else rm;t=np.clip((lum**.75*len(r)*1.05+dither(92,84)*.4).astype(int),0,len(r)-1);keep=c.rgb.sum(2)<60
        yy=np.mgrid[:92,:84][0];z=c.a&(yy<72)&~keep;c.rgb[z]=r[t][z]
    else:P([Sm((-4,-15),(-5,-28),(-16,-36),(-17,-58),(17,-58),(16,-36),(5,-28),(4,-15))],rm);c.flat([Ln(3,(-5,-50),(0,-54),(5,-49),(0,-42),(0,-38)),E_(0,-33,1.8)],'#4a4e5e')
    return c.img()
S.page('dungeon_trophies','Trophies','',{},'#0d0c1c')
def ex(c):
    c.at(0,0);c.part([Pg((6,142),(474,142),(474,151),(6,151))],'wood',bias=.1,k=.5);c.part([Pg((6,151),(474,151),(474,156),(6,156))],'wood',bias=-.15)
    for x in(12,464):c.part([Pg((x-5,36),(x+5,36),(x+5,142),(x-5,142))],'wood',bias=-.05)
c=hall(14,[(80,90,130,(1.25,.95,.6),.9),(240,90,130,(1.25,.95,.6),.9),(400,90,130,(1.25,.95,.6),.9)],extra=ex);topbar(c);panel(c,6,160,468,104);S.I('Hall',c,0,0);frame('TROPHIES',3)
K='%statistic_mob_kills%'
for i,(n,mny,nm_) in enumerate(TR):
    x=22+i*89;q=f'dg_t{i+1}';got=('{toggle:%s}'%q,'==','true');not_=('{toggle:%s}'%q,'!=','true')
    S.I(nm_,trophy(i,1),x,54,[got]);S.I('Not yet',trophy(i,0),x,54,[not_])
    S.T(nm_,x-3,168,90,9,'#ffffff',.9,'center');S.T('{bar:%s/%d:10:&c■:&8■}'%(K,n),x-3,182,90,9,'#ffffff',1,'center',vis=[not_]);S.T(f'{n:,} monsters',x-3,195,90,9,GREY,.85,'center',vis=[not_]);S.T('On your shelf',x-3,188,90,9,'#f0bb3c',.9,'center',vis=[got])
    BT('Claim '+nm_,x+2,210,80,24,[f'require:{K} >= {n}|&cNot yet.',f'require:{{toggle:{q}}} != true|&cYou have it already.',f'toggle:{q}:on','sound:minecraft:ui.toast.challenge_complete;0.6;1.1',f'console:eco give %player_name% {mny}'],f'TAKE ${mny:,}',.95,vis=[not_,(K,'>=',n)])
    S.I('Closed',btn(80,24,'iron'),x+2,210,[not_,(K,'<',n)]);S.T(f'${mny:,}',x+3,216,78,9,'#8a91a3',1,'center',True,[not_,(K,'<',n)])
S.T('You have defeated '+K+' monsters.',16,246,448,9,BONE,1,'center')
S.save('kaizer_dungeon')
