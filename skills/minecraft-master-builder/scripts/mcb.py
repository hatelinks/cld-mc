#!/usr/bin/env python3
# mcb: библиотека для постройки в Minecraft Java 1.21.1 блок за блоком.
# Постройка описывается кодом (fill, set, крыши, двери), потом сохраняется в
# .nbt (ванильная структура), .mcfunction, .blueprint (Structurize), .schem, .litematic.
# Координаты: x на восток, y вверх, z на юг. Угол (0,0,0) это северо-западный нижний угол.
# Пример:
#   from mcb import Build
#   b = Build('house', mode='vanilla')
#   b.fill(0,0,0, 8,0,6, 'cobblestone')
#   b.walls(0,1,0, 8,4,6, 'spruce_planks')
#   b.gable_roof(-1,5,-1, 9,7, 'spruce_stairs', axis='x')
#   b.save_all('out/house')
import gzip, io, json, math, os, re, struct, sys
from collections import Counter, OrderedDict

HERE = os.path.dirname(os.path.abspath(__file__))
DATA_VERSION = 3955  # Minecraft 1.21.1
DIRS = {'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0), 'up': (0, 1, 0), 'down': (0, -1, 0)}
OPP = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west', 'up': 'down', 'down': 'up'}
CW = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north'}

_vanilla = None
def vanilla():
    global _vanilla
    if _vanilla is None:
        _vanilla = json.load(open(os.path.join(HERE, 'data', 'blocks_vanilla.json')))['blocks']
    return _vanilla

_pack = None
def pack():
    global _pack
    if _pack is None:
        p = os.path.join(HERE, 'data', 'blocks_pack.json')
        _pack = json.load(open(p))['mods'] if os.path.exists(p) else {}
    return _pack

def parse_state(s):
    # 'oak_stairs[facing=north]' -> ('minecraft:oak_stairs', {'facing':'north'})
    s = s.strip()
    m = re.match(r'^([a-z0-9_.\-]+:)?([a-z0-9_./\-]+)(\[(.*)\])?$', s)
    if not m:
        raise ValueError('не разобрать блок: %r' % s)
    ns = (m.group(1) or 'minecraft:')[:-1]
    props = OrderedDict()
    if m.group(4):
        for kv in m.group(4).split(','):
            kv = kv.strip()
            if not kv:
                continue
            k, v = kv.split('=', 1)
            props[k.strip()] = v.strip()
    return ns + ':' + m.group(2), props

def ns(name):
    # короткое имя в полное: stone_bricks -> minecraft:stone_bricks
    n = parse_state(name)[0]
    return n

def state_str(name, props):
    if not props:
        return name
    return '%s[%s]' % (name, ','.join('%s=%s' % (k, v) for k, v in sorted(props.items())))

def norm(block, **extra):
    # полное состояние: недостающие свойства ванильного блока берутся по умолчанию
    name, props = parse_state(block)
    props.update({k: str(v).lower() if isinstance(v, bool) else str(v) for k, v in extra.items()})
    if name.startswith('minecraft:'):
        info = vanilla().get(name[10:])
        if info and info.get('default'):
            full = dict(info['default'])
            full.update(props)
            props = full
    elif ':' in name:
        # у блоков модов в данных нет значений по умолчанию: ставим очевидные, как у ванильных аналогов
        ns, short = name.split(':', 1)
        st = pack().get(ns, {}).get('blocks', {}).get(short, {}).get('states', {})
        for k, v in MOD_DEFAULTS.items():
            if k in st and k not in props and v in st[k]:
                props[k] = v
    return state_str(name, props)

MOD_DEFAULTS = {'half': 'bottom', 'shape': 'straight', 'open': 'false', 'powered': 'false', 'waterlogged': 'false'}

def with_props(block, **extra):
    return norm(block, **extra)

# Слоты текстур Domum Ornamentum: какой ключ textureData за что отвечает (из классов мода 1.0.228)
DO_SLOTS = {
    'timber': {'frame': 'minecraft:block/oak_planks', 'center': 'minecraft:block/dark_oak_planks'},
    'shingle': {'roof': 'minecraft:block/clay', 'support': 'minecraft:block/oak_planks'},
    'shingle_slab': {'roof': 'minecraft:block/oak_planks', 'support': 'minecraft:block/dark_oak_planks',
                     'cover': 'minecraft:block/acacia_planks'},
    'paperwall': {'frame': 'minecraft:block/oak_planks', 'center': 'minecraft:block/dark_oak_planks'},
    'fancy': {'frame': 'minecraft:block/oak_planks', 'center': 'minecraft:block/acacia_planks'},
    'light': {'frame': 'minecraft:block/oak_planks', 'center': 'minecraft:block/glowstone'},
    'single': {'material': 'minecraft:block/oak_planks'},
}
DO_KIND = {}
for n in ['plain', 'framed', 'double_crossed', 'side_framed', 'side_framed_horizontal', 'up_gated', 'down_gated',
          'one_crossed_lr', 'one_crossed_rl', 'horizontal_plain', 'dynamic_timberframe']:
    DO_KIND[n] = 'timber'
for n in ['shingle', 'shingle_flat', 'shingle_flat_lower']:
    DO_KIND[n] = 'shingle'
DO_KIND['shingle_slab'] = 'shingle_slab'
for n in ['blockpaperwall', 'blocktiledpaperwall']:
    DO_KIND[n] = 'paperwall'
for n in ['fancy_door', 'fancy_trapdoors']:
    DO_KIND[n] = 'fancy'
for n in ['center_light', 'crossed_light', 'fancy_light', 'four_light', 'framed_light', 'horizontal_light', 'vertical_light']:
    DO_KIND[n] = 'light'
for n in ['panel', 'post', 'blockpillar', 'blockypillar', 'squarepillar', 'dark_brick', 'dark_brick_stair', 'light_brick',
          'light_brick_stair', 'vanilla_doors_compat', 'vanilla_fence_compat', 'vanilla_fence_gate_compat',
          'vanilla_slab_compat', 'vanilla_stairs_compat', 'vanilla_trapdoors_compat', 'vanilla_wall_compat']:
    DO_KIND[n] = 'single'
DO_TE = 'domum_ornamentum:materially_retexturable'

def do_nbt(block, **slots):
    # textureData для блока Domum Ornamentum: do_nbt('domum_ornamentum:shingle', roof='minecraft:bricks', support='minecraft:spruce_planks')
    name, _ = parse_state(block)
    short = name.split(':', 1)[1]
    kind = DO_KIND.get(short)
    if not kind:
        return None
    td = {}
    for k, v in slots.items():
        if k not in DO_SLOTS[kind]:
            raise ValueError('у %s нет слота %s, есть: %s' % (short, k, ', '.join(DO_SLOTS[kind])))
        td[DO_SLOTS[kind][k]] = parse_state(v)[0]
    for k, key in DO_SLOTS[kind].items():
        if key not in td and k != 'cover':
            raise ValueError('для %s нужен слот %s' % (short, k))
    return {'id': DO_TE, 'textureData': td}

class Build:
    def __init__(self, name='build', mode='vanilla', author='Claude'):
        self.name = name
        self.mode = mode
        self.author = author
        self.blocks = {}   # (x,y,z) -> state string
        self.nbt = {}      # (x,y,z) -> dict блочной сущности (без x,y,z)
        self.notes = []
        self.anchor = None

    # ---------- базовые операции ----------
    def set(self, x, y, z, block, nbt=None, **props):
        p = (int(x), int(y), int(z))
        if block is None:
            self.blocks.pop(p, None); self.nbt.pop(p, None); return
        st = norm(block, **props)
        self.blocks[p] = st
        if nbt is not None:
            self.nbt[p] = nbt
        else:
            self.nbt.pop(p, None)

    def get(self, x, y, z):
        return self.blocks.get((x, y, z))

    def name_at(self, x, y, z):
        s = self.blocks.get((x, y, z))
        return parse_state(s)[0] if s else None

    def fill(self, x1, y1, z1, x2, y2, z2, block, hollow=False, replace=None, nbt=None, **props):
        xa, xb = sorted((x1, x2)); ya, yb = sorted((y1, y2)); za, zb = sorted((z1, z2))
        for x in range(xa, xb + 1):
            for y in range(ya, yb + 1):
                for z in range(za, zb + 1):
                    if hollow and xa < x < xb and ya < y < yb and za < z < zb:
                        continue
                    if replace is not None:
                        cur = self.name_at(x, y, z)
                        if parse_state(replace)[0] != (cur or 'minecraft:air'):
                            continue
                    self.set(x, y, z, block, nbt=dict(nbt) if nbt else None, **props)

    def clear(self, x1, y1, z1, x2, y2, z2):
        self.fill(x1, y1, z1, x2, y2, z2, 'air')

    def walls(self, x1, y1, z1, x2, y2, z2, block, **props):
        # четыре стены по периметру прямоугольника, без пола и потолка
        xa, xb = sorted((x1, x2)); za, zb = sorted((z1, z2))
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for x in range(xa, xb + 1):
                self.set(x, y, za, block, **props); self.set(x, y, zb, block, **props)
            for z in range(za, zb + 1):
                self.set(xa, y, z, block, **props); self.set(xb, y, z, block, **props)

    def pillar(self, x, z, y1, y2, block, **props):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            self.set(x, y, z, block, **props)

    def line(self, p1, p2, block, **props):
        (x1, y1, z1), (x2, y2, z2) = p1, p2
        n = max(abs(x2 - x1), abs(y2 - y1), abs(z2 - z1), 1)
        for i in range(n + 1):
            t = i / n
            self.set(round(x1 + (x2 - x1) * t), round(y1 + (y2 - y1) * t), round(z1 + (z2 - z1) * t), block, **props)

    def circle(self, cx, y, cz, r, block, filled=False, **props):
        # круг радиуса r (центр в блоке), для башен и клумб
        for x in range(cx - r - 1, cx + r + 2):
            for z in range(cz - r - 1, cz + r + 2):
                d = math.hypot(x - cx, z - cz)
                if (d <= r + 0.5 and (filled or d >= r - 0.5)):
                    self.set(x, y, z, block, **props)

    def cylinder(self, cx, y1, cz, r, y2, block, filled=False, **props):
        for y in range(y1, y2 + 1):
            self.circle(cx, y, cz, r, block, filled=filled, **props)

    def dome(self, cx, y, cz, r, block, **props):
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                for dy in range(0, r + 1):
                    d = math.sqrt(dx * dx + dy * dy + dz * dz)
                    if r - 0.5 <= d <= r + 0.5:
                        self.set(cx + dx, y + dy, cz + dz, block, **props)

    def scatter(self, cells, blocks, seed=1):
        # заполнение по списку клеток смесью блоков: blocks = [('stone_bricks',60),('cracked_stone_bricks',25),...]
        import random
        rnd = random.Random(seed)
        names = [b for b, _ in blocks]; w = [wt for _, wt in blocks]
        for c in cells:
            self.set(*c, rnd.choices(names, w)[0])

    def gradient(self, cells, steps, seed=1, axis='y', spread=1.2, only=None):
        # плавный градиент кластерами, а не полосами и не "оспой": steps от низа к верху (или вдоль axis),
        # например ['mossy_cobblestone', 'cobblestone', 'stone_bricks']; spread ширина перехода в шагах.
        # only: менять только клетки с этим блоком (например только стены, не окна)
        cells = [c for c in cells if only is None or self.name_at(*c) == ns(only)]
        if not cells or not steps:
            return
        i = 'xyz'.index(axis)
        lo = min(c[i] for c in cells); hi = max(c[i] for c in cells)
        span = max(1, hi - lo)
        def noise(x, y, z):
            # гладкий шум: сумма синусов с размером пятна 3-5 блоков
            return (math.sin(x * 0.9 + seed) + math.sin(z * 0.8 + seed * 2.1) + math.sin(y * 1.3 + x * 0.4 + seed * 0.7)) / 3
        for c in cells:
            t = (c[i] - lo) / span * (len(steps) - 1)
            t += noise(*c) * spread * 0.5
            k = min(len(steps) - 1, max(0, int(round(t))))
            name, props = parse_state(self.get(*c))
            new = ns(steps[k])
            if '[' not in steps[k] and props:
                self.set(*c, new, **props)
            else:
                self.set(*c, new)

    def wear(self, cells, block, variants, seed=1, low=3, corner=0.35):
        # износ по логике: варианты блока (мшистый, потрескавшийся) гуще у земли и на углах, выше реже
        import random
        rnd = random.Random(seed)
        cells = [c for c in cells if self.name_at(*c) == ns(block)]
        if not cells:
            return
        y0 = min(c[1] for c in cells)
        xs = [c[0] for c in cells]; zs = [c[2] for c in cells]
        x1, x2, z1, z2 = min(xs), max(xs), min(zs), max(zs)
        for c in cells:
            h = c[1] - y0
            p = max(0.0, 0.6 - h * (0.6 / low))
            if c[0] in (x1, x2) or c[2] in (z1, z2):
                if (c[0] in (x1, x2)) and (c[2] in (z1, z2)):
                    p = max(p, corner)
            if rnd.random() < p:
                self.set(*c, rnd.choice(variants))

    def cells(self, x1, y1, z1, x2, y2, z2, only=None):
        out = []
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    if only is None or self.name_at(x, y, z) == parse_state(only)[0]:
                        out.append((x, y, z))
        return out

    # ---------- сложные элементы ----------
    def door(self, x, y, z, block, facing, hinge='left', open_=False):
        # facing: куда смотрит игрок, выходя наружу через дверь
        self.set(x, y, z, block, facing=facing, half='lower', hinge=hinge, open=open_, powered='false')
        self.set(x, y + 1, z, block, facing=facing, half='upper', hinge=hinge, open=open_, powered='false')

    def bed(self, x, y, z, block, facing):
        # facing: от ног к изголовью; (x,y,z) это ноги
        dx, _, dz = DIRS[facing]
        self.set(x, y, z, block, facing=facing, part='foot', occupied='false')
        self.set(x + dx, y, z + dz, block, facing=facing, part='head', occupied='false')

    def tall(self, x, y, z, block, **props):
        # двухблочные растения: lilac, rose_bush, peony, sunflower, tall_grass, large_fern
        self.set(x, y, z, block, half='lower', **props)
        self.set(x, y + 1, z, block, half='upper', **props)

    def stairs(self, x, y, z, block, facing, half='bottom', shape='straight'):
        # facing: в какую сторону ступенька поднимается (высокая сторона)
        self.set(x, y, z, block, facing=facing, half=half, shape=shape, waterlogged='false')

    def gable_roof(self, x1, y, z1, x2, z2, stair, axis='x', ridge=None, fill=None, gable=None, top_slab=True):
        # двускатная крыша над прямоугольником x1..x2, z1..z2 (уже со свесами), конёк вдоль оси axis.
        # stair: ступени ската; ridge: блок конька (по умолчанию плита того же дерева, если есть)
        # fill: чем заполнить фронтоны (треугольники на торцах); gable: те же торцы, отодвинутые внутрь на 1
        xa, xb = sorted((x1, x2)); za, zb = sorted((z1, z2))
        name = parse_state(stair)[0]
        slab = ridge or name.replace('_stairs', '_slab')
        if axis == 'x':
            lo, hi = za, zb; fa, fb = 'south', 'north'   # южный скат поднимается к северу
        else:
            lo, hi = xa, xb; fa, fb = 'east', 'west'
        width = hi - lo + 1
        steps = width // 2
        for i in range(steps):
            yy = y + i
            for t in (range(xa, xb + 1) if axis == 'x' else range(za, zb + 1)):
                a = (t, yy, lo + i) if axis == 'x' else (lo + i, yy, t)
                b = (t, yy, hi - i) if axis == 'x' else (hi - i, yy, t)
                self.stairs(*a, stair, facing=fa)
                self.stairs(*b, stair, facing=fb)
                # перевёрнутая ступень под скатом: толщина и аккуратный свес изнутри
                if i > 0:
                    a2 = (a[0], yy - 1, a[2]); b2 = (b[0], yy - 1, b[2])
                    if not self.get(*a2):
                        self.stairs(*a2, stair, facing=fb if axis == 'x' else fb, half='top')
                    if not self.get(*b2):
                        self.stairs(*b2, stair, facing=fa, half='top')
        if width % 2 == 1:
            yy = y + steps
            for t in (range(xa, xb + 1) if axis == 'x' else range(za, zb + 1)):
                c = (t, yy, lo + steps) if axis == 'x' else (lo + steps, yy, t)
                if top_slab:
                    self.set(*c, slab, type='bottom', waterlogged='false')
        if fill:
            # фронтоны на торцах (сразу за свесом внутрь)
            ends = (xa + 1, xb - 1) if axis == 'x' else (za + 1, zb - 1)
            for e in ends:
                for i in range(1, steps + (width % 2)):
                    for s in range(lo + i, hi - i + 1):
                        p = (e, y + i - 1, s) if axis == 'x' else (s, y + i - 1, e)
                        if not self.get(*p):
                            self.set(*p, fill)

    def hip_roof(self, x1, y, z1, x2, z2, stair, top=None):
        # вальмовая крыша: скаты со всех четырёх сторон, углы внешними ступенями
        xa, xb = sorted((x1, x2)); za, zb = sorted((z1, z2))
        i = 0
        while xa + i <= xb - i and za + i <= zb - i:
            yy = y + i
            ax, bx, az, bz = xa + i, xb - i, za + i, zb - i
            if ax == bx or az == bz:
                for x in range(ax, bx + 1):
                    for z in range(az, bz + 1):
                        self.set(x, yy, z, top or parse_state(stair)[0].replace('_stairs', '_slab'), type='bottom', waterlogged='false')
                break
            for x in range(ax + 1, bx):
                self.stairs(x, yy, az, stair, 'south'); self.stairs(x, yy, bz, stair, 'north')
            for z in range(az + 1, bz):
                self.stairs(ax, yy, z, stair, 'east'); self.stairs(bx, yy, z, stair, 'west')
            self.stairs(ax, yy, az, stair, 'south', shape='outer_right')
            self.stairs(bx, yy, az, stair, 'south', shape='outer_left')
            self.stairs(ax, yy, bz, stair, 'north', shape='outer_left')
            self.stairs(bx, yy, bz, stair, 'north', shape='outer_right')
            i += 1

    def window(self, x, y, z, w, h, axis, glass='glass_pane', sill=None, lintel=None, shutters=None, out='south'):
        # окно в стене: axis='x' (стена вдоль x) или 'z'; out: наружная сторона
        for i in range(w):
            for j in range(h):
                p = (x + i, y + j, z) if axis == 'x' else (x, y + j, z + i)
                self.set(*p, glass)
        dx, _, dz = DIRS[out]
        if sill:
            for i in range(w):
                p = (x + i + dx, y - 1, z + dz) if axis == 'x' else (x + dx, y - 1, z + i + dz)
                self.set(*p, sill, **({'facing': OPP[out], 'half': 'top', 'shape': 'straight'} if 'stairs' in sill else {}))
        if lintel:
            for i in range(-1, w + 1):
                p = (x + i, y + h, z) if axis == 'x' else (x, y + h, z + i)
                self.set(*p, lintel)
        if shutters:
            left = (x - 1 + dx, y, z + dz) if axis == 'x' else (x + dx, y, z - 1 + dz)
            right = (x + w + dx, y, z + dz) if axis == 'x' else (x + dx, y, z + w + dz)
            for j in range(h):
                for p, hg in ((left, 'left'), (right, 'right')):
                    self.set(p[0], p[1] + j, p[2], shutters, facing=out, half='bottom', open='true', powered='false', waterlogged='false')

    # ---------- Domum Ornamentum (режим сборки) ----------
    def do(self, x, y, z, block, slots=None, **props):
        name, p0 = parse_state(block)
        if not name.startswith('domum_ornamentum:'):
            name = 'domum_ornamentum:' + name.split(':')[-1]
        props = dict(p0, **props)
        self.set(x, y, z, state_str(name, {k: str(v) for k, v in props.items()}), nbt=do_nbt(name, **(slots or {})))

    def do_fill(self, x1, y1, z1, x2, y2, z2, block, slots=None, **props):
        for c in self.cells(x1, y1, z1, x2, y2, z2):
            self.do(*c, block, slots=slots, **props)

    # ---------- преобразования ----------
    def bounds(self):
        if not self.blocks:
            return (0, 0, 0), (0, 0, 0)
        xs = [p[0] for p in self.blocks]; ys = [p[1] for p in self.blocks]; zs = [p[2] for p in self.blocks]
        return (min(xs), min(ys), min(zs)), (max(xs), max(ys), max(zs))

    def size(self):
        (a, b, c), (d, e, f) = self.bounds()
        return d - a + 1, e - b + 1, f - c + 1

    def normalized(self):
        # копия со сдвигом в (0,0,0)
        (a, b, c), _ = self.bounds()
        nb = Build(self.name, self.mode, self.author)
        for (x, y, z), s in self.blocks.items():
            nb.blocks[(x - a, y - b, z - c)] = s
        for (x, y, z), t in self.nbt.items():
            nb.nbt[(x - a, y - b, z - c)] = t
        nb.notes = list(self.notes)
        if self.anchor:
            nb.anchor = (self.anchor[0] - a, self.anchor[1] - b, self.anchor[2] - c)
        return nb

    def mirror_x(self, x1, x2, cx):
        # отражение блоков с x в [x1,x2] относительно плоскости x=cx (для симметричных фасадов)
        flip = {'east': 'west', 'west': 'east'}
        for (x, y, z), s in list(self.blocks.items()):
            if x1 <= x <= x2:
                name, props = parse_state(s)
                if 'facing' in props: props['facing'] = flip.get(props['facing'], props['facing'])
                if 'hinge' in props: props['hinge'] = 'right' if props['hinge'] == 'left' else 'left'
                if props.get('shape', '').startswith(('inner_', 'outer_')):
                    a, b = props['shape'].split('_')
                    props['shape'] = a + '_' + ('right' if b == 'left' else 'left')
                for side in ('east', 'west'):
                    pass
                if 'east' in props and 'west' in props:
                    props['east'], props['west'] = props['west'], props['east']
                self.blocks[(2 * cx - x, y, z)] = state_str(name, props)
                if (x, y, z) in self.nbt:
                    self.nbt[(2 * cx - x, y, z)] = dict(self.nbt[(x, y, z)])

    # ---------- вывод ----------
    def palette_and_cells(self, include_air=True):
        if getattr(self, 'auto_shapes', True):
            import shapes
            shapes.finalize(self)
        nb = self.normalized()
        sx, sy, sz = nb.size()
        pal = OrderedDict()
        if include_air:
            pal['minecraft:air'] = 0
        cells = []
        for y in range(sy):
            for z in range(sz):
                for x in range(sx):
                    s = nb.blocks.get((x, y, z))
                    if s is None:
                        if not include_air:
                            continue
                        s = 'minecraft:air'
                    if s not in pal:
                        pal[s] = len(pal)
                    cells.append(((x, y, z), pal[s], nb.nbt.get((x, y, z))))
        return nb, (sx, sy, sz), pal, cells

    def save_nbt(self, path, include_air=True):
        # ванильный структурный файл: /place template, блок структуры, папка generated/<ns>/structure
        import nbtlib
        from nbtlib import Compound, List, Int, String
        nb, (sx, sy, sz), pal, cells = self.palette_and_cells(include_air)
        palette = List[Compound]()
        for s in pal:
            name, props = parse_state(s)
            c = Compound({'Name': String(name)})
            if props:
                c['Properties'] = Compound({k: String(v) for k, v in props.items()})
            palette.append(c)
        blocks = List[Compound]()
        for (x, y, z), idx, te in cells:
            c = Compound({'pos': List[Int]([Int(x), Int(y), Int(z)]), 'state': Int(idx)})
            if te:
                c['nbt'] = to_nbt(te)
            blocks.append(c)
        root = Compound({'DataVersion': Int(DATA_VERSION), 'size': List[Int]([Int(sx), Int(sy), Int(sz)]),
                         'palette': palette, 'blocks': blocks, 'entities': List[Compound]()})
        f = nbtlib.File(root)
        f.save(path, gzipped=True)
        return path

    def hut(self, kind, x, y, z, facing='north', ground_y=None, pack='', tags=()):
        # блок хижины MineColonies: якорь чертежа, по нему колония узнаёт здание
        # kind как в ID: citizen, builder, townhall, tavern... ground_y это высота земли снаружи
        self.set(x, y, z, 'minecolonies:blockhut' + kind, facing=facing, nbt={'id': 'minecolonies:colonybuilding'})
        self.anchor = (x, y, z)
        self.hut_meta = {'ground': ground_y, 'pack': pack, 'tags': list(tags)}

    def save_blueprint(self, path, anchor=None):
        # формат Structurize (MineColonies): вставка инструментом сборки и Scan Tool
        import nbtlib
        from nbtlib import Compound, List, Int, String, Short, Byte, IntArray
        nb, (sx, sy, sz), pal, cells = self.palette_and_cells(True)
        shorts = [idx for _, idx, _ in cells]
        if len(shorts) % 2:
            shorts.append(0)
        ints = []
        for i in range(0, len(shorts), 2):
            v = (shorts[i] << 16) | shorts[i + 1]
            if v >= 1 << 31:
                v -= 1 << 32
            ints.append(v)
        palette = List[Compound]()
        mods = set()
        for s in pal:
            name, props = parse_state(s)
            if not name.startswith('minecraft:'):
                mods.add(name.split(':')[0])
            c = Compound({'Name': String(name)})
            if props:
                c['Properties'] = Compound({k: String(v) for k, v in props.items()})
            palette.append(c)
        a = anchor or nb.anchor or (sx // 2, 0, sz // 2)
        meta = getattr(self, 'hut_meta', None)
        tes = List[Compound]()
        for (x, y, z), idx, te in cells:
            if meta and (x, y, z) == tuple(a):
                # данные чертежа в хижине, как в чертежах MineColonies
                (bx, by, bz), _ = self.bounds()
                tm = []
                if meta['ground'] is not None:
                    tm.append({'tagPos': {'x': 0, 'y': meta['ground'] - by - a[1], 'z': 0}, 'tagNameList': [{'tagName': 'groundlevel'}]})
                for tx, ty, tz, tn in meta['tags']:
                    tm.append({'tagPos': {'x': tx - bx - a[0], 'y': ty - by - a[1], 'z': tz - bz - a[2]}, 'tagNameList': [{'tagName': tn}]})
                base = os.path.basename(path).rsplit('.', 1)[0]
                te = dict(te or {})
                te['blueprintDataProvider'] = {'corner1': {'x': -a[0], 'y': -a[1], 'z': -a[2]},
                    'corner2': {'x': sx - 1 - a[0], 'y': sy - 1 - a[1], 'z': sz - 1 - a[2]},
                    'path': base + '.blueprint', 'schematicName': base, 'posTagMap': tm, 'pack': meta['pack']}
            if te:
                c = to_nbt(te); c['x'] = Int(x); c['y'] = Int(y); c['z'] = Int(z)
                tes.append(c)
        root = Compound({
            'size_x': Short(sx), 'size_y': Short(sy), 'size_z': Short(sz),
            'name': String(self.name), 'version': Byte(1), 'mcversion': Int(DATA_VERSION),
            'required_mods': List[String]([String(m) for m in sorted(mods)]),
            'palette': palette, 'blocks': IntArray(ints), 'tile_entities': tes, 'entities': List[Compound](),
            'optional_data': Compound({'structurize': Compound({'primary_offset': Compound(
                {'x': Int(a[0]), 'y': Int(a[1]), 'z': Int(a[2])})})}),
        })
        nbtlib.File(root).save(path, gzipped=True)
        return path

    def save_schem(self, path):
        # Sponge Schematic v2 (WorldEdit, FAWE, Axiom): необязательный формат
        import nbtlib
        from nbtlib import Compound, List, Int, String, Short, ByteArray, IntArray
        nb, (sx, sy, sz), pal, cells = self.palette_and_cells(True)
        data = bytearray()
        bes = List[Compound]()
        for (x, y, z), idx, te in cells:
            v = idx
            while True:
                b = v & 0x7f; v >>= 7
                if v:
                    data.append(b | 0x80)
                else:
                    data.append(b); break
            if te:
                c = to_nbt({k: v2 for k, v2 in te.items() if k != 'id'})
                c['Id'] = String(te['id']); c['Pos'] = IntArray([x, y, z])
                bes.append(c)
        root = Compound({'Version': Int(2), 'DataVersion': Int(DATA_VERSION), 'Width': Short(sx), 'Height': Short(sy),
                         'Length': Short(sz), 'PaletteMax': Int(len(pal)),
                         'Palette': Compound({s: Int(i) for s, i in pal.items()}),
                         'BlockData': ByteArray([b - 256 if b > 127 else b for b in data]), 'BlockEntities': bes,
                         'Offset': IntArray([0, 0, 0])})
        nbtlib.File(root, root_name='Schematic').save(path, gzipped=True)
        return path

    def save_litematic(self, path):
        # Litematica: нужен пакет litemapy (pip install litemapy); блочные сущности не переносятся
        from litemapy import Region, BlockState
        nb, (sx, sy, sz), pal, cells = self.palette_and_cells(False)
        reg = Region(0, 0, 0, sx, sy, sz)
        cache = {}
        for (x, y, z), idx, te in cells:
            s = list(pal)[idx]
            if s not in cache:
                name, props = parse_state(s)
                cache[s] = BlockState(name, **props)
            reg[x, y, z] = cache[s]
        schem = reg.as_schematic(name=self.name, author=self.author, description='mcb')
        schem.save(path)
        return path

    def mcfunction_lines(self, origin='~ ~ ~'):
        # сначала опорные блоки, потом навесные (факелы, фонари, двери, растения), чтобы ничего не отвалилось
        if getattr(self, 'auto_shapes', True):
            import shapes
            shapes.finalize(self)
        nb = self.normalized()
        ox, oy, oz = origin.split()
        def coord(base, d):
            if base.startswith(('~', '^')):
                rest = base[1:]
                return base[0] + str((int(rest) if rest else 0) + d) if (rest or d) else base[0]
            return str(int(base) + d)
        def pos(x, y, z):
            return '%s %s %s' % (coord(ox, x), coord(oy, y), coord(oz, z))
        fragile = re.compile(r'(torch|lantern|door|carpet|button|lever|pressure_plate|sign|banner|flower|sapling|'
                             r'grass|fern|rail|ladder|vine|candle|bed|chain|pot|head|skull|petals|lily|bush|tall_|'
                             r'rose|tulip|orchid|allium|bluet|daisy|cornflower|poppy|dandelion|lilac|peony|sunflower|'
                             r'redstone|repeater|comparator|snow$|item_frame|amethyst_cluster|bud|coral|kelp|seagrass|'
                             r'water|lava|campfire|scaffolding|cake|sea_pickle|dripleaf|moss_carpet|glow_lichen|'
                             r'hanging_roots|spore_blossom|sculk_vein|tripwire|string)')
        solid, soft = [], []
        for (x, y, z) in sorted(nb.blocks, key=lambda p: (p[1], p[2], p[0])):
            s = nb.blocks[(x, y, z)]
            (soft if fragile.search(parse_state(s)[0].split(':')[1]) else solid).append((x, y, z))
        lines = []
        # склейка одинаковых блоков по x в fill (без блочных сущностей)
        def emit(cellsl):
            done = set()
            for (x, y, z) in cellsl:
                if (x, y, z) in done:
                    continue
                s = nb.blocks[(x, y, z)]
                te = nb.nbt.get((x, y, z))
                if te:
                    data = snbt({k: v for k, v in te.items() if k != 'id'})
                    lines.append('setblock %s %s%s replace' % (pos(x, y, z), s, data))
                    done.add((x, y, z)); continue
                x2 = x
                while (x2 + 1, y, z) in nb.blocks and nb.blocks[(x2 + 1, y, z)] == s and (x2 + 1, y, z) not in nb.nbt \
                        and (x2 + 1, y, z) in set_cells:
                    x2 += 1
                for xx in range(x, x2 + 1):
                    done.add((xx, y, z))
                if x2 == x:
                    lines.append('setblock %s %s replace' % (pos(x, y, z), s))
                else:
                    lines.append('fill %s %s %s replace' % (pos(x, y, z), pos(x2, y, z), s))
        set_cells = set(solid)
        emit(solid)
        set_cells = set(soft)
        emit(soft)
        return lines

    def save_mcfunction(self, path, origin='~ ~ ~', clear=True):
        nb = self.normalized()
        sx, sy, sz = nb.size()
        head = ['# %s: %dx%dx%d, Minecraft 1.21.1. Запуск: /function <namespace>:<имя> стоя в северо-западном нижнем углу' % (
            self.name, sx, sy, sz)]
        if clear:
            o = origin.split()
            head.append('fill %s %s %s %s %s %s air' % (o[0], o[1], o[2],
                        (o[0] + str(sx - 1)) if o[0] == '~' else str(int(o[0]) + sx - 1),
                        (o[1] + str(sy - 1)) if o[1] == '~' else str(int(o[1]) + sy - 1),
                        (o[2] + str(sz - 1)) if o[2] == '~' else str(int(o[2]) + sz - 1)))
            if sx * sy * sz > 32768:
                head[-1] = '# объём больше 32768 блоков: очистите место частями, fill не возьмёт всё сразу'
        lines = head + self.mcfunction_lines(origin)
        open(path, 'w').write('\n'.join(lines) + '\n')
        return path

    def save_datapack(self, path_zip, namespace='mmb'):
        # датапак: структура для /place template <ns>:<имя> и функция /function <ns>:<имя>
        import zipfile, tempfile
        nm = re.sub(r'[^a-z0-9_]', '_', self.name.lower())
        tmp = tempfile.mkdtemp()
        nbtp = self.save_nbt(os.path.join(tmp, nm + '.nbt'))
        fnp = self.save_mcfunction(os.path.join(tmp, nm + '.mcfunction'))
        with zipfile.ZipFile(path_zip, 'w', zipfile.ZIP_DEFLATED) as z:
            z.writestr('pack.mcmeta', json.dumps({'pack': {'pack_format': 48, 'description': 'mmb: ' + self.name}}))
            z.write(nbtp, 'data/%s/structure/%s.nbt' % (namespace, nm))
            z.write(fnp, 'data/%s/function/%s.mcfunction' % (namespace, nm))
        return path_zip

    def save_all(self, base, formats=('nbt', 'mcfunction', 'blueprint', 'datapack', 'materials', 'layers', 'png'), namespace='mmb'):
        os.makedirs(os.path.dirname(os.path.abspath(base)), exist_ok=True)
        out = {}
        if 'nbt' in formats: out['nbt'] = self.save_nbt(base + '.nbt')
        if 'mcfunction' in formats: out['mcfunction'] = self.save_mcfunction(base + '.mcfunction')
        if 'blueprint' in formats: out['blueprint'] = self.save_blueprint(base + '.blueprint')
        if 'datapack' in formats: out['datapack'] = self.save_datapack(base + '_datapack.zip', namespace)
        if 'schem' in formats: out['schem'] = self.save_schem(base + '.schem')
        if 'litematic' in formats:
            try:
                out['litematic'] = self.save_litematic(base + '.litematic')
            except ImportError:
                print('litemapy не установлен: .litematic пропущен (pip install litemapy)')
        if 'materials' in formats:
            import materials
            txt = materials.report(self)
            open(base + '_materials.txt', 'w').write(txt); out['materials'] = base + '_materials.txt'
        if 'layers' in formats:
            open(base + '_layers.txt', 'w').write(self.layers_text()); out['layers'] = base + '_layers.txt'
        if 'png' in formats:
            try:
                import render
                out['png'] = render.render(self, base + '.png')
            except ImportError as e:
                print('превью пропущено:', e)
        json.dump({'name': self.name, 'mode': self.mode, 'size': self.size(), 'blocks': len(self.blocks),
                   'files': out, 'notes': self.notes}, open(base + '_info.json', 'w'), ensure_ascii=False, indent=1)
        return out

    def layers_text(self, symbols=None, by_name=True, region=None):
        # послойные планы: каждый слой y, строки с севера на юг, столбцы с запада на восток.
        # by_name: один символ на блок (без состояний: ступени, панели и листва не плодят легенду);
        # region=(x1,z1,x2,z2) вырезать часть плана. Символы двухзначные, если блоков больше 80.
        nb = self.normalized()
        sx, sy, sz = nb.size()
        key = (lambda s: parse_state(s)[0].replace('minecraft:', '')) if by_name else (lambda s: s)
        counts = Counter(key(s) for s in nb.blocks.values())
        chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789#$%&*+=@^~<>/|!;:'
        two = len(counts) > len(chars)
        pool = [a + b for a in chars[:40] for b in chars[:40]] if two else list(chars)
        legend = OrderedDict()
        for s, _ in counts.most_common():
            if symbols and s in symbols:
                legend[s] = symbols[s]
        free = [c for c in pool if c not in legend.values()]
        for s, _ in counts.most_common():
            if s not in legend:
                legend[s] = free.pop(0)
        w = 2 if two else 1
        x1, z1, x2, z2 = region or (0, 0, sx - 1, sz - 1)
        out = ['%s: %d x %d x %d (X восток, Y вверх, Z юг). Север сверху, запад слева. "%s" пусто. '
               'Координаты от северо-западного нижнего угла файла (0,0,0)' % (self.name, sx, sy, sz, '.' * w), '']
        out.append('Легенда (блок: сколько):')
        for s, c in legend.items():
            out.append('  %s  %s  %d' % (c, s, counts[s]))
        for y in range(sy):
            out.append('')
            out.append('Слой y=%d' % y)
            out.append('    ' + ''.join(str(x % 10).ljust(w) for x in range(x1, x2 + 1)))
            for z in range(z1, z2 + 1):
                row = ''.join(legend[key(nb.blocks[(x, y, z)])] if (x, y, z) in nb.blocks else '.' * w for x in range(x1, x2 + 1))
                out.append('%3d %s' % (z, row))
        return '\n'.join(out) + '\n'

def to_nbt(obj):
    from nbtlib import Compound, List, Int, String, Byte, Double, Float, Long
    from nbtlib.tag import Base
    if isinstance(obj, Base):
        return obj
    if isinstance(obj, dict):
        return Compound({k: to_nbt(v) for k, v in obj.items()})
    if isinstance(obj, bool):
        return Byte(1 if obj else 0)
    if isinstance(obj, int):
        return Int(obj)
    if isinstance(obj, float):
        return Double(obj)
    if isinstance(obj, (list, tuple)):
        items = [to_nbt(v) for v in obj]
        return List(items) if items else List[String]()
    return String(str(obj))

def snbt(obj):
    if isinstance(obj, dict):
        return '{' + ','.join('%s:%s' % (k if re.match(r'^[A-Za-z0-9_.+\-]+$', k) else json.dumps(k), snbt(v))
                              for k, v in obj.items()) + '}'
    if isinstance(obj, bool):
        return '1b' if obj else '0b'
    if isinstance(obj, (int, float)):
        return str(obj)
    if isinstance(obj, (list, tuple)):
        return '[' + ','.join(snbt(v) for v in obj) + ']'
    return json.dumps(str(obj))

def load(path):
    # читает .nbt (структура), .blueprint, .schem в Build: для разбора чужих построек
    import nbtlib
    t = nbtlib.load(path)
    b = Build(os.path.splitext(os.path.basename(path))[0])
    def st(c):
        n = str(c['Name']); p = {str(k): str(v) for k, v in c.get('Properties', {}).items()}
        return state_str(n, p)
    if 'size_x' in t:
        pal = [st(c) for c in t['palette']]
        sx, sy, sz = int(t['size_x']), int(t['size_y']), int(t['size_z'])
        arr = [int(v) & 0xffffffff for v in t['blocks']]
        i = 0
        for y in range(sy):
            for z in range(sz):
                for x in range(sx):
                    v = arr[i // 2]; s = (v >> 16) & 0xffff if i % 2 == 0 else v & 0xffff
                    i += 1
                    if pal[s] != 'minecraft:air':
                        b.blocks[(x, y, z)] = pal[s]
        for te in t.get('tile_entities', []):
            p = (int(te['x']), int(te['y']), int(te['z']))
            b.nbt[p] = {str(k): from_nbt(v) for k, v in te.items() if k not in ('x', 'y', 'z')}
        try:
            o = t['optional_data']['structurize']['primary_offset']
            b.anchor = (int(o['x']), int(o['y']), int(o['z']))
        except Exception:
            pass
    elif 'palette' in t and 'blocks' in t:
        pal = [st(c) for c in t['palette']]
        for c in t['blocks']:
            x, y, z = [int(v) for v in c['pos']]
            s = pal[int(c['state'])]
            if s != 'minecraft:air':
                b.blocks[(x, y, z)] = s
                if 'nbt' in c:
                    b.nbt[(x, y, z)] = from_nbt(c['nbt'])
    elif 'Palette' in t:
        inv = {int(v): str(k) for k, v in t['Palette'].items()}
        W, H, L = int(t['Width']), int(t['Height']), int(t['Length'])
        data = bytes(int(x) & 0xff for x in t['BlockData'])
        i = 0; n = 0
        while i < len(data):
            v = 0; s = 0
            while True:
                bb = data[i]; i += 1; v |= (bb & 0x7f) << s; s += 7
                if not bb & 0x80:
                    break
            x = n % W; z = (n // W) % L; y = n // (W * L); n += 1
            if inv[v] != 'minecraft:air':
                b.blocks[(x, y, z)] = norm(inv[v])
    else:
        raise ValueError('неизвестный формат: ' + path)
    return b

def from_nbt(v):
    try:
        import nbtlib
        if isinstance(v, nbtlib.Compound):
            return {str(k): from_nbt(x) for k, x in v.items()}
        if isinstance(v, nbtlib.List):
            return [from_nbt(x) for x in v]
        if isinstance(v, (nbtlib.String,)):
            return str(v)
        if isinstance(v, (nbtlib.Int, nbtlib.Short, nbtlib.Byte, nbtlib.Long)):
            return int(v)
        if isinstance(v, (nbtlib.Float, nbtlib.Double)):
            return float(v)
    except Exception:
        pass
    return v

if __name__ == '__main__':
    # python3 mcb.py convert <вход.nbt|.blueprint|.schem> <выход без расширения> [форматы через запятую]
    # python3 mcb.py layers <файл>
    if len(sys.argv) >= 3 and sys.argv[1] == 'convert':
        b = load(sys.argv[2])
        fm = sys.argv[4].split(',') if len(sys.argv) > 4 else ('nbt', 'mcfunction', 'blueprint', 'materials', 'layers', 'png')
        print(b.save_all(sys.argv[3], formats=fm))
    elif len(sys.argv) >= 3 and sys.argv[1] == 'layers':
        print(load(sys.argv[2]).layers_text())
    else:
        print(__doc__ or 'см. комментарии в начале файла')

def write_style_pack(folder, name, desc='', authors=()):
    # pack.json для своего стиля Structurize: папка кладётся в blueprints/ игры
    os.makedirs(folder, exist_ok=True)
    json.dump({'name': name, 'authors': list(authors), 'desc': desc, 'mods': ['structurize', 'minecolonies'],
               'version': '1', 'pack-format': '1'}, open(os.path.join(folder, 'pack.json'), 'w'), indent=2, ensure_ascii=False)
    return folder
