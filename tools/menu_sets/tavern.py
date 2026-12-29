"""Adventurer's Tavern: /welcome, the first menu of a new player"""
from lib import *
S=Set('tavern','tav',7)
CREAM,INK,DIM,GOLD='#ffeccb','#2e160c','#7a5236','#ffc84a'
OAK=ramp('24100a 42200f 6b371a 965428 bd7a42');PAP=ramp('b88a50 d8b478 f0d8a0 fcecc8 fffadf');STN=ramp('2a2226 40363a 5c5052 7c6e6c')
def wood_(w,h,hv=0,rm=OAK):
    c=Cv(w,h);c.at(0,0);c.part([rr(0,0,w,h,4)],rm,k=.25,bias=.12 if hv else 0);[c.flat([Ln(1,(6+(y*5)%11,y),(w-8-(y*3)%14,y))],rm[1] if not hv else rm[2]) for y in range(6,h-5,6)];[c.flat([E_(x,y,1.2)],'#caa060') for x in(5,w-5) for y in((5,h-6) if h>24 else (h/2,))];return c
def AMB(w,h,m=0):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,4)],INK);c.flat([rr(1,1,w-2,h-2,3)],'#8a4210');q=c.flat([rr(1,1,w-2,h-5,3)],'#ffb63c' if not m else '#ffd060');yy=np.mgrid[:h,:w][0];l=q&(yy+dither(h,w)*5>h*.5);c.rgb[l]=hx('f0962a') if not m else hx('ffb63c');c.rgb[1,4:w-4]=hx('ffeaa0');return c
GRN=lambda w,h,m=0:wood_(w,h,m,ramp('143018 24522a 3a7a3a 5ca850 8ed070'))
def GRY(w,h):return wood_(w,h,0,ramp('241e1e 3a3230 544a46 6e625c 8a7c74'))
def BT(n,x,y,w,h,acts,t,sc=1,f=wood_,vis=(),tip='',grow=False):d=f is AMB;return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,INK if d else CREAM,sc,vis,tip,grow,shadow=not d)
def closer(m):c=wood_(22,22,m,WX);cross(c,11,11,CREAM,3.6);return c
WX=ramp('3a0a10 6b1020 a31c2a d8383a ff7a5c')
def bk(m):c=wood_(22,22,m);arrowl(c,10.5,11,CREAM);return c
def mug(c,x,y,s=1):c.at(x,y,s);c.part([Ln(2.4,(6,-10),(11,-9),(11,-3),(6,-2))],'iron');c.part([Pg((-7,0),(-7,-12),(7,-12),(7,0))],OAK);c.flat([Pg((-7,-3),(7,-3),(7,-2),(-7,-2)),Pg((-7,-9),(7,-9),(7,-8),(-7,-8))],'#caa060');c.part([E_(-4,-13,4),E_(1,-14,4.6),E_(5,-13,3.4)],PAP,out=False,bias=.2)
def bottle(c,x,y,col,s=1):c.at(x,y,s);c.part([Pg((-3.4,0),(-3.4,-10),(-1.4,-13),(-1.4,-18),(1.4,-18),(1.4,-13),(3.4,-10),(3.4,0))],np.array([hx(col)*.4,hx(col)*.7,hx(col),np.minimum(hx(col)*1.4,255)]));c.flat([Pg((-2.4,-7),(2.4,-7),(2.4,-3),(-2.4,-3))],'#f0d8a0')
def lantern(c,x,y,s=1):c.at(x,y,s);c.flat([Ln(1.2,(0,-40/s),(0,-12))],INK);c.part([Pg((-6,-11),(0,-15),(6,-11))],'iron');c.flat([Pg((-5,-11),(5,-11),(5,1),(-5,1))],'#ffcf5a',1);c.flat([E_(0,-4,2.6,4)],'#fffbe0',1);c.flat([Ln(1,(-5,-11),(-5,1)),Ln(1,(5,-11),(5,1)),Ln(1,(0,-11),(0,-9))],INK);c.part([Pg((-7,1),(7,1),(5,4),(-5,4))],'iron')
def keeper(c,x,y,s):
    """the host behind the bar"""
    SK=ramp('7a3e24 b06a40 dc9a68 f4c094');HR=ramp('3a1408 6a2a10 9c4a1c c8742e');c.at(x,y,s)
    c.part([Sm((-26,2),(-27,-20),(-17,-32),(17,-32),(27,-20),(26,2))],ramp('b8a888 dccca8 f4e8cc ffffff'));c.part([Pg((-13,2),(-14,-22),(-9,-31),(9,-31),(14,-22),(13,2))],ramp('143018 24522a 3a7a3a 5ca850'));c.part([Sm((-11,-34),(-12,-52),(0,-60),(12,-52),(11,-34),(0,-26))],SK)
    c.part([Sm((-14,-50),(-13,-60),(0,-67),(13,-60),(14,-50),(9,-55),(-9,-55))],HR);c.part([Sm((-12,-41),(-6,-38),(0,-40),(6,-38),(12,-41),(11,-26),(0,-16),(-11,-26))],HR);c.flat([Sm((-4,-34),(0,-33),(4,-34),(0,-30))],'#6a1a14')
    for q in(-1,1):c.flat([E_(q*4.6,-46,1.5,2)],INK);c.flat([Ln(1.6,(q*7.4,-50),(q*2.6,-50.6))],HR[0]);c.part([E_(q*12.4,-44,2.2,3)],SK)
    c.part([E_(0,-42,2.6,2.2)],SK,bias=.1);c.part([Ln(8,(-22,-22),(-24,-8),(-12,-3))],ramp('b8a888 dccca8 f4e8cc ffffff'));c.part([Ln(8,(22,-22),(27,-10),(24,-1))],ramp('b8a888 dccca8 f4e8cc ffffff'));c.part([E_(-10,-3,4),E_(24,1,4)],SK)
