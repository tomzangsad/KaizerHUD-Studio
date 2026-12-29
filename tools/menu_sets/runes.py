"""Rune Door: /runes, a riddle a day: press four stones in the right order"""
from lib import *
S=Set('runedoor','rune',6);K=Kit(S,'0c3a4a 14687c 28b0b8 7cf0dc d4fff4','24302c 3c4c46 5c706a 889c94 c0d0c8',ink='#0c1816',dark='p')
CR,SO='#e8fff4','#8cb0a0';ST=ramp('18221e 283630 3e5048 5a6e64 809488');RU=[('SUN','#ffd04a'),('MOON','#a8b8ff'),('LEAF','#8ae858'),('FLAME','#ff7a3c')]
RI=[('First I wake, then things grow.','Then I burn, and night comes last.','0231'),('The night was first. Then a spark.','A leaf took fire, and day began.','1320'),('Under the leaf the flame is small.','The moon looks down. The sun is late.','2310'),('Light a fire, let it shine.','The leaf goes dark when night is here.','3021'),('Night ends with the sun.','The fire eats the leaf at last.','1032'),('Green, then gold, then silver, red.','Nothing else is to be said.','2013')]
D='{saved:run_n|0}';DAY='{calc:%s-6*floor(%s/6)}'%(D,D)
c=solid(W,H,'#0c1612')
for x,h,w in((10,250,26),(70,210,18),(420,230,22),(470,260,28),(120,170,12),(372,180,14)):c.at(x,H);c.part([Pg((-w,0),(-w*.6,-h),(w*.6,-h),(w,0))],ramp('0c1a14 14281e 1e3a2a 2c5038'),k=.6)
for x,y,q in((20,20,46),(90,4,40),(180,-8,44),(300,-6,46),(400,8,44),(466,24,48)):c.at(x,y);c.part([Sm(*[((q+(5 if k%2 else -4))*math.cos(k*math.pi/8),(q*.8+(5 if k%2 else -4))*math.sin(k*math.pi/8)) for k in range(16)])],ramp('0c2418 143a24 205434 347048'),k=.5,tex=.3)
c.at(0,0);c.part([Sm((-20,240),(100,226),(240,222),(380,226),(500,240),(500,290),(-20,290))],ramp('142c1c 20482c 34683c 589454'),k=.2)
c.at(240,240);c.part([Sm((-108,4),(-112,-120),(-84,-190),(0,-218),(84,-190),(112,-120),(108,4))],ST,k=.14,tex=.14);c.part([Sm((-84,2),(-88,-112),(-64,-168),(0,-192),(64,-168),(88,-112),(84,2))],ST,k=.05,bias=-.14,tex=.12);c.flat([Ln(1.6,(0,2),(0,-190))],'#0c1410')
for x,y in((128,226),(350,222),(140,60),(334,52)):bush(c,x,y,1.1)
light(c,[(240,130,190,(.85,1.3,1.15),1)],(.55,.62,.6),.7);S.page('runes_home','Rune Door','runes',{'ru':''},'#0c1612');S.I('Forest door',c,0,0);S.T('RUNE DOOR',14,11,190,18,CR,2.3,big=True);K.close()
def rune(k,st):
    n,col=RU[k];c=Cv(66,62);c.at(33,31);c.part([Sm((-29,4),(-25,-22),(-4,-28),(22,-24),(30,-2),(24,22),(0,28),(-22,23))],ST,k=.4,tex=.12,bias=.12 if st=='hv' else .03);cl=hx(col) if st!='off' else hx(col)*.55+hx('3e5048')*.35
    L=lambda *a,**q:c.flat([*a],cl)
    if k==0:L(E_(0,0,7));[L(Ln(2.6,(11*math.cos(a),11*math.sin(a)),(16*math.cos(a),16*math.sin(a)))) for a in np.arange(0,6.2,.785)]
    if k==1:L(Sm((5,-15),(-8,-12),(-13,0),(-8,12),(5,15),(-3,7),(-4,-7)))
    if k==2:L(Sm((-12,12),(-10,-6),(6,-15),(14,-14),(13,-4),(4,10),(-8,13)));c.flat([Ln(1.8,(-14,15),(8,-8))],ST[1])
    if k==3:L(Sm((-9,13),(-11,2),(-4,-5),(-1,-16),(6,-7),(11,3),(8,13),(0,16)));c.flat([Sm((-4,13),(-4,6),(1,0),(5,8),(3,14))],ST[1])
    return c
