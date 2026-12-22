"""Reconstruct local pulse from Piano Echoes onset times. Originals stay untouched."""
from pathlib import Path
import numpy as np
from scipy.signal import fftconvolve, correlate, correlation_lags
from scipy.ndimage import gaussian_filter1d
from scipy.fft import rfft
import mido
import soundfile as sf
import subprocess, re, hashlib
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor

root=Path("app/src/main/assets/echoes")
library={}
for line in (root/"index.tsv").read_text('utf8').splitlines():
    a,n,fp,title,work=line.split('\t')
    if fp not in library:library[fp]=(int(a),n,title)
grid=np.arange(48,198.01,.25)
sr=200
def onsets(src):
    chords=[]
    total=0.
    for msg in src:
        total+=msg.time
        if msg.type!='note_on' or msg.velocity==0 or msg.channel==9:continue
        if not chords or total-chords[-1][0]>.044: chords.append([total,0,0,127])
        c=chords[-1]; c[1]+=1; c[2]=max(c[2],msg.velocity); c[3]=min(c[3],msg.note)
    t,n,v,p=np.asarray(chords).T
    weight=(.55+.45*v/np.median(v))*(1+.33*np.minimum(n-1,4)+.48*(p<52))
    x=np.zeros(round(total*sr)+10)
    x[np.round(t*sr).astype(int)]=weight
    x=gaussian_filter1d(x,3.8)
    return t,weight,x,total
def evidence(x,total):
    centers=np.arange(5,max(6,total-2),4)
    rows=[]
    for center in centers:
        a=x[max(0,round((center-7)*sr)):round((center+7)*sr)]
        if len(a)<sr*3 or not np.any(a):
            rows.append(np.zeros(len(grid)));continue
        corr=fftconvolve(a,a[::-1],mode='full')[len(a)-1:]
        corr/=max(corr[0],.000001)
        lag=np.arange(len(corr))
        # Compare one-beat lags, repeated lags and supporting subdivisions.
        d=60*sr/grid
        def ac(r):
            return np.interp(d*r,lag,corr,right=0)
        rows.append((ac(1)+.83*ac(2)+.55*ac(3)+.36*ac(4)+.27*ac(.5)+.18*ac(1.5))/3.19)
    return centers,np.array(rows)

def key(name):
    return re.sub(r'[\W_]+','',name.split('（')[0].split(' (')[0]).lower()

def read_envelope(path):
    raw=subprocess.check_output(['ffmpeg','-loglevel','error','-i',str(path),'-vn','-ar','12000','-ac','1','-f','f32le','-'])
    audio=np.frombuffer(raw,'<f4')
    win=np.hanning(768).astype('f')
    frames=np.lib.stride_tricks.sliding_window_view(audio,len(win))[::60]
    outputs=[]
    for j in range(0,len(frames),3000):
        mag=np.abs(rfft(frames[max(j-3,0):j+3000]*win,axis=-1))[:,2:310]
        a=np.log1p(12*mag)
        flux=np.maximum(a[3:]-a[:-3],0)
        outputs.append(np.column_stack((flux[:,:28].mean(axis=1),flux[:,28:].mean(axis=1))))
    v=np.concatenate(outputs)
    v/=np.maximum(np.percentile(v,97,axis=0),.001)
    env=.37*v[:,0]+.63*v[:,1]
    env=np.maximum(0,env-gaussian_filter1d(env,10)*.82)
    # Centre of STFT frame plus three frames of history.
    return np.pad(gaussian_filter1d(np.minimum(env,4),2.3),(9,0))

def align(env,notes):
    z=correlate(env-env.mean(),notes-notes.mean(),mode='full',method='fft')
    lags=correlation_lags(len(env),len(notes))
    norm=np.linalg.norm(env-env.mean())*np.linalg.norm(notes-notes.mean())
    z[np.abs(lags)>sr*10]=0
    j=z.argmax()
    return int(lags[j]),float(z[j]/norm)