def inn(extra=None,bar=True,seed=4):
    c=Cv(W,H);c.at(0,0);c.part([Pg((-5,-5),(W+5,-5),(W+5,H+5),(-5,H+5))],ramp('3a2018 4e2c20 66402c 80543a'),k=.05,bias=-.15,tex=.12)
    for x in(0,118,236,354,472):c.part([Pg((x-6,-3),(x+6,-3),(x+6,H),(x-6,H))],OAK,k=.5,bias=-.1)
    c.part([Pg((-5,-4),(W+5,-4),(W+5,9),(-5,9))],OAK,k=.5)
    L=[]
    if extra:L+=extra(c) or []
    light(c,L,(.5,.46,.55),.72);return c
V={'tav_server':'YOUR SERVER','tav_start':'warp survival','tav_discord':'discord.gg/yourserver','tav_web':'www.yourserver.net','tav_vote':'www.yourserver.net/vote','tav_shop':'shop.yourserver.net'}
# 1 the tavern
S.page('tavern_home','Welcome','welcome',V,'#24100a')
def ex(c):
    # shelves
    for y in(78,112):
        c.at(0,0);c.part([Pg((128,y),(352,y),(352,y+5),(128,y+5))],OAK,k=.5,bias=.08);r=random.Random(y)
        for k in range(16):
            x=138+k*13.6
            if 196<x<286 and y>90:continue
            [lambda:bottle(c,x,y,r.choice(['#4a9a5a','#c8502c','#4a7ac0','#c89a2c','#8a4a9a'])),lambda:mug(c,x,y,.8),lambda:bottle(c,x,y,r.choice(['#4a9a5a','#c8502c','#d8b04a']),.85)][k%3]()
    keeper(c,240,176,1.5)
    c.at(0,0);c.part([Pg((112,170),(368,170),(368,180),(112,180))],OAK,k=.5,bias=.14);c.part([Pg((118,180),(362,180),(362,276),(118,276))],OAK,k=.06,bias=-.04)
    for x in range(134,360,20):c.flat([Ln(1.4,(x,182),(x,270))],'#24100a')
    for x,y,s in((150,170,1.15),(168,172,1),(322,171,1.15)):mug(c,x,y,s)
    lantern(c,140,46,1.2);lantern(c,340,46,1.2)
    return [(140,42,120,(1.35,.95,.5),1),(340,42,120,(1.35,.95,.5),1),(240,130,120,(1.1,.8,.55),.7),(50,150,90,(1.1,.7,.4),.5),(430,150,90,(1.1,.7,.4),.5)]
