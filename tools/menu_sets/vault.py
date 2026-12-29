"""Iron Bank: /bank, savings behind a round door"""
from lib import *
S=Set('ironbank','vaul',9);K=Kit(S,'5a3a08 9a6a14 dca42c ffd868 fff6c4','1c2830 30444e 4e6a78 7c9cac bcd8e4',ink='#0c1216',dark='p',shape='c',r=4)
CR,SO,GO='#f0f8ff','#90a8b8','#ffd868';ST=ramp('141c22 26343c 40545e 647e8a 94b0bc d0e8f0');G5=K.R['p']
B_='{saved:bank_s|0}'
def door(c,x,y,r):
    c.at(x,y);c.part([E_(0,0,r+12)],ST,k=.1,bias=-.12);c.part([E_(0,0,r)],ST,k=.09);z=c.mask([E_(0,0,r*.82)])&~c.mask([E_(0,0,r*.78)]);c.rgb[z]=ST[0]
    for q in range(16):a=q*math.pi/8;c.at(x+(r+6)*math.cos(a),y+(r+6)*math.sin(a));c.part([E_(0,0,3.4)],G5,k=.6)
    for q in range(8):
        a=q*math.pi/4+.39;u,v=math.cos(a),math.sin(a);c.at(x,y);c.part([Ln(6,(u*r*.5,v*r*.5),(u*r*.72,v*r*.72))],ST,bias=.05)
    c.at(x,y);c.part([E_(0,0,r*.42)],ST,k=.3,bias=.05)
def wheel(r):
    c=Cv(2*r+8,2*r+8);m=r+4;c.at(m,m);[c.part([Ln(5,(0,0),((r-3)*math.cos(q*math.pi/3),(r-3)*math.sin(q*math.pi/3)))],G5) for q in range(6)];z=c.mask([E_(0,0,r)])&~c.mask([E_(0,0,r-6)]);t=Cv(2*r+8,2*r+8);t.at(m,m);t.part([E_(0,0,r)],G5,k=.3);c.rgb[z]=t.rgb[z];c.a|=z;[(c.at(m+(r-3)*math.cos(q*math.pi/3),m+(r-3)*math.sin(q*math.pi/3)),c.part([E_(0,0,4)],G5)) for q in range(6)];c.at(m,m);c.part([E_(0,0,8)],G5,bias=.1);return c
S.page('bank_home','Iron Bank','bank',{'bank_n':'100'},'#141c22');c=solid(W,H,'#1a242a')
for y in range(0,H,27):
    for x in range(-27,W,54):c.at(x+(y//27%2)*27,y);c.part([rr(0,0,53,26,2)],ramp('141c22 202c34 2e3e48 42565f'),k=.12,bias=-.1)
door(c,122,142,92);light(c,[(122,120,210,(1.05,1.1,1.15),1),(370,130,200,(1,1.05,1.15),.9)],(.55,.57,.62),.55);S.I('Vault',c,0,0);S.I('Wheel',wheel(33),85,105,loop='spin',ms=24000)
S.T('IRON BANK',14,10,200,16,CR,2.1,big=True);K.close()
c=Cv(220,64);c.at(0,0);c.part([rr(0,0,220,64,5)],ST,k=.1);c.flat([rr(5,5,210,54,3)],'#0a1418');S.I('Counter',c,246,38);S.T('IN YOUR SAFE',256,48,120,9,SO,1,big=True);S.T('$'+B_,256,62,200,22,GO,3,big=True);S.T('In your bag: $%vault_eco_balance_formatted%',256,88,200,9,SO,.95)
S.T('HOW MUCH?',250,110,120,9,CR,1.05,big=True)
for k,v in enumerate((100,1000,10000,50000)):
    x=248+k*55;on=[('{bank_n}','==',v)];t=f'{v:,}';K.B(t,x,122,52,24,[CK,f'set:bank_n={v}'],t,.95,'s',[('{bank_n}','!=',v)]);S.I(t+' chosen',K.f(52,24,'p'),x,122,on);S.T(t,x,129,52,10,K.ink,.95,'center',True,on,shadow=False)
e=S.IN('Another sum','bank_n',248,151,217,20,'Another sum',GO,'#0a1418','#4e6a78',mx=10000000);e.update(inputType='number',defaultValue='100',min=1,max=10000000,align='center')
K.B('Put in',248,176,106,36,['require:{bank_n} >= 1|&eChoose a sum.','pay:{bank_n}','save:bank_s+={bank_n}','sound:minecraft:block.chain.place;0.8;1.2'],'PUT IN',1.5,'g');K.B('Take out',359,176,106,36,['require:{bank_n} >= 1|&eChoose a sum.',f'require:{B_} >= {{bank_n}}|&cYou do not have that much in the safe.','save:bank_s-={bank_n}','sound:minecraft:block.chain.break;0.8;1.2','console:eco give %player_name% {bank_n}'],'TAKE OUT',1.35,'s')
I_='{calc:min(floor(%s/100),1000)}'%B_;R1=('{ready:bank_int}','==','true');R0=('{ready:bank_int}','!=','true')
K.B('Interest',248,219,217,36,[f'require:{B_} >= 100|&eThe bank pays from $100 on.','cooldown:20h@bank_int|&eNext interest: {cooldown:bank_int}','sound:minecraft:block.amethyst_block.chime;1;1',f'save:bank_s+={I_}'],f"TODAY'S INTEREST  +${I_}",1.05,'p',[R1],grow=True);K.off('Interest later',248,219,217,36,'NEXT INTEREST IN {cooldown:bank_int}',.95,[R0])
S.save('kaizer_bank')
