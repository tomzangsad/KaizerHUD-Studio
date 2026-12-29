"""Pixel Palace: /events, four posters for the events of the week"""
from lib import *
S=Set('pixelpalace','cine',12);K=Kit(S,'6a0c14 a01820 dc3030 ff7460 ffc4a8','4a3008 80560e c4901c f4c84c fff0a8',ink='#1a080c',dark='s')
CR,SO,GO='#fff2dc','#c89ca0','#ffd45a'
EV=[('MON','monday','BOSS NIGHT','Bring a good sword','weekly mon 20:00','ev_go_1'),('WED','wednesday','TREASURE RUN','Fast feet, big chest','weekly wed 19:00','ev_go_2'),('FRI','friday','BUILD BATTLE','One hour, one theme','weekly fri 20:00','ev_go_3'),('SUN','sunday','GRAND RACE','Elytra and nerves','weekly sun 18:00','ev_go_4')]
c=solid(W,H,'#2a0c14')
for x in range(0,W,16):c.at(0,0);c.flat([Pg((x,0),(x+8,0),(x+8,H),(x,H))],'#340f18')
c.at(0,0);c.part([Pg((-5,236),(W+5,236),(W+5,H+5),(-5,H+5))],K.R['p'],k=.1,bias=-.12);[c.flat([Pg((x,250),(x+6,244),(x+12,250),(x+6,256))],'#f4c84c') for x in range(4,W,30)]
c.part([Pg((52,4),(428,4),(442,40),(38,40))],K.R['s'],k=.12);c.flat([rr(56,9,368,26,3)],'#fff8e4');[c.flat([Ln(1,(56,y),(424,y))],'#d8c8a0') for y in(17,26)]
for x in range(48,436,11):c.at(x,41);c.flat([E_(0,0,2.6)],'#fff4a0',1);c.at(x+5,4);c.flat([E_(0,0,2)],'#fff4a0',1)
light(c,[(240,30,300,(1.3,1.05,.8),1)],(.6,.5,.55),.7);S.page('events_home','Events','events',{f'ev_go_{k+1}':g for k,g in enumerate(('warp boss','warp treasure','warp build','warp race'))},'#2a0c14');S.I('Palace',c,0,0);S.T('PIXEL PALACE',60,15,360,16,'#a01820',2.2,'center',True,shadow=False);K.close(452,8)
def poster(k,hv=0):
    c=Cv(108,150);c.at(0,0);c.part([rr(0,0,108,150,3)],K.R['s'],k=.1,bias=.12 if hv else 0);v=solid(96,138)
    if k==0:vgrad(v,ramp('1c0c0c 4a1410 9a2c14 e86a24'),0,138,1.2);golem(v.at(48,118,1.25))
    if k==1:
        vgrad(v,ramp('0c2a3a 14566a 2a90a0 7cd0c4'),0,138,1.2);v.at(48,60);[v.flat([Pg((12*math.cos(a-.09),12*math.sin(a-.09)),(90*math.cos(a-.09),90*math.sin(a-.09)),(90*math.cos(a+.09),90*math.sin(a+.09)),(12*math.cos(a+.09),12*math.sin(a+.09)))],'#9ae4d0') for a in np.arange(0,6.2,.524)];chest(v,48,104,3.6);v.at(48,60);v.part([Pg((-30,2),(-12,-14),(12,-14),(30,2))],'gold') if 0 else None;[star(v,a,b,q,'gold') for a,b,q in((22,38,6),(74,32,7),(50,22,5),(82,62,4),(14,68,4))]
    if k==2:vgrad(v,ramp('5a9ce0 8cc4f0 c8e8f8 f8f4d8'),0,138,1.2);v.at(0,0);v.part([Pg((-4,104),(100,104),(100,142),(-4,142))],ramp('2a6a34 46a03e 78c84a'),k=.3);house(v,48,108,2.4);v.at(76,64);v.part([Ln(4,(-10,26),(4,-4))],'wood');v.part([Pg((-6,-12),(12,-3),(8,6),(-10,-3))],'steel')
    if k==3:
        vgrad(v,ramp('3a1c5a 8a3470 e8606c ffb45c'),0,138,1.2);v.at(30,42);v.flat([E_(0,0,18)],'#ffe08a');cloud(v,72,92,1.1,ramp('c46a80 f09a8c ffc8a4 ffe8c8'));cloud(v,20,112,1.2,ramp('c46a80 f09a8c ffc8a4 ffe8c8'));v.at(52,70);v.part([Sm((-2,0),(-30,-22),(-40,2),(-22,10)),Sm((4,0),(24,-28),(38,-10),(22,8))],'steel',k=.5);v.part([Ln(9,(-14,12),(12,-6))],K.R['p']);v.part([E_(16,-9,6)],ramp('a05c3c d08c60 f4bc90'))
    put(c,v,6,6);c.at(0,0);z=c.mask([Pg((6,6),(102,6),(102,26),(6,26))]);c.rgb[z]=c.rgb[z]*.3;return c
for k,(d,_,n,s,w_,go) in enumerate(EV):
    x=8+k*117;S.I(n.title(),poster(k),x,50);S.T(n,x+6,61,96,10,GO,1.1,'center',True);S.I('Label',K.f(108,34,'s'),x,186);S.T(d+' '+w_[-5:],x+2,191,104,9,K.ink,1,'center',True,shadow=False);S.T('in {countdown:%s}'%w_,x+2,204,104,9,K.ink,.88,'center',shadow=False);K.B('Go to '+n.title(),x,224,108,32,['sound:minecraft:block.note_block.chime;0.8;1.2','close','player:{%s}'%go],'TAKE A SEAT',1.05,'p',tip='&f'+s,grow=True)
S.save('kaizer_events')
