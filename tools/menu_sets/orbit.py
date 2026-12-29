"""Star Dock: /orbit, planets as places to go"""
from lib import *
S=Set('stardock','orbi',6);K=Kit(S,'0c4a5a 14808c 2cc8c8 7cf4e4 d8fff8','1c2440 2e3a64 485a94 7088c4 b0c4f0',ink='#060a18',dark='p',shape='c',r=4)
CR,SO,CY='#e8f4ff','#8ca4d0','#7cf4e4'
P=[('survival','TERRA','Survival','The old home. Build and stay.',26,(74,150)),('skyblock','AERIS','Skyblock','No ground, much sky.',18,(150,70)),('nether','IGNIS','Nether hub','Take fire resistance.',22,(232,164)),('creative','PRISMA','Creative','Everything is possible.',20,(304,76)),('games','LUDO','Minigames','Short rounds, loud crowd.',24,(376,170)),('event','NOVA','Event','Open when the ring glows.',17,(438,76))]
RM=[ramp('0c2a5a 1c5aa0 3a94dc 8cd4f8'),ramp('4a6a9a 7a9ccc b4d0f0 f4fcff'),ramp('3a0a08 8a2410 dc5418 ffb040'),ramp('3a1c6a 7a34b0 c860e0 ffb0f0'),ramp('5a3a08 a87418 ecb834 fff08c'),ramp('1c2a2a 3a5a58 6aa098 b8ecd8')]
def planet(c,x,y,r,k,ring=None):
    c.at(x,y)
    if ring is None:ring=k in(3,5)
    if ring:z=c.mask([('e',0,0,r*1.8,r*.42)])&~c.mask([('e',0,0,r*1.45,r*.28)]);c.rgb[z]=RM[k][2];c.a|=z
    m=c.part([E_(0,0,r)],RM[k],k=1,tex=.05)
    if k==0:c.part([Sm((-r*.7,-r*.3),(-r*.2,-r*.7),(r*.1,-r*.3),(-r*.1,r*.1),(-r*.5,r*.2)),Sm((r*.1,r*.3),(r*.6,0),(r*.8,r*.4),(r*.3,r*.8))],ramp('1c5a34 3a9a4c 78cc5a c0f08c'),out=False,clip=m,k=.6);c.flat([Ln(r*.1,(-r*.8,r*.45),(-r*.1,r*.55)),Ln(r*.1,(r*.1,-r*.6),(r*.7,-r*.45))],'#f0faff',clip=m)
    if k==1:
        for a,b,w in((-.5,-.9,.9),(-.1,-.7,.95),(.3,-.9,.7),(.6,-.5,.5)):c.flat([Ln(r*.09,(b*r,a*r),(w*r,a*r+r*.08))],'#8cb0dc',clip=m)
    if k==2:
        for q in range(5):a=q*1.3;c.flat([Ln(max(1,r*.07),(0,0),(r*.4*math.cos(a),r*.4*math.sin(a)),(r*.6*math.cos(a+.5),r*.6*math.sin(a+.5)),(r*math.cos(a+.2),r*math.sin(a+.2)))],'#ffe08a',1,clip=m)
    if k==3:c.flat([Ln(r*.16,(-r,-r*.2),(r,-r*.05)),Ln(r*.12,(-r,r*.35),(r,r*.45))],'#ffd0f8',clip=m)
    if k==4:[c.flat([E_(a*r,b*r,q*r)],'#8a5a10',clip=m) for a,b,q in((-.3,-.35,.2),(.35,.1,.26),(-.2,.45,.15),(.2,-.6,.12))]
    if k==5:c.flat([E_(-r*.2,-r*.1,r*.3)],'#1c3a3a',clip=m);c.flat([E_(-r*.2,-r*.1,r*.18)],'#7cf4e4',clip=m)
    c.part([Sm((-r*.99,r*.1),(-r*.1,r*.75),(r*.9,-r*.45),(r*.8,r*.62),(0,r*1.02),(-r*.8,r*.62))],np.array([[4,6,18]]*3,float),out=False,clip=m&(dither(c.h,c.w)>.02))
    if ring:z=(c.mask([('e',0,0,r*1.8,r*.42)])&~c.mask([('e',0,0,r*1.45,r*.28)]));yy=np.mgrid[:c.h,:c.w][0];z&=yy>y;c.rgb[z]=RM[k][3]
