"""Madame Luna: /tarot, one card a day, and it comes true for a while"""
from lib import *
S=Set('madameluna','taro',11);K=Kit(S,'5a3408 966014 dca434 ffd878 fff4cc','3a0c4a 62187a 963cae c878dc f0c0fc',ink='#1c0a20',dark='p')
CR,SO,GO='#ffeef8','#d8a8d8','#ffd878'
CD=[('THE SUN','Luck smiles at you','luck',1200,'#ffc83c'),('THE MOON','You see in the dark','night_vision',1200,'#a8b8ff'),('THE TOWER','You stand like stone','resistance',600,'#c88858'),('THE STAR','You heal slowly','regeneration',120,'#7ce8e0'),('THE WHEEL','Your feet are quick','speed',900,'#ff8a5a'),('THE MOUNTAIN','Your arm is strong','strength',600,'#a0d868')]
def tent():
    c=solid(W,H,'#340e48')
    for k in range(-1,13):c.at(0,0);c.flat([Pg((240+(k*48-288)*.12,-40),(240+(k*48+48-288)*.12,-40),(k*48+48-48,H),(k*48-48,H))],'#4a1460' if k%2 else '#6a1c78')
    for x in range(-10,W,34):c.at(x,0);c.part([Sm((0,-4),(34,-4),(34,16),(17,30),(0,16))],K.R['p'],k=.4,bias=-.08);c.flat([E_(17,30,2.4)],'#fff4cc')
    c.at(0,0);c.part([Sm((-20,226),(120,206),(240,202),(360,206),(500,226),(500,290),(-20,290))],ramp('24083a 3c1058 581c7c 7a34a0'),k=.16,bias=-.02);[c.flat([Sm((x,218-abs(240-x)*-.02),(x+8,214),(x+16,220),(x+8,226))],'#dca434') for x in()]
    for x in(34,446):c.at(x,222);c.part([Pg((-6,2),(-6,-24),(6,-24),(6,2))],'bone',k=.7);c.flat([Sm((-3,-25),(0,-40),(3,-25))],'#ffb52c',1);c.flat([E_(0,-28,1.4,3)],'#fff8dc',1);c.part([rr(-10,1,20,5,2)],K.R['p'])
    return c
def ball(c,x,y,r):c.at(x,y);c.part([E_(0,0,r)],ramp('2c1a6a 5034a8 8860e0 c8a4ff f4e4ff'),k=1);[c.flat([Ln(2,*[(r*.7*math.cos(t*.4+q)*(t/9),r*.6*math.sin(t*.4+q)*(t/9)) for t in range(1,10)])],col) for q,col in((0,'#f0c8ff'),(2.1,'#a8e4ff'),(4.2,'#ffb8e0'))];c.flat([E_(-r*.4,-r*.45,r*.16,r*.24)],'#ffffff');c.part([Pg((-r*.6,r*.86),(r*.6,r*.86),(r*.85,r*1.24),(-r*.85,r*1.24))],K.R['p'],k=.5)
def backc(hv=0):
    c=Cv(78,116);c.at(0,0);c.part([rr(1,1,76,114,6)],K.R['p'],k=.12,bias=.1 if hv else 0);c.flat([rr(6,6,66,104,3)],'#2c0c44');c.flat([rr(8,8,62,100,2)],'#4a1a68' if not hv else '#642488');c.at(39,58)
    for q in range(12):a=q*math.pi/6;c.flat([Pg((13*math.cos(a-.12),13*math.sin(a-.12)),((30 if q%2 else 23)*math.cos(a),(30 if q%2 else 23)*math.sin(a)),(13*math.cos(a+.12),13*math.sin(a+.12)))],'#dca434')
    c.part([E_(0,0,13)],K.R['p'],k=.3);c.flat([Sm((-9,0),(0,-6),(9,0),(0,6))],'#fff4dc');c.flat([E_(0,0,3.4)],'#4a1a68');[star(c,39+a,58+b,4,K.R['p'],False) for a,b in((-22,-40),(22,-40),(-22,40),(22,40))];return c
