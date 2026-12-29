"""Robot Lab: /robot, put a robot together, give it a name, send it to work"""
from lib import *
S=Set('robotlab','robo',9);K=Kit(S,'0c4a5a 187c90 34c0d0 84ece8 d8fffc','3c3a48 605c70 8c889c b8b4c4 e8e4ee',g='5a4a08 90780e dcbc28 fcec70 fffcc4',ink='#101c24',dark='pg',shape='c',r=4)
CR,SO,CY='#ecfcff','#9cb8c4','#84ece8';A=[ramp('6a1c14 a83824 ec6c3c ffac78'),ramp('143c6a 2464a8 4c9cec 98d0ff'),ramp('2a5a14 4a8a24 84cc44 c8f48c')];ST=ramp('343844 565c6c 848c9c b8c0cc ecf0f4')
def head(c,k):
    r=A[k]
    if k==0:c.part([rr(-22,-30,44,30,4)],r,k=.3);c.flat([rr(-16,-23,32,12,3)],'#0c1418');[c.flat([E_(q,-17,3.6)],'#ffe45a',1) for q in(-8,8)];c.part([Ln(3,(0,-30),(0,-41))],ST);c.part([E_(0,-43,4)],A[0]);[c.flat([Pg((q,-8),(q+3,-8),(q+3,-4),(q,-4))],ST[4]) for q in range(-10,10,5)]
    if k==1:c.part([Sm((-20,0),(-23,-18),(-12,-34),(12,-34),(23,-18),(20,0))],r,k=.6);c.part([E_(0,-17,12)],ST,k=.3);c.flat([E_(0,-17,8)],'#0c1418');c.flat([E_(0,-17,5)],'#ff5a6a',1);c.flat([E_(-2,-19,1.6)],'#ffffff',1);[c.part([Pg((q*21,-26),(q*30,-36),(q*27,-20))],ST) for q in(-1,1)]
    if k==2:c.part([rr(-25,-22,50,22,8)],r,k=.5);[c.part([E_(q,-24,9)],ST,k=.5) for q in(-11,11)];[c.flat([E_(q,-24,5.4)],'#ffffff') for q in(-11,11)];[c.flat([E_(q+1,-24,2.6)],'#101c24') for q in(-11,11)];c.flat([Ln(1.8,(-10,-7),(0,-4),(10,-7))],'#101c24')
def body(c,k):
    r=A[k]
    if k==0:c.part([rr(-28,0,56,46,5)],r,k=.2);c.flat([rr(-18,8,36,20,2)],'#0c1418');c.flat([Ln(1.6,(-15,20),(-8,20),(-4,12),(1,25),(5,18),(15,18))],'#7cff9a',1);[c.part([E_(q,37,3.4)],ST) for q in(-14,0,14)]
    if k==1:c.part([Sm((-28,2),(-20,-2),(20,-2),(28,2),(22,46),(-22,46))],r,k=.5);c.part([E_(0,20,12)],ST,k=.3);c.flat([E_(0,20,7.6)],'#84ece8',1);c.flat([E_(0,20,4)],'#ffffff',1)
    if k==2:c.part([('e',0,23,29,25)],r,k=.8);c.part([Pg((-10,12),(10,12),(10,36),(-10,36))],ST,k=.2);[c.flat([Ln(1.6,(-7,q),(7,q))],'#343844') for q in(18,24,30)]
def legs(c,k):
    r=A[k]
    if k==0:[(c.part([Pg((q-5,0),(q+5,0),(q+5,22),(q-5,22))],ST),c.part([rr(q-11,20,22,11,4)],r)) for q in(-14,14)]
    if k==1:c.part([Pg((-8,0),(8,0),(5,12),(-5,12))],ST);c.part([E_(0,20,12)],r,k=.5);c.part([E_(0,20,5)],ST)
    if k==2:c.part([rr(-32,8,64,22,11)],ramp('1c1e26 30343e 4c525e'),k=.4);[c.part([E_(q,19,6.4)],r,k=.5) for q in(-20,0,20)];c.part([Pg((-12,-1),(12,-1),(14,9),(-14,9))],ST)
c=solid(W,H,'#1c2c38')
for x in range(0,W,40):
    for y in range(0,H,40):c.at(x,y);c.part([rr(0,0,39,39,2)],ramp('162430 20343f 2c4452 3a5868'),k=.06,bias=-.02);[c.flat([E_(a,b,1.2)],'#3a5868') for a in(4,35) for b in(4,35)]
