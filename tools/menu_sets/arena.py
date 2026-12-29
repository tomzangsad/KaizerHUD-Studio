"""Arena: /arena, duels, fighter kits and the statues of the best"""
from lib import *
S=Set('grandarena','aren',3)
CREAM,INK,SOFT,GOLD='#fff0d4','#24100c','#dcb894','#ffcc50'
SND=ramp('5a3a26 8a5e3a b88854 dcb47c f4dca8');RD=ramp('3a0a10 7a141c b8242c e84a40 ff9878');BL=ramp('0c1a40 183a7a 2a62b8 4a92e8 98ccff');GO=ramp('5a3008 9a5a10 d8941c ffcc50 fff0a8')
def slab_(w,h,rm=SND,hv=0,cut=5):
    """sandstone, cut corners"""
    c=Cv(w,h);P=lambda g,f=0:Pg((cut+g,g),(w-cut-g,g),(w-g,cut+g),(w-g,h-cut-g-f),(w-cut-g,h-g-f),(cut+g,h-g-f),(g,h-cut-g-f),(g,cut+g));c.at(0,0);c.flat([P(0)],INK);c.flat([P(1)],rm[0]);m=c.flat([P(1,3)],rm[2] if not hv else rm[3]);yy=np.mgrid[:h,:w][0];l=m&(yy+dither(h,w)*6>h*.5);c.rgb[l]=rm[1]*.4+rm[2]*.6 if not hv else rm[2];t=m&~np.roll(m,1,0);c.rgb[t]=rm[4];return c
def BT(n,x,y,w,h,a,t,sc=1,rm=RD,vis=(),tip='',grow=False):d=rm is GO or rm is SND;return S.B(n,slab_(w,h,rm),slab_(w,h,rm,1),x,y,a,t,INK if d else CREAM,sc,vis,tip,grow,shadow=not d)
def closer(m):c=slab_(24,24,RD,m,3);cross(c,12,11,CREAM,3.8);return c
def bk(m):c=slab_(24,24,SND,m,3);arrowl(c,11.5,11,INK);return c
def colo(seed,sand=176,crowd=True):
    c=Cv(W,H);c.a[:]=True;vgrad(c,ramp('4a2a6a 9a3e6a e0604a ff9a4c ffd07a'),0,70,1.2);c.at(240,58);c.flat([E_(0,0,26)],'#fff0b0');c.at(0,0);r=np.random.RandomState(seed)
    c.part([Sm((-20,64),(100,44),(240,38),(380,44),(500,64),(500,140),(-20,140))],SND,k=.08,out=True)
    for k in range(17):
        x=2+k*30;y=60-14*(1-((x-240)/240)**2);c.at(x,y+18);c.flat([Sm((-8,12),(-8,-6),(0,-14),(8,-6),(8,12))],'#4a2430');c.flat([Ln(1,(-8,12),(8,12))],SND[4])
    c.at(0,0);c.part([Sm((-20,100),(240,80),(500,100),(500,sand),(-20,sand))],SND,k=.05,bias=-.2)
    if crowd:
        for row in range(6):
            for x in range(-3,W,9):
                y=int(104-16*(1-((x-240)/240)**2)+row*11);X=x+(row%2)*4+r.randint(-1,2);c.at(X,y);cl=[RD,BL,GO,'leaf','robe','silk'][r.randint(6)];c.flat([Sm((-3,6),(-2.6,1),(2.6,1),(3,6))],(R[cl] if isinstance(cl,str) else cl)[2]*.8);c.flat([E_(0,-1.6,2)],['#d89a6a','#a86a40','#f0c090'][r.randint(3)])
    c.at(0,0);c.part([Pg((-4,sand-14),(W+4,sand-14),(W+4,sand+2),(-4,sand+2))],SND,k=.4,bias=.05);yy,xx=np.mgrid[:H,:W];z=yy>sand+1;i=np.clip(2.2+noise(H,W,seed,1,5)*.35+dither(H,W)*.7-(yy-sand)/90,0,4).astype(int);c.rgb[z]=SND[i][z]
    for x in(30,120,360,450):c.at(x,sand-14);c.part([Pg((-9,-1),(9,-1),(9,24),(0,30),(-9,24))],RD if x<240 else BL,k=.2);star(c,x,sand-3,4.5,GO,False)
    return c
