import numpy as np, random, math
from PIL import Image, ImageDraw
from scipy import ndimage as nd
BAY=np.array([[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]])/16-.47
TEX=nd.gaussian_filter(np.random.RandomState(7).randn(512,512),1)
def hx(s): s=s.lstrip('#'); return np.array([int(s[i:i+2],16) for i in (0,2,4)],float)
def ramp(s): return np.array([hx(x) for x in s.split()])
R=dict(
 stone=ramp('14161f 20232f 2e3342 414859 596175'), slab=ramp('1a1c26 262935 343846 464b5b 5f6577'),
 gold=ramp('4a2210 8a4a16 c98322 f0bb3c ffe98a'), bone=ramp('4a3b3f 7d6a62 b09c84 d8c8a6 f5ecd0'),
 slime=ramp('0f3526 1b5a34 2f8a3c 5cb944 a0e25a d9fa94'), jelly=ramp('1b5a34 2a7a3a 46a042'),
 chit=ramp('170f22 281a38 3d2850 573a6b 7a5590'), blood=ramp('3a0914 6b1020 a31c2a d8383a ff7a5c'),
 steel=ramp('152238 253a58 3d5d82 6289ab 9cc4d8 e2f6fa'), ice=ramp('1d4a78 2f78ab 55aad0 92d9ec dcfaff'),
 cape=ramp('14204a 1f3270 304c9a 4a6cc0'), basalt=ramp('140d12 251a20 3a2a2e 54403f 755a52'),
 lava=ramp('8a1c08 d8420c ff8416 ffc63a fff2a0'), robe=ramp('170c2c 2b1650 452278 6a38a4 9560cc'),
 iron=ramp('12131a 23252f 393d4b 5a6072 8a91a3'), wood=ramp('24120e 41231a 66392a 8c5438 b27a4c'),
 leaf=ramp('123020 1f4c28 357232 5a9a3c'), silk=ramp('5b5870 8d8aa2 bfbdd0 ebeaf4'),
 violet=ramp('3a1470 6a2cc0 a35cf0 d6a4ff f6e6ff'), throne=ramp('100c1a 1e182e 302844 473d60 655a80'))
def smooth(pts,n=6):
    o=[];L=len(pts)
    for i in range(L):
        a,b,c,d=[np.array(pts[(i+k)%L],float) for k in(-1,0,1,2)]
        for t in np.arange(0,1,1/n): o.append(tuple(.5*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3)))
    return o
E_=lambda x,y,rx,ry=None:('e',x,y,rx,rx if ry is None else ry)
Pg=lambda *p:('p',list(p)); Sm=lambda *p:('p',smooth(p)); Ln=lambda w,*p:('l',list(p),w)
def flip(s):
    if s[0]=='e': return ('e',-s[1],)+s[2:]
    return (s[0],[(-x,y) for x,y in s[1]])+s[2:]
