"""Render a two-hand D major study over Pachelbel's ground bass."""
from pathlib import Path
from mido import Message, MetaMessage, MidiFile, MidiTrack

score = MidiFile(ticks_per_beat=480)
lead, left = [], []


def note(part, start, key, length, velocity):
    # In sixteenths at 120 bpm. Keep the hands on separate MIDI channels.
    channel = int(part is left)
    for kind, when in [('note_on', start), ('note_off', start + length)]:
        part.append((round(when * 120), kind, Message(kind, channel=channel,
                    note=key, velocity=velocity if kind == 'note_on' else 0)))


roots = [50, 45, 47, 42, 43, 38, 43, 45]
themes = [
    [78, 76, 74, 73, 71, 69, 71, 73],
    [74, 73, 71, 69, 67, 66, 67, 69],
    [78, 81, 76, 73, 74, 78, 73, 69, 71, 74, 69, 66, 67, 71, 73, 76],
    [74, 78, 81, 76, 78, 74, 73, 78, 79, 74, 78, 69, 71, 74, 76, 73],
    [78, 76, 74, 78, 76, 73, 69, 73, 74, 73, 71, 74, 73, 69, 66, 69,
     71, 74, 79, 78, 76, 74, 73, 69, 71, 74, 78, 79, 76, 73, 69, 73],
    [74, 78, 81, 78, 76, 81, 85, 81, 83, 78, 74, 71, 73, 78, 81, 78,
     79, 83, 86, 83, 81, 78, 74, 78, 79, 78, 76, 74, 73, 76, 81, 85],
    [86, 81, 78, 81, 85, 81, 76, 73, 74, 78, 83, 81, 78, 76, 73, 69,
     71, 74, 79, 83, 81, 78, 74, 69, 71, 74, 79, 78, 76, 73, 69, 73],
    [78, 81, 76, 73, 74, 78, 73, 69, 71, 74, 69, 66, 67, 71, 73, 76],
]
for section, pitches in enumerate(themes):
    step = 64 // len(pitches)
    for i, pitch in enumerate(pitches):
        pos = section * 64 + i * step
        strength = [92, 84, 89, 83][i % 4] + (4 if section in (4, 5, 6) else 0)
        note(lead, pos, pitch, step * .97, strength)
        if section == 6 and i % 4 in (0, 2):
            note(lead, pos + 1, pitch - 12, .84, 67)
    for i, root in enumerate(roots):
        t = section * 64 + 8 * i
        third = 3 if i in (2, 3) else 4
        note(left, t, root, 7.85, 70)
        if section < 2:
            note(left, t + 4, root + 7, 3.85, 57)
            if section == 1:
                note(left, t + 2, root + 12, 1.9, 54)
                note(left, t + 6, root + 12 + third, 1.9, 56)
        else:
            for j, semitones in enumerate([7, 12, 12 + third]):
                note(left, t + 2 + j*2, root + semitones, 1.92, [53, 61, 55][j])

for pitch in (38, 45, 50, 66, 69, 74):
    note(left if pitch < 60 else lead, 512, pitch, 16, 70 if pitch < 74 else 87)
for part in (lead, left):
    track = MidiTrack()
    score.tracks.append(track)
    if part is lead:
        track.append(MetaMessage('set_tempo', tempo=500000))
    last = 0
    for tick, _, msg in sorted(part, key=lambda event: event[:2]):
        track.append(msg.copy(time=tick - last))
        last = tick
score.save(Path(__file__).resolve().parents[1] / 'app/src/main/assets/songs/canon.mid')
