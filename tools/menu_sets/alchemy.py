"""Witch's Kettle: /alchemy, choose a brew, watch the kettle, drink"""
from lib import *
S=Set('witchkettle','alch',10);K=Kit(S,'2a4a10 4a7a1a 86c02c c0f050 f0ffb0','2a1a40 44306a 6a4c98 9474c8 c8b0f0',ink='#120a18',dark='p')
CR,SO,LI='#f0e6ff','#a894c8','#c8ff70'
BREW=[('strength','OX BLOOD','Hit harder','#e04a3a',180,8),('speed','HARE LEG','Run faster','#5ad0ff',120,8),('jump_boost','FROG SPRING','Jump higher','#8ae04a',100,8),('night_vision','OWL EYE','See at night','#5a6aff',80,10),('invisibility','GHOST MILK','Nobody sees you','#c8d0e0',400,3),('regeneration','ROSE DEW','Heals you','#ff7ac8',250,2),('fire_resistance','DRAGON SPIT','Fire tickles','#ff9a2a',160,8),('slow_falling','FEATHER TEA','Fall softly','#fff0c0',90,5)]
def flask(c,x,y,s,col):
    r=np.array([hx(col)*.35,hx(col)*.65,hx(col),np.minimum(hx(col)*1.3+20,255)]);c.at(x,y,s);c.part([Sm((-3,-6),(3,-6),(4,0),(10,8),(7,15),(-7,15),(-10,8),(-4,0))],'silk');c.part([Sm((-7,6),(7,6),(8,10),(6,13),(-6,13),(-8,10))],r,out=False);c.part([rr(-4,-10,8,5,1)],'wood');c.flat([E_(-5,6,1,2.4)],'#ffffff');c.flat([E_(2,8,1),E_(-1,11,.8)],'#ffffff')
def kettle(c,x,y,s,col):
    r=np.array([hx(col)*.4,hx(col)*.7,hx(col),np.minimum(hx(col)*1.35+20,255)])
    c.at(x,y,s);[c.part([Ln(4,(q,-3),(q*1.3,8))],'iron') for q in(-22,22)]
    c.flat([Sm((-26,8),(-18,-2),(-10,-14),(-4,-3),(3,-18),(9,-4),(17,-12),(26,8))],'#ff7a1c',1);c.flat([Sm((-14,8),(-6,-5),(2,-8),(10,-3),(14,8))],'#ffe28a',1);[c.part([Ln(4,(a,8),(b,4))],'wood') for a,b in((-26,12),(26,-12))]
    c.part([Sm((-34,-44),(-40,-24),(-30,-4),(0,4),(30,-4),(40,-24),(34,-44))],ramp('0c0a12 1a1822 2c2a38 444254 666478'),k=.7);c.part([('e',0,-44,37,9)],ramp('1a1822 2c2a38 444254 666478'),k=.4);c.part([('e',0,-44,31,6)],r,k=.6);c.em[c.mask([('e',0,-44,31,6)])]=hx(col)*.9
    for a,b,q in((-16,-46,5),(6,-48,6.5),(18,-44,4),(-4,-43,3.4)):c.at(x+a*s,y+b*s,s);c.part([E_(0,0,q)],r,k=.8);c.flat([E_(-q*.35,-q*.4,q*.2)],'#ffffff')
    for a,b,q in((-12,-66,3),(8,-74,4),(20,-62,2),(-2,-88,2.4),(14,-94,1.6)):c.at(x+a*s,y+b*s,s);c.flat([E_(0,0,q)],col,.9);c.flat([E_(-q*.3,-q*.3,q*.3)],'#ffffff',1)
def hut(c):
    c.at(0,0);c.part([Pg((-5,-5),(W+5,-5),(W+5,H+5),(-5,H+5))],ramp('1a1226 281c3a 3a2a50 4e3a68'),k=.04,bias=-.12,tex=.14)
    for x in(4,160,322,476):c.part([Ln(11,(x,-6),(x+6*math.sin(x),130),(x,280))],'wood',tex=.12,bias=-.14)
    for x,l in((40,34),(66,46),(92,30),(200,26),(228,38),(262,30),(290,44)):
        c.at(x,0);c.flat([Ln(1,(0,0),(0,l))],'#6a5a40');[c.part([E_(a,l+b,4,5)],'leaf' if x%3 else 'robe',out=False) for a,b in((-3,2),(3,3),(0,8))]
    web(c,0,0,1,1,46);web(c,W-1,0,-1,1,40);c.at(0,0);c.part([Pg((-5,236),(W+5,236),(W+5,H+5),(-5,H+5))],'wood',k=.12,bias=-.1)
