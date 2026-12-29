"""Wing Hangar: /hangar, rockets, wings and a runway"""
from lib import *
S=Set('winghangar','hang',11);K=Kit(S,'6a2a04 a84808 f07a14 ffae4c ffe0ac','1c3040 304c60 507488 80a4b4 c4dce4',ink='#1a1410',dark='p',shape='c',r=4)
CR,SO,OR='#fff6e8','#a8c4d0','#ffae4c';ST=ramp('2c3a44 465a66 6c8490 9cb4bc d0e0e4')
c=solid(W,H);vgrad(c,ramp('5a9ce0 80bcf0 b0dcf8 e0f4f8'),0,190,1.2)
for x,y,s in((120,70,1.2),(230,50,1),(340,80,1.3)):cloud(c,x,y,s)
c.at(0,0);c.part([Sm((-10,180),(100,160),(200,170),(320,156),(490,178),(490,200),(-10,200))],ramp('3a7a5a 5ca070 8cc88c'),k=.4,out=False);c.flat([Pg((-5,192),(W+5,192),(W+5,H+5),(-5,H+5))],'#4c5660');c.flat([Pg((190,192),(290,192),(420,H),(60,H))],'#5c6872');[c.flat([Pg((239-q*.9,196+q*q*1.05),(241+q*.9,196+q*q*1.05),(242+q*1.3,200+q*q*1.25),(238-q*1.3,200+q*q*1.25))],'#f4f8f8') for q in range(1,8)]
c.part([Pg((-5,-5),(W+5,-5),(W+5,H+5),(436,H+5),(436,110),(400,54),(330,30),(240,22),(150,30),(80,54),(44,110),(44,H+5),(-5,H+5))],ST,k=.08,bias=-.12)
for a in range(-5,6):c.flat([Ln(2,(240+a*18,24+abs(a)*abs(a)*.9),(240+a*52,-8))],'#2c3a44')
for y in(130,180,230):[c.at(x,y) or c.part([Ln(3,(-14,0),(14,0))],ST) for x in(20,460)]
for x in(140,340):c.at(x,40);c.flat([Pg((-10,0),(10,0),(16,9),(-16,9))],'#fff4c0',1)
S.page('hangar_home','Wing Hangar','hangar',{'hg_race':'warp race'},'#2c3a44');S.I('Hangar',c,0,0);S.T('WING HANGAR',54,8,250,18,CR,2.2,big=True);K.close()
b=Cv(176,130);b.at(88,66)
for q in(-1,1):b.part([Sm((q*4,-30),(q*34,-46),(q*74,-30),(q*80,8),(q*64,46),(q*46,24),(q*30,38),(q*20,18),(q*6,26))],ramp('5a5470 807a9c aca8c8 d8d4ec'),k=.4);[b.flat([Ln(1.6,(q*8,-22),(q*(30+z*17),-32+z*22),(q*(24+z*18),20+z*8))],'#5a5470') for z in range(3)]
b.part([rr(-7,-34,14,66,5)],K.R['p'],k=.6);b.part([E_(0,-30,6)],'gold');S.I('Wings',b,152,74,loop='float',ms=3200)
for k,(n,it,q,p) in enumerate((('SHORT','firework_rocket',16,60),('LONG','firework_rocket',64,200),('WINGS','elytra',1,15000),('SKIN','phantom_membrane',4,240))):
    x=8 if k<2 else 362;y=66+k%2*70;S.I('Rack',K.f(110,64,'s'),x,y);S.IT(it,x+8,y+8,26);S.T(n,x+40,y+10,66,10,CR,1.1,big=True);S.T(f'{q} rockets' if k<2 else 'Elytra' if k==2 else '4, for repair',x+40,y+23,66,9,SO,.75);K.B('Buy '+n.title(),x+8,y+36,94,22,['sound:minecraft:entity.firework_rocket.launch;0.5;1.3',f'buy:minecraft:{it}:{q}:{p}'],f'${p:,}',1.1,'p')
K.B('Runway',156,212,168,44,['sound:minecraft:item.elytra.flying;0.3;1.6','close','player:{hg_race}'],'TO THE RUNWAY',1.5,'p',grow=True);S.I('Flown',K.f(140,30,'s'),8,226);S.T('%statistic_jump% jumps',12,236,132,10,CR,1,'center',True);S.I('Purse',K.f(140,30,'s'),332,226);S.T('$%vault_eco_balance_formatted%',336,236,132,10,OR,1.1,'center',True);S.save('kaizer_hangar')