def fighter(c,x,y,s,rm,f):
    """a gladiator, f: which way they look"""
    c.at(x,y,s);X=lambda *p:[(a*f,b) for a,b in p];SK=ramp('6a3820 a86a40 d89a6a f4c898')
    c.part([Pg(*X((-13,-34),(-22,-8),(-10,-4),(0,-30)))],rm,bias=-.1);c.part([Pg(*X((-9,-20),(-1,-20),(-3,0),(-11,0)))],SK);c.part([Pg(*X((2,-20),(10,-20),(13,0),(5,0)))],SK);[c.part([Pg(*X((a,-9),(a+9,-9),(a+10,1),(a-1,1)))],'gold') for a in(-12,4)]
    c.part([Pg(*X((-11,-24),(11,-24),(13,-13),(-13,-13)))],'wood');c.part([Pg(*X((-12,-44),(12,-44),(10,-23),(-10,-23)))],'gold',k=.6);c.flat([Ln(1,*X((-6,-34),(0,-31),(6,-34)))],'#8a4a16')
    c.part([Ln(6,*X((11,-40),(19,-32),(25,-38)))],SK);c.part([Ln(3,*X((21,-31),(31,-45)))],'wood');c.part([Pg(*X((26,-42),(44,-68),(49,-71),(47,-65),(31,-39)))],'steel');c.part([Ln(3,*X((23,-45),(34,-36)))],'gold')
    c.part([Sm(*X((-9,-46),(-10,-58),(0,-65),(10,-58),(9,-46),(0,-43)))],'gold',k=.7);c.flat([Pg(*X((0,-56),(10,-56),(10,-51),(4,-51),(4,-44),(1,-44)))],INK);c.part([Sm(*X((-14,-52),(-15,-66),(-4,-74),(9,-68),(7,-62),(-6,-62)))],rm,bias=.1);c.part([E_(-14*f,-30,13)],rm,k=.3);c.part([E_(-14*f,-30,4)],'gold')
V={'ar_cmd_duel':'duel','ar_cmd_yes':'duel accept','ar_cmd_no':'duel deny','ar_cmd_arena':'warp arena','ar_who':''}
S.page('arena_home','Arena','arena',V,'#4a2a6a');c=colo(4);fighter(c,92,258,1.55,RD,1);fighter(c,388,258,1.55,BL,-1);S.I('Arena',c,0,0)
S.I('Title plate',slab_(200,34,RD),140,8);S.T('GRAND ARENA',140,17,200,16,CREAM,2,'center',True);S.B('Close',closer(0),closer(1),450,6,['close'])
S.I('Duel plate',slab_(164,106),158,120);S.T('WHO DO YOU FIGHT?',166,129,148,10,INK,1.15,'center',True,shadow=False);S.IN('Player name','ar_who',170,143,140,20,'Player name',INK,'#fff6dc','#8a5e3a')
BT('Challenge',170,168,140,30,['require:{ar_who}x != x|&eWrite a name first.','sound:minecraft:event.raid.horn;0.6;1.2','close','player:{ar_cmd_duel} {ar_who}'],'CHALLENGE',1.5,RD,grow=True);BT('Accept',170,201,68,20,[OK,'close','player:{ar_cmd_yes}'],'ACCEPT',.95,BL);BT('Refuse',242,201,68,20,[CK,'player:{ar_cmd_no}'],'REFUSE',.95,SND)
BT('Kits',14,48,92,30,[CK,'open:arena_kits'],'KITS',1.3,GO);BT('Statues',14,82,92,30,[CK,'open:arena_hall'],'STATUES',1.2,GO);BT('To the arena',374,48,92,64,['sound:minecraft:block.iron_door.open;0.8;0.8','close','player:{ar_cmd_arena}'],'GO THERE',1.3,BL,grow=True)
S.I('Wins',slab_(164,30,GO),158,232);S.T('%statistic_player_kills% WINS   %statistic_deaths% DEATHS',160,242,160,10,INK,1,'center',True,shadow=False)
# kits
KIT=[('KNIGHT','Heavy and slow',900,RD,[('iron_helmet',1),('iron_chestplate',1),('iron_leggings',1),('iron_boots',1),('iron_sword',1),('shield',1)]),('ARCHER','Keep your distance',700,ramp('123a1c 1f6a30 38984a 6acc6a c0f8a8'),[('leather_helmet',1),('chainmail_chestplate',1),('chainmail_leggings',1),('leather_boots',1),('bow',1),('arrow',64)]),('DIVER','Best in the rain',1800,BL,[('turtle_helmet',1),('iron_chestplate',1),('iron_leggings',1),('iron_boots',1),('trident',1),('cooked_salmon',16)]),('DUELIST','Fast and brave',2500,ramp('2a0c40 501c78 8034b0 b468e0 e8b8ff'),[('golden_helmet',1),('diamond_chestplate',1),('iron_leggings',1),('golden_boots',1),('diamond_sword',1),('golden_apple',2)])]
S.page('arena_kits','Kits','',{},'#4a2a6a');c=colo(9,120,True);S.I('Arena',c,0,0);S.B('Back',bk(0),bk(1),6,6,[CK,'open:arena_home']);S.I('Title plate',slab_(110,28,RD),36,4);S.T('KITS',36,11,110,14,CREAM,1.7,'center',True);S.B('Close',closer(0),closer(1),450,6,['close']);S.I('Purse',slab_(120,24,GO),320,6);S.T('$%vault_eco_balance_formatted%',322,13,116,10,INK,1.1,'center',True,shadow=False)
for k,(n,d,p,rm,its) in enumerate(KIT):
    x=8+k*117;c=slab_(113,218);t=slab_(105,30,rm,0,3);m=t.a;c.rgb[4:34,4:109][m]=t.rgb[m];
    for q in range(6):a,b=9+q%3*33,50+q//3*36;c.at(0,0);c.flat([rr(a,b,30,32,2)],INK);c.flat([rr(a+1,b+1,28,30,1)],SND[1])
    S.I(n.title(),c,x,42);S.T(n,x+6,53,101,12,CREAM,1.35,'center',True);S.T(d,x+4,79,105,9,INK,.85,'center',shadow=False)
    for q,(it,cn) in enumerate(its):
        a,b=x+9+q%3*33,92+q//3*36;S.IT(it,a+3,b+4,24)
        if cn>1:S.T(str(cn),a+8,b+22,21,9,'#ffffff',.8,'right')
    acts=[f'pay:{p}','sound:minecraft:item.armor.equip_iron;0.9;1']+[f'console:minecraft:give %player_name% minecraft:{it} {cn}' for it,cn in its];BT('Buy '+n.lower(),x+8,172,97,34,acts,f'${p:,}',1.5,rm if k!=1 else rm,grow=True);S.T('All six pieces',x+4,214,105,9,'#5a3a26',.85,'center',shadow=False);S.T('come to your bag.',x+4,225,105,9,'#5a3a26',.85,'center',shadow=False)
