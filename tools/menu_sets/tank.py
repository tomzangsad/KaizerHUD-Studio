"""Little Reef: /tank, an aquarium of your own"""
from lib import *
import re as _re
_t=(ROOT/'tools/menu_sets/tide.py').read_text(encoding='utf-8');exec(_t[_t.index('def fish('):_t.index('SEA=ramp')]);exec(_re.search(r'^def coral.*$',_t,_re.M)[0]);exec(_re.search(r'^def weed.*?(?=^def )',_t,_re.M|_re.S)[0])
S=Set('littlereef','tank',0);K=Kit(S,'0c4a6a 1470a0 2ca4dc 74d4ff d4f6ff','5a3018 84481f b46a30 dc9850 f8d49c',ink='#0c2030',dark='p',r=6)
CR,SO='#f4fcff','#9cd0e4';FI=[('MINNOW','minnow',100,5),('CLOWNFISH','clown',400,15),('ANGELFISH','angel',900,30),('PUFFER','puff',2000,60),('RAY','ray',6000,150),('OLD KING','king',20000,400)]
c=solid(W,H,'#ecd8bc')
for x in range(0,W,24):c.at(0,0);c.flat([Pg((x,0),(x+12,0),(x+12,H),(x,H))],'#f4e4cc')
c.at(0,0);c.part([Pg((-5,238),(W+5,238),(W+5,H+5),(-5,H+5))],K.R['s'],k=.15);c.part([rr(8,36,316,206,6)],ramp('1c2830 34464f 566c76 8ca4ac'),k=.06);z=c.flat([rr(14,46,304,188,3)],'#1c8cc0');vgrad_=ramp('5accee 34acd8 1c88bc 14689c 104c7c');yy=np.mgrid[:H,:W][0];i=np.clip((yy-46)/188*5+dither(H,W),0,4).astype(int);c.rgb[z]=vgrad_[i][z];c.flat([Ln(2,(16,50),(316,50))],'#d8f8ff')
for x in(70,170,260):q=c.mask([Pg((x,50),(x+26,50),(x-10,234),(x-60,234))])&z&(dither(H,W)>.05);c.rgb[q]=c.rgb[q]*1.1+6
c.at(0,0);c.part([Sm((6,224),(60,214),(130,222),(200,212),(270,220),(326,212),(326,240),(6,240))],ramp('a87c48 d4a868 f4d498 fff0c8'),k=.3,clip=z,tex=.1)
for a in(('blood',52,1.2),(ramp('7a3a08 c8701c ffa83a ffe08a'),272,1.3),(ramp('5a1a5a 983a98 d86ad0 ffb0f0'),300,.9)):coral(c,a[1],222,a[2],a[0])
for x,h in((28,70),(40,52),(196,60),(208,44),(240,76)):weed(c,x,222,h)
c.at(130,222);c.part([Pg((-20,2),(-20,-22),(-12,-22),(-12,-30),(-4,-30),(-4,-22),(4,-22),(4,-34),(12,-34),(12,-22),(20,-22),(20,2))],'stone',k=.3);c.flat([Sm((-7,2),(-7,-9),(0,-15),(7,-9),(7,2))],'#101820')
S.page('tank_home','Little Reef','tank',{},'#ecd8bc');S.I('Tank',c,0,0);S.T('LITTLE REEF',14,11,240,18,'#7a3c14',2.3,big=True,shadow=False);K.close()
PO=[(60,84,.9),(214,96,1.05),(122,122,1.1),(258,140,1),(90,172,1.15),(190,178,1.25)];N='{saved:tan_n|0}'
for k,(n,f,p,e) in enumerate(FI):
    x,y,s=PO[k];b=Cv(96,70);fish(b,48,36,s,f,1 if k%2 else -1);S.I(n.title(),b,x-48,y-35,[(N,'>=',k+1)],loop='float' if k%2 else 'sway',ms=2600+k*420)
b=Cv(18,40);[(b.at(x,y),b.flat([E_(0,0,r)],'#d8f8ff'),b.flat([E_(0,0,r-1)],'#74c8e8')) for x,y,r in((6,34,2.6),(11,22,3.4),(7,9,2.2))];S.I('Bubbles',b,142,150,loop='float',ms=2000)
S.T('Empty water. Buy the first fish.',14,120,304,10,CR,1.1,'center',vis=[(N,'==',0)])
c=K.f(142,200,'s');S.I('Shop',c,330,40);S.T('FISH SHOP',336,49,130,12,CR,1.4,'center',True)
for k,(n,f,p,e) in enumerate(FI):
    y=68+k*20;S.T(n,340,y+3,70,9,CR,.85,big=True);S.T('swims',400,y+3,64,9,'#c8f08c',.85,'right',vis=[(N,'>=',k+1)]);K.B('Buy '+n.title(),404,y-2,60,18,[f'require:{N} == {k}|&eOne after the other.',f'pay:{p}',f'save:tan_n={k+1}','sound:minecraft:entity.fishing_bobber.splash;0.7;1.3'],f'${p:,}',.88,'p',[(N,'==',k)]);S.T(f'${p:,}',400,y+3,64,9,'#e8c094',.85,'right',vis=[(N,'<',k)])
D1=('{ready:tan_feed}','==','true')
for k in range(1,7):e=sum(z[3] for z in FI[:k]);K.B(f'Feed {k}',340,194,122,36,[f'require:{N} == {k}|&eAsk again.','cooldown:6h@tan_feed|&bThey are full. Again in {cooldown:tan_feed}.','sound:minecraft:entity.generic.splash;0.4;1.6',f'console:eco give %player_name% {e*4}'],f'FEED  +${e*4:,}',1.25,'g',[(N,'==',k),D1],grow=True)
K.off('Full',340,194,122,36,'FULL  {cooldown:tan_feed}',1,[(N,'>=',1),('{ready:tan_feed}','!=','true')]);S.save('kaizer_tank')
