"""Original square pixel illustrations for the four Piano Echoes albums."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageColor
from random import Random
from math import sin, exp

out = Path("app/src/main/res/drawable-nodpi")
rng = Random(523)
strip = Image.new("RGB",(4*296,296),"#11152f")
def rgb(s): return ImageColor.getrgb("#"+s)
def mix(a,b,u): return tuple(round(x+(y-x)*u) for x,y in zip(a,b))
def sky(stops):
    global im,d
    im = Image.new("RGB",(96,96))
    d = ImageDraw.Draw(im)
    for (a,start),(b,end) in zip(stops,stops[1:]):
        for y in range(a,b):
            d.line((0,y,95,y),mix(rgb(start),rgb(end),((y-a)//2*2)/(b-a)))
def rect(x,y,w,h,c): d.rectangle((x,y,x+w-1,y+h-1),rgb(c))
def line(points,c,w=1): d.line(points,rgb(c),width=w)
def orb(x,y,r,c): d.ellipse((x-r,y-r,x+r,y+r),rgb(c))
def glow(x,y,r,c):
    for i in range(96):
        for j in range(96):
            s=exp(-((i-x)**2+(j-y)**2)/r**2)
            im.putpixel((i,j),mix(im.getpixel((i,j)),rgb(c),round(s*18)/18))
def shine(x,y,n,c="fff9cf"):
    rect(x-n,y,n*2+1,1,c)
    rect(x,y-n,1,n*2+1,c)
def dust(limit,n,c):
    for i in range(n):
        shine(rng.randrange(96),rng.randrange(limit),rng.choice([0,0,0,1]),rng.choice(c))
def ridge(y,a,col):
    for x in range(96):
        h=int(y+a*(sin(x*.085)+sin(x*.16)*.33)+rng.random()*2)
        rect(x,h,1,96-h,col)
def cloud(x,y,width,c):
    for i in range(0,width,3):
        h=int(sin(i*3.14/width)*(3+rng.randrange(5)))
        if h:rect(x+i,y-h,5,h,c)
def water(y,a,b):
    for j in range(y,96):
        d.line((0,j,95,j),mix(rgb(a),rgb(b),(j-y)/(96-y)))
        for k in range(7):
            x=rng.randrange(96)
            c=mix(im.getpixel((x,j)),rgb("ffdcba"),rng.random()*(.73 if abs(x-48)<(j-y)*.75+5 else .23))
            d.line((x,j,x+rng.randrange(1,9),j),c)
def save(name,i):
    im.save(out/("echo_"+name+".png"))
    strip.paste(im.resize((288,288),Image.Resampling.NEAREST),(i*296+4,4))

sky([(0,"111b55"),(30,"4046a0"),(52,"df73ad"),(65,"ffd8a1"),(96,"384270")])
dust(53,115,["b8d5ff","80bbff","fff5fe"])
for i in range(12):
    x=rng.randrange(-15,93)
    y=rng.randrange(43,60)
    cloud(x,y,rng.randrange(9,24),"ffacc2" if y>48 else "9962b4")
glow(41,36,13,"72dafa")
line([(96,3),(79,12),(62,22),(40,37)],"779dfd",4)
line([(96,3),(79,12),(62,22),(40,37)],"b9ffff",2)
line([(96,3),(79,12),(62,22),(40,37)],"ffffff")
line([(89,4),(60,19),(38,33)],"82dfff")
line([(77,14),(65,25),(54,42)],"ff98c7",2)
shine(40,37,5)
shine(54,42,2)
shine(13,17,2)
ridge(61,5,"83518c")
ridge(67,4,"464278")
water(71,"d484bc","393774")
for x in range(0,96,2):
    if rng.random()<.7:rect(x,70-rng.randrange(3),2,1,rng.choice(["ffee9b","ffc278","fff6d8"]))
d.polygon([(0,71),(39,96),(0,96)],rgb("181d4c"))
d.polygon([(96,66),(50,96),(96,96)],rgb("181d4c"))
for x in (4,8,14,24,76,80,89,95):
    y=int(72+min(x,96-x)*.54)
    for j in range(4):rect(x-j,y-10+j*3,2*j+1,4,"181d4c")
save("name",0)

sky([(0,"164889"),(28,"218ed8"),(57,"72e7f8"),(80,"ffd385"),(96,"5584a4")])
glow(56,24,28,"fffdbd")
orb(56,24,9,"fffddb")
for x,y,n in [(-5,25,33),(15,39,42),(79,18,22),(68,47,38),(-8,51,46)]:
    for j in range(0,n,6):
        r=rng.randint(5,11)
        orb(x+j,y,r,"b6e5fe")
        orb(x+j,y-4,r-1,"fffbee")
    rect(x,y,n,5,"b6e5fe")
for j in range(5):line([(54+j*2,36),(17+j*4,68)],"c1f3f5")
for y,c in [(62,"77b0d5"),(70,"426998"),(82,"223663")]:
    for x in range(-1,95,6):
        h=rng.randrange(1,10)
        rect(x,y-h,7,96-y+h,c)
        if rng.random()<.6:rect(x+3,y-h-2,1,4,c)
        for k in range(3):rect(x+2,y-h+2+k*3,2,1,rng.choice(["ffc387","bcedff","486a90"]))
rect(0,86,96,10,"152a50")
rect(0,81,96,2,"122750")
for x in range(0,96,9):rect(x,81,1,7,"152a50")
line([(76,32),(76,95)],"122750",3)
for y in (38,45):
    rect(68,y,17,2,"122750")
    line([(0,y-18),(22,y-5),(41,y+1),(57,y+2),(76,y),(95,y-5)],"122750")
for j in range(65):
    x=rng.randrange(95)
    y=rng.randrange(95)
    line([(x,y),(x-1,y+3)],"dcfaff")
shine(21,62,2)
save("weather",1)

sky([(0,"201c48"),(27,"904179"),(49,"fd8176"),(68,"ffe292"),(96,"402c59")])
glow(45,41,26,"ffad74")
orb(45,41,20,"fff394")
for y in (46,50,53,56,59):
    rect(21,y,47,1,"fba07b")
dust(26,33,["ffc289","efd3ff"])
for j in range(8):
    x=rng.randrange(-10,85)
    y=rng.randrange(16,54)
    rect(x,y,rng.randrange(6,23),1,"ffad89")
ridge(66,4,"b7516b")
ridge(71,5,"6b3962")
water(74,"dd716f","40294d")
# An open-air keyboard with gold trim
d.polygon([(-3,74),(98,65),(98,84),(-3,104)],rgb("201a3e"))
for i in range(14):
    x=i*8-4
    y=75-int(x*.1)
    d.polygon([(x,y),(x+6,y-1),(x+3,y+13),(x-3,y+14)],rgb("fff6d4"))
    if i%7 not in (2,6):rect(x+4,y-2,4,10,"211a42")
line([(0,72),(96,62)],"ffbf7f",2)
for x,y in [(15,38),(77,22)]:
    orb(x,y,3,"251d44")
    rect(x+2,y-13,2,14,"251d44")
    line([(x+3,y-13),(x+9,y-9),(x+9,y-6)],"251d44",2)
save("band",2)

sky([(0,"203960"),(36,"418699"),(63,"9ce9c7"),(82,"fffaca"),(96,"48818c")])
glow(51,47,32,"caffd8")
ridge(57,6,"52818a")
ridge(63,-6,"296377")
water(67,"90c9ad","30667b")
# Arched stone bridge
for x in range(96):
    y=58+int((x-48)**2/340)
    rect(x,y,1,6,"223751")
    rect(x,y-5,1,1,"fff0c4")
    if x%6==0:rect(x,y-5,1,6,"223751")
    if x%25<3:rect(x,y,3,14,"223751")
for a in [(-1,96,12,22,33,-2),(0,67,25,22,66,8),(98,55,78,27,42,-5)]:
    line(list(zip(a[::2],a[1::2])),"2e253f",5)
for j in range(350):
    x=rng.randrange(96)
    y=rng.randrange(58)
    if y>10+(.017*(x-53)**2)+rng.randrange(11):continue
    orb(x,y,rng.randrange(2,7),rng.choice(["a94776","cc6190","e7869d","ffa4ac","ffcbbe"]))
for i in range(69):
    x=rng.randrange(96)
    y=rng.randrange(18,96)
    rect(x,y,2,1,"ffc9bf")
    rect(x+1,y-1,2,1,"fe94b3")
for x,y in [(6,84),(82,78),(42,45),(66,28)]:shine(x,y,2)
save("film",3)
strip.save("preview/Albums.png")
