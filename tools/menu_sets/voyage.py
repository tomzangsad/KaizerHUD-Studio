"""Salt & Sails: /voyage, send your ship away and see what it brings"""
from lib import *
S=Set('saltsails','voya',13);K=Kit(S,'6a2c0c a8541c e08c34 ffc068 ffe8b0','143a50 20607c 3490ac 70c4d4 c4f0f0',ink='#1c1410',dark='p')
CR,SO,GO='#fff4dc','#a8d0d8','#ffd46a';SEA_=ramp('0c3048 14506c 1f7490 3a9eb0 7cd0cc')
def ocean(seed=2):
    c=solid(W,H);vgrad(c,ramp('5ab4d8 84cce4 b0e0ec daf2f0 fff4d4'),0,140,1.2)
    for x,y,s in((40,66,1.2),(236,30,1.1),(330,48,1.3),(262,60,.8)):cloud(c,x,y,s)
    vgrad(c,SEA_[::-1],138,H,1.2);r=np.random.RandomState(seed)
    for _ in range(80):x,y=r.randint(0,W),r.randint(146,H);w=3+(y-140)/9;c.at(x,y);c.flat([Ln(1,(-w,0),(-w*.3,-1),(w*.3,0),(w,-.6))],SEA_[4] if r.rand()<.4 else SEA_[3])
    return c
def ship(c,x,y,s,up=1):
    WD=ramp('2c1408 54280f 844420 b46a38 dc9c5c');c.at(x,y,s)
    for a,h,w in((-26,78,22),(8,96,27),(40,66,18)):
        c.part([Ln(3.4,(a,-10),(a,-h-6))],WD)
        if up:
            for q in range(2):t=-h+4+q*(h*.42);c.part([Sm((a-w*(.72+q*.2),t),(a+w*(.72+q*.2),t),(a+w*(.86+q*.22)+6,t+h*.2),(a+w*(.8+q*.2),t+h*.38),(a-w*(.8+q*.2),t+h*.38),(a-w*(.62+q*.2)+4,t+h*.2))],ramp('b8a080 dcc8a4 f8ecd0 fffaf0'),k=.5)
    if up:skull(c,x+10*s,y-60*s,1.7*s,ramp('5a1418 8a2024 b83034'),'#f8ecd0');c.at(x,y,s)
    c.part([Pg((8,-103),(26,-99),(8,-94))],'blood');c.part([Ln(3,(52,-14),(84,-30))],WD)
    c.part([Sm((-60,-24),(-52,-10),(-46,8),(-20,14),(34,14),(54,2),(66,-18),(50,-13),(-34,-11))],WD,k=.6);c.part([Pg((-62,-26),(-36,-24),(-34,-10),(-54,-10))],WD,k=.5,bias=.08);c.flat([Ln(2.4,(-52,-3),(56,-6))],'#dc9c5c');[c.part([E_(q,3,3.6)],'iron') for q in(-34,-16,2,20,38)];[c.flat([rr(q,-22,6,6,1)],'#ffe28a') for q in(-55,-46)]
def foam(c,x,y,w):
    c.at(0,0)
    for k in range(int(w/7)):a=x-w/2+k*7;c.flat([E_(a,y+(k%3),4.5,2.4)],'#e8fcfa' if k%2 else '#b4e8e4')
