"""World Map: /worldmap, the live map of KaizerCore in a midnight observatory"""
from lib import *
S=Set('realmmap','wmap',14)
CREAM,SOFT,GOLD,INK='#f8eccb','#a9aedb','#f0bb3c','#2a1408'
NV=ramp('0b0d24 12163a 1a2050 252d6a');GO=ramp('4a2210 8a4a16 c98322 f0bb3c ffe98a')
def enamel(w,h,hv=0,on=0,rm=None):
    """dark blue enamel in a gold rim"""
    c=Cv(w,h);c.at(0,0);c.flat([Pg((2,0),(w-2,0),(w,2),(w,h-2),(w-2,h),(2,h),(0,h-2),(0,2))],'#07081a');z=c.flat([Pg((2,1),(w-2,1),(w-1,2),(w-1,h-2),(w-2,h-1),(2,h-1),(1,h-2),(1,2))],GO[3 if hv or on else 2]);low=z&(np.mgrid[:h,:w][0]>h-3);c.rgb[low]=GO[1]
    q=np.zeros((h,w),bool);q[3:h-3,3:w-3]=True;r=NV if rm is None else rm;yy=np.mgrid[:h,:w][0];i=np.clip((3-yy/h*3+dither(h,w)*.8+(.8 if hv else 0)),0,3).astype(int);c.rgb[q]=r[i][q];c.rgb[2,2:w-2]=hx('07081a');c.rgb[2:h-2,2]=hx('07081a');c.rgb[h-3,2:w-2]=hx('07081a');c.rgb[2:h-2,w-3]=hx('07081a');c.rgb[3,3:w-3]=r[3]*1.25;return c
def gold(w,h,hv=0,**k):
    c=Cv(w,h);c.at(0,0);P=lambda g,f=0:Pg((2+g,g),(w-2-g,g),(w-g,2+g),(w-g,h-2-g-f),(w-2-g,h-g-f),(2+g,h-g-f),(g,h-2-g-f),(g,2+g));c.flat([P(0)],INK);c.flat([P(1)],GO[1]);m=c.flat([P(1,3)],GO[3] if not hv else '#ffd35c');yy=np.mgrid[:h,:w][0];l=m&(yy+dither(h,w)*5>h*.55);c.rgb[l]=GO[2]*1.12 if not hv else hx('f0bb3c');c.rgb[1,3:w-3]=GO[4];c.rgb[2:h-5,1]=GO[4]*.95;return c
def BT(n,x,y,w,h,acts,label,sc=1,f=gold,vis=(),tip='',col=None):
    d=f is gold;return S.B(n,f(w,h),f(w,h,1),x,y,acts,label,col or (INK if d else CREAM),sc,vis,tip,shadow=not d)
def closer(m):c=enamel(22,22,m,rm=ramp('3a0914 6b1020 8a1a28 a31c2a'));cross(c,11,11,CREAM,3.6);return c
def night(seed,moon=(430,40)):
    """the wall of the tower, a round window onto the stars"""
    c=Cv(W,H);bricks(c,ramp('0f1028 14163a 1a1d48 232759'),seed,24,12);x,y=moon;c.at(x,y)
    c.part([E_(0,0,66)],'throne',k=.2,bias=.06);c.part([E_(0,0,60)],GO,k=.2,bias=-.1);z=c.flat([E_(0,0,55)],'#0a0c28');yy,xx=np.mgrid[:H,:W];i=np.clip((yy-y+55)/110*4+dither(H,W),0,3).astype(int);sk=ramp('0a0c28 141a4a 28307a 4a4ca4');c.rgb[z]=sk[i][z];r=np.random.RandomState(seed)
    for _ in range(70):
        a,b=r.randint(max(0,x-55),min(W-1,x+55)),r.randint(max(0,y-55),min(H-1,y+55))
        if z[b,a]:c.rgb[b,a]=hx('d8dcff')*r.uniform(.5,1)
    c.flat([Ln(1.6,(-55,0),(55,0)),Ln(1.6,(0,-55),(0,55))],'#8a4a16',clip=z)
    return c
def telescope(c,x,y,s=1):
    c.at(x,y,s);c.part([Ln(3,(0,-6),(-16,28)),Ln(3,(0,-6),(16,28)),Ln(3,(0,-6),(1,30))],'wood');c.part([Pg((-30,8),(-24,14),(24,-20),(16,-31))],'gold');c.part([Pg((14,-33),(26,-18),(34,-24),(22,-39))],'gold',bias=.1);c.part([Pg((-36,10),(-30,17),(-25,13),(-31,6))],'wood');c.part([E_(0,-5,5)],'iron')
