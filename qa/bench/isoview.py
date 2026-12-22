"""isoview.py <мир> <x0> <z0> <размер> <out.png>: объёмный вид сбоку-сверху на участок сгенерированного мира по region-файлам (видно ступени и водопады)."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from regionlib import chunk, unpack
from PIL import Image, ImageDraw

W, X0, Z0, N, OUT = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
cache = {}

def block(x, y, z):
    k = (x >> 4, z >> 4)
    if k not in cache:
        c = chunk(W, *k)
        cache[k] = {s['Y']: s for s in c.get('sections', [])} if c else {}
    kk = (k, y >> 4)
    if kk not in cache:
        s = cache[k].get(y >> 4, {}).get('block_states')
        cache[kk] = unpack(s) if s else None
    a = cache[kk]
    if not a: return 'air'
    b = a[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)]
    return b.split("'Name': 'minecraft:")[1].split("'")[0]

COL = {'water': (50, 110, 230), 'grass_block': (95, 160, 70), 'sand': (220, 205, 150), 'gravel': (140, 135, 130),
       'dirt': (130, 95, 60), 'stone': (125, 125, 125), 'snow': (240, 240, 245), 'snow_block': (240, 240, 245)}
SKIP = ('air', 'cave_air', 'short_grass', 'tall_grass', 'fern', 'large_fern')

def color(b):
    if b in COL: return COL[b]
    if 'leaves' in b: return (50, 110, 45)
    if 'log' in b: return (100, 75, 45)
    return (115, 115, 110)

# столбцы: верхние блоки до глубины 12 от поверхности
S = 6
tops = {}
for z in range(Z0, Z0 + N):
    for x in range(X0, X0 + N):
        y = 400
        while y > -60 and block(x, y, z) in SKIP: y -= 1
        tops[(x, z)] = y
ymin = min(tops.values()) - 4
ymax = max(tops.values())
w = (2 * N) * S + 40
h = (2 * N) * S // 2 + (ymax - ymin) * S + 40
img = Image.new('RGB', (w, h), (200, 220, 240))
d = ImageDraw.Draw(img)
for s in range(2 * N - 1):
    for x in range(X0, X0 + N):
        z = Z0 + s - (x - X0)
        if z < Z0 or z >= Z0 + N: continue
        top = tops[(x, z)]
        low = min(top, tops.get((x + 1, z), top), tops.get((x, z + 1), top)) - 1
        for y in range(max(ymin, low), top + 1):
            b = block(x, y, z)
            if b in SKIP: continue
            c = color(b)
            i, j = x - X0, z - Z0
            px = (i - j) * S + N * S + 20
            py = (i + j) * S // 2 + (ymax - y) * S + 20
            sh = lambda k: tuple(int(v * k) for v in c)
            d.polygon([(px, py), (px + S, py + S // 2), (px, py + S), (px - S, py + S // 2)], fill=c)
            d.polygon([(px - S, py + S // 2), (px, py + S), (px, py + 2 * S), (px - S, py + S + S // 2)], fill=sh(0.75))
            d.polygon([(px, py + S), (px + S, py + S // 2), (px + S, py + S + S // 2), (px, py + 2 * S)], fill=sh(0.6))
img.save(OUT)
print('ok', OUT)