S.page('alchemy_home',"Witch's Kettle",'alchemy',{'alch_pick':'1'},'#1a1226')
c=solid(W,H);hut(c)
for y in(92,150):c.at(0,0);c.part([Pg((330,y),(474,y),(474,y+5),(330,y+5))],'wood',k=.6,bias=.1)
light(c,[(118,190,190,(.8,1.2,.7),1),(400,110,150,(1,.8,1.3),.8)],(.45,.42,.55),.8);S.I('Hut',c,0,0)
S.T("WITCH'S KETTLE",14,12,240,18,CR,2.2,big=True);K.close()
for i,(ef,n,d,col,p,mi) in enumerate(BREW):
    v=[('{alch_pick}','==',i+1)];c=Cv(170,190);kettle(c,85,176,1.7,col);S.I('Kettle '+n.title(),c,76,34,v)
    x=332+i%4*35;y=54+i//4*58
    for m,vv in((0,[('{alch_pick}','!=',i+1)]),(1,v)):
        a=Cv(34,40);h_=Cv(34,40)
        if m:a.at(17,20);a.flat([E_(0,0,16)],col);a.rgb[a.a]=a.rgb[a.a]*.5+hx('281c3a')*.5
        flask(a,17,20,1.05,col);flask(h_,17,17,1.15,col)
        if m:S.I(n.title()+' chosen',a,x,y,vv)
        else:S.B('Look at '+n.title(),a,h_,x,y,['sound:minecraft:block.brewing_stand.brew;0.5;1.6',f'set:alch_pick={i+1}'],vis=vv,tip='&f'+n.title())
c=K.f(146,82,'s');S.I('Recipe',c,328,168)
for i,(ef,n,d,col,p,mi) in enumerate(BREW):
    v=[('{alch_pick}','==',i+1)];S.T(n,334,176,134,12,col,1.35,'center',True,v);S.T(f'{d}, {mi} min',334,192,134,9,CR,.95,'center',vis=v)
    K.B('Drink '+n.title(),340,208,122,32,[f'pay:{p}','sound:minecraft:entity.generic.drink;1;1',f'console:minecraft:effect give %player_name% minecraft:{ef} {mi*60} {1 if ef in("speed","jump_boost") else 0}'],f'DRINK  ${p}',1.3,vis=v,grow=True)
K.B('Ingredients',214,226,104,28,[CK,'open:alchemy_shelf'],'INGREDIENTS',1.05,'s');K.B('Milk',14,226,80,28,['pay:20','sound:minecraft:entity.generic.drink;1;1.2','console:minecraft:effect clear %player_name%'],'MILK  $20',1,'d',tip='&fTakes every effect away')
S.page('alchemy_shelf','Ingredients','',{},'#1a1226');c=solid(W,H);hut(c)
for y in(98,164,230):c.at(0,0);c.part([Pg((14,y),(466,y),(466,y+6),(14,y+6))],'wood',k=.6,bias=.14)
light(c,[(240,140,280,(1,.95,1.2),1)],(.5,.47,.6),.7);S.I('Hut',c,0,0);K.back('alchemy_home');S.T('INGREDIENTS',36,10,200,16,CR,2,big=True);S.T('$%vault_eco_balance_formatted%',330,13,112,10,LI,1.2,'right',True);K.close()
def jar():
    c=Cv(68,48);c.at(34,46);c.part([Sm((-20,0),(-23,-10),(-22,-32),(-15,-38),(15,-38),(22,-32),(23,-10),(20,0))],ramp('3a4a6a 5a6f94 8aa4c4 c4dcec'),k=.25,bias=-.12);c.part([rr(-15,-44,30,8,2)],'wood');c.flat([Sm((-19,-10),(-20,-28),(-16,-32),(-16,-10))],'#d8ecf8');return c
for k,(it,n,q,p) in enumerate((('nether_wart','Wart',8,60),('blaze_powder','Blaze',4,120),('redstone','Redstone',16,60),('glowstone_dust','Glow',16,90),('fermented_spider_eye','Bad eye',4,80),('ghast_tear','Tear',1,300),('magma_cream','Cream',4,110),('rabbit_foot','Foot',1,150),('spider_eye','Eye',4,50),('sugar','Sugar',16,30),('glass_bottle','Bottles',16,40),('gunpowder','Powder',8,70),('phantom_membrane','Skin',2,140),('golden_carrot','Carrot',4,120),('turtle_helmet','Shell',1,1200),('dragon_breath','Breath',1,900),('brewing_stand','Stand',1,250),('cauldron','Cauldron',1,200))):
    x=18+k%6*75;y=50+k//6*66;S.I('Jar',jar(),x,y);S.IT(it,x+22,y+15,24);K.B('Buy '+n,x+3,y+46,62,17,['sound:minecraft:block.brewing_stand.brew;0.4;1.4',f'buy:minecraft:{it}:{q}:{p}'],f'{q} - ${p}',.72,tip=f'&f{q}x {n}')
S.save('kaizer_alchemy')