def pair_audio(library,data,folder):
    cache=Path('build/beat-audio')
    cache.mkdir(parents=True,exist_ok=True)
    by_name=defaultdict(list)
    files=list(folder.glob('*Piano*Ver.*mp3'))
    for src in files:
        base=key(src.name)
        if not any(key(info[2])==base for info in library.values()):continue
        by_name[base].append((sf.info(src).duration,src))
    job={}
    for fp,(_,_,title) in library.items():
        total=data[fp[:6]]['total']
        possible=[(abs(seconds-total),path) for seconds,path in by_name[key(title)] if abs(seconds-total)<12]
        if not possible:
            print('not found',title,fp[:6]);continue
        job[fp[:6]]=[path for _,path in possible]
    def get(path):
        # A re-export of an MP3 can keep the filename but change the timing.
        info=path.stat()
        identity=f'{path.resolve()}:{info.st_size}:{info.st_mtime_ns}'
        dest=cache/(hashlib.sha256(identity.encode()).hexdigest()[:20]+'.npy')
        if not dest.exists():np.save(dest,read_envelope(path))
        return np.load(dest)
    unique=sorted({path for paths in job.values() for path in paths})
    with ThreadPoolExecutor(4) as pool:
        envs=dict(zip(unique,pool.map(get,unique)))
    result={}
    for k,paths in job.items():
        x=data[k]['x']
        path=max(paths,key=lambda p:align(envs[p],x)[1])
        env=envs[path]
        lag,score=align(env,x)
        if score < .65: raise ValueError(f'Weak audio match for {k}: {score}')
        # Compare local timing throughout the performance, not merely its duration.
        shifts=[]
        for i in range(0,len(x)-sr*5,sr*10):
            a=max(0,i);b=min(len(x),i+sr*10)
            shift=lag+min(range(-24,25),key=lambda j:-np.dot(x[a:b],np.take(env,np.arange(a,b)+lag+j,mode='clip')))
            shifts.append(shift)
        y=np.take(env,np.arange(len(x))+lag,mode='clip')
        result[k]=dict(y=y,lag=lag,score=score,shifts=shifts)
        print(k,'%.2f'%score,lag*5,'ms',np.round(np.percentile(shifts,[10,90])*5).astype(int).tolist())
    print('matched',len(result),'files',len({hashlib.sha256(a['y'].tobytes()).hexdigest() for a in result.values()}))
    return result

# Meter choices for these specific performances. The value only selects an
# octave of the pulse (e.g. 85 vs 170). Every segment is fit from the signals.
GUIDE = {
    '07ec17':170,'ea4d8e':100,'cd5fd5':71,'befbbe':156,'d34d2a':89,'305c6d':83,
    '147c72':190,'a76129':58,'4beedd':124,'95b0fe':110,'da605d':117,'e9187d':124,
    '93c3f5':65,'5b594c':93,'422157':84,'58f575':82,'65a1d1':90,'32b440':110,
    '5e5a4c':60,'e86b74':77,'1491f8':120,'1f45af':152,'bb1d59':143,'02ca8e':118,
    'fd42cd':68,'879e54':70,'2fdc01':71,'02ca9e':146,'903687':64,'93dc35':71,
    '9e8450':80,'fd9f72':78,'ab3651':78,'73549f':80,'880b21':68,'2c99b7':63,
    '37936b':80,'7f468f':78,'3df259':78,'16af78':82,'da397e':152,'26974c':125,
    '5a5694':78,'5a914b':65,'64a477':123,'1f37f1':111,'c188c0':65,'91d224':93,
    'de4d30':84,'4d24f8':136,'3da4fb':76,'54ffd9':75,'093d68':92,'110256':94,
    'df5c76':72,'3c9026':63,'e51cef':109,
}