def orb(k,m):
    """a crystal ball with a world in it"""
    c=Cv(62,58);c.at(31,29);z=c.part([E_(0,-4,22)],[ramp('0a2a4a 1a5a8a 3a94cc 7cc8f0'),ramp('2a0408 5a0c10 8a1a14 b8301c'),ramp('0c0618 1c1038 30205c 4a3488')][k],k=.9)
    if k==0:c.flat([Sm((-26,8),(-12,-1),(0,5),(12,-3),(26,6),(26,24),(-26,24))],'#46a03e',clip=z);c.flat([Sm((-26,12),(-8,6),(8,11),(26,8),(26,24),(-26,24))],'#2a7a34',clip=z);c.flat([E_(-6,-13,6,2.4),E_(9,-10,5,2)],'#f2faff',clip=z);t=c.a.copy();tree(c,37,30,.55)
    if k==1:c.flat([Pg((-26,8),(-12,8),(-9,2),(-3,2),(-1,9),(26,7),(26,24),(-26,24))],'#4a1416',clip=z);c.flat([Pg((-26,13),(26,13),(26,24),(-26,24))],'#ff8416',clip=z);c.flat([Ln(1.4,(-20,15),(-8,14),(4,16),(18,14))],'#ffe28a',clip=z);c.flat([Ln(3,(11,-24),(11,13))],'#ffb03a',clip=z);c.at(24,34,.6);c.flat([Pg((-7,0),(-7,-20),(7,-20),(7,0))],'#1a0c24');c.flat([Pg((-4,-3),(-4,-17),(4,-17),(4,-3))],'#a35cf0')
    if k==2:c.at(31,29);c.part([Sm((-17,4),(0,1),(17,4),(8,12),(-2,17),(-10,11))],ramp('8a8a5a b8b87a dcdc9c f4f4c4'),clip=z);[c.part([Pg((q-2,4),(q-2,-h_),(q+2,-h_),(q+2,4))],'throne',clip=z) for q,h_ in((-9,10),(0,15),(9,7))];c.flat([E_(0,-17,1.8)],'#ff8af0',clip=z)
    c.at(31,29);c.flat([Sm((-15,-13),(-8,-21),(-3,-22),(-11,-14))],'#ffffff',clip=z);c.flat([E_(-16,-7,1.2,2)],'#ffffff',clip=z)
    c.part([Pg((-12,17),(12,17),(16,25),(-16,25))],'gold');c.part([Pg((-15,14),(15,14),(12,18),(-12,18))],'gold',bias=.1)
    if m=='off':g=c.rgb.mean(2,keepdims=True);c.rgb=(c.rgb*.45+g*.25)*.75+np.array([4,5,16])
    if m=='on':
        ring=nd.binary_dilation(c.a,iterations=2)&~c.a;c.rgb[ring]=hx(['#8ff08a','#ff8a5a','#d6a4ff'][k]);c.a|=ring
    return c
def sign(w,hv=0):
    """a small board for one home"""
    c=Cv(w,19);c.at(0,0);c.part([Pg((1,1),(w-7,1),(w-1,9.5),(w-7,18),(1,18))],'wood',k=.4,bias=.12 if hv else 0);c.flat([E_(8,9.5,2.6)],'#ffb52c');c.flat([E_(8,9.5,1.2)],'#fff2a0');return c
V={}
# 1 the map
S.page('worldmap','World Map','worldmap',V,'#0b0d24');c=night(2,(478,30))
c.at(0,0);c.part([Pg((4,8),(262,8),(262,264),(4,264))],GO,k=.03,bias=-.05);c.flat([Pg((9,13),(257,13),(257,259),(9,259))],'#07081a')
for x,y in((4,8),(262,8),(4,264),(262,264)):c.at(x+(7 if x<100 else -7),y+(7 if y<100 else -7));c.part([Pg((0,-9),(9,0),(0,9),(-9,0))],'gold',bias=.08);c.part([Pg((0,-4.6),(4.6,0),(0,4.6),(-4.6,0))],'blood',bias=.15)
for x,y,a in((133,10,0),(133,262,2),(6,136,3),(260,136,1)):c.at(x,y);q=[(0,-7),(3,0),(0,3),(-3,0)];r=[(px,py) if a==0 else (-py,px) if a==1 else (px,-py) if a==2 else (py,px) for px,py in q];c.part([Pg(*r)],'gold',bias=.12)
S.I('Tower',c,0,0);S.MAP(12,15,243,'#8a4a16','#0b0d24',step=8)
S.T('WORLD MAP',273,12,150,16,CREAM,2.1,big=True);S.B('Close',closer(0),closer(1),453,6,['close'])
S.I('Place',enamel(112,27),273,33);S.T('X %player_x%  Z %player_z%',277,43,104,9,GOLD,.95,'center',True)
WD=[('world','OVERWORLD'),('world_nether','NETHER'),('world_the_end','THE END')]
for k,(w_,n) in enumerate(WD):
    x=272+k*67;S.B('Show '+n.title(),orb(k,'off'),orb(k,'hv'),x,64,[CK,f'open:worldmap?world={w_}'],vis=[('{world}','!=',w_)]);S.I(n.title()+' shown',orb(k,'on'),x,64,[('{world}','==',w_)]);S.T(n,x-2,124,66,8,CREAM,.8,'center',True)
