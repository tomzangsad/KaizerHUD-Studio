"""Blacksmith: /smith, gear of three metals, ores into money, repairs"""
from lib import *
S=Set('blacksmith','smit',8)
CREAM,SOFT,INK,EMB='#ffe8cc','#b8a49c','#140c0c','#ffa030'
IR=ramp('16161c 2a2a34 42424e 62626e 8c8c98 bcbcc6');EM=ramp('4a1006 9a2c0a e85c14 ffa030 ffe08a');LE=ramp('2a120a 4e2412 7a3c1e a65a30 cc8450')
def iron(w,h,hv=0,on=0):
    """a hammered plate; on: red hot"""
    c=Cv(w,h);k=3;P=lambda g:Pg((k+g,g),(w-k-g,g),(w-g,k+g),(w-g,h-k-g),(w-k-g,h-g),(k+g,h-g),(g,h-k-g),(g,k+g));c.at(0,0);c.flat([P(0)],INK);rm=EM if on else IR;m=c.flat([P(1)],rm[2] if not on else rm[2]);n=noise(h,w,w*7+h,1.4,1.6);yy=np.mgrid[:h,:w][0];l=m&(n>.7);c.rgb[l]=rm[3]*(.9 if not on else 1);l=m&(n<-.8);c.rgb[l]=rm[1]*1.15;l=m&(yy+dither(h,w)*5>h*.62);c.rgb[l]=c.rgb[l]*.8;t=m&~np.roll(m,1,0);c.rgb[t]=rm[4];b=m&~np.roll(m,-1,0);c.rgb[b]=rm[0]*1.4
    if hv:c.rgb[m]=np.minimum(c.rgb[m]*1.22+np.array([10,4,0]),255)
    if w>40:[c.flat([E_(x,y,1.3)],IR[5]) for x in(5.5,w-5.5) for y in((5.5,h-5.5) if h>26 else (h/2,))]
    return c
def hot(w,h,m=0):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,4)],INK);c.flat([rr(1,1,w-2,h-2,3)],EM[0]);q=c.flat([rr(1,1,w-2,h-5,3)],EM[2] if not m else EM[3]);yy=np.mgrid[:h,:w][0];l=q&(yy+dither(h,w)*5>h*.5);c.rgb[l]=EM[1]*.35+EM[2]*.65 if not m else EM[2];c.rgb[1,4:w-4]=EM[4];return c
def BT(n,x,y,w,h,a,t,sc=1,f=hot,vis=(),tip='',grow=False):return S.B(n,f(w,h),f(w,h,1),x,y,a,t,'#fff6e0',sc,vis,tip,grow)
def closer(m):c=iron(22,22,m);cross(c,11,11,'#ff7a5a',3.6);return c
def bk(m):c=iron(22,22,m);arrowl(c,10.5,11,CREAM);return c
def anvil(c,x,y,s,blade=True):
    c.at(x,y,s);c.part([Pg((-22,0),(-16,-10),(16,-10),(22,0))],IR,k=.5);c.part([Pg((-9,-10),(-6,-22),(8,-22),(11,-10))],IR);c.part([Sm((-42,-32),(-24,-36),(26,-36),(28,-22),(-10,-21),(-28,-25))],IR,k=.5,bias=.05)
    if blade:c.part([Pg((-34,-37),(-24,-42),(30,-42),(30,-37))],EM,k=.8,bias=.2);c.em[c.mask([Pg((-34,-37),(-24,-42),(30,-42),(30,-37))])]=hx('ffa030');c.part([Ln(3,(31,-39.5),(42,-39.5))],LE)
def forge(c,x,y,s):
    c.at(x,y,s);c.part([Pg((-52,0),(-52,-58),(-34,-88),(-24,-150),(24,-150),(34,-88),(52,-58),(52,0))],'stone',k=.12,tex=.16);[c.flat([Ln(1.2,(-48+(k%2)*6,-8-k*12),(48-(k%2)*6,-8-k*12))],'#14161f') for k in range(5)]
    c.flat([Sm((-34,-4),(-34,-34),(-18,-54),(18,-54),(34,-34),(34,-4))],INK);c.flat([Sm((-30,-4),(-28,-28),(-12,-44),(12,-44),(28,-28),(30,-4))],'#b8340c',1);c.flat([Sm((-24,-4),(-20,-22),(-10,-30),(-3,-22),(4,-40),(12,-22),(20,-28),(24,-4))],'#ff7a1c',1);c.flat([Sm((-14,-4),(-10,-14),(0,-24),(9,-14),(14,-4))],'#ffe28a',1);c.part([Pg((-40,2),(-40,-6),(40,-6),(40,2))],IR,k=.5)
def smithy(seed,extra,L):
    c=Cv(W,H);bricks(c,ramp('1e1614 2a1f1c 382a26 483832'),seed,22,11);c.at(0,0);c.part([Pg((-4,232),(W+4,232),(W+4,H+4),(-4,H+4))],'stone',k=.1,bias=-.16,tex=.1);extra(c);light(c,L,(.42,.4,.46),.78);return c