S.I('Tavern',inn(ex),0,0)
def banner(w,h):
    c=Cv(w,h);c.at(0,0);c.part([Pg((0,6),(22,2),(22,h-8),(0,h-2),(8,h/2))],WX,k=.3,bias=-.12);c.part([Pg((w,6),(w-22,2),(w-22,h-8),(w,h-2),(w-8,h/2))],WX,k=.3,bias=-.12);c.part([rr(14,0,w-28,h-6,3)],WX,k=.3);c.flat([Ln(1,(20,4),(w-20,4)),Ln(1,(20,h-11),(w-20,h-11))],'#ffc84a');return c
S.I('Banner',banner(248,46),116,182);S.T('WELCOME, %player_name%',132,190,216,12,CREAM,1.5,'center',True);S.T('{tav_server}',132,206,216,9,GOLD,.95,'center',True)
def hang(m,k,w=104,h=48):
    c=Cv(w,h+12);c.at(0,0);[c.flat([Ln(1.6,(x,0),(x,14))],'#8a7a70') for x in(18,w-18)];b=wood_(w,h,m);t=b.a;c.rgb[12:][t]=b.rgb[t];c.a[12:]|=t;x,y=20,36
    if k==0:c.at(x,y);c.part([Pg((-9,-11),(9,-11),(9,11),(-9,11))],PAP,k=.3);[c.flat([Ln(1.4,(-6,q),(-4.4,q+2),(-2,q-2))],'#3a7a3a') for q in(-6,0,6)];[c.flat([Ln(1.2,(1,q),(6,q))],DIM) for q in(-6,0,6)]
    if k==1:c.at(x,y);c.part([Pg((-10,-11),(8,-11),(8,9),(-10,9))],WX,k=.3);c.part([Pg((-10,9),(8,9),(10,12),(-8,12))],PAP);c.part([E_(-1,-2,4)],'gold')
    if k==2:c.at(x,y);c.part([Ln(3,(-9,9),(0,-9),(9,9))],OAK);c.part([Pg((-6,-12),(8,-12),(8,-3),(-6,-3))],'gold') if 0 else None;c.part([Sm((-9,2),(-7,-9),(7,-9),(9,2),(4,7),(-1,5),(-6,11),(-5,5))],PAP);[c.flat([E_(q,-1.6,1.3)],INK) for q in(-4,0,4)]
    if k==3:c.at(x,y);[(c.part([E_(a,b,4.6)],'steel',k=.6),c.flat([E_(a,b,2)],'#5a3018')) for a,b in((-5,3),(5,-3))];c.part([Ln(3,(-2,1.4),(2,-1.4))],'steel')
    return c
for k,(n,p) in enumerate((('FIRST STEPS','tavern_steps'),('THE RULES','tavern_rules'),('GET HELP','tavern_help'),('LINKS','tavern_links'))):
    x=6 if k<2 else 370;y=60+k%2*70;S.B(n.title(),hang(0,k),hang(1,k),x,y,[CK,'open:'+p]);S.T(n,x+34,y+32,66,9,CREAM,.88,'center',True)
