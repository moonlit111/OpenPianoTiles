"""Refresh only the MIDI files for this personal build at a pinned upstream revision."""
import json
import hashlib
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import quote
import subprocess

source = "moonlit111/moonlit111.github.io"
rev = "7042b2c149700352fc184f966847101568f6f5f9"
base = f"https://raw.githubusercontent.com/{source}/{rev}/"
root = Path("app/src/main/assets/echoes")
root.mkdir(parents=True, exist_ok=True)
cache = Path("build/echoes")
cache.mkdir(parents=True, exist_ok=True)

def get(url, dest):
    if not dest.exists():
        subprocess.run(["curl.exe", "-fsSL", "--max-time", "35", "--retry", "3", url, "-o", str(dest)], check=True)
    return dest.read_bytes()

tree = json.loads(get(f"https://api.github.com/repos/{source}/git/trees/{rev}?recursive=1",cache / "tree.json"))
catalog = json.loads(get(base+"assets/midi/catalog.json", cache / "catalog.json"))
files = {item["path"]: item["sha"] for item in tree["tree"] if item["path"].startswith("assets/midi/") and item["path"].endswith(".mid")}
by_sha = {}
rows = []
for album_id,(album,tracks) in enumerate(catalog.items()):
    for track in tracks:
        index = track["number"]
        title = track["title"]
        path = f"assets/midi/{album}/{index} {title}.mid"
        sha = files[path]
        by_sha.setdefault(sha,path)
        rows.append((album_id,index,title,sha))
assert len(rows) == len(files) == 66 and len(by_sha) == 57

def download(item):
    sha,path = item
    data = get(base+quote(path),cache/(sha+".mid"))
    assert data.startswith(b"MThd")
    assert hashlib.sha1(f"blob {len(data)}\0".encode()+data).hexdigest()==sha
    digest = hashlib.sha256(data).hexdigest()
    (root/(digest+".mid")).write_bytes(data)
    return sha,digest

with ThreadPoolExecutor(6) as pool:
    fingerprints = dict(pool.map(download,by_sha.items()))
lines = []
for i,index,name,sha in rows:
    title,_,work = name.partition(" — ")
    lines.append("\t".join((str(i),index,fingerprints[sha],title,work)))
(root/"index.tsv").write_text("\n".join(lines)+"\n",encoding="utf-8")
print(len(rows),"positions",len(fingerprints),"unique MIDI")
