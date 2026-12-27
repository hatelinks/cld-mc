# Руины из готовой постройки: часть стен и крыш обрушена, обломки лежат кучами, камень замшел,
# сверху мох и трава, по стенам лозы, свет погас. Всё, что осталось, держится по правилам игры.
#   python3 ruin.py in.nbt out_base [--frac 0.4] [--seed 1] [--climate temperate|north|desert] [--side east]
# out_base без расширения: пишутся out_base.nbt, out_base_datapack.zip, out_base.png
import argparse, math, os, random, sys
from collections import deque
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mcb, shapes, validate
from mcb import parse_state

AIR = 'minecraft:air'
LIGHTS = ('lantern', 'torch', 'candle', 'campfire', 'sea_pickle', 'glowstone', 'shroomlight', 'froglight', 'end_rod', 'jack_o_lantern', 'redstone_lamp', 'copper_bulb')
FRAGILE = ('glass', 'pane', 'carpet', 'banner', 'flower_pot', 'potted_', 'painting', 'item_frame', 'bell', 'lectern', 'cake')
KEEP = ('chest', 'barrel', 'spawner', 'trial_spawner', 'vault', 'decorated_pot', 'water', 'lava')
MOSSY = {
    'cobblestone': 'mossy_cobblestone', 'stone_bricks': 'mossy_stone_bricks',
    'cobblestone_stairs': 'mossy_cobblestone_stairs', 'cobblestone_slab': 'mossy_cobblestone_slab',
    'cobblestone_wall': 'mossy_cobblestone_wall', 'stone_brick_stairs': 'mossy_stone_brick_stairs',
    'stone_brick_slab': 'mossy_stone_brick_slab', 'stone_brick_wall': 'mossy_stone_brick_wall',
}
CRACKED = {
    'stone_bricks': 'cracked_stone_bricks', 'deepslate_tiles': 'cracked_deepslate_tiles',
    'deepslate_bricks': 'cracked_deepslate_bricks', 'polished_blackstone_bricks': 'cracked_polished_blackstone_bricks',
    'nether_bricks': 'cracked_nether_bricks', 'sandstone': 'cut_sandstone', 'smooth_sandstone': 'sandstone',
    'red_sandstone': 'cut_red_sandstone', 'smooth_red_sandstone': 'red_sandstone', 'terracotta': 'brown_terracotta',
    'quartz_block': 'smooth_quartz', 'polished_andesite': 'andesite', 'polished_diorite': 'diorite',
    'polished_granite': 'granite', 'bricks': 'mud_bricks',
}

def short(s):
    return parse_state(s)[0].split(':')[-1]

def hash3(x, y, z, seed):
    h = (x * 374761393 + y * 668265263 + z * 1442695041 + seed * 2654435761) & 0xffffffff
    h = ((h ^ (h >> 13)) * 1274126177) & 0xffffffff
    return ((h ^ (h >> 16)) & 0xffff) / 65535.0

def noise(x, y, z, seed, s=9.0):
    # гладкий шум по решётке: обвалы идут пятнами, а не дырками в каждом блоке
    fx, fy, fz = x / s, y / s, z / s
    ix, iy, iz = math.floor(fx), math.floor(fy), math.floor(fz)
    tx, ty, tz = fx - ix, fy - iy, fz - iz
    tx, ty, tz = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty), tz * tz * (3 - 2 * tz)
    v = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (tx if dx else 1 - tx) * (ty if dy else 1 - ty) * (tz if dz else 1 - tz)
                v += w * hash3(ix + dx, iy + dy, iz + dz, seed)
    return v

def ground_level(b):
    # верх сплошной подложки участка: самый высокий слой, заполненный на 90%
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    area = (Mx - mx + 1) * (Mz - mz + 1)
    cnt = {}
    for (x, y, z), s in b.blocks.items():
        if s != AIR:
            cnt[y] = cnt.get(y, 0) + 1
    g = my
    for y in range(my, My + 1):
        if cnt.get(y, 0) >= 0.9 * area:
            g = y
        else:
            break
    return g

def solid(b, p):
    s = b.blocks.get(p)
    return s is not None and s != AIR

def stabilize(b, g, rounds=12):
    # убрать всё, что не связано с землёй, и всё, что игра сломает без опоры
    for _ in range(rounds):
        seen = set()
        dq = deque(p for p, s in b.blocks.items() if p[1] <= g and s != AIR)
        seen.update(dq)
        while dq:
            x, y, z = dq.popleft()
            for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                q = (x + d[0], y + d[1], z + d[2])
                if q not in seen and solid(b, q):
                    seen.add(q); dq.append(q)
        loose = [p for p, s in b.blocks.items() if s != AIR and p not in seen]
        found = []
        validate.physics(b, [], [], [], found=found)
        bad = set(loose) | set(found)
        if not bad:
            return
        for p in bad:
            if p[1] > g:
                b.set(*p, 'air')

