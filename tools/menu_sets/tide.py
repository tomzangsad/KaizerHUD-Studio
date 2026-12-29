"""Deep Line, a fishing menu: /fishing"""
from lib import *
S=Set('deepline','tide',0)
INK,CREAM,SOFT='#06202e','#f6ecd0','#a6d0d6'
BR=ramp('4a2e10 80521c b8832c e2b850 fbe49a');TEAL=ramp('06222e 0a3444 104c5c 1a6a76 2c8c92')
def brass(w,h,m=0):
    """a brass plate with rivets"""
    c=Cv(w,h);c.at(0,0);c.part([rr(1,1,w-2,h-2,4)],BR,k=.25,bias=.1 if m else 0);r=5 if w>30 else 0;c.flat([rr(4,4,w-8,h-8,2)],'#ecc45c' if m else '#d3a03a')
    if r:
        for x in(r,w-r):c.flat([E_(x,h/2,1.5)],'#5a3812');c.flat([E_(x-.4,h/2-.5,.6)],'#fff2c0')
    return c
def glass(w,h,m=0):
    c=Cv(w,h);c.at(0,0);c.part([rr(1,1,w-2,h-2,4)],BR,k=.1,bias=-.12);c.flat([rr(3,3,w-6,h-6,3)],'#0e4454' if not m else '#1a6a76');q=c.mask([rr(3,3,w-6,h-6,3)]);t=q&~np.roll(q,1,0);c.rgb[t]=hx('3a98a0');return c
def dull(w,h,m=0):
    c=Cv(w,h);c.at(0,0);c.part([rr(1,1,w-2,h-2,4)],ramp('12242e 1c3440 284652 385a66'),k=.2);return c
