"""Companion pixel landscapes. Generate after art.py."""
import art as a
from art import start,save,rect,circ,poly,path,dot,star,mountains,cat,grassy,cloud,music
from PIL import Image
from random import Random
import math

def stars(seed, ymax, moon=True):
 r=Random(seed)
 for k in range(108):
  x,y=r.randrange(208),r.randrange(ymax)
  if k%11:dot(x,y,r.choice(['95c8f8','fff9e1','e5afff']))
  else:star(x,y,'fffbc3',r.choice([2,3]))
 if moon:
  circ(115,43,12,'fffac6')
  circ(110,39,11,'435593')

def blossoms(dark):
 r=Random(10)
 def choose(day,night):return night if dark else day
 start(102,[(0,choose('ffabca','241948')),(56,choose('ffdadd','4c3d86')),(100,choose('fff0cf','e5889f')),(122,choose('fbbbbf','834479')),(208,choose('aa557d','401d50'))])
 if dark:stars(164,75,False)
 circ(134,58,18,choose('ffbcc0','b46a97'))
 circ(134,58,16,'fff8d7')
 for i in range(20):
  rect(r.randint(10,180),r.randint(30,88),r.randrange(5,18),1,choose('ffefd7','ae6799'))
 mountains([(0,74),(63,101),(99,79),(137,97),(175,57),(208,82)],choose('e8a1bd','78548f'),1,119)
 mountains([(0,97),(58,101),(109,109),(184,84),(208,86)],choose('c481a3','4c3b76'),1,120)
 for i in range(135):
  x=r.randrange(208);y=r.randrange(120,152)
  rect(x,y,r.randrange(1,10),1,choose('ffe4c9','b26f96') if abs(x-134)>r.randrange(42) else 'ffdfac')
 # Five-tier lakeside pagoda
 ink=choose('693753','2d2245')
 path((164,55,164,84),ink)
 for i in range(4):
  w=8+i*2;y=74+i*11
  rect(164-w,y,w*2,12,choose('c74855','763054'))
  for j in range(165-w,164+w,5):rect(j,y+3,2,5,'ffe295')
  poly([(164-w-6,y-2),(164-w,y-1),(164,y-8),(164+w,y-1),(164+w+6,y-2),(164+w+2,y+1),(164-w-2,y+1)],ink)
  rect(164-w-2,y+1,w*2+5,1,'ff9478')
 for x in range(126,209,3):
  circ(x,r.randint(112,117),r.randint(3,6),ink)
 # Arching tree
 path([(205,146),(193,122),(189,85),(199,55),(199,0)],ink,11)
 for branch in [[(196,99),(180,53),(135,25),(90,10)],[(194,76),(167,45),(132,47),(109,40)],[(188,90),(209,59)],[(180,50),(157,12)]]:
  path(branch,ink,4)
 for x,y,rx,ry in [(191,23,28,42),(158,18,25,28),(128,19,34,18),(76,6,49,12),(207,74,20,14),(23,1,35,14)]:
  for k in range(155):
   theta=r.random()*6.283;dist=r.random()**.5
   u=round(x+rx*math.cos(theta)*dist);v=round(y+ry*math.sin(theta)*dist)
   c=r.choice(choose(['ef6494','ff87ab','ffb6cb','ffd6df'],['a4347a','bd4f94','f475ae','ffafc3']))
   circ(u,v,r.randint(1,6),c)
 for x in (114,179):
  y=62 if x==114 else 83
  rect(x,34,1,y-34,ink)
  circ(x,y,5,'ef475c',7);rect(x-2,y-5,5,11,'ff9c45')
  rect(x-1,y-4,2,9,'ffe678')
  rect(x-3,y-7,7,2,ink);rect(x-3,y+6,7,2,ink);rect(x,y+8,1,4,'ff697e')
 for x in range(0,209,21):rect(x,129,3,22,ink)
 for y in [129,138]:
  rect(0,y,208,3,ink);rect(0,y,208,1,'fe7e6e')
 rect(0,149,208,60,ink)
 for y in range(151,208,6):rect(0,y,208,4,choose('ac5a7b','593055'))
 for j in range(100):
  x,y=r.randrange(208),r.randrange(168)
  rect(x,y,2,1,r.choice(['fff2dc','ff96b3','ffadc5']))
  if x%3==0:dot(x+2,y-1,'ffe1ee')
 cat(135,134,night=dark);music(126,123,'ffede9' if dark else ink,True)
 save('bloom'+('_dark' if dark else ''))

