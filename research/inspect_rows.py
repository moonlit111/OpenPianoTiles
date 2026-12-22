"""Read the supplied build in memory and summarize notation, without distributing its assets."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import struct
import sys
from zipfile import ZipFile

from inspect_music import EXPECTED, PREFIX, table


def read_units(native):
    def pairs(offset):
        return {chr(code): ticks for code, ticks in
                struct.iter_unpack('<II', native[offset:offset+9*8])}

    units = pairs(0x1410f78) | pairs(0x1410de0)
    assert units['K'] == units['T'] == 32
    assert struct.unpack_from('<f', native, 0x509b7c)[0] == 32
    assert struct.unpack_from('<d', native, 0x509b90)[0] == 1.1
    assert struct.unpack_from('<f', native, 0x4fc9c0)[0] == 60
    return units


def events(line, units):
    """Accept only simple notes, rests and flat angle groups. Skip the entire
    section on unknown syntax, rather than estimating a missing duration."""
    if not line.endswith(';'):
        raise ValueError('terminator')
    tag = None
    t = 0
    out = []
    for token in line[:-1].split(','):
        prefix, sep, body = token.partition('<')
        if sep:
            if tag is not None or not prefix.isdigit():
                raise ValueError('nested')
            tag = int(prefix)
            token = body
        closes = token.endswith('>')
        item = re.fullmatch(r'[#a-gA-G0-9().\-]+\[([H-P]+)\]|([Q-Y]+)', token.removesuffix('>'))
        if not item:
            raise ValueError('notation')
        length = sum(units[c] for c in (item[1] or item[2]))
        out.append((t, length, bool(item[2]), tag, closes))
        if closes:
            if not tag:
                raise ValueError('stray bracket')
            tag = None
        t += length
    if tag is not None:
        raise ValueError('open group')
    return out


def groups(cells):
    group = []
    for offset, length, quiet, tag, closes in cells:
        group.append((offset, length, quiet))
        if not tag or closes:
            yield (group[0][0], sum(g[1] for g in group), all(g[2] for g in group), tag, len(group))
            group = []


def inspect(z):
    units = read_units(z.read('lib/arm64-v8a/libcocos2dcpp.so'))
    configs = [r for r in table(z, 'music_json') if r[1].isdigit()]
    rates = {}
    for mid, bpm, step in (r[1:4] for r in configs):
        if bpm and step and float(step) > 0:
            rates.setdefault(mid, set()).add(round(float(bpm) / float(step), 2))
    print('Mids with rates, varying rates, acceleration fields:',
          len(rates), sum(len(x) > 1 for x in rates.values()), sum(bool(r[7]) for r in configs))
    examples = {r[5]: r[1] for r in configs if r[1] in ('100303', '100153', '101188')}
    totals, skipped = Counter(), Counter()
    for name in z.namelist():
        if not name.startswith(PREFIX) or not name.endswith('.json'):
            continue
        key = name[len(PREFIX):-5]
        for section in json.loads(z.read(name).decode('utf-8-sig'))['musics']:
            try:
                line = events(section['scores'][0], units)
            except ValueError as exc:
                skipped[str(exc)] += 1
                continue
            row = float(section['baseBeats']) * 32
            assert row > 0
            gs = list(groups(line))
            totals['sections'] += 1
            for offset, length, rest, group, count in gs:
                if group == 5:
                    totals['group5'] += 1
                    totals['group5_one'] += (length == row)
                elif not group and not rest:
                    totals['ungrouped_sounding'] += 1
                    totals['shorter' if length < row else 'one' if length == row else 'longer'] += 1
            if key not in examples:
                continue
            part = section['id']
            mid = examples[key]
            second = events(section['scores'][1], units)
            print(mid, 'section', part, 'ticks/row', row, 'groups', len(gs),
                  'rest groups', sum(g[2] for g in gs), 'first/second ticks',
                  sum(g[1] for g in gs), sum(g[1] for g in second),
                  'notated spans', dict(sorted(Counter(g[1]/row for g in gs).items())))
            for n in {('100153', 1): [57], ('100153', 2): [6, 7, 131],
                      ('101188', 1): [6, 9]}.get((mid, part), []):
                t, ticks, rest, group, count = gs[n-1]
                extra = [a-t for a, duration, quiet, *_ in second if t <= a < t+ticks and not quiet]
                print('  #', n, 'start', t, 'duration', ticks, 'rest', rest, 'prefix', group,
                      'cells', count, 'other voice offsets', extra)
    print(dict(totals), 'excluded', dict(skipped))


if __name__ == '__main__':
    with Path(sys.argv[1]).open('rb') as f:
        digest = hashlib.sha256()
        for chunk in iter(lambda: f.read(1 << 20), b''):
            digest.update(chunk)
        if digest.hexdigest() != EXPECTED:
            raise SystemExit('Different APK build. Offsets do not apply.')
        f.seek(0)
        with ZipFile(f) as z:
            inspect(z)
