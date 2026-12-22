"""Build a tiny two-hand original MIDI etude and verify the actual offline document."""
from playwright.sync_api import sync_playwright
from pathlib import Path
from PIL import Image
import os,glob,io,struct
root=Path(__file__).resolve().parent.parent
def start(pw,w=1320,h=902,mobile=False):
 args={}
 exes=glob.glob(os.getenv('LOCALAPPDATA','')+'/ms-playwright/chromium_headless_shell-*/*/chrome-headless-shell.exe')
 if exes:args['executable_path']=sorted(exes)[-1]
 b=pw.chromium.launch(**args)
 p=b.new_page(viewport={'width':w,'height':h},has_touch=mobile,is_mobile=mobile)
 p.errors=[]
 p.on('pageerror',lambda e:p.errors.append(str(e)))
 p.goto((root/'Piano-Isle.html').as_uri())
 p.evaluate('document.fonts.ready')
 return p
def vl(x):
 ret=[x&127]
 while x>127:
  x>>=7;ret.insert(0,128|(x&127))
 return bytes(ret)
def chunk(data):
 data+=b'\x00\xff\x2f\x00'
 return b'MTrk'+struct.pack('>I',len(data))+data
def melody(notes,interval=240):
 return b''.join(b'\x00'+(b'\x90' if i==0 else b'')+bytes([note,94])+vl(interval)+bytes([note,0]) for i,note in enumerate(notes))
def midi():
 data=b'MThd'+struct.pack('>IHHH',6,1,3,480)
 data+=chunk(b'\0\xff\x51\x03'+(720000).to_bytes(3,'big')+vl(240*6)+b'\xff\x51\x03'+(640000).to_bytes(3,'big'))
 data+=chunk(melody([76,79,81,76,74,72,76,72,67,69,71,72]))
 data+=chunk(melody([48,45,41,43],720))
 (root/'Cloud-Step.mid').write_bytes(data)
 return data
def check_mobile(pw):
 p=start(pw,390,844,True)
 p.set_default_timeout(3200)
 im=Image.new("RGB",(1210,864),'#10131c')
 for i,theme in enumerate(['sky','bloom','night']):
  p.goto((root/'Piano-Isle.html').as_uri()+'#'+theme+('-dark' if i==2 else '-light'))
  p.wait_for_selector('.'+theme+' .primary')
  p.locator('.primary').tap()
  p.wait_for_timeout(150)
  assert p.evaluate("voices.size===0 && tones.size===0")
  im.paste(Image.open(io.BytesIO(p.screenshot())),(10+400*i,10))
  p.locator('[data-act=pause]').tap()
  p.locator('[data-act=home]').tap()
 im.save(root/'preview/Play.png')
 print('3 playfields and silent ready state OK')
 p.locator('.brand').tap()
 p.locator('[data-act="scene:sky"]').tap()
 p.wait_for_selector('.sky')
 p.locator('.settings .wide').tap()
 p.locator('.import').tap()
 p.set_input_files('#file',str(root/'Cloud-Step.mid'))
 p.wait_for_selector('.finish')
 assert '12 ' in p.locator('.finish').inner_text()
 assert p.evaluate("tracks[1].notes[0].n.join(',')")== '76,48'
 assert p.evaluate("tracks[1].notes[7].t") == 2480
 print('MIDI type 1, two-track chords, running status, tempo change OK')
 p.locator('.panel .primary').tap()
 p.touchscreen.tap(145,655)
 assert p.locator('.hud small').inner_text()=='1 / 12'
 assert p.evaluate("voices.size")==2
 p.locator('[data-act=pause]').tap()
 p.wait_for_timeout(490)
 p.locator('[data-act=resume]').tap()
 p.touchscreen.tap(4,815)
 assert '点错' in p.locator('.finish').inner_text()
 p.locator('[data-act=retry]').tap()
 print('Audio graph, tap, pause/resume, wrong tap and retry OK')
 # Use the lane pattern and beat arrival times to play with touchscreen events.
 lanes=p.evaluate('chart(tracks[1]).map(b=>[b.lane,b.y])')
 p.touchscreen.tap(145,655)
 begin=p.evaluate('performance.now()')
 for num,(lane,ms) in enumerate(lanes[1:],1):
  target=begin+ms
  p.wait_for_timeout(max(0,target-p.evaluate('performance.now()')))
  p.touchscreen.tap(round((lane+.5)*97.5),657)
  expected=(num+1)//4
  assert p.locator('.hud .stars').get_attribute('aria-label')==f'{expected} 颗星'
 assert '演奏完成' in p.locator('.finish').inner_text()
 assert '12 / 12' in p.locator('.finish').inner_text()
 p.locator('[data-act=home]').tap()
 assert p.locator('.tally span').inner_text()=='3'
 p.reload()
 assert p.locator('.tally span').inner_text()=='3'
 print('Completed via 12 taps. Three stars persisted across reload.')
 p.locator('.primary').tap()
 p.touchscreen.tap(145,655)
 p.wait_for_selector('.finish')
 assert '漏掉' in p.locator('.finish').inner_text()
 p.locator('[data-act=home]').tap()
 p.locator('[data-act=library]').tap()
 p.locator('input[type=search]').fill('星星')
 assert p.locator('.results .track').count()==1
 p.locator('.close').tap()
 p.set_input_files('#file',{'name':'bad.mid','mimeType':'audio/midi','buffer':b'x'})
 p.locator('.import').tap()
 bad={'name':'bad.mid','mimeType':'audio/midi','buffer':b'x'}
 p.set_input_files('#file',bad)
 p.wait_for_selector('.message')
 data=b'MThd'+struct.pack('>IHHH',6,0,1,480)+chunk(melody([71,64,72]))
 p.set_input_files('#file',{'name':'demo.mid','mimeType':'audio/midi','buffer':data})
 assert '3 ' in p.locator('.finish').inner_text()
 print('Miss, search, invalid MIDI, MIDI type 0 OK')
 assert not p.errors,p.errors
 p.context.browser.close()
