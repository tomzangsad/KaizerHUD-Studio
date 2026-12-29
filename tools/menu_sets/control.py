"""Control Room: /control, tools of the staff (EssentialsX). A Real mouse set: an old machine with a green screen"""
from lib import *
S=Set('controlroom','ctrl',2)
GRN_,DIM_,AMB_,RED_,CREAM,INK='#7dff9a','#3f9a5c','#ffc04a','#ff6a5a','#f0e8d4','#14120e'
CASE=ramp('5a5444 8a8068 b8ac8c d8ceac f0e8cc');MET=ramp('1a1c20 2c3036 444a54 666e7a 949caa');SC=ramp('04140a 082012 0c2e1a')
def crt(c,x,y,w,h):
    c.at(x,y);c.part([rr(0,0,w,h,7)],MET,k=.1,bias=-.06);c.flat([rr(4,4,w-8,h-8,5)],'#020804');z=c.flat([rr(6,6,w-12,h-12,4)],SC[1]);yy,xx=np.mgrid[:c.h,:c.w];d=np.hypot((xx-x-w/2)/(w/2),(yy-y-h/2)/(h/2));m=z&(d+dither(c.h,c.w)*.3<.75);c.rgb[m]=SC[2];c.rgb[z&(yy%2==0)]*=.82;c.flat([Sm((12,9),(w*.3,8),(w*.24,12),(13,18))],'#1a4a2c',clip=z)
def cap(w,h,rm,m=0):
    """a thick keyboard key"""
    c=Cv(w,h);c.at(0,0);c.flat([rr(0,0,w,h,3)],INK);c.flat([rr(1,1,w-2,h-2,2)],rm[0]);q=c.flat([rr(2,1,w-4,h-6,2)],rm[2] if not m else rm[3]);t=q&~np.roll(q,1,0);c.rgb[t]=rm[4] if len(rm)>4 else rm[3];c.flat([Pg((1,h-6),(3,h-6),(3,3),(1,3)),Pg((w-3,3),(w-1,3),(w-1,h-6),(w-3,h-6))],rm[1]);return c
BEI=lambda w,h,m=0:cap(w,h,CASE,m);GRY=lambda w,h,m=0:cap(w,h,MET,m);GN=lambda w,h,m=0:cap(w,h,ramp('0e3a1c 1c6a34 30a050 5cd47c b0ffc4'),m);RD=lambda w,h,m=0:cap(w,h,ramp('4a0e12 861c20 c8343a f06a60 ffb8a8'),m);AM=lambda w,h,m=0:cap(w,h,ramp('5a340a a0640f e09c24 ffc858 fff0b0'),m)
def BT(n,x,y,w,h,acts,t,sc=.9,f=GRY,vis=(),tip=''):d=f in(BEI,AM,GN);return S.B(n,f(w,h),f(w,h,1),x,y,acts,t,'#241c10' if d else CREAM,sc,vis,tip,shadow=not d)
NAV=[('control_home','SERVER'),('control_player','PLAYER'),('control_me','MYSELF')]
def lamp(c,x,y,col):c.at(x,y);c.part([E_(0,0,4)],MET);c.flat([E_(0,0,2.6)],col,1);c.flat([E_(-.8,-.8,.9)],'#ffffff',1)
def frame(cur,extra):
    c=Cv(388,216);c.at(0,0);c.part([rr(0,0,388,216,8)],CASE,k=.05,bias=-.06);
    for x,y in((8,8),(380,8),(8,208),(380,208)):c.at(x,y);c.part([E_(0,0,2.6)],MET);c.flat([Ln(1,(-1.6,-1.6),(1.6,1.6))],INK)
    extra(c)
    for q in range(3):lamp(c,300+q*12,17,(GRN_,AMB_,RED_)[q])
    S.I('Machine',c,0,0)
    for k,(p,n) in enumerate(NAV):
        x=16+k*78
        if k==cur:S.I(n.title()+' key',cap(75,27,ramp('0e3a1c 1c6a34 30a050 5cd47c b0ffc4'),1),x,9);S.T(n,x,17,75,9,'#0a2010',1.05,'center',True,shadow=False)
        else:BT(n.title(),x,9,75,27,[CK,'open:'+p],n,1.05,BEI)
    BT('Close',338,9,42,27,['close'],'OFF',1,RD)
