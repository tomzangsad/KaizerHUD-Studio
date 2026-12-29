"""Pharaoh's Gate: /code, gift codes behind a stone door"""
from lib import *
S=Set('pharaohgate','tomb',12);K=Kit(S,'6a3c0c aa6c18 e8a834 ffd870 fff4c4','0c3a4a 146474 2c98a4 68c8c8 b8f0e8',ink='#1c1008',dark='p',shape='c',r=5)
CR,SO,GO='#fff0cc','#d0a870','#ffd45a';SD=ramp('3a2414 5e3e22 8a6236 b88a50 dcb47a f4d8a4')
CODES=[('WELCOME',500,'$500'),('SUMMER',1000,'$1,000'),('PHARAOH',2500,'$2,500')]
def glyphs(c,x,y,n,col,seed=1,v=False):
    r=random.Random(seed)
    for k in range(n):
        c.at(x+(0 if v else k*15),y+(k*15 if v else 0),.9);q=r.randint(0,5)
        [lambda:(c.flat([Ln(1.4,(-5,0),(0,-3),(5,0),(0,3),(-5,0)),E_(0,0,1.3)],col),c.flat([Ln(1.2,(0,3),(0,6),(3,6))],col)),lambda:c.flat([Ln(1.4,(0,5),(0,-1),(-3,-4),(0,-6),(3,-4),(0,-1)),Ln(1.4,(-4,1),(4,1))],col),lambda:c.flat([Ln(1.4,(-5,3),(-2,-3),(0,1),(3,-4),(5,3))],col),lambda:c.flat([Ln(1.4,(-4,4),(-4,-2),(0,-5),(3,-2),(1,1),(4,4))],col),lambda:(c.flat([E_(0,0,4)],col),c.flat([E_(0,0,2.4)],SD[1])),lambda:c.flat([Ln(1.4,(-5,-2),(5,-2)),Ln(1.4,(-5,2),(5,2)),Ln(1.4,(-3,-5),(-3,5))],col)][q]()
def tomb():
    c=solid(W,H,'#3a2414')
    for j in range(8):
        for i in range(-1,8):c.at(i*68+(j%2)*34,j*36);c.part([rr(0,0,67,35,2)],SD,k=.08,bias=-.2,tex=.08)
    for x in(34,446):
        c.at(x,0);c.part([Pg((-22,0),(22,0),(20,H),(-20,H))],SD,k=.5,tex=.06);[c.part([Pg((-25,q),(25,q),(25,q+7),(-25,q+7))],K.R['s'] if q in(20,220) else K.R['p'],k=.6) for q in(12,20,220,228)];glyphs(c,x,46,11,'#5e3418',x,True)
    for x in(82,398):torch(c,x,110)
    c.at(0,0);c.part([Pg((-5,250),(W+5,250),(W+5,H+5),(-5,H+5))],SD,k=.3,bias=-.15);return c
def eye(c,x,y,s):c.at(x,y,s);c.part([Sm((-24,0),(-8,-11),(12,-10),(26,0),(10,8),(-10,8))],ramp('c8a878 f0dcb0 fff8e0'),k=.4);c.part([E_(1,-1,8)],K.R['s'],k=.6);c.flat([E_(1,-1,3.8)],'#0c1416');c.flat([E_(-1.4,-3.6,1.4)],'#ffffff');c.flat([Ln(3,(-24,0),(-8,-12),(12,-11),(27,0),(36,2)),Ln(3,(-26,-13),(-8,-20),(14,-19),(30,-10)),Ln(2.6,(0,8),(-4,24)),Ln(2.6,(8,8),(18,20),(28,20),(28,14),(23,14))],'#14303a')
S.page('code_home',"Pharaoh's Gate",'code',{'code_in':'','code_1':CODES[0][0],'code_2':CODES[1][0],'code_3':CODES[2][0]},'#3a2414');c=tomb();c.at(240,250)
c.part([Pg((-104,0),(-96,-206),(96,-206),(104,0))],SD,k=.12,bias=.06);c.part([Pg((-118,-200),(-126,-224),(126,-224),(118,-200))],SD,k=.4,bias=.1);c.flat([Pg((-88,0),(-82,-192),(82,-192),(88,0))],'#140a06');c.part([Pg((-85,0),(-79,-189),(79,-189),(85,0))],ramp('4a3420 6e5030 987444 c09a60'),k=.05,tex=.1);c.flat([Ln(1.6,(0,-1),(0,-189))],'#24140a')
glyphs(c,170,34,10,'#7a3a14',9);eye(c,232,86,1.6);light(c,[(82,104,140,(1.35,.95,.5),1),(398,104,140,(1.35,.95,.5),1),(240,110,130,(1.1,.95,.7),.7)],(.46,.42,.46),.78);S.I('Gate',c,0,0);K.close(452,6)
S.T('SAY THE WORD',156,132,168,14,GO,1.7,'center',True);S.IN('Your code','code_in',168,152,144,22,'Write your code',GO,'#1a0e08','#c8923c',mx=24)
ok=[]
for k,(w,m,t) in enumerate(CODES):
    q=f'code_u{k+1}';hit=[('{code_in}','==','{code_%d}'%(k+1))];ok.append(hit)
    K.B(f'Open {k+1}',168,180,144,34,['require:{code_in} == {code_%d}|&cNothing moves.'%(k+1),f'limit:1@{q}|&eYou used this word already.','set:code_in=','sound:minecraft:block.iron_door.open;0.8;0.5','sound:minecraft:ui.toast.challenge_complete;0.6;1',f'console:eco give %player_name% {m}',f'message:&6The gate opens. You find &e{t}&6.'],'OPEN THE GATE',1.2,'p',hit,grow=True)
no=[('{code_in}','!=','{code_%d}'%(k+1)) for k in range(3)];K.B('Wrong word',168,180,144,34,['sound:minecraft:block.stone.break;1;0.6','message:&cNothing moves. Is the word right?'],'OPEN THE GATE',1.2,'s',no)
S.T('Words come from our Discord and events.',140,222,200,9,CR,.85,'center');S.save('kaizer_code')
