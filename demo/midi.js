// Standard MIDI files: type 0/1 with a PPQ clock. Merge all non-drum tracks.
function parseSMF(buffer) {
 const bytes=new Uint8Array(buffer),v=new DataView(buffer);
 let p=0,end=bytes.length;
 const fail=msg=>{throw new Error(msg||'文件不完整或 MIDI 格式有误')};
 function take(n){if(n<0||p+n>end)fail();p+=n;return p-n}
 const u8=()=>bytes[take(1)],u16=()=>v.getUint16(take(2)),u32=()=>v.getUint32(take(4));
 function variable(){let x=0;for(let i=0;i<4;i++){let b=u8();x=x*128+(b&127);if(b<128)return x}fail()}
 if(u32()!==0x4d546864)fail('请选择标准 MIDI 文件（.mid 或 .midi）');
 let len=u32();
 if(len<6)fail();
 const kind=u16(),count=u16(),ppq=u16();
 if(kind>1)fail('暂支持 MIDI 0 型和 1 型文件');
 if(!ppq||ppq&0x8000)fail('暂支持以节拍计时的 MIDI 文件');
 take(len-6);
 const events=[];
 for(let track=0;track<count;track++){
  if(u32()!==0x4d54726b)fail();
  len=u32();if(p+len>bytes.length)fail();
  end=p+len;
  let tick=0,status=0;
  while(p<end){
   tick+=variable();
   let b=u8();
   if(b<128){if(!status)fail();p--;b=status}
   else status=b<240?b:0;
   if(b===255){
    const meta=u8(),n=variable();
    if(meta===81&&n===3){
     const us=u8()*65536+u16();
     if(us)events.push({tick,us});
    }else take(n);
    if(meta===47)break;
   }else if(b===240||b===247)take(variable());
   else if(b>=240)fail();
   else{
    const type=b>>4,ch=b&15;
    const pitch=u8(),vel=type===12||type===13?0:u8();
    if(pitch>127||vel>127)fail();
    if(ch!==9&&(type===9||type===8))events.push({tick,pitch,vel:type===9?vel:0,key:(track*16+ch)*128+pitch});
   }
   if(events.length>600000)fail('本次谱面太长，请先截取一段 MIDI');
  }
  p=end;end=bytes.length;
 }
 events.sort((a,b)=>a.tick-b.tick);
 const groups=[],active=new Map();
 let last=0,us=500000,ms=0,origin=0,tempo=120;
 for(const e of events){
  ms+=(e.tick-last)*us/ppq/1000;last=e.tick;
  if(e.us){us=e.us;continue}
  if(!e.vel){
   const on=active.get(e.key);if(on)on.dur=ms-on.ms;
   active.delete(e.key);continue
  }
  if(!groups.length){origin=ms;tempo=Math.round(60000000/us)}
  let g=groups[groups.length-1];
  // One tile triggers the entire chord. Merge very fast runs for two-thumb play.
  if(!g||ms-origin-g.t>=125){
   g={t:ms-origin,notes:[]};groups.push(g);
  }
  const note={pitch:e.pitch,vel:e.vel,dur:360,ms};
  g.notes.push(note);active.set(e.key,note);
 }
 if(!groups.length)fail('没有找到可演奏的旋律音符，请选用带有非鼓组音轨的 MIDI');
 return {bpm:tempo,notes:groups.map(g=>{
  const distinct=new Map();
  g.notes.sort((a,b)=>b.pitch-a.pitch).forEach(n=>{if(!distinct.has(n.pitch))distinct.set(n.pitch,n)});
  const top=[...distinct.values()].slice(0,8);
  if(distinct.size>8)top[7]=[...distinct.values()].pop();
  return {t:g.t,n:top.map(x=>x.pitch),dur:top.map(x=>x.dur),vel:top.map(x=>x.vel)}
 })};
}
function idFor(data){
 let h=2166136261;
 for(const byte of new Uint8Array(data))h=Math.imul(h^byte,16777619);
 return 'mid'+data.byteLength+'_'+(h>>>0);
}
$('#file').onchange=async e=>{
 const f=e.target.files[0],st=importer;
 e.target.value='';
 if(!st?.root||!f)return;
 try{
  if(f.size>16000000)throw new Error('Demo 暂支持 16 MB 以内的 MIDI 文件');
  const buf=await f.arrayBuffer(),id=idFor(buf);
  let song=tracks.find(s=>s.id===id);
  if(!song){
   song={...parseSMF(buf),id,title:f.name.replace(/\.midi?$/i,'')||'本地曲目',artist:'本地 MIDI',cover:8};
   tracks.splice(1,0,song);
  }
  if(!st.root)return;
  st.selected=song;if(st.view==='albums')st.album='local';
  render(st);
  const title=esc(song.title);
  dialog(st,headline('谱面已生成')+'<div class="finish"><h2 class="ellipsis" style="display:block">'+title+'</h2><p class="score">'+song.notes.length+' 个琴块</p><p class="hint">'+song.bpm+' BPM · 四轨 · 和弦合并</p></div>'+button('song:'+id,icon('play')+'开始演奏','pix primary wide')+button('home','返回曲库','pix wide'));
 }catch(err){toast(st,err.message||'读取失败，请换一个文件重试')}
};

