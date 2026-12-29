from art import *
import json,base64,io,sys
W,H=480,270
LV=[5,10,20,30,45];KEY=['cellar','gallery','vault','forge','throne']
HALL=['MOSS CELLAR','SILK GALLERY','FROZEN VAULT','EMBER FORGE','HOLLOW THRONE']
NAME=['OLD GULP','MOTHER SILK','SIR RIME','CINDERJAW','THE HOLLOW KING']
LINE=['Swallows first, asks later.','She felt you on the stairs.','Frozen on guard, still awake.','Do not stand near its fists.','He kept the seat warm for you.']
TEAM=['1-4','1-4','2-4','2-5','3-5'];TIME=['10 min','15 min','20 min','25 min','40 min'];FEE=[0,50,150,300,1000]
ACC=['#a0e25a','#c98cf0','#7fe6ff','#ff9a2c','#c890ff']
LOOT=[('Crown','Blade','Jelly'),('Fang','Cloak','Venom'),('Blade','Shield','Heart'),('Hammer','Core','Ring'),('Crown','Staff','Skull')]
RECT=[(8,42,128,64),(144,42,154,64),(8,112,154,66),(170,112,128,66),(8,184,290,80)]
WALL=[ramp('16241f 20342a 2b4636 385843'),ramp('1b1428 281d3a 37294d 463661'),ramp('16283f 21405e 2f5a7d 41769b'),ramp('26120f 3c1c16 54291e 6d3a28'),ramp('140f24 201838 2f2450 3f326a')]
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
    c.at(262,15);c.flat([E_(0,0,10)],'#2a2647');c.flat([E_(0,0,8.4)],'#e9dfc0');c.flat([E_(-2.5,-2,2),E_(3,2.4,1.5),E_(1.6,-4,1)],'#c9bc9c')
    c.flat([Ln(1,(-22,5),(16,5)),Ln(1,(-12,7),(24,7))],'#3b3459')
    # dead trees, graves, gate
    def tree(x,s):
        c.at(x,G+1,s);c.flat([Ln(2.6,(0,0),(1,-12)),Ln(1.6,(1,-12),(-6,-21),(-11,-23)),Ln(1.5,(1,-12),(5,-23),(11,-27)),Ln(1,(-6,-21),(-5,-28)),Ln(1,(5,-20),(13,-20)),Ln(1,(1,-8),(8,-13))],'#0b0914')
    tree(138,1);tree(226,.75);tree(296,.95);tree(118,.6)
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
def fix_ground(): pass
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
def skull(c,x,y,s,rm='bone',eye='#14101a'):
    c.at(x,y,s);c.part([Sm((-5,-3),(-4,-8),(0,-9.5),(4,-8),(5,-3),(3,0),(2.6,3),(-2.6,3),(-3,0))],rm);c.flat([E_(-2.1,-3.4,1.5),E_(2.1,-3.4,1.5)],eye);c.flat([Pg((0,-1.6),(1,.2),(-1,.2))],eye)
