// One note buffer per pitch. Hammer transient, decaying partials and slight detuning.
let audio,output;
const tones=new Map(),voices=new Set();
function unlock(){
 try{
  if(!audio){
   audio=new (window.AudioContext||window.webkitAudioContext)({latencyHint:'interactive'});
   output=audio.createGain();output.connect(audio.destination);
  }
  if(audio.state!=='running')audio.resume().catch(()=>{});
 }catch{return false}
 return true;
}
function sample(p){
 if(tones.has(p))return tones.get(p);
 const hz=440*Math.pow(2,(p-69)/12),rate=audio.sampleRate;
 const f=audio.createBuffer(1,Math.round(rate*2.3),rate),a=f.getChannelData(0);
 for(const [partial,gain,fall] of [[1,.52,1.8],[1.0014,.16,2.3],[2.001,.21,3.6],[3.002,.12,4.7],[4.005,.054,5.7],[6.009,.045,8],[9.03,.019,13]]){
  if(hz*partial>rate*.47)continue;
  let m=gain;const decay=Math.exp(-fall*Math.max(.68,Math.pow(hz/440,.32))/rate),step=2*Math.PI*hz*partial/rate;
  for(let i=0;i<a.length;i++){a[i]+=m*Math.sin(i*step);m*=decay}
 }
 for(let i=0;i<a.length;i++)a[i]=(a[i]+.024*(Math.random()*2-1)*Math.exp(-i/(rate*.009)))*Math.min(1,i/(rate*.003),(a.length-i)/(rate*.07));
 tones.set(p,f);return f
}
function sound(note){
 if(volume===0||!unlock())return;
 const samples=note.n.map(sample);
 const now=audio.currentTime;
 output.gain.value=volume/100*.57;
 samples.forEach((buf,i)=>{
  if(voices.size>=32){const first=voices.values().next().value;voices.delete(first);first.stop()}
  const src=audio.createBufferSource(),g=audio.createGain();
  const gain=(note.vel?Math.sqrt(note.vel[i]/105):.88)/Math.sqrt(samples.length),hold=Math.min(1.7,Math.max(.10,(note.dur?.[i]??450)/1000/speed));
  src.buffer=buf;src.connect(g);g.connect(output);
  g.gain.setValueAtTime(gain,now);g.gain.setValueAtTime(gain,now+hold);g.gain.exponentialRampToValueAtTime(.0001,now+hold+.52);
  src.onended=()=>{voices.delete(src);src.disconnect();g.disconnect()};
  voices.add(src);src.start(now);src.stop(now+hold+.54);
 })
}
function stopSound(){voices.forEach(s=>s.stop());voices.clear()}
// Award stars at the first completed block at or after each third.
function starsForProgress(completed,total){
 return total>0?Math.min(3,Math.floor(completed*3/total)):0;
}
function chart(song){
 const result=[];
 let y=0,prev=-1,seed=317;
 for(const c of song.id)seed=(Math.imul(seed,33)+c.charCodeAt(0))>>>0;
 for(const [i,n] of song.notes.entries()){
  seed=(Math.imul(seed,1664525)+1013904223)>>>0;
  let lane=i?Math.floor(seed/4294967296*3):1;
  if(lane>=prev&&prev>=0)lane++;
  let len=Math.max(176,Math.min(810,(song.notes[i+1]?.t??(n.t+325))-n.t));
  result.push({lane,y,len,n});y+=len;prev=lane
 }
 return result;
}
function start(st,song){
 running?.destroy();st.selected=song;close(st);st.root.scrollTop=0;
 const root=st.root,blocks=chart(song),totalBlocks=blocks.length;
 root.innerHTML='<div class="field"><canvas aria-label="四轨演奏区"></canvas><div class="hud">'+button('pause',icon('pause'),'pix flat','暂停')+'<div class="meta"><h3 class="ellipsis">'+esc(song.title)+'</h3><small>0 / '+totalBlocks+'</small></div>'+starRow(0)+'<div class="meter"></div></div></div>';
 const canvas=root.querySelector('canvas'),ctx=canvas.getContext('2d',{alpha:false});
 if(!unlock())toast(st,'当前浏览器不支持音频，请换用 Chrome');
 const bg=new Image();bg.src=art[landscape(st.theme)];
 const dark=darkMode(),css=getComputedStyle(root),bright=css.getPropertyValue('--hot').trim(),mist=css.getPropertyValue('--mist').trim();
 let fixed,W,H,cap,base,pxPerMs,raf,played=0,won=0,elapsed=0,anchor=0,mode='ready',beforePause,flash=null;
 const drawBox=(x,y,w,h,c)=>{ctx.fillStyle=c;ctx.fillRect(Math.round(x),Math.round(y),Math.round(w),Math.round(h))};
 function label(s,x,y,size,c){ctx.fillStyle=c;ctx.font=size+'px Pixel, sans-serif';ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText(s,x,y)}
 function time(now){return mode==='play'?elapsed+(now-anchor)*speed:elapsed}
 function size(){
  W=canvas.width=208;H=canvas.height=Math.round(208*canvas.clientHeight/canvas.clientWidth);
  cap=Math.round(root.querySelector('.hud').offsetHeight*W/canvas.clientWidth)+3;
  const h=H-cap;base=H-Math.round(.128*h);
  pxPerMs=h/1670;
  fixed=document.createElement('canvas');fixed.width=W;fixed.height=H;
  const a=fixed.getContext('2d');
  a.imageSmoothingEnabled=false;
  a.fillStyle=mist;a.fillRect(0,0,W,H);
  if(bg.naturalWidth){
   a.globalAlpha=dark?.52:.35;a.drawImage(bg,0,H-208,208,208);
   const g=a.createLinearGradient(0,H-208,0,H-115);g.addColorStop(0,mist);g.addColorStop(1,mist+'00');
   a.globalAlpha=1;a.fillStyle=g;a.fillRect(0,H-208,208,98)
  }
  for(let k=0;k<4;k++){
   a.fillStyle=dark?'#aeb5ff1d':'#ffffff50';a.fillRect(k*52,0,51,H);
   a.fillStyle=dark?'#b99ae460':'#5b688f40';a.fillRect(k*52+51,0,1,H)
  }
  draw(performance.now())
 }
 function tile(b,top,y,first){
  const x=b.lane*52+1,w=50,h=y-top-1;
  const edge=dark?bright:'#141934',body=dark?'#100c23':'#17223e';
  drawBox(x+2,top,w-4,h,edge);drawBox(x,top+2,w,h-4,edge);
  drawBox(x+1,top+2,w-2,h-4,body);drawBox(x+2,top+1,w-4,h-2,body);
  drawBox(x+2,top+2,w-4,2,dark?'#6952ad':'#445373');
  drawBox(x+2,top+4,2,h-9,dark?'#342764':'#263354');
  drawBox(x+2,y-6,w-4,3,first?bright:(dark?'#473386':'#091127'));
  if(first){
   const center=Math.round((y+top)/2);
   if(mode==='ready'){
    label('开始',x+25,center+8,12,bright);
    for(let i=0;i<5;i++){drawBox(x+22+i,center-14+i,2,11-i*2,bright)}
   }else{
    for(let j=-2;j<=2;j++)drawBox(x+24+4*j,center-6+2*Math.abs(j),2,12-4*Math.abs(j),bright);
   }
  }
 }
 function bounds(b,t){
  let bottom=Math.round(base-(b.y-t)*pxPerMs);
  return [Math.round(base-(b.y+b.len-t)*pxPerMs),bottom]
 }
 function draw(now){
  if(!fixed)return;
  const t=time(now);
  ctx.drawImage(fixed,0,0);
  for(let k=played;k<totalBlocks;k++){
   const b=blocks[k],[top,y]=bounds(b,t);
   if(y<cap-6)break;
   tile(b,top,y,k===played)
  }
  if(mode==='ready')label('点击黑块开始',104,H-18,12,dark?'#fff7ff':'#1a2842');
  if(flash){
   const diff=(now-flash.t)/225;
   if(diff<1&&diff>=0){
    ctx.globalAlpha=1-diff;
    drawBox(flash.x+1,flash.y-13,50,26,bright);
    for(let j=0;j<12;j++){
     let a=j*2.4;drawBox(flash.x+25+Math.cos(a)*(16+20*diff),flash.y+Math.sin(a)*(12+18*diff)-diff*12,3,3,j%2?bright:'#fff')
    }
    ctx.globalAlpha=1
   }else flash=null
  }
 }
 function tick(now){
  if(mode!=='play')return;
  if(bounds(blocks[played],time(now))[0]>=H){finish('漏掉黑块');return}
  draw(now);raf=requestAnimationFrame(tick)
 }
 function hit(e){
  if(!['ready','play'].includes(mode))return;
  e.preventDefault();
  const r=canvas.getBoundingClientRect(),x=(e.clientX-r.left)/r.width*W,y=(e.clientY-r.top)/r.height*H;
  if(y<cap)return;
  const now=performance.now(),b=blocks[played],t=time(now),[top,bottom]=bounds(b,t);
  if(bounds(b,t)[0]>=H){finish('漏掉黑块');return}
  if(Math.floor(x/52)!==b.lane||y<top-3||y>bottom+3){
   if(mode==='ready'){toast(st,'请先点亮标有「开始」的黑块');return}
   finish('点错琴块');return
  }
  if(mode==='ready'){mode='play';anchor=now;raf=requestAnimationFrame(tick)}
  sound(b.n);
  flash=prefs.spark?{x:b.lane*52,y,t:now}:null;played++;
  root.querySelector('.meta small').textContent=played+' / '+totalBlocks;
  root.querySelector('.meter').style.width=(100*played/totalBlocks)+'%';
  const n=starsForProgress(played,totalBlocks);
  if(n>won){
   won=n;root.querySelector('.hud .stars').outerHTML=starRow(n);
   if((records[song.id]||0)<n){
    records[song.id]=n;write('stars',records);

   }
  }
  if(played===totalBlocks){finish('演奏完成');return}
  draw(now)
 }
 function sheet(title,paused){
  const album=st.view==='albums'&&groups().find(g=>g.id===st.album);
  const list=album?songsOf(album):[];
  const k=list.indexOf(song);
  const next=k<0?null:list[k+1];
  const forward=next&&won===3?button('nextSong:'+next.id,icon('play')+'下一首','pix primary wide'):'';
  dialog(st,'<div class="finish"><h2>'+title+'</h2><p class="hint ellipsis">'+esc(song.title)+'</p>'+starRow(won)+'<p class="score">'+played+' / '+totalBlocks+'</p>'+forward+(paused?button('resume',icon('play')+'继续演奏','pix primary wide'):'')+button('retry','重新开始','pix wide')+button('home','返回曲库','pix wide')+'</div>',false)
 }
 function finish(title){mode='over';cancelAnimationFrame(raf);sheet(title,false)}
 function pause(){
  if(mode!=='play'&&mode!=='ready')return;
  elapsed=time(performance.now());beforePause=mode;mode='paused';cancelAnimationFrame(raf);stopSound();sheet('已暂停',true)
 }
 function resume(){close(st);mode=beforePause;anchor=performance.now();if(mode==='play')raf=requestAnimationFrame(tick)}
 function destroy(){
  mode='gone';cancelAnimationFrame(raf);stopSound();watch.disconnect();bg.onload=null;running=null;
  close(st);render(st,true)
 }
 running={pause,resume,destroy,st};
 canvas.addEventListener('pointerdown',hit);
 const watch=new ResizeObserver(size);watch.observe(canvas);bg.onload=size;size();
}
document.addEventListener('visibilitychange',()=>{if(document.hidden)running?.pause()});
addEventListener('blur',()=>running?.pause());