def panel(c,x,y,w,h):
    c.at(x,y);c.part([rr(0,0,w,h,6)],BR,k=.06,bias=-.08);c.flat([rr(4,4,w-8,h-8,4)],'#04161f');c.flat([rr(5,5,w-10,h-10,3)],'#0a3040')
    m=c.mask([rr(5,5,w-10,h-10,3)]);yy=np.mgrid[:c.h,:c.w][0];l=m&(((yy+dither(c.h,c.w)*6)//14)%2==0);c.rgb[l]=hx('0b3446')
    for q in((3,3),(w-3,3),(3,h-3),(w-3,h-3)):c.flat([E_(*q,1.6)],'#5a3812');c.flat([E_(q[0]-.4,q[1]-.4,.6)],'#fff2c0')
def BT(n,x,y,w,h,acts,label,sc=1,f=brass,vis=(),tip='',grow=False):
    d=f is brass;return S.B(n,f(w,h),f(w,h,1),x,y,acts,label,INK if d else CREAM,sc,vis,tip,grow,shadow=not d)
def back(m):c=brass(22,22,m);arrowl(c,10.5,11,INK);return c
def cl(m):
    c=Cv(22,22);c.at(0,0);c.part([rr(1,1,20,20,5)],'blood',k=.3,bias=.12 if m else 0);cross(c,11,11,CREAM,3.4);return c
FISH=[('Minnow','minnow'),('Perch','perch'),('Carp','carp'),('Pike','pike'),('Clownfish','clown'),('Angelfish','angel'),('Puffer','puff'),('Tuna','tuna'),('Swordfish','sword'),('Ray','ray'),('Lantern fish','lantern'),('Old King','king')]
NEED=[1,5,15,30,50,80,120,180,260,400,650,1000]
def fish(c,x,y,s,k,flip=1):
    c.at(x,y,s);P=lambda sh,*a,**q:c.part([(('e',)+(z[1]*flip,)+z[2:]) if z[0]=='e' else (z[0],[(a_*flip,b) for a_,b in z[1]])+z[2:] for z in sh],*a,**q);F=lambda sh,*a,**q:c.flat([(('e',)+(z[1]*flip,)+z[2:]) if z[0]=='e' else (z[0],[(a_*flip,b) for a_,b in z[1]])+z[2:] for z in sh],*a,**q)
    col={'minnow':'2a4a5a 4a7a8a 8abac0 d0ecea','perch':'2a3a14 566a1c 98a030 d8d868','carp':'4a2410 8a4a1c c8812c f0c060','pike':'12301c 28542a 4a8038 90b858','clown':'8a2a08 d85a10 ff8a24 ffc060','angel':'5a4a08 b0901c f0d038 fff6a0','puff':'5a4a14 a88a2c e8cc58 fff4b0','tuna':'0e2048 1e407a 3a6cb0 8ab4dc','sword':'14183c 2a3268 4c5aa0 98a8dc','ray':'1c2444 36406c 5a68a0 98a8d0','lantern':'1a1024 32203e 503660 7a5490','king':'5a1a10 a83a1c e8802c ffd460'}[k];rm=ramp(col)
    eye=lambda a,b,r=2:(F([E_(a,b,r)],'#fff8e0'),F([E_(a+.5,b,r*.6)],'#0a0a14'))
    if k=='ray':
        P([Ln(2,(-12,2),(-28,7),(-36,4))],rm);P([Sm((-14,2),(-4,-15),(12,-4),(20,0),(12,5),(-2,17))],rm);[F([E_(a,b,1.4)],'#a8dcf4') for a,b in((-2,-6),(3,-2),(-3,2),(1,6),(-7,-1))];eye(13,-3,1.4);return
    if k=='puff':
        for a in range(0,360,24):q=math.radians(a);P([Pg((12*math.cos(q-.14),12*math.sin(q-.14)),(18*math.cos(q),18*math.sin(q)),(12*math.cos(q+.14),12*math.sin(q+.14)))],rm,out=False)
        P([Pg((-12,-3),(-21,-7),(-19,0),(-21,7),(-12,3))],rm);P([E_(0,0,14,13)],rm);[F([E_(a,b,1.8)],'#a88a2c') for a,b in((-6,-7),(-1,-9),(-8,-1),(-3,-4))];eye(7,-4,3);F([Ln(1.4,(9,4),(12,3))],'#5a2a14');return
    L,Hh,T_={'minnow':(13,5,6),'perch':(17,9,8),'carp':(19,11,9),'pike':(26,6,8),'clown':(15,9,7),'angel':(13,13,6),'tuna':(23,9,11),'sword':(22,7,11),'lantern':(16,13,7),'king':(22,13,11)}[k]
    if k=='angel':P([Sm((-2,-11),(-8,-25),(4,-13))],rm);P([Sm((-2,11),(-8,25),(4,13))],rm)
    if k=='sword':P([Sm((2,-6),(-5,-20),(-9,-6))],rm);P([Pg((L-3,-2),(L+20,-.6),(L-3,2.4))],'steel')
    P([Sm((-L+4,0),(-L-T_,-T_),(-L-T_*.55,0),(-L-T_,T_))],rm)
    if k in('perch','carp','tuna','king','clown'):P([Sm((-L*.5,-Hh*.7),(-L*.2,-Hh*1.55),(L*.3,-Hh*1.2),(L*.35,-Hh*.7))],rm);P([Sm((-L*.35,Hh*.7),(-L*.45,Hh*1.4),(L*.05,Hh*.85))],rm)
    if k=='pike':P([Sm((-L*.7,-4),(-L*.75,-11),(-L*.35,-5))],rm);P([Sm((-L*.7,4),(-L*.75,11),(-L*.35,5))],rm)
    m=P([Sm((-L,0),(-L*.5,-Hh*.8),(L*.15,-Hh),(L*.75,-Hh*.6),(L,.5),(L*.7,Hh*.62),(L*.1,Hh),(-L*.5,Hh*.75))],rm)
    B_=lambda xs,w,cc:[F([Ln(w,(q,-Hh*1.1),(q-1.5,0),(q,Hh*1.1))],cc,clip=m) for q in xs]
    if k=='perch':B_((-9,-3,3),2,'#3a4a14')
    if k=='clown':B_((-8,5),4,'#fff4e0')
    if k=='angel':B_((-5,3),2.6,'#3a2c60')
    if k=='carp':[F([E_(a,b,1.3)],'#ffd98a') for a in range(-11,9,5) for b in(-4,1,6)]
    if k=='pike':[F([E_(a,b,1.1)],'#d0e088') for a in range(-18,14,6) for b in(-2,2)]
    if k in('tuna','sword'):F([Pg((-L,Hh*.25),(L,Hh*.3),(L,Hh*1.2),(-L,Hh*1.2))],'#c8dcec',clip=m)
    if k=='king':
        [F([Ln(1.2,(a,-3),(a-2,0),(a,3))],'#ffe89a',clip=m) for a in range(-14,8,5)];crown(c,x and 9*flip,-13,6.4,8.5)
        c.at(x,y,s);F([Ln(1.3,(L-3,4),(L+4,10)),Ln(1.3,(L-5,5),(L-1,12))],'#ffd460')
    if k=='lantern':
        c.at(x,y,s);F([Ln(1.3,(2,-12),(8,-24),(19,-19))],'#7a5490');F([E_(19,-17,3.4)],'#a8ffe0',1);F([Pg((8,3),(16,-1),(15,8),(7,9))],'#12081a');[F([Pg((a,b),(a+2,b),(a+1,b+3))],'#f4f0d8') for a,b in((8,3),(11,2),(14,1))]
    F([Ln(1,(L*.42,-Hh*.45),(L*.32,0),(L*.42,Hh*.45))],rm[0]);eye(L*.68,-Hh*.2,2.2 if Hh>6 else 1.7)
SEA=ramp('0a5a7c 0a4a6c 083a5a 062c48 041e36 031428 020c1c')
def weed(c,x,y,h,s=1,rm='leaf'):
    c.at(x,y,s);c.part([Ln(3,*smooth([(0,0),(4,-h*.3),(-3,-h*.6),(2,-h),(-3,-h*.6),(4,-h*.3)],5)[:20])],rm)
def coral(c,x,y,s,rm):c.at(x,y,s);c.part([Ln(4,(0,0),(0,-9),(-6,-15)),Ln(4,(0,-7),(7,-13),(7,-19)),Ln(3,(-6,-15),(-5,-21)),Ln(3,(0,-9),(1,-20))],rm)
def bubbles(c,pts):
    for x,y,r in pts:c.at(x,y);c.flat([E_(0,0,r)],'#7cc8d4');c.flat([E_(0,0,r-.9)],'#1c6a80') if r>1.4 else None;c.flat([E_(-r*.35,-r*.35,.6)],'#e8ffff')
CAUGHT='%statistic_fish_caught%'
ZONE=[('SHALLOWS',0),('REEF',25),('KELP',100),('WRECK',300),('TRENCH',1000)];ZY=[62,102,142,182,222]
def zone(k,on):
    """one layer of the sea, 300 x 48"""
    w,h=292,42 if k<4 else 46;c=Cv(w,h);yy=np.mgrid[:h,:w][0];c.rgb[:]=SEA[k+1];i=(yy+dither(h,w)*16)/h;c.rgb[i>.62]=(SEA[k+1]+SEA[k+2])/2 if k<5 else SEA[6];c.a[:]=True
    if k==0:
        for q,b,s,f in((52,17,.8,'minnow'),(78,26,.8,'minnow'),(99,14,.7,'minnow'),(214,20,.95,'perch')):fish(c,q+(30 if q<110 else 0),b,s,f,1 if q<200 else -1)
        for q in(20,146,250):c.at(q,0);c.flat([Pg((-4,0),(10,0),(-8,42),(-26,42))],SEA[1]*1.18)
        fish(c,176,25,.8,'carp',-1)
    if k==1:
        for q,s,r in((22,1,'blood'),(50,.8,ramp('7a3a08 c8701c ffa83a ffe08a')),(232,1.05,ramp('5a1a5a 983a98 d86ad0 ffb0f0')),(262,.8,'blood'),(278,.95,ramp('7a3a08 c8701c ffa83a ffe08a')),(74,.6,ramp('5a1a5a 983a98 d86ad0 ffb0f0'))):coral(c,q,h,s,r)
        fish(c,104,17,.85,'clown');fish(c,204,22,.85,'angel',-1);fish(c,176,13,.7,'clown',-1)
    if k==2:
        for q,z in((14,38),(28,30),(60,40),(76,32),(188,40),(204,30),(240,38),(256,42),(280,30)):weed(c,q,h+2,z)
        fish(c,112,18,.85,'pike');fish(c,226,20,.8,'puff',-1)
    if k==3:
        c.at(214,h+4);c.part([Sm((-56,-8),(-44,-22),(34,-34),(52,-30),(44,-4),(20,8),(-40,8))],'wood',tex=.1);c.part([Ln(4,(-6,-24),(-20,-46))],'wood');c.part([Pg((-18,-41),(6,-33),(-9,-22))],'silk',bias=-.35)
        for q in(-24,-4,16):c.flat([E_(q,-10-q*.12,4)],'#0a0a12');c.flat([E_(q,-10-q*.12,1.6)],'#f0bb3c') if q==-4 else None
        fish(c,74,20,.9,'tuna');fish(c,30,28,.55,'tuna')
    if k==4:
        for q,z in((10,20),(40,12),(276,24),(248,12),(150,8)):c.at(q,h+2);c.part([Sm((-18,0),(-8,-z),(6,-z*.8),(18,0))],ramp('0a1424 121e34 1e2c48'))
        fish(c,84,26,1,'lantern');fish(c,212,24,.95,'king',-1)
    if not on:
        em=c.em.copy();g=c.rgb.mean(2,keepdims=True);c.rgb=(c.rgb*.25+g*.2)*.62+np.array([2,8,16]);c.rgb=np.maximum(c.rgb,em*.8)
    c.rgb[0]=c.rgb[0]*.6;return c
def surface():
    c=Cv(W,H);vgrad(c,ramp('f08a5a f8a868 fcc884 ffe4a8'),0,56,1.2);c.at(232,44);c.flat([E_(0,0,17)],'#ffd070');c.flat([E_(0,0,14)],'#fff4c8')
    for x,y,s in((40,26,.7),(150,18,.55),(280,22,.7),(402,20,.8)):cloud(c,x,y,s,ramp('e07a5a f4a47c ffd0a4 fff0d0'))
    c.at(0,0);vgrad(c,SEA,54,H)
    for x in range(0,W,14):c.at(x,54);c.flat([E_(7,1,8,2)],'#8ad4d0');c.flat([E_(7,2.4,8,2)],'#0a5a7c')
    return c
def frame(title,cur):
    S.B('Back',back(0),back(1),6,5,[CK,'open:fish_home']);S.T(title,35,9,170,16,CREAM,1.9,big=True)
    for k,(n,p) in enumerate(NAV):
        x=200+k*62
        if k==cur:S.I(n.title()+' tab',brass(60,22,1),x,5);S.T(n,x,11,60,10,INK,.95,'center',True,shadow=False)
        else:BT(n.title()+' tab',x,5,60,22,[CK,'open:'+p],n,.95,glass)
    S.B('Close',cl(0),cl(1),453,5,['close'])
NAV=[('BOOK','fish_book'),('MARKET','fish_market'),('BAIT','fish_bait'),('CONTEST','fish_contest')]
def bar(c):c.at(0,0);c.part([Pg((-4,-4),(W+4,-4),(W+4,31),(-4,31))],TEAL,k=.12,bias=-.3);c.part([Pg((-4,30),(W+4,30),(W+4,34),(-4,34))],BR,k=1)
def under(seed,low=False):
    c=Cv(W,H);vgrad(c,SEA[(2 if low else 0):(7 if low else 5)],0,H,1.2);r=np.random.RandomState(seed)
    for x in(60,190,330,440):c.at(x,30);m=c.mask([Pg((-8,0),(26,0),(-30,240),(-90,240))]);d=dither(H,W)>.1;c.rgb[m&d]=c.rgb[m&d]*1.14
    bubbles(c,[(r.randint(6,474),r.randint(44,260),r.uniform(1,3)) for _ in range(20)]);return c
# 1 home
S.page('fish_home','Deep Line','fishing',{'fish_go':'warp fishing'},'#041e36')
c=surface();S.I('Sea',c,0,0)
for k,(n,need) in enumerate(ZONE):
    y=ZY[k];S.I(n.title(),zone(k,1),8,y,[(CAUGHT,'>=',need)]);S.I(n.title()+' far down',zone(k,0),8,y,[(CAUGHT,'<',need)]) if k else None
    S.T(n,14,y+4,90,9,CREAM,.95,big=True,vis=[(CAUGHT,'>=',need)])
    if k:S.T(f'{n} at {need:,} fish',14,y+4,150,9,'#7ca0ac',.85,big=True,vis=[(CAUGHT,'<',need)])
def boat():
    c=Cv(130,214);c.at(46,58);c.part([Ln(2,(16,-20),(52,-40))],'wood');c.flat([Ln(1,(52,-40),(58,-20),(58,110))],'#e8f4f0');c.part([Sm((-34,-8),(36,-8),(42,-10),(28,8),(-24,8))],'wood',k=.5);c.part([Ln(3,(-36,-9),(43,-11))],'wood',bias=.15);c.flat([Ln(1.4,(-29,0),(35,-1))],'#d8383a')
    c.at(104,172);c.flat([Ln(1.6,(0,-4),(0,4),(-3,7),(-6,4))],'#e2b850');return c
S.MODEL(80,8,30,46);S.I('Boat',boat(),52,2)
c=Cv(168,232);panel(c,0,0,168,232);S.I('Plate',c,306,32);S.T('DEEP LINE',314,42,152,16,CREAM,2,'center',True)
S.T('YOUR CATCH',316,66,148,9,SOFT,.95,'center',True);S.T(CAUGHT,316,78,148,16,'#fbe49a',2.2,'center',True)
for k in range(4):S.T('{bar:%s/%d:16:&6■:&8■}'%(CAUGHT,ZONE[k+1][1]),316,99,148,9,CREAM,1,'center',vis=[(CAUGHT,'>=',ZONE[k][1]),(CAUGHT,'<',ZONE[k+1][1])]);S.T(f'{ZONE[k+1][0].title()} at {ZONE[k+1][1]:,}',316,110,148,9,SOFT,.9,'center',vis=[(CAUGHT,'>=',ZONE[k][1]),(CAUGHT,'<',ZONE[k+1][1])])
S.T('You reached the trench.',316,104,148,9,'#fbe49a',.9,'center',vis=[(CAUGHT,'>=',1000)])
for k,(n,p) in enumerate(NAV):BT(n.title(),316+k%2*76,126+k//2*34,72,30,[CK,'open:'+p],n,1.05,glass)
BT('Go fishing',316,200,148,50,[OK,'close','player:{fish_go}'],'GO FISHING',1.6,grow=True);S.B('Close',cl(0),cl(1),453,5,['close'])
# 2 book: twelve portholes
S.page('fish_book','Fish Book','',{'fish_see':'1'},'#041e36');c=under(3);bar(c);panel(c,322,42,150,220);S.I('Sea',c,0,0);frame('FISH BOOK',0)
TXT=[('Swims in a crowd,','never first in line.'),('Striped jacket,','always hungry.'),('Gold coins on its','back. Not real ones.'),('Waits in the kelp.','Do not wave.'),('Lives with a sting','and likes it.'),('Tall, thin and','very proud.'),('Big when angry.','Often angry.'),('Never stops.','Never looks back.'),('Knocks on boats','with its nose.'),('Flies, but','the wrong way up.'),('Brings its own','light to dinner.'),('He was caught once.','He remembers.')]
def port(k,m):
    c=Cv(72,68);c.at(36,34);c.part([E_(0,0,32)],BR,k=.25,bias={'no':-.22,'on':.12}.get(m,0));z=c.flat([E_(0,0,25.5)],'#0a2030' if m=='no' else '#12607a');yy=np.mgrid[:68,:72][0];l=z&(yy+dither(68,72)*8>40);c.rgb[l]=hx('071824') if m=='no' else hx('0c4660')
    for a in range(0,360,45):q=math.radians(a+22);c.flat([E_(28.6*math.cos(q),28.6*math.sin(q),1.5)],'#5a3812')
    t=Cv(72,68);fish(t,35,35,.82 if k not in(3,7,8) else .66,FISH[k][1]);b=t.a&z
    if m=='no':c.rgb[b]=hx('16384a')
    else:c.rgb[b]=t.rgb[b]
    c.at(36,34);c.flat([Ln(1.6,(-17,-11),(-11,-18))],'#bfeef4' if m!='no' else '#2c5466');return c
for k,(n,f) in enumerate(FISH):
    x=8+k%4*78;y=42+k//4*74;yes=(CAUGHT,'>=',NEED[k]);no=(CAUGHT,'<',NEED[k]);me=('{fish_see}','==',k+1);ot=('{fish_see}','!=',k+1)
    S.B('Look at '+n,port(k,'yes'),port(k,'on'),x,y,[CK,f'set:fish_see={k+1}'],vis=[yes,ot]);S.I(n+' chosen',port(k,'on'),x,y,[yes,me]);S.I('Not yet',port(k,'no'),x,y,[no]);S.T(f'{NEED[k]:,}',x+16,y+56,40,8,'#fbe49a',.85,'center',vis=[no])
    c=Cv(134,86);fish(c,64 if k!=8 else 54,43,1.75 if k not in(3,7,8) else 1.35,f);S.I(n,c,330,52,[yes,me],loop='float',ms=3600);S.T(n.upper(),328,143,138,12,CREAM,1.35,'center',True,[yes,me])
    S.T(TXT[k][0],328,162,138,9,SOFT,.95,'center',vis=[yes,me]);S.T(TXT[k][1],328,173,138,9,SOFT,.95,'center',vis=[yes,me]);S.T('Nothing here yet.',328,150,138,9,SOFT,1,'center',vis=[no,me])
SEEN='{calc:'+'+'.join(f'min(1,floor({CAUGHT}/{n}))' for n in NEED)+'}'
S.T('PAGES FILLED',328,194,138,9,SOFT,.9,'center',True);S.T(SEEN+' / 12',328,206,138,14,'#fbe49a',1.8,'center',True)
BOOK=[('{saved:fish_book|0}','==',0)]
BT('Reward',336,230,122,24,[f'require:{CAUGHT} >= 1000|&cFill all twelve pages first.','require:{saved:fish_book|0} == 0|&cYou have it already.','save:fish_book=1','sound:minecraft:ui.toast.challenge_complete;0.6;1','console:eco give %player_name% 5000'],'TAKE $5,000',1.05,vis=BOOK+[(CAUGHT,'>=',1000)]);S.I('Reward to come',dull(122,24),336,230,BOOK+[(CAUGHT,'<',1000)]);S.T('All 12: $5,000',338,238,118,9,'#a6c4cc',.9,'center',vis=BOOK+[(CAUGHT,'<',1000)]);S.T('The book is full.',338,238,118,9,'#fbe49a',.9,'center',vis=[('{saved:fish_book|0}','==',1)])
# 3 market
S.page('fish_market','Fish Market','',{},'#041e36');c=under(8);c.at(0,0)
c.part([Pg((8,96),(472,96),(472,268),(8,268))],'wood',k=.08,bias=-.05)
for x in range(30,470,24):c.flat([Ln(1,(x,99),(x,268))],'#41231a')
for k in range(16):
    x=6+k*29.4;c.at(x,36);c.part([Sm((0,0),(29.4,0),(29.4,24),(14.7,31),(0,24))],TEAL if k%2 else ramp('b8a888 dccca8 f6ecd0 fffbec'),k=.5,bias=.1)
bar(c);S.I('Stall',c,0,0);frame('MARKET',1)
SELL=[('cod',6,'Cod'),('salmon',9,'Salmon'),('tropical_fish',25,'Tropical fish'),('pufferfish',18,'Pufferfish'),('ink_sac',8,'Ink sac'),('nautilus_shell',120,'Shell')]
def crate():
    c=Cv(146,86);c.at(0,0);c.part([rr(1,1,144,84,4)],BR,k=.08,bias=-.08);c.flat([rr(4,4,138,78,3)],'#08303e');z=c.flat([rr(6,6,46,46,3)],'#d8f0f6');r=np.random.RandomState(2)
    for _ in range(26):c.at(r.randint(9,49),r.randint(28,50));c.flat([Pg((-4,2),(-2,-3),(3,-3),(4,2))],['#b4dcea','#f4ffff','#94c8dc'][r.randint(3)],clip=z)
    return c
for k,(it,pr,n) in enumerate(SELL):
    x=14+k%3*153;y=78+k//3*93;S.I('Crate',crate(),x,y);S.IT(it,x+13,y+9,32);S.T(n.upper(),x+57,y+11,86,9,CREAM,.95,big=True);S.T(f'${pr} each',x+57,y+24,84,9,'#fbe49a',1);S.T(f'16 bring ${pr*16:,}',x+57,y+38,84,9,SOFT,.8)
    BT('Sell 16 '+n,x+8,y+56,62,22,[OK,f'sell:minecraft:{it}:16:{pr*16}'],'SELL 16',.95,glass);BT('Sell all '+n,x+75,y+56,63,22,[OK,f'sell:minecraft:{it}:all:{pr}'],'SELL ALL',.95)
# 4 bait
BAIT=[('luck',1,'Shiny worm','Luck I',10,120),('luck',2,'Glow grub','Luck II',10,300),('luck',3,'Golden fly','Luck III',10,750),('water_breathing',0,'Gill moss','Breathe water',10,150),('dolphins_grace',0,'Dolphin note','Swim fast',5,200),('night_vision',0,'Deep eye','See the deep',10,100)]
S.page('fish_bait','Bait Box','',{},'#041e36');c=under(17);bar(c)
c.at(0,0);c.part([rr(8,42,310,222,8)],'blood',k=.06,bias=-.05);c.part([rr(14,48,298,210,5)],ramp('2a0c10 4a161c 6a222a'),k=.05,bias=-.1);S.I('Box',c,0,0);frame('BAIT BOX',2)
def lure(k):
    c=Cv(38,38);c.at(18,20)
    if k==0:c.part([Ln(6,*smooth([(-11,5),(-4,-4),(3,4),(11,-5),(3,4),(-4,-4)],6)[:19])],ramp('7a2a3a b84a54 f08a84 ffc4b4'))
    if k==1:c.part([E_(-8,3,5),E_(-2,0,6),E_(5,0,6),E_(10,2,4.4)],ramp('2a6a2a 58a83a a0e858 f0ffa8'))
    if k==2:c.part([Sm((0,-2),(-10,-14),(-14,-4))],'silk');c.part([Sm((2,-2),(12,-14),(15,-4))],'silk');c.part([E_(0,3,4.6,9)],'gold');c.flat([E_(-2,-4,1.2),E_(2,-4,1.2)],'#2a1408')
    if k==3:c.part([E_(-6,2,6),E_(6,3,6),E_(0,-4,7)],'leaf',tex=.2);[c.flat([E_(a,b,1.3)],'#a0e25a') for a,b in((-5,0),(3,-5),(6,2),(-1,3))]
    if k==4:c.part([Sm((-15,3),(-6,-6),(4,-7),(13,0),(16,5),(8,5),(-4,6))],'steel');c.part([Pg((-2,-6),(-5,-14),(4,-7))],'steel');c.part([Pg((-13,3),(-19,-3),(-18,9))],'steel');c.flat([E_(9,0,1.2)],'#0a0a14')
    if k==5:c.part([E_(0,0,11)],ramp('083a4a 0c6a78 1ca8a8 7cf0dc'));c.flat([E_(1,0,5)],'#06141c');c.flat([E_(-2,-3,2)],'#e8ffff')
    return c
def cell():
    c=Cv(94,98);c.at(0,0);c.part([rr(1,1,92,96,5)],BR,k=.08,bias=-.08);c.flat([rr(4,4,86,90,3)],'#0a3040');c.flat([rr(8,8,78,34,3)],'#062430');return c
for k,(ef,lvl,n,de,mi,pr) in enumerate(BAIT):
    x=18+k%3*98;y=52+k//3*103;S.I('Compartment',cell(),x,y);S.I(n,lure(k),x+28,y+6);S.T(n,x+3,y+45,88,9,CREAM,.95,'center');S.T(f'{de}, {mi} min',x+3,y+57,88,9,SOFT,.72,'center')
    BT('Use '+n,x+9,y+69,76,22,[f'pay:{pr}','sound:minecraft:entity.fishing_bobber.splash;0.6;1.2',f'console:minecraft:effect give %player_name% minecraft:{ef} {mi*60} {max(0,lvl-1)} true'],f'${pr}',1.1)
c=Cv(150,222);panel(c,0,0,150,222);S.I('Plate',c,322,42);S.T('GEAR',330,52,134,12,CREAM,1.3,'center',True)
for k,(it,n,pr) in enumerate([('fishing_rod','Rod',60),('oak_boat','Boat',80),('spyglass','Spyglass',250),('turtle_helmet','Turtle hat',1800)]):
    y=70+k*39;S.I('Line',glass(134,35),330,y);S.IT(it,336,y+5,24);S.T(n,364,y+8,56,9,CREAM,.8);BT('Buy '+n,408,y+7,51,21,['sound:minecraft:entity.villager.yes;0.6;1.2',f'buy:minecraft:{it}:1:{pr}'],f'${pr:,}',.95)
S.T('You have %vault_eco_balance_formatted%',328,235,138,9,'#fbe49a',.95,'center')
# 5 contest: your own day
S.page('fish_contest','Contest','',{},'#041e36');c=under(23)
c.at(150,262);c.part([Pg((-128,8),(-128,-4),(128,-4),(128,8))],'stone',k=.4)
for x,h,r in((-76,46,'steel'),(0,78,'gold'),(76,30,ramp('4a2210 80441c b46a34 e0a068'))):c.at(150+x,258);c.part([Pg((-36,0),(-36,-h),(36,-h),(36,0))],r,k=.12);
bar(c);panel(c,304,42,168,220);S.I('Sea',c,0,0);frame('CONTEST',3)
ON=('{saved:fish_on|0}','==',1);DAY='{calc:%s-{saved:fish_base|0}}'%CAUGHT;M='{saved:fish_m|0}';RE=('{ready:fish_day}','==','true');NR=('{ready:fish_day}','!=','true')
MED=[('BRONZE',10,150,226,228-22,2),('SILVER',25,500,74,206-14,1),('GOLD',50,1500,150,170,0)]
def medal(k,on):
    c=Cv(58,64);rm=[ramp('4a2210 80441c b46a34 e0a068 ffd4a8'),'steel','gold'][k] if on else ramp('0c2430 143644 1e4858');c.at(29,36);c.part([Pg((-13,-34),(-3,-34),(5,-14),(-3,-12))],'blood' if on else rm);c.part([Pg((13,-34),(3,-34),(-5,-14),(3,-12))],TEAL if on else rm);c.part([E_(0,6,19)],rm,k=.25)
    t=Cv(58,64);fish(t,29,43,.6,['perch','clown','king'][k]);b=t.a
    if on:c.rgb[b]=t.rgb[b]
    else:c.rgb[b]=hx('2c5a6a')
    return c
for k,(n,go_,pr,x,y,_) in enumerate(MED):
    yy=[228,212,180][k]
    top=258-[30,46,78][k];S.I(n.title()+' medal',medal(k,1),x-29,top-66,[(M,'>=',k+1)]);S.I(n.title()+' to win',medal(k,0),x-29,top-66,[(M,'<=',k)]);S.T(f'{go_} fish',x-34,top+7,68,9,'#ffffff',1,'center');S.T(f'${pr:,}',x-34,top+18,68,9,'#fff4c0',.95,'center') if k<9 else None
S.T('YOUR FISHING DAY',310,51,156,11,CREAM,1.2,'center',True)
S.T('Caught today',310,70,156,9,SOFT,1,'center',vis=[ON]);S.T(DAY,310,82,156,24,'#fbe49a',3.2,'center',True,[ON]);S.T('{bar:%s/50:16:&6■:&8■}'%DAY,310,111,156,9,CREAM,1,'center',vis=[ON])
off=[('{saved:fish_on|0}','==',0)]
for k,t in enumerate(('Start the day, then go','and fish. 10, 25 and 50','fish bring a medal each.')):S.T(t,310,76+k*12,156,9,SOFT,.95,'center',vis=off)
for k,(n,go_,pr,*_r) in enumerate(MED):
    y=128+k*29;can=[ON,(M,'==',k),(DAY,'>=',go_)];S.I('Medal line',glass(152,26),312,y);S.T(n,320,y+9,60,9,CREAM,.95,big=True);S.T('Taken',392,y+9,64,9,'#fbe49a',.95,'center',vis=[(M,'>=',k+1)])
    S.T(f'at {go_} fish',384,y+9,76,9,SOFT,.85,'center',vis=[(M,'<=',k),(DAY,'<',go_)]);S.T(f'at {go_} fish',384,y+9,76,9,SOFT,.85,'center',vis=[(M,'<=',k),(DAY,'>=',go_),('{saved:fish_on|0}','==',0)]);S.T('First the one above',378,y+9,84,9,SOFT,.65,'center',vis=[ON,(M,'<',k),(DAY,'>=',go_)])
    BT('Take '+n.lower(),384,y+3,76,20,['require:{saved:fish_on|0} == 1|&cStart your day first.',f'require:{M} == {k}|&cTake the medals one after the other.',f'require:{DAY} >= {go_}|&cNot enough fish yet.',f'save:fish_m={k+1}','sound:minecraft:ui.toast.challenge_complete;0.5;1.2',f'console:eco give %player_name% {pr}'],f'TAKE ${pr:,}',.85,vis=can)
BT('Start',312,220,152,34,['cooldown:20h@fish_day|&eYour next fishing day: {cooldown:fish_day}',f'save:fish_base={CAUGHT}','save:fish_m=0','save:fish_on=1','sound:minecraft:item.trident.return;0.7;1'],'START THE DAY',1.3,vis=[RE],grow=True)
S.I('Next day',dull(152,34),312,220,[NR]);S.T('Next day in {cooldown:fish_day}',314,232,148,9,'#a6c4cc',.95,'center',vis=[NR])
S.save('kaizer_fishing')