def sizes(pw):
 p=start(pw,360,780,True)
 for width,height in [(320,640),(360,780),(393,873),(412,915),(480,850)]:
  p.set_viewport_size(dict(width=width,height=height))
  for theme in ['sky','rail','night','grove','bloom','ice']:
   p.goto((root/'Piano-Isle.html').as_uri()+'#'+theme)
   p.wait_for_selector('.'+theme+' .primary')
   assert p.evaluate("document.querySelector('.screen').scrollWidth<=innerWidth")
   assert p.locator('.primary').bounding_box()['y']<height
 assert not p.errors,p.errors
 print('30 mobile layout checks OK')
 p.context.browser.close()

def ratings(pw):
 p=start(pw,390,844,True)
 assert p.evaluate("document.title.startsWith('OpenPianoTiles')")
 for multiplier in [.5,1,1.25,2]:
  assert p.evaluate('(v)=>{speed=v;return Array.from({length:11},(_,i)=>starsForProgress(i,10))}',multiplier)==[0,0,0,0,1,1,1,2,2,2,3]
 p.evaluate("localStorage.setItem('isle_crowns', JSON.stringify({classic0:2,classic1:3}))")
 p.reload()
 assert p.locator('.tally span').inner_text()=='5'
 assert p.evaluate("JSON.parse(localStorage.getItem('isle_stars')).classic0")==2
 p.locator('.tally').tap()
 assert '累计 5 颗星' in p.locator('.panel').inner_text()
 p.locator('.close').tap()
 p.locator('[data-act="view:albums"]').tap()
 assert '3 / 9' in p.locator('.stub').inner_text()
 assert not p.errors,p.errors
 print('Star thresholds, speed independence, album totals and legacy records OK')
 p.context.browser.close()

def exercise(pw):
 p=start(pw,390,844,True)
 p.set_default_timeout(3900)
 def click(act):
  p.locator(f'[data-act="{act}"]').first.tap()
 def verify(sel):p.wait_for_selector(sel)
 click('settings')
 click('mode:dark')
 click('scene:ice')
 verify('.ice.dark .settings')
 click('speed:1')
 assert '1.25' in p.locator('.stepper output').inner_text()
 click('spark')
 assert p.locator('.toggle').get_attribute('aria-checked')=='false'
 r=p.locator('.level input').bounding_box()
 p.touchscreen.tap(r['x']+r['width']*.25,r['y']+r['height']*.5)
 assert p.locator('.percent').inner_text()=='25%'
 p.locator('.settings .wide').tap()
 assert p.locator('.glint').count()==0
 p.reload()
 verify('.ice.dark')
 click('settings')
 assert p.locator('.percent').inner_text()=='25%'
 assert '1.25' in p.locator('.stepper output').inner_text()
 click('mode:auto')
 p.emulate_media(color_scheme='light')
 verify('.ice.light .settings')
 p.emulate_media(color_scheme='dark')
 verify('.ice.dark .settings')
 click('close')
 assert p.locator('.songlist .track').count()==8
 click('view:albums')
 click('album:folk')
 assert p.locator('.songlist .track').count()==3
 assert '樱花' in p.locator('.songlist .track').first.inner_text()
 p.locator('.songlist .track').first.tap()
 verify('.ice.dark .field')
 click('pause')
 click('home')
 verify('.ice.dark .albums')
 assert '世界民谣' in p.locator('.ticket').inner_text()
 click('import')
 p.set_input_files('#file',str(root/'Cloud-Step.mid'))
 verify('.finish')
 click('close')
 verify('.album.selected[data-act="album:local"]')
 assert 'Cloud-Step' in p.locator('.songlist').inner_text()
 click('view:tracks')
 assert p.locator('.songlist .track').count()==9
 assert not p.errors,p.errors
 print('Custom controls, system mode, persistence, albums and local MIDI grouping OK')
 p.context.browser.close()

def previews(pw):
 p=start(pw,390,844,True)
 p.set_default_timeout(3300)
 def goto(name):
  p.goto((root/'Piano-Isle.html').as_uri()+'#'+name)
  p.wait_for_selector('.'+name.replace('-','.')+' .toolbar')
 def grab():
  p.wait_for_timeout(65)
  return Image.open(io.BytesIO(p.screenshot()))
 im=Image.new('RGB',(1240,4*461+10),'#10131c')
 for i,theme in enumerate(['sky','bloom','grove','rail','night','ice']):
  for j,mode in enumerate(['light','dark']):
   goto(theme+'-'+mode)
   im.paste(grab().crop((0,0,390,451)),(15+i%3*410,10+(i//3*2+j)*461))
 im.save(root/'preview/Scenes.png')
 for kind,themes in [('Overview',['sky-light','rail-light','night-dark']),('Settings',['bloom-light','grove-dark','ice-dark'])]:
  im=Image.new('RGB',(1210,864),'#10131c')
  for i,theme in enumerate(themes):
   goto(theme)
   if kind=='Settings':
    p.locator('.gear').tap()
    if i==2:p.locator('.toggle').tap()
   elif i==1:p.locator('[data-act="view:albums"]').tap()
   elif i==2:p.locator('.gear').tap()
   im.paste(grab(),(10+400*i,10))
  im.save(root/('preview/'+kind+'.png'))
 assert not p.errors,p.errors
 p.context.browser.close()

if __name__=='__main__':
 midi()
 with sync_playwright() as pw:
  ratings(pw)
  exercise(pw)
  check_mobile(pw)
  sizes(pw)
  previews(pw)


