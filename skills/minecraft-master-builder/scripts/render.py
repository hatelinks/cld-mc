#!/usr/bin/env python3
# Превью постройки: изометрия с четырёх углов и вид сверху, цвета из средних цветов текстур.
# Это схема для проверки формы и палитры, а не скриншот игры.
#   python3 render.py build.nbt out.png [--views ne,sw] [--scale 8]
import math, re, sys
from mcb import parse_state, vanilla, pack, load

THIN = re.compile(r'(fence|wall$|_wall\[|pane|bars|chain|torch|lantern|rod|flower|sapling|short_grass|fern|'
                  r'rail|button|lever|ladder|vine|sign|banner|candle|pot$|petals|tulip|poppy|dandelion|orchid|'
                  r'allium|bluet|daisy|cornflower|lily|bush|roots|_cluster|bud$|pickle|kelp|seagrass)')

TINT = {'short_grass': '#91bd59', 'tall_grass': '#91bd59', 'fern': '#80a755', 'large_fern': '#80a755',
        'oak_leaves': '#77ab2f', 'jungle_leaves': '#5e9c2b', 'acacia_leaves': '#79a02a', 'dark_oak_leaves': '#5a8a24',
        'mangrove_leaves': '#6c9a2a', 'vine': '#6a9a2a', 'spruce_leaves': '#619961', 'birch_leaves': '#80a755',
        'lily_pad': '#208030', 'water': '#3f76e4', 'sugar_cane': '#86b55a'}

def color_of(s, nbt=None):
    name, p = parse_state(s)
    ns, short = name.split(':', 1)
    if nbt and 'textureData' in nbt:
        vals = list(nbt['textureData'].values())
        main = vals[0] if vals else None
        for k, v in nbt['textureData'].items():
            if k.endswith(('clay', 'dark_oak_planks', 'glowstone')):
                main = v
        if main:
            c = color_of(main)
            if c: return c
    if ns == 'minecraft':
        # текстуры травы и листвы серые, в игре их красит биом: берём цвета равнин
        if short == 'grass_block':
            return '#91bd59', '#866043'
        t = TINT.get(short)
        if t:
            return t, t
        c = vanilla().get(short, {}).get('color')
    else:
        c = pack().get(ns, {}).get('blocks', {}).get(short, {}).get('color')
    if not c:
        return None
    return c.get('top', '#888888'), c.get('side', c.get('top', '#888888'))

def hexrgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))

def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)

def kind(s):
    name, p = parse_state(s)
    short = name.split(':', 1)[1]
    if short in ('air', 'cave_air', 'void_air', 'structure_void', 'barrier', 'light'):
        return None
    if short.endswith('slab') or short == 'shingle_slab':
        return 'top' if p.get('type') == 'top' else ('full' if p.get('type') == 'double' else 'slab')
    if 'carpet' in short or short in ('snow',) or 'pressure_plate' in short or short.endswith('trapdoor') and p.get('open') != 'true':
        return 'flat'
    if short in ('water', 'lava'):
        return 'liquid'
    if THIN.search(short) or 'glass_pane' in short:
        return 'thin'
    return 'full'

FACE = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}

