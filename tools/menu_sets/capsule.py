"""Time Capsule: /capsule, a letter to yourself, opened in a week"""
from lib import *
S=Set('timecapsule','caps',10);K=Kit(S,'14402c 206a48 34a470 78dca4 d0fae0','4a3420 6e5030 987448 c4a070 f0d8ac',ink='#1c140c',dark='s')
CR,IN_,DI='#fff8e4','#3a2814','#84683c';BR=ramp('3a2008 6e4212 ac7424 dca848 fce08c')
c=solid(W,H);vgrad(c,ramp('f0a868 f8c88c fce4b4 fff4dc'),0,110,1.2);c.at(400,60);c.flat([E_(0,0,22)],'#fff8d8');c.at(0,0);c.part([Sm((-10,104),(90,84),(190,96),(300,80),(400,94),(490,82),(490,130),(-10,130))],ramp('5a8a4a 80b05c b0d480'),k=.4,out=False)
SO_=[ramp('2c1c10 44301c 604628 7c5e38'),ramp('24180e 3a2818 523a22 6c5030'),ramp('1c140c 2e2014 42301c 584228')]
for k in range(3):c.part([Pg((-5,108+k*56),(W+5,108+k*56),(W+5,H+5),(-5,H+5))],SO_[k],k=.05,tex=.16)
c.part([Pg((-5,102),(W+5,102),(W+5,111),(-5,111))],ramp('2a6a34 46a03e 78c84a b4e868'),k=.6);r=random.Random(4)
for _ in range(60):c.at(r.randint(0,W),r.randint(120,H));c.part([Sm((-5,1),(-3,-4),(3,-4),(5,1),(1,4))],SO_[r.randint(0,2)],bias=.1,out=False)
tree(c,54,106,2);tree(c,440,104,1.5)
for x,p in((54,[(0,0),(-8,16),(-20,30)]),(54,[(2,0),(10,20),(8,40)]),(54,[(0,0),(22,14),(34,34)])):c.at(x,108);c.part([Ln(3,*p)],'wood',out=False)
c.at(110,160);c.part([Sm((-7,-3),(0,-9),(8,-3),(5,5),(-5,5))],'bone');c.at(396,214);c.part([Ln(3,(-12,5),(12,-5))],'bone')
c.at(240,190);c.flat([Sm((-104,76),(-112,-40),(-70,-84),(70,-84),(112,-40),(104,76))],'#140c06')
def cap_(op):
    c=Cv(196,110);c.at(98,60);c.part([Sm((-74,-26),(-84,0),(-74,26),(74,26),(84,0),(74,-26))],BR,k=.8);[c.part([Pg((q-6,-30),(q+6,-30),(q+6,30),(q-6,30))],BR,k=.5,bias=.1) for q in(-58,58)];c.flat([rr(-40,-18,80,36,4)],'#1c0f04');z=c.flat([rr(-37,-15,74,30,3)],'#c8e8d8' if op else '#4a6a5c')
    if op:c.part([Pg((-22,-10),(18,-12),(24,10),(-18,12))],ramp('c0a878 e4d0a0 fff0cc'));[c.flat([Ln(1.2,(-14,-5+q*5),(12,-6+q*5))],'#84683c') for q in range(3)]
    c.flat([Ln(2,(-30,-12),(-22,-12))],'#ffffff');return c
S.page('capsule_home','Time Capsule','capsule',{'cap':''},'#2c1c10');S.I('Earth',c,0,0);S.T('TIME CAPSULE',116,12,250,18,'#6e4212',2.3,'center',True,shadow=False);K.close()
M='{saved:cap_t|-}';IN__=[(M,'!=','-')];NO=[(M,'==','-')];R1=('{ready:cap_wk}','==','true');R0=('{ready:cap_wk}','!=','true')
S.I('Capsule',cap_(1),142,124,IN__);S.I('Empty capsule',cap_(0),142,124,NO)
S.T('Write to yourself. It opens in a week.',116,112,250,9,CR,.95,'center',vis=NO);S.IN('Your letter','cap',108,212,186,24,'What will you want to know?',IN_,'#fff4d4','#c4a070',NO,mx=140);K.B('Bury',300,210,72,28,['require:{cap}x != x|&eThe page is empty.','cooldown:7d@cap_wk|&eThe earth is still fresh. {cooldown:cap_wk}','save:cap_t={cap}','set:cap=','sound:minecraft:block.rooted_dirt.place;1;0.8'],'BURY IT',1.05,'p',NO+[R1],grow=True);K.off('Fresh earth',300,210,72,28,'{cooldown:cap_wk}',.95,NO+[R0])
S.T('It sleeps for {cooldown:cap_wk} more.',116,112,250,9,CR,1,'center',vis=IN__+[R0]);S.T('You will have forgotten it by then.',116,216,250,9,'#c8b088',.95,'center',vis=IN__+[R0])
S.T('It is time.',116,112,250,9,CR,1.1,'center',vis=IN__+[R1]);K.B('Dig up',164,208,152,34,['require:{saved:cap_t|-} != -|&eNothing is buried here.','sound:minecraft:block.rooted_dirt.break;1;0.8','sound:minecraft:block.amethyst_block.chime;1;1','message:&6A week ago you wrote: &f"{saved:cap_t|-}"','console:eco give %player_name% 300','save:cap_t=-'],'DIG IT UP  +$300',1.2,'p',IN__+[R1],grow=True);S.save('kaizer_capsule')