def hang(c,x0,x1,y):
    c.at(0,0);c.part([Pg((x0,y),(x1,y),(x1,y+4),(x0,y+4))],LE,k=.6)
    for k,x in enumerate(range(x0+12,x1-6,20)):
        c.at(x,y+4);c.part([Ln(1.6,(0,0),(0,5))],'iron')
        [lambda:(c.part([Ln(2.6,(0,5),(0,24))],'wood'),c.part([Pg((-7,22),(7,22),(7,31),(-7,31))],IR)),lambda:(c.part([Ln(2.2,(-3,5),(-4,18),(3,32))],IR),c.part([Ln(2.2,(3,5),(4,18),(-3,32))],IR)),lambda:c.part([Pg((-2.4,6),(2.4,6),(2.4,28),(0,33),(-2.4,28))],'steel')][k%3]()
# 1 forge
S.page('smith_home','Blacksmith','smith',{'sm_kind':'armour','sm_metal':'iron'},'#1e1614')
def ex(c):forge(c,240,236,1.35);hang(c,14,140,50);hang(c,342,466,50);anvil(c,92,264,.95);c.at(404,252);c.part([Sm((-26,0),(-28,-30),(-22,-40),(22,-40),(28,-30),(26,0))],'wood',k=.6);[c.part([rr(-28,q,56,4,1)],IR) for q in(-34,-10)];c.flat([('e',0,-39,20,4)],'#2a5a78')
S.I('Forge',smithy(3,ex,[(240,200,210,(1.4,.85,.5),1),(96,200,90,(1.3,.85,.5),.6)]),0,0);S.T('BLACKSMITH',14,12,200,20,CREAM,2.5,big=True);S.B('Close',closer(0),closer(1),452,6,['close'])
KND=[('armour','ARMOUR','diamond_chestplate'),('weapon','WEAPONS','diamond_sword'),('tool','TOOLS','diamond_pickaxe')]
for k,(v,n,it) in enumerate(KND):
    x=14 if k!=1 else 14;y=98+k*36;S.B(n.title(),iron(118,33),iron(118,33,1),14,y,[CK,'set:sm_kind='+v,'open:smith_gear'],grow=True);S.IT(it,22,y+6,21);S.T(n,50,y+12,78,10,CREAM,1.2,big=True)
S.B('Ores',iron(118,33),iron(118,33,1),348,98,[CK,'open:smith_ores'],grow=True);S.IT('raw_gold',356,104,21);S.T('SELL ORES',384,110,78,10,CREAM,1.1,big=True)
S.I('Repair board',iron(118,70),348,134);S.T('REPAIR',356,142,102,10,CREAM,1.2,'center',True);S.T('What you hold is new again',356,155,102,9,SOFT,.68,'center');RE=('{ready:smith_fix}','==','true');NR=('{ready:smith_fix}','!=','true')
BT('Repair',358,170,98,26,['cooldown:30m@smith_fix|&eThe fire is still cold: {cooldown:smith_fix}','sound:minecraft:block.anvil.use;0.7;1','player:repair hand'],'REPAIR',1.2,hot,[RE]);S.T('Again in {cooldown:smith_fix}',356,178,102,9,EMB,.85,'center',vis=[NR])
S.T('You have $%vault_eco_balance_formatted%',160,250,160,9,CREAM,1,'center')
# 2 gear
G={'armour':[('helmet','Helmet'),('chestplate','Chest'),('leggings','Legs'),('boots','Boots')],'weapon':[('sword','Sword'),('axe','Axe'),('@','Bow'),('#','Arrows')],'tool':[('pickaxe','Pickaxe'),('axe','Axe'),('shovel','Shovel'),('hoe','Hoe')]}
MT=[('iron','IRON',1,ramp('5a5a68 8c8c98 bcbcc6 ecece8')),('diamond','DIAMOND',8,ramp('0e5a6a 1c9aa8 4ae0e0 c0fff8')),('netherite','NETHERITE',60,ramp('241c28 443848 6a5a6c 9a8898'))]
BASE={'helmet':120,'chestplate':200,'leggings':170,'boots':100,'sword':60,'axe':80,'pickaxe':80,'shovel':30,'hoe':45}
S.page('smith_gear','Gear','',{},'#1e1614')
def ex(c):hang(c,8,472,40);anvil(c,60,262,.9,False)
S.I('Workshop',smithy(7,ex,[(240,90,260,(1.2,.95,.75),1),(60,250,90,(1.3,.8,.5),.7)]),0,0);S.B('Back',bk(0),bk(1),6,6,[CK,'open:smith_home']);S.B('Close',closer(0),closer(1),452,6,['close'])
for k,(v,n,it) in enumerate(KND):
    x=36+k*92;on=[('{sm_kind}','==',v)];S.B(n.title()+' tab',iron(88,24),iron(88,24,1),x,5,[CK,'set:sm_kind='+v],vis=[('{sm_kind}','!=',v)]);S.I(n.title()+' open',iron(88,24,0,1),x,5,on);S.T(n,x,12,88,10,'#fff6e0',1.1,'center',True)