def plate(w,h,rm,hov=False,press=False,cut=3):
    c=Cv(w,h);P=lambda g,o=0:Pg((cut+g,g),(w-cut-g,g),(w-g,cut+g),(w-g,h-cut-g-o),(w-cut-g,h-g-o),(cut+g,h-g-o),(g,h-cut-g-o),(g,cut+g))
    c.flat([P(0)],R[rm][0]*.5);f=0 if press else 3
    c.flat([P(1)],R[rm][1]*.85);n=len(R[rm])
    m=c.flat([P(1,f)],R[rm][2 if not hov else 3]*(1 if not hov else .88))
    e=m&~nd.binary_erosion(m);yy=np.mgrid[:h,:w][0];top=e&(yy<h//2);c.rgb[top]=R[rm][3 if not hov else 4]*(.95);c.rgb[e&~top]=R[rm][1]
    return c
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

# ---------------- the page ----------------
images={};els=[];n=[0]
def img(name,im):
    b=io.BytesIO();im.save(b,'PNG',optimize=True);k='dungeon%d'%(len(images)+1);images[k]={'name':name,'data':'data:image/png;base64,'+base64.b64encode(b.getvalue()).decode(),'w':im.width,'h':im.height,'res':1};return k
MO=lambda h='none',p='none':{"intro":"auto","introMs":0,"introDelay":0,"loop":"none","loopMs":0,"loopAmount":1,"hover":h,"hoverMs":0,"press":p}
def base(t,name,x,y,w,h,vis,mo):n[0]+=1;return {"id":"dg%03d"%n[0],"type":t,"name":name,"x":x,"y":y,"w":w,"h":h,"rotation":0,"opacity":1,"parent":"","fanGroup":"","hidden":False,"locked":False,"scrollGroup":"","visibility":[dict(papi=a,op=o,value=str(v),invert=False) for a,o,v in vis],"motion":mo}
BX={"frames":[],"fps":8,"boxBg":"","boxBgAlpha":.94,"boxBorder":"","boxBorderWidth":1.5,"hoverBorder":"","group":"","detail":1}
def I(name,k,x,y,vis=()):e=base('image',name,x,y,images[k]['w'],images[k]['h'],vis,MO());e.update(image=k,**BX);els.append(e)
def T(name,t,x,y,w,h,col,sc=1,al='left',big=False,vis=(),shadow=True):
    e=base('text',name,x,y,w,h,vis,MO());e.update(text=t,color=col,scale=sc,shadow=shadow,align=al,live='%' in t or '{' in t,group='')
    if big:e['font']='big'
    els.append(e)
def B(name,k,hk,x,y,acts,label='',col='#ffffff',sc=1,vis=(),tip='',grow=False):
    e=base('button',name,x,y,images[k]['w'],images[k]['h'],vis,MO('grow' if grow else 'none','squish' if acts else 'none'));e.update(image=k,hoverImage=hk,**BX)
    e.update(label=label,labelColor=col,labelScale=sc,labelShadow=True,labelFont='big',live=False,actions=acts,hoverActions=[],unhoverActions=[],closeOnClick=False,hoverSound='',tooltip=tip,toggleVar='',togglePapi='',toggleOnValue='',toggleDefault=True,offImage=None,offHoverImage=None,onActions=[],offActions=[]);els.append(e)
CK='sound:minecraft:ui.button.click;0.5;'
bg=backdrop()
for x,y,h in((66,104,10),(200,104,10),(156,104,0),(120,176,10),(236,176,10)):
    if h:shaft(bg,x,y,h)
bg.at(0,0)
for x in(136,):bg.flat([Pg((133,82),(147,82),(147,94),(133,94))],'#08080e');bg.part([Pg((132,92),(148,92),(148,95),(132,95))],'wood')
bg.flat([Pg((159,152),(173,152),(173,164),(159,164))],'#08080e');bg.part([Pg((158,162),(174,162),(174,165),(158,165))],'wood')
bg.at(184,36);bg.flat([Pg((-5,0),(5,0),(5,9),(-5,9))],'#07060d')
slab(bg)
I('Backdrop',img('Backdrop',bg.img()),0,0)
T('Title','DUNGEONS',10,9,112,16,'#f5ecd0',2,big=True)
for i in range(5):
    x,y,w,h=RECT[i];p=str(i+1);d,hv,l=[img(f'{HALL[i].title()} {m}',room(i,m)) for m in('dim','hover','lit')]
    B(f'Look at {HALL[i].title()}',d,hv,x,y,[CK+('0.8' if i else '1'),f'set:dg_pick={p}'],vis=[('{dg_pick}','!=',p)])
    I(f'{HALL[i].title()} open',l,x,y,[('{dg_pick}','==',p)])
    ty=y+h-11
    T(f'Hall {p}',HALL[i],x+6,ty,w-66,9,'#b9bccb',1,big=True,vis=[('{dg_pick}','!=',p)])
    T(f'Hall {p} open',HALL[i],x+6,ty,w-66,9,'#ffffff',1,big=True,vis=[('{dg_pick}','==',p)])
    lv='{dg_lv_%s}'%p
    T(f'Level {p}','Level '+lv,x+w-56,ty,50,9,'#a0e25a',1,'right',vis=[('%player_level%','>=',lv)])
    T(f'Level {p} missing','Level '+lv,x+w-56,ty,50,9,'#ff8a7a',1,'right',vis=[('%player_level%','<',lv)])
LK=img('Lock',lock())
for i in range(5):
    x,y,w,h=RECT[i];I(f'Lock {i+1}',LK,x+w-60,y+h-14,[('%player_level%','<','{dg_lv_%d}'%(i+1))])
for i in range(5):
    v=[('{dg_pick}','==',i+1)]
    I(f'Portrait {NAME[i].title()}',img(NAME[i].title(),niche(i)),NX,NY,v)
    T(f'Boss {i+1}',NAME[i],312,103,156,11,'#f5ecd0',1.4,'center',True,v)
    T(f'Boss line {i+1}',LINE[i],310,115,160,9,'#c3c6d4',.9,'center',vis=v)
MODE=['normal','hard','nightmare'];ML=['NORMAL','HARD','NIGHTMARE']
for k in range(3):
    x=314+k*52;a,b,o=img(ML[k]+' off',skulls_btn(k+1,False)),img(ML[k]+' hover',skulls_btn(k+1,False,True)),img(ML[k]+' on',skulls_btn(k+1,True))
    B(ML[k].title(),a,b,x,127,[CK+str(1.2-.25*k),'set:dg_mode='+MODE[k],f'set:dg_mult={[1,2,4][k]}'],vis=[('{dg_mode}','!=',MODE[k])])
    I(ML[k].title()+' chosen',o,x,127,[('{dg_mode}','==',MODE[k])])
    T(ML[k].title()+' name',ML[k],x+1,143,46,8,'#c3c6d4',.8,'center',True,[('{dg_mode}','!=',MODE[k])])
    T(ML[k].title()+' name chosen',ML[k],x+1,143,46,8,'#ffffff',.8,'center',True,[('{dg_mode}','==',MODE[k])])
for x,k in((316,'team'),(361,'time'),(418,'fee')):I('Icon '+k,img(k,small(k)),x,159)
for i in range(5):
    v=[('{dg_pick}','==',i+1)]
    T(f'Team {i+1}',TEAM[i],329,160,28,9,'#ffffff',1,vis=v);T(f'Time {i+1}',TIME[i],374,160,42,9,'#ffffff',1,vis=v)
    T(f'Fee {i+1}','${dg_fee_%d*dg_mult}'%(i+1),431,160,36,9,'#f0bb3c',1,vis=v+[('{dg_fee_%d}'%(i+1),'>',0)])
    T(f'No fee {i+1}','Free',431,160,36,9,'#a0e25a',1,vis=v+[('{dg_fee_%d}'%(i+1),'<=',0)])
    for k in range(3):
        q=img(f'{NAME[i].title()} {LOOT[i][k]}',lootimg(i,k));B(f'Loot {LOOT[i][k]} {i+1}',q,None,314+k*52,178,[],vis=v,tip=f'&f{LOOT[i][k]}\n&7Dropped by {NAME[i].title()}')
        T(f'Loot name {LOOT[i][k]} {i+1}',LOOT[i][k],315+k*52,205,46,8,'#dfe1ea',.9,'center',vis=v)
en,eh,el=img('Enter',enter('n')),img('Enter hover',enter('hover')),img('Enter locked',enter('locked'))
for i in range(5):
    p=i+1;lv='{dg_lv_%d}'%p;v=[('{dg_pick}','==',p)];say=f'&cLevel {lv} needed for this hall.'
    B(f'Enter {HALL[i].title()}',en,eh,314,224,[f'require:%player_level% >= {lv}|{say}','pay:{dg_fee_%d*dg_mult}'%p,'close','sound:minecraft:block.iron_door.open;0.9;0.6','player:{dg_go_%d}_{dg_mode}'%p],'ENTER','#fff6dc',2,v+[('%player_level%','>=',lv)],grow=True)
    B(f'Too low for {HALL[i].title()}',el,None,314,224,['sound:minecraft:block.chain.place;0.9;0.7',f'message:{say} You are level %player_level%.'],f'LEVEL {lv} NEEDED','#ffb0a4',1.1,v+[('%player_level%','<',lv)])
B('Close',img('Close',closeb(0)),img('Close hover',closeb(1)),456,3,['close'])
V={'dg_pick':'1','dg_mode':'normal','dg_mult':'1'}
for i in range(5):V[f'dg_lv_{i+1}']=str(LV[i]);V[f'dg_fee_{i+1}']=str(FEE[i]);V[f'dg_go_{i+1}']='warp '+KEY[i]
src=json.load(open(__import__('pathlib').Path(__file__).resolve().parents[3]/'ui/templates/sets/kaizer_play.json'));s0=src['menus'][0]
menu={k:v for k,v in s0.items() if k not in('vars','elements')};menu.update(id='dungeon_home',title='Dungeons',command='dungeons',vars=V,backdrop='#0d0c1c',elements=els)
out={k:src[k] for k in('kind','version')};out.update(namespace='dungeongate',menus=[menu],images=images,cursor=src['cursor'],settings=src['settings'],packVersion=src['packVersion'])
json.dump(out,open('kaizer_dungeon.json','w'),separators=(',',':'));print(len(els),len(images))
