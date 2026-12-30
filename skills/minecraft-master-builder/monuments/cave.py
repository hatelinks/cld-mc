# Пещерная версия памятника: целый памятник в своде под землёй, к нему галерея с ловушками,
# сверху винтовой спуск и небольшой вход на поверхности.
#   cave.cave(b, nation, seed) меняет постройку b (целый памятник) и возвращает сведения для плана мира
#   python3 cave.py in.nbt out_base nation [seed]   отдельный шаблон и превью
import math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'scripts'))
sys.path.insert(0, HERE)
import mcb, traps, validate
from mcb import parse_state

ROCK = {
    'north': (('deepslate', 62), ('cobbled_deepslate', 14), ('tuff', 16), ('smooth_basalt', 3), ('stone', 5)),
    'middle': (('stone', 60), ('andesite', 15), ('tuff', 12), ('cobblestone', 8), ('gravel', 0), ('diorite', 5)),
    'desert': (('sandstone', 45), ('smooth_sandstone', 10), ('terracotta', 15), ('orange_terracotta', 10),
               ('stone', 15), ('dripstone_block', 5)),
}
FLOOR = {'north': ('moss_block', 'cobbled_deepslate', 'tuff'),
         'middle': ('moss_block', 'gravel', 'andesite'),
         'desert': ('sand', 'sandstone', 'dripstone_block')}
INSET = {'north': 'verdant_froglight', 'middle': 'shroomlight', 'desert': 'ochre_froglight'}
GRASS = ('minecraft:grass_block', 'minecraft:podzol', 'minecraft:dirt_path')
TRAPS = (8, 12)             # преград в галерее, передышка перед каждой четвёртой
MARGIN = 7                  # свод отступает от памятника

def noise2(seed):
    # гладкий шум по сетке 8 блоков
    cache = {}
    def g(ix, iz):
        k = (ix, iz)
        if k not in cache:
            cache[k] = random.Random(seed * 1000003 + ix * 7919 + iz * 104729).random()
        return cache[k]
    def f(x, z, s=8.0):
        fx, fz = x / s, z / s
        ix, iz = math.floor(fx), math.floor(fz)
        tx, tz = fx - ix, fz - iz
        tx, tz = tx * tx * (3 - 2 * tx), tz * tz * (3 - 2 * tz)
        a = g(ix, iz) + (g(ix + 1, iz) - g(ix, iz)) * tx
        c = g(ix, iz + 1) + (g(ix + 1, iz + 1) - g(ix, iz + 1)) * tx
        return a + (c - a) * tz
    return f

def pick(rnd, table):
    tot = sum(w for _, w in table)
    r = rnd.random() * tot
    for n, w in table:
        r -= w
        if r <= 0:
            return n
    return table[0][0]