def boxes(st):
    # коробки блока в долях клетки: (x0,y0,z0,x1,y1,z1)
    k = kind(st)
    if not k:
        return []
    name, p = parse_state(st)
    short = name.split(':', 1)[1]
    f = p.get('facing')
    def side_box(fc, y0, y1, depth=0.5):
        dx, dz = FACE.get(fc, (0, -1))
        x0, x1, z0, z1 = 0, 1, 0, 1
        if dx < 0: x1 = depth
        if dx > 0: x0 = 1 - depth
        if dz < 0: z1 = depth
        if dz > 0: z0 = 1 - depth
        return (x0, y0, z0, x1, y1, z1)
    if (short.endswith('stairs') or short.endswith('stair') or short.startswith('shingle')) and f in FACE and 'half' in p:
        if p['half'] == 'top':
            return [(0, 0.5, 0, 1, 1, 1), side_box(f, 0, 0.5)]
        return [(0, 0, 0, 1, 0.5, 1), side_box(f, 0.5, 1)]
    if short.endswith('trapdoor') and p.get('open') == 'true' and f in FACE:
        opp = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}[f]
        return [side_box(opp, 0, 1, 0.1875)]
    if short.endswith('_door') and f in FACE:
        opp = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}[f]
        return [side_box(opp, 0, 1, 0.1875)]
    if k == 'slab': return [(0, 0, 0, 1, 0.5, 1)]
    if k == 'top': return [(0, 0.5, 0, 1, 1, 1)]
    if k == 'flat':
        if short.endswith('trapdoor') and p.get('half') == 'top':
            return [(0, 0.81, 0, 1, 1, 1)]
        return [(0, 0, 0, 1, 0.12, 1)]
    if k == 'liquid': return [(0, 0, 0, 1, 0.88, 1)]
    if k == 'thin':
        if 'wall' in short and 'torch' not in short and 'sign' not in short and 'banner' not in short:
            w = 0.25
        elif re.search(r'(fence|pane|bars)', short):
            w = 0.375
        else:
            w = 0.4
        h = 1.0 if re.search(r'(fence|wall|pane|bars|chain|rod|ladder|vine)', short) else 0.6
        out = [(w, 0, w, 1 - w, h, 1 - w)]
        for d, (dx, dz) in FACE.items():
            if p.get(d) in ('true', 'low', 'tall'):
                hh = 0.8 if p.get(d) == 'low' else h
                x0, x1 = (w, 1 - w) if dx == 0 else ((0, w) if dx < 0 else (1 - w, 1))
                z0, z1 = (w, 1 - w) if dz == 0 else ((0, w) if dz < 0 else (1 - w, 1))
                out.append((x0, 0.1 if 'fence' in short else 0, z0, x1, hh, z1))
        return out
    return [(0, 0, 0, 1, 1, 1)]

def rot_point(x, z, view, sx, sz):
    if view == 'se': return x, z
    # в iso видны грани +X' и +Z': se юг и восток, sw юг и запад, nw север и запад, ne север и восток
    if view == 'sw': return z, sx - x
    if view == 'nw': return sx - x, sz - z
    return sz - z, x   # ne

def iso(blocks, size, view='se', s=8):
    from PIL import Image, ImageDraw
    sx, sy, sz = size
    X, Z = (sx, sz) if view in ('se', 'nw') else (sz, sx)
    Y = sy
    W = int((X + Z) * s * 0.87) + 4 * s
    H = int((X + Z) * s * 0.5 + Y * s) + 4 * s
    img = Image.new('RGB', (W, H), (236, 238, 242))
    d = ImageDraw.Draw(img)
    ox = Z * s * 0.87 + 2 * s; oy = 2 * s
    def P(x, y, z):
        return (ox + (x - z) * s * 0.87, oy + (x + z) * s * 0.5 + (Y - y) * s)
    full = {p for p, (st, c) in blocks.items() if c and kind(st) == 'full' and boxes(st) == [(0, 0, 0, 1, 1, 1)]}
    items = []
    for (x, y, z), (st, c) in blocks.items():
        if not c:
            continue
        for bx in boxes(st):
            a = rot_point(x + bx[0], z + bx[2], view, sx, sz)
            b2 = rot_point(x + bx[3], z + bx[5], view, sx, sz)
            x0, x1 = sorted((a[0], b2[0])); z0, z1 = sorted((a[1], b2[1]))
            items.append(((x0 + x1) / 2 + (z0 + z1) / 2, y + (bx[1] + bx[4]) / 2, x0, x1, y + bx[1], y + bx[4], z0, z1, c,
                          (x, y, z) in full, (x, y, z)))
    items.sort(key=lambda t: (round(t[0] * 4), t[1]))
    # соседи в повёрнутых координатах для отсечения скрытых граней
    def occ(pos, d):
        return (pos[0] + d[0], pos[1] + d[1], pos[2] + d[2]) in full
    inv = {'se': ((1, 0, 0), (0, 0, 1)), 'sw': ((0, 0, 1), (-1, 0, 0)), 'nw': ((-1, 0, 0), (0, 0, -1)), 'ne': ((0, 0, -1), (1, 0, 0))}[view]
    for (_, _, x0, x1, y0, y1, z0, z1, c, isfull, pos) in items:
        top, side = hexrgb(c[0]), hexrgb(c[1])
        if not (isfull and occ(pos, (0, 1, 0))):
            d.polygon([P(x0, y1, z0), P(x1, y1, z0), P(x1, y1, z1), P(x0, y1, z1)], fill=top, outline=shade(top, 0.85))
        if not (isfull and occ(pos, inv[0])):
            d.polygon([P(x1, y1, z0), P(x1, y1, z1), P(x1, y0, z1), P(x1, y0, z0)], fill=shade(side, 0.78), outline=shade(side, 0.62))
        if not (isfull and occ(pos, inv[1])):
            d.polygon([P(x0, y1, z1), P(x1, y1, z1), P(x1, y0, z1), P(x0, y0, z1)], fill=shade(side, 0.62), outline=shade(side, 0.5))
    return img

