"""Harvest Market: /harvest, sell crops, buy seeds and animals. A Real mouse set"""
from lib import *
S=Set('harvestmarket','harv',4)
CREAM,INK,DIM='#fff6dc','#3a2412','#7c5c38'
WD=ramp('4a2812 7a4a22 a86e36 cc9450 eebe7a');GR=ramp('24601e 3c8a2c 62b63e 96da5c d0f490');RD=ramp('6a141a a3242a d84038 ff7a5c ffc0a0');PAP=ramp('d0a868 e4c48c f6e0b0 fff0cc fffae4')
def key(w,h,m,rm):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,4)],INK);c.flat([rr(1,1,w-2,h-2,3)],rm[0]);q=c.flat([rr(1,1,w-2,h-5,3)],rm[2] if not m else rm[3]);yy=np.mgrid[:h,:w][0];l=q&(yy+dither(h,w)*4>h*.5);c.rgb[l]=rm[1]*.35+rm[2]*.65 if not m else rm[2];c.rgb[1,4:w-4]=rm[4];return c
GN=lambda w,h,m=0:key(w,h,m,GR);TN=lambda w,h,m=0:key(w,h,m,ramp('8a5a2c c08c48 ecc07c fcdca0 fff2d0'));RED=lambda w,h,m=0:key(w,h,m,RD);YL=lambda w,h,m=0:key(w,h,m,ramp('8a5210 c8841c ffc23c ffdc70 fff4b8'))
def BT(n,x,y,w,h,a,t,sc=1,f=GN,vis=(),tip=''):d=f in(TN,YL);return S.B(n,f(w,h),f(w,h,1),x,y,a,t,INK if d else CREAM,sc,vis,tip,shadow=not d)
def crate(w,h,hv=0):
    c=Cv(w,h);c.at(0,0);c.part([rr(0,0,w,h,3)],WD,k=.1,bias=.1 if hv else 0);[c.flat([Ln(1,(3,y),(w-4,y))],WD[1]) for y in range(12,h-4,11)];z=c.flat([rr(5,5,w-10,h-10,2)],PAP[3]);yy=np.mgrid[:h,:w][0];l=z&(yy+dither(h,w)*5>h*.7);c.rgb[l]=PAP[2];[c.flat([E_(a,b,1.1)],INK) for a in(3.4,w-3.4) for b in(3.4,h-3.4)];return c
NAV=[('harvest_home','SELL'),('harvest_seeds','SEEDS'),('harvest_animals','ANIMALS'),('harvest_goals','GOALS')]
def frame(cur,extra=None):
    c=Cv(388,216);c.at(0,0);c.a[:]=True;vgrad(c,ramp('6ac0f0 94d6f8 c4ecfc'),0,60,1);c.at(0,0)
    c.part([Sm((-10,52),(60,38),(140,50),(230,36),(320,50),(400,40),(400,90),(-10,90))],GR,k=.3,out=False)
    for y in range(50,216,14):c.flat([Pg((0,y),(388,y),(388,y+7),(0,y+7))],'#8a5a30');c.flat([Pg((0,y+7),(388,y+7),(388,y+14),(0,y+14))],'#74481f')
    for x in range(8,388,15):
        for y in(56,):c.at(x,y);c.part([Ln(1.6,(0,2),(0,-8)),Ln(1.4,(0,-3),(-3,-7)),Ln(1.4,(0,-3),(3,-7))],GR,out=False);c.flat([E_(0,-10,1.6,2.4)],'#ffd85a')
    # stall: striped awning
    c.at(0,0);c.part([Pg((4,66),(384,66),(384,214),(4,214))],WD,k=.04,bias=-.08)
    for k in range(16):x=2+k*24;c.at(x,34);c.part([Sm((0,0),(24,0),(24,24),(12,31),(0,24))],RD if k%2==0 else PAP,k=.5,bias=.06)
    if extra:extra(c)
    S.I('Stall',c,0,0)
    for k,(p,n) in enumerate(NAV):
        x=6+k*78
        if k==cur:S.I(n.title()+' tab',YL(76,27),x,3);S.T(n,x,10,76,10,INK,1.1,'center',True,shadow=False)
        else:BT(n.title()+' tab',x,0,76,27,[CK,'open:'+p],n,1.05,GN)
    BT('Close',322,0,62,27,['close'],'CLOSE',1,RED)
def grid(items,fn,cols=4,w=92,h=68):
    for k,i in enumerate(items):x=8+k%cols*(w+1);y=69+k//cols*(h+4);S.I('Crate',crate(w,h),x,y);fn(x,y,*i)
