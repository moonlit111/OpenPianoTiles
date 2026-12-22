"""Read-only local census for the supplied znmod 26.02.15 sample.

No APK execution, extraction, network calls or dependencies outside the stdlib.
Only aggregate facts and the path-independent file fingerprint are reported.
"""
import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import io
import json
from pathlib import Path
import re
import struct
from zipfile import ZipFile


EXPECTED = '0f3721beeb3be39d883be70d31c2c0f7663682dc1b2742eb73a397ff9834003e'
PREFIX = 'assets/res/song/'


def table(z, name):
    blob = z.read('assets/res/DB/' + name + '.csv')
    try:
        text = blob.decode('utf-8-sig')
    except UnicodeDecodeError:
        text = blob.decode('gb18030')
    return [row for row in csv.reader(io.StringIO(text)) if row and row[0].isdigit()]


def sample_bank(blob):
    assert blob[:4] == b'FSB5'
    version, count, header, size = struct.unpack_from('<4I', blob, 4)
    assert version == 1
    names = blob[60+header:60+header+size]
    labels = [names[offset:].split(b'\0', 1)[0] for offset in struct.unpack_from('<%dI' % count, names)]
    return {'samples': count, 'unique_labels': len(set(labels)),
            'pitch_labels': sum(bool(re.fullmatch(rb'#?[a-gA-G](?:-?\d+)?', n)) for n in labels)}


def scan(z):
    native = z.read('lib/arm64-v8a/libcocos2dcpp.so')
    # These two read-only data ranges coincide with file offsets for this build.
    def duration_table(offset):
        return {chr(k): v for k, v in struct.iter_unpack('<II', native[offset:offset+9*8])}
    note = duration_table(0x1410f78)
    rest = duration_table(0x1410de0)
    assert note['K'] == rest['T'] == 32
    assert struct.unpack_from('<ff', native, 0x532a5c) == (60.0, 32.0)
    assert struct.unpack_from('<dff', native, 0x54a048) == (60.0, 360.0, 100.0)
    units = {**note, **rest}

    def ticks(s):
        # A diagnostic sum, not a simulator of group, ornament or gameplay semantics.
        return sum(count*units.get(symbol, 0) for symbol, count in Counter(s).items())

    level = [r for r in table(z, 'level') if r[1].isdigit()]
    music = [r for r in table(z, 'music_json') if r[1].isdigit()]
    albums = table(z, 'Album')
    ids = {r[1] for r in level}
    assert ids == {r[1] for r in music}
    by_id = defaultdict(list)
    first = {}
    complete = matched = 0
    for r in music:
        by_id[r[1]].append(r)
        first.setdefault(r[5], r)
        if all(r[2:5]) and float(r[3]) > 0:
            complete += 1
            matched += abs(float(r[2])/float(r[3])-float(r[4])) < .01
    refs = Counter(x for r in albums for x in r[2].split('|') if x)
    songs = {f[len(PREFIX):-5]: f for f in z.namelist() if f.startswith(PREFIX) and f.endswith('.json')}
    matched_files = first.keys() & songs.keys()
    parts, voices, group_files, chords = Counter(), Counter(), Counter(), set()
    base_diff = spans = explicit_bpm = auditions = 0
    fields = set()
    for key, entry in songs.items():
        data = json.loads(z.read(entry).decode('utf-8-sig'))
        if key in first and first[key][2]:
            base_diff += float(first[key][2]) != data['baseBpm']
        auditions += 'audition' in data
        sections = data['musics']
        parts[len(sections)] += 1
        groups = set()
        for section in sections:
            fields.update(section)
            explicit_bpm += 'bpm' in section
            lines = section['scores']
            voices[len(lines)] += 1
            if len(lines) == 2:
                spans += ticks(lines[0]) == ticks(lines[1])
            if re.search(r'\([^()]*\.[^()]*\)', lines[0]):
                chords.add(key)
            groups.update(re.findall(r'(\d+)<', lines[0]))
        group_files.update(groups)
    single = {r[1] for r in level if r[15] == '1'}
    single_chords = sum(any(row[5] in chords for row in by_id[mid]) for mid in single)
    return {
        'sha256': EXPECTED,
        'song_table': {
            'numeric_mid': len(ids), 'config_rows': len(music),
            'rows_per_mid_histogram': Counter(map(len, by_id.values())),
            'config_distinct_filenames': len(first), 'matches_by_exact_filename': len(matched_files),
            'unmatched_config_names': len(first)-len(matched_files),
            'json_not_matched_by_filename': len(songs)-len(matched_files),
            'mids_with_at_least_one_exact_match': sum(any(row[5] in songs for row in rows) for rows in by_id.values()),
            'mids_with_multiple_bpm_values': sum(len({row[2] for row in rows}) > 1 for rows in by_id.values()),
            'config_rows_with_acceleration': sum(bool(row[7]) for row in music),
            'speed_fields_complete': complete, 'ratio_agrees_with_bpm_over_unit_within_0.01': matched,
            'first_config_bpm_differs_from_file': base_diff,
            'playmark_histogram': Counter(r[15] or 'blank' for r in level),
            'single_mark_mids_with_dot_chords_in_first_voice': single_chords
        },
        'albums': {'rows': len(albums), 'list_entries': sum(refs.values()), 'distinct_ids': len(refs),
                   'unknown_ids': len(refs.keys()-ids),
                   'in_multiple_albums': sum(sum(mid in r[2].split('|') for r in albums)>1 for mid in refs)},
        'music': {
            'files': len(songs), 'sections': sum(voices.values()), 'section_count_histogram': parts,
            'voice_count_histogram': voices, 'section_fields': sorted(fields),
            'sections_with_explicit_bpm': explicit_bpm, 'files_with_audition': auditions,
            'files_with_dot_chords_in_first_voice': len(chords),
            'group_prefix_files_in_first_voice': group_files,
            'note_units': note, 'rest_units': rest,
            'equal_raw_duration_pairs': spans, 'unequal_raw_duration_pairs': voices[2]-spans,
            'midi_files': sum(f.lower().endswith(('.mid', '.midi')) for f in z.namelist())},
        'banks': {name:sample_bank(z.read('assets/res/fsb/'+name+'.fsb')) for name in ('piano','bass','bass2','drum')}
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    args = parser.parse_args()
    sha = hashlib.sha256()
    with args.apk.open('rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            sha.update(chunk)
        if sha.hexdigest() != EXPECTED:
            parser.error('This check uses offsets from the supplied build. File fingerprint differs.')
        f.seek(0)
        with ZipFile(f) as z:
            print(json.dumps(scan(z), ensure_ascii=False, indent=2, sort_keys=True))


if __name__ == '__main__':
    main()

