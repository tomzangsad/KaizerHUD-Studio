"""Season Express: /express, a season pass as a train. One wagon is one reward"""
from lib import *
S=Set('seasonline','rail',11)
CREAM,SOFT,INK,GOLD='#fff0cf','#d8c4a8','#2c1410','#ffce4a'
MAR=ramp('2a0a12 541422 8a2434 b84048 dc6a60');BRS=ramp('4a2a0e 8a5a1c c8902c f0c850 fff0a0');NAVY=ramp('0e1a34 1a2e58 2c4a84 4a72b4 86aee0');SNOW=ramp('8aa8c8 bcd4e8 e4f0fa ffffff')
def plate_(w,h,rm,hv=0,rim=BRS):
    """enamelled train plate with a brass edge"""
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,4)],INK);c.flat([rr(1,1,w-2,h-2,3)],rim[2 if not hv else 3]);c.flat([rr(1,h-4,w-2,3,1)],rim[1]);c.flat([rr(3,2,w-6,h-6,2)],INK);m=c.flat([rr(4,3,w-8,h-8,2)],rm[2] if not hv else rm[3]);yy=np.mgrid[:h,:w][0];l=m&(yy+dither(h,w)*5>h*.5);c.rgb[l]=rm[1] if not hv else rm[2];t=m&~np.roll(m,1,0);c.rgb[t]=rm[3] if not hv else rm[4 if len(rm)>4 else 3];return c
RED=lambda w,h,m=0:plate_(w,h,MAR,m);BLU=lambda w,h,m=0:plate_(w,h,NAVY,m);DRK=lambda w,h,m=0:plate_(w,h,ramp('1c1418 2c2228 3c3038 544650 746470'),m,ramp('2a2024 4a3c40 6a5a5c 8a787a'))
def GLD(w,h,m=0):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,4)],INK);c.flat([rr(1,1,w-2,h-2,3)],BRS[1]);q=c.flat([rr(1,1,w-2,h-5,3)],BRS[3] if not m else '#ffdc74');yy=np.mgrid[:h,:w][0];l=q&(yy+dither(h,w)*5>h*.5);c.rgb[l]=BRS[2]*1.1 if not m else BRS[3];c.rgb[1,4:w-4]=BRS[4];return c
def BT(n,x,y,w,h,acts,t,sc=1,f=RED,vis=(),tip='',grow=False):d=f is GLD;return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,INK if d else CREAM,sc,vis,tip,grow,shadow=not d)
def closer(m):c=RED(24,24,m);cross(c,12,11,CREAM,3.8);return c
def pine(c,x,y,s,snow=True):
    c.at(x,y,s);c.part([Pg((-2,1),(-2,-5),(2,-5),(2,1))],'wood')
    for k,(w,h) in enumerate(((12,-4),(9.5,-12),(6.5,-20))):c.part([Pg((-w,h),(0,h-13),(w,h))],ramp('123a34 1c5a48 2f7a58 58a474'));snow and c.flat([Pg((-w*.5,h-6),(0,h-13),(w*.5,h-6),(w*.2,h-5),(0,h-7),(-w*.25,h-5))],'#f4faff')