BT('Start',148,229,184,34,[OK,'close','player:{tav_start}'],'START PLAYING',1.7,AMB,grow=True);S.B('Close',closer(0),closer(1),452,6,['close'])
def frame(t):S.B('Back',bk(0),bk(1),6,12,[CK,'open:tavern_home']);S.T(t,35,15,260,16,CREAM,2,big=True);S.B('Close',closer(0),closer(1),452,12,['close'])
# 2 first steps: notes on a board
STEP=[('DIG','Break 10 blocks','%statistic_mine_block%',10,100,'wooden_pickaxe'),('FIGHT','Defeat 3 monsters','%statistic_mob_kills%',3,150,'iron_sword'),('FISH','Catch a fish','%statistic_fish_caught%',1,150,'fishing_rod'),('TRADE','Trade with a villager','%statistic_traded_with_villager%',1,200,'emerald'),('ENCHANT','Enchant one thing','%statistic_item_enchanted%',1,250,'enchanted_book'),('STAY','Play for 2 hours','%statistic_hours_played%',2,500,'clock')]
S.page('tavern_steps','First steps','',{},'#24100a')
def ex(c):
    c.at(0,0);c.part([rr(8,42,356,222,5)],OAK,k=.05,bias=.05);c.part([rr(16,50,340,206,2)],ramp('6a4426 86592f a4713e bd8a52'),k=.03,tex=.2,bias=-.05);lantern(c,420,60,1.5);return [(180,130,250,(1.2,.95,.7),1),(420,50,120,(1.3,.9,.5),1)]
S.I('Board',inn(ex),0,0);frame('FIRST STEPS')
def note(k,st):
    c=Cv(106,96);c.at(52,48);a=(k*37%5-2)*.8;c.part([Pg((-50,-42+a),(50,-42-a),(50,45-a),(20,46),(-50,45+a))],PAP if st!='got' else ramp('8aa060 b0c080 d0dc9c e8f0b8'),k=.1,bias=.1);c.part([E_(0,-41,3.6)],[WX,'gold','leaf'][k%3]);return c
D6='{calc:'+'+'.join('{saved:tav_s%d|0}'%(k+1) for k in range(6))+'}'
for k,(n,d,st,goal,pay,it) in enumerate(STEP):
    x=22+k%3*112;y=54+k//3*102;q='{saved:tav_s%d|0}'%(k+1);got=[(q,'==',1)];no=[(q,'!=',1)]
    S.I('Note',note(k,'no'),x,y,no);S.I('Note done',note(k,'got'),x,y,got);S.IT(it,x+10,y+16,24);S.T(n,x+38,y+18,64,10,INK,1.05,big=True,shadow=False);S.T(f'${pay}',x+38,y+31,60,9,'#8a4210',.95,big=True,shadow=False);S.T(d,x+4,y+47,98,9,DIM,.78,'center',shadow=False)
    S.T('DONE!',x+4,y+67,98,12,'#2a6a2c',1.5,'center',True,got,shadow=False)
    BT('Take '+n.lower(),x+14,y+61,78,24,[f'require:{st} >= {goal}|&eNot yet.',f'require:{q} != 1|&eDone already.',f'save:tav_s{k+1}=1','sound:minecraft:entity.player.levelup;0.6;1.4',f'console:eco give %player_name% {pay}'],'TAKE IT',1.05,GRN,no+[(st,'>=',goal)]);S.T('{bar:%s/%d:8:&2■:&7■}'%(st,goal),x+4,y+68,98,9,DIM,1.05,'center',vis=no+[(st,'<',goal)])