R1=('{ready:rune_day}','==','true');R0=('{ready:rune_day}','!=','true')
for k in range(6):S.T(RI[k][0],150,72,180,9,CR,.92,'center',vis=[(DAY,'==',k),R1]);S.T(RI[k][1],150,85,180,9,CR,.92,'center',vis=[(DAY,'==',k),R1])
# what was pressed: ru holds x and then the numbers, like x02
S.menus[-1]['vars']['ru']='x'
def pre(o,n):return 'x'+o[:n]
for p in range(4):S.I('Hole',(lambda z:(z.at(8,8),z.part([E_(0,0,7)],ST,bias=-.25),z)[-1])(Cv(16,16)),196+p*24,102)
import itertools
for n_ in range(1,5):
    for r_ in range(4):
        d=(lambda z:(z.at(8,8),z.flat([E_(0,0,5.4)],RU[r_][1],1),z)[-1])(Cv(16,16));S.I('Lit',d,196+(n_-1)*24,102,[('{ru%d}'%n_,'==',r_)])
for q in range(1,5):S.menus[-1]['vars'][f'ru{q}']='-'
S.menus[-1]['vars']['ru']='0'
for r_ in range(4):
    x=170+r_%2*74;y=122+r_//2*62
    for n_ in range(4):S.B(f'{RU[r_][0].title()} as {n_+1}',rune(r_,'off'),rune(r_,'hv'),x,y,[f'sound:minecraft:block.note_block.chime;0.9;{[1.0,1.26,1.5,1.0][r_]+n_*.1:.2f}',f'set:ru{n_+1}={r_}',f'set:ru={n_+1}'],vis=[('{ru}','==',n_),R1],tip='&f'+RU[r_][0].title())
    S.I('Stone',rune(r_,'off'),x,y,[('{ru}','==',4)]);S.I('Stone asleep',rune(r_,'off'),x,y,[R0,('{ru}','!=',4)])
clr=['set:ru=0']+[f'set:ru{q}=-' for q in range(1,5)]
for k in range(6):
    o=RI[k][2];hit=[(DAY,'==',k),('{ru}','==',4),R1]+[('{ru%d}'%(q+1),'==',o[q]) for q in range(4)]
    K.B(f'Open door {k+1}',352,150,116,42,['cooldown:20h@rune_day|&bThe door sleeps. Next riddle in {cooldown:rune_day}.','save:run_n+=1']+clr+['sound:minecraft:block.end_portal.spawn;0.5;1.4','console:eco give %player_name% 400','console:minecraft:xp add %player_name% 100 points','message:&bThe door opens. &f$400 &7and some wisdom.'],'OPEN!',1.8,'g',hit,grow=True)
S.T('{saved:run_n|0} riddles solved',352,226,120,9,SO,.95,'center');K.B('Start again',352,196,116,24,['sound:minecraft:block.stone.place;0.8;0.8']+clr,'START AGAIN',1,'s',[('{ru}','>',0),R1]);S.T('Four stones, one order.',352,136,116,9,SO,.85,'center',vis=[R1]);S.I('Closed',K.f(116,42,'x'),352,150,[R0]);S.T('Next riddle in',354,158,112,9,CR,.9,'center',vis=[R0]);S.T('{cooldown:rune_day}',354,171,112,10,CR,1.15,'center',True,[R0]);S.save('kaizer_runes')