def cave(b, nation, seed=1, ground_y=None):
    rnd = random.Random(seed)
    nz = noise2(seed)
    rock = lambda: 'minecraft:' + pick(rnd, ROCK[nation])
    (x0, y0, z0), (x1, y1, z1) = b.bounds()
    if ground_y is None:
        import ruin
        ground_y = ruin.ground_level(b)
    floor = ground_y                       # первый воздушный ряд над землёй памятника
    mon = dict(b.blocks)
    # трава под сводом становится мхом
    for p, s in mon.items():
        if parse_state(s)[0] in GRASS[:2]:
            b.blocks[p] = 'minecraft:moss_block'
    # высота памятника по столбцам, с запасом вокруг
    top = {}
    for (x, y, z), s in mon.items():
        if s != 'minecraft:air' and y >= floor:
            if y > top.get((x, z), -999):
                top[(x, z)] = y
    R = 4
    tall = {}
    for (x, z), t in top.items():
        for dx in range(-R, R + 1):
            for dz in range(-R, R + 1):
                k = (x + dx, z + dz)
                if t > tall.get(k, -999):
                    tall[k] = t
    cx, cz = (x0 + x1) / 2.0, (z0 + z1) / 2.0
    ax, az = (x1 - x0) / 2.0 + MARGIN, (z1 - z0) / 2.0 + MARGIN
    rx, rz = ax * 1.2, az * 1.2
    H = max(top.values()) - floor + 6
    def h(x, z):
        return (abs((x - cx) / rx) ** 4 + abs((z - cz) / rz) ** 4) ** 0.25
    ceil = {}
    for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
        for z in range(int(cz - rz) - 1, int(cz + rz) + 2):
            hh = h(x, z) + (nz(x, z, 6) - 0.5) * 0.08
            if hh >= 1:
                continue
            d = H * math.sqrt(max(0.0, 1 - hh * hh)) + (nz(x + 500, z, 5) - 0.5) * 4
            need = tall.get((x, z), -999) - floor + 4
            c = int(max(d, need, 4 if hh < 0.97 else 2))
            ceil[(x, z)] = floor + c
    # свод: воздух внутри, камень 3 блока вокруг, пол
    inside = set(ceil)
    for (x, z), c in ceil.items():
        for y in range(floor, c):
            if (x, y, z) not in mon:
                b.blocks[(x, y, z)] = 'minecraft:air'
        for y in range(c, c + 3):
            if (x, y, z) not in mon:
                b.blocks[(x, y, z)] = rock()
        for y in (floor - 1, floor - 2, floor - 3):
            if (x, y, z) not in mon:
                b.blocks[(x, y, z)] = rock()
        if (x, floor - 1, z) not in mon:
            r = nz(x + 900, z, 7)
            f = FLOOR[nation]
            b.blocks[(x, floor - 1, z)] = 'minecraft:' + (f[0] if r > 0.62 else f[1] if r > 0.35 else f[2])
    for (x, z), c in ceil.items():
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2), (3, 0), (-3, 0), (0, 3), (0, -3)):
            k = (x + dx, z + dz)
            if k in inside:
                continue
            for y in range(floor - 3, c + 3):
                if (k[0], y, k[1]) not in b.blocks:
                    b.blocks[(k[0], y, k[1])] = rock()
    decorate(b, mon, ceil, floor, nation, rnd, tall)
    info = gallery(b, nation, floor, cx, cz, ceil, rnd, seed)
    light(b, mon, nation, info['keep'])
    traps.wire_shapes(b)
    return info

def decorate(b, mon, ceil, floor, nation, rnd, tall):
    for (x, z), c in ceil.items():
        near = (x, z) in tall
        # сталактиты и лишайник на своде, сталагмиты и мох на полу вдали от памятника
        if not near and rnd.random() < 0.035 and c - floor > 7:
            n = rnd.choice((1, 2, 2, 3, 3, 4))
            b.blocks[(x, c, z)] = 'minecraft:dripstone_block'
            for i, th in enumerate(drip(n)):
                b.blocks[(x, c - 1 - i, z)] = 'minecraft:pointed_dripstone[thickness=%s,vertical_direction=down,waterlogged=false]' % th
        elif rnd.random() < 0.05 and b.blocks.get((x, c - 1, z)) == 'minecraft:air':
            b.blocks[(x, c - 1, z)] = 'minecraft:glow_lichen[down=false,east=false,north=false,south=false,up=true,waterlogged=false,west=false]'
        if not near and b.blocks.get((x, floor, z)) == 'minecraft:air':
            r = rnd.random()
            if r < 0.012 and nation != 'north':
                n = rnd.choice((1, 2, 3))
                for i, th in enumerate(drip(n)):
                    b.blocks[(x, floor + i, z)] = 'minecraft:pointed_dripstone[thickness=%s,vertical_direction=up,waterlogged=false]' % th
                b.blocks[(x, floor - 1, z)] = 'minecraft:dripstone_block'
            elif r < 0.06 and parse_state(b.blocks.get((x, floor - 1, z), ''))[0] == 'minecraft:moss_block':
                b.blocks[(x, floor, z)] = rnd.choice(('minecraft:moss_carpet', 'minecraft:short_grass', 'minecraft:moss_carpet'))
            elif r < 0.075 and nation == 'north':
                b.blocks[(x, floor, z)] = 'minecraft:snow[layers=1]'

def drip(n):
    # толщина капельника от опоры к острию
    return {1: ['tip'], 2: ['frustum', 'tip'], 3: ['base', 'frustum', 'tip'], 4: ['base', 'middle', 'frustum', 'tip']}[n]

