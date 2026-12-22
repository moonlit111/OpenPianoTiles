"""Original 208px scene and sprite sheets. Only Pillow is required."""
from PIL import Image,ImageDraw,ImageChops
import random, math, os
os.chdir(os.path.dirname(os.path.abspath(__file__)))
os.makedirs('art',exist_ok=True)
def color(a):return '#'+a if a[0]!='#' else a
def start(seed,gradient,size=208):
 global im,d,R,N
 R=random.Random(seed);N=size
 im=Image.new('RGB',(N,N))
 d=ImageDraw.Draw(im)
 for (y,c),(y2,c2) in zip(gradient,gradient[1:]):
  for j in range(y,y2):
   a=(j-y)/(y2-y)
   tint=tuple(round(v*(1-a)+k*a) for v,k in zip(bytes.fromhex(c),bytes.fromhex(c2)))
   d.line((0,j,N,j),tint)
def save(name):im.save('art/'+name+'.png')
def rect(x,y,w,h,c):d.rectangle((x,y,x+w-1,y+h-1),color(c))
def dot(x,y,c):d.point((x,y),color(c))
def path(p,c,w=1):d.line(p,color(c),w)
def circ(x,y,r,c,s=None):s=r if s==None else s;d.ellipse((x-r,y-s,x+r,y+s),color(c))
def poly(p,c):d.polygon(p,color(c))
def star(x,y,c,r=2):
 path((x-r+1,y,x+r-1,y),c);path((x,y-r,x,y+r),c)
 if r>=3:rect(x-1,y-1,3,3,c)
def sprite(x,y,rows,palette,s=1):
 for j,row in enumerate(rows.split()):
  for i,k in enumerate(row):
   if k!='.':rect(x+i*s,y+j*s,s,s,palette[k])
def cat(x,y,s=1,night=False):
 p=dict(K='29203e',W='ffffec',S='ffdbc4',P='ff9795',R='f4444c',D='b53a5d',M='e8976c')
 if night:p.update(S='b4b3fc',P='ff8da6',R='3aede7',D='339bbc',M='9585d6')
 sprite(x,y,"""
 ........K.......K.....
 .......KWK.....KWK....
 .......KWWKKKKKWWK....
 .......KWPWWWWWWPK....
 ......KWWWWWWWWWWWK...
 ......KWWWWWWWWWWWK...
 ......KWKKWWWWKKWWK...
 ......KWKKWWWWKKWSK...
 ......KPPWWKWWWPPPK...
 .......KSWWWWWWWSSK...
 .......KKSSSSSSSKK....
 .....KKRRKKKKKKKRDK...
 ....KRRDRRRRRRRRDDK...
 ...KRDKKKWWWWWWWSKK...
 ..KDK..KWWWWWWWWWSK...
 ......KSWWWWWWWWWSK...
 .KKK..KSWWWWWWWWWSK...
 KWWK.KSSWWWWWWWWWSSK..
 KWSK.KSSWWKWWWWKWSKS..
 .KWSKKSSWWKWWWWKWSKK..
 ..KSSSKSWWKWWWWKWSSK..
 ...KKKKKKKKKKKKKKKK...
 """.replace("KWSKS","KWSKK"),p,s)
def mountains(pts,c,jitter=2,stop=208):
 last=0
 for (x0,y0),(x1,y1) in zip(pts,pts[1:]):
  for x in range(x0,x1):
   last=last*.72+R.uniform(-jitter,jitter)
   y=round(y0+(y1-y0)*(x-x0)/(x1-x0)+last)
   if y<stop:rect(x,y,1,stop-y,c)
