"""Hero Sheet: /hero, everything you did, medals for it, and a day of training against yourself"""
from lib import *
S=Set('herosheet','hero',5)
CREAM,SOFT,INK,GOLD='#f2ead8','#a8b4cc','#10141f','#f4c44a'
STL=ramp('141a28 242e44 3a4866 5c6e92 90a4c4 d0dcee');BLUE=ramp('0c1438 16245c 263c8c 4060c0 7090e8');GO=ramp('4a2a0e 8a5a1c c8902c f0c850 fff0a0');RED=ramp('3a0a14 6b1424 a3202e d84040 ff8a78')
def slab_(w,h,face=None,hv=0,rim=STL):
    """forged plate with a bevel and rivets"""
    c=Cv(w,h);k=4;P=lambda g:Pg((k+g,g),(w-k-g,g),(w-g,k+g),(w-g,h-k-g),(w-k-g,h-g),(k+g,h-g),(g,h-k-g),(g,k+g));c.at(0,0);c.flat([P(0)],INK);z=c.flat([P(1)],rim[2] if not hv else rim[3]);t=z&~np.roll(z,1,0);c.rgb[t]=rim[4];c.rgb[z&~np.roll(z,1,1)]=rim[3];c.rgb[z&~np.roll(z,-1,0)]=rim[0]*1.3;c.flat([P(3)],INK);m=c.flat([P(4)],(face if face is not None else STL)[1] if not hv else (face if face is not None else STL)[2]);yy=np.mgrid[:h,:w][0];f=face if face is not None else STL;l=m&(yy+dither(h,w)*8>h*.6);c.rgb[l]=f[0]*.6+f[1]*.4 if not hv else f[1];return c
def key(w,h,hv,rm):
    c=Cv(w,h);c.at(0,0);c.flat([Pg((3,0),(w-3,0),(w,3),(w,h-3),(w-3,h),(3,h),(0,h-3),(0,3))],INK);c.flat([Pg((3,1),(w-3,1),(w-1,3),(w-1,h-3),(w-3,h-1),(3,h-1),(1,h-3),(1,3))],rm[0]);m=c.flat([Pg((3,1),(w-3,1),(w-1,3),(w-1,h-6),(w-3,h-4),(3,h-4),(1,h-6),(1,3))],rm[2] if not hv else rm[3]);yy=np.mgrid[:h,:w][0];l=m&(yy+dither(h,w)*4>h*.48);c.rgb[l]=rm[1]*.4+rm[2]*.6 if not hv else rm[2];c.rgb[1,4:w-4]=rm[4];return c
GLD=lambda w,h,m=0:key(w,h,m,GO);BLU=lambda w,h,m=0:key(w,h,m,BLUE);GRY=lambda w,h,m=0:key(w,h,m,STL);RDD=lambda w,h,m=0:key(w,h,m,RED)
def BT(n,x,y,w,h,acts,t,sc=1,f=GLD,vis=(),tip='',grow=False):d=f is GLD;return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,'#3a1c08' if d else CREAM,sc,vis,tip,grow,shadow=not d)
def closer(m):c=RDD(24,24,m);cross(c,12,11,CREAM,3.8);return c
def armory(seed,extra=None):
    c=Cv(W,H);bricks(c,ramp('161a26 1e2434 282f42 343d54'),seed,26,13);c.at(0,0);c.part([Pg((-4,238),(W+4,238),(W+4,H+4),(-4,H+4))],'stone',k=.2,bias=-.1);L=[(240,120,280,(.95,1,1.2),.9)]
    if extra:L=extra(c) or L
    light(c,L,(.42,.44,.54),.7);c.at(0,0);c.part([Pg((-4,-4),(W+4,-4),(W+4,31),(-4,31))],STL,k=.15,bias=-.16);c.part([Pg((-4,30),(W+4,30),(W+4,34),(-4,34))],GO,k=1);return c
NAV=[('HERO','hero_home'),('MEDALS','hero_medals'),('TRAINING','hero_train')]
def frame(cur,t):
    S.T(t,10,9,190,16,CREAM,2,big=True)
    for k,(n,p) in enumerate(NAV):
        x=216+k*76
        if k==cur:S.I(n.title()+' tab',GLD(74,24),x,4);S.T(n,x,10,74,9,'#3a1c08',1,'center',True,shadow=False)
        else:BT(n.title()+' tab',x,4,74,24,[CK,'open:'+p],n,1,BLU)
    S.B('Close',closer(0),closer(1),450,4,['close'])
