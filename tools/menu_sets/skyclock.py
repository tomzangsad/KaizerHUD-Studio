"""Sky Clock: /sky, your own time and weather"""
from lib import *
S=Set('skyclock','skyc',4);K=Kit(S,'6a4410 a87018 e8b03c ffdc78 fff6c8','1c2c5a 2c4688 4a6ec0 7ca0ec c4dcff',ink='#0c1024',dark='p',shape='c',r=4)
CR='#fff6dc'
T_=[('dawn','DAWN','23400','3a3a7a 8a5a9a e08a90 ffc49a ffe8b8',(130,150)),('day','DAY','noon','2a7ad8 4a9cf0 7abcfa a8dafc d8f2ff',(240,60)),('dusk','DUSK','sunset','2a1a54 6a2c6e c04a5c ff8a4a ffcf6a',(350,150)),('night','NIGHT','midnight','080c24 10183c 1a2658 283a78 3c5498',(240,64))]
def world(k):
    _,n,_,sk,(mx,my)=T_[k];c=solid(W,H);vgrad(c,ramp(sk),0,200,1.2)
    if k==3:
        r=np.random.RandomState(5);[c.rgb.__setitem__((r.randint(0,150),r.randint(0,W)),hx('ffffff')*r.uniform(.5,1)) for _ in range(130)]
        c.at(mx,my);c.part([E_(0,0,26)],ramp('a8a888 d0d0b0 f0f0d8 ffffff'),k=.3);[c.flat([E_(a,b,q)],'#c8c8a8') for a,b,q in((-8,-6,5),(7,7,6),(8,-11,3))]
    else:
        c.at(mx,my)
        for q in range(16):a=q*math.pi/8;c.flat([Pg((30*math.cos(a-.07),30*math.sin(a-.07)),((46 if q%2 else 39)*math.cos(a),(46 if q%2 else 39)*math.sin(a)),(30*math.cos(a+.07),30*math.sin(a+.07)))],'#fff0a0')
        c.part([E_(0,0,26)],'gold' if k!=1 else ramp('e0a020 ffd040 fff080 ffffe0'),k=.5)
    for x,y,s in((60,70,1.1),(400,54,1.2),(330,104,.8),(120,112,.7)):cloud(c,x,y,s,[ramp('a06a9a d88aa0 ffb8a8 ffe0c8'),None,ramp('6a2c5a b04a60 f0805a ffc080'),ramp('1c2850 2c3c6c 40548c 5a70a8')][k])
    G=[ramp('2a4a4a 3e6a54 5c8e5c 8ab070'),ramp('2a6a34 46a03e 78c84a b4e868'),ramp('3a2c3a 5c4238 8a6040 b88450'),ramp('0e1e30 162e3e 20424c 2e5a5c')][k];c.at(0,0)
    c.part([Sm((-10,196),(80,168),(170,190),(270,160),(370,186),(490,164),(490,280),(-10,280))],G,k=.3);house(c,250,176,1.5);tree(c,196,186,1.4,G);tree(c,306,180,1.6,G);tree(c,70,186,1.3,G);tree(c,420,180,1.2,G)
    if k==0 or k==2 or k==3:
        for q in(238,262):c.at(q,164);c.flat([rr(-3,-4,6,7,0)],'#ffe28a',1)
    if k==3:m=np.zeros((H,W),bool);m[140:]=True;c.rgb[m]=np.maximum(c.rgb[m]*np.array([.42,.5,.75]),c.em[m])
    return c
S.page('sky_home','Sky Clock','sky',{'sky_t':'day','sky_w':'sun'},'#0c1024')
for k,(v,n,a,_,_2) in enumerate(T_):S.I('World '+n.lower(),world(k),0,0,[('{sky_t}','==',v)])
def drops(k):
    c=Cv(W,190);r=np.random.RandomState(3)
    for _ in range(260):x,y=r.randint(0,W),r.randint(24,186);c.at(x,y);c.flat([Ln(1,(0,0),(-2,6))],'#a8c8f0')
    for x,y,s in((40,18,2),(120,12,2.3),(210,16,2.4),(300,10,2.3),(390,16,2.4),(470,14,2)):cloud(c,x,y,s,ramp('3a4258 565f78 7a849c a4aec4'))
    return c
S.I('Rain',drops(0),0,0,[('{sky_w}','==','rain')]);c=K.f(190,34,'s');S.I('Name plate',c,145,8);S.T('SKY CLOCK',145,17,190,16,CR,2,'center',True);K.close()
c=Cv(464,64);c.at(0,0);c.part([rr(0,0,464,64,10)],ramp('0c1430 1a2650 283a74 3c549a'),k=.12,bias=-.05);c.flat([Ln(2,(26,19),(274,19))],'#7ca0ec');S.I('Panel',c,8,200)
for k,(v,n,a,_,_2) in enumerate(T_):
    x=18+k*70;on=[('{sky_t}','==',v)];act=['sound:minecraft:block.note_block.bell;0.6;%.1f'%(1.2+k*.2),'playertime:'+a,'set:sky_t='+v]
    K.B(n.title(),x,212,66,40,act,n,1.15,'s',[('{sky_t}','!=',v)]);S.I(n.title()+' chosen',K.f(66,40,'p'),x,212,on);S.T(n,x,226,66,10,K.ink,1.15,'center',True,on,shadow=False)
for k,(v,n) in enumerate((('sun','SUN'),('rain','RAIN'))):
    x=306+k*50;on=[('{sky_w}','==',v)];K.B(n.title(),x,212,47,40,['sound:minecraft:%s;0.5;1.2'%('block.note_block.chime' if k==0 else 'weather.rain'),'playerweather:'+('clear' if k==0 else 'rain'),'set:sky_w='+v],n,1.05,'s',[('{sky_w}','!=',v)]);S.I(n.title()+' chosen',K.f(47,40,'p'),x,212,on);S.T(n,x,226,47,10,K.ink,1.05,'center',True,on,shadow=False)
K.B('Server sky',410,212,54,40,[CK,'playertime:reset','playerweather:reset','set:sky_t=day','set:sky_w=sun','message:&eYou see the sky of the server again.'],'RESET',1,'d');S.save('kaizer_skyclock')