def ruin(b, frac=0.4, seed=1, climate='temperate', side=None):
    rnd = random.Random(seed)
    g = ground_level(b)
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    H = max(1, My - g)
    cx, cz = (mx + Mx) / 2, (mz + Mz) / 2
    R = max(Mx - mx, Mz - mz) / 2 or 1
    ang = {'east': 0, 'south': math.pi / 2, 'west': math.pi, 'north': -math.pi / 2}.get(side, rnd.random() * 2 * math.pi)
    sx, sz = math.cos(ang), math.sin(ang)
    above = [p for p, s in b.blocks.items() if p[1] > g and s != AIR and short(s) not in ('water', 'lava')]
    score = {}
    for p in above:
        h = (p[1] - g) / H
        lean = ((p[0] - cx) * sx + (p[2] - cz) * sz) / R
        score[p] = 0.55 * noise(p[0], p[1], p[2], seed) + 0.45 * h + 0.25 * lean + 0.08 * hash3(*p, seed + 7)
    if not above:
        return b
    cut = sorted(score.values())[int(len(above) * (1 - frac))] if frac > 0 else 9
    removed = []
    for p in above:
        n = short(b.blocks[p])
        if any(k in n for k in KEEP):
            continue
        r = hash3(*p, seed + 3)
        if score[p] >= cut or (any(k in n for k in LIGHTS) and r < 0.85) or (any(k in n for k in FRAGILE) and r < 0.7):
            removed.append((p, n))
            b.set(*p, 'air')
    stabilize(b, g)
    # обломки: падают в своём столбце на первую полную грань и ложатся кучей
    for p, n in removed:
        if hash3(*p, seed + 11) > 0.16 or not shapes.is_full('minecraft:' + n):
            continue
        x, y, z = p
        y -= 1
        while y > g and not solid(b, (x, y, z)):
            y -= 1
        top = b.blocks.get((x, y, z))
        if top is None or not shapes.is_full(parse_state(top)[0]) or solid(b, (x, y + 1, z)):
            continue
        if n.endswith('_log') or n.endswith('_wood'):
            b.set(x, y + 1, z, n, axis=rnd.choice(('x', 'z')))
        elif 'plank' in n or 'wool' in n or 'leaves' in n or 'glass' in n:
            b.set(x, y + 1, z, 'coarse_dirt' if climate != 'desert' else 'sand')
        elif n in ('sand', 'gravel', 'red_sand'):
            b.set(x, y + 1, z, n)
        else:
            b.set(x, y + 1, z, rnd.choice([n, n, 'cobblestone', 'gravel']) if climate != 'desert' else rnd.choice([n, n, 'sand']))
    # выветривание: мох и трещины на камне
    for p, s in list(b.blocks.items()):
        if s == AIR or p[1] <= g - 1:
            continue
        n, pr = parse_state(s)
        n = n.split(':')[-1]
        r = hash3(*p, seed + 19)
        if climate != 'desert' and n in MOSSY and r < 0.45:
            b.blocks[p] = mcb.state_str('minecraft:' + MOSSY[n], pr)
        elif n in CRACKED and r < 0.3 and shapes.is_full('minecraft:' + n):
            b.blocks[p] = mcb.state_str('minecraft:' + CRACKED[n], pr)
    # зелень: мох и трава сверху, лозы по стенам, кусты у подножия
    tops = [p for p, s in b.blocks.items() if s != AIR and shapes.is_full(parse_state(s)[0])
            and not solid(b, (p[0], p[1] + 1, p[2])) and Mx >= p[0] >= mx and Mz >= p[2] >= mz]
    for p in tops:
        x, y, z = p
        n = short(b.blocks[p])
        r = hash3(x, y, z, seed + 23)
        up = (x, y + 1, z)
        if up[1] > My:
            continue
        if n in validate.SOIL:
            if climate == 'desert':
                if r < 0.04: b.set(*up, 'dead_bush')
            elif r < 0.22: b.set(*up, rnd.choice(('short_grass', 'short_grass', 'fern')))
            elif r < 0.25: b.set(*up, 'oak_leaves' if climate == 'temperate' else 'spruce_leaves', persistent='true')
            if climate != 'desert' and hash3(x, y, z, seed + 29) < 0.07:
                b.set(x, y, z, rnd.choice(('moss_block', 'coarse_dirt', 'podzol' if climate == 'north' else 'rooted_dirt')))
        elif n in ('sand', 'red_sand'):
            if r < 0.05: b.set(*up, 'dead_bush')
        elif y > g and climate != 'desert' and r < 0.3:
            b.set(*up, 'moss_carpet')
    if climate != 'desert':
        vine = 'vine'
        for p, s in list(b.blocks.items()):
            if s == AIR or p[1] <= g + 1 or not shapes.is_full(parse_state(s)[0]):
                continue
            for face, (dx, dz) in (('north', (0, 1)), ('south', (0, -1)), ('west', (1, 0)), ('east', (-1, 0))):
                # лоза в клетке рядом цепляется к стене со стороны face
                q = (p[0] + dx, p[1], p[2] + dz)
                if solid(b, q) or not (mx <= q[0] <= Mx and mz <= q[2] <= Mz):
                    continue
                if hash3(*q, seed + 31 + len(face)) > (0.02 if climate == 'temperate' else 0.012):
                    continue
                y = q[1]
                for k in range(rnd.randint(2, 6)):
                    w = (q[0], y - k, q[2])
                    ww = (p[0], y - k, p[2])
                    if w[1] <= g or solid(b, w) or not solid(b, ww) or not shapes.is_full(parse_state(b.blocks[ww])[0]):
                        break
                    b.set(*w, vine, **{face: 'true'})
                break
    stabilize(b, g, rounds=3)
    return b

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('src'); ap.add_argument('out')
    ap.add_argument('--frac', type=float, default=0.4)
    ap.add_argument('--seed', type=int, default=1)
    ap.add_argument('--climate', default='temperate', choices=('temperate', 'north', 'desert'))
    ap.add_argument('--side')
    ap.add_argument('--formats', default='nbt,datapack,png')
    a = ap.parse_args()
    b = mcb.load(a.src)
    b.name = os.path.basename(a.out)
    n0 = len([s for s in b.blocks.values() if s != AIR])
    ruin(b, a.frac, a.seed, a.climate, a.side)
    n1 = len([s for s in b.blocks.values() if s != AIR])
    print(b.save_all(a.out, formats=tuple(a.formats.split(','))))
    print('блоков было %d, стало %d' % (n0, n1))

if __name__ == '__main__':
    main()