def gallery(b, nation, floor, cx, cz, ceil, rnd, seed):
    st = traps.STYLES[nation]
    X = int(round(cx))
    # где у оси галереи начинается свод
    zin = min(z for (x, z) in ceil if x == X and ceil[(x, z)] - floor >= 4)
    kinds = traps.all_kinds()
    rnd.shuffle(kinds)
    # всего 8-12 преград: две головоломки, свёрла через раз, остальное ловушки с разными механизмами
    total = 8 + rnd.randrange(5)
    puzzles = rnd.sample(['weights', rnd.choice(['levers_l', 'levers_r']), 'path'], 2)
    if rnd.random() < 0.5:
        puzzles.append('drills')
    chosen = [('special', p) for p in puzzles]
    used_p = set()
    for t, p in kinds:
        if len(chosen) == total:
            break
        if p not in used_p:
            chosen.append((t, p)); used_p.add(p)
    # чем глубже, тем опаснее; порядок внутри одной ступени случайный
    chosen.sort(key=lambda k: traps.TIER[k[1]])
    order = []
    for i, k in enumerate(chosen):
        if i % 4 == 0:
            order.append('plain')
        order.append(k)
    oy = floor - 4                      # пол куска (y=3) на уровне пола свода
    ox = X - 6
    n = len(order)
    zg = zin - 4 - 13 * n               # начало галереи
    for i, k in enumerate(order):
        oz = zg + 13 * i
        if k == 'plain':
            m = traps.plain(b, ox, oy, oz, nation)
            # в пустых кусках скамья и сундук с припасами для передышки
            m.s(5, 4, 6, st['stair'], facing='east', half='bottom')
            m.s(7, 4, 6, st['stair'], facing='west', half='bottom')
        elif k[0] == 'special':
            traps.special(b, ox, oy, oz, nation, k[1])
        else:
            traps.build(b, ox, oy, oz, nation, k[0], k[1])
    # проход от галереи в свод с аркой
    for z in range(zg + 13 * n, zin + 2):
        for x in range(X - 3, X + 4):
            for y in range(floor - 1, floor + 6):
                inner = X - 1 <= x <= X + 1 and floor <= y <= floor + 3
                if inner:
                    b.blocks[(x, y, z)] = 'minecraft:air'
                elif (x, y, z) not in b.blocks or b.blocks[(x, y, z)] == 'minecraft:air':
                    b.blocks[(x, y, z)] = 'minecraft:' + st['wall']
        b.blocks[(X, floor - 1, z)] = 'minecraft:' + st['line']
    za = zin + 1
    for x in (X - 2, X + 2):
        for y in range(floor, floor + 5):
            b.blocks[(x, y, za)] = 'minecraft:' + st['pillar']
    for x in range(X - 2, X + 3):
        b.blocks[(x, floor + 5, za)] = 'minecraft:' + st['accent']
    b.blocks[(X - 1, floor + 3, za)] = 'minecraft:%s[facing=west,half=top,shape=straight,waterlogged=false]' % st['stair']
    b.blocks[(X + 1, floor + 3, za)] = 'minecraft:%s[facing=east,half=top,shape=straight,waterlogged=false]' % st['stair']
    b.blocks[(X, floor + 4, za)] = 'minecraft:' + st['pillar']
    b.blocks[(X, floor + 3, za - 1)] = 'minecraft:%s[hanging=true,waterlogged=false]' % st['light']
    # винтовой спуск у начала галереи
    top_y = max(ceil.values()) + 3 + 6
    zs = zg - 3
    shaft(b, nation, X, zs, floor, top_y)
    kiosk(b, nation, X, zs, top_y)
    keep = (X - 7, X + 7, zs - 6, zin - 5)
    return {'entrance': (X, top_y, zs), 'floor_y': floor, 'surface_y': top_y,
            'traps': [k for k in order if k != 'plain'], 'keep': keep}

RING = [(0, 2), (1, 2), (2, 2), (2, 1), (2, 0), (2, -1), (2, -2), (1, -2), (0, -2), (-1, -2), (-2, -2), (-2, -1),
        (-2, 0), (-2, 1), (-2, 2), (-1, 2)]