def zoom(p,m):
    c=gold(34,34,m);c.at(16,15);c.part([Ln(4,(4,4),(10,10))],'wood');c.part([E_(-1,-1,8)],'iron',k=.4);c.flat([E_(-1,-1,5.4)],'#bfe4ff');c.flat([Ln(1.6,(-4,-1),(2,-1))]+([Ln(1.6,(-1,-4),(-1,2))] if p else []),INK);return c
S.B('Closer',zoom(1,0),zoom(1,1),273,140,['map:in'],tip='&fCloser');S.B('Further away',zoom(0,0),zoom(0,1),310,140,['map:out'],tip='&fFurther away')
def tome(m):c=enamel(71,30,m);c.at(14,15);c.part([Sm((0,9),(-6,-1),(-5,-7),(0,-9),(5,-7),(6,-1))],'blood',bias=.1);c.flat([E_(0,-3.4,2)],CREAM);return c
S.B('Back to me',tome(0),tome(1),273,178,['map:home'],tip='&fThe map follows you again');S.T('TO ME',299,189,42,9,CREAM,1,big=True)
S.T('YOUR HOMES',354,141,90,9,CREAM,1,big=True);S.T('{home_count}',446,141,26,9,GOLD,1,'right',True)
for k in range(4):
    y=153+k*20;has=[('{home_count}','>=',k+1)];S.B(f'Go to home {k+1}',sign(120),sign(120,1),353,y,[OK,'close','player:home {home_%d}'%(k+1)],vis=has,tip='&fTravel here');S.T('{home_%d}'%(k+1),368,y+5,92,9,CREAM,.95,vis=has)
no=[('{home_count}','<=',0)];S.I('No homes',enamel(120,40),353,155,no);S.T('No homes yet.',355,164,116,9,CREAM,.95,'center',vis=no);S.T('Set one with ALL HOMES.',355,177,116,9,SOFT,.75,'center',vis=no)
BT('Spawn',273,234,75,28,[OK,'close','player:spawn'],'SPAWN',1.1,enamel);BT('All homes',353,234,120,28,[CK,'open:worldmap_homes'],'ALL HOMES',1.2)
# 2 homes: pictures on the wall of the tower
S.page('worldmap_homes','Homes','homesmap',{'wm_new':'','wm_del':'0'},'#0b0d24');c=night(6,(240,20));S.I('Tower',c,0,0)
def bk(m):c=gold(22,22,m);arrowl(c,10.5,9.5,INK);return c
S.B('Back',bk(0),bk(1),6,6,[CK,'open:worldmap']);S.T('YOUR HOMES',35,10,170,16,CREAM,2,big=True);S.B('Close',closer(0),closer(1),453,6,['close'])
SKY=['7ac4f4 a8dcfa d4f0ff','f49a6a fcc08a ffe4b4','6a5ab4 a084d0 e4b4d4','1a2450 2c3c7a 4a60a4']
def view(k):
    """a framed picture of a house, eight kinds of country"""
    c=Cv(110,84);c.at(0,0);c.part([Pg((0,1),(109,1),(109,83),(0,83))],GO,k=.06,bias=-.05);z=c.flat([Pg((5,6),(104,6),(104,48),(5,48))],'#000000');sk=ramp(SKY[[0,1,0,2,0,1,3,2][k]]);yy=np.mgrid[:84,:110][0];i=np.clip((yy-6)/30*3+dither(84,110),0,2).astype(int);c.rgb[z]=sk[i][z]
    G=[ramp('2a6a34 46a03e 78c84a'),ramp('b8843c dcb45c f4d88a'),ramp('8ab4d4 c4e0f0 f8ffff'),ramp('2a6a34 46a03e 78c84a'),ramp('1c64a8 3a94dc 8cd4f4'),ramp('7a3a24 a85a34 d08050'),ramp('24324a 34466a 4a5e8a'),ramp('2a5a4a 3a7a5a 5aa06a')][k]
    if k in(2,3,6):c.at(0,0);c.part([Pg((4,44),(26,16),(44,36),(62,12),(96,46))],'steel',clip=z)
    if k==5:c.at(78,42);c.part([Pg((-16,2),(-12,-22),(12,-22),(18,2))],ramp('7a3a24 a85a34 d08050 f0a870'),clip=z)
    c.at(0,0);c.part([Sm((-6,40),(20,34),(54,38),(90,33),(118,40),(118,56),(-6,56))],G,k=.5,clip=z,bias=.05)
    if k==4:c.part([Sm((26,42),(54,34),(84,42),(84,56),(26,56))],ramp('b8843c dcb45c f4d88a'),clip=z)
    house(c,54,43,.95,roof=['blood','cape','cape','violet','blood','gold','violet','leaf'][k])
    if k in(0,3,6,7):tree(c,84,43,.75);tree(c,24,43,.62)
    if k in(1,5):
        for q in(22,86):c.at(q,44);c.part([Ln(4,(0,0),(0,-14)),Ln(3,(0,-6),(6,-7),(6,-12))],'leaf',clip=z)
    if k==4:c.at(26,44);c.part([Ln(2,(0,0),(2,-16))],'wood');c.part([Sm((2,-16),(-8,-18),(-11,-11)),Sm((2,-16),(12,-18),(13,-10))],'leaf')
    c.at(0,0);c.flat([Pg((5,51),(104,51),(104,79),(5,79))],'#07081a');q=c.mask([Pg((6,52),(103,52),(103,78),(6,78))]);c.rgb[q]=NV[1];return c
