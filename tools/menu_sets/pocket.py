"""Pocket Machine: /pocket, small switches on a hand console. A Real mouse set"""
from lib import *
S=Set('pocketmachine','pock',2);G4=['#0f380f','#306230','#8bac0f','#c4d43c'];INK='#0f380f'
BD=ramp('4a4660 6c6888 9894b4 c4c0dc eae8f8');K=Kit(S,'5a0c3c 901c60 c83c8c f07cb4 ffc8e4','2a2838 44425a 646280 8c8aac b8b6d4',ink='#1a1828',dark='')
def lcd(w,h,on=0,hv=0):
    c=solid(w,h,G4[0] if on else G4[2] if not hv else G4[3]);c.rgb[1:-1,1:-1]=hx(G4[1] if on and hv else G4[0] if on else G4[3] if hv else G4[2])
    if not on:c.rgb[0]=c.rgb[-1]=hx(G4[1]);c.rgb[:,0]=c.rgb[:,-1]=hx(G4[1])
    return c
c=Cv(388,216);c.at(0,0);c.part([Sm((14,6),(194,2),(374,6),(386,40),(386,150),(366,206),(300,214),(194,208),(88,214),(22,206),(2,150),(2,40))],BD,k=.16,bias=.02)
c.part([rr(78,18,232,172,8)],ramp('1a1828 2c2a40 42405c 5a587a'),k=.08);c.flat([rr(86,26,216,154,2)],G4[1]);z=c.flat([rr(87,27,214,152,2)],G4[2]);yy,xx=np.mgrid[:216,:388];c.rgb[z&(yy%3==0)]=hx('86a60e');c.rgb[z&(xx%3==0)]*=.985
c.at(39,92);c.part([rr(-10,-28,20,56,3),rr(-28,-10,56,20,3)],ramp('14121e 24222f 383648 52506a'),k=.4);c.flat([E_(0,0,5)],'#24222f');[c.flat([Pg((q*0,-24*1),(3,-19),(-3,-19))],'#52506a') for q in(1,)];c.flat([Pg((0,24),(3,19),(-3,19)),Pg((-24,0),(-19,3),(-19,-3)),Pg((24,0),(19,3),(19,-3))],'#52506a')
for x,y in((362,76),(334,100)):c.at(x,y);c.part([E_(0,0,13)],K.R['p'],k=.6)
for q in range(5):c.at(342+q*7,150+q*0);c.flat([Ln(3,(0,0),(-6,18))],'#6c6888')
c.at(62,24);c.flat([E_(0,0,3)],'#ff4a4a')
S.page('pocket_home','Pocket Machine','pocket',{},mouse=True);S.I('Machine',c,0,0);S.T('POCKET MACHINE',92,33,204,12,INK,1.45,'center',True,shadow=False);S.I('Line',solid(204,1,G4[1]),92,48)
OP=[('NIGHT EYES','See in the dark','pk_eyes',['console:minecraft:effect give %player_name% minecraft:night_vision 86400 0 true'],['console:minecraft:effect clear %player_name% minecraft:night_vision']),('ALWAYS DAY','Only for you','pk_day',['playertime:noon'],['playertime:reset']),('NO RAIN','Only for you','pk_rain',['playerweather:clear'],['playerweather:reset']),('QUIET MUSIC','Stops the music now','pk_music',['console:minecraft:stopsound %player_name% music','console:minecraft:stopsound %player_name% record'],['message:&aMusic plays again by itself.'])]
for k,(n,d,q,on,off) in enumerate(OP):
    y=54+k*27;S.T(n,96,y+4,110,9,INK,1.05,big=True,shadow=False);S.T(d,96,y+15,110,9,G4[1],.8,shadow=False)
    ON=[('{toggle:%s}'%q,'==','true')];OF=[('{toggle:%s}'%q,'!=','true')];bp='sound:minecraft:block.note_block.bit;0.6;%s'
    S.B(n.title()+' is on',lcd(74,18,1),lcd(74,18,1,1),220,y,[bp%'1.0',f'toggle:{q}:off']+off,'> ON <',G4[3],1,ON,shadow=False);S.B(n.title()+' is off',lcd(74,18),lcd(74,18,0,1),220,y,[bp%'1.6',f'toggle:{q}:on']+on,'OFF',INK,1,OF,shadow=False)
S.T('They stay until you turn them off.',92,163,204,9,G4[1],.85,'center',shadow=False);K.B('Close',162,189,64,18,['close'],'POWER OFF',.8,'s');S.save('kaizer_pocket')