class Cv:
    def __init__(s,w,h,ox=0,oy=0,S=1):
        s.w,s.h,s.ox,s.oy,s.S=w,h,ox,oy,S
        s.rgb=np.zeros((h,w,3));s.a=np.zeros((h,w),bool);s.em=np.zeros((h,w,3))
    def at(s,ox,oy,S=1): s.ox,s.oy,s.S=ox,oy,S; return s
    def win(s,shapes):
        """the shapes as a mask of only the part of the picture they touch: (slices, mask)"""
        k=4;T=lambda p:(p[0]*s.S+s.ox,p[1]*s.S+s.oy);xs=[];ys=[]
        for q in shapes:
            if q[0]=='e':P=[(q[1]-q[3],q[2]-q[4]),(q[1]+q[3],q[2]+q[4])];w=0
            else:P=q[1];w=q[2] if q[0]=='l' else 0
            for p in P:
                x,y=T(p);m=w*abs(s.S)+4;xs+=[x-m,x+m];ys+=[y-m,y+m]
        x0,x1=max(0,int(min(xs))),min(s.w,int(max(xs))+1);y0,y1=max(0,int(min(ys))),min(s.h,int(max(ys))+1)
        if x1<=x0 or y1<=y0:return None,None
        im=Image.new('L',((x1-x0)*k,(y1-y0)*k));d=ImageDraw.Draw(im);U=lambda p:((T(p)[0]-x0)*k,(T(p)[1]-y0)*k)
        for q in shapes:
            if q[0]=='e': d.ellipse([U((q[1]-q[3],q[2]-q[4])),U((q[1]+q[3],q[2]+q[4]))],fill=255)
            elif q[0]=='p': d.polygon([U(p) for p in q[1]],fill=255)
            else:
                w=max(q[2]*s.S*k,k*1.05);P=[U(p) for p in q[1]];d.line(P,fill=255,width=round(w))
                for x,y in P: d.ellipse([x-w/2,y-w/2,x+w/2,y+w/2],fill=255)
        return (slice(y0,y1),slice(x0,x1)),np.asarray(im.resize((x1-x0,y1-y0),Image.BOX))>120
    def full(s,z,m):
        f=np.zeros((s.h,s.w),bool)
        if z:f[z]=m
        return f
    def mask(s,shapes):return s.full(*s.win(shapes))
    def part(s,shapes,rm,out=True,k=1,bias=0,tex=0,clip=None):
        if isinstance(rm,str): rm=R[rm]
        z,m=s.win(shapes)
        if z is None:return s.full(None,None)
        if clip is not None: m=m&clip[z]
        if not m.any(): return s.full(None,None)
        dt=nd.distance_transform_edt(np.pad(m,1))[1:-1,1:-1];r=max(dt.max()*k,1.2)
        hgt=np.sqrt(np.clip(1-(1-np.minimum(dt/r,1))**2,0,1))*r
        hgt=nd.gaussian_filter(hgt,min(1.2,r/4)) if r>2 else hgt
        gy,gx=np.gradient(hgt);n=np.sqrt(gx**2+gy**2+1)
        lum=(gx*.5+gy*.68+.55)/n
        yy,xx=np.mgrid[z]
        t=.12+lum*.8+bias+BAY[yy%4,xx%4]*.11
        if tex: t=t+TEX[yy%512,xx%512]*tex
        i=np.clip((t*len(rm)).astype(int),0,len(rm)-1);rgb,a,em=s.rgb[z],s.a[z],s.em[z]
        if out:
            ring=nd.binary_dilation(m)&~m
            if clip is not None: ring&=clip[z]
            rgb[ring]=rm[0]*.42;a|=ring;em[ring]=0
        rgb[m]=rm[i][m];a|=m;em[m]=0
        return s.full(z,m)
    def flat(s,shapes,c,em=0,clip=None):
        c=hx(c) if isinstance(c,str) else c
        z,m=s.win(shapes)
        if z is None:return s.full(None,None)
        if clip is not None: m=m&clip[z]
        s.rgb[z][m]=c;s.a[z]|=m;s.em[z][m]=c*em
        return s.full(z,m)
    def sym(s,shapes,*a,**k): 
        s.part([flip(q) for q in shapes],*a,**k); return s.part(shapes,*a,**k)
    def img(s):
        o=np.zeros((s.h,s.w,4),np.uint8);o[...,:3]=np.clip(s.rgb,0,255);o[...,3]=s.a*255;return Image.fromarray(o,'RGBA')

# ---------- bosses: feet at (0,0), about 48 high ----------
def crown(c,x,y,w,h,gem='#d8383a'):
    c.part([Pg((x-w,y),(x-w-1,y-h*.8),(x-w*.5,y-h*.42),(x,y-h),(x+w*.5,y-h*.42),(x+w+1,y-h*.8),(x+w,y))],'gold')
    c.part([Pg((x-w-.5,y),(x+w+.5,y),(x+w,y+2.6),(x-w,y+2.6))],'gold',bias=.1)
    c.flat([E_(x,y-h*.32,1.5,1.7)],gem)
    for q in(-w*.62,w*.62): c.flat([E_(x+q,y+1.1,.9)],'#7ee0ff')
def slime(c):
    c.part([Sm((-37,0),(-36,-7),(-28,-11),(-27,-24),(-18,-34),(0,-38),(18,-34),(27,-24),(29,-11),(36,-8),(38,0),(18,1),(-18,1))],'slime')
    g=R['jelly']
    # swallowed things
    c.part([Ln(2,(13,-9),(21,-15)),E_(13,-10.5,1.6),E_(14.4,-8,1.6),E_(20,-16.4,1.6),E_(22,-14,1.6)],ramp('5a9a4a 86c05c b9e07a'),out=False)
    c.part([Ln(1.8,(-23,-5),(-15,-12)),Ln(1.6,(-21,-11),(-17,-7))],ramp('4a8a44 74b050 a8d86c'),out=False)
    # eyes + mouth
    for x in(-10,10):
        c.part([E_(x,-23,6,6.6)],ramp('b8a040 e8d86a fffbd0 fffef0'),k=.8);c.flat([E_(x+(1 if x<0 else -1),-21.6,2,3.6)],'#101c14')
    c.flat([Pg((-17,-31),(-4,-26.5),(-4,-29),(-16,-33.5)),Pg((17,-31),(4,-26.5),(4,-29),(16,-33.5))],'#10402a')
    c.flat([Sm((-15,-13),(0,-10.5),(15,-13),(11,-5),(0,-3),(-11,-5))],'#0a2218')
    for x in(-11,-5.5,5.5,11): c.flat([Pg((x-2,-12.4),(x+2,-12.4),(x,-7.6))],'#f5ecd0')
    c.flat([Sm((-6,-5),(0,-6.6),(6,-5),(0,-3.4))],'#c04a50')
    c.flat([Sm((-23,-25),(-17,-32),(-13,-33),(-19,-26),(-21,-20))],'#e6ffb4');c.flat([E_(-24,-15,1.2,2)],'#e6ffb4')
    c.part([Sm((-30,0),(-31,3),(-28,3.5),(-27,0))],'slime',out=False)
    crown(c,2,-37,10,10)
