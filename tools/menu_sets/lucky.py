"""Lucky Arcade: /lucky, two machines that spin (the crate element of the app)"""
from lib import *
S=Set('luckyarcade','luck',6)
CREAM,INK='#fff0e0','#12061e';PK,CY,YE,GN='#ff4aa0','#3ae8ff','#ffd23a','#6aff7a'
DK=ramp('0c0418 180a2c 261244 381c60 54308a');CAB=ramp('2a0a3a 4a1260 7a2090 b03ab8 e87ad8');BL=ramp('0a1c4a 143a80 2264b8 4a9ae8 9ad4ff');RD=ramp('3a0a1c 7a1230 c0203c f04a50 ff9a80');GO=ramp('5a2a08 a05a10 e09a20 ffcc44 fff0a0')
def neon(c,pts,col,w=1.6,close=False):
    p=list(pts)+([pts[0]] if close else []);z=c.mask([Ln(w+5,*p)]);d=dither(c.h,c.w)>.05;c.rgb[z&d&c.a]=c.rgb[z&d&c.a]*.6+hx(col)*.4;c.flat([Ln(w+.8,*p)],col,1);c.flat([Ln(max(.8,w*.45),*p)],'#ffffff',1)
def key(w,h,hv,rm):
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,5)],INK);c.flat([rr(1,1,w-2,h-2,4)],rm[0]);m=c.flat([rr(1,1,w-2,h-6,4)],rm[2] if not hv else rm[3]);yy=np.mgrid[:h,:w][0];l=m&(yy+dither(h,w)*5>h*.45);c.rgb[l]=rm[1]*.35+rm[2]*.65 if not hv else rm[2];c.flat([rr(5,3,w-10,max(2,h*.16),2)],rm[4],clip=m);return c
PINK=lambda w,h,m=0:key(w,h,m,ramp('5a0c3c a01860 f0408c ff7ab4 ffd0e4'));BLUE=lambda w,h,m=0:key(w,h,m,BL);YEL=lambda w,h,m=0:key(w,h,m,GO);DARK=lambda w,h,m=0:key(w,h,m,ramp('0c0418 1c0e34 2e1a52 44287a 6a48a8'))
def BT(n,x,y,w,h,acts,t,sc=1,f=PINK,vis=(),tip='',grow=False):d=f is YEL;return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,'#4a1a04' if d else '#ffffff',sc,vis,tip,grow,shadow=not d)
def closer(m):c=key(24,24,m,RD);cross(c,12,11,CREAM,3.8);return c
def hall(seed=1,extra=None,floor=214):
    c=Cv(W,H);bricks(c,ramp('120828 180c34 1e1040 28164f'),seed,20,10);c.at(0,0);z=c.flat([Pg((0,floor),(W,floor),(W,H),(0,H))],'#1c0e34');yy,xx=np.mgrid[:H,:W];d=np.maximum(yy-floor,1);q=(((xx-240)/(d+26)*4.5+100).astype(int)+(np.log(d+8)*7).astype(int))%2==0;c.rgb[z&q]=hx('34186a');c.rgb[floor:floor+2]=hx('54308a')
    if extra:extra(c)
    return c