# hall
ST=[('FIGHTER',5,250,'wood'),('GLADIATOR',25,1000,ramp('4a2210 80441c b46a34 e0a068')),('CHAMPION',100,4000,'steel'),('LEGEND',400,15000,'gold')];PK='%statistic_player_kills%';A='{saved:aren_t|0}'
S.page('arena_hall','Statues','',{},'#4a2a6a');c=colo(14,150,False);S.I('Arena',c,0,0);S.B('Back',bk(0),bk(1),6,6,[CK,'open:arena_home']);S.I('Title plate',slab_(130,28,RD),36,4);S.T('STATUES',36,11,130,14,CREAM,1.7,'center',True);S.B('Close',closer(0),closer(1),450,6,['close'])
def statue(k,on):
    c=Cv(106,152);fighter(c,48,134,1.62,RD,1);rm=ST[k][3] if on else ramp('5a4438 7a5e48 9a7a5c b89670');r_=R[rm] if isinstance(rm,str) else rm;l=c.rgb.mean(2)/255;i=np.clip((l**.7*len(r_)*1.05+dither(152,106)*.5).astype(int),0,len(r_)-1);z=c.a&(c.rgb.sum(2)>90);c.rgb[z]=r_[i][z];c.at(53,150);c.part([Pg((-40,1),(-40,-15),(40,-15),(40,1))],SND,k=.4,bias=.1);return c
for k,(n,g,p,_) in enumerate(ST):
    x=10+k*116;got=[(A,'>=',k+1)];S.I(n.title()+' statue',statue(k,1),x+2,36,got);S.I('Stone',statue(k,0),x+2,36,[(A,'<=',k)]);S.I('Plate',slab_(110,70),x,192);S.T(n,x+4,200,102,10,INK,1.15,'center',True,shadow=False);S.T(f'{g} wins',x+4,213,102,9,'#5a3a26',.95,'center',shadow=False);S.T('Your statue',x+4,234,102,10,'#8a2a1c',1.05,'center',True,got,shadow=False)
    S.T('{bar:%s/%d:10:&4■:&7■}'%(PK,g),x+4,235,102,9,INK,1.05,'center',vis=[(A,'<=',k),(PK,'<',g)],shadow=False);S.T('The one before first',x+4,235,102,9,'#5a3a26',.8,'center',shadow=False,vis=[(A,'<',k),(PK,'>=',g)])
    BT('Take '+n.lower(),x+10,226,90,28,[f'require:{PK} >= {g}|&eNot yet.',f'require:{A} == {k}|&eOne after the other.',f'save:aren_t={k+1}','sound:minecraft:ui.toast.challenge_complete;0.6;1',f'console:eco give %player_name% {p}'],f'TAKE ${p:,}',1.05,RD,[(A,'==',k),(PK,'>=',g)],grow=True)
S.save('kaizer_arena')