def cloud(x,y,w,h,colors):
 a,b,c=colors
 tops=[]
 for j in range(w//4+3):
  t=R.random()
  u=math.sin(math.pi*t)
  tops.append((x+int(t*w),y-int(h*u*R.uniform(.06,.45)),max(2,int(h*R.uniform(.12,.65)*u))))
 for xx,yy,r in tops:circ(xx,yy,r,c)
 for xx,yy,r in tops:circ(xx,yy+2,r,b)
 for xx,yy,r in tops:
  if R.random()<.63:circ(xx+1,yy+int(.5*r)+2,r,a)
 for i in range(6):
  xx=x+R.randrange(-5,w);rect(xx,y+R.randrange(-1,4),R.randint(2,18),1,R.choice(colors))
def music(x,y,c='253458',pair=False):
 if pair:sprite(x,y,'...XXXXXX ...XXXXXX ...X....X ...X....X ...X....X ...X..XXX .XXX.XXXX XXXX..XX. .XX......',{'X':c})
 else:sprite(x,y,'...X.. ...XX. ...XXX ...X.X ...X.. ...X.. .XXX.. XXXX.. .XX...',{'X':c})
def grassy(x,y,w,cs,flowers):
 a,b,c=cs
 for i in range(w):
  t=x+i;h=round(y+math.sin(i*.17)*2+math.cos(.09*i)*2+R.random()*1.8)
  rect(t,h,1,220-h,a)
  rect(t,h,1,R.randint(3,11),b)
  rect(t,h-R.randint(0,3),1,R.randint(1,5),c)
  for u in range(2):
   ry=h+R.randint(5,25)
   dot(t,ry,b)
   if R.random()<.33:
    path((t,ry,t+1,ry-3),c);rect(t,ry-4,2,2,R.choice(flowers))
def keyroad():
 def section(t):
  x=146+25*math.sin((t-.17)*math.pi*2.3)*min(1,t*5)
  y=94+143*t*t
  w=3+65*t**3
  return (round(x-w),round(y-w*.20)),(round(x+w),round(y+w*.20))
 for k in range(1,31):
  (x,y),(u,v)=section((k-1)/30);(x2,y2),(u2,v2)=section(k/30)
  poly([(x,y),(x2,y2),(u2,v2),(u,v)],'fcffff')
  path([(x,y),(x2,y2)],'2d569b',2)
  path([(u,v),(u2,v2)],'2d569b',2)
  path([(x,y),(u,v)],'8aafdd')
  if k%7 not in [3,0]:
   path([(x,y),(round(x+(u-x)*.55),round(y+.55*(v-y)))],'23355c',max(1,int(k/6)))
def sky():
 start(43,[(0,'48aafa'),(45,'7edbff'),(100,'efffff'),(128,'82e1ff'),(208,'368ef2')])
 for i in range(44):
  x=R.randrange(208);y=R.randrange(12,102)
  if i%6==0:star(x,y,'ffffff')
  else:dot(x,y,'ffffff')
 for x,y,w,h in [(125,45,61,12),(-10,32,48,6),(-20,84,85,33),(41,95,99,24),(138,71,85,33),(178,46,54,26),(-9,100,92,27)]:
  cloud(x,y,w,h,['c3e9ff','e4f9ff','fffef9'])
 mountains([(0,89),(25,102),(55,97),(85,110),(124,100),(156,108),(208,75)],'91d0fc',1,122)
 mountains([(0,112),(37,103),(62,104),(87,114),(125,106),(144,110),(208,92)],'62bfec',.6,122)
 for y in range(115,208):
  for i in range(6):
   x=R.randrange(208);rect(x,y,R.randrange(2,15),1,R.choice(['93e8fe','57cffa','6adcf9','c5f8ff']))
 mountains([(0,113),(27,121),(52,138),(86,146),(118,130),(152,125),(185,98),(208,92)],'37ac93',.65,134)
 mountains([(0,110),(27,118),(52,135),(86,143),(118,127),(152,122),(185,95),(208,89)],'77d273',.65,125)
 for x,y in [(177,104),(186,100),(196,96),(202,95),(166,109)]:
  rect(x-2,y-5,6,6,'ffefd6');rect(x,y-2,2,3,'965678')
  poly([(x-3,y-5),(x+1,y-9),(x+4,y-5)],'f16751')
 for x,y in [(145,111),(149,110),(154,112),(163,106),(158,110)]:
  circ(x,y,3,'3778a0',5);circ(x-1,y-2,2,'39977e',4);rect(x,y+3,1,4,'284c78')
 # Windmill
 poly([(150,101),(154,76),(162,76),(166,101)],'4262a1')
 poly([(151,100),(155,76),(161,76),(165,100)],'ffdda2')
 rect(155,80,5,21,'fffacf')
 rect(156,95,3,6,'78455c')
 rect(158,86,2,3,'485671')
 poly([(151,77),(158,70),(165,77)],'9e4552')
 poly([(151,76),(158,68),(164,76)],'ff744b')
 for turns in range(4):
  def blade(dx,dy):
   for _ in range(turns):dx,dy=-dy,dx
   return 158+dx,78+dy
  path([blade(0,0),blade(11,-17)],'654964',2)
  poly([blade(5,-8),blade(11,-17),blade(14,-15),blade(8,-6)],'8b5960')
  path([blade(6,-8),blade(12,-16)],'ffefbf',2)
 circ(158,78,2,'664057');dot(158,78,'fef0b0')
 keyroad()
 for x,y in [(120,132),(164,152),(107,90),(192,118),(60,140),(103,158),(11,118)]:
  star(x,y,'ffffff',3)
 poly([(0,155),(91,155),(119,193),(134,208),(0,208)],'218682')
 poly([(207,145),(180,145),(144,208),(207,208)],'257888')
 grassy(-7,151,107,('218682','67bf53','bcec58'),['ffe247','ffffff','ff9089'])
 grassy(174,145,40,('257888','3aaf70','8bdf5e'),['ff7e62','ffe760','ffffff'])
 cat(82,137)
 music(102,122,'19588e',True);music(112,110,'19588e')
 for x,y in [(125,60),(109,66),(187,32)]:path([(x-3,y-1),(x,y+1),(x+3,y-1)],'375c96')
 save('sky')
def town(y0,y1,c,windows):
 for x in range(0,N,7):
  y=R.randint(y0,y1);w=R.randint(6,16)
  rect(x,y,w,208-y,c)
  if R.random()>.5:rect(x+3,y-4,1,5,c)
  for i in range(y+3,y1+12,4):
   for j in range(x+1,x+w-1,3):
    if R.random()<.44:rect(j,i,2,2,R.choice(windows))
def sunset():
 start(336,[(0,'ad638d'),(39,'ff8885'),(84,'ffba70'),(115,'ffe590'),(155,'ff8153'),(208,'ab4366')])
 for i in range(65):
  x=R.randint(0,N);y=R.randint(15,115)
  rect(x,y,R.randint(1,13),1,R.choice(['ffb879','ffce87','ff9b72']))
 for x,y,w,h in [(120,44,103,21),(-10,51,95,15),(-18,88,110,17),(133,78,86,10),(8,70,65,19)]:
  cloud(x,y,w,h,['e87077','ff9f73','ffd489'])
 for r,c in [(32,'ffba6a'),(28,'ffce76'),(25,'fff8b3')]:circ(128,86,r,c)
 for x,y in [(88,80),(138,91),(114,102),(75,96),(115,94)]:rect(x,y,R.randint(13,33),1,'ffcb6f')
 mountains([(0,88),(20,102),(44,94),(70,104),(92,111),(153,109),(208,76)],'f59070',.7)
 town(102,116,'ca6770',['feaa64','ed8772'])
 town(111,129,'8c4b6c',['ffb464','de7070'])
 ink='302443'
 for x,y in [(56,99),(66,91),(72,94),(178,68),(169,76)]:path([(x-2,y-1),(x,y+1),(x+2,y-1)],ink)
 for px,py in [(199,40),(159,92),(4,80)]:
  rect(px,py,3,130-py,ink)
  for dy in [2,7]:
   rect(px-6,py+dy,15,1,ink);rect(px-5,py+dy-1,1,1,ink);rect(px+6,py+dy-1,1,1,ink)
 for off in [-5,0,12]:
  path([(x,int(26+off+x*.13+14*math.sin(x*.015))) for x in range(208)],'51304e')
 for i in range(0,160,24):rect(i,round(26+i*.13+14*math.sin(i*.015)),1,12,ink)
 # Local train 
 for x in range(-72,200,62):
  y=124
  rect(x,y,62,27,ink)
  rect(x+1,y+1,60,23,'ee8058')
  rect(x+3,y-1,55,2,'5d3854')
  rect(x+2,y+2,58,2,'ffcd70')
  rect(x+2,y+15,58,2,'ffcb79')
  rect(x+2,y+19,58,5,'b84c54')
  for i in range(4):
   u=x+4+i*14
   rect(u,y+5,12,9,'6c3456');rect(u+1,y+6,10,7,'ffc660')
   rect(u+1,y+6,10,2,'ffed9f')
   rect(u+4,y+5,1,9,'6c3958')
   if R.random()>.45:circ(u+7,y+11,2,'9b4f5b');rect(u+5,y+12,6,2,'9b4f5b')
  for j in [x+17,x+31]:
   rect(j,y+4,1,20,'883c4f')
  rect(x+20,y+2,7,2,'9f454c')
 rect(0,150,208,58,ink)
 rect(0,151,208,2,'a05562')
 rect(0,155,208,5,'69415c')
 for x in range(0,208,13):rect(x,155,9,2,'fcb16a')
 rect(0,160,208,1,'d26a5b')
 for i in range(60):rect(R.randint(0,208),R.randint(162,190),R.randint(1,17),1,'573552')
 # old platform, crossing
 base=im.copy()
 rect(23,37,4,130,ink);rect(28,48,1,87,'eb8457')
 for j in [45,52,58]:
  rect(14,j,21,2,ink)
  for x in [16,31]:rect(x,j-2,2,3,ink)
 for a in [-1,1]:
  path([(25-11*a,76-11),(25+11*a,76+11)],ink,5)
  for j in [-8,6]:path([(25+a*j,76+j),(25+a*(j+3),79+j)],'ffc450',4)
 rect(10,94,30,3,ink)
 for x in [16,34]:
  circ(x,95,7,ink);circ(x,95,4,'693750');circ(x,95,3,'f3383d' if x==16 else 'ac455a')
 for i in range(6):rect(24,106+i*9,2,4,'ff9c59')
 crop=(8,35,42,169)
 mask=ImageChops.difference(base,im).crop(crop).convert("L").point(lambda v:255 if v else 0)
 base.paste(im.crop(crop),(173,35),mask)
 im.paste(base)
 for x in range(155,208,19):rect(x,122,2,46,ink)
 for y in [122,137,152]:rect(155,y,53,2,ink)
 cat(143,124,2)
 music(134,119,ink,True)
 for i in range(25):
  x=R.randint(0,N);y=R.randint(156,198)
  rect(x,y,2,1,R.choice(['ef915d','ffc377','fc7657']))
 save('rail')
def night():
 start(960,[(0,'100f36'),(49,'2e2075'),(85,'7642c6'),(113,'ef87cd'),(123,'ffb7bd'),(124,'b266e3'),(147,'6148c5'),(187,'252568'),(208,'12102b')])
 for i in range(430):
  x=R.randrange(N);y=R.randrange(112);c=R.choice(['aba2ff','857bff','e8eeff','ffc8e3'])
  if i%24==0:star(x,y,c,R.randint(2,3))
  else:dot(x,y,c)
 for x,y,r in [(51,48,16),(28,75,32),(148,36,13),(168,78,27)]:
  for i in range(r):dot(x+i,y-i//2,'a392ff' if i>7 else 'ffecff')
  star(x,y,'ffffff',2)
 for x,y,w,h in [(131,92,98,9),(-20,91,105,15),(31,106,97,8)]:cloud(x,y,w,h,['9e65d6','d979dc','ffa2df'])
 for r,c in [(34,'7243c1'),(32,'b371f4'),(31,'ffa3e9'),(30,'fff8ee'),(29,'ecc0ff')]:circ(104,64,r,c)
 for y in range(36,94):
  for x in range(75,134):
   t=math.hypot(x-104,y-64)
   if t<29:
    a=(y-35+.36*(x-104)+math.sin(x*.2)*1.5+R.random()*1.3)
    c=['fff1f0','ffcff4','ffa9e9','e683ec','b06be9','9056ea','6e46c9','5942b1'][max(0,min(7,int(a/8)))]
    dot(x,y,c)
 for t in range(1700):
  a=t*.0037;dx=53*math.cos(a);dy=9*math.sin(a)
  for i,c in enumerate(['fed6fb','fffdea','fffdea','ffe3fa','ef8cfa']):
   x=round(104+dx);y=round(64+dy-.29*dx)+i-2
   if math.sin(a)>0 or math.hypot(x-104,y-64)>30:dot(x,y,c)
 for x,y in [(142,61),(68,80),(117,28),(50,94),(185,57),(26,46)]:star(x,y,'fff6d4',3)
 for i,c in enumerate(['a657bf','7144b3','4d3898','332369']):
  mountains([(0,76+i*7),(24,86+i*6),(41,97+i*5),(62,102+i*5),(81,113+i*3),(99,119+i*3),(111,126+i*3),(149,101+i*5),(166,93+i*6),(180,99+i*5),(208,83+i*7)],c,1.1,124)
 for y in range(124,189):
  for j in range(15):
   x=R.randint(0,207)
   if abs(x-104)<R.randint(9,40)-.24*(y-124):c=R.choice(['f8baee','ffa4ec','8666f7','c589f4'])
   else:c=R.choice(['896eff','5b4ede','6447af','443594'])
   rect(x,y,R.randint(1,10),1,c)
 for side in [-1,1]:
  for i in range(43):
   x=104+side*R.randint(41,104);y=157-int((abs(x-104)-40)*.4)+R.randrange(8)
   h=int((abs(x-104)-40)*R.uniform(.05,.53))+4
   for j in range(h):
    u=int((j+2)*.24*R.uniform(.3,1))
    rect(x-u,y-h+j,2*u+1,1,'18134d')
   rect(x-4,y,8,8,'18134d')
 mountains([(0,151),(54,157),(83,182),(144,160),(172,150),(208,142)],'1e1548',1.4)
 grassy(0,169,208,('130f30','412374','a950cf'),['fc8ed3','a882ff','ffeeae'])
 cat(143,141,1,True);music(133,139,'eee6ff',True)
 for i in range(36):
  x=R.randrange(208);y=R.randint(116,183);star(x,y,R.choice(['ffcb88','ffb0ea','73ffff']),R.randint(1,2))
 save('night')
if __name__=='__main__':
 sky();sunset();night()



def covers():
 styles=[
  ('279fef','cafaff','239acf','e9ffff','46bb80','138590'),
  ('e46299','ffcd85','f76965','ffef9c','ad4975','552958'),
  ('25235a','ab74fa','213386','fff3bb','4742ab','221d55'),
  ('4132af','f68dc7','36339b','fff297','b05dc0','372578'),
  ('11bfb9','d0ffd7','31b685','ffffb8','45b379','11716a'),
  ('fe8951','ffe567','fc8b60','fffbc5','dd6a47','853245'),
  ('ff8fbe','fff5df','ee77a7','fffff3','eb92c1','a8427b'),
  ('304997','ffa99e','5876c7','fff7b9','666dbf','342b63'),
  ('8141ca','ff96e0','8a28a8','fef3b6','9e53d0','4a2a81')]
 for i,(a,b,c,moon,f,g) in enumerate(styles):
  start(123+i,[(0,a),(32,b),(33,c),(64,g)],64)
  for j in range(45):
   x=R.randrange(64);y=R.randrange(35)
   if i in [2,3,7,8]:
    if j%9:dot(x,y,moon)
    else:star(x,y,moon,2)
   else:rect(x,y,R.randint(1,6),1,b)
  x=[40,37,38,26,24,29,25,37,22][i]
  circ(x,21,10,moon)
  if i==2:circ(x-5,17,9,'7759d5')
  if i==3:
   for a1,a2 in [(38,8),(17,17),(54,13)]:path((a1,a2,a1+9,a2-5),'f5edff');star(a1,a2,'fff7d5')
  if i==8:music(33,27,'fff4ff',True)
  mountains([(0,24),(12,31),(25,38),(35,37),(58,21),(65,28)],f,1,36)
  for k in range(140):
   xx=R.randrange(64);y=R.randrange(36,64)
   rect(xx,y,R.randint(1,6),1,R.choice([c,b,f]) if abs(xx-x)>R.randrange(4,14) else moon)
  mountains([(0,34),(14,42),(27,63),(43,59),(65,34)],g,.8,64)
  if i in [0,4,5]:
   for j in range(24):
    xx=R.randrange(64);y=int(36+(.8-abs(xx-32)/46)*28)+R.randrange(6)
    path((xx,y,xx+1,y-3),f);rect(xx,y-3,2,2,R.choice([moon,'fffafa','ff6a7d']))
  if i in [2,4,7]:
   for u in [3,7,10,56,60,62]:
    y=R.randrange(14,35)
    for j in range(y,44):
     rr=int(R.random()*(j-y)*.24)
     rect(u-rr,j,rr*2+1,1,g)
  if i in [1,5,7]:
   rect(10,16,2,30,g);rect(6,19,10,2,g)
   path([(u,int(19+5*math.sin((u-10)*.08))) for u in range(64)],g)
   for u in [33,42,47]:path([(u,12),(u+2,13),(u+4,11)],g)
  if i==6:
   path([(64,4),(52,12),(43,13),(32,20)],g,2);path([(55,11),(37,5),(15,9)],g)
   for j in range(72):
    xx=R.randrange(66);yy=R.randrange(9)+int(xx*.14)
    circ(xx,yy,R.randint(1,5),R.choice(['ff76a3','ffa2bd','ffdae2','ffd4e4']))
   for j in range(24):rect(R.randint(0,63),R.randint(9,62),2,1,'ffdaea')
  if i==0:
   poly([(35,44),(35,31),(26,44)],'fffde7');rect(26,45,13,2,'34628a')
  save(str(i))
if __name__=='__main__':covers()


