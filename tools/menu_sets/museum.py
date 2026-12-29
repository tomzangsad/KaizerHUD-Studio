"""Grand Museum: /museum, give one of a thing and see it stand behind glass"""
from lib import *
S=Set('grandmuseum','muse',10);K=Kit(S,'4a3410 7a5a1c b8902c ecc85c fff0b0','2c1c30 4a3450 705478 9c80a4 d4c0d8',ink='#1c1410',dark='p',shape='c',r=3)
CR,SO,GO='#fff8e8','#c8b4a0','#f4d070';MA=ramp('6a5c50 9c8c7c c8baa8 ece2d0 fffaf0')
EX=[('nautilus_shell','Sea shell',300),('heart_of_the_sea','Heart',2500),('echo_shard','Echo',800),('totem_of_undying','Totem',1500),('dragon_breath','Breath',900),('trident','Trident',2500),('music_disc_pigstep','Pigstep',2000),('skeleton_skull','Skull',400),('wither_skeleton_skull','Dark skull',2000),('elytra','Elytra',8000),('nether_star','Star',6000),('dragon_egg','Dragon egg',50000)]
S.page('museum_home','Grand Museum','museum',{'mus':'0'},'#3a2028');c=solid(W,H);c.at(0,0);c.part([Pg((-5,-5),(W+5,-5),(W+5,212),(-5,212))],ramp('3a1c24 5a2c36 7c404a 9c5a62'),k=.05,bias=-.05)
for x in range(0,W,20):
    for y in range(40,210,20):c.at(x+(y//20%2)*10,y);c.flat([Pg((0,-4),(3,0),(0,4),(-3,0))],'#6a343e')
c.at(0,0);c.part([Pg((-5,206),(W+5,206),(W+5,216),(-5,216))],MA,k=.5);yy,xx=np.mgrid[:H,:W];z=yy>=216;d=yy-206;q=(((xx-240)/(d+16)*5+100).astype(int)+(np.log(d.clip(1)+6)*6).astype(int))%2==0;c.rgb[z]=MA[3];c.rgb[z&q]=hx('8a6a70')
for x in(12,468):c.at(x,212);c.part([Pg((-13,0),(-13,-184),(13,-184),(13,0))],MA,k=.5);[c.flat([Ln(1.4,(a,-6),(a,-178))],MA[1]) for a in(-6,0,6)];c.part([rr(-18,-196,36,14,3)],MA,k=.5,bias=.05);c.part([rr(-18,-6,36,12,2)],MA,k=.5)
c.at(0,0);c.part([Pg((-5,-5),(W+5,-5),(W+5,16),(-5,16))],MA,k=.5);S.I('Hall',c,0,0);c=K.f(200,30,'p');S.I('Name plate',c,140,4);S.T('GRAND MUSEUM',140,12,200,14,K.ink,1.8,'center',True,shadow=False);K.close(452,4)
def case(st):
    c=Cv(66,78);c.at(0,0);c.part([Pg((6,50),(60,50),(64,77),(2,77))],K.R['s'] if st!='on' else K.R['p'],k=.2);c.flat([rr(8,4,50,47,3)],'#1c1410');z=c.flat([rr(10,6,46,44,2)],'#5a4a58' if st=='no' else '#c8e8f0');yy=np.mgrid[:78,:66][0];l=z&(yy+dither(78,66)*8>32);c.rgb[l]=hx('4a3c4a') if st=='no' else hx('98c4d4')
    if st=='on':c.at(33,46);c.flat([Sm((-20,4),(0,-2),(20,4))],'#7a2834')
    c.at(0,0);c.flat([Ln(1.6,(15,22),(25,10)),Ln(1.2,(15,30),(20,24))],'#ffffff' if st!='no' else '#7c6c7c')
    if st=='sel':e=nd.binary_dilation(c.a)&~c.a;c.rgb[e]=hx(GO);c.a|=e
    return c
T='{calc:'+'+'.join('{saved:mus_%d|0}'%(k+1) for k in range(12))+'}'
for k,(it,n,p) in enumerate(EX):
    x=36+k%6*69;y=40+k//6*82;q='{saved:mus_%d|0}'%(k+1);on=[(q,'==',1)];no=[(q,'!=',1)];S.I(n,case('on'),x,y,on);S.IT(it,x+17,y+13,32,on,tip='&6'+n+'\n&7Given by &f%player_name%');S.B('Empty case '+n,case('no'),case('sel'),x,y,['sound:minecraft:block.glass.hit;0.7;1.4',f'set:mus={k+1}'],vis=no,tip='&7Wanted: &f'+n);S.T('?',x+8,y+15,50,24,'#8c7a8c',2.8,'center',True,no);S.T(n,x+3,y+60,60,9,CR,.72,'center',vis=no);S.T(n,x+3,y+60,60,9,K.ink,.72,'center',vis=on,shadow=False)
c=K.f(448,48,'s');S.I('Desk',c,16,214);S.T(T+' of 12',26,223,96,14,GO,1.6,big=True);S.T('things on show',26,241,100,9,SO,.9);S.T('Press an empty case.',150,234,300,9,CR,1.05,'center',vis=[('{mus}','==',0)])
for k,(it,n,p) in enumerate(EX):
    v=[('{mus}','==',k+1)];q='{saved:mus_%d|0}'%(k+1);w=v+[(q,'!=',1)];S.IT(it,134,223,26,v);S.T(n.upper(),168,224,130,10,CR,1.15,big=True,vis=v);S.T(f'We pay ${p:,} for one',168,239,150,9,SO,.9,vis=w);S.T('Thank you! It stands well there.',168,239,190,9,GO,.9,vis=v+[(q,'==',1)])
    K.B('Give '+n,328,221,128,32,[f'require:{q} != 1|&eWe have one already.',f'sell:minecraft:{it}:1:{p}',f'save:mus_{k+1}=1','sound:minecraft:block.amethyst_block.chime;1;0.9'],'GIVE ONE',1.4,'p',w,grow=True)
S.save('kaizer_museum')
