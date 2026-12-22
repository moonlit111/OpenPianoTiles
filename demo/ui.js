const $=s=>document.querySelector(s);
const icons={
 rating:['......o......','.....oyo.....','.....oyo.....','....owwyo....','oooooyyyooooo','oywwyyyyyyygo','.oyyyyyyyygo.','..oyyyyyygo..','...oyyyygo...','..oyyygyygo..','..oygo.oggo..','.ogo.....ogo.','.oo.......oo.'],
 empty:['......X......','.....X.X.....','.....X.X.....','....X...X....','XXXX.....XXXX','X...........X','.X.........X.','..X.......X..','...X.....X...','..X...X...X..','..X..X.X..X..','.X.XX...XX.X.','.XX.......XX.'],
 play:['XX......','XXXX....','XXXXXX..','XXXXXXXX','XXXXXXXX','XXXXXX..','XXXX....','XX......'],
 plus:['...XX...','...XX...','...XX...','XXXXXXXX','XXXXXXXX','...XX...','...XX...','...XX...'],
 gear:['.....oooo.....','....owwwwo....','.oo.owwwwo.oo.','owwoowwwwoowwo','owwwwwwwwwwwwo','.owwwoooowwwo.','.owwo....owwo.','.owwo....owwo.','.owwwoooowwwo.','owwwwwwwwwwwwo','owwoowwwwoowwo','.oo.owwwwo.oo.','....owwwwo....','.....oooo.....'],
 logo:['.........ooo.','......oooyyo.','...oooyyyyyo.','..oyyyyyyyyo.','..oyyyyoooyo.','..oyooo..oyo.','..oyo....oyo.','..oyo..oooyo.','..oyo.oyyyyo.','.ooyo.oyyyyo.','oyyyo..oooo..','oyyyo........','.ooo.........'],
 down:['XX.....XX','XXX...XXX','.XXX.XXX.','..XXXXX..','...XXX...','....X....'],
 left:['....XX','...XXX','..XXX.','.XXX..','XXX...','XXX...','.XXX..','..XXX.','...XXX','....XX'],
 search:['..XXXXX....','.XXXXXXX...','XXX...XXX..','XX.....XX..','XX.....XX..','XX.....XX..','XXX...XXX..','.XXXXXXXX..','..XXXXX.XX.','........XXX','.........XX'],
 list:['.......XXX.','.......XXXX','XXXXX..XX.X','.......XX..','.......XX..','XXXXX..XX..','.....XXXX..','....XXXXX..','XX..XXXXX..','.....XXX...'],
 pause:['XXX..XXX','XXX..XXX','XXX..XXX','XXX..XXX','XXX..XXX','XXX..XXX','XXX..XXX','XXX..XXX'],
 star:['....X....','...XXX...','...XXX...','..XXXXX..','XXXXXXXXX','..XXXXX..','...XXX...','...XXX...','....X....'],
 close:['XX.....XX','XXX...XXX','.XXX.XXX.','..XXXXX..','...XXX...','..XXXXX..','.XXX.XXX.','XXX...XXX','XX.....XX'],
};
icons.right=icons.left.map(r=>r.split('').reverse().join(''));
const ink={o:'#251e3f',w:'#fffcee',y:'#ffda4a',g:'#ff982c',r:'#fc5a4a',X:'currentColor'};
function icon(name,cls=''){
 const rows=icons[name];let fill={};
 rows.forEach((row,y)=>[...row].forEach((p,x)=>{if(p!=='.')fill[p]=(fill[p]||'')+'M'+x+' '+y+'h1v1h-1z'}));
 return '<svg class="'+cls+'" aria-hidden="true" viewBox="0 0 '+rows[0].length+' '+rows.length+'" shape-rendering="crispEdges">'+Object.keys(fill).map(c=>'<path fill="'+ink[c]+'" d="'+fill[c]+'"/>').join('')+'</svg>';
}
function esc(s){return String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
function button(cmd,html,cls='',label=''){return '<button data-act="'+cmd+'" class="'+cls+'"'+(label?' aria-label="'+esc(label)+'"':'')+'>'+html+'</button>'}
const safeRead=(k,fallback)=>{try{return JSON.parse(localStorage.getItem('isle_'+k))??fallback}catch{return fallback}};
function write(k,v){try{localStorage.setItem('isle_'+k,JSON.stringify(v));return true}catch{return false}}
const scenes=['sky','bloom','grove','rail','night','ice'];
const names=['云上琴键','樱花水岸','松林木屋','黄昏车站','星夜湖畔','雪境灯塔'];
const tracks=[
// Short arrangements in MIDI pitches. A chord counts as one gesture.
 ['卡农','帕赫贝尔',84,'74+50 73 71+45 69 67+47 66 67+42 69 74+43 73 71+38 69 67+43 66 67+45 69 66+50 64 62+45 61 59+47 57 59+42 61 62+43 64 66+38 69 67+43 66 64+45 62+50'],
 ['致爱丽丝','贝多芬',108,'76 75 76 75 76 71 74 72 69+45 52 57 60 64 69 71+40 52 56 64 68 71 72+45 52 57 64 76 75 76 75 76 71 74 72 69+45 52 57 60 64 69 71+40 52 56 64 72 71 69+45'],
 ['月光奏鸣曲','贝多芬',66,'56+37 61 64 56 61 64 56+49 61 64 56 61 64 56+35 61 64 56 61 64 56+47 61 64 56 61 64 57+33 61 64 57 61 64 57+42 62 66 57 62 66 56+44 60 66 56 61 64 56+44 60 63 56 60 63 56+37 61 64'],
 ['小星星','法国民谣',78,'60+48 60 67+52 67 69+53 69 67+48 65+53 65 64+48 64 62+55 62 60+48 67 67 65 65 64 64 62 67 67 65 65 64 64 62 60 60 67 67 69 69 67 65 65 64 64 62 62 60+48'],
 ['绿袖子','英国民谣',92,'69 72+45 74 76 77 76 74 71+43 67 69 71 72 69 69 68 69 71 68 64 69 72 74 76 77 76 74 71 67 69 71 72 71 69+45'],
 ['欢乐颂','贝多芬',98,'64+48 64 65 67 67 65 64 62 60+48 60 62 64 64 62 62 64 64 65 67 67 65 64 62 60 60 62 64 62 60 60+48'],
 ['樱花','日本民谣',82,'69 69 71 69 69 71 69 71 72 71 69 71 69 65 64 60 64 65 64 64 60 59 69 71 72 71 69 71 69 65 64 60 64 65 64'],
 ['蓝色多瑙河','小约翰·施特劳斯',114,'62 66 69 69 81 81 78 78 62 62 66 69 69 81 81 79 79 61 61 64 71 71 83 83 79 79 61 61 64 71 71 83 83 78 78 62+50']
].map(([title,artist,bpm,seq],i)=>({title,artist,bpm,id:'classic'+i,cover:i,notes:seq.split(' ').map((s,i)=>({t:i*30000/bpm,n:s.split('+').map(Number)}))}));
// The earlier demo used the same progress thresholds. Carry the best totals over.
function bestStars(){
 const saved=safeRead('stars',null);
 if(saved!==null)return saved;
 const previous=safeRead('crowns',{});
 if(Object.keys(previous).length)write('stars',previous);
 return previous;
}
let records=bestStars(),volume=safeRead('volume',65),speed=safeRead('speed',1);
const systemDark=matchMedia('(prefers-color-scheme: dark)');
const prefs={theme:'sky',mode:'light',spark:true,...safeRead('appearance',{})};
if(!scenes.includes(prefs.theme))prefs.theme='sky';
const session={theme:prefs.theme,selected:tracks[0],root:null,view:'tracks',album:'beethoven',offset:0};

const catalog=[
 {id:'beethoven',name:'贝多芬精选',cover:1,ids:[1,2,5]},
 {id:'folk',name:'世界民谣',cover:6,ids:[6,3,4]},
 {id:'classic',name:'古典时光',cover:0,ids:[0,7,2,5]},
 {id:'soft',name:'晚安钢琴',cover:3,ids:[3,4,0]}
];
const groups=()=>tracks.some(t=>t.cover===8)?[...catalog,{id:'local',name:'本地导入',cover:8}]:catalog;
function songsOf(a){return a.ids?a.ids.map(i=>tracks.find(s=>s.cover===i)):tracks.filter(t=>t.cover===8)}
const darkMode=()=>prefs.mode==='dark'||(prefs.mode==='auto'&&systemDark.matches);
const landscape=(s,dark=darkMode())=>s+(s==='night'?dark?'':'_light':dark?'_dark':'');

let running=null,importer=null;
function total(){return Object.values(records).reduce((v,n)=>v+Number(n),0)}
function starRow(n=0){return '<span class="stars" aria-label="'+n+' 颗星">'+[0,1,2].map(k=>icon(n>k?'rating':'empty')).join('')+'</span>'}
const picture=src=>'<img alt="" draggable="false" src="'+art[src]+'">';

const upload=()=>button('import',icon('plus')+'导入 MIDI','pix import');
const search=()=>button('library',icon('search'),'flat','搜索和浏览曲库');
function rows(list){return list.map(s=>button('song:'+s.id,picture(s.cover)+'<div class="desc"><h3 class="ellipsis">'+esc(s.title)+'</h3><p class="ellipsis">'+esc(s.artist)+'</p></div>'+starRow(records[s.id])+icon('play','miniplay'),'track','演奏 '+s.title)).join('')||'<p class="hint">没有找到曲目</p>'}
function header(){return '<div class="top">'+button('themes',icon('logo')+'OpenPianoTiles'+icon('down'),'brand','切换像素场景')+'<div class="stats">'+button('record',icon('rating')+'<span>'+total()+'</span>','tally','我的星星')+button('settings',icon('gear'),'gear','设置')+'</div></div>'}
Object.assign(icons,{
 album:['...XXXXX...','..XXXXXXX..','.XXX...XXX.','XXX..X..XXX','XX..XXX..XX','XX.XX.XX.XX','XX..XXX..XX','XXX..X..XXX','.XXX...XXX.','..XXXXXXX..','...XXXXX...'],
 sun:['.....X.....','.X...X...X.','..X.....X..','....XXX....','...XXXXX...','XX.XXXXX.XX','...XXXXX...','....XXX....','..X.....X..','.X...X...X.','.....X.....'],
 moon:['....XXX....','..XXXX.....','.XXXX......','.XXXX...X..','XXXX...XXX.','XXXXX...X..','XXXXX......','.XXXXXX...X','.XXXXXXXXX.','..XXXXXXX..','....XXX....'],
 auto:['XXXXXXXXXXX','X.........X','X....XXXX.X','X....XXXX.X','X....XXXX.X','X....XXXX.X','X.........X','XXXXXXXXXXX','....XXX....','..XXXXXXX..'],
 minus:['........','........','........','XXXXXXXX','XXXXXXXX','........','........','........'],
 check:['........XX','.......XXX','......XXX.','X....XXX..','XX..XXX...','XXXXXX....','.XXXX.....','..XX......'],
 audio:['....XX....','...XXX..X.','..XXXX...X','XXXXXX.X.X','XXXXXX.X.X','XXXXXX.X.X','XXXXXX.X.X','..XXXX...X','...XXX..X.','....XX....'],
 speed:['XX...XX...','XXX..XXX..','.XXX..XXX.','..XXX..XXX','..XXX..XXX','.XXX..XXX.','XXX..XXX..','XX...XX...'],
});
function look(st){
 const dark=darkMode();
 st.theme=prefs.theme;
 st.root.parentNode.className='device '+st.theme+(dark?' dark':' light');
 document.body.style.background=dark?'#0d0c19':'#dee7f2';
 document.body.style.setProperty('--desktop','url('+art[landscape(st.theme)]+')')
}
function hero(st){
 const stars=prefs.spark?[[84,31],[54,21],[92,54],[64,64]].map(([x,y],k)=>'<i class="glint" style="left:'+x+'%;top:'+y+'%;animation-delay:-'+k*.73+'s"></i>').join(''):'';
 return '<div class="scene"><img class="land" alt="'+names[scenes.indexOf(st.theme)]+'" src="'+art[landscape(st.theme)]+'">'+stars+header()+'<div class="feature"><div class="eyebrow">'+icon('star')+'推荐曲目</div><h1>卡农</h1><p>帕赫贝尔</p>'+button('song:classic0',icon('play')+'开始演奏','pix primary')+'</div></div>'
}
function tabs(st){
 const tab=(id,c,label)=>button('view:'+id,icon(c)+label,'tab '+(id===st.view?'active':''));
 return '<div class="bar toolbar"><div class="tools tabs">'+tab('tracks','list','曲库')+tab('albums','album','专辑')+'</div><div class="tools">'+search()+upload()+'</div></div>'
}
function albumView(st){
 const g=groups(),a=g.find(x=>x.id===st.album)||g[0],songs=songsOf(a);
 const completed=songs.reduce((n,t)=>n+(records[t.id]||0),0);
 const covers=g.map(x=>button('album:'+x.id,'<div class="sleeve">'+picture(x.cover)+(x.id===a.id?'<b>'+icon('check')+'</b>':'')+'</div><span class="ellipsis">'+x.name+'</span>','album'+(x.id===a.id?' selected':''),'查看'+x.name)).join('');
 const ticket='<div class="ticket"><div class="stripe"></div><div class="bar stub"><div><h2>'+a.name+'</h2><p>'+songs.length+' 首曲目 <span>'+icon('rating')+completed+' / '+songs.length*3+'</span></p></div>'+button('song:'+songs[0].id,icon('play')+'演奏','pix','演奏专辑第一首')+'</div></div>';
 return '<div class="albums">'+covers+'</div>'+ticket+'<div class="songlist">'+rows(songs)+'</div>'
}
function body(st){
 const list=[...tracks.slice(1),tracks[0]];
 return tabs(st)+(st.view==='tracks'?'<div class="songlist">'+rows(list)+'</div>':albumView(st))
}
function switchList(st){
 const root=st.root,dx=root.querySelector('.albums')?.scrollLeft||0;
 root.querySelector('.mainbox').innerHTML=body(st);
 root.querySelector('.tab.active').setAttribute('aria-pressed','true');
 const strip=root.querySelector('.albums');
 if(!strip)return;
 strip.scrollLeft=dx;
 const b=strip.querySelector('.selected').getBoundingClientRect(),c=strip.getBoundingClientRect();
 if(b.left<c.left||b.right>c.right)strip.scrollLeft+=b.left-c.left-c.width*.052;
}
function render(st){
 const {root}=st;if(!root)return;
 look(st);
 const pos=root.querySelector('.field')?st.offset:root.scrollTop;
 root.innerHTML=hero(st)+'<section class="mainbox"></section>';
 switchList(st);root.scrollTop=pos;
}
function dialog(st,content,closable=true){
 const root=st.root;
 root.querySelector('.shade')?.remove();
 root.insertAdjacentHTML('beforeend','<div class="shade" data-dismiss="'+closable+'"><section role="dialog" aria-modal="true" class="panel">'+content+'</section></div>');
 root.style.overflow='hidden';
 return root.querySelector('.panel');
}
function close(st){st.root.querySelector('.shade')?.remove();st.root.style.overflow=''}
function headline(title){return '<header class="bar"><h2>'+title+'</h2>'+button('close',icon('close'),'close pix','关闭')+'</header>'}
function toast(st,msg){const el=document.createElement('div');el.className='message';el.textContent=msg;st.root?.appendChild(el);setTimeout(()=>el.remove(),3200)}
function library(st){
 const panel=dialog(st,headline('全部曲目')+'<input type="search" placeholder="搜索曲名或作者" aria-label="搜索曲名或作者"><div class="results">'+rows(tracks)+'</div>'+button('import',icon('plus')+'导入 MIDI','pix wide'));
 panel.querySelector('input').oninput=e=>{const q=e.target.value.toLowerCase().trim();panel.querySelector('.results').innerHTML=rows(tracks.filter(t=>(t.title+t.artist).toLowerCase().includes(q)))};
}
const speeds=[.5,.75,1,1.25,1.5,2];
const speedLabel=()=>speed.toFixed(2).replace(/0$/,'')+' ×';
function settings(st){
 const modes=[['light','sun','浅色'],['dark','moon','深色'],['auto','auto','系统']].map(([key,sym,label])=>button('mode:'+key,icon(sym)+label,'mode pix'+(key===prefs.mode?' picked':''))).join('');
 const grid=scenes.map((key,i)=>button('scene:'+key,picture(landscape(key))+'<span>'+names[i]+'</span>'+(st.theme===key?'<b>'+icon('check')+'</b>':''),'thumb'+(st.theme===key?' picked':''))).join('');
 const soundbar='<div class="bar adj"><div>'+icon('audio')+'琴音音量</div><output class="percent">'+volume+'%</output></div><label class="level"><span class="metergrid">'+('<i></i>'.repeat(20))+'</span><input aria-label="琴音音量" type="range" min="0" max="100" step="5" value="'+volume+'"></label>';
 const stepper='<div class="bar adj"><div>'+icon('speed')+'下落速度</div><div class="stepper">'+button('speed:-1',icon('minus'),'pix','减速')+'<output>'+speedLabel()+'</output>'+button('speed:1',icon('plus'),'pix','加速')+'</div></div>';
 const toggle='<div class="bar adj"><div>'+icon('star')+'像素特效</div>'+button('spark','<i></i>','toggle','像素特效')+'</div>';
 const panel=dialog(st,headline(icon('gear')+'游戏设置')+'<div class="modes">'+modes+'</div><div class="grid">'+grid+'</div><div class="console">'+soundbar+stepper+toggle+'</div>'+button('close',icon('check')+'完成','pix primary wide'));
 panel.classList.add('settings');
 panel.querySelectorAll('.thumb,.mode').forEach(b=>b.setAttribute('aria-pressed',b.classList.contains('picked')));
 const range=panel.querySelector('input');
 const level=()=>{panel.querySelectorAll('.metergrid i').forEach((t,i)=>t.classList.toggle('lit',i*5<volume));panel.querySelector('.percent').textContent=volume+'%'};
 range.oninput=()=>{volume=Number(range.value);level();write('volume',volume)};
 range.onchange=()=>sound({n:[72],dur:[180]});
 level();syncStep(panel);
}
function syncStep(panel){
 const all=panel.querySelectorAll('.stepper button');
 all[0].disabled=speed===speeds[0];all[1].disabled=speed===speeds.at(-1);
 panel.querySelector('.stepper output').textContent=speedLabel();
 const toggle=panel.querySelector('.toggle');toggle.setAttribute('role','switch');toggle.setAttribute('aria-checked',prefs.spark);
}
function changeLook(st){
 const {root}=st,opened=root.querySelector('.settings'),y=opened?.scrollTop||0,focused=opened?.contains(document.activeElement)&&document.activeElement.dataset.act;
 look(st);
 root.querySelector('.scene').outerHTML=hero(st);
 if(opened){settings(st);root.querySelector('.settings').scrollTop=y;if(focused)root.querySelector('.settings [data-act="'+focused+'"]')?.focus({preventScroll:true})}
}
function action(st,code){
 let [cmd,val]=code.split(':'),s=tracks.find(t=>t.id===val);
 switch(cmd){
 case 'settings':case 'themes':settings(st);break;
 case 'mode':case 'scene':
  if(cmd==='mode')prefs.mode=val;else prefs.theme=val;
  write('appearance',prefs);
  if(location.hash)history.replaceState(null,'',location.href.split('#')[0]+'#'+prefs.theme+'-'+prefs.mode);
  changeLook(st);break;
 case 'speed':speed=speeds[speeds.indexOf(speed)+Number(val)];write('speed',speed);syncStep(st.root);break;
 case 'spark':prefs.spark=!prefs.spark;write('appearance',prefs);syncStep(st.root);st.root.querySelector('.scene').outerHTML=hero(st);break;
 case 'view':st.view=val;switchList(st);break;
 case 'album':st.album=val;switchList(st);break;
 case 'library':library(st);break;
 case 'record':{
  const earned=tracks.filter(t=>records[t.id]);
  dialog(st,headline('我的星星')+'<div class="finish">'+starRow(Math.max(0,...Object.values(records)))+'<p class="score">累计 '+total()+' 颗星</p></div><p class="hint">每首歌最多 3 颗星，演奏达三分之一、三分之二和整首时各得 1 颗星。只保留每首的最佳星数，速度不影响评分。</p>'+(earned.length?rows(earned):'<p class="hint">还没有星星，先选一首曲子试试吧。</p>'+button('close','返回曲库','pix wide')));break}
 case 'close':close(st);break;
 case 'import':importer=st;$('#file').click();break;
 case 'song':st.offset=st.root.scrollTop;start(st,s);break;
 case 'nextSong':start(st,s);break;
 case 'pause':running?.pause();break;
 case 'resume':running?.resume();break;
 case 'retry':start(st,st.selected);break;
 case 'home':if(running?.st===st)running.destroy();else{close(st);render(st)}break;
 }
}
function mount(){
 running?.destroy();
 const [theme,scheme]=location.hash.slice(1).split('-');
 if(scenes.includes(theme))prefs.theme=theme;
 if(['light','dark','auto'].includes(scheme))prefs.mode=scheme;
 const stage=$('#stage');stage.innerHTML='<div class="device"><div class="screen"></div></div>';
 const st=session;
 const root=st.root=stage.querySelector('.screen');
 root.addEventListener('click',e=>{
  const btn=e.target.closest('button');
  if(btn)action(st,btn.dataset.act);
  else if(e.target.dataset.dismiss==='true')close(st);
 });
 render(st)
}
addEventListener('hashchange',mount);
systemDark.addEventListener('change',()=>{if(prefs.mode==='auto'&&!running)changeLook(session)});
addEventListener('storage',e=>{if(e.key==='isle_stars'){records=bestStars();if(!session.root.querySelector('.field,.shade'))render(session)}});