def cabinet(c,x,y,s,rm,col,k):
    c.at(x,y,s);c.part([Pg((-52,0),(-52,-150),(-46,-162),(46,-162),(52,-150),(52,0))],rm,k=.12);c.part([Pg((-48,-128),(48,-128),(48,-160),(-48,-160))],DK,k=.1);neon(c,[(-45,-131),(45,-131),(45,-157),(-45,-157)],col,1.5,True)
    c.flat([rr(-42,-122,84,56,3)],INK);c.flat([rr(-40,-120,80,52,2)],'#1a1040',.6)
    c.part([Pg((-52,-62),(52,-62),(58,-44),(-58,-44))],'iron',k=.4);[c.part([E_(q,-53,5,3.6)],r,k=.7) for q,r in((-30,RD),(-12,GO),(6,BL))];c.part([rr(20,-59,24,12,2)],DK);c.flat([Ln(1.4,(26,-53),(38,-53))],col,1)
    c.part([rr(-30,-34,60,24,3)],'iron',k=.2);c.flat([rr(-26,-30,52,16,2)],INK)
    for q in(-46,46):neon(c,[(q,-40),(q,-6)],col,1.4)
    if k==0:
        for j,q in enumerate((-27,0,27)):c.at(x,y,s);c.flat([rr(q-12,-117,24,46,2)],'#fff4e0',1);c.at(x+q*s,y-94*s,s*.95);[lambda:c.part([Pg((0,9),(-10,-3),(-5,-9),(5,-9),(10,-3))],'ice'),lambda:(c.part([E_(-4,4,4.6),E_(5,5,4.6)],RD),c.flat([Ln(1.4,(-4,0),(2,-9),(5,1))],'#2a7a34')),lambda:c.part([Pg((0,9),(-10,-3),(-5,-9),(5,-9),(10,-3))],'ice')][j]()
        c.at(x,y,s);c.part([Ln(4,(54,-80),(66,-84),(66,-108))],'steel');c.part([E_(66,-112,7)],RD)
    else:
        c.at(x,y-92*s,s);c.part([Pg((-20,14),(-20,-4),(20,-4),(20,14))],'wood');c.part([Sm((-20,-4),(-17,-17),(17,-17),(20,-4))],'wood',bias=.1);[c.part([Pg((q-2,14),(q-2,-14),(q+2,-14),(q+2,14))],GO) for q in(-13,13)];c.part([rr(-4,-7,8,9,1)],GO);[star(c,x+a*s,y-92*s+b*s,3.2*s,GO,False) for a,b in((-30,-14),(29,-16),(-31,8),(31,6))]
RW={'gems':[('Coal','coal',16,38,'#8a8a98'),('Gold','gold_ingot',6,27,'#ffcc44'),('Emeralds','emerald',5,18,'#5ae878'),('Diamonds','diamond',4,12,'#5ae8f0'),('Netherite','netherite_ingot',1,5,'#d080ff')],'chest':[('Bread','bread',16,34,'#c8a070'),('Pearls','ender_pearl',6,26,'#3ac8a0'),('Apples','golden_apple',3,20,'#ffcc44'),('Totem','totem_of_undying',1,13,'#f0e06a'),('Elytra','elytra',1,2,'#d080ff'),('Trident','trident',1,5,'#5ab0ff')]}
def roul(id,name,x,y,w,h,style,key_,bd,ptr,slot,dur,cards=5):
    e=S.el('roulette',name,x,y,w,h,(),mo());e['id']=id;e.update(slotSize=slot,slotGap=6,durationSec=dur,spinStyle=style,reels=3,cardCount=cards,winChance=100,bgColor='#12061e',borderColor=bd,pointerColor=ptr,tickSound='minecraft:block.note_block.hat;0.6;1.5',winSound='minecraft:entity.player.levelup;0.9;1.2',tooltip='',rewards=[dict(id=f'r{i+1}',name=n,item='minecraft:'+it,color=col,weight=wt,actions=[f'console:minecraft:give %player_name% minecraft:{it} {q}','save:luck_n+=1',f'message:&dYou won &f{q}x {n}&d!']) for i,(n,it,q,wt,col) in enumerate(RW[key_])]);return e
V={'luck_p1':'500','luck_p2':'1500'}
# 1 the hall
S.page('lucky_home','Lucky Arcade','lucky',V,'#0c0418')
def ex(c):
    cabinet(c,132,250,1.08,CAB,PK,0);cabinet(c,348,250,1.08,BL,CY,1);c.at(0,0);neon(c,[(130,10),(350,10),(362,24),(350,38),(130,38),(118,24)],YE,2,True)
    for x in range(136,350,12):c.flat([E_(x,10,1.7)],'#fff8d0',1);c.flat([E_(x,38,1.7)],'#fff8d0',1)
