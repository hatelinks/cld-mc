"""cityview.py <мир> <x центра> <z центра> <размер> <out.png> [масштаб]: вид сверху на поселение по region-файлам.
Работает и в ванильном мире, и в tcw: высота берётся из размера карты высот. Цвет по виду верхнего блока."""
import os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'qa', 'bench'))
from regionlib import chunk, unpack
from PIL import Image

W, CX, CZ, N, OUT = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
SCALE = int(sys.argv[6]) if len(sys.argv) > 6 else 3
X0, Z0 = CX - N // 2, CZ - N // 2
chunks = {}
NAME = re.compile(r"'Name': '([^']+)'")

def ch(cx, cz):
    if (cx, cz) not in chunks:
        c = chunk(W, cx, cz)
        if c is None or c.get('Status') != 'minecraft:full': chunks[(cx, cz)] = None
        else:
            hm = c.get('Heightmaps', {}).get('WORLD_SURFACE')
            secs = {s['Y']: s for s in c.get('sections', [])}
            # 37 чисел это 9 бит (ваниль, низ -64), иначе 10 бит (tcw, низ -128)
            bits, miny = (9, -64) if hm is not None and len(hm) == 37 else (10, -128)
            chunks[(cx, cz)] = (hm, secs, {}, bits, miny)
    return chunks[(cx, cz)]

def height(x, z):
    c = ch(x >> 4, z >> 4)
    if c is None or c[0] is None: return None
    i = (z & 15) * 16 + (x & 15)
    bits = c[3]; per = 64 // bits
    v = c[0][i // per] & 0xFFFFFFFFFFFFFFFF
    return ((v >> ((i % per) * bits)) & ((1 << bits) - 1)) + c[4] - 1

def block(x, y, z):
    c = ch(x >> 4, z >> 4)
    if c is None: return ''
    sy = y >> 4
    if sy not in c[2]:
        s = c[1].get(sy, {}).get('block_states')
        c[2][sy] = unpack(s) if s else None
    a = c[2][sy]
    if not a: return ''
    m = NAME.search(a[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)])
    return m.group(1) if m else ''

RULES = [
    ('blockhut', (255, 0, 255)), ('water', (50, 110, 220)), ('lava', (255, 120, 0)),
    ('banner', (255, 60, 60)), ('wool', (230, 70, 70)), ('lantern', (255, 240, 120)), ('torch', (255, 240, 120)),
    ('iron_bars', (60, 60, 70)), ('farmland', (120, 80, 40)), ('wheat', (220, 200, 80)), ('carrots', (240, 150, 50)),
    ('potatoes', (200, 180, 90)), ('beetroots', (170, 60, 70)), ('dirt_path', (190, 160, 100)),
    ('deepslate', (70, 70, 80)), ('stone_brick', (150, 150, 155)), ('cobble', (125, 125, 125)), ('smooth_stone', (175, 175, 175)),
    ('sandstone', (225, 210, 160)), ('brick', (160, 90, 75)), ('planks', (185, 140, 85)), ('stairs', (170, 125, 80)),
    ('slab', (175, 130, 85)), ('log', (110, 80, 50)), ('fence', (140, 105, 65)), ('glass', (200, 230, 240)),
    ('leaves', (40, 105, 40)), ('grass', (90, 160, 65)), ('snow', (238, 242, 248)), ('sand', (220, 205, 150)),
    ('gravel', (140, 135, 130)), ('ice', (170, 210, 240)), ('terracotta', (175, 110, 80)), ('stone', (120, 118, 115)),
    ('domum_ornamentum', (200, 170, 130)),
]

img = Image.new('RGB', (N, N), (20, 20, 20))
H = {}
for z in range(Z0 - 1, Z0 + N):
    for x in range(X0 - 1, X0 + N):
        H[(x, z)] = height(x, z)
for z in range(Z0, Z0 + N):
    for x in range(X0, X0 + N):
        h = H[(x, z)]
        if h is None: continue
        b = block(x, h, z)
        col = (150, 140, 150)
        for key, c in RULES:
            if key in b:
                col = c
                break
        hw = H.get((x - 1, z - 1))
        if hw is None: hw = h
        shade = max(0.6, min(1.3, 1 + (h - hw) * 0.07))
        img.putpixel((x - X0, z - Z0), tuple(max(0, min(255, int(v * shade))) for v in col))
img.resize((N * SCALE, N * SCALE), Image.NEAREST).save(OUT)
hs = [v for v in H.values() if v is not None]
print('ok', OUT, 'высоты', min(hs) if hs else None, max(hs) if hs else None)
