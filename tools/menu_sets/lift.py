"""Deep Lift: /mines, a cage that goes down to five mines"""
from lib import *
S=Set('deeplift','lift',3);K=Kit(S,'6a3a08 a8640e f0a020 ffd05c fff0b4','2c2a2c 484448 6c666a 989096 ccc4c8',ink='#1a1210',dark='p',shape='c',r=4)
CR,SO,GO='#fff2dc','#c0aca0','#ffd05c'
L=[('COAL SEAM',0,0,'minecraft:coal_ore','Coal, copper and iron','3a3432 5c524c 807268 a4948a','#2c2624','lift_go_1'),('GOLD VEIN',10,50,'minecraft:gold_ore','Gold and lapis','4a3824 6e5434 947446 b8945c','#f0b83c','lift_go_2'),('REDSTONE HALL',20,150,'minecraft:redstone_ore','Redstone everywhere','4a2624 703834 965048 b87064','#ff4a3a','lift_go_3'),('DIAMOND DEEP',35,400,'minecraft:deepslate_diamond_ore','Diamonds, lava, bats','24303c 384858 546678 748a9c','#4ae8e8','lift_go_4'),('ANCIENT FLOOR',50,1000,'minecraft:ancient_debris','Old metal, big trouble','2e1c28 482c3e 684258 8a5c74','#e08860','lift_go_5')]
V={'lift':'1'}
for k in range(5):V[f'lift_go_{k+1}']=f'warp mine_{k+1}'
S.page('lift_home','Deep Lift','mines',V,'#1a1210');c=solid(W,H,'#1a1210')
YS=[26,75,124,173,222]
for k,(n,lv,p,it,d,rm,ore,_) in enumerate(L):
    y=YS[k]-0;r=ramp(rm);q=noise(H,W,k+4,3,8);yy=np.mgrid[:H,:W][0];m=(yy>=y-(0 if k else 0))&(yy<y+49);i=np.clip(1.4+q*.55+dither(H,W)*.6,0,3).astype(int);c.rgb[m]=r[i][m];rn=random.Random(k)
    for _ in range(26):
        a,b=rn.randint(120,474),rn.randint(y+3,y+44);c.at(a,b);c.part([Sm((-4,1),(-2,-3),(3,-3),(4,1),(1,3))],r,out=False,bias=-.15)
    for _ in range(9 if k else 6):
        a,b=rn.randint(126,472),rn.randint(y+5,y+42);c.at(a,b);col=hx(ore);[c.part([E_(u,v,rn.uniform(1.4,2.8))],np.array([col*.5,col*.8,col,np.minimum(col*1.3+20,255)])) for u,v in((0,0),(5,2),(-4,3))[:rn.randint(1,3)]]
    c.at(0,0);c.part([Pg((104,y+45),(W+4,y+45),(W+4,y+50),(104,y+50))],'wood',k=.6,bias=-.1)
c.at(0,0);c.part([Pg((-4,-4),(W+4,-4),(W+4,26),(-4,26))],K.R['s'],k=.2,bias=-.2);c.flat([Pg((16,26),(100,26),(100,H),(16,H))],'#0c0908');[c.part([Pg((x-4,24),(x+4,24),(x+4,H+4),(x-4,H+4))],'wood',k=.5) for x in(14,102)];[c.part([Ln(4,(18,y),(98,y+24))],'wood',bias=-.25) for y in range(36,270,49)];S.I('Mine',c,0,0)
S.T('DEEP LIFT',12,6,160,14,CR,1.8,big=True);S.T('Level %player_level%   $%vault_eco_balance_formatted%',250,9,190,10,GO,1.05,'right',True);K.close(454,2)
def cage():
    c=Cv(84,54);c.at(42,50);c.part([Pg((-34,0),(-34,-4),(34,-4),(34,0))],K.R['p'],k=.6);c.part([Pg((-34,-40),(-26,-48),(26,-48),(34,-40))],K.R['p'],k=.6);[c.part([Pg((q-2,-3),(q-2,-41),(q+2,-41),(q+2,-3))],K.R['p'],k=.8) for q in(-31,31)];c.flat([E_(0,-37,3.4)],'#fff4b8',1);[c.flat([Ln(1,(q,-4),(q,-14))],'#a8640e') for q in range(-24,28,8)];c.flat([Ln(1.4,(-29,-14),(29,-14))],'#f0a020');return c
for k,(n,lv,p,it,d,rm,ore,go) in enumerate(L):
    y=YS[k];v=[('{lift}','==',k+1)];ro=Cv(4,max(1,y-22));ro.at(0,0);ro.part([Pg((0,-2),(4,-2),(4,ro.h+2),(0,ro.h+2))],'steel',k=.6);S.I('Rope',ro,56,24,v);S.I('Cage',cage(),16,y-3,v);S.HEAD(48,y+22,20,vis=v)
    b=[K.f(118,38,'s',m) for m in(0,1)];S.B('Go to '+n.title(),b[0],b[1],124,y+4,['sound:minecraft:block.chain.step;1;0.8',f'set:lift={k+1}'],vis=[('{lift}','!=',k+1)]);S.I(n.title()+' chosen',K.f(118,38,'p'),124,y+4,v);S.IT(it,130,y+9,24);S.T(n,158,y+12,82,9,CR,.8,big=True,vis=[('{lift}','!=',k+1)]);S.T(n,158,y+12,82,9,K.ink,.8,big=True,vis=v,shadow=False)
    ok=[('%player_level%','>=',lv)];S.T(f'Level {lv}' if lv else 'For all',158,y+25,70,9,'#b8f08a',.8,vis=ok+[('{lift}','!=',k+1)]);S.T(f'Level {lv}' if lv else 'For all',158,y+25,70,9,'#5a3408',.8,vis=ok+v,shadow=False);S.T(f'Level {lv}',158,y+25,70,9,'#ff9a88',.8,vis=[('%player_level%','<',lv),('{lift}','!=',k+1)]);S.T(f'Level {lv}',158,y+25,70,9,'#9a1c14',.8,vis=[('%player_level%','<',lv)]+v,shadow=False)
c=K.f(216,120,'s');S.I('Lever board',c,256,84)
for k,(n,lv,p,it,d,rm,ore,go) in enumerate(L):
    v=[('{lift}','==',k+1)];ok=v+[('%player_level%','>=',lv)];no=v+[('%player_level%','<',lv)];S.T(n,264,94,200,14,GO,1.6,'center',True,v);S.T(d,264,113,200,9,CR,1,'center',vis=v);S.T('The ride costs '+(f'${p:,}' if p else 'nothing'),264,127,200,9,SO,.95,'center',vis=v)
    K.B('Ride '+n.title(),276,144,176,46,[f'require:%player_level% >= {lv}|&cThe lift man shakes his head.',f'pay:{p}','sound:minecraft:block.chain.break;1;0.6','sound:minecraft:entity.minecart.riding;0.4;0.8','close','player:{%s}'%go],'GO DOWN',1.9,'p',ok,grow=True);K.off('Too deep',276,144,176,46,f'LEVEL {lv} FIRST',1.2,no)
S.save('kaizer_mines')
