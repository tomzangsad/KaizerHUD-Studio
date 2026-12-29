"""Night Detective: /case, tell the staff what happened. A Real mouse set in black, white and one yellow lamp"""
from lib import *
S=Set('nightdetective','noir',2);YE='#ffd24a';K=Kit(S,'7a5a08 b88c14 ffd24a ffe88c fffad0','18181c 2c2c32 48484f 74747c b0b0b8',d='3a0c10 6a141c b02430 e05a5a ffb0a8',ink='#101014',dark='p',shape='c',r=2)
G=ramp('0a0a0e 1a1a20 303038 50505a 80808c c0c0c8');WH,SO='#f0f0f4','#9a9aa6'
c=solid(388,216,'#101014');vgrad(c,G[:4],0,150,1)
r=random.Random(7);x=0
while x<388:w=r.randint(18,40);h=r.randint(50,120);c.at(0,0);c.flat([Pg((x,170),(x,170-h),(x+w,170-h),(x+w,170))],G[1]);[c.flat([rr(a,b,3,4,0)],YE if r.random()<.12 else G[3]) for a in range(x+4,x+w-4,7) for b in range(174-h,164,9) if r.random()<.45];x+=w
for q in range(0,170,9):c.at(0,0);c.flat([Pg((0,q),(388,q),(388,q+4),(0,q+4))],G[0]) 
c.at(0,0);c.flat([Pg((118,0),(124,0),(124,170),(118,170)),Pg((262,0),(268,0),(268,170),(262,170))],G[2]);c.part([Pg((-4,158),(392,158),(392,220),(-4,220))],G[:5],k=.12,bias=-.12)
c.at(70,170);c.part([Sm((-46,48),(-44,-6),(-26,-26),(26,-26),(44,-6),(46,48))],G[:4],k=.5);c.flat([Pg((-12,-24),(0,2),(12,-24))],G[5]);c.flat([Pg((-3,-20),(3,-20),(4,2),(0,8),(-4,2))],G[0]);c.part([Pg((-26,-26),(-10,-28),(-2,6),(-18,-6)),Pg((26,-26),(10,-28),(2,6),(18,-6))],G[1:5],k=.4);c.part([Sm((-17,-32),(-18,-54),(18,-54),(17,-32),(8,-20),(-8,-20))],G[2:],k=.7);c.flat([Pg((-20,-62),(20,-62),(20,-45),(-20,-47))],G[0]);c.flat([E_(-6,-43,1.8),E_(7,-43,1.8)],YE,1);c.part([Sm((-36,-56),(-16,-62),(16,-62),(36,-56),(16,-50),(-16,-50))],G[:4],k=.5);c.part([Sm((-20,-58),(-18,-80),(-4,-77),(4,-77),(18,-80),(20,-58))],G[1:5],k=.6);c.flat([Pg((-19.5,-66),(19.5,-66),(20,-59),(-20,-59))],G[0]);c.flat([Ln(2.4,(4,-27),(18,-24))],WH);c.flat([E_(19,-24,1.6)],'#ff8a3c',1)
c.at(0,0);z=c.mask([Pg((330,0),(338,0),(388,170),(240,170))])&(dither(216,388)>-.1);c.rgb[z]=c.rgb[z]*.8+hx(YE)*.13
c.at(0,0);c.part([rr(128,40,252,168,2)],ramp('8a8478 b8b09c dcd4c0 f4eedc'),k=.03,bias=.05);c.part([rr(136,32,70,14,3)],ramp('8a8478 b8b09c dcd4c0 f4eedc'),k=.3);c.flat([Ln(1,(136,62),(372,62))],'#8a8478')
S.page('case_home','Night Detective','case',{'no_who':'','no_what':'Cheating','no_txt':''},mouse=True);S.I('Office at night',c,0,0);S.T('NIGHT DETECTIVE',128,10,190,14,YE,1.7,big=True);K.B('Close',326,9,54,18,['close'],'LEAVE',.85,'s');IK='#1a1a20'
S.T('CASE FILE',138,49,120,10,IK,1.25,big=True,shadow=False);S.T('Only the staff reads it.',270,51,104,9,'#6a6458',.72,'right',shadow=False)
for k,(n,v) in enumerate((('CHEATS','Cheating'),('GRIEF','Griefing'),('CHAT','Bad chat'),('THEFT','Stealing'),('BUG','A bug'))):
    x=136+k*48;on=[('{no_what}','==',v)];K.B(v,x,72,46,18,[CK,'set:no_what='+v],n,.72,'s',[('{no_what}','!=',v)]);S.I(v+' chosen',K.f(46,18,'p'),x,72,on);S.T(n,x,76,46,9,IK,.72,'center',True,on,shadow=False)
S.T('Who was it?',138,95,100,9,'#6a6458',.85,shadow=False);S.IN('Player name','no_who',136,108,236,18,'Player name, if you know it',IK,'#fffcf0','#8a8478');S.T('What did you see?',138,130,140,9,'#6a6458',.85,shadow=False);S.IN('What happened','no_txt',136,144,236,27,'Where and what, in one or two sentences',IK,'#fffcf0','#8a8478',mx=160)
K.B('Hand it in',136,180,236,27-0,['require:{no_txt}x != x|&eWrite what you saw.','cooldown:2m@noir_case|&eOne case after the other. Again in {cooldown:noir_case}.','sound:minecraft:item.book.page_turn;1;0.7','player:helpop [{no_what}] {no_who}: {no_txt}','set:no_txt=','set:no_who=','message:&eThe detective nods. "I will look into it."'],'HAND IT IN',1.35,'p');S.save('kaizer_case')
