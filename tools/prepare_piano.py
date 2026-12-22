"""Optional rebuild of the bundled piano bank. Run from the project root."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import subprocess

import numpy as np
from scipy.signal import resample_poly
import soundfile as sf

cache = Path("build/salamander")
cache.mkdir(parents=True, exist_ok=True)
assets = Path("app/src/main/assets")
assets.mkdir(parents=True, exist_ok=True)

def sample(pitch):
    key = {9:"A", 0:"C", 3:"Ds", 6:"Fs"}[pitch % 12] + str(pitch // 12 - 1)
    path = cache / (key + ".mp3")
    if not path.exists():
        subprocess.run(["curl.exe", "-fsSL", "--max-time", "35", "--retry", "3",
                        "https://tonejs.github.io/audio/salamander/" + path.name,
                        "-o", str(path)], check=True)
    audio, rate = sf.read(path, always_2d=True)
    mono = resample_poly(audio[:,0], 24000, rate) # left microphone
    peak = max(abs(mono))
    start = max(0, int(np.argmax(abs(mono) > peak * 0.007)) - 24)
    pcm = np.zeros(8 * 24000)
    clip = mono[start:start + pcm.size]
    # Keep the original hammer attack, gently lift the quieter upper-register tails.
    t = np.arange(len(clip)) / 24000
    lift = 1 + np.clip((pitch - 43) / 30, 0, 1) * .70 * (1 - np.exp(-t / .46))
    pcm[:len(clip)] = np.clip(clip / peak * .88 * lift, -.98, .98)
    fade = min(14400, len(clip))
    pcm[len(clip)-fade:len(clip)] *= np.linspace(1.,0.,fade)
    print(key, start, round(peak, 3), flush=True)
    return np.rint(pcm * 32767).astype("<i2").tobytes()

with ThreadPoolExecutor(5) as pool:
    data = b"".join(pool.map(sample, range(21, 109, 3)))
(assets / "piano.pcm").write_bytes(data)