def shaft(b, nation, X, Z, floor, top):
    st = traps.STYLES[nation]
    W = 'minecraft:' + st['wall']
    for y in range(floor - 2, top):
        for dx in range(-3, 4):
            for dz in range(-3, 4):
                p = (X + dx, y, Z + dz)
                if max(abs(dx), abs(dz)) == 3 or max(abs(dx), abs(dz)) <= 1 or y < floor:
                    b.blocks[p] = W if (dx * 3 + y * 7 + dz * 5) % 13 else 'minecraft:' + st['wall2']
                else:
                    b.blocks[p] = 'minecraft:air'
    # выход в галерею с фонарём под перемычкой
    for dx in (-1, 0, 1):
        for y in range(floor, floor + 4):
            b.blocks[(X + dx, y, Z + 3)] = 'minecraft:air'
    b.blocks[(X, floor + 3, Z + 3)] = 'minecraft:%s[hanging=true,waterlogged=false]' % st['light']
    # ступени: полблока на клетку, каждая клетка с подпоркой в два блока
    imax = 2 * (top - floor)
    for i in range(imax + 1):
        dx, dz = RING[i % 16]
        p = (X + dx, floor + i // 2, Z + dz)
        if i % 2 == 0:
            b.blocks[(p[0], p[1] - 1, p[2])] = 'minecraft:' + st['floor']
            sup = (p[1] - 2, p[1] - 3)
        else:
            b.blocks[p] = 'minecraft:%s[type=bottom,waterlogged=false]' % st['slab']
            sup = (p[1] - 1, p[1] - 2)
        if i < 16:
            sup = range(floor - 1, sup[0] + 1)      # нижний виток сплошной, под ним нет тёмных пустот
        for y in sup:
            if y >= floor - 1:
                b.blocks[(p[0], y, p[2])] = W
        # ниши с фонарями в наружной стене через каждые полвитка
        if i % 8 == 4 and i < imax - 4:
            nx, nzz = X + (dx and (3 if dx > 0 else -3)), Z + (dz and (3 if dz > 0 else -3))
            if dx and dz:
                continue
            y = floor + i // 2 + 1
            b.blocks[(nx, y, nzz)] = 'minecraft:air'
            b.blocks[(nx, y + 1, nzz)] = W
            b.blocks[(nx, y - 1, nzz)] = W
            b.blocks[(nx, y, nzz)] = 'minecraft:%s[hanging=false,waterlogged=false]' % st['light']
    # крышка над глубокими клетками верхнего витка, открыты последние восемь
    for i in range(imax - 15, imax - 7):
        dx, dz = RING[i % 16]
        b.blocks[(X + dx, top - 1, Z + dz)] = 'minecraft:' + st['floor']

def kiosk(b, nation, X, Z, top):
    # вход на поверхности: площадка 11x11, столбы, низкие стены, арка с юга, крыша по народу
    st = traps.STYLES[nation]
    S = lambda n: 'minecraft:' + st[n]
    for dx in range(-5, 6):
        for dz in range(-5, 6):
            edge = max(abs(dx), abs(dz))
            for y in (top - 3, top - 2):
                if edge >= 4:
                    b.blocks[(X + dx, y, Z + dz)] = S('wall')
            if edge >= 4:
                b.blocks[(X + dx, top - 1, Z + dz)] = S('floor') if edge == 4 else S('accent')
    for dx, dz in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        for y in range(top, top + 4):
            b.blocks[(X + dx, y, Z + dz)] = S('pillar')
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            edge = max(abs(dx), abs(dz))
            if edge == 4 and not (abs(dx) == 4 and abs(dz) == 4):
                if dz == 4 and abs(dx) <= 1:
                    continue        # проход
                b.blocks[(X + dx, top, Z + dz)] = S('wall')
                b.blocks[(X + dx, top + 1, Z + dz)] = 'minecraft:%s[type=bottom,waterlogged=false]' % st['slab']
    # перемычка над проходом
    for dx in range(-2, 3):
        b.blocks[(X + dx, top + 3, Z + 4)] = S('accent')
    b.blocks[(X - 1, top + 2, Z + 4)] = 'minecraft:%s[facing=west,half=top,shape=straight,waterlogged=false]' % st['stair']
    b.blocks[(X + 1, top + 2, Z + 4)] = 'minecraft:%s[facing=east,half=top,shape=straight,waterlogged=false]' % st['stair']
    for dx in (-2, 2):
        for y in range(top, top + 3):
            b.blocks[(X + dx, y, Z + 4)] = S('pillar')
    # внутри входа воздух до крыши, чтобы в склоне холма вход не засыпало
    for dx in range(-3, 4):
        for dz in range(-3, 5):
            for y in range(top, top + 4):
                b.blocks[(X + dx, y, Z + dz)] = 'minecraft:air'
    # крыша
    roof(b, nation, X, Z, top + 4)
    b.blocks[(X, top + 3, Z)] = 'minecraft:chain[axis=y,waterlogged=false]'
    b.blocks[(X, top + 2, Z)] = 'minecraft:%s[hanging=true,waterlogged=false]' % st['light']

def roof(b, nation, X, Z, y0):
    st = traps.STYLES[nation]
    if nation == 'desert':
        # невысокий купол
        for dx in range(-5, 6):
            for dz in range(-5, 6):
                r = math.hypot(dx, dz)
                for dy in range(0, 5):
                    if r <= 5.2 and abs(math.hypot(r, dy * 1.2) - 5) < 0.7:
                        b.blocks[(X + dx, y0 + dy, Z + dz)] = 'minecraft:' + (st['accent'] if dy < 4 else st['pillar'])
        b.blocks[(X, y0 + 5, Z)] = 'minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]'
        return
    wood = 'spruce' if nation == 'north' else 'dark_oak'
    mat = 'minecraft:%s_planks' % wood if nation == 'north' else 'minecraft:' + st['wall']
    stair = '%s_stairs' % wood if nation == 'north' else st['stair']
    # шатровая крыша ступенями к центру
    for k in range(0, 6):
        r = 5 - k
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if max(abs(dx), abs(dz)) != r:
                    continue
                if r == 0:
                    b.blocks[(X, y0 + k, Z)] = mat
                    continue
                if abs(dx) == r and abs(dz) == r:
                    b.blocks[(X + dx, y0 + k, Z + dz)] = mat
                    continue
                f = ('east' if dx < 0 else 'west') if abs(dx) == r else ('south' if dz < 0 else 'north')
                b.blocks[(X + dx, y0 + k, Z + dz)] = 'minecraft:%s[facing=%s,half=bottom,shape=straight,waterlogged=false]' % (stair, f)
        if 0 < r < 5:
            for dx in range(-r + 1, r):
                for dz in range(-r + 1, r):
                    if max(abs(dx), abs(dz)) == r - 1:
                        b.blocks[(X + dx, y0 + k, Z + dz)] = mat
    if nation == 'north':
        # драконьи головы на углах конька
        for dx, dz, f in ((-5, -5, 'north'), (5, 5, 'south')):
            b.blocks[(X + dx, y0 + 1, Z + dz)] = 'minecraft:%s_fence[east=false,north=false,south=false,waterlogged=false,west=false]' % wood
    b.blocks[(X, y0 + 6, Z)] = 'minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]'

def light(b, mon, nation, keep):
    # где темно (там появились бы мобы), ставим свет: в памятнике фонарь, в своде светящийся блок в полу
    from collections import deque
    lamp = 'minecraft:lantern[hanging=false,waterlogged=false]'
    inset = 'minecraft:' + INSET[nation]
    for _ in range(400):
        floors, dark, dim = validate.lighting(b)
        dark = [p for p in dark if not (keep[0] <= p[0] <= keep[1] and keep[2] <= p[2] <= keep[3])]
        if not dark:
            break
        done = set()
        for p in dark:
            if keep[0] <= p[0] <= keep[1] and keep[2] <= p[2] <= keep[3]:
                continue
            if any(abs(p[0] - q[0]) + abs(p[2] - q[2]) + abs(p[1] - q[1]) < 12 for q in done):
                continue
            below = (p[0], p[1] - 1, p[2])
            if p in mon or below in mon:
                b.blocks[p] = lamp
            else:
                b.blocks[below] = inset
                if b.blocks.get(p, 'minecraft:air') != 'minecraft:air':
                    b.blocks[p] = 'minecraft:air'
            done.add(p)
    return

def main():
    src, out, nation = sys.argv[1], sys.argv[2], sys.argv[3]
    seed = int(sys.argv[4]) if len(sys.argv) > 4 else 1
    b = mcb.load(src)
    b.name = os.path.basename(out)
    info = cave(b, nation, seed)
    print(info)
    b.save_nbt(out + '.nbt', include_air=False)
    print(b.size(), len(b.blocks))

if __name__ == '__main__':
    main()
