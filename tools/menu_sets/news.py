"""Daily Block: /news, the paper of your server. A Real mouse set"""
from lib import *
S=Set('dailyblock','news',5);INK,GR_,PA='#1c1a18','#6a6660','#ece6d8';K=Kit(S,'2a2622 1c1a18 3a3630 5a564e a09a8c','8a8478 a8a294 d8d2c4 ece6d8 ffffff',d='4a0c10 7a141a a8202a d04a4a f0a0a0',ink=INK,light='#f4efe4',dark='s',r=1)
def halftone(im,w,h):
    """a picture as a printed one: dots of one ink"""
    l=im.rgb.mean(2)/255;o=solid(w,h,PA);yy,xx=np.mgrid[:h,:w];b=(np.sin(xx*1.57+yy*1.57)+np.sin(xx*1.57-yy*1.57))*.22;z=l[:h,:w]+b<.52;o.rgb[z]=hx(INK);return o
def paper_():
    c=solid(388,216,PA);n=noise(216,388,4,2,3);c.rgb[n>1.5]=hx('e2dbca');c.rgb[:, :2]=hx('c8c0ae');c.rgb[:,-2:]=hx('c8c0ae');c.rgb[-2:]=hx('c8c0ae');return c
S.page('news_home','Daily Block','news',{'nw_name':'THE DAILY BLOCK','nw_day':'No. 1','nw_head':'BOSS SEEN NEAR SPAWN','nw_l1':'Three miners swear it was as big as a','nw_l2':'house and twice as angry. The guard asks','nw_l3':'everybody to come on Saturday at eight.','nw_go':'warp event','nw_a1':'NEW: WORLD MAP','nw_a2':'Type /worldmap and','nw_a3':'pull it around.','nw_b1':'MARKET DAY','nw_b2':'Sell your harvest at','nw_b3':'/harvest today.'},mouse=True)
c=paper_();v=solid(168,92,'#d8d8d8');vgrad(v,ramp('707070 909090 b8b8b8 e0e0e0'),0,92,1);v.at(118,24);v.flat([E_(0,0,13)],'#ffffff');v.at(0,0);v.part([Pg((-5,60),(40,30),(80,56),(120,34),(180,64),(180,100),(-5,100))],ramp('3a3a3a 5a5a5a 7a7a7a'),k=.4)
golem(v.at(84,88,1.35));h_=halftone(v,168,92);c.at(0,0);c.flat([Pg((10,68),(180,68),(180,162),(10,162))],INK);put(c,h_,11,69)
for y,t in((41,2),(45,1),(168,1),(208,1)):c.rgb[y:y+t,8:380]=hx(INK)
c.rgb[172:205,196]=hx(GR_);c.rgb[52:165,188]=hx(GR_)
S.I('Paper',c,0,0);S.T('{nw_name}',60,9,268,22,INK,2.7,'center',True,shadow=False);S.T('{nw_day}',12,32,80,9,GR_,.85,shadow=False);S.T('One block a copy',290,32,86,9,GR_,.85,'right',shadow=False);S.T('{nw_head}',10,51,176,12,INK,1.1,'left',True,shadow=False)
for k in range(3):S.T('{nw_l%d}'%(k+1),196,53+k*12,184,9,INK,.8,shadow=False)
K.B('Go and look',196,90,88,27,['sound:minecraft:item.book.page_turn;1;1','close','player:{nw_go}'],'GO AND LOOK',.95,'p');S.T('SERVER WEATHER',196,125,120,9,INK,1,big=True,shadow=False);S.T('Online: %server_online% of %server_max_players%',196,138,184,9,INK,.95,shadow=False);S.T('Next market in {countdown:weekly sat 20:00}',196,150,184,9,INK,.95,shadow=False)
for x,q in((12,'a'),(204,'b')):S.T('{nw_%s1}'%q,x,173,170,9,INK,1.1,big=True,shadow=False);S.T('{nw_%s2}'%q,x,185,170,9,INK,.85,shadow=False);S.T('{nw_%s3}'%q,x,195,170,9,INK,.85,shadow=False)
K.B('Close',318,90,60,27,['close'],'CLOSE',.95,'d');S.save('kaizer_news')
