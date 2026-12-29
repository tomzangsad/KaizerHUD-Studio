"""Cloud Isle: /isle"""
from lib import *
S=Set('cloudisle','isle',13)
NAVY,DIM,WHITE='#1d2f5a','#5a6f9c','#ffffff'
GR=ramp('2a6a34 46a03e 78c84a b4e868');DI=ramp('3a2430 5e3a3e 8a5a4c b48060');RK=ramp('2c2a48 48456c 6e6a94 9a98bc')
YL=lambda w,h,m=0:pill(w,h,'#8a4a10','#d88a1c','#ffc93a' if not m else '#ffdc6a','#fff0a8',h//2-2 if h<30 else 12)
BL=lambda w,h,m=0:pill(w,h,'#173a7a','#2560b4','#3f8ae0' if not m else '#5fa6f4','#9accff',h//2-2 if h<30 else 12)
WH=lambda w,h,m=0:pill(w,h,'#5a86bc','#a8cdf0','#f4fbff' if not m else '#ffffff','#ffffff',h//2-2 if h<30 else 12)
RD=lambda w,h,m=0:pill(w,h,'#6a1424','#b02a3a','#f05a5a' if not m else '#ff7a72','#ffb0a4',h//2-2 if h<30 else 12)
GY=lambda w,h,m=0:pill(w,h,'#5a6f9c','#8a9cc0','#b8c6de','#d4deee',h//2-2 if h<30 else 12)
def card(w,h,r=11):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,r)],'#5a86bc');c.flat([rr(1,1,w-2,h-2,r-1)],'#a8cdf0');m=c.flat([rr(1,1,w-2,h-6,r-1)],'#f4fbff');return c
def put(c,k,x,y):
    m=k.a;c.rgb[y:y+k.h,x:x+k.w][m]=k.rgb[m]
def BT(n,x,y,w,h,acts,label,sc=1,f=YL,vis=(),tip='',grow=False):
    dark=f in(YL,WH);return S.B(n,f(w,h),f(w,h,1),x,y,acts,label,NAVY if dark else WHITE,sc,vis,tip,grow,shadow=not dark)
def sky(seed=1,low=None):
    c=Cv(W,H);vgrad(c,ramp(low or '3a8ae4 55a4f0 74bcf6 98d2fa bce6fc dff5fe'),0,H,1.2);r=np.random.RandomState(seed)
    for x,y,s in((40,236,2.4),(150,262,2.8),(290,254,2.6),(420,240,2.9),(470,262,2.2)):cloud(c,x,y,s)
    for _ in range(5):cloud(c,r.randint(20,460),r.randint(20,190),r.uniform(.4,.9))
    return c
def field(c,x,y,s=1):
    c.at(x,y,s);c.part([Pg((-16,0),(-12,-6),(12,-6),(16,0))],DI,k=.3)
    for q in range(-11,13,4):c.part([Ln(1.4,(q,-2),(q,-8))],'gold',out=False);c.flat([E_(q,-9,1.4,2)],'#ffd85a')
def mill(c,x,y,s=1):
    c.at(x,y,s);c.part([Pg((-8,1),(-5.5,-24),(5.5,-24),(8,1))],ramp('9a8468 d0bc98 f0e2c4 fffaea'));c.part([Sm((-7,-23),(0,-33),(7,-23))],'blood');c.part([Pg((-2.4,1),(-2.4,-6),(2.4,-6),(2.4,1))],'wood')
    for a in(35,125,215,305):
        q=math.radians(a);u=(math.cos(q),math.sin(q));v=(-u[1],u[0]);p=lambda r,t:(u[0]*r+v[0]*t,-25+u[1]*r+v[1]*t);c.part([Pg(p(3,0),p(19,0),p(19,5),p(4,5))],'bone');c.flat([Ln(1,p(0,0),p(19,0))],'#5a3018')
    c.part([E_(0,-25,2)],'wood')
def keep(c,x,y,s=1):
    c.at(x,y,s);wl=ramp('5a6a9a 8a9cc8 bccbe8 eaf2ff')
    c.part([Pg((-15,1),(-15,-18),(15,-18),(15,1))],wl,k=.15)
    for q,h in((-15,30),(15,30),(0,42)):
        c.part([Pg((q-5,1 if q else -16),(q-5,-h+8),(q+5,-h+8),(q+5,1 if q else -16))],wl);c.part([Pg((q-7,-h+9),(q,-h-7),(q+7,-h+9))],ramp('17407a 2560b4 3f8ae0 8ac4ff'));c.flat([Pg((q-1,-h+13),(q+1,-h+13),(q+1,-h+18),(q-1,-h+18))],'#ffd85a');c.at(x,y,s);c.flat([Ln(1,(q,-h-7),(q,-h-14))],'#5a3018');c.flat([Pg((q,-h-14),(q+6,-h-12),(q,-h-10))],'#f05a5a')
    c.part([Sm((-4,1),(-4,-7),(0,-11),(4,-7),(4,1))],'wood')
def island(c,x,y,s,lv,base=None):
    """a floating island that grows: 0 a tree and a chest ... 4 a castle"""
    r=base or [46,58,72,86,100][lv];d=r*.72;c.at(x,y,s);rn=random.Random(lv+3)
    c.part([Sm((-r*.94,2),(-r*.74,d*.34),(-r*.5,d*.5),(-r*.3,d*.86),(-r*.08,d*1.08),(r*.12,d*.8),(r*.34,d*.66),(r*.6,d*.4),(r*.94,2))],RK,tex=.12)
    c.part([Sm((-r*.98,-1),(-r*.84,d*.2),(-r*.5,d*.24),(-r*.2,d*.36),(r*.16,d*.26),(r*.5,d*.3),(r*.86,d*.17),(r*.98,-1))],DI,out=False,tex=.12)
    for _ in range(int(r/7)):q=rn.uniform(-.62,.62)*r;c.part([E_(q,rn.uniform(d*.1,d*.42),2.4,1.7)],RK,out=False)
    c.part([('e',0,0,r,r*.2)],GR,k=.4,bias=.1)
    c.part([Pg(*[(r*(k/14-1),r*.03+r*.2*math.sqrt(max(0,1-(k/14-1)**2))-2) for k in range(29)],*[(r*(1-k/14),r*.03+r*.2*math.sqrt(max(0,1-(1-k/14)**2))+(5 if k%2 else 1.5)) for k in range(29)])],GR,out=False,bias=-.14)
    X=lambda q:x+q*r*s;Y=lambda q:y+q*r*s
    if lv==0:tree(c,X(-.3),Y(-.02),1.5*s);chest(c,X(.35),Y(.05),1.1*s)
    if lv>=1:
        if lv==4:keep(c,X(.02),Y(-.07),1.35*s)
        if lv>=3:mill(c,X(.58),Y(-.03),(1.15 if lv==3 else 1.05)*s)
        tree(c,X(-.76),Y(.0),1.15*s);tree(c,X(-.6),Y(-.05),.85*s) if lv>1 else None
        house(c,X(-.1 if lv<4 else -.42),Y(.02),(1.35 if lv<4 else 1.05)*s)
        if lv>=2:
            field(c,X(.38 if lv<4 else .34),Y(.13),(1.15 if lv<4 else 1)*s)
            c.at(X(-.55),Y(.1),s);c.part([('e',0,0,15,4.6)],ramp('1c64a8 3a94dc 6cc4f4 c4f0ff'));c.at(X(-.68),Y(.12),s);c.part([Pg((-4,0),(4,0),(5,d*.95),(-3,d*.95))],ramp('3a94dc 6cc4f4 a8e4ff ecfcff'),out=False,k=.6)
        if lv==1:chest(c,X(.5),Y(.06),1.1*s)
        bush(c,X(.85),Y(.02),.7*s,GR);
STAR='{calc:'+'+'.join('{saved:isle_m%d|0}'%k for k in(1,2,3,4))+'}'
V={'isle_cmd_home':'is','isle_cmd_create':'is create','isle_cmd_settings':'is settings','isle_cmd_top':'is top','isle_cmd_invite':'is invite','isle_cmd_yes':'is accept','isle_cmd_no':'is deny','isle_cmd_kick':'is kick','isle_cmd_leave':'is leave','isle_cmd_visit':'is visit'}
def frame(title,x=38,close=True):
    S.B('Back',back(0),back(1),8,7,[CK,'open:isle_home']);S.T(title,x,10,200,16,WHITE,2,big=True)
    S.B('Close',cl(0),cl(1),450,7,['close'])
def cl(m):c=RD(22,22,m);cross(c,11,9.5,WHITE);return c
def back(m):c=WH(22,22,m);arrowl(c,10.5,9.5,NAVY);return c
def navpic(k):
    c=Cv(18,18)
    if k==0:c.at(8,17,.62);c.part([Ln(3,(0,1),(-3,-10),(2,-22))],GR);c.part([Sm((0,-12),(10,-20),(14,-12),(6,-8))],GR);star(c,12,5,4.6)
    if k==1:c.at(9,9);c.part([E_(-4,-2,3),Sm((-8,7),(-7,2),(-1,2),(0,7))],'blood');c.part([E_(4,-3,3.4),Sm((-1,8),(0,1.5),(8,1.5),(9,8))],ramp('17407a 2560b4 3f8ae0 8ac4ff'))
    if k==2:c.at(9,9);c.part([Sm((-7,-2),(0,-9),(7,-2),(3,3),(-3,3))],ramp('a83a2a f05a5a ffb03a ffe08a'));c.part([Pg((-2.5,5),(2.5,5),(2,8.5),(-2,8.5))],'wood')
    if k==3:c.at(9,9);c.part([Pg((-7,-3),(7,-3),(6,8),(-6,8))],'gold');c.flat([Ln(1.4,(-3,-2),(-2,-7),(2,-7),(3,-2))],'#8a4a16')
    return c
NAV=[('MISSIONS','isle_missions'),('CREW','isle_crew'),('VISIT','isle_visit'),('SHOP','isle_shop')]
# 1 home
S.page('isle_home','Cloud Isle','isle',V,'#3a8ae4');bg=sky(4);S.I('Sky',bg,0,0)
STEP=[0,3,6,9,12]
for lv in range(5):
    c=Cv(230,200);island(c,115,112 if lv<4 else 104,1.12,lv);v=[(STAR,'>=',STEP[lv])]+([(STAR,'<',STEP[lv+1])] if lv<4 else [])
    S.I('Island '+str(lv+1),c,126,46,v,loop='float',ms=4200)
S.T('CLOUD ISLE',14,12,200,20,WHITE,2.6,big=True)
BT('Go home',14,46,116,38,[OK,'close','player:{isle_cmd_home}'],'GO HOME',1.6,grow=True)
for k,(n,p) in enumerate(NAV):
    y=92+k*31;S.B(n.title(),WH(104,27),WH(104,27,1),14,y,[CK,'open:'+p]);S.I('Icon',navpic(k),21,y+3);S.T(n,44,y+8,70,10,NAVY,1.1,big=True,shadow=False)
BT('New island',14,226,104,24,[OK,'close','player:{isle_cmd_create}'],'NEW ISLAND',1,BL,tip='&fStart your own island')
S.I('Card',card(110,98),358,46);S.T('YOUR STARS',366,54,94,10,NAVY,1.1,'center',True,shadow=False)
b=Cv(24,24);star(b,12,13,10);S.I('Star',b,372,67);S.T(STAR+'/12',398,71,60,16,'#c87a10',1.7,'left',True,shadow=False)
for lv in range(4):S.T(f'Grows at {STEP[lv+1]}',362,94,102,9,DIM,.95,'center',vis=[(STAR,'>=',STEP[lv]),(STAR,'<',STEP[lv+1])],shadow=False)
S.T('Fully grown!',362,94,102,9,'#2a8a3a',.95,'center',vis=[(STAR,'>=',12)],shadow=False)
BT('Get stars',368,110,90,22,[CK,'open:isle_missions'],'GET STARS',.95)
BT('Best islands',358,156,110,26,[CK,'close','player:{isle_cmd_top}'],'BEST ISLANDS',1,BL);BT('Settings',358,188,110,26,[CK,'close','player:{isle_cmd_settings}'],'SETTINGS',1,BL)
S.B('Close',cl(0),cl(1),450,7,['close'])
# 2 missions: four beanstalks to climb
KIND=[('Dig','%statistic_mine_block%',(500,2500,10000),'blocks','iron_pickaxe'),('Breed','%statistic_animals_bred%',(10,50,200),'animals','wheat'),('Fish','%statistic_fish_caught%',(10,60,250),'fish','fishing_rod'),('Trade','%statistic_traded_with_villager%',(10,75,300),'trades','emerald')]
PAY=(250,1000,4000)
S.page('isle_missions','Missions','',{},'#3a8ae4');c=sky(9)
for k in range(4):
    x=78+k*108;P=[(x-14,274),(x+12,236),(x-12,196),(x+12,150),(x-12,106),(x+10,70),(x-2,44)]
    c.at(0,0);c.part([Ln(6,*smooth(P+P[::-1],8)[:len(P)*8])],GR)
    for (a,b_) in P[1:-1]:s=1 if a<x else -1;c.at(a,b_);c.part([Sm((0,0),(s*-12,-8),(s*-20,-2),(s*-10,4))],GR)
S.I('Sky',c,0,0);frame('MISSIONS');
b=Cv(18,18);star(b,9,10,7.5);S.I('Star',b,338,9);S.T(STAR+' of 12',358,13,86,12,WHITE,1.3,big=True)
def leaf(m):
    c=Cv(102,54);c.at(51,30);rm={'got':'gold','go':GR,'no':ramp('6a86a8 8aa6c4 a8c2da c8dcec')}[m]
    c.part([Sm((-50,2),(-36,-20),(0,-26),(36,-20),(50,2),(34,18),(0,22),(-34,18))],rm,k=.35,bias=.1);c.at(0,0)
    c.flat([rr(9,9,84,34,9)],{'got':'#8a4a16','go':'#1d5a34','no':'#5a7494'}[m]);c.flat([rr(10,10,82,32,8)],{'got':'#fff3c4','go':'#f4fff0','no':'#dce8f4'}[m]);return c
for k,(n,st,goal,what,it) in enumerate(KIND):
    x=27+k*108;q='{saved:isle_m%d|0}'%(k+1)
    S.I('Sign',WH(80,20),x+11,246);S.IT(it,x+15,246,16);S.T(n.upper(),x+34,251,54,10,NAVY,1,big=True,shadow=False)
    for t in range(3):
        y=184-t*68+(4 if t==0 else 0)+4;got=[(q,'>=',t+1)];no=[(q,'<=',t)]
        ready=no+[(q,'==',t),(st,'>=',goal[t])];wait=no+[(st,'<',goal[t])];held=[(q,'<',t),(st,'>=',goal[t])]
        S.I('Done leaf',leaf('got'),x,y,got);s=Cv(22,22);star(s,11,12,9);S.I('Star',s,x+40,y+15,got)
        acts=[f'require:{st} >= {goal[t]}|&cNot yet.',f'require:{q} == {t}|&cClimb one leaf after the other.',f'save:isle_m{k+1}={t+1}',f'console:eco give %player_name% {PAY[t]}','sound:minecraft:entity.player.levelup;0.6;1.4']
        S.B(f'Take {n} {t+1}',leaf('go'),None,x,y,acts,vis=ready,grow=True);S.T('TAKE',x+11,y+13,80,12,'#1d7a34',1.4,'center',True,ready,shadow=False);S.T(f'${PAY[t]:,} and a star',x+11,y+29,80,8,NAVY,.75,'center',vis=ready,shadow=False)
        for vv in(wait,held):S.I('Leaf to come',leaf('no'),x,y,vv)
        S.T(f'{goal[t]:,} {what}',x+11,y+14,80,9,NAVY,.85,'center',vis=wait,shadow=False);S.T('{bar:%s/%d:8:&9■:&7■}'%(st,goal[t]),x+11,y+27,80,9,NAVY,.95,'center',vis=wait,shadow=False)
        S.T('One leaf first',x+11,y+22,80,9,DIM,.8,'center',vis=held,shadow=False)
# 3 crew: a balloon
S.page('isle_crew','Crew','',{'isle_who':'','isle_sure':'0'},'#3a8ae4');c=sky(13)
def balloon(c,x,y,s):
    c.at(x,y,s);A=ramp('a82a3a e04a4a ff7a62 ffb49c');B_=ramp('c88a1c f4b83a ffd970 fff4b8')
    full=Sm((0,-60),(34,-50),(46,-20),(34,10),(12,32),(-12,32),(-34,10),(-46,-20),(-34,-50));m=c.part([full],A)
    for a,b_ in((-30,-15),(0,15),(30,46)):
        q=c.mask([Sm((a*.2,-60),(b_*.2,-60),(b_*1.02,-20),(b_*.9,8),(b_*.34,32),(a*.34,32),(a*.9,8),(a*1.02,-20))]);full_=c.rgb.copy();c.part([full],B_,out=False,clip=q)
    c.flat([Ln(1,(-12,32),(-14,52)),Ln(1,(12,32),(14,52)),Ln(1,(0,33),(0,52))],'#5a3018');c.part([Pg((-13,33),(13,33),(11,37),(-11,37))],'wood')
balloon(c,112,128,1.42);c.at(112,204);c.part([Pg((-42,0),(42,0),(35,44),(-35,44))],'wood',k=.3)
for y in(8,18,28,38):c.flat([Ln(1.2,(-40,y),(40,y))],'#41231a')
for x in range(-32,36,13):c.flat([Ln(1.2,(x,2),(x*.86,42))],'#41231a')
S.I('Sky',c,0,0);S.MODEL(94,150,36,60);c=Cv(94,54);c.at(47,4);c.part([Pg((-42,0),(42,0),(35,44),(-35,44))],'wood',k=.3)
for y in(9,19,29,39):c.flat([Ln(1.2,(-39,y),(39,y))],'#41231a')
for x in range(-32,36,13):c.flat([Ln(1.2,(x,3),(x*.86,43))],'#41231a')
c.part([Pg((-45,-2),(45,-2),(45,4),(-45,4))],'wood',bias=.12);S.I('Basket',c,65,200)
frame('CREW');S.I('Card',card(250,98),220,40);S.T('BRING SOMEBODY ON BOARD',232,49,226,10,NAVY,1.1,big=True,shadow=False)
S.IN('Player name','isle_who',232,65,226,20,'Player name',NAVY,'#ffffff','#5a86bc');nm='require:{isle_who}x != x|&eWrite a name first.'
BT('Invite',232,94,140,30,[nm,OK,'player:{isle_cmd_invite} {isle_who}'],'INVITE',1.4);BT('Send away',380,94,78,30,[nm,CK,'player:{isle_cmd_kick} {isle_who}'],'SEND AWAY',.95,RD)
S.I('Card',card(250,62),220,144);S.T('GOT AN INVITATION?',232,153,226,10,NAVY,1.1,big=True,shadow=False)
BT('Join',232,170,140,26,[OK,'player:{isle_cmd_yes}'],'JOIN THE ISLAND',1.05);BT('No',380,170,78,26,[CK,'player:{isle_cmd_no}'],'NO THANKS',.95,BL)
S.I('Card',card(250,46),220,212);S.T('Leave this island?',232,227,120,9,NAVY,1,vis=[('{isle_sure}','==',0)],shadow=False);S.T('Leave for good?',232,227,104,9,'#b02a3a',1,vis=[('{isle_sure}','==',1)],shadow=False)
BT('Leave',380,219,78,28,[CK,'set:isle_sure=1'],'LEAVE',1.1,RD,[('{isle_sure}','==',0)]);BT('Stay',340,219,48,28,[CK,'set:isle_sure=0'],'STAY',1,BL,[('{isle_sure}','==',1)]);BT('Yes, leave',392,219,66,28,[CK,'set:isle_sure=0','close','player:{isle_cmd_leave}'],'LEAVE',1.1,RD,[('{isle_sure}','==',1)])
# 4 visit
S.page('isle_visit','Visit','',{'isle_go':''},'#3a8ae4');S.I('Sky',sky(21,'5a62c8 8a7ae0 c89ae4 f4b4cc ffd0a8 ffe8b4'),0,0);frame('VISIT')
def mini(k,on):
    c=Cv(140,118);island(c,70,56,1,[1,2,3][k],base=58)
    if not on:l=c.rgb.mean(2)/255;r=ramp('5a5aa0 7a78bc 9c98d4 bcb8e8');i=np.clip((l*4).astype(int),0,3);c.rgb=r[i]
    return c
for k in range(3):
    x=14+k*156;q='{saved:isle_f%d|-}'%(k+1);on=[(q,'!=','-')];off=[(q,'==','-')]
    S.B('Visit friend',mini(k,1),None,x,34,[OK,'close','player:{isle_cmd_visit} '+q],vis=on,grow=True);S.I('Free',mini(k,0),x,34,off)
    S.I('Sign',WH(108,24),x+16,148);S.T(q,x+20,155,100,9,NAVY,1,'center',vis=on,shadow=False);S.T('Free place',x+20,155,100,9,DIM,1,'center',vis=off,shadow=False)
    BT('Forget',x+42,174,56,18,[CK,f'save:isle_f{k+1}=-'],'FORGET',.8,BL,on)
    BT('Keep here',x+30,174,80,18,['require:{isle_go}x != x|&eWrite a name first.',OK,f'save:isle_f{k+1}={{isle_go}}'],'KEEP NAME',.8,BL,off)
S.I('Card',card(452,62),14,200);S.T('WHOSE ISLAND?',28,209,150,10,NAVY,1.1,big=True,shadow=False);S.IN('Player name','isle_go',28,226,270,22,'Player name',NAVY,'#ffffff','#5a86bc')
BT('Visit',310,214,144,36,['require:{isle_go}x != x|&eWrite a name first.',OK,'close','player:{isle_cmd_visit} {isle_go}'],'VISIT',1.8,grow=True)
# 5 shop: an airship
S.page('isle_shop','Island Shop','',{},'#3a8ae4');c=sky(31)
c.at(240,58);c.part([Sm((-226,2),(-196,-22),(-90,-36),(90,-36),(196,-22),(226,2),(196,24),(90,36),(-90,36),(-196,24))],ramp('b05a1c e08a2c ffb84a ffe08a'),k=.6)
for q in(-130,-65,0,65,130):c.flat([Ln(1.4,(q,-34+abs(q)*.03),(q*1.05,0),(q,34-abs(q)*.03))],'#b86a1c')
c.part([Pg((196,-18),(236,-34),(236,34),(196,18))],'blood');c.flat([Ln(1.4,(-150,30),(-170,60)),Ln(1.4,(150,30),(170,60)),Ln(1.4,(-60,35),(-60,60)),Ln(1.4,(60,35),(60,60))],'#5a3018')
c.at(0,0);c.part([Pg((8,112),(472,112),(456,266),(24,266))],'wood',k=.08,bias=-.08)
for y in range(136,262,24):c.flat([Ln(1,(12+(y-112)*.104,y),(468-(y-112)*.104,y))],'#41231a')
c.part([Pg((4,106),(476,106),(476,115),(4,115))],'wood',bias=.12)
S.I('Airship',c,0,0);frame('SHOP');S.I('Money',WH(110,22),326,7);S.T('%vault_eco_balance_formatted%',334,13,94,10,'#c87a10',1.1,'center',True,shadow=False)
GOODS=[('lava_bucket',1,400,'Lava'),('ice',2,150,'Ice'),('oak_sapling',4,60,'Saplings'),('dirt',32,120,'Dirt'),('bone_meal',16,80,'Bone meal'),('melon_seeds',4,90,'Melon'),('sugar_cane',4,90,'Sugar cane'),('cactus',4,90,'Cactus'),('sand',16,100,'Sand'),('cow_spawn_egg',1,1500,'A cow')]
S.T('Things that never fall from the sky.',20,120,440,9,'#ffe6b8',.95,'center')
for k,(it,n,pr,nm_) in enumerate(GOODS):
    x=30+k%5*85;y=132+k//5*66;S.I('Card',card(80,62,9),x,y);S.IT(it,x+6,y+6,28);S.T(nm_,x+36,y+8,42,9,NAVY,.7,shadow=False);S.T(f'x{n}',x+36,y+20,40,9,DIM,.95,shadow=False)
    BT('Buy '+nm_,x+6,y+36,68,20,['sound:minecraft:entity.villager.yes;0.6;1.2',f'buy:minecraft:{it}:{n}:{pr}'],f'${pr:,}',1)
S.save('kaizer_isle')
