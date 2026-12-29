"""Moonlight Piano: /piano, keys that really play. A Real mouse set"""
from lib import *
S=Set('moonpiano','pian',15);K=Kit(S,'6a4a0c a0741a dca838 fcd878 fff4c4','281a3c 40305c 60508a 8c7cb8 c4b8e0',ink='#1a1024',dark='p')
CR,SO='#f8f0ff','#b0a0d0'
def wk(m):c=Cv(26,90);c.at(0,0);c.flat([rr(0,0,26,90,3)],'#1a1024');c.flat([rr(1,0,24,88,2)],'#b8b0c4');c.flat([rr(1,0,24,83 if not m else 87,2)],'#fffcf4' if not m else '#ffe9a8');c.flat([Pg((1,0),(4,0),(4,82),(1,82))],'#e4dce8' if not m else '#fcd878');return c
def bk_(m):c=Cv(17,54);c.at(0,0);c.flat([rr(0,0,17,54,2)],'#0a0610');c.flat([rr(1,0,15,52,2)],'#2c2238');c.flat([rr(3,0,11,46 if not m else 49,2)],'#443654' if not m else '#a0741a');c.flat([Ln(1.4,(5,3),(5,42 if not m else 45))],'#7c6c94' if not m else '#fcd878');return c
c=solid(388,216,'#140e28');vgrad(c,ramp('100c24 1c1640 30265c 483a78'),0,108,1.2);r=np.random.RandomState(9);[c.rgb.__setitem__((r.randint(0,80),r.randint(0,388)),hx('ffffff')*r.uniform(.5,1)) for _ in range(90)]
c.at(330,54);c.part([E_(0,0,20)],ramp('b8b48c dcd8b0 f4f0d0 fffdf0'),k=.3,out=False);c.at(0,0);c.part([Sm((-10,100),(50,80),(130,92),(220,76),(320,92),(400,82),(400,120),(-10,120))],ramp('120e28 1c1638 282048'),out=False,k=.3)
WD=ramp('1c0c14 341824 50283a 744058 a0647c');c.part([rr(-4,86,396,140,6)],WD,k=.06);c.part([rr(4,92,380,10,3)],WD,k=.5,bias=.1);c.flat([rr(8,108,372,100,2)],'#0a0610')
S.page('piano_home','Moonlight Piano','piano',{'pi_i':'harp','pi_o':'0'},mouse=True);S.I('Piano',c,0,0);S.T('MOONLIGHT PIANO',12,12,240,16,CR,2,big=True);K.B('Close',318,9,60,18,['close'],'CLOSE',.85,'d')
W_=[0,2,4,5,7,9,11,12,14,16,17,19,21,23];BL=[(1,0),(3,1),(6,3),(8,4),(10,5),(13,7),(15,8),(18,10),(20,11),(22,12)];pit=lambda s:round(2**((s-12)/12),3)
play=lambda s:['console:minecraft:execute at %player_name% run minecraft:playsound minecraft:block.note_block.{pi_i} record %player_name% ~ ~ ~ 1 '+str(pit(s))]
for k,s in enumerate(W_):S.B('Key '+'CDEFGAB'[k%7]+str(1+k//7),wk(0),wk(1),12+k*26,108+9-9+9-9,play(s));S.T('CDEFGAB'[k%7],12+k*26,186-2,26,9,'#8c7ca8',.85,'center',True,shadow=False)
for s,k in BL:S.B(f'Black key {s}',bk_(0),bk_(1),12+k*26+18,108,play(s))
for k,(v,n) in enumerate((('harp','PIANO'),('bell','BELL'),('flute','FLUTE'),('guitar','GUITAR'),('chime','CHIME'),('bit','GAME'))):
    x=12+k*49;on=[('{pi_i}','==',v)];K.B(n.title(),x,54,47,27,[f'set:pi_i={v}',f'sound:minecraft:block.note_block.{v};1;1'],n,.75,'s',[('{pi_i}','!=',v)]);S.I(n.title()+' chosen',K.f(47,27,'p'),x,54,on);S.T(n,x,62,47,9,K.ink,.75,'center',True,on,shadow=False)
S.T('Only you hear it.',12,34,200,9,SO,.95);S.save('kaizer_piano')
