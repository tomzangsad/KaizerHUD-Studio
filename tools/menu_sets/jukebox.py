"""Record Shop: /jukebox, the game's music for the player alone. A Real mouse set"""
from lib import *
S=Set('jukebox','juke',15)
CREAM,SOFT,INK='#ffe9cf','#d0a8b8','#1c0c1c'
PLUM=ramp('1c0c20 32163a 4e2456 7a3a78 b060a0');TEALn,PINK,AMB='#4af0e0','#ff5aa0','#ffc24a';WD=ramp('2c120c 522416 8a4422 b86a34 e09a58')
DISC=[('cat','Cat','C418','#58d05a'),('blocks','Blocks','C418','#e8703a'),('chirp','Chirp','C418','#d84a4a'),('far','Far','C418','#a8e04a'),('mall','Mall','C418','#a084f0'),('mellohi','Mellohi','C418','#f0a0e8'),('stal','Stal','C418','#8a8a98'),('strad','Strad','C418','#f4f0f4'),('ward','Ward','C418','#3ab890'),('wait','Wait','C418','#4ab0f0'),('otherside','Otherside','Lena Raine','#40d0c0'),('pigstep','Pigstep','Lena Raine','#ff6a5a'),('relic','Relic','Aaron Cherof','#50c8b0'),('creator','Creator','Lena Raine','#f0c050'),('precipice','Precipice','Aaron Cherof','#80b0a0')]
def neon(c,shape,col,w=1.6,a=1):
    """a glass tube: glow, colour, white core"""
    z=c.mask([Ln(w+4,*shape)]);d=dither(c.h,c.w)>.12;c.rgb[z&d]=c.rgb[z&d]*.55+hx(col)*.45;c.flat([Ln(w+.6,*shape)],col);c.flat([Ln(max(.8,w*.4),*shape)],'#ffffff')
def key(w,h,hv,rm,edge=INK):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,3)],edge);c.flat([rr(1,1,w-2,h-2,2)],rm[0]);m=c.flat([rr(1,1,w-2,h-5,2)],rm[2] if not hv else rm[3]);yy=np.mgrid[:h,:w][0];l=m&(yy+dither(h,w)*5>h*.55);c.rgb[l]=rm[1]*.4+rm[2]*.6 if not hv else rm[2];c.rgb[1,3:w-3]=rm[4];return c
PNK=lambda w,h,m=0:key(w,h,m,ramp('6a1240 a82060 e03a80 ff6aa0 ffb0cc'));AM=lambda w,h,m=0:key(w,h,m,ramp('6a3a0c b06a14 eca42c ffc85a ffeca8'));PL=lambda w,h,m=0:key(w,h,m,ramp('1c0c20 3a1c44 5a2e66 7c4688 a870b0'))
def BT(n,x,y,w,h,acts,t,sc=1,f=PNK,vis=(),tip=''):d=f is AM;return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,INK if d else CREAM,sc,vis,tip,shadow=not d)
def record(c,x,y,r,col):
    c.at(x,y);c.part([E_(0,0,r)],ramp('08080c 121218 1e1e28 34344a'),k=.12,bias=-.05)
    for q in(.86,.74,.62,.5):z=c.mask([E_(0,0,r*q)])&~c.mask([E_(0,0,r*q-1)]);c.rgb[z]=hx('2c2c3a')
    for a in(-.9,2.24):z=c.mask([Pg((0,0),(r*.96*math.cos(a-.2),r*.96*math.sin(a-.2)),(r*.96*math.cos(a+.2),r*.96*math.sin(a+.2)))])&(dither(c.h,c.w)>-.1);c.rgb[z]=c.rgb[z]*.7+hx('6a6a8a')*.3
    c.part([E_(0,0,r*.36)],np.array([hx(col)*.55,hx(col)*.8,hx(col),np.minimum(hx(col)*1.25,255)]),k=.3);c.flat([E_(0,0,max(1,r*.07))],INK)
def sleeve(k,on,hv=0):
    """a record in its cover"""
    c=Cv(70,36);n=DISC[k];col=hx(n[3]);c.at(0,0);record(c,24,18,14,n[3]);c.at(0,0);rm=np.array([col*.4,col*.62,col*.85,np.minimum(col*1.1,255)]) if not on else np.array([col*.6,col*.85,col,np.minimum(col*1.3,255)])
    c.part([rr(3,3,24,30,1)],rm,k=.15);rn=random.Random(k)
    for q in range(3):
        a=rn.randint(6,22);b=rn.randint(8,26);[lambda:c.flat([E_(a,b,3)],'#fff0d8'),lambda:c.flat([Pg((a-3,b+3),(a,b-3),(a+3,b+3))],INK),lambda:c.flat([Ln(1.6,(5,b),(25,b-4))],'#fff0d8')][(k+q)%3]()
    c.at(0,0);b_=Cv(70,36);b_.at(0,0);b_.flat([rr(0,0,70,36,3)],'#ffffff' if on else (AMB if hv else INK));b_.flat([rr(1,1,68,34,2)],'#7a3a78' if on else '#4e2456' if hv else '#32163a');m=c.a;b_.rgb[m]=c.rgb[m];return b_
