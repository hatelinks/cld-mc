"""cmpregion.py <world A> <world B> <cx> <cz> <r>: сравнить блоки и биомы чанков квадрата в region-файлах двух миров."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from regionlib import chunk, unpack

A, B, CX, CZ, R = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]), int(sys.argv[5])
same = diff = missing = 0; diffs = []
for x in range(CX - R, CX + R + 1):
    for z in range(CZ - R, CZ + R + 1):
        a, b = chunk(A, x, z), chunk(B, x, z)
        if a is None or b is None or a.get('Status') != b.get('Status'):
            missing += 1; diffs.append((x, z, 'нет/статус', a and a.get('Status'), b and b.get('Status'))); continue
        sa = {s['Y']: s for s in a.get('sections', [])}; sb = {s['Y']: s for s in b.get('sections', [])}
        bad = []
        for y in sorted(set(sa) | set(sb)):
            for key in ('block_states', 'biomes'):
                pa, pb = sa.get(y, {}).get(key), sb.get(y, {}).get(key)
                if pa == pb: continue
                if key == 'block_states' and pa and pb and unpack(pa) == unpack(pb): continue
                if key == 'biomes' and pa and pb and pa.get('palette') == pb.get('palette') and pa.get('data') == pb.get('data'): continue
                bad.append((y, key))
        if bad: diff += 1; diffs.append((x, z, bad[:4]))
        else: same += 1
print('совпало %d, отличается %d, нет в одном из миров %d' % (same, diff, missing))
for d in diffs[:10]: print(' ', d)
