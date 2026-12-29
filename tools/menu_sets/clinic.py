"""Mint Clinic: /clinic, get well for a little money. A Real mouse set"""
from lib import *
S=Set('mintclinic','clin',4);K=Kit(S,'8a1c2c c03444 f05c68 ff9c9c ffdcdc','2a7a6c 44a894 74d4bc a8f0dc e4fff6',ink='#143c38',dark='s')
IN_,DI='#143c38','#4a8078';WH=ramp('a8ccc4 d0e8e0 f0fbf6 ffffff')
c=solid(388,216,'#c8efe2')
for y in range(0,216,18):
    for x in range(0,388,18):c.flat([Pg((x,y),(x+17,y),(x+17,y+17),(x,y+17))],'#d8f6ec' if (x//18+y//18)%2 else '#d0f2e6')
c.at(0,0);c.part([rr(4,34,380,178,6)],WH,k=.05,bias=.05);c.part([rr(4,4,300,27,5)],K.R['s'],k=.2);c.at(22,17);c.part([rr(-9,-9,18,18,3)],WH,k=.3);c.flat([Pg((-2.5,-6),(2.5,-6),(2.5,-2.5),(6,-2.5),(6,2.5),(2.5,2.5),(2.5,6),(-2.5,6),(-2.5,2.5),(-6,2.5),(-6,-2.5),(-2.5,-2.5))],'#f05c68')
def nurse(c,x,y,s):
    SK=ramp('a8685a dc9c84 fcd0b4 ffe8d8');c.at(x,y,s);c.part([Sm((-24,2),(-25,-18),(-14,-30),(14,-30),(25,-18),(24,2))],WH,k=.7);c.part([Sm((-17,-34),(-19,-56),(0,-68),(19,-56),(17,-34),(10,-28),(-10,-28))],ramp('5a2a1c 8a4a2c c07848 e8a870'),k=.7);c.part([Sm((-11,-36),(-12,-52),(0,-59),(12,-52),(11,-36),(0,-28))],SK,k=.8);c.part([Sm((-13,-50),(-6,-60),(8,-60),(13,-50),(2,-54))],ramp('5a2a1c 8a4a2c c07848 e8a870'));c.part([Pg((-12,-61),(-14,-72),(14,-72),(12,-61))],WH);c.flat([Pg((-1.5,-71),(1.5,-71),(1.5,-68.5),(4,-68.5),(4,-65.5),(1.5,-65.5),(1.5,-63),(-1.5,-63),(-1.5,-65.5),(-4,-65.5),(-4,-68.5),(-1.5,-68.5))],'#f05c68')
    for q in(-1,1):c.flat([E_(q*4.6,-44,1.5,2.2)],'#2a1c18');c.flat([E_(q*7.6,-39,2,1.2)],'#ff9c9c')
    c.flat([Ln(1.3,(-3,-37),(0,-35.4),(3,-37))],'#a03848');c.part([Pg((8,-20),(16,-20),(16,-8),(8,-8))],K.R['s'])
nurse(c,62,206,1.75);S.page('clinic_home','Mint Clinic','clinic',{},mouse=True);S.I('Clinic',c,0,0);S.T('MINT CLINIC',40,11,200,14,'#ffffff',1.7,big=True);K.B('Close',318,0,66,27,['close'],'CLOSE',1,'p')
S.T('Hearts',14,44,60,9,DI,.9,shadow=False);S.T('{bar:%player_health_rounded%/20:10:&c♥:&7♥}',14,56,100,10,'#f05c68',1.3,shadow=False)
def pic(k):
    c=Cv(44,40);c.at(22,20)
    if k==0:c.part([Pg((0,14),(-14,-1),(-12,-10),(-6,-12.5),(0,-8),(6,-12.5),(12,-10),(14,-1))],K.R['p'],k=.7);c.flat([E_(-6,-6,2)],'#ffffff')
    if k==1:c.part([Sm((-15,0),(15,0),(10,13),(-10,13))],WH);c.part([('e',0,0,15,4)],ramp('8a4a1c c88030 f0b050'),k=.3);[c.flat([Ln(1.4,(q,-5),(q+2,-9),(q,-14))],'#a8ccc4') for q in(-6,1,8)]
    if k==2:c.part([Ln(11,(-8,8),(8,-8))],WH);c.part([Ln(11,(2,-2),(8,-8))],K.R['p'])
    if k==3:c.part([rr(-8,-8,16,22,4)],K.R['s']);c.part([rr(-6,-15,12,8,2)],WH);c.flat([rr(-6,-1,12,9,1)],'#ffffff');c.flat([Ln(2,(0,0),(0,7)),Ln(2,(-3.5,3.5),(3.5,3.5))],'#f05c68')
    if k==4:c.part([Sm((-14,-10),(0,-15),(14,-10),(12,6),(0,15),(-12,6))],ramp('b0801c dcae38 ffdc6c fff4b8'),k=.5);c.flat([Ln(3,(-5,0),(-1,4),(6,-5))],'#ffffff')
    if k==5:c.part([rr(-16,-3,32,12,3)],WH);c.part([rr(-16,-1,20,12,3)],K.R['s']);c.part([rr(-17,-10,5,24,2)],'wood');c.flat([Pg((4,-14),(10,-14),(4,-8),(10,-8))],'#4a8078')
    return c
for k,(n,d,p,a) in enumerate((('HEAL','All hearts back',60,['instant_health 1 5']),('SOUP','Not hungry any more',30,['saturation 3 5']),('CLEANSE','No more poison',40,None),('SYRUP','Heals for a minute',90,['regeneration 60 1']),('SHOT','Ten extra hearts',250,['absorption 300 4']),('REST','Heal, eat, be strong',400,['instant_health 1 5','saturation 3 5','resistance 300 0']))):
    x=128+k%2*128;y=39+k//2*57;w=Cv(124,54);w.at(0,0);w.part([rr(0,0,124,54,5)],WH,k=.15,bias=.08);S.I('Card',w,x,y);S.I(n.title(),pic(k),x+3,y+7);S.T(n,x+48,y+7,72,9,IN_,1.1,big=True,shadow=False);S.T(d,x+48,y+18,74,9,DI,.65,shadow=False)
    c_=['console:minecraft:effect clear %player_name% minecraft:'+z for z in('poison','wither','weakness','slowness','blindness')] if a is None else ['console:minecraft:effect give %player_name% minecraft:'+z for z in a];K.B(n.title()+' now',x+48,(y+33)//9*9,68,18,[f'pay:{p}','sound:minecraft:block.brewing_stand.brew;0.6;1.6']+c_,f'${p}',1,'s')
S.save('kaizer_clinic')