def land_(c,seed,gy,stars=True):
    """a snowy evening"""
    vgrad(c,ramp('1c1c4a 38306e 6a4488 a85a88 e08078 ffb47c'),0,gy-8,1.2);r=np.random.RandomState(seed);w=c.w
    for _ in range(40):y,x=r.randint(0,gy//2),r.randint(0,w);c.rgb[y,x]=hx('fff0e0')*r.uniform(.6,1)
    c.at(0,0)
    for k in range(-1,w//90+2):x=k*90+r.randint(-15,15);h=r.randint(34,62);c.part([Pg((x-62,gy),(x-6,gy-h),(x+8,gy-h+6),(x+66,gy))],ramp('3a3468 544c88 7468a8 9c90c8'),out=False,k=.6);c.flat([Pg((x-24,gy-h*.68),(x-6,gy-h),(x+8,gy-h+6),(x+26,gy-h*.68),(x+12,gy-h*.76),(x+2,gy-h*.62),(x-10,gy-h*.78))],'#ece4fa')
    c.part([Sm(*[(x,gy-6+5*math.sin(x*.05+seed)) for x in range(-10,w+20,24)],(w+20,c.h+10),(-10,c.h+10))],SNOW,k=.2,out=False)
    for x in sorted(r.randint(0,w,w//34)):pine(c,x,gy+r.randint(-2,5),r.uniform(.6,1))
def rail(c,y):
    c.at(0,0);c.flat([Pg((0,y+2),(c.w,y+2),(c.w,y+12),(0,y+12))],'#5a4a58')
    for x in range(-4,c.w,11):c.part([Pg((x,y+3),(x+6,y+3),(x+5,y+9),(x-1,y+9))],'wood',k=.4)
    c.part([Pg((0,y),(c.w,y),(c.w,y+3),(0,y+3))],'steel',k=.6)
def wheel(c,x,y,r):c.at(x,y);c.part([E_(0,0,r)],'iron',k=.4);c.part([E_(0,0,r-2.4)],MAR,k=.4);[c.flat([Ln(1.2,(0,0),((r-2.6)*math.cos(a),(r-2.6)*math.sin(a)))],INK) for a in np.arange(0,6.2,1.047)];c.part([E_(0,0,1.8)],'gold')
def engine(c,x,y,s=1):
    """front end at the right"""
    c.at(x,y,s);c.part([Pg((-58,-8),(56,-8),(56,-14),(-58,-14))],'iron');c.part([Pg((-60,-14),(-60,-62),(-24,-62),(-24,-14))],MAR,k=.2);c.part([Pg((-66,-62),(-62,-70),(-22,-70),(-18,-62))],'iron');c.flat([rr(-54,-55,24,18,2)],INK);c.flat([rr(-52,-53,20,14,1)],'#ffd77a',1);c.flat([Ln(1,(-42,-53),(-42,-39))],INK)
    c.part([Pg((-24,-44),(40,-44),(40,-14),(-24,-14))],MAR,k=.9);[c.part([Pg((q,-45),(q+4,-45),(q+4,-13),(q,-13))],BRS) for q in(-14,8,30)];c.part([E_(42,-29,7,15.5)],'iron')
    c.part([Pg((24,-44),(21,-62),(37,-62),(34,-44))],'iron');c.part([Pg((18,-61),(40,-61),(38,-67),(20,-67))],BRS);c.part([Sm((-8,-44),(-8,-53),(0,-57),(8,-53),(8,-44))],BRS);c.part([rr(45,-40,8,10,2)],BRS);c.flat([E_(50,-35,3)],'#fff4b8',1)
    c.part([Pg((52,-14),(70,1),(52,1))],BRS);[wheel(c,x+q*s,y-7*s,9*s if q>-30 else 10*s) for q in(-46,-18,6,28)];c.at(x,y,s);c.part([Ln(3,(-18,-6),(28,-6))],'steel')
def smoke(c,x,y,n=6,s=1):
    for k in range(n):c.at(x-k*17*s,y-k*7*s-4*math.sin(k),s*(.55+k*.13));c.part([E_(-7,2,8),E_(3,-4,10),E_(10,3,7)],ramp('a890b0 ccb8cc e8dce4 fff8f4'),out=False,bias=.08)
# season XP = things done since the player got on
SUM='floor(%statistic_mine_block%/20)+%statistic_mob_kills%*3+%statistic_fish_caught%*8+%statistic_animals_bred%*5+%statistic_traded_with_villager%*6'
XP='{calc:max(0,'+SUM+'-{saved:rail_b|0})}';LV='{calc:min(10,floor(max(0,'+SUM+'-{saved:rail_b|0})/200))}';IN_='{calc:max(0,'+SUM+'-{saved:rail_b|0})-200*floor(max(0,'+SUM+'-{saved:rail_b|0})/200)}'
ON=('{saved:rail_s|0}','==','{rail_season}');OFF=('{saved:rail_s|0}','!=','{rail_season}');A='{saved:rail_a|0}';G='{saved:rail_g|0}';GO_=('{saved:rail_gold|0}','==',1);NG=('{saved:rail_gold|0}','!=',1)
FREE=[('bread',16,'16 bread'),(None,250,'$250'),('iron_ingot',8,'8 iron'),('ender_pearl',4,'4 pearls'),(None,750,'$750'),('golden_carrot',16,'16 carrots'),('experience_bottle',16,'16 XP'),('diamond',2,'2 diamonds'),(None,2000,'$2,000'),('netherite_scrap',1,'Netherite')]
GOLDR=[('golden_apple',2,'2 apples'),('diamond',2,'2 diamonds'),(None,1500,'$1,500'),('firework_rocket',32,'32 rockets'),('totem_of_undying',1,'Totem'),(None,4000,'$4,000'),('diamond_block',1,'Diamond'),('shulker_shell',2,'2 shells'),('enchanted_golden_apple',1,'God apple'),('elytra',1,'Elytra')]
V={'rail_season':'1','rail_name':'WINTER LINE','rail_end':'2027-03-31','rail_price':'25000','rail_first':'1'}
# 1 the train: five wagons at a time
S.page('season_home','Season Express','express',V,'#1c1c4a');c=Cv(W,H);land_(c,3,120);rail(c,205);c.at(0,0);c.part([Pg((-3,220),(W+3,220),(W+3,H+3),(-3,H+3))],'wood',k=.08,bias=-.12)
for y in range(228,H,12):c.flat([Ln(1,(0,y),(W,y))],'#24120e')
smoke(c,388,96,7,.9);engine(c,436,204,1.02);S.I('Winter evening',c,0,0)
S.T('{rail_name}',12,10,230,18,CREAM,2.3,big=True);S.T('Last stop in {countdown:{rail_end}}',13,32,200,9,'#ffd9b8',.95)
def wagon(gold,st):
    c=Cv(72,98);c.at(36,96);rm=BRS if gold else [MAR,NAVY][0] if not gold else BRS;rm=ramp('5a3a10 9a6a1c d8a030 f4cc58 ffeea0') if gold else NAVY
    if st=='off':rm=ramp('2c2838 443e54 5e5870 7c748c')
    c.part([Pg((-34,-12),(-34,-70),(34,-70),(34,-12))],rm,k=.08);c.part([Pg((-37,-70),(-31,-79),(31,-79),(37,-70))],'iron',k=.6);c.flat([rr(-28,-63,56,33,3)],INK);c.flat([rr(-26,-61,52,29,2)],{'got':'#3a5a3a','go':'#ffd77a','off':'#1a1826','wait':'#24365e' if not gold else '#5a3c14'}[st]);c.flat([rr(-28,-27,56,11,2)],INK);c.flat([rr(-27,-26,54,9,1)],rm[0]);c.part([Pg((-36,-9),(36,-9),(36,-13),(-36,-13))],'iron')
    for q in(-22,22):wheel(c,36+q,89,7);
    c.at(36,96)
    if st=='go':e=nd.binary_dilation(c.a)&~c.a;c.rgb[e]=hx('ffe28a');c.a|=e
    return c
for t in range(10):
    x=6+(t%5)*73;half=[('{rail_first}','==',1 if t<5 else 6)]
    for row,(R_,cnt,y) in enumerate(((GOLDR,G,46),(FREE,A,112))):
        gold=row==0;q=f'{cnt}';it,n,nm=R_[t];need=t+1;base=half+[ON]+([GO_] if gold else [])
        got=base+[(q,'>=',need)];go=base+[(q,'==',t),(LV,'>=',need)];wait=[(q,'<',need),(LV,'<',need)];held=base+[(q,'<',t),(LV,'>=',need)]
        S.I('Emptied',wagon(gold,'got'),x,y,got);give=f'console:eco give %player_name% {n}' if it is None else f'console:minecraft:give %player_name% minecraft:{it} {n}'
        acts=[f'require:{{saved:rail_s|0}} == {{rail_season}}|&eGet on the train first.']+([f'require:{{saved:rail_gold|0}} == 1|&eYou need the gold ticket.'] if gold else [])+[f'require:{q} == {t}|&eTake the wagon before it first.',f'require:{LV} >= {need}|&cNot there yet.',f'save:rail_{"g" if gold else "a"}={need}','sound:minecraft:block.bell.use;0.7;1.3',give]
        S.B(f'Take {"gold" if gold else "free"} {need}',wagon(gold,'go'),None,x,y,acts,vis=go,grow=True)
        S.I('On the way',wagon(gold,'wait'),x,y,half+wait+([ON] if not gold else [ON,GO_]));S.I('One wagon first',wagon(gold,'wait'),x,y,held)
        if gold:S.I('Gold wagon',wagon(1,'off'),x,y,half+[ON,NG])
        S.I('Not on board',wagon(gold,'off'),x,y,half+[OFF])
        if it:S.IT(it,x+23,y+36,26,half)
        else:
            b=Cv(26,26);
            for z,(a_,b_) in enumerate(((8,20),(17,21),(12,15))):b.at(a_,b_);b.part([E_(0,0,7,4)],'gold',k=.5);b.flat([E_(0,-.5,3.6,1.6)],'#c98322')
            S.I('Coins',b,x+23,y+34,half)
        S.T(nm,x+4,y+71,64,8,CREAM,.72,'center',vis=half);ck=Cv(16,14);ck.at(8,7);ck.flat([Ln(3.4,(-5,0),(-1.5,4),(5.5,-4))],INK);ck.flat([Ln(2,(-5,0),(-1.5,4),(5.5,-4))],'#9af06a');S.I('Taken',ck,x+46,y+34,got)
    S.T(str(t+1),x+26,y+90,20,8,'#ffffff',.9,'center',True,half)
ar=[];
for d in(0,1):
    for m in(0,1):c=RED(26,30,m);c.at(13,14);c.flat([Ln(2.6,(3,-6),(-3,0),(3,6)) if d==0 else Ln(2.6,(-3,-6),(3,0),(-3,6))],CREAM);ar.append(c)
S.B('Wagons 1 to 5',ar[0],ar[1],372,118,[CK,'set:rail_first=1'],vis=[('{rail_first}','==',6)],tip='&fWagons 1 to 5');S.B('Wagons 6 to 10',ar[2],ar[3],372,118,[CK,'set:rail_first=6'],vis=[('{rail_first}','==',1)],tip='&fWagons 6 to 10')
S.I('Level plate',GLD(48,42),10,224,[ON]);S.T(LV,12,229,44,18,INK,2,'center',True,[ON],shadow=False);S.T('LEVEL',12,250,44,8,'#6a4010',.8,'center',True,[ON],shadow=False)
S.T('{bar:%s/200:20:&6■:&8■}'%IN_,66,230,140,9,CREAM,1,vis=[ON,(LV,'<',10)]);S.T(IN_+' of 200 XP',66,244,140,9,CREAM,.95,vis=[ON,(LV,'<',10)]);S.T('You reached the last stop!',66,238,150,9,GOLD,1,vis=[ON,(LV,'>=',10)])
BT('XP list',216,224,112,42,[CK,'open:season_xp'],'HOW TO GET XP',1,BLU)
BT('Gold ticket',334,224,138,42,[CK,'open:season_gold'],'GOLD TICKET',1.25,GLD,[ON,NG],grow=True);S.I('Gold plate',plate_(138,42,ramp('3a2408 6a4412 9a6a1c c8902c')),334,224,[ON,GO_]);S.T('GOLD TICKET ACTIVE',338,240,130,9,GOLD,1.05,'center',True,[ON,GO_])
S.T('Get on: from now on everything you do counts.',12,238,200,9,CREAM,.75,vis=[OFF])
BT('Get on',334,224,138,42,['require:{saved:rail_s|0} != {rail_season}|&eYou are on the train.','save:rail_b={calc:'+SUM+'}','save:rail_a=0','save:rail_g=0','save:rail_gold=0','save:rail_s={rail_season}','sound:minecraft:block.bell.use;0.9;0.8'],'GET ON',1.7,GLD,[OFF],grow=True)
S.B('Close',closer(0),closer(1),450,6,['close'])
# 2 XP: the dining car, five windows
S.page('season_xp','How to get XP','',{},'#2a0a12');c=Cv(W,H);c.at(0,0);c.part([Pg((-4,-4),(W+4,-4),(W+4,H+4),(-4,H+4))],MAR,k=.05,bias=-.14)
c.part([Pg((-4,-4),(W+4,-4),(W+4,33),(-4,33))],'wood',k=.2,bias=-.05);c.part([Pg((-4,32),(W+4,32),(W+4,37),(-4,37))],BRS,k=1);c.part([Pg((-4,214),(W+4,214),(W+4,H+4),(-4,H+4))],'wood',k=.12,bias=-.05);c.part([Pg((-4,210),(W+4,210),(W+4,215),(-4,215))],BRS,k=1)
JOB=[('MINE','20 blocks','1 XP','iron_pickaxe'),('FIGHT','1 monster','3 XP','iron_sword'),('FISH','1 catch','8 XP','fishing_rod'),('BREED','2 animals','5 XP','wheat'),('TRADE','1 trade','6 XP','emerald')]
for k in range(5):
    x=11+k*93;c.at(0,0);c.part([rr(x,46,86,96,10)],BRS,k=.12);v=Cv(74,84);land_(v,k*7+1,52);z=c.mask([rr(x+6,52,74,84,7)]);t=np.zeros_like(c.rgb);t[52:136,x+6:x+80]=v.rgb;c.rgb[z]=t[z];r_=z&~nd.binary_erosion(z);c.rgb[r_]=hx(INK)
    c.at(x+43,176);c.part([Pg((-34,-26),(34,-26),(40,-20),(-40,-20))],ramp('b8a890 d8ccb4 f4ecd8 ffffff'),k=.5);c.part([Pg((-36,-20),(36,-20),(32,26),(-32,26))],ramp('8a2434 b84048 dc6a60'),k=.1,bias=-.1)
S.I('Dining car',c,0,0)
def bk(m):c=GLD(24,24,m);arrowl(c,11.5,11,INK);return c
S.B('Back',bk(0),bk(1),6,5,[CK,'open:season_home']);S.T('HOW TO GET XP',38,9,220,16,CREAM,2,big=True);S.B('Close',closer(0),closer(1),450,5,['close'])
for k,(n,a,b,it) in enumerate(JOB):
    x=11+k*93;S.IT(it,x+21,72,44,loop='float',ms=3000+k*300);S.T(n,x+3,161,80,10,CREAM,1.2,'center',True);S.T(a,x+3,176,80,9,'#ffd9b8',.9,'center');S.T(b,x+3,190,80,10,GOLD,1.2,'center',True)
S.T('YOUR XP',14,226,80,9,SOFT,1,big=True,vis=[ON]);S.T(XP,14,239,110,16,GOLD,2,big=True,vis=[ON]);S.T('200 XP bring you one wagon further.',128,236,220,9,CREAM,1,vis=[ON]);S.T('Get on the train first, then everything counts.',14,236,330,9,CREAM,1,vis=[OFF]);BT('To the train',352,222,120,38,[CK,'open:season_home'],'TO THE TRAIN',1.15,GLD)
# 3 gold ticket
S.page('season_gold','Gold ticket','',{},'#1c1c4a');c=Cv(W,H);land_(c,12,150);rail(c,244);smoke(c,350,120,9,1.1);engine(c,410,243,1.15);S.I('Station',c,0,0)
S.B('Back',bk(0),bk(1),6,5,[CK,'open:season_home']);S.B('Close',closer(0),closer(1),450,6,['close'])
c=Cv(330,168);c.at(0,0);c.part([Pg((4,1),(326,1),(329,4),(329,164),(326,167),(4,167),(1,164),(1,4))],ramp('6a4412 b07a20 e8b83c ffdc6a fff4b8'),k=.06,bias=.06);
for y in range(10,164,12):
    for x in(1,329):m=c.mask([E_(x,y,3.2)]);c.a[m]=False
c.flat([rr(9,8,312,152,3)],INK);c.flat([rr(10,9,310,150,2)],'#fbe6a8');c.flat([Ln(1.4,*[(232,y) for y in(10,158)])],'#c8902c');[c.flat([Pg((231,y),(233,y),(233,y+4),(231,y+4))],'#fbe6a8') for y in range(10,158,8)]
c.at(276,60);star(c,276,58,26);S.I('Ticket',c,16,42,loop='float',ms=5000)
S.T('GOLD TICKET',36,58,206,18,'#5a2410',2.3,big=True,shadow=False);S.T('{rail_name}',37,80,200,9,'#9a5a20',1.1,big=True,shadow=False)
for k,t in enumerate(('Opens all ten golden wagons','Counts back to wagon one','Good until the last stop')):
    y=100+k*16;b=Cv(12,12);star(b,6,6.5,5);S.I('Star',b,36,y-2);S.T(t,53,y,190,9,'#5a2410',1,shadow=False)
S.T('PRICE',254,144,78,9,'#9a5a20',1,'center',True,shadow=False);S.T('${rail_price}',252,158,82,14,'#5a2410',1.5,'center',True,shadow=False)
BT('Buy the ticket',16,218,220,42,['require:{saved:rail_s|0} == {rail_season}|&eGet on the train first.','require:{saved:rail_gold|0} != 1|&eYou have it already.','pay:{rail_price}','save:rail_gold=1','sound:minecraft:ui.toast.challenge_complete;0.7;1.1'],'BUY FOR GAME MONEY',1.4,GLD,[NG],grow=True);S.I('Bought',plate_(220,42,ramp('3a2408 6a4412 9a6a1c c8902c')),16,218,[GO_]);S.T('IT IS YOURS. HAVE A GOOD TRIP!',20,234,212,9,GOLD,1.05,'center',True,[GO_])
S.save('kaizer_season')