def fit(k,d,au):
    t,w,centers=d["t"],d["w"],d['centers']
    _,audio_ev=evidence(au['y'],d['total'])
    avg=(audio_ev+d['ev'])*.5
    guide=GUIDE[k]
    # Check sustained phase locking, including beat subdivisions, over the whole take.
    fine=guide+np.arange(-60,61)/100
    power=np.array([np.abs(np.exp(2j*np.pi*np.outer(fine*harmonic,t)/60)@w)/w.sum()
                    for harmonic in (1,2,3,4,6)])
    harmon,i=np.unravel_index(power.argmax(),power.shape)
    locked=power[harmon,i]
    # A stable beat should also have support in the recording.
    local=grid[(grid>=guide*.72)&(grid<=guide*1.41)]
    support=avg[:,(grid>=guide*.72)&(grid<=guide*1.41)]
    fit_peak=audio_ev[:,abs(grid-fine[i])<1.6].max(axis=1).mean()
    if locked>=.52 and fit_peak>.28:
        return [(0,round(float(fine[i]),1))],locked,fit_peak,'stable'
    # Fit a continuous tempo path, penalizing implausible octave switches.
    delta=np.log(local[:,None]/local[None,:])
    cost=7*delta**2+.32*abs(delta)
    evidence_scores=support-.38*np.log(local/guide)**2
    best=evidence_scores[0].copy()
    back=[]
    for step in evidence_scores[1:]:
        options=best[:,None]-cost
        back.append(options.argmax(axis=0))
        best=step+options.max(axis=0)
    j=best.argmax()
    steps=[j]
    for b in back[::-1]:
        j=b[j]
        steps.append(j)
    steps=np.array(steps[::-1])
    path=local[steps]
    quality=np.median(support[np.arange(len(steps)),steps])
    raw=gaussian_filter1d(path,.72)
    # Merge near-equal adjacent estimates rather than encoding local noise.
    blocks=[];a=0
    for i in range(1,len(raw)+1):
        if i==len(raw) or abs(raw[i]/raw[a:i].mean()-1)>.021:
            blocks.append((0 if a==0 else float(centers[a]-2),round(float(raw[a:i].mean()),1)))
            a=i
    return blocks,locked,quality,'variable' if quality>=.235 else 'weak'

def phase_fit(d,au,start,end,bpm):
    # Strong beats influence which taps survive. Never force notes to a grid.
    env=au['y'][int(start*sr):int(end*sr)]
    if not len(env):return 0,0
    period=60/bpm
    tm=np.arange(len(env))/sr
    a=np.dot(env,np.exp(2j*np.pi*tm/period))/max(.001,env.sum())
    mask=(d['t']>=start)&(d['t']<end)
    wt=d['w'][mask]**2
    b=np.dot(wt,np.exp(2j*np.pi*(d['t'][mask]-start)/period))/max(.001,wt.sum())
    v=.5*(a+b)
    return int(round((np.angle(v)/(2*np.pi)%1)*period*1000)),round(min(1.,abs(v)*4),2)

def timed_copy(source,blocks):
    # Preserve absolute seconds while replacing the transcription clock.
    # Rounding absolute (not delta) ticks prevents accumulation of rounding error.
    import io,bisect
    assert source.ticks_per_beat==960
    rates=[m.tempo for t in source.tracks for m in t if m.type=='set_tempo']
    assert rates==[500000]
    dest=mido.MidiFile(type=1,ticks_per_beat=15360)
    anchors=[]
    for sec,rate in blocks:
        if not anchors:
            tick=0
            actual=0.
        else:
            prev,origin,us=anchors[-1]
            tick=prev+round((sec-origin)*1e6*dest.ticks_per_beat/us)
            actual=origin+(tick-prev)*us/(dest.ticks_per_beat*1e6)
        anchors.append((tick,actual,round(6e7/rate)))
    offsets=[a[1] for a in anchors]
    for i,track in enumerate(source.tracks):
        items=[]
        if i==0:
            for tick,_,us in anchors:items.append((tick,mido.MetaMessage('set_tempo',tempo=us)))
        ot=0
        for msg in track:
            ot+=msg.time
            if msg.type in ('set_tempo','end_of_track'): continue
            seconds=ot/1920
            tick,origin,us=anchors[bisect.bisect_right(offsets,seconds)-1]
            pos=tick+round((seconds-origin)*1e6*dest.ticks_per_beat/us)
            items.append((pos,msg))
        def final_tick():
            origin=ot/1920
            tick,sec,us=anchors[bisect.bisect_right(offsets,origin)-1]
            return tick+round((origin-sec)*1e6*dest.ticks_per_beat/us)
        nt=mido.MidiTrack();prev=0
        for tick,msg in sorted(items,key=lambda q:q[0]):
            nt.append(msg.copy(time=tick-prev));prev=tick
        nt.append(mido.MetaMessage('end_of_track',time=max(0,final_tick()-prev)))
        dest.tracks.append(nt)
    out=io.BytesIO()
    dest.save(file=out)
    return out.getvalue()