T_=[('HERRING BAY','2 hours',2,60,300,('cod',16),'#8ad0e0'),('PARROT ISLE','6 hours',6,250,1100,('melon_slice',32),'#7cd860'),('SKULL REEF','12 hours',12,800,3400,('diamond',3),'#ffb04a')]
N='{saved:voy_n|0}'
S.page('voyage_home','Salt and Sails','voyage',{'voy':'1'},'#5ab4d8');c=ocean()
c.at(0,0);c.part([Sm((372,170),(386,140),(410,128),(436,132),(462,146),(490,166),(490,176),(372,176))],ramp('8a6a38 c49c58 ecd08c fff0c0'),k=.3);c.at(428,134);[(c.part([Ln(4,(a,2),(a+b*.4,-20),(a+b,-42))],'wood'),[c.part([Sm((a+b,-42),(a+b+q*9,-50),(a+b+q*20,-38+e),(a+b+q*10,-42))],'leaf') for q,e in((-1,0),(1,0),(-.7,9),(.8,10))]) for a,b in((-8,-10),(8,8))]
S.I('Sea',c,0,0);S.T('SALT & SAILS',14,11,220,18,CR,2.2,big=True);S.T('$%vault_eco_balance_formatted%',300,14,142,10,GO,1.25,'right',True);K.close()
AW='{saved:voy_a|0}';home=[(AW,'==',0)]
b=Cv(190,140);ship(b,90,116,1.12);foam(b,92,131,150);S.I('Your ship',b,20,54,home,loop='float',ms=3800)
b=Cv(80,60);ship(b,34,50,.42);foam(b,36,56,50);S.I('Ship far away',b,150,92,[(AW,'>',0)],loop='float',ms=3000)
b=Cv(134,64);b.at(0,0)
for x in range(6,134,26):b.part([Pg((x,20),(x+7,20),(x+7,64),(x,64))],'wood',k=.6)
for y in range(3):b.part([Pg((0,6+y*8),(134,6+y*8),(134,13+y*8),(0,13+y*8))],'wood',k=.6,bias=.05)
S.I('Pier',b,0,164)
for k,(n,t,h,p,g,(it,q),col) in enumerate(T_):
    x=232;y=46+k*52;c=K.f(236,48,'s');c.at(26,23);c.part([E_(0,0,16)],ramp('0c3048 14506c 1f7490 3a9eb0'),k=.3);c.part([Sm((-12,5),(-6,-5),(4,-7),(12,4),(0,8))],np.array([hx(col)*.4,hx(col)*.7,hx(col),np.minimum(hx(col)*1.2+15,255)]));S.I('Course',c,x,y)
    S.T(n,x+50,y+9,100,10,CR,1.05,big=True);S.T(f'{t}, brings ${g:,}',x+50,y+22,106,9,SO,.8);S.T(f'and {q} '+{'cod':'cod','melon_slice':'melons','diamond':'diamonds'}[it],x+50,y+32,106,9,SO,.8);cd=f'voy_{k+1}'
    K.B('Sail to '+n.title(),x+158,y+8,70,30,[f'require:{AW} == 0|&eYour ship is away.',f'pay:{p}',f'cooldown:{h}h@{cd}|&eThe crew is tired.',f'save:voy_a={k+1}','sound:minecraft:entity.boat.paddle_water;1;0.8','sound:minecraft:block.bell.use;0.7;0.9'],f'SAIL ${p}',1.05,'p',home+[('{ready:%s}'%cd,'==','true')]);K.off('Crew rests',x+158,y+8,70,30,'RESTS',1,home+[('{ready:%s}'%cd,'!=','true')])
    me=[(AW,'==',k+1)];S.T('{cooldown:%s}'%cd,x+158,y+12,70,10,GO,1.05,'center',True,me+[('{ready:%s}'%cd,'!=','true')]);S.T('until back',x+158,y+25,70,9,CR,.75,'center',vis=me+[('{ready:%s}'%cd,'!=','true')])
    K.B('Unload '+n.title(),x+158,y+8,70,30,[f'require:{AW} == {k+1}|&eNot this one.','require:{ready:%s} == true|&eStill at sea.'%cd,'save:voy_a=0','save:voy_n+=1','sound:minecraft:block.chest.open;0.8;1','sound:minecraft:entity.player.levelup;0.6;1.2',f'console:eco give %player_name% {g}',f'console:minecraft:give %player_name% minecraft:{it} {q}'],'UNLOAD',1.1,'g',me+[('{ready:%s}'%cd,'==','true')],grow=True)
c=K.f(236,40,'s');S.I('Log',c,232,206);S.T(N+' voyages',240,213,220,10,GO,1.25,'center',True);S.T('The ship sails on while you are away.',240,228,220,9,CR,.85,'center');S.save('kaizer_voyage')
