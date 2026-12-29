"""Trick Street: /spooky, knock at four doors, fill your bag, trade the sweets"""
from lib import *
S=Set('trickstreet','spoo',7);K=Kit(S,'6a2404 a8400a f07820 ffac54 ffe0b0','2a1444 44246c 6c3ca0 9c6cd0 d4b0f4',g='1c4a14 347a24 64b83c a0e868 dcffb0',ink='#140a1c',dark='p')
CR,SO,OR='#fff0dc','#b090d0','#ffac54';N='{saved:spo_n|0}'
c=solid(W,H);vgrad(c,ramp('140a2c 24104a 40186c 6a2c84 a84c80'),0,230,1.2);c.at(388,50);c.part([E_(0,0,32)],ramp('b8843c e0b45c f8dc90 fff4c8'),k=.25,out=False);[c.flat([E_(a,b,q)],'#e0b45c') for a,b,q in((-10,-8,6),(9,9,7),(8,-13,4))]
for x,y,s in((360,40,1),(408,66,.7),(300,30,.7)):c.at(x,y,s);c.flat([Sm((0,0),(-8,-8),(-20,-4),(-13,1),(-8,6),(-3,3),(0,7),(3,3),(8,6),(13,1),(20,-4),(8,-8))],'#140a1c')
def spook(c,x,k,lit):
    hx_=[ramp('1c1430 2c2048 40305f 584678'),ramp('1c2a24 2c4038 42584c 5c7664'),ramp('341c20 4c2a30 683c44 885860'),ramp('20202c 323244 484860 646480')][k];c.at(x,222);w=[40,44,38,46][k];h=[92,74,104,80][k];c.part([Pg((-w,0),(-w+[3,0,-3,2][k],-h),(w-[2,4,0,-2][k],-h-4),(w,0))],hx_,k=.12);c.part([Pg((-w-6,-h+3),([-6,0,8,-4][k],-h-[44,34,52,30][k]),(w+6,-h-1))],ramp('140c20 241834 38264c 503a68'),k=.3)
    for a,b in((-w*.52,-h*.72),(w*.5,-h*.74),(0,-h-10)):c.at(x+a,222+b);c.flat([rr(-8,-9,16,19,2)],'#0c0614');c.flat([rr(-6.6,-7.6,13.2,16,1)],'#ffb83c' if lit else '#3a2c50');c.flat([Ln(1.3,(0,-8),(0,9)),Ln(1.3,(-7,0),(7,0))],'#0c0614')
    c.at(x,222);c.flat([rr(-13,-40,26,41,3)],'#0c0614');c.part([rr(-11,-38,22,39,2)],['wood',K.R['s'],K.R['p'],'leaf'][k],k=.3);c.flat([E_(6,-18,1.8)],'#ffd45a');c.part([Pg((-18,0),(18,0),(20,4),(-20,4))],'stone')
def pump(c,x,y,s):
    c.at(x,y,s);c.part([E_(-7,-8,7,9),E_(7,-8,7,9)],K.R['p']);c.part([E_(0,-8,8,9.6)],K.R['p'],bias=.05);c.part([Pg((-2,-17),(1,-23),(4,-22),(2,-16))],'leaf');c.flat([Pg((-8,-10),(-5,-14),(-2,-10)),Pg((2,-10),(5,-14),(8,-10)),Pg((-9,-6),(-5,-4),(-2,-6),(2,-4),(5,-6),(9,-6),(5,-1),(-5,-1))],'#fff08c',1)
