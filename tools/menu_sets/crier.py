"""Town Crier: /shout, your words for the whole server"""
from lib import *
S=Set('towncrier','crie',5);K=Kit(S,'6a1c10 a4341c dc5c30 ff9a68 ffd8b8','2c3c5c 48608c 6c8cbc a0bce0 d8e8f8',ink='#241410',dark='')
CR,IN_,DI='#fff4e0','#3a2214','#80603c';PAP=ramp('b08850 d4b078 f0d8a4 fcecc8 fffae4')
S.page('shout_home','Town Crier','shout',{'cry':'','cry_p':'500'},'#7ab8e8');c=solid(W,H);vgrad(c,ramp('5a9ce0 84bcec b4daf4 e4f2f4'),0,170,1.2)
for x,y,s in((60,62,1),(250,24,1),(400,44,1.3)):cloud(c,x,y,s)
r=random.Random(5);x=-6
while x<W:
    w=r.randint(44,64);h=r.randint(86,130);col=ramp(r.choice(['b88a5c dcb888 f8e0b8 fff4dc','8a5a50 b88478 e0b0a0 f8d8c8','7a8a6c a4b490 ccd8b4 ecf4d4','6c7c98 98a8c0 c4d0e0 e8f0f8']));rf=[RF_ for RF_ in(K.R['p'],K.R['s'],ramp('4a2c1c 74482c a06c44 cc986c'))][r.randint(0,2)]
    c.at(x,206);c.part([Pg((0,0),(0,-h),(w,-h),(w,0))],col,k=.08);c.part([Pg((-4,-h),(w/2,-h-w*.62),(w+4,-h))],rf[:4],k=.3)
    for a in(0,w-4,w/2-2):c.flat([Pg((a,0),(a,-h),(a+4,-h),(a+4,0))],'#6a4428')
    for q in range(2):
        for e in(.26,.74):c.flat([rr(w*e-6,-h+14+q*34,12,15,1)],'#4a2c18');c.flat([rr(w*e-4.6,-h+15.4+q*34,9.2,12.2,1)],'#a8dcf0' if (q+int(x))%3 else '#ffe28a')
    x+=w+1
c.at(0,0);c.part([Pg((-5,204),(W+5,204),(W+5,H+5),(-5,H+5))],ramp('5c5650 807870 a49c90 c8c0b0'),k=.1);r=random.Random(3)
for _ in range(70):c.at(r.randint(0,W),r.randint(212,H));c.part([('e',0,0,8,3.4)],ramp('6c665e 90887e b0a89c'),out=False)
def crier(c,x,y,s):
    SK=ramp('a05c3c d08c60 f4bc90 ffdcbc');CT=K.R['p'];c.at(x,y,s);[c.part([Pg((a,0),(a+1,-22),(a+10,-22),(a+10,0))],WHT) or None for a in()];[c.part([Pg((a,-2),(a+1,-24),(a+10,-24),(a+10,-2))],ramp('b8b0a0 dcd4c4 fcf8ec')) for a in(-13,3)];[c.part([Sm((a-3,2),(a-2,-5),(a+9,-5),(a+11,2))],'iron') for a in(-13,3)]
    c.part([Sm((-22,-18),(-24,-46),(-16,-62),(16,-62),(24,-46),(22,-18),(8,-24),(-8,-24))],CT,k=.7);c.flat([Ln(1.6,(0,-60),(0,-26))],'#ffd45a');[c.flat([E_(-4,q,1.5),E_(4,q,1.5)],'#ffd45a') for q in(-54,-46,-38)]
    c.part([Sm((-13,-64),(-14,-80),(0,-89),(14,-80),(13,-64),(0,-55))],SK,k=.8);c.flat([E_(-5,-74,1.6,2.2),E_(5,-74,1.6,2.2)],'#241410');c.flat([Sm((-6,-66),(0,-69),(6,-66),(4,-58),(-4,-58))],'#5a1410');c.flat([Sm((-3,-59),(0,-61),(3,-59))],'#f07868');c.part([E_(0,-70,3,2.6)],SK,bias=.1);[c.part([Sm((q*13,-80),(q*19,-74),(q*18,-62),(q*12,-66))],ramp('b8b0a0 dcd4c4 fcf8ec')) for q in(-1,1)]
    c.part([Sm((-26,-84),(-14,-92),(0,-104),(14,-92),(26,-84),(0,-88))],'iron');c.flat([Ln(1.6,(-24,-85),(0,-89),(24,-85))],'#ffd45a')
    c.part([Ln(8,(18,-52),(32,-64),(36,-82))],CT);c.part([E_(36,-84,4.4)],SK);c.at(x+36*s,y-86*s,s);c.part([Ln(3,(0,0),(3,-12))],'wood');c.part([Sm((-10,-34),(-6,-24),(-1,-12),(7,-10),(15,-19),(22,-26),(6,-34))],'gold',k=.7);c.part([E_(6,-34,3.4)],'gold');c.at(x,y,s);c.part([Ln(8,(-18,-52),(-30,-42),(-22,-34))],CT);c.part([E_(-20,-34,4)],SK)
crier(c,86,250,1.45)
for a in(-.5,-.1,.3):c.at(170,104);c.flat([Ln(2,(14*math.cos(a),14*math.sin(a)),(26*math.cos(a),26*math.sin(a)))],'#fff4a8')
c.at(0,0);c.part([rr(178,58,290,176,3)],PAP,k=.05,bias=.05);[c.part([rr(170,y,306,16,7)],PAP,k=.6,bias=.05) for y in(48,226)];S.I('Market square',c,0,0)
S.T('TOWN CRIER',14,11,190,18,CR,2.2,big=True);K.close();S.T('HEAR YE, HEAR YE!',188,74,270,14,'#a4341c',1.8,'center',True,shadow=False);S.T('Your words go to everybody on the server.',188,94,270,9,DI,.95,'center',shadow=False)
S.IN('Your words','cry',192,110,262,24,'What shall I shout?',IN_,'#fffcf0','#a07840',mx=100)
g=['require:{cry}x != x|&eWrite something first.','cooldown:30m@crier|&eMy throat hurts. Again in {cooldown:crier}.'];R1=('{ready:crier}','==','true');R0=('{ready:crier}','!=','true')
for k,(n,p,pre,s_) in enumerate((('SAY IT',300,'&7[Square] &f%player_name%: &7',1),('SHOUT IT',800,'&6[Crier] &e%player_name%: &f',1.15),('RING THE BELL',2500,'&c&l[HEAR YE] &6%player_name%: &e',1))):
    x=192+k*89;K.B(n.title(),x,144,84,46,g+[f'pay:{p}','sound:minecraft:block.bell.use;1;%.1f'%(1.2-k*.2),'console:broadcast '+pre+'{cry}','set:cry='],n,s_*.95,['s','p','g'][k],[R1],grow=True);S.T(f'${p:,}',x,194,84,10,IN_,1.15,'center',True,shadow=False)
K.off('Sore throat',192,144,262,46,'MY THROAT HURTS: {cooldown:crier}',1.1,[R0]);S.T('Be kind. The guard reads it too.',188,212,270,9,DI,.9,'center',shadow=False);S.save('kaizer_shout')
