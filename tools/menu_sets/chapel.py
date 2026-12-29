"""Rose Chapel: /love, say it, answer it, live it"""
from lib import *
S=Set('rosechapel','rose',3);K=Kit(S,'7a1c3c b03058 ec5c84 ff9cb4 ffdce4','6a5a3c 9c8454 d0b478 f0dcaa fffaea',ink='#4a1c2c',dark='s')
CR,IN_,DI='#fffaf4','#6a2438','#a86878';WH=ramp('b8a8a0 d8c8c0 f4e8e0 ffffff')
c=solid(W,H);vgrad(c,ramp('f0b0b8 f8c8c8 fce0d8 fff2e8'),0,H,1.2)
for k in range(5):
    x=48+k*96;c.at(x,190);c.part([Sm((-34,40),(-34,-110),(-20,-150),(0,-168),(20,-150),(34,-110),(34,40))],WH,k=.12);z=c.flat([Sm((-26,34),(-26,-108),(-14,-142),(0,-156),(14,-142),(26,-108),(26,34))],'#fce0d8');n=np.random.RandomState(k);cl=['ec5c84','ff9cb4','8cc8e8','f0dc8c','a8dca0','c8a0e0']
    for q in range(46):a,b=n.randint(-26,26),n.randint(-154,34);c.flat([Pg((a-8,b),(a,b-10),(a+8,b),(a,b+10))],'#'+cl[(q+k)%6],clip=z)
    c.flat([Ln(1.4,(0,36),(0,-156)),Ln(1.4,(-26,-60),(26,-60)),Ln(1.4,(-26,-110),(26,-110)),Ln(1.4,(-26,-10),(26,-10))],'#d8c8c0',clip=z)
c.rgb=c.rgb*.62+hx('fff0ec')*.38;c.at(0,0);c.part([Pg((-5,216),(W+5,216),(W+5,H+5),(-5,H+5))],WH,k=.2);c.part([Pg((190,216),(290,216),(340,H+5),(140,H+5))],K.R['p'],k=.1)
def rose(c,x,y,s,rm=None):c.at(x,y,s);c.part([Sm((-9,3),(-12,8),(-3,8)),Sm((9,3),(13,7),(4,9))],'leaf');rm=K.R['p'] if rm is None else rm;c.part([E_(0,0,8)],rm,k=.7);c.flat([Ln(1.3,(-4,-2),(0,-5),(4,-1),(1,3),(-3,1),(-1,-2))],rm[0]);c.flat([Ln(1.3,(-7,1),(-3,6),(4,6),(7,0))],rm[1])
r=random.Random(2)
for q in range(21):a=math.pi+q*math.pi/20;rose(c,240+172*math.cos(a),214+186*math.sin(a),r.uniform(.8,1.25),K.R['p'] if q%3 else WH)
for x in(68,412):
    for y in range(120,214,17):rose(c,x+r.randint(-3,3),y,1,K.R['p'] if (y//17)%3 else WH)
S.page('love_home','Rose Chapel','love',{'lo':'','lo_ask':'marry','lo_yes':'marry accept','lo_no':'marry deny','lo_tp':'marry tp','lo_gift':'marry gift','lo_kiss':'marry kiss','lo_end':'marry divorce','lo_sure':'0'},'#fce0d8');S.I('Chapel',c,0,0)
p=Cv(260,190);p.at(0,0);p.part([rr(0,0,260,190,10)],WH,k=.05,bias=.05);p.flat([Ln(1.2,(8,8),(252,8),(252,182),(8,182),(8,8))],'#d0b478');S.I('Card',p,110,46);S.T('ROSE CHAPEL',120,62,240,16,'#b03058',2.1,'center',True,shadow=False);K.close(452,6)
S.HEAD(150,88,34);S.HEAD(296,88,34,'{lo}',[('{lo}x','!=','x')]);q=Cv(36,36);q.at(18,18);q.part([rr(-17,-17,34,34,4)],ramp('d8a8b0 ecc8cc fce4e4'),k=.2);q.flat([Sm((-5,-4),(0,-9),(5,-4),(0,1),(0,4)) if 0 else E_(0,-4,5),Sm((-9,12),(-6,3),(6,3),(9,12))],'#c88c98');S.I('Who',q,295,87,[('{lo}x','==','x')])
h=Cv(44,40);h.at(22,18);h.part([Pg((0,16),(-16,-1),(-13,-12),(-6.5,-14),(0,-9),(6.5,-14),(13,-12),(16,-1))],K.R['p'],k=.7);h.flat([E_(-7,-7,2.4)],'#ffffff');S.I('Heart',h,218,86,loop='pulse',ms=1200)
S.IN('Your love','lo',150,130,180,22,'Who is it?',IN_,'#fffdfa','#d0b478');K.B('Ask',150,158,180,32,['require:{lo}x != x|&dWrite a name first.','sound:minecraft:block.bell.use;0.8;1.4','player:{lo_ask} {lo}'],'WILL YOU MARRY ME?',1.2,'p',grow=True);K.B('Yes',150,196,87,24,['sound:minecraft:block.amethyst_block.chime;1;1.2','player:{lo_yes}'],'YES, I DO',1.05,'s');K.B('No',243,196,87,24,[CK,'player:{lo_no}'],'NOT YET',1.05,'s')
for k,(n,a,x) in enumerate((('GO TO THEM','lo_tp',24),('GIVE A GIFT','lo_gift',110),('KISS','lo_kiss',282))):K.B(n.title(),x+(0 if k<2 else 26),240,84 if k!=2 else 62,24,['sound:minecraft:entity.experience_orb.pickup;0.6;1.4']+(['close'] if k==0 else [])+['player:{%s}'%a],n,.88,'p')
n_=[('{lo_sure}','==',0)];y_=[('{lo_sure}','==',1)];K.B('Part',376,240,86,24,[CK,'set:lo_sure=1'],'PART WAYS',.88,'x',n_);K.B('Really part',376,240,86,24,['set:lo_sure=0','sound:minecraft:block.glass.break;0.6;0.8','player:{lo_end}'],'REALLY?',1,'d',y_);S.save('kaizer_love')
