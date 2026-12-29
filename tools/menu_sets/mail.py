"""Post Office: /mail, letters and money for friends (EssentialsX). A Real mouse set: kraft paper, stamps and wax"""
from lib import *
S=Set('postoffice','post',9)
INK,DIM,CREAM,RED='#3a2430','#84664c','#fff4d8','#b4242e'
KR=ramp('8a6238 a87c48 c4985c d8b078 e8c894');ENV=ramp('c8b48c e0d0a8 f4e8c8 fff8e4');BLU=ramp('142a5a 1f4488 3464b8 6c9ce4');WAX=ramp('4a0a12 8a1420 c42a32 f0605a')
def put(c,k,x,y):
    m=k.a;c.rgb[y:y+k.h,x:x+k.w][m]=k.rgb[m];c.a[y:y+k.h,x:x+k.w]|=m
def stamp(w,h,face,hv=0,rim='#fff8e4'):
    """a button with the teeth of a stamp"""
    c=Cv(w,h);c.at(0,0);m=c.flat([Pg((1,1),(w-1,1),(w-1,h-1),(1,h-1))],rim)
    for x in range(3,w-1,5):
        for y in(0,h-1):c.a[y:y+1 if y==0 else h,x:x+2]=False;c.a[1 if y==0 else h-2,x:x+2]=False
    for y in range(3,h-1,5):c.a[y:y+2,0:2]=False;c.a[y:y+2,w-2:]=False
    f=hx(face);c.rgb[4:h-4,4:w-4]=f*(1.16 if hv else 1);yy=np.mgrid[:h,:w][0];q=np.zeros((h,w),bool);q[4:h-4,4:w-4]=True;l=q&(yy+dither(h,w)*5>h*.58);c.rgb[l]=f*(1.02 if hv else .86);c.rgb[4,4:w-4]=np.minimum(f*1.35,255)
    e=c.a&~nd.binary_erosion(c.a,border_value=0);c.rgb[e]=c.rgb[e]*.62;return c
RS=lambda w,h,m=0:stamp(w,h,'#c42a32',m);BS=lambda w,h,m=0:stamp(w,h,'#3464b8',m);GS_=lambda w,h,m=0:stamp(w,h,'#3f8a48',m)
def label(w,h,m=0):
    c=Cv(w,h);c.at(0,0);c.part([rr(1,1,w-2,h-2,2)],ENV,k=.3,bias=.14 if m else .02);return c
def BT(n,x,y,w,h,acts,t,sc=1,f=RS,vis=(),tip=''):d=f is label;return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,INK if d else CREAM,sc,vis,tip,shadow=not d)
def kraft(c,x,y,w,h,seed=1):
    c.at(x,y);m=c.part([rr(0,0,w,h,4)],KR,k=.04,bias=.02,tex=.1);n=noise(c.h,c.w,seed,.6,6);q=m&(n>1.6);c.rgb[q]=c.rgb[q]*.92;return m
