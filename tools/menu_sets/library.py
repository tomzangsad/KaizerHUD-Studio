"""Star Library: /library, levels for money and money for levels"""
from lib import *
S=Set('starlibrary','libr',8);K=Kit(S,'2a5a14 4a8a20 88cc34 c4f468 f0ffc0','4a1c20 742c30 a44844 d07c68 f4c0a4',ink='#1a100c',dark='p')
CR,SO,LI='#fff0d4','#c8a888','#c8ff70';WD=ramp('24120a 43210f 6a381a 945628 bc7e42')
def hall():
    c=solid(W,H,'#1c100c');r=random.Random(6)
    for y in range(-6,230,44):
        for x in range(-4,W,1):pass
        c.at(0,0);c.part([Pg((-4,y+38),(W+4,y+38),(W+4,y+44),(-4,y+44))],WD,k=.6);x=2
        while x<W:
            w=r.choice([5,6,7,8,9]);h=r.randint(25,36);cl=ramp(r.choice(['3a0e14 6a1c24 9c343a','14283c 24465e 3c6c88','1c3420 325634 527c4e','4a300e 765018 a8782c','2e1a40 4e3068 744c94','3c2c24 5e4838 86684e']));c.part([Pg((x,y+38),(x,y+38-h),(x+w,y+38-h),(x+w,y+38))],cl,k=.5);c.flat([Ln(1,(x+1.5,y+44-h),(x+w-1,y+44-h))],'#d8a848') if r.random()<.5 else None;x+=w+1+(r.random()<.08)*6
    for x in(116,364):c.at(0,0);c.part([Pg((x-7,-4),(x+7,-4),(x+7,232),(x-7,232))],WD,k=.4,bias=.06)
    c.part([Pg((-5,228),(W+5,228),(W+5,H+5),(-5,H+5))],K.R['s'],k=.05,bias=-.12);c.flat([Ln(2,(0,234),(W,234))],'#d8a848')
    c.part([Sm((116,232),(116,96),(150,38),(240,14),(330,38),(364,96),(364,232))],WD,k=.1,bias=.02);z=c.flat([Sm((126,232),(126,100),(158,48),(240,26),(322,48),(354,100),(354,232))],'#0c1030');yy=np.mgrid[:H,:W][0];i=np.clip((yy-26)/200*4+dither(H,W),0,3).astype(int);c.rgb[z]=ramp('0c1030 182050 2c3a80 5060a8')[i][z];n=np.random.RandomState(4)
    for _ in range(110):a,b=n.randint(126,354),n.randint(30,220);c.rgb[b,a]=hx('ffffff') if z[b,a] else c.rgb[b,a]
    pts=[(170,90),(196,70),(222,84),(250,60),(282,74),(308,64),(300,100)];c.flat([Ln(1,*pts)],'#7088d0',clip=z);[c.flat([E_(a,b,2)],'#ffffff',clip=z) for a,b in pts];return c
S.page('library_home','Star Library','library',{},'#1c100c');c=hall()
c.at(240,232);c.part([Pg((-44,0),(-34,-10),(34,-10),(44,0))],WD);c.part([Pg((-8,-10),(-6,-44),(6,-44),(8,-10))],WD);c.part([Pg((-46,-46),(46,-46),(38,-38),(-38,-38))],WD,bias=.1)
light(c,[(240,120,200,(1.1,1.15,1.35),1),(50,60,110,(1.3,.95,.6),.8),(430,60,110,(1.3,.95,.6),.8)],(.5,.46,.5),.75);S.I('Library',c,0,0)
b=Cv(112,54);b.at(56,46);b.part([Pg((-52,-2),(-50,-32),(0,-24),(50,-32),(52,-2),(0,6))],K.R['s'],k=.3);b.part([Sm((-48,-6),(-46,-36),(-22,-38),(0,-28),(0,2),(-22,-8))],ramp('b89868 e0c898 fff0cc ffffff'),k=.3);b.part([Sm((48,-6),(46,-36),(22,-38),(0,-28),(0,2),(22,-8))],ramp('b89868 e0c898 fff0cc ffffff'),k=.3);[b.flat([Ln(1,(s*8,-26+q*5),(s*40,-31+q*5))],'#a8804c') for q in range(4) for s in(-1,1)];S.I('Open book',b,184,140,loop='float',ms=4200)
S.T('STAR LIBRARY',130,8+30,220,16,CR,2,'center',True);S.T('%player_level%',170,96,140,34,LI,4.4,'center',True);S.T('your level',170,132,140,9,CR,1,'center');K.close()
for side,x,t,rows,f in((0,8,'LEARN',((5,300),(10,700),(30,2500)),'p'),(1,372,'TEACH',((5,150),(10,320),(30,1000)),'s')):
    S.I(t.title()+' board',K.f(102,28,'s' if side==0 else 'p'),x,44);S.T(t,x,52,102,12,CR if side==0 else K.ink,1.5,'center',True,shadow=side==0);S.T('money into levels' if side==0 else 'levels into money',x,76,102,9,CR,.75,'center')
    for k,(l,p) in enumerate(rows):
        a=[f'pay:{p}','sound:minecraft:entity.player.levelup;0.7;1.2',f'console:minecraft:xp add %player_name% {l} levels'] if side==0 else [f'require:%player_level% >= {l}|&cYou need {l} levels for that.','cooldown:3s@lib_sell|&eOne moment.','sound:minecraft:block.enchantment_table.use;0.8;1',f'console:minecraft:xp add %player_name% -{l} levels',f'console:eco give %player_name% {p}']
        y=90+k*44;K.B(f'{t.title()} {l}',x,y,102,38,a,'',1,f,grow=True);S.T(f'{l} LEVELS',x,y+7,102,10,K.ink if f=='p' else CR,1.2,'center',True,shadow=f!='p');S.T(f'${p:,}' if side==0 else f'+${p:,}',x,y+21,102,9,'#2a4a0c' if f=='p' else '#ffe0a0',1,'center',shadow=f!='p')
S.T('$%vault_eco_balance_formatted%',160,248,160,10,'#ffd86a',1.3,'center',True);S.save('kaizer_library')
