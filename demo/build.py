from pathlib import Path
from base64 import b64encode
import json, os
os.chdir(Path(__file__).parent)
def b64(p):return b64encode(p.read_bytes()).decode()
art={p.stem:'data:image/png;base64,'+b64(p) for p in Path('art').glob('*.png')}
license='\n'.join(p.read_text(encoding='utf-8') for p in Path('font').rglob('*.txt'))
src=Path('index.html').read_text(encoding='utf-8')
scripts='\n'.join(Path(p+'.js').read_text(encoding='utf-8') for p in ('ui','midi','game'))+'\nmount();'
src=src.replace('NEW_STYLES',Path('theme.css').read_text('utf8')).replace('FONT_HERE',b64(Path('font/fusion.woff2'))).replace('FONT_LICENSE',license.replace('--','- -')).replace('IMAGE_DATA',json.dumps(art)).replace('SCRIPT_HERE',scripts)
Path('../Piano-Isle.html').write_text(src,encoding='utf-8')