def spider(c):
    for pts in [[(9,-17),(22,-39),(33,-22),(37,0)],[(9,-15),(26,-31),(41,-14),(46,0)],[(8,-20),(17,-45),(24,-41),(29,-46)]]:
        for q in(-1,1):
            p=[(x*q,y) for x,y in pts]
            c.part([Ln(3.6,*p[:2]),Ln(2.8,*p[1:3]),Ln(1.7,*p[2:])],'chit')
            c.flat([E_(p[1][0],p[1][1],1.4)],'#a878c0')
    c.part([Sm((-19,-29),(-13,-43),(0,-48),(13,-43),(19,-29),(12,-17),(-12,-17))],'chit',tex=.12)
    c.part([Pg((-6,-43),(6,-43),(1.4,-35),(6,-27),(-6,-27),(-1.4,-35))],'blood',out=False,bias=.12)
    for q in(-1,1): c.flat([Ln(1,(q*11,-40),(q*8,-33)),Ln(1,(q*15,-33),(q*11,-28))],'#8a64a4')
    c.part([Sm((-14,-15),(-9,-25),(0,-27),(9,-25),(14,-15),(8,-7),(-8,-7))],'chit',bias=.1)
    c.sym([Sm((2,-8),(8,-9),(8,-3),(4,4),(3,0))],'bone')
    for x,y,r in[(4,-15,2.7),(9.5,-17,1.9),(3,-21,1.5),(7.4,-21.4,1.2)]:
        for q in(-1,1): c.flat([E_(q*x,y,r)],'#ff3a44',1);c.flat([E_(q*x-.6*r/2,y-.4*r,r*.34)],'#ffd8c8',1)
def knight(c):
    c.part([Sm((-15,-38),(15,-38),(24,-12),(27,1),(12,-1),(0,2),(-12,-1),(-26,1),(-23,-12))],'cape')
    c.sym([Pg((3,-15),(11,-15),(12,-2),(15,0),(3,0))],'steel')
    c.part([Pg((-12,-36),(12,-36),(10,-21),(12,-13),(-12,-13),(-10,-21))],'steel')
    c.part([Pg((-3,-14),(3,-14),(4,-4),(0,-1),(-4,-4))],'cape',bias=.2)
    c.flat([Ln(1,(-8,-30),(0,-26),(8,-30))],'#1b2c48');c.flat([Pg((0,-33),(2.4,-29.6),(0,-26),(-2.4,-29.6))],'#8ff4ff',1)
    c.sym([Sm((9,-40),(17,-42),(24,-36),(23,-28),(13,-29))],'steel')
    c.sym([Pg((14,-40),(18,-50),(19,-40)),Pg((19,-39),(26,-46),(24,-36))],'ice')
    c.sym([Ln(6,(19,-28),(17,-20),(6,-17))],'steel')
    # helm
    c.sym([Sm((6,-47),(13,-50),(16,-60),(18,-51),(14,-45),(7,-43))],'ice')
    c.part([Sm((-8,-50),(0,-54),(8,-50),(8,-41),(3,-36),(-3,-36),(-8,-41))],'steel',bias=.06)
    c.flat([Pg((-6,-47),(6,-47),(5,-43.4),(1.2,-44),(1,-38),(-1,-38),(-1.2,-44),(-5,-43.4))],'#081020')
    c.flat([E_(-3.4,-45.3,1.6,1.1),E_(3.4,-45.3,1.6,1.1)],'#8ff4ff',1)
    # greatsword, planted
    c.part([Pg((-3.4,-18),(3.4,-18),(3,-3),(0,2),(-3,-3))],'ice');c.flat([Ln(1,(0,-17),(0,-3))],'#f2ffff')
    c.part([Pg((-10,-21),(10,-21),(11,-18),(-11,-18))],'gold');c.part([Ln(2.6,(0,-22),(0,-28))],'wood');c.part([E_(0,-30,2.4)],'gold')
    c.sym([E_(2.4,-23.5,3,2.6)],'steel')
