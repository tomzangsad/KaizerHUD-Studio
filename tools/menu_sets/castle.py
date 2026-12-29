"""Crown & Stone: /castle, build it stone by stone, collect the tax"""
from lib import *
S=Set('crownstone','cast',14);K=Kit(S,'5a1030 901c48 cc3464 f4749c ffc4d8','2a3050 444e78 6874a4 98a4cc ccd4ec',ink='#141828',dark='')
CR,SO,GO='#fff6ea','#b8c0dc','#ffd86a';ST=ramp('4a5068 6c7490 98a0b8 c4cadc eef0f8');RF=ramp('5a1030 901c48 cc3464 f4749c')
B=[('A TENT',0,20),('A WOODEN HALL',1500,80),('A STONE KEEP',8000,260),('WALLS AND GATE',30000,700),('TOWERS',90000,1600),('A ROYAL CASTLE',250000,3600)]
def tower(c,x,y,w,h,roof=True,rm=RF):
    c.at(x,y);c.part([Pg((-w,0),(-w,-h),(w,-h),(w,0))],ST,k=.7)
    if roof:c.part([Pg((-w-4,-h+1),(0,-h-w*2.5),(w+4,-h+1))],rm,k=.7);c.flat([Ln(1.2,(0,-h-w*2.5),(0,-h-w*2.5-9))],'#4a3018');c.part([Pg((0,-h-w*2.5-9),(11,-h-w*2.5-6),(0,-h-w*2.5-2))],K.R['p'],out=False)
    else:c.part([Pg((-w-3,-h),(w+3,-h),(w+3,-h-5),(-w-3,-h-5))],ST,k=.4);[c.part([Pg((q-2.6,-h-4),(q-2.6,-h-10),(q+2.6,-h-10),(q+2.6,-h-4))],ST,k=.5) for q in np.linspace(-w,w,max(2,int(w/4.2)))]
    for q in range(int(h/24)):c.flat([Sm((-2.6,-h+20+q*24),(-2.6,-h+12+q*24),(0,-h+9+q*24),(2.6,-h+12+q*24),(2.6,-h+20+q*24))],'#ffe28a' if q%2 else '#2a2c40')
def castle(k):
    c=Cv(270,190);b=172
    if k==0:c.at(135,b);c.part([Pg((-38,2),(0,-52),(38,2))],K.R['p'],k=.5);c.flat([Pg((-12,2),(0,-34),(12,2))],'#3a0c20');c.flat([Ln(1.4,(0,-52),(0,-64))],'#4a3018');c.part([Pg((0,-64),(14,-60),(0,-55))],'gold');c.at(186,b);c.flat([Sm((-7,2),(-5,-7),(0,-15),(4,-6),(7,2))],'#ff8a2c');c.part([Ln(3,(-9,3),(9,1))],'wood')
    if k==1:house(c,135,b,3.4,roof=RF)
    if k>=2:
        if k==5:[tower(c,135+q*34,b-8,15,88,rm=RF) for q in(-1,1)]
        if k>=4:[tower(c,135+q*62,b,14,84) for q in(-1,1)]
        tower(c,135,b-(6 if k>2 else 0),[0,0,34,32,30,26][k],[0,0,74,86,92,92][k],k>=4)
        if k>=3:
            c.at(0,0);c.part([Pg((44,b),(44,b-38),(226,b-38),(226,b))],ST,k=.12);[c.part([Pg((x,b-37),(x,b-46),(x+8,b-46),(x+8,b-37))],ST,k=.4) for x in range(45,222,15)];[tower(c,x,b,13,56,k>=4) for x in(40,230)]
            c.at(135,b);c.part([Sm((-20,0),(-20,-26),(0,-38),(20,-26),(20,0))],ST,k=.3,bias=.12)
        c.at(135,b);c.flat([Sm((-13,1),(-13,-20),(0,-30),(13,-20),(13,1))],'#24140c');[c.flat([Ln(1.4,(q,1),(q,-24))],'#7a5230') for q in(-7,0,7)]
        if k==5:c.part([Pg((-9,-60),(9,-60),(9,-38),(0,-32),(-9,-38))],K.R['p']);crown(c,135,b-50,5,6)
    return c
N='{saved:cas_n|0}'
S.page('castle_home','Crown and Stone','castle',{},'#7ab4ec');c=solid(W,H);vgrad(c,ramp('5a8ce0 80aeec a8ccf4 d0e6f8 f4f4e8'),0,190,1.2)
for x,y,s in((36,66,1.2),(262,30,1),(290,54,1.2),(440,40,1.4)):cloud(c,x,y,s)
c.at(0,0);c.part([Sm((-10,170),(70,130),(130,158),(210,120),(300,160),(390,126),(490,168),(490,200),(-10,200))],ramp('5a84a0 7aa4b4 a0c4c4'),out=False,k=.4);c.part([Sm((-20,206),(60,186),(150,176),(250,180),(330,196),(500,204),(500,290),(-20,290))],ramp('2a6a34 46a03e 78c84a b4e868'),k=.3);c.part([Sm((128,276),(146,226),(150,200),(166,200),(176,230),(196,276))],ramp('a87c48 cca068 e8c890'),k=.3,out=False)
for x,y,s in((18,212,1.3),(286,206,1.2),(306,222,1.5)):tree(c,x,y,s)
S.I('Valley',c,0,0);S.T('CROWN & STONE',14,11,230,18,CR,2.2,big=True);K.close()
for k in range(6):S.I(B[k][0].title(),castle(k),22,34,[(N,'==',k)])
c=K.f(150,222,'s');S.I('Board',c,322,40);S.T('$%vault_eco_balance_formatted%',328,48,138,10,GO,1.2,'center',True)
for k,(n,p,t) in enumerate(B):
    v=[(N,'==',k)];S.T(n,328,66,138,11,CR,1.15,'center',True,v);S.T(f'brings ${t:,} a day',328,81,138,9,SO,.92,'center',vis=v);cd='cas_tax'
    K.B(f'Tax {k+1}',334,96,126,34,[f'require:{N} == {k}|&eAsk again.',f'cooldown:20h@{cd}|&eThe people paid already. Again in {{cooldown:{cd}}}.','sound:minecraft:entity.experience_orb.pickup;0.8;0.9',f'console:eco give %player_name% {t}'],f'TAX  +${t:,}',1.3,'g',v+[('{ready:%s}'%cd,'==','true')],grow=True)
    if k<5:S.T('NEXT: '+B[k+1][0],326,146,142,9,CR,.95,'center',True,v);S.T(f'${B[k+1][2]:,} a day',328,160,138,9,SO,.95,'center',vis=v);K.B(f'Build {k+2}',334,176,126,44,[f'require:{N} == {k}|&eOne after the other.',f'pay:{B[k+1][1]}',f'save:cas_n={k+1}','sound:minecraft:block.anvil.use;0.6;0.9','sound:minecraft:ui.toast.challenge_complete;0.6;1'],f'BUILD ${B[k+1][1]:,}',1.2,'p',v,grow=True)
    else:S.T('Long live %player_name%!',328,170,138,10,GO,1.1,'center',True,v);S.T('Nothing stands higher.',328,186,138,9,SO,.95,'center',vis=v)
K.off('Tax later',334,96,126,34,'{cooldown:cas_tax}',1.1,[('{ready:cas_tax}','!=','true')]);S.T('{calc:%s+1} of 6'%N,328,234,138,12,CR,1.3,'center',True);S.save('kaizer_castle')
