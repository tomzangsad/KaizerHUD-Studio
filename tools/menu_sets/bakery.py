"""Golden Oven: /bakery, a small game inside the menu. Press the cookie, buy helpers, sell the lot"""
from lib import *
S=Set('goldenoven','bake',14);K=Kit(S,'7a3a10 b8661c f0a43c ffd070 fff4c0','5a2a3a 8a4456 c06a7c e89aa4 ffd4d4',ink='#2a1210',dark='ps',r=6)
CR,BR,DI='#fff4e0','#4a2414','#8a5a40';CK_=ramp('6a3414 9a5820 cc8838 ecb460 ffdc98')
N='{saved:bake_c|0}'
def cookie(r,bite=0,hot=0):
    c=Cv(r*2+8,r*2+8);m=r+4;c.at(m,m);c.part([Sm(*[((r+(.5 if k%2 else -1.2))*math.cos(k*math.pi/12),(r+(.5 if k%2 else -1.2))*math.sin(k*math.pi/12)) for k in range(24)])],CK_,k=.35,tex=.12,bias=.05 if hot else 0);rn=random.Random(4)
    for _ in range(int(r*.42)):a=rn.uniform(0,6.28);d=rn.uniform(0,.78)*r;c.at(m+d*math.cos(a),m+d*math.sin(a));z=r*rn.uniform(.075,.12);c.part([Sm((-z,z*.3),(-z*.5,-z),(z*.7,-z*.8),(z,z*.4),(0,z))],ramp('24100a 44200f 6a3818 9a5a30'))
    return c
def shop(c):
    for x in range(0,W,20):c.at(0,0);c.flat([Pg((x,0),(x+10,0),(x+10,H),(x,H))],'#f8c8b8')
    c.at(0,0);c.part([Pg((-5,232),(W+5,232),(W+5,H+5),(-5,H+5))],ramp('6a3a20 9a5a30 c88448 e8b070'),k=.12)
    for x in range(-10,W,40):
        for y in(0,):c.at(x,y);c.part([Sm((0,0),(40,0),(40,16),(20,26),(0,16))],K.R['s'] if (x//40)%2 else ramp('d8b890 f0d8b0 fff0d4 fffaf0'),k=.5)
S.page('bakery_home','Golden Oven','bakery',{},'#ffdccc');c=solid(W,H,'#ffdccc');shop(c);S.I('Bakery',c,0,0)
c=Cv(204,34);c.at(0,0);c.part([rr(0,0,204,34,8)],K.R['s'],k=.3);S.I('Name board',c,14,34);S.T('GOLDEN OVEN',14,43,204,16,CR,2,'center',True)
S.T(N,14,78,204,22,BR,3,'center',True,shadow=False);S.T('cookies',14,102,204,9,DI,1.1,'center',shadow=False)
PW=[1,3,10,30,100];H_='{saved:bake_h|0}'
for k,v in enumerate(PW):
    vis=[(H_,'==',k)];S.B(f'Bake {v}',cookie(56),cookie(56,hot=1),56,112,[f'save:bake_c+={v}',f'save:bake_all+={v}','sound:minecraft:entity.generic.eat;0.5;1.3'],vis=vis,grow=True);S.T(f'+{v} for every press',14,238,204,10,BR,1.1,'center',True,vis,shadow=False)
c=Cv(236,218);c.at(0,0);c.part([rr(0,0,236,218,8)],ramp('c89a70 e8c49a fce4c0 fff6e4'),k=.05,bias=.05);S.I('Counter',c,232,34);S.T('HELPERS',240,44,220,12,BR,1.5,'center',True,shadow=False)
HL=[('A WOODEN SPOON','+3 a press',50),('A BIG OVEN','+10 a press',400),('A FAMOUS CHEF','+30 a press',3000),('A MAGIC RECIPE','+100 a press',20000)]
ICO=['stick','furnace','golden_helmet','enchanted_book']
for k,(n,d,p) in enumerate(HL):
    y=60+k*36;a=Cv(220,33);a.at(0,0);a.part([rr(0,0,220,33,5)],ramp('d8a878 f0cca0 ffecd0 ffffff'),k=.15,bias=.02);S.I('Helper',a,240,y);S.IT(ICO[k],247,y+5,22);S.T(n,275,y+7,110,9,BR,.95,big=True,shadow=False);S.T(d,275,y+19,100,9,DI,.85,shadow=False)
    S.T('Works for you',378,y+13,78,9,'#3a8a3a',.85,'center',shadow=False,vis=[(H_,'>=',k+1)])
    K.B('Hire '+str(k+1),384,y+4,70,24,[f'require:{H_} == {k}|&eOne after the other.',f'require:{N} >= {p}|&eBake more cookies first.',f'save:bake_c-={p}',f'save:bake_h={k+1}','sound:minecraft:entity.player.levelup;0.7;1.3'],f'{p:,}',1.05,'p',[(H_,'==',k),(N,'>=',p)]);K.off('Not yet',384,y+4,70,24,f'{p:,}',.95,[(H_,'==',k),(N,'<',p)]);S.T('later',384,y+13,70,9,DI,.9,'center',shadow=False,vis=[(H_,'<',k)])
K.B('Sell cookies',240,206,150,38,['limit:3/day@bakery_sell|&eThe van comes three times a day.',f'require:{N} >= 1000|&eThe van takes 1,000 cookies.','save:bake_c-=1000','sound:minecraft:entity.experience_orb.pickup;0.8;1','console:eco give %player_name% 250'],'1,000 FOR $250',1.25,'g',grow=True);S.T('{uses:bakery_sell} vans left',392,212,72,9,BR,.72,'center',shadow=False);S.T('today',392,223,72,9,DI,.85,'center',shadow=False);K.close(452,4)
S.save('kaizer_bakery')