def golem(c):
    c.sym([Pg((4,-14),(17,-15),(19,0),(5,0))],'basalt',tex=.1)
    c.part([Sm((-20,-40),(-8,-47),(8,-47),(20,-40),(17,-22),(9,-12),(-9,-12),(-17,-22))],'basalt',tex=.12)
    c.sym([Sm((16,-44),(27,-46),(35,-37),(31,-28),(19,-30))],'basalt',tex=.12)
    c.sym([Pg((23,-30),(33,-31),(36,-19),(26,-17))],'basalt',tex=.1)
    c.sym([Sm((23,-19),(36,-21),(43,-11),(40,0),(26,0),(21,-9))],'basalt',tex=.12)
    c.sym([Pg((20,-45),(24,-55),(26,-46)),Pg((27,-45),(33,-51),(32,-41))],'basalt')
    c.part([Sm((-9,-49),(0,-54),(9,-49),(10,-40),(5,-35),(-5,-35),(-10,-40))],'basalt',bias=.12)
    def crack(w,*p):
        c.flat([Ln(w+1.2,*p)],'#c23408',.8);c.flat([Ln(w*.6,*p)],'#ffb52c',1)
    crack(1.4,(0,-33),(-3,-28),(2,-24),(-1,-17));crack(1,(-3,-28),(-10,-31),(-14,-37));crack(1,(2,-24),(9,-27),(13,-34))
    for q in(-1,1):
        crack(1,(q*24,-42),(q*27,-37),(q*25,-33));crack(1.1,(q*28,-17),(q*33,-11),(q*30,-4));crack(.8,(q*33,-11),(q*39,-9));crack(.9,(q*11,-12),(q*10,-7),(q*13,-3))
        c.flat([Pg((q*2,-43),(q*7.4,-46),(q*6.6,-41.6))],'#ffe066',1)
    c.flat([Pg((-6,-39.6),(-3,-38.2),(-1,-39.6),(1,-38.2),(3,-39.6),(6,-39.2),(3,-36),(-3,-36))],'#ff8416',1)
def king(c):
    c.sym([Pg((15,0),(15,-44),(19,-60),(23,-44),(23,0))],'throne');c.sym([Pg((9,-44),(12,-56),(15,-44))],'throne')
    c.part([Pg((-15,0),(-15,-46),(-7,-52),(0,-68),(7,-52),(15,-46),(15,0))],'throne')
    c.part([Pg((-11,-4),(-11,-43),(0,-54),(11,-43),(11,-4))],'blood',out=False,bias=-.18)
    c.flat([Pg((0,-65),(2.6,-60),(0,-55),(-2.6,-60))],'#c890ff',1)
    c.part([Sm((-14,-33),(0,-37),(14,-33),(16,-18),(19,1),(0,2),(-19,1),(-16,-18))],'robe')
    c.part([Pg((-5,-34),(5,-34),(4,-18),(-4,-18))],ramp('0c0618 140a26'),out=False)
    c.flat([Ln(1.3,(0,-33),(0,-19))],'#b09c84')
    for y in(-31,-28,-25,-22): c.flat([Ln(1.2,(-4.4,y+1),(-1.5,y),(1.5,y),(4.4,y+1))],'#d8c8a6')
    c.sym([Sm((3,-17),(12,-17),(13,-8),(7,-7))],'robe',bias=.12)
    c.part([Pg((-15,-17),(-25,-16),(-25,-12.6),(-15,-13)),Pg((15,-17),(25,-16),(25,-12.6),(15,-13))],'throne',bias=.12)
    c.sym([Sm((8,-36),(16,-38),(21,-31),(17,-25),(10,-28))],'gold')
    c.sym([Ln(4.6,(17,-28),(20,-19))],'robe',bias=.1);c.sym([E_(21,-17.5,2.8,2)],'bone')
    c.part([Ln(2,(24,2),(24,-46))],'iron');c.part([Pg((24,-58),(28,-51),(24,-44),(20,-51))],'violet');c.em[c.mask([Pg((24,-57),(27,-51),(24,-45),(21,-51))])]=hx('a35cf0')
    c.part([Sm((-8,-46),(-6,-52),(0,-54),(6,-52),(8,-46),(6,-41),(4,-36),(-4,-36),(-6,-41))],'bone',bias=.06)
    for q in(-1,1):
        c.flat([E_(q*3.4,-45,2.5,2.5)],'#1a0c2e');c.flat([E_(q*3.4,-45,1.3,1.5)],'#d6a4ff',1)
        c.flat([Ln(1,(q*2,-38.8),(q*2,-36.4))],'#4a3b3f')
    c.flat([Pg((0,-43),(1.4,-40.6),(-1.4,-40.6))],'#1a0c2e')
    crown(c,0,-51.5,8.4,10.5,'#a35cf0')
BOSS=[slime,spider,knight,golem,king]