MB,MK,PK_,DE,FI,JU,TR,EN=['%statistic_'+q+'%' for q in('mine_block','mob_kills','player_kills','deaths','fish_caught','jump','traded_with_villager','item_enchanted')]
RK=f'{{calc:floor({MB}/50)+{MK}*2+{FI}*3+{TR}*3+{EN}*5}}'
RANKS=[('RECRUIT',0,'wood'),('SQUIRE',250,ramp('4a2210 80441c b46a34 e0a068')),('KNIGHT',1000,'steel'),('CHAMPION',4000,'gold'),('LEGEND',15000,'violet')]
def crest(c,x,y,s,k):
    c.at(x,y,s);rm=RANKS[k][2]
    if k>1:
        for q in(-1,1):c.part([Sm((q*14,-14),(q*(30+k*2),-24),(q*(26+k*2),-10),(q*(30+k*2),-4),(q*22,2),(q*24,10),(q*12,12))],rm,k=.5)
    c.part([Sm((-20,-22),(0,-27),(20,-22),(19,4),(0,26),(-19,4))],rm,k=.35);c.part([Sm((-14,-17),(0,-21),(14,-17),(13,3),(0,18),(-13,3))],BLUE if k!=4 else RED,k=.3)
    if k>=1:c.part([Ln(3,(-9,10),(9,-12))],'steel');c.part([Ln(3,(9,10),(-9,-12))],'steel');c.part([Ln(3,(-11,3),(-4,9))],GO);c.part([Ln(3,(11,3),(4,9))],GO)
    else:c.part([Ln(3,(0,12),(0,-13))],'steel');c.part([Ln(3,(-7,5),(7,5))],GO)
    if k>=3:crown(c,0,-27,11,11,'#d8383a' if k==3 else '#a35cf0')
