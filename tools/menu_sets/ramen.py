"""Ramen Bar: /ramen, warm food that does something. A Real mouse set"""
from lib import *
S=Set('ramenbar','rame',13);K=Kit(S,'6a1410 a82018 e03c24 ff7450 ffc0a0','2a1a16 46302a 6a4c40 947060 c8a48c',g='7a4a0c b87a18 f0b43c ffd878 fff4c0',ink='#1c0c0a',dark='g')
CR,SO='#fff2dc','#d8b498'
BO=[('Shoyu','cooked_beef',12,'saturation',5,'You are full at once',60,'8a4a1c'),('Miso','cooked_porkchop',12,'resistance',300,'Harder to hurt, 5 min',140,'c8842c'),('Shio','cooked_cod',12,'water_breathing',300,'Breathe water, 5 min',120,'e8d49a'),('Spicy','cooked_chicken',12,'strength',300,'Hit harder, 5 min',160,'c82c1a'),('Green','baked_potato',12,'haste',300,'Dig faster, 5 min',150,'5a9a3a'),('Gold','golden_carrot',12,'regeneration',60,'Heals you, 1 min',260,'f0b43c')]
def bowl(k,s=1,w=100,h=74):
    c=Cv(w,h);c.at(w/2,h-6,s);n,*_,col=BO[k];br=np.array([hx(col)*.5,hx(col)*.75,hx(col),np.minimum(hx(col)*1.25+14,255)])
    c.part([Sm((-34,-30),(-31,-10),(-14,2),(14,2),(31,-10),(34,-30))],[ramp('5a0c0c 9a1c18 d03a28 f07050'),ramp('142a4a 24487a 3f70b0 78a8dc')][k%2],k=.8);[c.flat([Pg((q-4,-16),(q,-21),(q+4,-16),(q,-11))],'#fff2dc') for q in(-18,0,18)]
    c.part([('e',0,-31,35,10)],ramp('8a7a6a c4b49c f0e4cc ffffff'),k=.3);c.part([('e',0,-31,30,7.4)],br,k=.3)
    for q in range(5):c.flat([Ln(1.8,*[(-20+q*5+4*math.sin(t*.9+q),-35+t*1.4) for t in range(6)])],'#ffe49a')
    c.part([('e',13,-33,7,4.6)],ramp('b8a898 e0d4c4 fffaf0 ffffff'),k=.6);c.flat([('e',13,-33,3.2,2.2)],'#ffa42c');c.part([('e',-16,-29,8,3.6)],ramp('5a2a1a 8a4a30 b87858 dcA888'.lower()),k=.5)
    c.part([Pg((17,-36),(25,-50),(33,-46),(27,-33))],ramp('0c1c14 183024 284a38'));[c.flat([E_(a,b,1.3)],'#4aa03a') for a,b in((-4,-28),(2,-30),(-1,-26),(6,-27))]
    if k==3:c.part([Sm((-6,-36),(-2,-40),(6,-37),(2,-34))],'blood')
    c.part([Ln(2,(-36,-48),(4,-31))],'wood');c.part([Ln(2,(-30,-52),(8,-32))],'wood')
    return c
S.page('ramen_home','Ramen Bar','ramen',{},mouse=True);c=solid(388,216,'#24120f')
for x in range(0,388,32):c.at(0,0);c.flat([Pg((x,0),(x+31,0),(x+31,216),(x,216))],'#2e1814')
c.at(0,0);c.part([Pg((-4,150-6),(392,144),(392,220),(-4,220))],ramp('4a2416 7a4028 b06840 dca070'),k=.06,bias=-.1);c.part([Pg((-4,141),(392,141),(392,148),(-4,148))],ramp('4a2416 7a4028 b06840 dca070'),k=.8,bias=.1)
for k in range(8):
    x=4+k*48;c.at(x,0);c.part([Pg((0,0),(46,0),(46,30),(23,34),(0,30))],K.R['p'] if k%2==0 else ramp('6a1410 a82018 d0341e e85030'),k=.2)
for x in(40,350):c.at(x,54);c.part([Sm((-13,0),(-9,-13),(9,-13),(13,0),(9,13),(-9,13))],K.R['p'],k=.7,bias=.12);c.part([rr(-6,-17,12,5,1)],'iron');c.part([rr(-6,12,12,4,1)],'iron')
light(c,[(40,56,110,(1.3,.95,.6),1),(350,56,110,(1.3,.95,.6),1),(194,120,200,(1.1,.9,.7),.9)],(.62,.58,.62),.6);S.I('Bar',c,0,0);S.T('RAMEN BAR',84,42,220,14,CR,2,'center',True);K.B('Close',322,0,62,27,['close'],'CLOSE',1,'s')
for k,(n,it,q,ef,sec,d,p,col) in enumerate(BO):
    x=10+k%3*125;y=62+k//3*78;S.I(n,bowl(k,.82,92,60),x+14,y-6);S.T(n.upper(),x,y+51,64,9,CR,1.05,'center',True);K.B('Eat '+n,x+62,(y+48)//9*9,58,18,[f'pay:{p}','sound:minecraft:entity.generic.eat;1;1','console:minecraft:effect give %player_name% minecraft:saturation 2 3',f'console:minecraft:effect give %player_name% minecraft:{ef} {sec} 0'],f'${p}',1.05,'g',tip=f'&f{n} ramen\n&7{d}')
S.save('kaizer_ramen')
