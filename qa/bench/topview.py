"""topview.py <мир> <x0> <z0> <размер> <out.png>: вид сверху на сгенерированный мир по region-файлам (вода синим, отмывка рельефа)."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from regionlib import chunk, unpack
from PIL import Image

W, X0, Z0, N, OUT = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
MINY = -128
chunks = {}

def ch(cx, cz):
    if (cx, cz) not in chunks:
        c = chunk(W, cx, cz)
        if c is None: chunks[(cx, cz)] = None
        else:
            hm = c.get('Heightmaps', {}).get('WORLD_SURFACE')
            secs = {s['Y']: s for s in c.get('sections', [])}
            chunks[(cx, cz)] = (hm, secs, {})
    return chunks[(cx, cz)]

def height(x, z):
    c = ch(x >> 4, z >> 4)
    if c is None or c[0] is None: return None
    i = (z & 15) * 16 + (x & 15)
    bits = 10; per = 64 // bits
    v = c[0][i // per] & 0xFFFFFFFFFFFFFFFF
    return ((v >> ((i % per) * bits)) & ((1 << bits) - 1)) + MINY - 1

def block(x, y, z):
    c = ch(x >> 4, z >> 4)
    if c is None: return ''
    sy = y >> 4
    if sy not in c[2]:
        s = c[1].get(sy, {}).get('block_states')
        c[2][sy] = unpack(s) if s else None
    a = c[2][sy]
    return a[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)] if a else ''

img = Image.new('RGB', (N, N))
H = {}
for z in range(Z0, Z0 + N):
    for x in range(X0, X0 + N):
        H[(x, z)] = height(x, z)
for z in range(Z0, Z0 + N):
    for x in range(X0, X0 + N):
        h = H[(x, z)]
        if h is None: continue
        b = block(x, h, z)
        hw = H.get((x - 1, z - 1)) or h
        shade = max(0.55, min(1.35, 1 + (h - hw) * 0.12))
        if "'Name': 'minecraft:water'" in b:
            d = 0
            while d < 8 and "'Name': 'minecraft:water'" in block(x, h - d - 1, z): d += 1
            flow = "'level': '0'" not in b
            col = (90, 170, 255) if flow else (40 - 3 * d, 100 - 6 * d, 220 - 8 * d)
        elif 'grass' in b or 'leaves' in b: col = (80, 150, 60) if 'grass' in b else (40, 100, 40)
        elif 'snow' in b: col = (235, 240, 245)
        elif 'sand' in b: col = (220, 205, 150)
        elif 'gravel' in b: col = (140, 135, 130)
        elif 'ice' in b: col = (170, 210, 240)
        else: col = (120, 115, 110)
        img.putpixel((x - X0, z - Z0), tuple(max(0, min(255, int(c * shade))) for c in col))
img.save(OUT)
print('ok', OUT)