S.I('Plate',wood_(104,106),370,96);S.T(D6+' of 6',374,106,96,16,GOLD,1.8,'center',True);S.T('steps done',374,126,96,9,CREAM,.95,'center')
for t,y in(('All six bring a','144'),('diamond pickaxe.','155')):S.T(t,374,int(y),96,9,CREAM,.85,'center')
P1=('{saved:tav_all|0}','==',0);BT('Big reward',378,172,88,24,[f'require:{D6} >= 6|&eFinish all six first.','require:{saved:tav_all|0} == 0|&eYou have it already.','save:tav_all=1','sound:minecraft:ui.toast.challenge_complete;0.7;1','console:minecraft:give %player_name% minecraft:diamond_pickaxe 1'],'TAKE IT',1.05,AMB,[P1,(D6,'>=',6)]);S.I('Not yet',GRY(88,24),378,172,[P1,(D6,'<',6)]);S.T('SIX STEPS',378,180,88,9,'#b8a898',.95,'center',True,[P1,(D6,'<',6)]);S.T('It is yours.',378,180,88,9,GOLD,.95,'center',vis=[('{saved:tav_all|0}','==',1)])
# 3 rules: an open book
S.page('tavern_rules','Rules','',{},'#24100a')
def ex(c):
    c.at(0,0);c.part([Pg((-5,206),(W+5,206),(W+5,H+5),(-5,H+5))],OAK,k=.1,bias=.02);c.part([Pg((18,46),(462,46),(468,226),(12,226))],WX,k=.05,bias=-.1)
    c.part([Sm((24,54),(130,48),(236,58),(240,214),(130,206),(22,216))],PAP,k=.06,bias=.06);c.part([Sm((456,54),(350,48),(244,58),(240,214),(350,206),(458,216))],PAP,k=.06,bias=.06);c.flat([Ln(2,(240,58),(240,214))],'#a87c48')
    c.at(62,236);c.part([Pg((-5,18),(-5,2),(5,2),(5,18))],PAP);c.flat([Sm((-3,1),(0,-10),(3,1))],'#ffb52c',1);c.flat([E_(0,-2,1.3,3)],'#fffbe0',1);return [(62,228,120,(1.35,.95,.5),1),(240,130,260,(1.1,.95,.75),1)]
S.I('Book',inn(ex),0,0);frame('THE RULES')
RUL=[('Be kind.','No insults, no hate, no spam.'),('Play fair.','No cheats, no x-ray, no bugs.'),('Leave builds alone.','No griefing, no stealing.'),('Keep it clean.','Names, skins, signs and chat.'),('No adverts.','Not for servers, not for shops.'),('Staff decide.','Talk to them calmly.')]
for k,(a,b) in enumerate(RUL):x=36+k//3*216;y=68+k%3*46;S.T(str(k+1),x,y,22,18,'#a31c2a',2.2,big=True,shadow=False);S.T(a.upper(),x+26,y+1,168,10,INK,1.1,big=True,shadow=False);S.T(b,x+26,y+15,168,9,DIM,.88,shadow=False)
AG=('{saved:tav_rules|0}','==',1);NA=('{saved:tav_rules|0}','!=',1)
BT('Agree',150,230,190,32,['require:{saved:tav_rules|0} != 1|&eThank you, you agreed already.','save:tav_rules=1','sound:minecraft:item.book.page_turn;1;1','console:eco give %player_name% 100'],'I AGREE  (+$100)',1.4,AMB,[NA],grow=True);S.I('Agreed',GRN(190,32),150,230,[AG]);S.T('THANK YOU!',150,241,190,12,CREAM,1.4,'center',True,[AG])
# 4 help
S.page('tavern_help','Help','',{'tav_ask':''},'#24100a')
def ex(c):keeper(c,96,226,2.1);c.at(0,0);c.part([Pg((-5,214),(196,214),(196,224),(-5,224))],OAK,k=.5,bias=.14);c.part([Pg((-5,224),(190,224),(190,276),(-5,276))],OAK,k=.06);mug(c,36,214,1.5);lantern(c,30,72,1.4);return [(30,66,130,(1.3,.95,.5),1),(330,140,230,(1.15,.9,.65),1)]
S.I('Bar',inn(ex),0,0);frame('GET HELP')
for k,(t,d,a,l) in enumerate((('LOST?','Back to the start of the world.',['close','player:spawn'],'SPAWN'),('STUCK SOMEWHERE?','To the place you were before.',['close','player:back'],'BACK'),('GO HOME','To the home you set.',['close','player:home'],'HOME'))):
    y=46+k*42;S.I('Shelf',wood_(262,38),208,y);S.T(t,218,y+8,150,10,CREAM,1.05,big=True);S.T(d,218,y+22,160,9,'#e0bc94',.8);BT(l.title(),390,y+7,72,24,[OK]+a,l,1.05,GRN)