def top_view(blocks, size, s=8):
    from PIL import Image, ImageDraw
    sx, sy, sz = size
    img = Image.new('RGB', (sx * s + 2, sz * s + 2), (236, 238, 242))
    d = ImageDraw.Draw(img)
    best = {}
    for (x, y, z), (st, c) in blocks.items():
        if not c or not kind(st):
            continue
        if (x, z) not in best or y > best[(x, z)][0]:
            best[(x, z)] = (y, c)
    for (x, z), (y, c) in best.items():
        k = 0.65 + 0.35 * (y / max(1, sy - 1))
        d.rectangle([x * s + 1, z * s + 1, x * s + s, z * s + s], fill=shade(hexrgb(c[0]), k))
    return img

def render(b, out, views=('se', 'sw', 'nw', 'ne'), scale=None, cut=None):
    # cut: разрез для интерьера, срезать всё с этой высоты (в координатах файла после сдвига к 0) и выше
    from PIL import Image, ImageDraw
    nb = b.normalized()
    if cut is not None:
        nb.blocks = {p: s for p, s in nb.blocks.items() if p[1] < cut}
    size = nb.size()
    s = scale or max(4, min(14, int(420 / max(1, sum(size[:1]) + size[2]))))
    data = {p: (st, color_of(st, nb.nbt.get(p))) for p, st in nb.blocks.items()}
    ims = [iso(data, size, v, s) for v in views]
    tv = top_view(data, size, max(3, s))
    W = sum(i.width for i in ims[:2]) + 30
    H = sum(max(i.height for i in ims[j:j + 2]) for j in range(0, len(ims), 2)) + tv.height + 90
    canvas = Image.new('RGB', (max(W, tv.width + 20), H), (255, 255, 255))
    d = ImageDraw.Draw(canvas)
    font = None
    for fp in ('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', '/System/Library/Fonts/Supplemental/Arial.ttf',
               '/Library/Fonts/Arial Unicode.ttf', 'C:/Windows/Fonts/arial.ttf'):
        try:
            from PIL import ImageFont
            font = ImageFont.truetype(fp, 13); break
        except Exception:
            pass
    names = {'se': 'с юго-востока', 'sw': 'с юго-запада', 'nw': 'с северо-запада', 'ne': 'с северо-востока'}
    yy = 10
    for j in range(0, len(ims), 2):
        xx = 10
        for k, im in enumerate(ims[j:j + 2]):
            canvas.paste(im, (xx, yy + 16))
            d.text((xx + 4, yy), names[views[j + k]], fill=(60, 60, 60), font=font)
            xx += im.width + 10
        yy += max(i.height for i in ims[j:j + 2]) + 22
    d.text((14, yy), 'вид сверху (север вверху), %d x %d x %d' % size, fill=(60, 60, 60), font=font)
    canvas.paste(tv, (10, yy + 16))
    canvas.save(out)
    return out

if __name__ == '__main__':
    # render.py file.nbt out.png [--views se,nw] [--scale 12] [--cut 5]   (--cut: разрез интерьера на высоте y)
    b = load(sys.argv[1])
    a = sys.argv
    views = tuple(a[a.index('--views') + 1].split(',')) if '--views' in a else ('se', 'sw', 'nw', 'ne')
    scale = int(a[a.index('--scale') + 1]) if '--scale' in a else None
    cut = int(a[a.index('--cut') + 1]) if '--cut' in a else None
    print(render(b, a[2], views, scale=scale, cut=cut))