V={'ct_who':'','ct_why':'','ct_time':'10m','ct_say':'','ct_sure':'0'}
# 1 server
S.page('control_home','Control Room','control',V,mouse=True)
def ex(c):crt(c,12,38,364,74)
frame(0,ex)
ST=[('ONLINE','%server_online%/%server_max_players%'),('TPS','%server_tps_1%'),('MEMORY','%server_ram_used% MB'),('UPTIME','%server_uptime%')]
for k,(a,b) in enumerate(ST):x=22+k*87;S.T('> '+a,x,51,84,9,DIM_,.95,shadow=False);S.T(b,x,64,84,14,GRN_,1.35 if k<2 else 1.05,big=True,shadow=False)
S.T('{bar:%server_ram_used%/%server_ram_max%:44:&a■:&2■}',22,86,340,9,GRN_,1.05,shadow=False);S.T('MEMORY OF THE SERVER',22,97,200,9,DIM_,.8,shadow=False)
S.T('TIME',18,115,40,9,'#5a4a2c',.95,big=True,shadow=False);S.T('WEATHER',206,115,80,9,'#5a4a2c',.95,big=True,shadow=False)
for k,(n,t) in enumerate((('DAY','day'),('NOON','noon'),('NIGHT','night'))):BT('Time '+t,16+k*60,126,57,27,[OK,'player:time '+({'day':'day','noon':'14:00','night':'night'}[t])],n,.95)
for k,(n,t) in enumerate((('SUN','sun'),('RAIN','storm'))):BT('Weather '+t,204+k*60,126,57,27,[OK,'player:weather '+t],n,.95)
BT('Who is on',324,126,54,27,[CK,'close','player:list'],'LIST',.95,BEI)
S.T('TELL EVERYBODY',18,157,200,9,'#5a4a2c',.95,big=True,shadow=False);S.IN('Message','ct_say',16,171,268,27,'Write to the whole server',GRN_,'#04140a','#2c3036',mx=140)
BT('Send to all',290,171,88,27,['require:{ct_say}x != x|&eWrite something first.',OK,'player:broadcast {ct_say}','set:ct_say='],'SEND',1.1,GN)
# 2 player
S.page('control_player','Player','',{},mouse=True)
def ex(c):crt(c,12,38,364,48)
frame(1,ex)
S.T('> PLAYER',22,48,60,9,DIM_,.9,shadow=False);S.IN('Player name','ct_who',22,63,130,18,'name',GRN_,'#04140a','#1c6a34');S.T('> REASON',166,48,60,9,DIM_,.9,shadow=False);S.IN('Reason','ct_why',166,63,200,18,'reason for kick, mute and ban',GRN_,'#04140a','#1c6a34',mx=80)
nm='require:{ct_who}x != x|&eWrite a player name first.';wy='require:{ct_why}x != x|&eWrite a reason first.'
S.T('LOOK AND HELP',18,88,200,9,'#5a4a2c',.95,big=True,shadow=False)
for k,(n,cmd,cl) in enumerate((('GO TO','tp {ct_who}',1),('BRING','tphere {ct_who}',0),('BAG','invsee {ct_who}',1),('INFO','whois {ct_who}',1),('HEAL','heal {ct_who}',0),('BACK TO SPAWN','spawn {ct_who}',0))):
    x=[16,72,128,184,240,296][k];w=54 if k<5 else 82;BT(n.title(),x,99,w,27,[nm,OK]+(['close'] if cl else [])+['player:'+cmd],n,.88 if k<5 else .72,BEI)
S.T('HOW LONG',18,131,80,9,'#5a4a2c',.95,big=True,shadow=False)
for k,(n,t) in enumerate((('10 MIN','10m'),('1 HOUR','1h'),('1 DAY','1d'),('1 WEEK','7d'))):
    x=16+k*56;on=[('{ct_time}','==',t)];BT(n.title(),x,144,54,18,[CK,'set:ct_time='+t],n,.75,GRY,[('{ct_time}','!=',t)]);S.I(n.title()+' chosen',cap(54,18,ramp('5a340a a0640f e09c24 ffc858 fff0b0')),x,144,on);S.T(n,x,148,54,9,'#241c10',.75,'center',True,on,shadow=False)
S.T('STOP THEM',246,131,120,9,'#5a4a2c',.95,big=True,shadow=False);BT('Unmute',242,144,66,18,[nm,OK,'player:unmute {ct_who}'],'UNMUTE',.75,GN);BT('Unban',312,144,66,18,[nm,OK,'player:unban {ct_who}'],'UNBAN',.75,GN)
n0=[('{ct_sure}','==',0)];y1=[('{ct_sure}','==',1)]
BT('Mute',16,171,100,36,[nm,wy,OK,'player:mute {ct_who} {ct_time} {ct_why}'],'MUTE {ct_time}',1.1,AM,n0);BT('Kick',122,171,100,36,[nm,wy,OK,'player:kick {ct_who} {ct_why}'],'KICK',1.2,AM,n0);BT('Ban',228,171,150,36,[nm,wy,'sound:minecraft:block.note_block.bass;1;0.7','set:ct_sure=1'],'BAN FOR {ct_time}',1.15,RD,n0)
BT('Ban no',16,171,150,36,[CK,'set:ct_sure=0'],'NO, GO BACK',1.1,BEI,y1);BT('Ban yes',172,171,206,36,[nm,wy,'set:ct_sure=0',OK,'player:tempban {ct_who} {ct_time} {ct_why}'],'BAN {ct_who}',1.25,RD,y1)
# 3 myself
S.page('control_me','Myself','',{},mouse=True)
def ex(c):crt(c,12,38,364,64)
frame(2,ex)
S.HEAD(24,52,40);S.T('> %player_name%',76,53,150,11,GRN_,1.3,big=True,shadow=False);S.T('X %player_x%  Z %player_z%',76,70,180,9,GRN_,1,shadow=False);S.T('WORLD %player_world%   PING %player_ping%',76,83,220,9,DIM_,.95,shadow=False)
S.T('SWITCHES (press again to turn off)',18,105,260,9,'#5a4a2c',.95,big=True,shadow=False)
for k,(n,cmd,it) in enumerate((('VANISH','vanish','ender_eye'),('FLY','fly','feather'),('GOD','god','golden_apple'),('SPY','socialspy','spyglass'))):x=16+k*91;BT(n.title(),x,117,88,36,[OK,'player:'+cmd],'',1,BEI);S.IT(it,x+8,122,22);S.T(n,x+34,130,50,9,'#241c10',1,big=True,shadow=False)
S.T('GAME MODE',18,158,120,9,'#5a4a2c',.95,big=True,shadow=False)
for k,(n,m_) in enumerate((('SURVIVAL','survival'),('CREATIVE','creative'),('ADVENTURE','adventure'),('SPECTATOR','spectator'))):BT(n.title(),16+k*66,171,64,27,[OK,'player:gamemode '+m_],n,.75)
BT('Back',284,171,94,27,[OK,'close','player:back'],'LAST PLACE',.95,GN)
S.save('kaizer_control')