def air(c,x,y,w,t=6):
    """airmail stripes"""
    c.at(0,0);z=c.flat([Pg((x,y),(x+w,y),(x+w,y+t),(x,y+t))],'#fff8e4')
    for k in range(-1,w//10+1):c.flat([Pg((x+k*10+t*.7,y),(x+k*10+6+t*.7,y),(x+k*10+6,y+t),(x+k*10,y+t))],'#c42a32' if k%2 else '#3464b8',clip=z)
def envelope(c,x,y,w,h,seal=True,open_=False):
    c.at(x,y);c.part([Pg((0,0),(w,0),(w,h),(0,h))],ENV,k=.1,bias=.02);c.part([Pg((0,h),(w*.42,h*.46),(w*.58,h*.46),(w,h))],ENV,k=.2,bias=-.06);c.part([Pg((0,0),(w*.5,h*.62),(w,0))],ENV,k=.2,bias=.08)
    if seal:c.at(x+w/2,y+h*.56);r=min(w,h)*.14;c.part([Sm((-r,0),(-r*.8,-r*.8),(0,-r*1.1),(r*.9,-r*.7),(r,0),(r*.7,r*.9),(0,r),(-r*.8,r*.8))],WAX);c.flat([E_(0,0,r*.45)],'#8a1420')
def wax(c,x,y,r):c.at(x,y);c.part([Sm((-r,0),(-r*.75,-r*.8),(0,-r*1.05),(r*.85,-r*.75),(r,0),(r*.7,r*.85),(0,r),(-r*.85,r*.75))],WAX);c.flat([('e',0,0,r*.55,r*.55)],'#a31c2a')
NAV=[('mail_home','LETTERS'),('mail_write','WRITE'),('mail_money','MONEY'),('mail_stamps','STAMPS')]
def frame(cur,extra=None):
    c=Cv(388,216);kraft(c,0,18,388,198,cur+2);air(c,6,30,376,5);air(c,6,205,376,5)
    if extra:extra(c)
    S.I('Parcel paper',c,0,0)
    for k,(p,n) in enumerate(NAV):
        x=10+k*74
        if k==cur:
            t=Cv(72,27);t.at(0,0);t.part([Pg((1,27),(6,1),(66,1),(71,27))],WAX,k=.25);S.I(n.title()+' tab',t,x,0);S.T(n,x+2,10,68,9,CREAM,1,'center',True)
        else:
            z=[]
            for h_ in(0,1):t=Cv(72,27);t.at(0,0);t.part([Pg((1,27),(6,5),(66,5),(71,27))],KR if not h_ else ENV,k=.25,bias=-.02);z.append(t)
            S.B(n.title(),z[0],z[1],x,0,[CK,'open:'+p]);S.T(n,x+2,12,68,9,INK,.95,'center',True,shadow=False)
    BT('Close',316,0,66,27,['close'],'CLOSE',.9,BS)
def FL(n,v,x,y,w,hint,mx=16,h=18,vis=()):return S.IN(n,v,x,y,w,h,hint,INK,'#fffaf0','#84664c',vis,mx)
V={'mail_to':'','mail_text':'','mail_n':'100','mail_sure':'0','mail_new':''}
# 1 letters
S.page('mail_home','Post Office','mails',V,mouse=True)
def ex(c):
    x,y=62,196;c.at(x,y)
    c.part([Pg((-34,6),(-30,-6),(30,-6),(34,6))],'iron');c.part([Pg((-26,-6),(-26,-116),(26,-116),(26,-6))],'blood',k=.7,bias=.02);c.part([Sm((-31,-114),(-26,-134),(0,-146),(26,-134),(31,-114))],'blood',k=.8,bias=.08);c.part([rr(-31,-118,62,8,2)],'blood',bias=.12)
    c.flat([rr(-17,-103,34,8,3)],'#1a060a');c.flat([Ln(1,(-15,-95),(15,-95))],'#ff9a80');c.at(x,y);c.part([Pg((-15,-112),(3,-116),(9,-99),(-9,-97))],ENV);c.flat([rr(-17,-99,34,5,2)],'#1a060a')
    c.flat([rr(-15,-84,30,26,1)],'#5a0c18');c.flat([rr(-14,-83,28,24,1)],'#fff4d8');[c.flat([Ln(1,(-11,-78+q*5),(11 if q%2 else 6,-78+q*5))],'#84664c') for q in range(4)]
    c.part([Ln(3,(-26,-24),(26,-24))],'blood',bias=.16);c.flat([E_(16,-42,2.4)],'#f0bb3c')
    for a,b,s in((104,168,1),(110,160,1),(107,152,1)):envelope(c,a,b,48,30)
    envelope(c,114,92,72,46)
frame(0,ex)
S.T('POST OFFICE',114,43,264,16,INK,1.9,'left',True,shadow=False);S.T('Friends write to you, also while you are away.',114,62,264,9,INK,.85,shadow=False)
BT('Read letters',198,81,180,45,[OK,'close','player:mail read'],'READ LETTERS',1.6);BT('Write a letter',198,135,88,27,[CK,'open:mail_write'],'WRITE',1.1,BS);BT('Send money',290,135,88,27,[CK,'open:mail_money'],'MONEY',1.1,GS_)
n=[('{mail_sure}','==',0)];y=[('{mail_sure}','==',1)]
BT('Empty',198,171,180,27,[CK,'set:mail_sure=1'],'EMPTY THE BOX',1,label,n);BT('Keep',198,171,72,27,[CK,'set:mail_sure=0'],'KEEP',1,label,y);BT('Throw all away',274,171,104,27,[CK,'set:mail_sure=0','player:mail clear'],'THROW ALL AWAY',.9,RS,y)
# 2 write: a postcard
S.page('mail_write','Write','',{},mouse=True)
CARD=[('A kind word','Thank you for the help!'),('Come over','Come and see my base!'),('Trade?','Do you want to trade?'),('Meet me','Meet me at spawn at 8.')]
def ex(c):
    c.at(12,40);c.part([Pg((0,0),(364,0),(364,126),(0,126))],ENV,k=.03,bias=.12);c.at(0,0);c.flat([Ln(1,(222,50),(222,156))],'#c8b48c')
    c.at(343,66);t=stamp(44,40,'#6cb4d8');put(c,t,322,46);c.at(344,78,.62);tree(c,337,78,.7);c.at(0,0);c.flat([Pg((326,76),(362,76),(362,82),(326,82))],'#58b43c');house(c,351,79,.62)
    for r_ in(15,11):c.at(312,70);a=c.mask([E_(0,0,r_)])&~c.mask([E_(0,0,r_-1.2)]);c.rgb[a]=c.rgb[a]*.45+hx('3a4a7a')*.55
    c.flat([Ln(1,(-26,-6),(-16,-8)),Ln(1,(-28,0),(-16,-1)),Ln(1,(-27,6),(-16,6))],'#8a90a8')
frame(1,ex)
S.T('YOUR LETTER',22,48,120,10,INK,1.1,big=True,shadow=False);FL('Your letter','mail_text',22,63,190,'Write something kind',180,27);S.T('Or take one of these',22,96-1,180,9,DIM,.8,shadow=False)
for k,(a,t) in enumerate(CARD):BT(a,22+k%2*96,108+k//2*27-0,94,18+0,[CK,'set:mail_text='+t],a,.85,label,tip='&f'+t);S.m['elements'][-1]['y']=[108,135][k//2]
S.T('TO',232,93,40,9,INK,1.1,big=True,shadow=False);FL('Player name','mail_to',232,108,136,'Player name')
def chips(y,x0,w,n=2):
    for k in range(4):
        q='{saved:mail_p%d|-}'%(k+1);has=[(q,'!=','-')];S.B(f'Friend {k+1}',label(w,18),label(w,18,1),x0+k%n*(w+2),y+k//n*18,[CK,'set:mail_to='+q],vis=has);S.T(q,x0+k%n*(w+2)+2,y+k//n*18+5,w-4,9,INK,.72,'center',shadow=False,vis=has)
chips(126,232,67)
BT('Send letter',120,171,148,36-0,['require:{mail_to}x != x|&eWho is it for? Write a name.','require:{mail_text}x != x|&eThe letter is empty.','cooldown:10s@mail_send|&eOne moment, then you can send again.','save:mail_sent+=1',OK,'player:mail send {mail_to} {mail_text}','set:mail_text='],'SEND',1.7)
# 3 money
S.page('mail_money','Money','',{},mouse=True)
def coins(c,x,y,n):
    for k in range(n):c.at(x,y-k*4);c.part([E_(0,0,11,4.6)],'gold',k=.5);c.flat([E_(0,-.6,6,2)],'#c98322')
def ex(c):
    c.at(74,118);c.part([Pg((-52,-6),(0,-32),(54,-8),(54,42),(2,70),(-52,42))],KR,k=.05);c.part([Pg((-52,-6),(2,20),(2,70),(-52,42))],KR,k=.1,bias=-.02);c.part([Pg((54,-8),(2,20),(2,70),(54,42))],KR,k=.1,bias=-.16);c.part([Pg((-52,-6),(0,-32),(54,-8),(2,20))],KR,k=.1,bias=.12)
    c.part([Pg((-28,-20),(-20,-24),(34,2),(26,6)),Pg((-28,-20),(-28,-20),(-28,-20))],WAX,out=False);c.part([Pg((22,-23),(30,-19),(-22,8),(-30,4))],WAX,out=False);c.part([Pg((-30,4),(-22,8),(-22,57),(-30,53))],WAX,out=False,bias=-.05);c.part([Pg((26,6),(34,2),(34,53),(26,57))],WAX,out=False,bias=-.15)
    c.part([Sm((2,-6),(-18,-24),(-24,-8),(-6,-2))],WAX,bias=.1);c.part([Sm((2,-6),(22,-26),(28,-10),(10,-2))],WAX,bias=.1);c.part([E_(2,-6,4.6)],WAX,bias=.16)
    coins(c,22,186,3);coins(c,44,193,5);coins(c,118,192,4)
frame(2,ex)
S.T('YOU HAVE',12,42,126,9,INK,.95,'center',True,shadow=False);S.T('$%vault_eco_balance_formatted%',12,53,126,14,'#2a6a30',1.7,'center',True,shadow=False)
c=Cv(236,162);c.at(0,0);c.part([rr(1,1,234,160,3)],ENV,k=.03,bias=.1);S.I('Form',c,142,39);S.T('MONEY ORDER',152,48,216,12,INK,1.4,'center',True,shadow=False)
S.T('TO',152,68,30,9,INK,1,big=True,shadow=False);FL('Player name','mail_to',176,63,192,'Player name');chips(81,176,47,4)
S.T('SUM',152,113,30,9,INK,1,big=True,shadow=False)
for k,q in enumerate((100,500,1000,5000)):x=176+k*37;on=[('{mail_n}','==',q)];BT(f'${q}',x,108,36,18,[CK,f'set:mail_n={q}'],str(q),.85,label,[('{mail_n}','!=',q)]);w_=Cv(36,18);w_.at(0,0);w_.part([rr(1,1,34,16,2)],WAX,k=.3);S.I(f'{q} chosen',w_,x,108,on);S.T(str(q),x,113,36,9,CREAM,.85,'center',True,on)
e=FL('Other sum','mail_n',324,108,44,'Sum',1000000);e.update(inputType='number',defaultValue='100',min=1,max=1000000,align='center')
S.T('Your friend must be online.',152,132,216,9,DIM,.82,'center',shadow=False)
BT('Send money',176,144,168,45,['require:{mail_to}x != x|&eWho is it for? Write a name.','require:{mail_n} >= 1|&eChoose a sum.','require:%vault_eco_balance% >= {mail_n}|&cYou do not have that much.','cooldown:3s@mail_pay|&eOne moment.',OK,'player:pay {mail_to} {mail_n}'],'SEND ${mail_n}',1.5,GS_)
# 4 stamps: an album and four friends
S.page('mail_stamps','Stamps','',{},mouse=True)
def motif(k):
    face=['#6cb4d8','#e8a83a','#5a4a9a','#d86a5a','#58a46a','#3a5a9a','#e8c86a','#8a4a6a'][k];c=stamp(42,40,face);t=Cv(42,40);x,y=21,21
    if k==0:bush(t,14,30,.6);tree(t,25,32,.9)
    if k==1:t.at(x,y);t.part([Pg(*[((12 if q%2 else 8)*math.cos(q*math.pi/8),(12 if q%2 else 8)*math.sin(q*math.pi/8)) for q in range(16)])],'gold');t.flat([E_(-2.5,-1,1.2),E_(2.5,-1,1.2)],INK);t.flat([Ln(1.2,(-3,2.6),(0,4),(3,2.6))],INK)
    if k==2:t.at(x,y);t.part([Sm((3,-12),(-8,-9),(-11,2),(-4,11),(8,9),(0,4),(-2,-4))],ENV);star(t,30,14,4)
    if k==3:t.at(x,y,1.05);t.part([Pg((0,10),(-10,-1),(-8,-8),(-4,-9.5),(0,-6),(4,-9.5),(8,-8),(10,-1))],WAX)
    if k==4:t.at(x,y+9);t.part([Pg((-9,0),(-9,-14),(9,-14),(9,0))],'slime');t.flat([Pg((-6,-11),(-2,-11),(-2,-7),(-6,-7)),Pg((2,-11),(6,-11),(6,-7),(2,-7)),Pg((-2,-7),(2,-7),(4,-4),(4,-1),(2,-1),(2,-3),(-2,-3),(-2,-1),(-4,-1),(-4,-4))],'#0f3526')
    if k==5:t.at(x,y);t.part([Pg((-13,4),(13,4),(8,11),(-8,11))],'wood');t.part([Pg((-1,3),(-1,-12),(10,1))],ENV);t.part([Pg((-3,2),(-3,-8),(-10,2))],ENV)
    if k==6:t.at(x,y,.9);t.part([Sm((-10,8),(-12,-2),(-6,-10),(6,-10),(12,-2),(10,8),(0,11))],ramp('8a4a1c c8772c f0a84a ffd98a'));t.part([Pg((-9,-8),(-12,-16),(-3,-11)),Pg((9,-8),(12,-16),(3,-11))],ramp('8a4a1c c8772c f0a84a ffd98a'));t.flat([E_(-4,-1,1.6),E_(4,-1,1.6),Pg((-1.6,3),(1.6,3),(0,5))],INK)
    if k==7:t.at(x,y+2);crown(t,0,2,11,13)
    m=t.a.copy();m[:5]=0;m[36:]=0;m[:,:4]=0;m[:,38:]=0;c.rgb[m]=t.rgb[m];return c
def ex(c):
    c.at(12,40);c.part([Pg((0,0),(206,0),(206,160),(0,160))],ramp('2a1420 40202c 5a2e3a 70404a'),k=.04);c.at(18,46);c.part([Pg((0,0),(194,0),(194,148),(0,148))],ENV,k=.03,bias=.04)
    for k in range(8):c.at(0,0);x,y=26+k%4*46,64+k//4*46;c.flat([Pg((x,y),(x+42,y),(x+42,y+40),(x,y+40))],'#dccba0');c.flat([Pg((x+1,y+1),(x+41,y+1),(x+41,y+39),(x+1,y+39))],'#ecdfbc')
frame(3,ex)
N='{saved:mail_st|0}';RE=('{ready:mail_stamp}','==','true');NR=('{ready:mail_stamp}','!=','true')
S.T('STAMP ALBUM',24,50,130,10,INK,1.2,big=True,shadow=False);S.T(N+' / 8',150,50,56,10,RED,1.2,'right',True,shadow=False)
for k in range(8):x,y=26+k%4*46,64+k//4*46;S.I(f'Stamp {k+1}',motif(k),x,y,[(N,'>=',k+1)]);S.T(str(k+1),x,y+15,42,9,'#b8a47c',1.2,'center',True,[(N,'<=',k)],shadow=False)
BT('Take a stamp',30,162,170,27,[f'require:{N} < 8|&eThe album is full.','cooldown:20h@mail_stamp|&eYour next stamp: {cooldown:mail_stamp}','save:mail_st+=1','sound:minecraft:entity.item.pickup;0.7;1.3','console:eco give %player_name% 50'],"TODAY'S STAMP + $50",1,RS,[RE,(N,'<',8)])
S.T('Next stamp in {cooldown:mail_stamp}',30,171,170,9,DIM,.95,'center',shadow=False,vis=[NR,(N,'<',8)])
BT('Full album',30,162,170,27,[f'require:{N} >= 8|&cNot yet.','save:mail_st=0','sound:minecraft:ui.toast.challenge_complete;0.6;1.1','console:eco give %player_name% 2000'],'FULL! TAKE $2,000',1.05,GS_,[(N,'>=',8)])
S.T('FOUR FRIENDS',224,42,152,10,INK,1.1,big=True,shadow=False);S.T('One press on WRITE and MONEY.',224,52,152,9,DIM,.75,shadow=False)
for k in range(4):
    y=63+k*27;q='{saved:mail_p%d|-}'%(k+1);has=[(q,'!=','-')];no=[(q,'==','-')];S.I('Line',label(154,25),224,y-3);S.HEAD(229,y+1,16,q,has);S.T(q,250,y+6,76,9,INK,.95,shadow=False,vis=has);S.T('Free',250,y+6,60,9,DIM,.95,shadow=False,vis=no)
    b=[label(44,18,m_) for m_ in(0,1)];S.B(f'Forget {k+1}',b[0],b[1],330,y,[CK,f'save:mail_p{k+1}=-'],'REMOVE',RED,.7,has,shadow=False);S.B(f'Keep {k+1}',RS(44,18),RS(44,18,1),330,y,['require:{mail_new}x != x|&eWrite a name below first.',OK,f'save:mail_p{k+1}={{mail_new}}','set:mail_new='],'KEEP',CREAM,.8,no)
FL('Name of a friend','mail_new',224,180,154,'New name, then KEEP')
S.save('kaizer_mail')