# 1 sell
S.page('harvest_home','Harvest Market','harvest',{},mouse=True);frame(0)
def f(x,y,it,n,p):S.IT(it,x+9,y+8,24);S.T(n.upper(),x+37,y+10,50,9,INK,.8,big=True,shadow=False);S.T(f'${p}',x+37,y+21,50,9,'#2a7a28',1.05,big=True,shadow=False);r=(y+39+4)//9*9;BT('Sell 64 '+n,x+8,r,34,18,[OK,f'sell:minecraft:{it}:64:{p*64}'],'64',.9,TN,tip=f'&f64 {n.lower()} for ${p*64}');BT('Sell all '+n,x+44,r,40,18,[OK,f'sell:minecraft:{it}:all:{p}'],'ALL',.95)
grid([('wheat','Wheat',3),('carrot','Carrots',2),('potato','Potatoes',2),('beetroot','Beets',3),('melon_slice','Melon',1),('pumpkin','Pumpkin',5),('sugar_cane','Cane',3),('honey_bottle','Honey',12)],f)
# 2 seeds
S.page('harvest_seeds','Seeds','',{},mouse=True);frame(1)
def f(x,y,it,n,q,p):S.IT(it,x+9,y+8,24);S.T(n.upper(),x+37,y+10,50,9,INK,.8,big=True,shadow=False);S.T(f'x{q}',x+37,y+21,50,9,DIM,1,shadow=False);BT('Buy '+n,x+8,(y+43)//9*9,76,18,['sound:minecraft:item.crop.plant;0.9;1',f'buy:minecraft:{it}:{q}:{p}'],f'${p}',1)
grid([('wheat_seeds','Wheat',16,30),('beetroot_seeds','Beets',16,40),('pumpkin_seeds','Pumpkin',4,60),('melon_seeds','Melon',4,60),('oak_sapling','Oak',4,40),('cherry_sapling','Cherry',4,120),('bone_meal','Meal',32,130),('water_bucket','Water',1,50)],f)
# 3 animals
S.page('harvest_animals','Animals','',{},mouse=True);frame(2)
grid([('cow_spawn_egg','Cow',1,900),('sheep_spawn_egg','Sheep',1,700),('pig_spawn_egg','Pig',1,700),('chicken_spawn_egg','Chicken',1,400),('bee_spawn_egg','Bee',1,1500),('horse_spawn_egg','Horse',1,3000),('hay_block','Hay',8,90),('lead','Lead',2,60)],f)
# 4 goals
BR='%statistic_animals_bred%'
def ex(c):
    c.at(74,206);c.part([Pg((-50,2),(50,2),(50,-52),(0,-88),(-50,-52))],RD,k=.12);c.part([Pg((-58,-50),(0,-94),(58,-50),(54,-44),(0,-85),(-54,-44))],PAP,k=.6);c.part([Pg((-22,2),(-22,-36),(22,-36),(22,2))],RD,k=.1,bias=-.15);c.flat([Ln(3,(-20,0),(20,-34)),Ln(3,(20,0),(-20,-34)),Ln(3,(-22,-36),(22,-36)),Ln(3,(-22,0),(-22,-36)),Ln(3,(22,0),(22,-36))],'#fff0cc');c.part([rr(-9,-68,18,18,2)],PAP);c.flat([rr(-6,-65,12,12,1)],INK)
S.page('harvest_goals','Goals','',{},mouse=True);frame(3,ex)
S.I('Sign',crate(232,142),148,69);S.T('RAISE A HERD',156,78,216,12,INK,1.4,'center',True,shadow=False);S.T(BR+' animals bred',156,93,216,9,DIM,.95,'center',shadow=False)
A='{saved:harv_g|0}'
for k,(g,p,it) in enumerate(((10,200,'wheat'),(50,800,'carrot'),(200,2500,'golden_carrot'),(1000,10000,'golden_apple'))):
    y=105+k*27;S.IT(it,158,y+1,18);S.T(f'{g:,} animals',182,y+6,70,9,INK,.9,shadow=False);r=(y+4)//9*9;S.T('Done',290,r+5,82,9,'#2a7a28',1,'center',shadow=False,vis=[(A,'>=',k+1)]);S.T('{bar:%s/%d:10:&2■:&7■}'%(BR,g),290,r+5,82,9,DIM,.95,'center',vis=[(A,'<=',k),(BR,'<',g)],shadow=False);S.T('The one above first',282,r+5,92,9,DIM,.65,'center',shadow=False,vis=[(A,'<',k),(BR,'>=',g)])
    BT(f'Take goal {k+1}',290,r,82,18,[f'require:{BR} >= {g}|&eNot yet.',f'require:{A} == {k}|&eOne after the other.',f'save:harv_g={k+1}','sound:minecraft:entity.player.levelup;0.6;1.3',f'console:eco give %player_name% {p}'],f'TAKE ${p:,}',.9,GN,[(A,'==',k),(BR,'>=',g)])
S.save('kaizer_harvest')