def main():
    import argparse,zipfile
    parser=argparse.ArgumentParser()
    parser.add_argument('folder',type=Path,help='Folder containing the matching performance MP3 files')
    folder=parser.parse_args().folder
    sources={}; data={}
    for fp in library:
        src=mido.MidiFile(root/(fp+'.mid'))
        sources[fp]=src
        t,w,x,total=onsets(src);centers,ev=evidence(x,total)
        data[fp[:6]]=dict(t=t,w=w,total=total,x=x,centers=centers,ev=ev)
    audio=pair_audio(library,data,folder)
    if len(audio)!=len(library): raise ValueError('Missing reference recordings')
    lines=[]; report=[]
    Path('dist').mkdir(exist_ok=True)
    with zipfile.ZipFile('dist/PianoEchoes-tempo.zip','w',zipfile.ZIP_DEFLATED) as out:
        for fp,(album,number,title) in library.items():
            k=fp[:6];d=data[k];au=audio[k]
            blocks,lock,confidence,kind=fit(k,d,au)
            if kind=='variable' and len(blocks)==1: kind='stable'
            values=[a for s,a in blocks]
            label=('%g'%values[0]) if len(values)==1 else ('%g–%g'%(min(values),max(values)))
            if kind=='weak':label='自由 / 待核'
            title_safe=re.sub(r'[<>:"/\\|?*]','_',title)
            status={'weak':'低','stable':'稳定','variable':'分段'}[kind]
            report.append('|%s|%s|%s|%s|%.3f|%+d|'%(title,k,label,status,au['score'],au['lag']*5))
            fields=[]
            if kind!='weak':
                for i,(start,rate) in enumerate(blocks):
                    end=blocks[i+1][0] if i+1<len(blocks) else d['total']
                    phase,weight=phase_fit(d,au,start,end,rate)
                    fields.append('%d,%g,%d,%.2f'%(round(start*1000),rate,phase,weight))
                name=f'{album+1}-{number} {title_safe} ({k}).mid'
                out.writestr(name,timed_copy(sources[fp],blocks))
            lines.append('\t'.join([fp,kind]+fields))
        out.writestr('说明.txt','个人练习用。每份录音单独拟合，速度为估计值。仅包含可估计的版本，弱拍点的曲目继续用原文件。时间轴从原 MIDI 换算，保留弹奏、踏板、停顿和音高。\n'+'\n'.join(report))
    (root/'beats.tsv').write_text('\n'.join(lines)+'\n','utf8')
    Path('research/pulses-0.1.4.md').write_text(
        '# 钢琴录音拍速估计\n\n按内容指纹区分各次演奏。每首先在同名候选录音中比较起音包络，只使用相关性最高的版本。相关系数和整体偏移衡量音频匹配情况，不能代表拍速估计的可信程度。BPM 一栏为估计主拍或分段范围。二分与倍速可同时解释同一组起音。标为低的曲目不改写速度信息。\n\n'
        '| 曲名 | 指纹 | 估计 BPM | 拍点 | 匹配相关系数 | MP3 相对 MIDI 偏移（毫秒） |\n|---|---|---|---|---:|---:|\n'+'\n'.join(report)+'\n','utf8')

if __name__=='__main__':main()
