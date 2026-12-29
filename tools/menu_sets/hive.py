"""Honey Hive: /hive, seven cells that fill with honey"""
from lib import *
S=Set('honeyhive','hive',1);K=Kit(S,'7a3e04 b8690a f0a81c ffd458 fff4b0','3c1e0c 643414 945220 c07c3c ecb878',ink='#2a1406',dark='p')
CR,SO,IN_='#fff6d0','#e8b868','#4a2408';HC=ramp('7a3e04 b8690a f0a81c ffd458 fff4b0')
hexa=lambda r,x=0,y=0:Pg(*[(x+r*math.cos(math.radians(60*k-90)),y+r*math.sin(math.radians(60*k-90))) for k in range(6)])
c=solid(W,H,'#6a3408')
for j in range(-1,8):
    for i in range(-1,14):x=i*39+(j%2)*19.5;y=j*34;c.at(x,y);c.part([hexa(21)],ramp('5a2a06 7a3e0a 94520e a8641a'),k=.3,bias=-.05);c.flat([hexa(15)],'#7a3e0a');c.flat([hexa(15,0,1.4)],'#6a3408')
S.page('hive_home','Honey Hive','hive',{},'#6a3408');S.I('Comb',c,0,0);S.T('HONEY HIVE',14,11,220,18,CR,2.3,big=True);K.close()
BEE=['MILLIE','OTTO','ROSA','BRUNO','QUEEN BEE','LOTTE','HUGO'];CT=[(94,82),(166,82),(58,145),(130,145),(202,145),(94,208),(166,208)];MIN=[30,60,120,240,480,60,120];PAY=[40,70,130,240,500,70,130]
def cell(st,hv=0):
    c=Cv(74,84);c.at(37,42);c.part([hexa(41)],HC,k=.25,bias=-.08 if st!='full' else .04);c.flat([hexa(33)],'#4a2408');z=c.flat([hexa(32)],'#5c3010');yy=np.mgrid[:84,:74][0]
    if st in('full','hv'):lv=26;w=z&(yy+np.sin(np.mgrid[:84,:74][1]*.3)*2>lv);c.rgb[w]=HC[2] if st=='full' else HC[3];c.rgb[w&(yy>52)]=HC[2]*.85;c.flat([E_(-12,8,3),E_(9,14,2),E_(4,-2,1.6)],'#fff4b0')
    if st=='low':w=z&(yy+np.sin(np.mgrid[:84,:74][1]*.3)*1.5>60);c.rgb[w]=HC[1]
    return c
def bee(q=0):
    c=Cv(40,34);c.at(20,19);c.part([Sm((-2,-6),(-11,-17),(-15,-8)),Sm((2,-6),(8,-18),(13,-10))],ramp('9cc4d8 c8e4f0 f0fcff'),out=True);m=c.part([('e',0,1,13,9)],HC,k=.8,bias=.08);[c.flat([Pg((x,-10),(x+4,-10),(x+4,12),(x,12))],'#2a1406',clip=m) for x in(-8,0)];c.flat([E_(8,-1,1.8)],'#1a0c04');c.flat([Ln(1.4,(8,-7),(13,-13)),Ln(1.4,(5,-8),(8,-14))],'#2a1406');c.flat([E_(9.6,3,1.6,1)],'#ff9a6a')
    if q:crown(c,4,-9,5,6)
    return c
for k,(x,y) in enumerate(CT):
    cd=f'hive_{k+1}';f=('{ready:%s}'%cd,'==','true');n=('{ready:%s}'%cd,'!=','true');S.B(BEE[k].title(),cell('full'),cell('hv'),x-37,y-42,[f'cooldown:{MIN[k]}m@{cd}|&eThe bees need {{cooldown:{cd}}} more.','save:hive_n+=1','sound:minecraft:block.beehive.drip;1;1.2','sound:minecraft:entity.bee.loop;0.4;1.4',f'console:eco give %player_name% {PAY[k]}'],vis=[f],grow=True);S.I('Filling',cell('low'),x-37,y-42,[n]);S.I('Bee',bee(k==4),x-20,y-26,loop='float',ms=1500+k*230)
    S.T(f'${PAY[k]}',x-30,y+9,60,10,IN_,1.25,'center',True,[f],shadow=False);S.T('{cooldown:%s}'%cd,x-32,y+9,64,9,CR,.85,'center',vis=[n])
c=K.f(196,214,'s');S.I('Board',c,274,42);S.T('BUSY BEES',282,53,180,13,'#ffd458',1.6,'center',True)
for k in range(7):S.T(BEE[k],288,76+k*17,90,9,CR,.95,big=True);S.T(f'${PAY[k]} in '+(f'{MIN[k]} min' if MIN[k]<60 else f'{MIN[k]//60} h'),380,76+k*17,80,9,SO,.85,'right')
S.T('{saved:hive_n|0} cells emptied',282,204,180,10,'#ffd458',1.05,'center',True);S.T('Press a cell when it is full.',282,222,180,9,CR,.9,'center');S.save('kaizer_hive')