S.T('$%vault_eco_balance_formatted%',320,12,122,10,'#ffd070',1.2,'right',True)
def ingot(k,m):
    c=iron(100,42,m==1,m==2);c.at(24,23);c.part([Pg((-14,8),(-9,-5),(9,-5),(14,8))],MT[k][3],k=.4);c.part([Pg((-9,-5),(-6,-9),(12,-9),(9,-5))],MT[k][3],bias=.2,k=.4);return c
for k,(m,n,mul,rm) in enumerate(MT):
    x=88+k*106;S.B(n.title(),ingot(k,0),ingot(k,1),x,222,['sound:minecraft:block.anvil.place;0.4;1.4','set:sm_metal='+m],vis=[('{sm_metal}','!=',m)]);S.I(n.title()+' chosen',ingot(k,2),x,222,[('{sm_metal}','==',m)]);S.T(n,x+42,239,54,10,'#fff6e0',.92,'center',True)
def stand():
    c=iron(108,112);z=c.mask([rr(8,8,92,62,3)]);c.rgb[z]=hx('1a1214');yy,xx=np.mgrid[:112,:108];g=np.floor(np.clip(1-np.hypot(xx-54,yy-46)/44,0,1)*5+dither(112,108)+.5)/5;c.rgb[z]+=(np.clip(g,0,1)[...,None]*hx('ff7a1c')*.42)[z];return c
for j in range(4):S.I('Stand',stand(),12+j*116,86)
for kd,its in G.items():
    for m,mn,mul,_ in MT:
        for j,(p,n) in enumerate(its):
            it={'@':'bow' if m=='iron' else 'crossbow' if m=='diamond' else 'mace','#':'arrow' if m=='iron' else 'spectral_arrow' if m=='diamond' else 'wind_charge'}.get(p,f'{m}_{p}');q=64 if p=='#' and m!='netherite' else 16 if p=='#' else 1
            pr={'@':{'iron':80,'diamond':400,'netherite':9000},'#':{'iron':80,'diamond':300,'netherite':400}}[p][m] if p in'@#' else BASE[p]*mul
            nm_={'bow':'Bow','crossbow':'Crossbow','mace':'Mace','arrow':'64 arrows','spectral_arrow':'64 glow arrows','wind_charge':'16 wind'}.get(it,n)
            v=[('{sm_kind}','==',kd),('{sm_metal}','==',m)];x=12+j*116;S.IT(it,x+32,98,44,v);S.T(nm_.upper(),x+4,159,100,10,CREAM,1.05,'center',True,v);BT(f'Buy {it}',x+12,172,84,22,['sound:minecraft:block.anvil.use;0.4;1.5',f'buy:minecraft:{it}:{q}:{pr}'],f'${pr:,}',1.1,hot,v)
# 3 ores
S.page('smith_ores','Ores','',{},'#1e1614')
def ex(c):
    c.at(0,0);c.part([Pg((8,120),(472,120),(464,264),(16,264))],LE,k=.05,bias=-.05);[c.flat([Ln(1,(16,y),(464,y))],LE[0]) for y in range(142,262,22)]
    for k,x in enumerate(range(30,470,26)):c.at(x,118-(k%3)*3);c.part([Sm((-14,4),(-12,-7),(-2,-13),(9,-9),(14,3),(6,9),(-8,9))],['stone',IR,'gold',ramp('6a2a1a a8503a dc8058 ffb890'),'stone'][k%5],tex=.2)
S.I('Cart',smithy(11,ex,[(240,110,280,(1.25,.95,.7),1)]),0,0);S.B('Back',bk(0),bk(1),6,6,[CK,'open:smith_home']);S.T('SELL ORES',35,10,170,16,CREAM,2,big=True);S.B('Close',closer(0),closer(1),452,6,['close']);S.T('$%vault_eco_balance_formatted%',300,13,142,10,'#ffd070',1.2,'right',True)
for k,(it,n,p) in enumerate((('coal','Coal',4),('raw_copper','Copper',5),('raw_iron','Iron',10),('raw_gold','Gold',25),('redstone','Redstone',3),('lapis_lazuli','Lapis',6),('diamond','Diamond',100),('ancient_debris','Debris',900))):
    x=20+k%4*111;y=130+k//4*66;S.I('Tray',iron(107,62),x,y);S.IT(it,x+8,y+7,26);S.T(n.upper(),x+40,y+9,62,9,CREAM,.95,big=True);S.T(f'${p} each',x+40,y+21,62,9,'#ffd070',.9);BT('Sell 16 '+n,x+6,y+37,46,20,[OK,f'sell:minecraft:{it}:16:{p*16}'],'16',1,iron);BT('Sell all '+n,x+55,y+37,46,20,[OK,f'sell:minecraft:{it}:all:{p}'],'ALL',1)
S.save('kaizer_smith')
