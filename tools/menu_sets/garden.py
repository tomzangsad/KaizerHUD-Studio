"""Moon Garden: /garden, four pots that grow when you water them"""
from lib import *
S=Set('moongarden','gard',1);K=Kit(S,'1a5a5a 2a8a84 4cc8b4 90f0d4 dcfff0','4a2a5a 6e4486 9c6cb8 c89ce0 f0d8ff',ink='#101a30',dark='p')
CR,SO='#f0f8ff','#a4b4e0'
FL=[('MOON LILY','#e8ecff','#ffd86a',300),('FIRE POPPY','#ff6a4a','#3a1420',450),('GLASS ROSE','#ff9ad8','#fff0fa',700),('STAR DAISY','#ffe45a','#ff9a3a',1200)]
def sky(seed=2):
    c=solid(W,H);vgrad(c,ramp('0c1030 141c4c 223070 384c94 5a74b8 88a4d8'),0,190,1.2);r=np.random.RandomState(seed)
    for _ in range(90):x,y=r.randint(0,W),r.randint(0,130);c.rgb[y,x]=hx('ffffff')*r.uniform(.5,1)
    c.at(400,52);c.part([E_(0,0,30)],ramp('b8b48c dcd8b0 f4f0d0 fffdf0'),k=.3,out=False);[c.flat([E_(a,b,q)],'#dcd8b0') for a,b,q in((-9,-6,5),(8,8,6),(6,-13,3),(-12,11,3))]
    c.at(0,0);c.part([Sm((-10,176),(60,146),(140,168),(230,140),(330,166),(420,146),(500,170),(500,290),(-10,290))],ramp('101c40 1a2c58 263e70'),k=.3,out=False);return c
def pot(c,x,y,s=1):c.at(x,y,s);c.part([Pg((-22,-26),(22,-26),(16,2),(-16,2))],ramp('4a1e1a 7e3a2c b46044 e0906a'),k=.6);c.part([rr(-26,-33,52,9,2)],ramp('4a1e1a 7e3a2c b46044 e0906a'),k=.8,bias=.1);c.flat([('e',0,-32,20,2.6)],'#2a1410')
def flower(k,st):
    """0 seed, 1 sprout, 2 leaves, 3 bud, 4 flower"""
    c=Cv(104,140);x=52;g=ramp('123a34 1e6450 3a9a70 7ad89c');n,p,m,_=FL[k];pr=np.array([hx(p)*.45,hx(p)*.72,hx(p),np.minimum(hx(p)*1.2+16,255)]);pot(c,x,136)
    h=[0,18,36,54,62][st];c.at(x,104)
    if st==0:c.part([E_(-6,0,3),E_(5,-1,2.6)],'wood')
    else:
        c.part([Ln(3.4,(0,0),(3,-h*.4),(-2,-h*.7),(0,-h))],g)
        for a,b,z in((-1,.25,1),(1,.4,1),(-1,.62,.8))[:st]:c.part([Sm((0,-h*b),(a*10*z,-h*b-9*z),(a*21*z,-h*b-5*z),(a*11*z,-h*b+1))],g)
    if st==3:c.at(x,104-h);c.part([Sm((-7,4),(-8,-6),(0,-15),(8,-6),(7,4))],pr);c.part([Sm((-8,5),(-7,-3),(0,1),(7,-3),(8,5),(0,9))],g)
    if st==4:
        c.at(x,104-h);N=[6,5,8,10][k];r_=[17,15,14,17][k]
        for ring,z in(((1,0),(.62,.4)) if k in(1,2) else ((1,0),)):
            for q in range(N):
                a=2*math.pi*(q+z)/N-math.pi/2;u,v=math.cos(a),math.sin(a);w=[.34,.52,.4,.2][k];c.part([Sm((0,0),(u*r_*.6*ring-v*r_*w*ring,v*r_*.6*ring+u*r_*w*ring),(u*r_*1.25*ring,v*r_*1.25*ring),(u*r_*.6*ring+v*r_*w*ring,v*r_*.6*ring-u*r_*w*ring))],pr,k=.6)
        c.part([E_(0,0,5)],np.array([hx(m)*.5,hx(m)*.75,hx(m),np.minimum(hx(m)*1.2+10,255)]));
        for a,b in((-26,-10),(24,-18),(18,14),(-20,16)):c.at(x+a,104-h+b);c.flat([Pg((0,-3),(1,0),(0,3),(-1,0)),Pg((-3,0),(0,-1),(3,0),(0,1))],'#ffffff',1)
    return c