XS=[62,182,302,416]
for k,x in enumerate(XS):spook(c,x,k,0)
c.at(0,0);c.part([Pg((-5,222),(W+5,222),(W+5,H+5),(-5,H+5))],ramp('1c1828 2e283e 443c56 5c5270'),k=.12)
for x in(122,244,362):c.at(x,226);c.part([Ln(4,(0,0),(0,-66))],'iron');c.flat([rr(-7,-82,14,17,2)],'#ffcf5a',1);c.part([Pg((-10,-82),(0,-92),(10,-82))],'iron')
for x,y,s in((16,236,1),(110,240,.8),(236,238,1.1),(350,240,.9),(468,236,1)):pump(c,x,y,s)
light(c,[(122,150,90,(1.35,1,.6),1),(244,150,90,(1.35,1,.6),1),(362,150,90,(1.35,1,.6),1),(388,50,150,(1,.9,.9),.6)],(.7,.66,.8),.5)
S.page('spooky_home','Trick Street','spooky',{'spo_shop':'0'},'#140a2c');S.I('Street',c,0,0);S.T('TRICK STREET',14,11,230,18,OR,2.3,big=True);K.close()
SW=[3,5,8,4];HR=[1,2,4,1]
for k,x in enumerate(XS):
    a=Cv(112,170);spook(a,56,k,1);a=a if 1 else a
    b=Cv(112,176);spook(b,56,k,1);b2=Cv(112,176);b.at(56,222)
    full=Cv(W,H);spook(full,x,k,1);x0=max(0,x-56);x1=min(W,x+56);p=Cv(x1-x0,176);p.rgb=full.rgb[50:226,x0:x1].copy();p.a=full.a[50:226,x0:x1].copy();cd=f'spo_d{k+1}';f=('{ready:%s}'%cd,'==','true');nf=('{ready:%s}'%cd,'!=','true');z=[('{spo_shop}','==',0)]
    S.I('House with light',p,x0,50,[f])
    K.B(f'Knock {k+1}',x-34,232,68,24,[f'cooldown:{HR[k]}h@{cd}|&5Nobody opens. Try in {{cooldown:{cd}}}.',f'save:spo_n+={SW[k]}','sound:minecraft:block.wooden_door.open;1;0.8','sound:minecraft:entity.witch.celebrate;0.6;1.2',f'message:&6You get &e{SW[k]} sweets&6!'],f'KNOCK +{SW[k]}',.95,'p',[f]+z,grow=True);S.I('Dark house',K.f(68,24,'s'),x-34,232,[nf]+z);S.T('{cooldown:%s}'%cd,x-32,239,64,9,SO,.95,'center',vis=[nf]+z)
c=Cv(26,26);c.at(13,13);c.part([Pg((-13,-6),(-6,0),(-13,6)),Pg((13,-6),(6,0),(13,6))],K.R['s']);c.part([E_(0,0,8)],K.R['p'],k=.8);S.I('Sweet',c,252,6);S.T(N,282,13,50,14,CR,1.8,big=True);K.B('Trade',336,8,92,26,[CK,'set:spo_shop=1'],'TRADE',1.2,'s',[('{spo_shop}','==',0)]);op=[('{spo_shop}','==',1)]
c=K.f(330,176,'s');S.I('Shop',c,75,44,op);S.T('SWEETS FOR ...',83,55,314,13,OR,1.6,'center',True,op)
for k,(it,n,q,p_) in enumerate((('carved_pumpkin','Pumpkin head',1,10),('jack_o_lantern','Lights',8,15),('bat_spawn_egg','A bat',1,25),('cobweb','Cobwebs',8,30),('totem_of_undying','Second life',1,80),('skeleton_skull','Old friend',1,50))):
    x=86+k%3*104;y=74+k//3*62;S.I('Tray',K.f(100,58,'x'),x,y,op);S.IT(it,x+6,y+6,24,op);S.T(n,x+33,y+9,64,9,CR,.72,vis=op);S.T(f'x{q}',x+33,y+20,60,9,'#dcd0ec',.85,vis=op);K.B('Trade for '+n,x+8,y+34,84,19,[f'require:{N} >= {p_}|&5Not enough sweets.',f'save:spo_n-={p_}','sound:minecraft:entity.villager.yes;0.6;1.2',f'console:minecraft:give %player_name% minecraft:{it} {q}'],f'{p_} SWEETS',.85,'p',op)
K.B('Back to the street',170,197,140,18,[CK,'set:spo_shop=0'],'BACK TO THE STREET',.8,'d',op);S.save('kaizer_spooky')