def face(k):
    n,d,ef,s,col=CD[k];c=Cv(78,116);r=np.array([hx(col)*.4,hx(col)*.7,hx(col),np.minimum(hx(col)*1.25+18,255)]);c.at(0,0);c.part([rr(1,1,76,114,6)],K.R['p'],k=.12);c.flat([rr(6,6,66,104,3)],'#fff4dc');z=c.flat([rr(9,9,60,80,2)],hx(col)*.32);c.at(39,50)
    if k==0:[c.flat([Pg((15*math.cos(a-.16),15*math.sin(a-.16)),(28*math.cos(a),28*math.sin(a)),(15*math.cos(a+.16),15*math.sin(a+.16)))],col,clip=z) for a in np.arange(0,6.2,.524)];c.part([E_(0,0,15)],r,k=.8);c.flat([E_(-5,-2,1.6),E_(5,-2,1.6),Ln(1.4,(-5,5),(0,7),(5,5))],'#3a1c08')
    if k==1:c.part([Sm((8,-24),(-12,-20),(-20,0),(-12,20),(8,24),(-3,10),(-5,-8))],r,k=.6);star(c,55,36,5,r);star(c,58,64,3.5,r)
    if k==2:c.part([Pg((-13,34),(-11,-14),(11,-14),(13,34))],r);[c.part([Pg((q-3,-14),(q-3,-21),(q+3,-21),(q+3,-14))],r) for q in(-9,0,9)];c.flat([rr(-3,-6,6,10,2),rr(-3,14,6,10,2)],'#fff0a0')
    if k==3:star(c,39,46,21,r);[star(c,a,b,4,r,False) for a,b in((18,22),(60,24),(20,76),(59,78))]
    if k==4:
        q=c.part([E_(0,0,22)],r,k=.2);c.flat([E_(0,0,16)],hx(col)*.32);[c.part([Ln(4,(0,0),(18*math.cos(a),18*math.sin(a)))],r) for a in np.arange(0,6.2,.785)];c.part([E_(0,0,5)],K.R['p'])
    if k==5:c.part([Pg((-30,34),(-8,-12),(2,4),(14,-22),(30,34))],r,clip=z,k=.5);c.flat([Pg((6,-8),(14,-22),(20,-6),(14,-9),(11,-3))],'#ffffff',clip=z)
    return c
S.page('tarot_home','Madame Luna','tarot',{},'#4a1460');c=tent();light(c,[(34,190,130,(1.35,.95,.7),.9),(446,190,130,(1.35,.95,.7),.9),(240,130,190,(1.15,.95,1.3),1)],(.5,.42,.58),.75);S.I('Tent',c,0,0)
b=Cv(64,74);ball(b,32,32,26);S.I('Crystal ball',b,208,186,loop='pulse',ms=3600);S.T('MADAME LUNA',130,36,220,16,GO,2,'center',True);K.close()
R1=('{ready:tar_day}','==','true');R0=('{ready:tar_day}','!=','true')
S.T('Three cards. One is for you today.',110,58,260,9,CR,1,'center',vis=[R1])
for k in range(3):
    n='{saved:tar_n|0}*5+%d'%(k*2+1);acts=['cooldown:20h@tar_day|&dThe cards are asleep. Come back in {cooldown:tar_day}.','save:tar_n+=1','save:tar_c={calc:%s-6*floor((%s)/6)}'%(n,n),'sound:minecraft:item.book.page_turn;1;0.8','sound:minecraft:block.enchantment_table.use;0.8;1.2']
    S.B(f'Card {k+1}',backc(),backc(1),88+k*113,74,acts,vis=[R1],grow=True)
for k,(n,d,ef,s,col) in enumerate(CD):
    v=[R0,('{saved:tar_c|0}','==',k)];S.I(n.title(),face(k),100,68,v,loop='float',ms=4000);S.T(n,100,160,78,9,'#3a1040',.72,'center',True,v,shadow=False);S.I('Words',K.f(190,80,'s'),200,84,v);S.T(n,206,94,178,13,GO,1.5,'center',True,v);S.T(d+'.',206,112,178,9,CR,1,'center',vis=v)
    q='{saved:tar_u|0}';K.B('Take '+n.title(),222,126,146,28,['require:%s < {saved:tar_n|0}|&dYou took it already.'%q,'save:tar_u={saved:tar_n|0}','sound:minecraft:block.beacon.activate;0.7;1.4',f'console:minecraft:effect give %player_name% minecraft:{ef} {s} 0'],'MAKE IT TRUE',1.2,'p',v+[(q,'<','{saved:tar_n|0}')],grow=True);S.T('It is true now. Next card in {cooldown:tar_day}',200,136,190,9,SO,.7,'center',vis=v+[(q,'>=','{saved:tar_n|0}')])
S.save('kaizer_tarot')