S.page('garden_home','Moon Garden','garden',{},'#0c1030');c=sky();c.at(0,0)
for x in range(8,W,24):c.part([Pg((x-5,150),(x,143),(x+5,150),(x+5,196),(x-5,196))],ramp('5a6a94 8494bc b4c4e0 e4ecfa'),k=.4)
c.part([Pg((-5,158),(W+5,158),(W+5,163),(-5,163)),Pg((-5,180),(W+5,180),(W+5,185),(-5,185))],ramp('5a6a94 8494bc b4c4e0 e4ecfa'),k=.6);c.part([Pg((-5,196),(W+5,196),(W+5,H+5),(-5,H+5))],ramp('1a2440 2a3a5c 3c5078 566c98'),k=.06,bias=-.08);c.part([Pg((-5,192),(W+5,192),(W+5,199),(-5,199))],ramp('3a4a70 5a6e98 88a0c8 c0d4f0'),k=.7);S.I('Garden at night',c,0,0)
S.T('MOON GARDEN',14,12,220,18,CR,2.3,big=True);S.T('{saved:gard_n|0} flowers sold',15,34,200,9,SO,1);K.close()
S.T('$%vault_eco_balance_formatted%',250,14,120,10,'#ffe48a',1.2,'right',True)
for k,(n,p,m,pr) in enumerate(FL):
    x=12+k*116;q='{saved:gard_%d|0}'%(k+1);cd=f'gard_w{k+1}';ready=('{ready:%s}'%cd,'==','true');dry=('{ready:%s}'%cd,'!=','true')
    empty=Cv(104,140);pot(empty,52,136);S.I('Empty pot',empty,x+2,64,[(q,'==',0)])
    for st in range(5):S.I(f'{n.title()} {st+1}',flower(k,st),x+2,64,[(q,'==',st+1)],**(dict(loop='sway',ms=4000+k*400) if st==4 else {}))
    S.T(n,x,206,108,10,CR,1.05,'center',True)
    K.B('Plant '+n.title(),x+8,222,92,30,[f'require:{q} == 0|&eThis pot is taken.',f'pay:{pr//10}',f'save:gard_{k+1}=1','sound:minecraft:item.crop.plant;1;1'],f'PLANT ${pr//10}',1.1,'s',[(q,'==',0)])
    K.B('Water '+n.title(),x+8,222,92,30,[f'require:{q} >= 1|&ePlant it first.',f'require:{q} <= 4|&eIt is in flower.',f'cooldown:2h@{cd}|&eStill wet. Next water in {{cooldown:{cd}}}.',f'save:gard_{k+1}+=1','sound:minecraft:item.bucket.empty;0.7;1.4'],'WATER',1.35,'p',[(q,'>=',1),(q,'<=',4),ready],grow=True)
    S.I('Wet',K.f(92,30,'x'),x+8,222,[(q,'>=',1),(q,'<=',4),dry]);S.T('grows ... {cooldown:%s}'%cd,x+10,233,88,9,'#dce8ff',.8,'center',vis=[(q,'>=',1),(q,'<=',4),dry])
    K.B('Sell '+n.title(),x+8,222,92,30,[f'require:{q} == 5|&eNot in flower yet.',f'save:gard_{k+1}=0','save:gard_n+=1','sound:minecraft:entity.experience_orb.pickup;0.8;1.2',f'console:eco give %player_name% {pr}'],f'PICK ${pr}',1.2,'g',[(q,'==',5)],grow=True)
S.save('kaizer_garden')