c.at(120,224);c.part([('e',0,8,92,17)],ST,k=.3);c.flat([('e',0,5,74,11)],'#0c4a5a');c.flat([('e',0,5,66,9)],'#187c90');c.at(0,0);[c.part([Ln(6,(x,-4),(x,22),(x+q*20,40))],ST) for x,q in((34,1),(206,-1))];light(c,[(120,150,170,(1,1.15,1.2),1),(370,130,190,(1,1.05,1.1),.8)],(.55,.58,.62),.65)
S.page('robot_home','Robot Lab','robot',{'rob_new':''},'#1c2c38');S.I('Lab',c,0,0);S.T('ROBOT LAB',14,11,200,18,CR,2.3,big=True);K.close()
PT=[('HEAD','h',head,44,(50,48)),('BODY','b',body,93,(74,56)),('LEGS','l',legs,150,(74,40))]
for n,q,fn,_,_2 in PT:
    for k in range(3):
        c=Cv(120,84);y0={'h':66,'b':14,'l':6}[q];c.at(60,y0,1.35);fn(c,k)
        if q=='b':[c.part([Ln(8,(z*30,8),(z*42,22),(z*36,38))],ST) or c.part([E_(z*36,40,6)],A[k]) if 0 else (c.part([Ln(8,(z*30,8),(z*41,22),(z*36,38))],ST),c.part([E_(z*36,40,6)],A[k])) for z in(-1,1)]
        S.I(f'{n.title()} {k+1}',c,60,{'h':52,'b':104,'l':174}[q]-0,[('{saved:rob_%s|0}'%q,'==',k)])
# order: body over legs over ... kept simple: the parts meet edge to edge
c=K.f(238,122,'s');S.I('Bench',c,234,40)
for j,(n,q,fn,_,_2) in enumerate(PT):
    y=48+j*36;S.T(n,244,y+12,46,10,CR,1.15,big=True)
    for k in range(3):
        x=296+k*57;on=[('{saved:rob_%s|0}'%q,'==',k)];th=[K.f(54,33,t) for t in('x','p')];
        for t in th:t.at(27,{'h':28,'b':6,'l':6}[q],{'h':.62,'b':.46,'l':.72}[q]);fn(t,k)
        t2=K.f(54,33,'x',1);t2.at(27,{'h':28,'b':6,'l':6}[q],{'h':.62,'b':.46,'l':.72}[q]);fn(t2,k);S.B(f'Take {n.lower()} {k+1}',th[0],t2,x,y,['sound:minecraft:block.piston.contract;0.6;1.4',f'save:rob_{q}={k}'],vis=[('{saved:rob_%s|0}'%q,'!=',k)]);S.I('Chosen',th[1],x,y,on)
S.I('Name plate',K.f(180,26,'g'),30,236);S.T('{saved:rob_name|NO NAME YET}',34,243,172,11,K.ink,1.3,'center',True,shadow=False)
S.IN('Name','rob_new',234,168,150,22,'A name for it','#d8fffc','#0c1a22','#34c0d0');K.B('Name it',390,166,82,26,['require:{rob_new}x != x|&eWrite a name first.','save:rob_name={rob_new}','set:rob_new=','sound:minecraft:entity.iron_golem.repair;0.7;1.3'],'NAME IT',1.05,'s')
R1=('{ready:rob_work}','==','true');R0=('{ready:rob_work}','!=','true');K.B('Work',234,198,238,42,['cooldown:4h@rob_work|&bBattery empty. Again in {cooldown:rob_work}.','save:rob_n+=1','sound:minecraft:entity.iron_golem.step;1;1.4','sound:minecraft:block.note_block.bit;0.8;1.5','console:eco give %player_name% 180','console:minecraft:give %player_name% minecraft:iron_ingot 4','message:&bBeep! &f$180 &7and &f4 iron&7.'],'SEND IT TO WORK',1.5,'p',[R1],grow=True);K.off('Loading',234,198,238,42,'CHARGING  {cooldown:rob_work}',1.25,[R0]);S.T('{saved:rob_n|0} days of hard work',234,248,238,9,SO,.95,'center');S.save('kaizer_robot')