def empty():
    c=view(0);g=c.rgb.mean(2,keepdims=True);c.rgb=np.clip(g*.22+np.array([8,9,30]),0,255);c.at(55,27);c.part([Ln(4,(0,-9),(0,9)),Ln(4,(-9,0),(9,0))],GO,bias=-.12);return c
EM=empty()
def bin(m):c=enamel(20,18,m);c.at(10,9);c.flat([Ln(1.4,(-4,-3),(4,-3)),Ln(1.4,(-1,-5),(1,-5)),Pg((-3,-1),(3,-1),(2.4,5),(-2.4,5))],'#ff8a7a');return c
for k in range(8):
    i=k+1;x=8+k%4*117;y=36+k//4*90;has=[('{home_count}','>=',i)];no=[('{home_count}','<',i)];d=('{wm_del}','==',i);nd_=('{wm_del}','!=',i)
    S.I('Home picture',view(k),x,y,has);S.I('Free place',EM,x,y,no);S.T('Free place',x+8,y+61,94,9,SOFT,.9,'center',vis=no)
    S.T('{home_%d}'%i,x+8,y+54,94,9,CREAM,1,'center',True,has)
    BT(f'Go {i}',x+8,y+62,72,18,[OK,'close','player:home {home_%d}'%i],'GO',.95,vis=has+[nd_],tip='&f{home_%d}\n&7{home_%d_world}  X {home_%d_x}  Z {home_%d_z}'%(i,i,i,i));S.B(f'Remove {i}',bin(0),bin(1),x+82,y+62,[CK,f'set:wm_del={i}'],vis=has+[nd_],tip='&cDelete this home')
    BT(f'Keep {i}',x+8,y+62,45,18,[CK,'set:wm_del=0'],'KEEP',.85,enamel,has+[d]);R_=lambda w,h,m=0:enamel(w,h,m,rm=ramp('3a0914 6b1020 8a1a28 a31c2a'));S.B(f'Delete {i}',R_(47,18),R_(47,18,1),x+55,y+62,[CK,'set:wm_del=0','player:delhome {home_%d}'%i],'DELETE',CREAM,.85,has+[d])
S.I('New home',enamel(464,48),8,216);S.T('A NEW HOME WHERE YOU STAND',18,223,220,9,CREAM,1,big=True);S.IN('Name of the home','wm_new',18,236,316,20,'Name of the home',CREAM,'#07081a','#c98322')
BT('Set home',342,224,122,32,['require:{wm_new}x != x|&eWrite a name first.',OK,'player:sethome {wm_new}'],'SET HOME',1.35)
S.save('kaizer_worldmap')