S.I('Letter',wood_(262,90),208,174);S.T('ASK THE STAFF',218,183,200,10,CREAM,1.05,big=True);S.IN('Your question','tav_ask',218,198,242,20,'What happened? One or two sentences',INK,'#fcecc8','#bd7a42',mx=140)
BT('Send',218,225,242,30,['require:{tav_ask}x != x|&eWrite your question first.','cooldown:60s@tav_help|&eNext question in {cooldown:tav_help}.',OK,'player:helpop {tav_ask}','set:tav_ask='],'SEND TO THE STAFF',1.2,AMB)
# 5 links
S.page('tavern_links','Links','',{},'#24100a')
def ex(c):
    for k in range(4):x=22+k*114;c.at(0,0);c.part([Pg((x+12,40),(x+16,40),(x+16,72),(x+12,72)),Pg((x+78,40),(x+82,40),(x+82,72),(x+78,72))],'iron')
    return [(80,130,120,(1.25,.95,.6),.9),(240,130,130,(1.25,.95,.6),.9),(400,130,120,(1.25,.95,.6),.9)]
S.I('Wall',inn(ex),0,0);frame('LINKS')
def shield(k):
    c=Cv(96,112);c.at(48,54);rm=[ramp('1c2458 34409c 5a6ae0 8c9cff'),ramp('143018 24522a 3a7a3a 5ca850'),ramp('6a3a0c b06a14 eca42c ffc85a'),WX][k];c.part([Sm((-42,-44),(0,-50),(42,-44),(40,8),(0,50),(-40,8))],'gold',k=.3,bias=-.05);c.part([Sm((-36,-39),(0,-44),(36,-39),(34,5),(0,43),(-34,5))],rm,k=.2);c.at(48,46)
    if k==0:c.part([Sm((-20,2),(-16,-14),(16,-14),(20,2),(12,12),(-2,9),(-12,20),(-11,9))],PAP);[c.flat([E_(q,-2,2.2)],INK) for q in(-8,0,8)]
    if k==1:c.part([E_(0,0,18)],ramp('1c4a8a 2f78c0 5ab0e8 a8e0ff'),k=.8);c.flat([Sm((-14,-6),(-6,-12),(0,-7),(-4,0),(-9,4)),Sm((3,2),(12,-2),(13,7),(5,12))],'#58b43c')
    if k==2:star(c,48,46,19,WX)
    if k==3:c.part([Pg((-15,-6),(15,-6),(13,15),(-13,15))],PAP);c.flat([Ln(2.2,(-7,-5),(-5,-14),(5,-14),(7,-5))],INK);c.part([E_(0,5,5)],'gold')
    return c
for k,(n,d,v) in enumerate((('DISCORD','Talk with us','tav_discord'),('WEBSITE','News and map','tav_web'),('VOTE','Help the server','tav_vote'),('STORE','Ranks and more','tav_shop'))):
    x=22+k*114;S.I(n.title(),shield(k),x-1,56);S.T(n,x-1,176,96,10,CREAM,1.25,'center',True);S.T(d,x-1,190,96,9,'#e0bc94',.85,'center');BT('Link '+n.lower(),x+5,204,84,28,[CK,'message:&e'+n.title()+': &f&n{'+v+'}'],'GET LINK',1.05,AMB)
S.T('The link comes in your chat. Press it there.',20,246,440,9,'#e0bc94',.9,'center')
S.save('kaizer_tavern')
