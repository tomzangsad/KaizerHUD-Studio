"""Blueprint: /plots, a drawing board for PlotSquared. A Real mouse set"""
from lib import *
S=Set('blueprintplots','plot',8);K=Kit(S,'8a6408 c89a14 ffd83c ffec88 fffcd4','0c2c60 164488 2464b4 5c98dc b0d4f8',d='7a1c14 b43420 e85c3c ff9474 ffd0bc',ink='#0c2040',dark='p',r=2)
BP,LI,WH,SO='#1a4c94','#3c74bc','#f0f8ff','#a8ccf0'
c=solid(388,216,BP)
for q in range(0,388,9):c.rgb[:,q]=hx('2458a4')
for q in range(0,216,9):c.rgb[q]=hx('2458a4')
for q in range(0,388,45):c.rgb[:,q]=hx(LI)
for q in range(0,216,45):c.rgb[q]=hx(LI)
c.at(0,0);c.flat([Ln(1.4,(5,5),(383,5),(383,211),(5,211),(5,5))],WH)
P=lambda x,y,z=0:(112+(x-y)*11.5,78+(x+y)*5.6-z*11.5);LN=lambda *p,w=1:c.flat([Ln(w,*[P(*q) for q in p])],WH);DL=lambda *p:c.flat([Ln(1,*[P(*q) for q in p])],'#7cb0ec')
for k in range(9):DL((k-1,-1),(k-1,7));DL((-1,k-1),(7,k-1))
LN((-1,-1),(7,-1),(7,7),(-1,7),(-1,-1),w=1.8);w_,d_,h_=5,4,2.6;a,b=1,1.4
c.flat([Pg(P(a,b+d_),P(a+w_,b+d_),P(a+w_,b+d_,h_),P(a,b+d_,h_))],'#2464b4');c.flat([Pg(P(a+w_,b),P(a+w_,b+d_),P(a+w_,b+d_,h_),P(a+w_,b+d_/2,h_+2),P(a+w_,b,h_))],'#1e58a4');c.flat([Pg(P(a,b+d_,h_),P(a+w_,b+d_,h_),P(a+w_,b+d_/2,h_+2),P(a,b+d_/2,h_+2))],'#3c7ccc')
for p in(((a,b+d_),(a+w_,b+d_),(a+w_,b+d_,h_),(a,b+d_,h_),(a,b+d_)),((a+w_,b+d_),(a+w_,b),(a+w_,b,h_),(a+w_,b+d_/2,h_+2),(a+w_,b+d_,h_)),((a,b+d_,h_),(a,b+d_/2,h_+2),(a+w_,b+d_/2,h_+2)),((a+2,b+d_),(a+2,b+d_,1.7),(a+3,b+d_,1.7),(a+3,b+d_)),((a+.5,b+d_,.9),(a+1.4,b+d_,.9),(a+1.4,b+d_,1.8),(a+.5,b+d_,1.8),(a+.5,b+d_,.9)),((a+3.6,b+d_,.9),(a+4.5,b+d_,.9),(a+4.5,b+d_,1.8),(a+3.6,b+d_,1.8),(a+3.6,b+d_,.9))):LN(*p,w=1.4)
for p,q in((P(-1,8.2),P(7,8.2)),(P(8.2,-1),P(8.2,7))):c.at(0,0);c.flat([Ln(1,p,q)],'#ffd83c');[c.flat([E_(*z,1.8)],'#ffd83c') for z in(p,q)]
c.flat([Pg((218,14),(376,14),(376,202),(218,202))],'#143c78');c.flat([Ln(1.2,(218,14),(376,14),(376,202),(218,202),(218,14))],WH)
S.page('plots_home','Blueprint','plots',{'plo':'','pl_auto':'plot auto','pl_home':'plot home','pl_visit':'plot visit','pl_trust':'plot trust','pl_remove':'plot remove','pl_info':'plot info','pl_claim':'plot claim','pl_clear':'plot clear','pl_sure':'0'},mouse=True);S.I('Drawing',c,0,0);S.T('BLUEPRINT',14,13,150,16,WH,2,big=True,shadow=False);S.T('32',44,143,30,9,'#ffd83c',.9,'center',shadow=False);S.T('32',150,143,30,9,'#ffd83c',.9,'center',shadow=False)
K.B('New plot',14,162,96,36,[OK,'close','player:{pl_auto}'],'NEW PLOT',1.35,'p');K.B('My plot',114,162,96,36,[OK,'close','player:{pl_home}'],'MY PLOT',1.35,'s')
S.T('SOMEBODY ELSE',226,21,144,9,'#ffd83c',1,big=True,shadow=False);S.IN('Player name','plo',226,36,142,18,'Player name',WH,'#0c2c60','#5c98dc');nm='require:{plo}x != x|&eWrite a player name first.'
K.B('Visit',226,63,142,18,[nm,OK,'close','player:{pl_visit} {plo}'],'VISIT THEIR PLOT',.95,'p');K.B('Trust',226,90,69,18,[nm,OK,'player:{pl_trust} {plo}'],'LET BUILD',.85,'g');K.B('Remove',299,90,69,18,[nm,CK,'player:{pl_remove} {plo}'],'TAKE BACK',.85,'d')
S.T('THE PLOT YOU STAND ON',226,118,146,9,'#ffd83c',.9,big=True,shadow=False);K.B('Info',226,135,69,18,[CK,'close','player:{pl_info}'],'INFO',.9,'s');K.B('Claim',299,135,69,18,[OK,'close','player:{pl_claim}'],'CLAIM',.9,'s');n=[('{pl_sure}','==',0)];y=[('{pl_sure}','==',1)]
K.B('Clear',226,162,142,18,[CK,'set:pl_sure=1'],'CLEAR EVERYTHING',.85,'d',n);K.B('No',226,162,69,18,[CK,'set:pl_sure=0'],'NO',.9,'s',y);K.B('Yes',299,162,69,18,[CK,'set:pl_sure=0','close','player:{pl_clear}'],'YES, CLEAR',.8,'d',y);K.B('Close',262,184+5,70,9,['close'],'CLOSE',.6,'s');S.m['elements'].pop();K.B('Close',165,9,46,18,['close'],'CLOSE',.75,'d');S.save('kaizer_plots')