S.I('Arcade',hall(1,ex),0,0);S.T('LUCKY ARCADE',130,16,220,18,'#ffffff',2,'center',True)
S.T('GEM SPIN',82,86,100,9,PK,1.1,'center',True);S.T('TREASURE',298,86,100,9,CY,1.1,'center',True)
BT('Gem spin',68,226,128,36,[CK,'open:lucky_gems'],'PLAY  ${luck_p1}',1.35,PINK,grow=True);BT('Treasure',284,226,128,36,[CK,'open:lucky_chest'],'PLAY  ${luck_p2}',1.35,BLUE,grow=True)
S.B('Close',closer(0),closer(1),450,6,['close'])
FR=('{ready:lucky_free}','==','true');NF=('{ready:lucky_free}','!=','true')
BT('Free coin',202,176,76,38,['cooldown:20h@lucky_free|&eNext free coin: {cooldown:lucky_free}','save:luck_free=1','sound:minecraft:block.amethyst_block.chime;1;1.2','message:&eA free coin for GEM SPIN!'],'FREE COIN',1,YEL,[FR]);S.I('Coin taken',DARK(76,38),202,176,[NF]);S.T('Next coin',204,184,72,9,'#b8a0e0',.8,'center',vis=[NF]);S.T('{cooldown:lucky_free}',204,196,72,9,'#ffffff',.9,'center',vis=[NF])
# machines
def machine(pid,title,col,rm,rid,style,rk,price,box_,slot,dur,free):
    S.page(pid,title,'',{},'#0c0418');x,y,w,h=box_
    def ex(c):
        c.at(0,0);c.part([rr(8,38,302,230,12)],rm,k=.07);c.part([rr(16,46,286,40,6)],DK,k=.1);neon(c,[(20,50),(298,50),(298,82),(20,82)],col,1.8,True);c.part([rr(x-8,y-8,w+16,h+16,6)],'iron',k=.12);c.flat([rr(x-3,y-3,w+6,h+6,3)],INK)
        for q in range(22,300,14):c.flat([E_(q,43,1.8)],'#fff4b0',1)
        c.part([rr(318,38,154,230,8)],DK,k=.05);neon(c,[(322,42),(468,42),(468,264),(322,264)],col,1.5,True)
    S.I('Machine',hall(3,ex,240),0,0);S.T(title.upper(),22,58,274,18,'#ffffff',2.2,'center',True)
    b=[]
    for m in(0,1):c=DARK(24,24,m);arrowl(c,11,11,CREAM);b.append(c)
    S.B('Back',b[0],b[1],8,7,[CK,'open:lucky_home']);S.T('YOU HAVE $%vault_eco_balance_formatted%',42,14,220,10,YE,1.1,big=True);S.B('Close',closer(0),closer(1),450,6,['close'])
    roul(rid,title,x,y,w,h,style,rk,col,YE,slot,dur)
    tot=sum(r[3] for r in RW[rk]);S.T('CHANCES',326,50,138,10,'#ffffff',1.2,'center',True);n=len(RW[rk]);st=186//n
    for i,(nm,it,q,wt,c_) in enumerate(RW[rk]):yy=66+i*st;S.IT(it,330,yy+1,20);S.T(f'{q}x {nm}',355,yy+7,74,9,c_,.8);S.T(f'{wt*100//tot}%',428,yy+7,34,9,'#ffffff',1,'right',True)
    spin=['sound:minecraft:block.iron_trapdoor.open;0.8;1.2','spin:'+rid];cd=f'cooldown:{int(dur)+2}s@{rid}|&eThe machine is still running.'
    F1=('{saved:luck_free|0}','>=',1);F0=('{saved:luck_free|0}','<',1)
    BT('Spin',60,226,198,36,[cd,'pay:{%s}'%price]+spin,'SPIN  ${%s}'%price,1.7,PINK if rk=='gems' else BLUE,[F0] if free else [],grow=True)
    if free:BT('Free spin',60,226,198,36,[cd,'require:{saved:luck_free|0} >= 1|&eNo free coin.','save:luck_free=0']+spin,'FREE SPIN',1.7,YEL,[F1],grow=True)
    S.T('{saved:luck_n|0} prizes won',326,250,138,9,'#b8a0e0',.85,'center')
machine('lucky_gems','Gem Spin',PK,CAB,'gem_reels','slot_v','gems','luck_p1',(78,98,162,118),38,4,True)
machine('lucky_chest','Treasure',CY,BL,'chest_row','csgo','chest','luck_p2',(26,120,266,74),52,5,False)
S.save('kaizer_lucky')
