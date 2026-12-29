"""Snack-O-Mat: /snacks, a machine with fifteen boxes. A Real mouse set"""
from lib import *
S=Set('snackomat','snac',15);K=Kit(S,'0c4a3c 147a60 24b890 74ecc0 d0fff0','4a4038 74685c a09486 ccc0b0 f0e8dc',ink='#10201c',dark='p')
CR='#f4fff8';IT_=[('A1','cooked_beef',8,60),('A2','bread',16,40),('A3','cooked_chicken',8,50),('A4','baked_potato',16,45),('A5','cookie',16,30),('B1','apple',8,30),('B2','golden_carrot',8,120),('B3','sweet_berries',16,30),('B4','honey_bottle',2,40),('B5','pumpkin_pie',8,60),('C1','torch',32,40),('C2','arrow',32,50),('C3','firework_rocket',16,90),('C4','name_tag',1,300),('C5','ender_pearl',4,180)]
c=solid(388,216,'#1c2c44')
for x in range(0,388,28):
    for y in range(0,216,28):c.at(x,y);c.flat([Pg((0,0),(27,0),(27,27),(0,27))],'#223650');
c.at(0,0);c.part([rr(10,2,368,212,8)],K.R['p'],k=.06);c.flat([rr(20,33,264,170,3)],'#0c1814');c.flat([rr(22,35,260,166,2)],'#d8f8ec');yy=np.mgrid[:216,:388][0]
for q in range(3):y=84+q*54;c.part([Pg((22,y),(282,y),(282,y+5),(22,y+5))],'steel',k=.6)
for k in range(12):c.at(22+k*30,6);c.flat([E_(2,3,1.5)],'#fff4a0')
c.at(0,0);c.part([rr(292,33,76,72,4)],ramp('1c2420 303c36 48584f 6a7c72'),k=.1);c.flat([rr(297,38,66,30,2)],'#041810');c.part([rr(300,112,60,6,2)],'iron');c.part([rr(296,164,70,36,4)],ramp('1c2420 303c36 48584f 6a7c72'),k=.2);c.flat([rr(301,170,60,24,2)],'#0c1410');c.flat([Pg((301,170),(361,170),(357,176),(305,176))],'#2c3832')
S.page('snacks_home','Snack-O-Mat','snacks',{'sn':'1'},mouse=True);S.I('Machine',c,0,0);S.T('SNACK-O-MAT',24,11,200,14,CR,1.8,big=True)
for k,(cd,it,q,p) in enumerate(IT_):
    x=24+k%5*52;y=36+k//5*54;on=[('{sn}','==',k+1)];f=lambda m:(lambda z:(z.at(0,0),z.flat([rr(1,1,49,48,3)],'#ffffff' if m else '#d8f8ec'),z.flat([rr(1,1,49,48,3)],'#ffe98a') if m==2 else 0,z)[-1])(Cv(51,45))
    S.B('Box '+cd,f(0),f(1),x,y,['sound:minecraft:block.note_block.bit;0.5;%.2f'%(1+k*.05),f'set:sn={k+1}'],vis=[('{sn}','!=',k+1)]);S.I('Box '+cd+' chosen',f(2),x,y,on);S.IT(it,x+12,y+5,28);S.T(cd,x+3,y+36,18,8,'#147a60',.75,big=True,shadow=False);S.T(f'${p}',x+20,y+36,28,8,'#3a5a50',.75,'right',shadow=False)
    S.T(cd,300,42,60,10,'#7cffb8',1.3,'center',True,on,shadow=False);S.T(f'{q} for ${p}',298,57,64,9,'#7cffb8',.85,'center',shadow=False,vis=on);K.B('Buy '+cd,298,72,64,27,['sound:minecraft:block.dispenser.dispense;0.9;1.1',f'buy:minecraft:{it}:{q}:{p}'],'PUSH',1.3,'p',on);S.IT(it,319,171,22,on)
S.T('$%vault_eco_balance_formatted%',292,130,76,10,CR,1.05,'center',True);S.T('in your bag',292,143,76,9,'#c8f4e0',.8,'center');K.B('Close',312,9,60,18,['close'],'CLOSE',.85,'d');S.save('kaizer_snacks')