# 1 hero
S.page('hero_home','Hero','hero',{},'#10141f')
def ex(c):
    c.at(0,0)
    c.part([Pg((14,34),(176,34),(176,196),(95,228),(14,196))],BLUE,k=.05,bias=.02);c.flat([Ln(1.4,(20,36),(20,192),(95,221),(170,192),(170,36))],'#f0c850')
    for y in range(52,200,28):
        for x in range(36,170,30):c.at(x+(y//28%2)*15,y,.42);x<150 and c.part([Pg((0,-12),(3,-3),(12,0),(3,3),(0,12),(-3,3),(-12,0),(-3,-3))],BLUE,out=False,bias=.2)
    c.at(95,238);c.part([Pg((-56,8),(-50,-4),(50,-4),(56,8))],'stone',k=.4,bias=.1);c.part([Pg((-42,-4),(-38,-14),(38,-14),(42,-4))],'stone',k=.4,bias=.16);torch(c,190,80) ;torch(c,190,80);return [(95,120,150,(1.1,1.1,1.25),1),(190,70,110,(1.3,.95,.55),.9),(380,130,190,(.9,.95,1.15),.7)]
S.I('Armoury',armory(4,ex),0,0);frame(0,'HERO SHEET');S.MODEL(62,82,66,142,angle=-22);S.I('Name plate',slab_(164,26,BLUE,rim=GO),13,240);S.T('%player_name%',18,248,154,11,CREAM,1.4,'center',True)
for k,(n,need,_) in enumerate(RANKS):
    v=[(RK,'>=',need)]+([(RK,'<',RANKS[k+1][1])] if k<4 else []);c=Cv(82,76);crest(c,41,45,1,k);S.I('Crest '+n.lower(),c,208,42,v);S.T(n,204,120,90,11,GOLD,1.25,'center',True,v)
    if k<4:S.T('{bar:%s/%d:12:&6■:&8■}'%(RK,RANKS[k+1][1]),204,136,90,9,CREAM,1,'center',vis=v);S.T(f'{RANKS[k+1][0].title()} at {RANKS[k+1][1]:,}',200,148,98,9,SOFT,.78,'center',vis=v)
    else:S.T('The highest rank.',200,140,98,9,SOFT,.85,'center',vis=v)
S.T(RK+' points',200,160,98,9,CREAM,.95,'center')
S.I('Level plate',slab_(170,64,BLUE,rim=GO),302,42);S.T('LEVEL',314,52,60,9,SOFT,1,big=True);S.T('%player_level%',312,65,70,28,CREAM,3.6,big=True);S.T('PLAYED',392,52,70,9,SOFT,.95,big=True);S.T('%statistic_time_played%',392,65,74,9,CREAM,1);S.T('MONEY',392,79,70,9,SOFT,.95,big=True);S.T('%vault_eco_balance_formatted%',392,91,74,9,GOLD,1)
FACT=[('Monsters',MK,'iron_sword'),('Players',PK_,'crossbow'),('Deaths',DE,'skeleton_skull'),('Blocks',MB,'iron_pickaxe'),('Fish',FI,'fishing_rod'),('Trades',TR,'emerald')]
for k,(n,st,it) in enumerate(FACT):
    x=302+k%2*86;y=110+k//2*42;S.I('Fact',slab_(84,38),x,y);S.IT(it,x+7,y+8,22);S.T(n,x+33,y+8,48,8,SOFT,.8);S.T(st,x+33,y+19,48,12,CREAM,1.3,big=True)
S.I('Fight plate',slab_(268,28,RED,rim=STL),204,238);S.T('MONSTERS PER DEATH',216,248,160,9,CREAM,1,big=True);S.T('{calc:floor(%s/max(%s,1)*10)/10}'%(MK,DE),390,246,70,12,GOLD,1.5,'right',True)
# 2 medals
MED=[('MINER',MB,(100,1000,10000),'blocks','iron_pickaxe'),('HUNTER',MK,(20,200,2000),'monsters','iron_sword'),('FISHER',FI,(5,50,500),'fish','fishing_rod'),('TRADER',TR,(5,50,300),'trades','emerald')]
PAY=(100,750,5000)
S.page('hero_medals','Medals','',{},'#10141f')
def ex(c):
    c.at(0,0)
    for k in range(4):x=10+k*117;c.part([Pg((x,42),(x+109,42),(x+109,262),(x,262))],'wood',k=.05,bias=-.05);c.part([Pg((x+5,47),(x+104,47),(x+104,257),(x+5,257))],BLUE if k%2==0 else RED,k=.06,bias=-.12)
    return [(240,140,320,(1.1,1.05,1.05),1)]
S.I('Cases',armory(9,ex),0,0);frame(1,'MEDALS')
def medal(t,st):
    c=Cv(54,54);rm=[ramp('4a2210 80441c b46a34 e0a068 ffd4a8'),'steel',GO][t] if st!='no' else ramp('10141f 1c2233 2a3248');c.at(27,30)
    c.part([Pg((-9,-29),(9,-29),(9,-14),(-9,-14))],[RED,BLUE,'leaf'][t] if st!='no' else rm);c.part([Pg(*[((19 if q%2 else 15.5)*math.cos(q*math.pi/10),4+(19 if q%2 else 15.5)*math.sin(q*math.pi/10)) for q in range(20)])],rm,k=.3);c.part([E_(0,4,12)],rm,k=.2,bias=-.12)
    if st=='go':e=nd.binary_dilation(c.a)&~c.a;c.rgb[e]=hx('fff0a0');c.a|=e
    return c
for k,(n,st,goal,what,it) in enumerate(MED):
    x=10+k*117;q='{saved:hero_m%d|0}'%(k+1);S.T(n,x+6,54,98,11,CREAM,1.35,'center',True)
    for t in range(3):
        y=68+t*62;got=[(q,'>=',t+1)];go=[(q,'==',t),(st,'>=',goal[t])];wait=[(q,'<=',t),(st,'<',goal[t])];held=[(q,'<',t),(st,'>=',goal[t])]
        S.I('Medal',medal(t,'yes'),x+8,y,got);S.IT(it,x+25,y+24,20,got+[]);S.T('Yours',x+62,y+30,42,9,GOLD,.9,vis=got)
        S.B(f'Take {n.lower()} {t+1}',medal(t,'go'),None,x+8,y,[f'require:{st} >= {goal[t]}|&eNot yet.',f'require:{q} == {t}|&eTake the medal before it first.',f'save:hero_m{k+1}={t+1}','sound:minecraft:ui.toast.challenge_complete;0.5;1.2',f'console:eco give %player_name% {PAY[t]}'],vis=go,grow=True);S.T('TAKE!',x+62,y+22,42,9,'#9af06a',1,big=True,vis=go);S.T(f'${PAY[t]:,}',x+62,y+34,44,9,CREAM,.9,vis=go)
        for v in(wait,held):S.I('Medal to come',medal(t,'no'),x+8,y,v)
        S.T(f'{goal[t]:,}',x+62,y+22,44,9,CREAM,1,big=True,vis=wait);S.T(what,x+62,y+34,44,9,SOFT,.72,vis=wait);S.T('The one',x+62,y+22,44,9,SOFT,.72,vis=held);S.T('above first',x+62,y+33,44,9,SOFT,.66,vis=held)
# 3 training
S.page('hero_train','Training','',{},'#10141f')
def ex(c):
    c.at(92,226);c.part([Pg((-34,14),(-28,2),(28,2),(34,14))],'stone',k=.4);c.part([Ln(7,(0,4),(0,-60))],'wood');c.part([Ln(7,(-42,-78),(42,-78))],'wood');c.part([Sm((-24,-42),(-28,-84),(-14,-100),(14,-100),(28,-84),(24,-42),(0,-34))],ramp('6a4418 a8782c d8a848 f4d484'),k=.6,tex=.14);[c.flat([Ln(1.4,(-24,q),(0,q+5),(24,q))],'#6a4418') for q in(-86,-66,-48)]
    c.part([E_(0,-118,19,20)],ramp('6a4418 a8782c d8a848 f4d484'),k=.7,tex=.14);c.flat([Ln(2,(-9,-124),(-4,-119)),Ln(2,(-4,-124),(-9,-119)),Ln(2,(4,-124),(9,-119)),Ln(2,(9,-124),(4,-119)),Ln(1.6,(-7,-109),(7,-109))],INK);c.part([Sm((-22,-128),(-18,-142),(18,-142),(22,-128))],'steel');c.part([E_(0,-64,14)],'bone',k=.15);c.flat([E_(0,-64,10)],'#d84040');c.flat([E_(0,-64,6)],'#f2ead8');c.flat([E_(0,-64,3)],'#d84040');c.part([Ln(2.6,(4,-66),(34,-88))],'wood');c.part([Pg((30,-90),(40,-96),(38,-84))],'bone')
    torch(c,186,90);return [(92,140,140,(1.15,1.05,1),1),(186,80,120,(1.3,.95,.55),.9),(350,140,180,(.95,1,1.2),.8)]
S.I('Yard',armory(15,ex),0,0);frame(2,'TRAINING')
ON=('{saved:hero_on|0}','==',1);OFF=('{saved:hero_on|0}','==',0);T4=[('Blocks mined',MB,'b',300,'iron_pickaxe'),('Monsters beaten',MK,'k',30,'iron_sword'),('Fish caught',FI,'f',10,'fishing_rod'),('Trades made',TR,'t',10,'emerald')]
S.I('Plan',slab_(268,150),204,42);S.T('SINCE YOU STARTED',214,51,248,11,CREAM,1.3,'center',True)
D=lambda st,key_:'{calc:%s-{saved:hero_%s|0}}'%(st,key_)
for k,(n,st,ky,goal,it) in enumerate(T4):
    y=68+k*29;S.I('Line',slab_(248,27,BLUE),214,y);S.IT(it,221,y+4,18);S.T(n,246,y+10,100,9,CREAM,.95);S.T(D(st,ky)+f' / {goal}',350,y+9,104,11,GOLD,1.15,'right',True,[ON]);S.T(f'goal {goal}',350,y+10,104,9,SOFT,.9,'right',vis=[OFF])
OKS='{calc:'+'+'.join('min(1,floor(max(%s-{saved:hero_%s|0},0)/%d))'%(st,ky,goal) for n,st,ky,goal,it in T4)+'}'
S.I('Result',slab_(268,66),204,196);S.T(OKS+' of 4 goals',214,205,128,12,CREAM,1.35,big=True,vis=[ON]);S.T('Two goals bring $500, all four $2,000.',214,222,130,9,SOFT,.62,vis=[ON]);S.T('Four small goals, new every day.',214,206,250,9,CREAM,.95,'center',vis=[OFF])
RE=('{ready:hero_day}','==','true');NR=('{ready:hero_day}','!=','true');base=['save:hero_on=0','sound:minecraft:ui.toast.challenge_complete;0.6;1.1']
BT('Start',240,220,196,34,['cooldown:20h@hero_day|&eYour next training: {cooldown:hero_day}']+[f'save:hero_{ky}={st}' for n,st,ky,goal,it in T4]+['save:hero_on=1','sound:minecraft:item.armor.equip_iron;0.9;1'],'START THE TRAINING',1.35,GLD,[OFF,RE],grow=True);S.I('Rest',GRY(196,34),240,220,[OFF,NR]);S.T('Next training in {cooldown:hero_day}',242,232,192,9,SOFT,.9,'center',vis=[OFF,NR])
BT('Take 500',352,204,110,26,['require:{saved:hero_on|0} == 1|&eStart first.',f'require:{OKS} >= 2|&eReach two goals first.']+base+['console:eco give %player_name% 500'],'TAKE $500',1.1,BLU,[ON,(OKS,'>=',2),(OKS,'<',4)]);BT('Take 2000',352,204,110,50,['require:{saved:hero_on|0} == 1|&eStart first.',f'require:{OKS} >= 4|&eReach all four goals first.']+base+['console:eco give %player_name% 2000'],'TAKE $2,000',1.3,GLD,[ON,(OKS,'>=',4)],grow=True);S.T('Go on!',352,214,110,12,SOFT,1.2,'center',True,[ON,(OKS,'<',2)]);S.T('or go on for more',352,236,110,9,SOFT,.8,'center',vis=[ON,(OKS,'>=',2),(OKS,'<',4)])
S.T('{bar:%s/4:16:&6■:&8■}'%OKS,214,236,130,9,CREAM,1,vis=[ON])
S.save('kaizer_hero')
