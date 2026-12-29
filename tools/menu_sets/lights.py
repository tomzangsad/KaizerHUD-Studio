"""Light Board: /lights, sixty little lamps to draw with"""
from lib import *
S=Set('lightboard','ligh',5);K=Kit(S,'7a1450 b02478 f04cac ff94d0 ffdcf0','14283c 20405c 345f84 5c90b8 acd4ec',ink='#0c1420',dark='')
CR,SO='#f4f8ff','#88a8c4';CO=[('#ff5a6a','3a1018'),('#ffb43c','3a240c'),('#ffee5a','38340c'),('#6aff7c','0c3014'),('#4ad8ff','0c2838'),('#b07cff','20123c')]
c=solid(W,H,'#0c1420')
for x in range(0,W,16):
    for y in range(0,H,16):c.at(x,y);c.flat([E_(8,8,1)],'#1a2838')
c.at(0,0);c.part([rr(10,38,336,222,8)],ramp('1c2834 30424f 4c6270 748c9a a8bcc8'),k=.05);c.flat([rr(17,45,322,208,4)],'#080c14');[(c.at(x,y),c.part([E_(0,0,2.8)],'steel')) for x in(14,342) for y in(43,255)]
S.page('lights_home','Light Board','lights',{},'#0c1420');S.I('Board',c,0,0);S.T('LIGHT BOARD',14,11,230,18,CR,2.3,big=True);K.close()
def lamp(col,off,on,hv=0):
    c=Cv(31,31);c.at(15.5,15.5)
    if on:
        yy,xx=np.mgrid[:31,:31];g=np.clip(1-np.hypot(xx-15,yy-15)/16,0,1);z=(g+dither(31,31)*.3>.12);c.rgb[z]=hx(col)*.34;c.a[z]=True;c.part([E_(0,0,10.6)],np.array([hx(col)*.7,hx(col),np.minimum(hx(col)*1.15+30,255),np.minimum(hx(col)*1.1+90,255)]),k=.9);c.flat([E_(-3.4,-4,2.4)],'#ffffff')
    else:c.part([E_(0,0,10.6)],np.array([hx(off),hx(off)*1.5+6,hx(off)*2+14,hx(off)*2.6+26]),k=.8,bias=.12 if hv else -.02);c.flat([E_(-3.6,-4.2,1.6)],hx(col)*.5+60)
    return c
for j in range(6):
    col,off=CO[j];a,b,d=lamp(col,off,1),lamp(col,off,0),lamp(col,off,0,1)
    for i in range(10):
        q=f'lb_{j}{i}';x=20+i*32;y=50+j*33;s_='sound:minecraft:block.note_block.chime;0.5;%.2f'%(2**((i*2+(5-j))/24))
        S.B(f'Lamp {j*10+i+1} on',a,None,x,y,[CK,f'toggle:{q}:off'],vis=[('{toggle:%s}'%q,'==','true')]);S.B(f'Lamp {j*10+i+1} off',b,d,x,y,[s_,f'toggle:{q}:on'],vis=[('{toggle:%s}'%q,'!=','true')])
c=K.f(118,222,'s');S.I('Panel',c,354,38);S.T('DRAW!',360,48,106,14,CR,1.8,'center',True);S.T('Your picture stays.',358,68,110,9,SO,.85,'center')
PIC=[('HEART',['0110000110','1111001111','1111111111','0111111110','0011111100','0001111000'],'p'),('SMILE',['0010000100','0010000100','0000000000','1000000001','0110000110','0011111100'],'s'),('SWORD',['0000000011','0000000110','0100001100','0010011000','0001110000','0010010000'],'s'),('CREEPER',['0110000110','0110000110','0000110000','0011111100','0011111100','0010000100'],'g')]
def draw(rows):return ['toggle:lb_%d%d:%s'%(j,i,'on' if rows[j][i]=='1' else 'off') for j in range(6) for i in range(10)]
for k,(n,rows,f) in enumerate(PIC):K.B(n.title(),364,84+k*31,98,27,['sound:minecraft:block.amethyst_block.chime;1;1.2']+draw(rows),n,1.1,f)
K.B('All off',364,214,98,34,['sound:minecraft:block.lever.click;0.8;0.8']+draw(['0'*10]*6),'ALL OFF',1.25,'d');S.save('kaizer_lights')
