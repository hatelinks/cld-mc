"""waterscan.py <мир> <cx> <cz> <r> [minY]: вода над морем в квадрате чанков: источники, висящие над воздухом, и края, с которых вода прольётся."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from regionlib import chunk, unpack

W, CX, CZ, R = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4])
MINY = int(sys.argv[5]) if len(sys.argv) > 5 else 64
cache = {}

def section(cx, cz, sy):
    k = (cx, cz)
    if k not in cache:
        c = chunk(W, cx, cz)
        cache[k] = {s['Y']: s for s in c.get('sections', [])} if c else None
    secs = cache[k]
    if secs is None: return None
    key = (cx, cz, sy)
    if key not in cache:
        s = secs.get(sy, {}).get('block_states')
        cache[key] = unpack(s) if s else None
    return cache[key]

def block(x, y, z):
    s = section(x >> 4, z >> 4, y >> 4)
    if s is None: return None
    return s[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)]

AIR = ("'minecraft:air'", "'minecraft:cave_air'")
def isair(b): return b is not None and any(a in b for a in AIR)
def issrc(b): return b is not None and "'minecraft:water'" in b and "'level': '0'" in b

src = hang = edge = 0
cols = set(); hangs = []
for cx in range(CX - R, CX + R + 1):
    for cz in range(CZ - R, CZ + R + 1):
        if section(cx, cz, 0) is None and cache.get((cx, cz)) is None: continue
        secs = cache[(cx, cz)]
        for sy, sec in secs.items():
            if sy * 16 + 15 < MINY: continue
            pal = sec.get('block_states', {}).get('palette', [])
            if not any("'minecraft:water'" in repr(p) for p in pal): continue
            arr = section(cx, cz, sy)
            for i, b in enumerate(arr):
                if not issrc(b): continue
                y = sy * 16 + i // 256
                if y < MINY: continue
                x = cx * 16 + i % 16; z = cz * 16 + (i // 16) % 16
                src += 1; cols.add((x, z))
                if isair(block(x, y - 1, z)): hang += 1; hangs.append((x, y, z))
                for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if isair(block(x + dx, y, z + dz)): edge += 1; break
print('источников выше %d: %d, столбцов %d, висят над воздухом %d, с краем в воздух %d' % (MINY, src, len(cols), hang, edge))
for h in hangs[:15]: print('  висит', h)
