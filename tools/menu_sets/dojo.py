"""Sakura Dojo: /dojo, belts for the time you spend, a quiet minute every day"""
from lib import *
S=Set('sakuradojo','dojo',0);K=Kit(S,'5a0c14 981c24 d43a38 f47060 ffc0ac','2a2430 46404c 6c6672 98929e ccc8d0',ink='#1c1014',dark='',shape='c',r=3)
INK,CR,SO='#2a1a20','#fff4ea','#8a6a6c'
def scene(c):
    vgrad(c,ramp('f4c8b8 f8d8c4 fce6d4 fff2e4'),0,H,1.2);c.at(330,88);c.flat([E_(0,0,52)],'#e8584c');c.at(0,0)
    for pts,col in (([(-10,190),(60,110),(110,150),(180,70),(250,150),(330,190)],'#c8a8b0'),([(180,200),(260,140),(330,170),(410,96),(500,190)],'#a88894'),([(-10,215),(80,170),(170,200),(280,176),(380,205),(490,180),(490,230),(-10,230)],'#7a5c6c')):c.flat([Pg(*pts,(500,230),(-10,230)) if pts[-1][1]!=230 else Pg(*pts)],col)
    c.flat([Pg((168,82),(180,70),(196,88),(186,86),(180,94),(174,86))],'#fff4ea')
    for x,y,s in((60,60,1.2),(210,44,1)):cloud(c,x,y,s,ramp('f0c0b0 f8d4c4 fff0e4 ffffff'))
    # gate
    R5=K.R['p'];c.at(330,226);[c.part([Pg((q-5,0),(q-4,-92),(q+4,-92),(q+5,0))],R5,k=.7) for q in(-42,42)];c.part([Pg((-58,-78),(58,-78),(58,-70),(-58,-70))],R5,k=.6);c.part([Sm((-70,-104),(-40,-98),(0,-96),(40,-98),(70,-104),(64,-92),(0,-87),(-64,-92))],R5,k=.6,bias=.1);c.part([Sm((-73,-109),(-40,-103),(0,-101),(40,-103),(73,-109),(70,-103),(0,-95),(-70,-103))],ramp('1c1418 342a30 50444c'),k=.6)
    c.at(0,0);c.part([Pg((-5,222),(W+5,222),(W+5,H+5),(-5,H+5))],ramp('5a4038 80604c a88460 cca880'),k=.1);[c.flat([Ln(1,(x,224),(x-14,H))],'#5a4038') for x in range(0,520,34)]
def sakura(c,x,y,s):
    c.at(x,y,s);c.part([Ln(11,(0,0),(-4,-26),(6,-50)),Ln(7,(6,-50),(-18,-78)),Ln(7,(6,-50),(34,-72)),Ln(5,(34,-72),(62,-76))],ramp('2a1618 4a282a 6e4240 946058'))
    r=random.Random(3)
    for a,b,q in((-26,-84,17),(-8,-98,18),(14,-92,18),(34,-88,16),(54,-84,14),(70,-76,10),(-38,-72,11),(20,-76,12)):c.part([Sm(*[((q+r.uniform(-2,2))*math.cos(t*math.pi/5)+a,(q*.8+r.uniform(-2,2))*math.sin(t*math.pi/5)+b) for t in range(10)])],ramp('c85a7c e888a4 fcb4c8 ffdce6'),k=.7,tex=.2)
S.page('dojo_home','Sakura Dojo','dojo',{},'#fce6d4');c=solid(W,H);scene(c);sakura(c,54,232,1.25);r=np.random.RandomState(4)
for _ in range(46):x,y=r.randint(0,W),r.randint(40,250);c.at(x,y);c.flat([('e',0,0,1.8,1.1)],'#fca8c0')
S.I('Mountains',c,0,0)
S.T('SAKURA DOJO',196,12,240,18,INK,2.1,big=True,shadow=False);K.close()
HR='%statistic_hours_played%';A='{saved:dojo_b|0}'
BL=[('WHITE',1,100,'d0c8c0 e8e0d8 f8f4ee ffffff'),('YELLOW',5,300,'a87814 dca828 f8d048 fff08c'),('GREEN',15,700,'1c5a2c 2c8a40 54b85c 98e08c'),('BLUE',40,1500,'1c3470 2c54a8 4c80dc 90b8ff'),('BROWN',100,4000,'4a2814 74441e a06a34 cc9858'),('BLACK',250,12000,'08080c 1a1a22 30303c 50505e')]
def belt(k,on):
    c=Cv(44,96);rm=ramp(BL[k][3]) if on else ramp('a89088 c0a89c d4bfb0 e4d4c6');c.at(22,14);c.part([Pg((-9,8),(-3,8),(-8,76),(-17,74))],rm,k=.6);c.part([Pg((3,8),(9,8),(16,72),(7,75))],rm,k=.6);c.part([rr(-20,0,40,10,3)],rm,k=.6,bias=.05);c.part([rr(-7,-3,14,16,4)],rm,k=.6,bias=.12);c.flat([Pg((-15,64),(-9,65),(-9,69),(-16,68)),Pg((8,64),(14,62),(15,66),(8,68))],'#d43a38' if on else '#c09c8c');return c
c=Cv(292,34);c.at(0,0);c.part([rr(0,0,292,34,4)],ramp('d8b8a0 f0d8c0 fff4e4 fffaf2'),k=.15,bias=.05);S.I('Label paper',c,176,187)
c=Cv(292,8);c.at(0,0);c.part([rr(0,0,292,8,3)],K.R['p'],k=.6);S.I('Rail',c,176,98)
for k,(n,h,p,_) in enumerate(BL):
    x=178+k*48;got=[(A,'>',k)];S.I(n.title()+' belt',belt(k,1),x+2,92,got);S.I('Belt to earn',belt(k,0),x+2,92,[(A,'<=',k)]);S.T(n,x-2,190,50,9,INK,.85,'center',True,shadow=False);S.T('Yours',x-2,205,50,9,'#c03030',.9,'center',shadow=False,vis=got)
    S.T(f'{h} hours',x-2,205,50,9,SO,.72,'center',shadow=False,vis=[(A,'<=',k),(HR,'<',h)]);K.B('Tie '+n.lower(),x,201,46,18,[f'require:{HR} >= {h}|&eNot yet.',f'require:{A} == {k}|&eOne belt after the other.',f'save:dojo_b={k+1}','sound:minecraft:block.bell.use;0.8;1.4',f'console:eco give %player_name% {p}'],f'${p:,}',.78,'p',[(A,'==',k),(HR,'>=',h)],grow=True);S.T('next',x-2,205,50,9,SO,.8,'center',shadow=False,vis=[(A,'<',k),(HR,'>=',h)])
S.T(HR+' hours in the dojo',14,236,150,10,CR,1.1,big=True);D1=('{ready:dojo_day}','==','true');D0=('{ready:dojo_day}','!=','true')
K.B('Sit',178,228,190,34,['cooldown:20h@dojo_day|&eYour mind is still clear. Again in {cooldown:dojo_day}.','sound:minecraft:block.bell.resonate;1;1.2','save:dojo_d+=1','console:minecraft:effect give %player_name% minecraft:regeneration 60 0','console:minecraft:xp add %player_name% 50 points'],'SIT AND BREATHE',1.35,'p',[D1],grow=True);K.off('Clear mind',178,228,190,34,'AGAIN IN {cooldown:dojo_day}',.95,[D0]);S.T('{saved:dojo_d|0} days',376,240,90,10,CR,1.1,'left',True)
S.save('kaizer_dojo')
