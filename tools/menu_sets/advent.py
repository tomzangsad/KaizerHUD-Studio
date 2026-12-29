"""Snow Calendar: /advent, twenty-four doors in a winter house, one a day"""
from lib import *
S=Set('snowcalendar','adve',7);K=Kit(S,'6a0c18 a8182a e03848 ff7480 ffc4c8','123a2c 1e6046 348c64 64b88c b0ecc8',ink='#1c1018',dark='')
CR,GO='#fff8ec','#ffd86a';BR=ramp('5a2a24 8a4636 b86a4c dc946c')
GI=[('cookie',16),('coal',32),(None,200),('sweet_berries',16),('iron_ingot',8),('snow_block',16),(None,400),('golden_carrot',8),('candle',4),('ender_pearl',4),('gold_ingot',8),(None,600),('spruce_sapling',4),('honey_bottle',4),('diamond',1),('firework_rocket',16),(None,800),('golden_apple',2),('experience_bottle',16),('emerald',12),(None,1200),('diamond',3),('totem_of_undying',1),('netherite_ingot',1)]
S.page('advent_home','Snow Calendar','advent',{},'#1c2454');c=solid(W,H);vgrad(c,ramp('141a44 20296a 343f90 5460b0 8088cc'),0,262,1.2);r=np.random.RandomState(8)
for x,s in((16,1.9),(50,1.4),(444,1.7),(470,2)):
    c.at(x,252,s);c.part([Pg((-2,1),(-2,-6),(2,-6),(2,1))],'wood')
    for w,h in((14,-4),(11,-14),(7.5,-24)):c.part([Pg((-w,h),(0,h-15),(w,h))],K.R['s'][:4]);c.flat([Pg((-w*.55,h-7),(0,h-15),(w*.55,h-7),(w*.2,h-6),(0,h-9),(-w*.2,h-6))],'#f4faff')
c.at(0,0);c.part([Pg((78,254),(78,70),(240,4),(402,70),(402,254))],BR,k=.04)
for y in range(76,254,9):
    for x in range(80+(y//9%2)*8,400,16):c.flat([Pg((x,y),(x+14,y),(x+14,y+1),(x,y+1))],BR[1]);
c.part([Pg((62,80),(240,2),(418,80),(410,92),(240,18),(70,92))],ramp('a8c0e0 d0e0f4 f4faff ffffff'),k=.5);[c.part([Pg((x-3,88-abs(240-x)*-.0),(x+3,88),(x,88+7+x%9))],ramp('a8d0f0 d8f0ff ffffff'),out=False) for x in()]
c.part([Pg((330,30),(356,30),(356,66),(330,54))],BR,k=.2);c.part([rr(326,22,34,11,4)],ramp('a8c0e0 d0e0f4 f4faff ffffff'));c.part([Pg((-5,248),(W+5,248),(W+5,H+5),(-5,H+5))],ramp('a8c0e0 d0e0f4 f0f8ff ffffff'),k=.5)
for _ in range(120):x,y=r.randint(0,W),r.randint(0,246);c.at(x,y);c.flat([E_(0,0,r.choice([.7,1.1,1.6]))],'#ffffff')
S.I('House in the snow',c,0,0);S.T('SNOW',8,10,80,14,CR,1.8,big=True);S.T('CALENDAR',8,27,90,12,CR,1.35,big=True);K.close()
N='{saved:adv_n|0}';RE=('{ready:adv_day}','==','true');NR=('{ready:adv_day}','!=','true')
def win(k,st):
    c=Cv(46,41);c.at(0,0);c.part([rr(2,2,42,36,2)],ramp('a89080 d0bca8 f4e8d8 ffffff'),k=.3)
    if st=='shut':
        for q in(0,1):c.part([Pg((5+q*18,5),(22+q*18,5),(22+q*18,34),(5+q*18,34))],K.R['p' if (k+k//6)%2 else 's'][:4],k=.2);[c.flat([Ln(1,(7+q*18,y),(20+q*18,y))],K.R['p' if (k+k//6)%2 else 's'][0]) for y in(12,19,26)]
    else:c.flat([rr(5,5,36,29,1)],'#ffdc7a' if st=='open' else '#fff4c0');c.flat([Ln(1.4,(23,5),(23,34)),Ln(1.4,(5,19),(41,19))],'#d8a848') if st=='open' else None
    if st=='now':e=nd.binary_dilation(c.a,iterations=2)&~c.a;c.rgb[e]=hx(GO);c.a|=e
    c.at(0,0);c.part([Sm((0,38),(10,34),(24,36),(38,34),(46,38),(44,41),(2,41))],ramp('d0e0f4 f4faff ffffff'),out=False);return c
for k,(it,q) in enumerate(GI):
    x=93+k%6*50;y=78+k//6*43;done=[(N,'>',k)];now=[(N,'==',k),RE];later=[(N,'<',k)];wait=[(N,'==',k),NR]
    S.I('Open door',win(k,'open'),x,y,done)
    if it:S.IT(it,x+12,y+8,22,done)
    else:S.T('$',x+8,y+11,30,16,'#a86a10',2,'center',True,done,shadow=False)
    give=f'console:eco give %player_name% {q}' if it is None else f'console:minecraft:give %player_name% minecraft:{it} {q}'
    S.B(f'Door {k+1}',win(k,'now'),None,x,y,[f'require:{N} == {k}|&eOne door after the other.','cooldown:20h@adv_day|&eThe next door opens in {cooldown:adv_day}.',f'save:adv_n={k+1}','sound:minecraft:block.wooden_door.open;0.9;1.2','sound:minecraft:block.amethyst_block.chime;1;1.3',give],vis=now,grow=True);S.T(str(k+1),x,y+11,46,16,'#a01c2c',2,'center',True,now,shadow=False)
    for v in(later,wait):S.I('Shut door',win(k,'shut'),x,y,v)
    for v in(later,wait):S.T(str(k+1),x,y+12,46,14,CR,1.6,'center',True,v)
S.T('Your door is waiting.',140,256,200,9,'#2a3a7a',1,'center',vis=[RE,(N,'<',24)],shadow=False);S.T('Next door in {cooldown:adv_day}',140,256,200,9,'#2a3a7a',1,'center',vis=[NR,(N,'<',24)],shadow=False);S.T('All doors are open. Happy new year!',120,256,240,9,'#2a3a7a',1,'center',vis=[(N,'>=',24)],shadow=False)
S.save('kaizer_advent')
