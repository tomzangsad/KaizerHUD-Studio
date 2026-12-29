"""Thirty Steps: /climb, one step up the mountain every day"""
from lib import *
S=Set('thirtysteps','clim',7);K=Kit(S,'7a2410 b43c1c f0683c ffa078 ffdcc8','20385c 345684 5480b8 8cb4e0 d4e8fc',ink='#141c2c',dark='')
CR,SO,GO='#fff8f0','#b0ccec','#ffd860';N='{saved:cli_n|0}'
c=solid(W,H);vgrad(c,ramp('2c4a8c 4a74bc 7ca8dc b4d4f0 fce4d0'),0,H,1.2);[cloud(c,x,y,s) for x,y,s in((60,60,1.2),(420,44,1.1),(452,120,1.4),(30,140,1.5))]
RK=ramp('2c3450 465478 6c7ca4 9cacc8 ccd8e8');c.at(0,0);c.part([Pg((-10,276),(70,196),(130,170),(170,110),(214,70),(240,22),(272,66),(306,104),(350,160),(410,196),(490,276))],RK,k=.6,tex=.12);c.part([Pg((190,92),(214,70),(240,22),(272,66),(292,90),(278,86),(266,100),(250,84),(238,104),(222,84),(206,98))],ramp('b4c8e4 dce8f8 ffffff'),k=.5,out=False)
for x,y,s in((40,250,1),(86,240,1.2),(400,246,1.2),(440,256,1),(120,256,.9)):tree(c,x,y,s,ramp('123a34 1c5a48 2f7a58 58a474'))
KEYP=[(76,248),(200,236),(330,226),(352,190),(270,178),(166,172),(172,142),(244,134),(304,124),(284,98),(218,90),(232,58),(240,34)];path=smooth([KEYP[0]]+KEYP+[KEYP[-1]],10)[10:130];st=[path[int(q*(len(path)-1)/30)] for q in range(31)]
c.at(0,0);c.flat([Ln(3,*path)],'#e8c890');c.flat([Ln(1.2,*path)],'#a87c48')
S.page('climb_home','Thirty Steps','climb',{},'#4a74bc');S.I('Mountain',c,0,0);S.T('THIRTY STEPS',14,11,230,18,CR,2.2,big=True);K.close()
CA={5:('$500','console:eco give %player_name% 500'),10:('8 gold',"console:minecraft:give %player_name% minecraft:gold_ingot 8"),15:('$1,500','console:eco give %player_name% 1500'),20:('4 diamonds','console:minecraft:give %player_name% minecraft:diamond 4'),25:('$3,000','console:eco give %player_name% 3000'),30:('Netherite','console:minecraft:give %player_name% minecraft:netherite_ingot 1')}
def camp(on):
    c=Cv(28,26);c.at(14,23);c.part([Pg((-11,1),(0,-15),(11,1))],K.R['p'] if on else ramp('5a6484 8490ac b0bcd0'),k=.5);c.flat([Pg((-3.4,1),(0,-9),(3.4,1))],'#24140c');c.flat([Ln(1,(0,-15),(0,-21))],'#4a3018');c.part([Pg((0,-21),(7,-18.6),(0,-16))],'gold' if on else ramp('5a6484 8490ac b0bcd0'),out=False);return c
dot=lambda on:(lambda z:(z.at(5,5),z.part([E_(0,0,3.6)],K.R['p'] if on else ramp('8a94b0 c4ccdc f4f8ff')),z)[-1])(Cv(10,10))
for q in range(1,31):
    x,y=st[q]
    if q in CA:S.I('Camp reached',camp(1),int(x)-14,int(y)-20,[(N,'>=',q)]);S.I('Camp',camp(0),int(x)-14,int(y)-20,[(N,'<',q)])
    else:S.I('Step done',dot(1),int(x)-5,int(y)-5,[(N,'>=',q)]);S.I('Step',dot(0),int(x)-5,int(y)-5,[(N,'<',q)])
for q in range(31):x,y=st[q];S.HEAD(int(x)-7,int(y)-22,14,vis=[(N,'==',q)])
c=K.f(128,60,'s');S.I('Board',c,344,40);S.T(N+' / 30',350,48,116,16,GO,2,'center',True)
for lo,hi in((0,5),(5,10),(10,15),(15,20),(20,25),(25,30)):S.T(f'Camp {hi}: {CA[hi][0]}',348,72,120,9,CR,.9,'center',vis=[(N,'>=',lo),(N,'<',hi)])
S.T('You see the whole world.',348,72,120,9,CR,.78,'center',vis=[(N,'>=',30)]);R1=('{ready:cli_day}','==','true');R0=('{ready:cli_day}','!=','true')
cd=['cooldown:20h@cli_day|&eRest first. The next step in {cooldown:cli_day}.'];sn=['sound:minecraft:block.snow.step;1;0.9']
K.B('Step',176,236,128,28,[f'require:{N} < 30|&eYou are at the top.']+cd+[f'save:cli_n+=1']+sn+['console:eco give %player_name% 50'],'ONE STEP  +$50',1.15,'p',[R1,(N,'<',30)]+[(N,'!=',q-1) for q in CA],grow=True)
for q,(t,a) in CA.items():K.B(f'Step to camp {q}',176,236,128,28,[f'require:{N} == {q-1}|&eNot yet.']+cd+[f'save:cli_n={q}','sound:minecraft:ui.toast.challenge_complete;0.6;1.1',a],'REACH THE CAMP!',1.1,'g',[R1,(N,'==',q-1)],grow=True)
K.off('Rest',176,236,128,28,'REST  {cooldown:cli_day}',1,[R0,(N,'<',30)]);K.B('Again',176,236,128,28,[f'require:{N} >= 30|&eNot yet.','save:cli_n=0','sound:minecraft:item.elytra.flying;0.4;1.6'],'FLY DOWN, AGAIN',1.05,'s',[(N,'>=',30)]);S.save('kaizer_climb')