def pine(x,y,h,c,snow=None):
 rect(x-1,y-h,2,h+1,c)
 for j in range(4):
  w=int((j+3)*h/26)
  t=round(y-h+j*h*.17)
  poly([(x,t-1),(x-w,t+int(.38*h)),(x+w,t+int(.38*h))],c)
  if snow:poly([(x,t-1),(x-w,t+int(.32*h)),(x-1,t+int(.21*h)),(x+w,t+int(.32*h))],snow)

def alpine(ice,dark):
 r=Random(25)
 def pick(f,s,n,b):return [f,s,n,b][int(ice)+int(dark)*2]
 start(211,[(0,pick('4fcfc7','80bbf7','0d2640','121544')),(68,pick('bcf8c5','dffaff','125970','295d9b')),(116,pick('fff898','ffdfc4','37c2a5','b281cd')),(208,pick('1b734c','b0c9e4','1b3552','15214a'))])
 if dark:
  if ice:
   for x in range(208):
    y=43+int(8*math.sin(.061*x)+15*math.cos(.032*x))
    for j in range(38):
     t=math.sin(j*math.pi/38)*(.29+.13*r.random())
     pc=a.im.getpixel((x,y+j))
     a.d.point((x,y+j),tuple(round(k*(1-t)+m*t) for k,m in zip(pc,(60,252,219))))
  stars(336,83,False)
 else:
  for x,y in [(33,25),(14,75),(132,40),(172,59)]:
   cloud(x,y,57,11,['fff2dc','ffffe8','ffffff'])
 circ(130,50,14,'fff4ab' if not ice else 'fff4cc')
 if dark:circ(124,46,13,'2a4b77' if ice else '19536a')
 cols=pick(['7fc3a3','4a9987','206766'],['9cb9ef','6385b7','3b5d91'],['22727a','1b5059','0d3543'],['724d97','383564','242657'])
 mountains([(0,60),(47,92),(62,72),(119,110),(158,45),(183,86),(208,56)],cols[0],1.1,135)
 poly([(139,77),(158,44),(174,71),(157,59),(159,68),(153,61)],'fffde5' if not dark else 'aa95d5')
 mountains([(0,85),(63,105),(116,112),(176,75),(208,82)],cols[1],.8,134)
 snow=('7794d0' if dark else 'edfafd') if ice else None
 for x in range(-1,217,4):
  y=round(129-abs(x-75)*.1)
  pine(x,y,r.randrange(8,25),cols[2],snow)
 for i in range(110):
  x=r.randrange(208);y=r.randrange(134,174)
  rect(x,y,r.randint(2,12),1,r.choice([cols[0],cols[1],'ffdf9b']))
 ink='192b43' if not ice else '262f56'
 for x,y,h in [(207,138,105),(189,145,77),(174,128,42),(2,149,51),(112,132,26)]:
  pine(x,y,h,ink,snow)
 if ice:
  # Snow-covered lighthouse, glazed lantern and two galleries
  if dark:
   for j in range(62):
    x=129-j
    for y in range(76-j//6,78+j//6):
     c=a.im.getpixel((x,y))
     a.d.point((x,y),tuple(int(u+(v-u)*.55*(1-j/63)) for u,v in zip(c,(255,224,145))))
  rect(138,52,1,16,ink)
  rect(139,52,7,4,'fa4b70')
  poly([(120,135),(155,135),(147,83),(129,83)],ink)
  poly([(123,134),(152,134),(145,85),(131,85)],'bdc2ff' if dark else 'f9f7ff')
  for y,w in [(93,9),(117,13)]:
   poly([(138-w+1,y),(138+w-1,y),(138+w,y+10),(138-w-1,y+10)],'e53e64')
  rect(136,105,4,6,ink)
  rect(134,125,7,10,ink)
  rect(127,67,22,20,ink)
  rect(121,84,34,3,ink)
  rect(121,80,34,1,ink)
  for x in range(121,156,4):rect(x,80,1,4,ink)
  poly([(124,68),(138,58),(152,68)],ink)
  poly([(128,67),(138,60),(148,67)],'fe5267')
  for x in [129,136,143]:rect(x,71,5,9,'ffda6a')
  rect(136,71,5,9,'fffce1')
  circ(138,76,3,'fffce1')
 else:
  # Small timber chalet and chimney
  for j in range(6):
   circ(158+round(math.sin(j*.78)*3),75-j*4,j//2+1,'b2b6d6' if dark else 'ffffee')
  rect(154,78,7,20,ink)
  rect(152,77,11,3,'aa5740')
  poly([(111,107),(139,77),(171,105),(171,138),(111,138)],ink)
  for y in range(105,136,4):rect(113,y,56,3,'83484b' if dark else 'bb6544')
  for k in range(3):
   path([(104,108-k*2),(139,76-k*2),(176,108-k*2)],['422539','a64432',snow or 'f59141'][k],4)
  for x in [116,150]:
   rect(x,110,15,17,ink)
   for xi in [x+2,x+8]:
    for yi in [112,119]:rect(xi,yi,5,5,'ffe280' if dark else 'ffdd77')
   rect(x-1,127,17,2,'e39a58')
  rect(134,114,12,22,ink);rect(137,118,6,7,'ffa64c')
  circ(138,95,5,'ffbf5d');path((138,90,138,100),ink);path((133,95,143,95),ink)
 ground=pick('4d9660','c9e8ff','173d3d','343b73')
 poly([(0,144),(55,155),(99,129),(208,133),(208,208),(0,208)],ground)
 if ice:
  for k in range(5):
   circ(41*k,160+r.randint(-12,11),43,'718dcd' if dark else 'f3fdff',17)
  for k in range(147):
   dot(r.randrange(208),r.randrange(172),'ffffff')
  for k in range(16):
   rect(r.randint(90,141),r.randint(138,164),3,1,'a9c8ee')
 else:
  grassy(0,152,208,('174d43','31895b','74cd6a') if dark else ('236348','5db748','b1e853'),['ffbd43','fffbe0','ffd748'])
  for k in range(32):star(r.randint(0,208),r.randrange(116,171),'ffe67b',r.choice([1,2]))
 cat(150,129,night=dark);music(178,110,'ffe874' if dark else 'ffeda5')
 save(('ice' if ice else 'grove')+('_dark' if dark else ''))

def time_shift(name):
 src=Image.open('art/'+name+'.png').convert('RGB')
 a.start(751,[(0,'000000'),(208,'000000')])
 def lerp(c,d,t):return tuple(round(x+(y-x)*t) for x,y in zip(c,d))
 def rgb(c):return tuple(bytes.fromhex(c))
 for y in range(208):
  for x in range(208):
   p=src.getpixel((x,y));v=(p[0]*.24+p[1]*.54+p[2]*.22)/255
   if name=='night':
    c=lerp(p,(201,223,255),.61 if y<125 else .39)
    if y<99 and (math.hypot(x-104,y-64)<31 or p[0]>220):c=lerp(p,(253,205,218),.24)
   else:
    steel=['0e173b','293d81','596aac','8da7ea'] if name=='sky' else ['221834','663469','af5477','ff9758']
    t=min(2.999,v**1.5*3)
    c=lerp(rgb(steel[int(t)]),rgb(steel[int(t)+1]),t%1)
    if name=='rail':
     if y<102:c=lerp(c,(22,17,55),max(0,.96-y/108))
     if p==rgb('fff8b3'):c=(255,223,176)
     if y>114 and p[0]>235:c=p
    else:
     if y<80:c=lerp(c,(8,21,66),max(0,.77-y/99))
     if y>=92 and p[0]>245:c=lerp(p,(143,172,229),.5)
     if 81<x<103 and 136<y<159 and p[0]>200:c=p
   a.im.putpixel((x,y),c)
 if name!='night':stars(88,61,name=='sky')
 save(name+('_light' if name=='night' else '_dark'))

if __name__=='__main__':
 for dark in [False,True]:
  blossoms(dark);alpine(False,dark);alpine(True,dark)
 for n in ['night','rail','sky']:time_shift(n)

