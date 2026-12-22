"""Extend the project's square landscapes for portrait gameplay. Run from repo root."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageColor
from random import Random
import math

folder=Path('app/src/main/res/drawable-nodpi')
W,H=208,352
names=['sky','bloom','grove','rail','night','ice']
zenith=['4373d4','a854a2','208495','513669','524789','5273c7']
dusk=['090e34','140d35','031328','0d1035','08092e','071135']
def rgb(c):return ImageColor.getrgb('#'+c)
def mix(a,b,x):return tuple(round(i+(j-i)*x) for i,j in zip(a,b))

def render(i,dark):
    name=names[i]
    suffix=('_dark' if dark else '') if i!=4 else ('' if dark else '_light')
    art=Image.open(folder/('pic_'+name+suffix+'.png')).convert('RGB')
    out=Image.new('RGB',(W,H+208))
    out.paste(art,(0,H))
    r=Random(72+i)
    sky=rgb((dusk if dark else zenith)[i])
    horizon=max(art.crop((0,0,W,1)).getcolors())[1]
    if i==1:horizon=rgb('613268' if dark else 'ffb2b7')
    d=ImageDraw.Draw(out,'RGBA')
    def line(x,y,w,col):d.line((x,y,x+w-1,y),col)
    def dot(x,y,c):d.point((x,y),c)
    def star(x,y,n,c):
        line(x-n,y,n*2+1,c);d.line((x,y-n,x,y+n),c)
        if n>1:dot(x,y,(255,255,255,245))
    def disk(x,y,a,b,c):d.ellipse((x-a,y-b,x+a,y+b),c)
    def tail(x,y,size,c):
        for j in range(size):
            dot(x+j,y-j//2,(*c,200-180*j//size))
        star(x,y,2,(*c,229))
    for y in range(H):
        f=(y//6*6)/(H-6)
        line(0,y,W,mix(sky,horizon,min(1,f**1.25)))
    if i in (2,4,5):
        # A stepped aurora and a second more distant curtain.
        hues=['ffb7ab','ffd168','a4ffb9','ff9984','bd8bff','62ffec']
        for k in (0,1):
            for x in range(W):
                y=H-157+int(math.sin(x*.027+k*1.1)*21+math.cos(.052*x)*9)+42*k
                if i==4:y=H-222+int(.73*x)+k*18
                for j in range(66):
                    a=math.sin(.047*j)**2*(.68+.32*math.sin(x*.145)**2)
                    dot(x,y-j,(*rgb(hues[i]),int(a*(56 if dark else 40))))
    for n in range(230 if dark or i==4 else 72):
        x=r.randrange(W);y=r.randrange(H-2)
        c=r.choice([(255,252,205),(213,239,255),(255,253,254)])
        star(x,y,r.choice([1,2]) if n%10==0 else 0,(*c,r.randrange(66,195)))
    if i in (4,5) or dark:
        for x,y,l in [(32,H-99,43),(156,H-184,18),(83,H-268,39)]:
            tail(x,y,l,(212,245,255))
    if i!=4:
        # Fragments of distant cloud banks, kept off the horizon silhouettes.
        for n in range(12):
            x=(r.randrange(-45,20) if n%2==0 else r.randrange(126,185))
            y=H-20-n*28+r.randrange(-11,11)
            col=rgb(['d9faff','ffdaca','faffdf','ffb886','e4caff','ffffff'][i])
            a=r.randint(30,75) if not dark else r.randint(12,30)
            for k in range(11):
                u=x+k*6; v=int(3+8*math.sin(k*.31)**2*r.uniform(.65,1.3))
                disk(u,y-v//2,7,v//2,(*col,a))
                line(u,y+4+r.randrange(5),r.randint(3,14),(*col,a+8))
            line(x-4,y,75,(*col,a+20))
    if i in (0,3):
        for x,y,n in [(154,H-201,1),(57,H-118,2),(181,H-53,1)]:
            if i==0:
                # Hot-air balloons.
                ink=rgb('5f456f');warm=rgb('ff8887');sun=rgb('ffdf98')
                disk(x,y,7*n,8*n,ink);disk(x,y,6*n,7*n,warm)
                disk(x,y,3*n,7*n,sun)
                d.line((x-3*n,y+7*n,x-2*n,y+11*n),ink)
                d.line((x+3*n,y+7*n,x+2*n,y+11*n),ink)
                d.rectangle((x-2*n,y+10*n,x+2*n,y+12*n),ink)
                line(x-2*n,y+10*n,4*n+1,sun)
            else:
                for j in range(3):
                    a=x+j*10; b=y-abs(j-1)*4
                    d.line([(a-3,b-1),(a,b+1),(a+3,b-1)],(55,30,73,170))
        if i==3:
            for j in range(2):
                d.line([(x,H-160+int(x*.38+12*math.sin(.016*x))+j*6) for x in range(W)],(47,24,57,125))
            for x in [9,40,71,102,133,164,195]:
                y=H-154+int(x*.38+12*math.sin(.016*x))
                d.line((x,y,x,y+7),(47,24,57,175))
                disk(x,y+9,4,5,(255,179,93,34));disk(x,y+9,2,3,(255,191,87,224))
                line(x-1,y+8,3,(255,247,205,255))
    if i==1:
        colors=['a4347a','bd4f94','f475ae','ffafc3'] if dark else ['ef6494','ff87ab','ffb6cb','ffd6df']
        for x in range(-4,216,2):
            h=int(11+6*math.cos(x*.042)+4*math.sin(.15*x))
            for j in range(4):
                a=r.randint(3,6)
                disk(x+r.randint(-2,2),H-r.randint(0,h),a,a,rgb(r.choice(colors)))
        for x,y in [(31,222),(62,173),(151,257),(175,189),(104,300),(112,119)]:
            disk(x,y,13,16,(255,141,100,26));disk(x,y,9,10,(255,191,143,50))
            d.rectangle((x-4,y-6,x+4,y+6),rgb('fb7968'));d.rectangle((x-3,y-5,x+3,y+4),rgb('ffca80'))
            line(x-3,y-7,7,rgb('ffdd98'));line(x-3,y+6,7,rgb('b7557a'))
            disk(x,y+3,1,2,rgb('fffde6'))
        for _ in range(88):
            x=r.randrange(W);y=r.randrange(H)
            line(x,y,2,(*rgb(r.choice(colors)),179))
    if i==4:
        for x,y,s in [(164,H-141,15),(72,H-202,6)]:
            disk(x,y,s+3,s+3,(107,189,255,29))
            disk(x,y,s,s,rgb('93dafe'));disk(x-2,y-2,s-2,s-2,rgb('6554ad'))
            disk(x-3,y-4,s-4,s-4,rgb('584e9f'))
            for j in range(3):
                line(x-s+4+j*4,y-5+j*3,3+j*2,(188,151,226,76))
    out.save(folder/('stage_'+name+('_dark' if dark else '')+'.png'),optimize=True)
    return out

if __name__=='__main__':
    sheet=Image.new('RGB',(6*W,2*462))
    for i in range(6):
        for dark in (False,True):
            pic=render(i,dark)
            sheet.paste(pic.crop((0,H+208-462,W,H+208)),(i*W,462*int(dark)))
    Path('build').mkdir(exist_ok=True)
    sheet.resize((936,693),Image.Resampling.NEAREST).save('build/stages015.png')