def room(seed,floor=176):
    c=Cv(388,216);c.at(0,0);c.a[:]=True;c.rgb[:]=PLUM[1]
    for x in range(0,388,24):c.flat([Pg((x,0),(x+12,0),(x+12,216),(x,216))],PLUM[1]*1.16)
    c.part([Pg((-4,floor),(392,floor),(392,220),(-4,220))],WD,k=.1,bias=-.1);[c.flat([Ln(1,(0,y),(388,y))],'#2c120c') for y in range(floor+9,216,9)];c.part([Pg((-4,floor-4),(392,floor-4),(392,floor+2),(-4,floor+2))],WD,k=.8,bias=.1);return c
V={'juke_song':'cat','juke_name':'Cat','juke_by':'C418','juke_vol':'60','juke_on':'0'}
STOP='console:minecraft:stopsound %player_name% record'
PLAY='console:minecraft:execute at %player_name% run minecraft:playsound minecraft:music_disc.{juke_song} record %player_name% ~ ~ ~ {calc:{juke_vol}/100} 1 {calc:{juke_vol}/100}'
def box(c,x,y):
    """the machine"""
    c.at(x,y);c.part([Sm((-56,0),(-58,-90),(-50,-138),(-24,-160),(24,-160),(50,-138),(58,-90),(56,0))],WD,k=.25);c.part([Pg((-52,0),(-52,7),(52,7),(52,0))],'iron')
    c.part([Sm((-46,-66),(-47,-104),(-40,-134),(-19,-151),(19,-151),(40,-134),(47,-104),(46,-66))],ramp('6a3a0c b06a14 eca42c'),k=.1);c.flat([Sm((-41,-70),(-42,-104),(-35,-130),(-16,-146),(16,-146),(35,-130),(42,-104),(41,-70))],'#180a20')
    for r_,col in((1,PINK),(.93,TEALn)):neon(c,[(-49*r_,-68),(-51*r_,-106),(-44*r_,-134),(-22*r_,-154*r_+(1-r_)*-60),(22*r_,-154*r_+(1-r_)*-60),(44*r_,-134),(51*r_,-106),(49*r_,-68)],col,1.6)
    c.part([rr(-46,-62,92,54,3)],WD,k=.1,bias=-.12)
    for q in range(-40,44,8):c.part([rr(q-2.4,-57,4.8,44,2)],BRS_,k=.6)
    neon(c,[(-46,-6),(46,-6)],AMB,1.4)
BRS_=ramp('4a2a0e 8a5a1c c8902c f0c850')
# 1 play
S.page('jukebox_home','Record Shop','jukebox',V,mouse=True);c=room(1);box(c,62,204);S.I('Shop',c,0,0)
for k,(i,n,by,col) in enumerate(DISC):
    c=Cv(80,60);record(c,40,32,26,col);c.at(68,8);c.part([Ln(2.6,(0,0),(-2,14),(-13,24))],'steel');c.part([E_(0,0,4)],'steel');S.I(n+' on the plate',c,22,66,[('{juke_song}','==',i)])
c=Cv(92,28);c.at(0,0);c.part([rr(0,0,92,28,3)],BRS_,k=.2);c.flat([rr(3,3,86,22,2)],INK);S.I('Label',c,16,138)
S.T('{juke_name}',14,143,96,9,'#ffffff',1.05,'center',True);S.T('by {juke_by}',14,154,96,9,CREAM,.8,'center')
S.T('RECORD SHOP',134,8,170,14,CREAM,1.8,big=True);BT('Close',318,4+5-9,66,18,['close'],'CLOSE',.9,PL)
for k,(i,n,by,col) in enumerate(DISC):
    x=130+k%3*85;y=27+k//3*0;y=27+(k//3)*27;
    b=[]
    for on,hv in((0,0),(0,1),(1,0)):
        z=Cv(83,26);z.at(0,0);z.flat([rr(0,0,83,26,3)],'#ffffff' if on else AMB if hv else INK);z.flat([rr(1,1,81,24,2)],'#8a3a80' if on else '#5a2e66' if hv else '#3a1c44');record(z,14,13,11,col);b.append(z)
    S.B('Play '+n,b[0],b[1],x,y,[f'set:juke_song={i}',f'set:juke_name={n}',f'set:juke_by={by}','set:juke_on=1',STOP,PLAY],vis=[('{juke_song}','!=',i)],tip=f'&f{n}\n&7by {by}');S.I(n+' chosen',b[2],x,y,[('{juke_song}','==',i)]);S.T(n,x+28,y+9,54,9,CREAM,.85)
BT('Play',130,171,96,36,['set:juke_on=1',STOP,PLAY],'PLAY',1.7,AM);BT('Stop',230,171,60,36,['set:juke_on=0',STOP],'STOP',1.1,PNK)
S.T('LOUDNESS',298,171,82,9,CREAM,.85,'center',True)
for k,v in enumerate((20,40,60,80,100)):
    for on in(1,0):
        h=8+k*3;z=Cv(14,27);z.at(0,0);z.flat([rr(1,25-h,12,h+1,1)],INK);z.flat([rr(2,26-h,10,h-1,1)],[PINK,AMB][0] if on else '#5a2e66');vs=[('{juke_vol}','>=' if on else '<',v)];S.B(f'Loudness {v}',z,None,300+k*16,180,[f'set:juke_vol={v}',f'message:&dLoudness {v} %. It counts from the next song.'],vis=vs)
S.save('kaizer_jukebox')