def space(seed=1):
    c=solid(W,H,'#070a1c');n=noise(H,W,seed,18,30);d=dither(H,W);c.rgb[n+d*.7>.5]=hx('0e1236');c.rgb[n+d*.8>1.1]=hx('1c1650');c.rgb[n+d*.8>1.7]=hx('34206a');r=np.random.RandomState(seed)
    for _ in range(260):x,y=r.randint(0,W),r.randint(0,H);c.rgb[y,x]=hx(['ffffff','a8c8ff','ffd8a8'][r.randint(3)])*r.uniform(.4,1)
    for _ in range(12):x,y=r.randint(6,W-6),r.randint(6,H-6);c.at(x,y);c.flat([Pg((0,-3),(.8,0),(0,3),(-.8,0)),Pg((-3,0),(0,-.8),(3,0),(0,.8))],'#ffffff')
    return c
S.page('orbit_home','Star Dock','orbit',{'orb':'1','orb_go_1':'warp survival','orb_go_2':'warp skyblock','orb_go_3':'warp nether','orb_go_4':'warp creative','orb_go_5':'warp games','orb_go_6':'warp event'},'#070a1c')
c=space();c.at(0,0)
pts=[p[5] for p in P];q=smooth([pts[0]]+pts+[pts[-1]],14)
for i,(x,y) in enumerate(q[:len(pts)*14+4]):
    if i%3==0:c.flat([E_(x,y,1)],'#4a6ac0')
S.I('Space',c,0,0);S.T('STAR DOCK',14,11,190,16,CR,2.1,big=True);K.close()
for i,(id_,n,t,d,r,(x,y)) in enumerate(P):
    s=int(r*1.95)+4;v=[('{orb}','==',i+1)];o=[('{orb}','!=',i+1)];a=Cv(2*s,2*s);planet(a,s,s,r,i);h_=Cv(2*s,2*s);planet(h_,s,s,r+2,i);x0=max(0,min(W-2*s,x-s))
    S.B('Look at '+n.title(),a,h_,x0,y-s,['sound:minecraft:block.beacon.ambient;0.5;1.8',f'set:orb={i+1}'],vis=o,grow=True)
    b=Cv(2*s,2*s);planet(b,s,s,r+1,i);b.at(s,s)
    for q in range(4):
        a0=q*math.pi/2+.5;P2=[((r+7)*math.cos(a0+t_*.14),(r+7)*math.sin(a0+t_*.14)) for t_ in range(6)];b.flat([Ln(2,*P2)],CY)
    S.I(n.title()+' chosen',b,x0,y-s,v);S.T(n,x-40,min(y+r+8,206),80,9,CR,.95,'center',True)
c=Cv(464,54);c.at(0,0);c.part([Pg((8,0),(456,0),(464,8),(464,54),(0,54),(0,8))],ramp('141a30 222c4c 36446e 5870a0'),k=.1);c.flat([Pg((10,5),(300,5),(300,49),(6,49),(6,9))],'#04101c');yy=np.mgrid[:54,:464][0];z=c.mask([Pg((10,5),(300,5),(300,49),(6,49),(6,9))]);c.rgb[z&(yy%2==0)]=hx('081c2c');S.I('Console',c,8,214)
for i,(id_,n,t,d,r,_) in enumerate(P):
    v=[('{orb}','==',i+1)];S.T(n+' - '+t,22,224,280,11,CY,1.3,'left',True,v);S.T(d,22,242,280,9,SO,.95,vis=v);K.B('Fly to '+n.title(),318,220,146,40,['sound:minecraft:entity.firework_rocket.launch;0.8;0.8','close','player:{orb_go_%d}'%(i+1)],'LAUNCH',1.8,'p',v,grow=True)
S.save('kaizer_orbit')
