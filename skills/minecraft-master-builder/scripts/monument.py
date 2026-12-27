#!/usr/bin/env python3
# monument: помощники для больших памятников и храмов поверх mcb.Build.
# Овалы и кольца (амфитеатры, цирки), ярусы арок по кривой, круглые и стрельчатые проёмы,
# розы-окна, контрфорсы и аркбутаны, колонны ордеров, своды, шпили, ряды трибун.
#   from mcb import Build
#   import monument as M
#   ov = M.Oval(60, 50, 28, 16, 63, 52)          # центр, внутренний и внешний овал
#   M.arcade_ring(b, ov, 34, 35.5, 1, 9, 60, 'smooth_sandstone', w=3, hs=5)
import math
from mcb import DIRS, OPP, CW, parse_state

EPS = 1e-6


# ---------- профили арок ----------
def arch_open(u, v, w, hs, kind='round'):
    # u: смещение от оси проёма по горизонтали, v: высота от низа проёма (центры клеток)
    # w: ширина проёма в блоках, hs: высота до пяты арки; kind: round, pointed, flat, segment
    h = w / 2.0
    if abs(u) > h + EPS or v < 0:
        return False
    if v <= hs:
        return True
    t = v - hs
    if kind == 'flat':
        return False
    if kind == 'round':
        return u * u + t * t <= h * h + EPS
    if kind == 'segment':
        # пологая арка: стрела подъёма в треть ширины
        r = (h * h + (w / 3.0) ** 2) / (2 * w / 3.0)
        return u * u + (t + r - w / 3.0) ** 2 <= r * r + EPS
    if kind == 'pointed':
        # равносторонняя стрельчатая: две дуги радиусом w из противоположных пят
        r = float(w)
        return (u + h) ** 2 + t * t <= r * r + EPS and (u - h) ** 2 + t * t <= r * r + EPS
    if kind == 'lancet':
        # острая готическая (ланцет): радиус 1.5 ширины
        r = 1.5 * w
        return (u + h - r) ** 2 + t * t <= r * r + EPS and (u - h + r) ** 2 + t * t <= r * r + EPS
    raise ValueError(kind)


def arch_height(w, hs, kind='round'):
    # полная высота проёма в блоках (до замка)
    h = w / 2.0
    top = {'flat': 0, 'round': h, 'segment': w / 3.0, 'pointed': w * math.sqrt(3) / 2,
           'lancet': math.sqrt((1.5 * w) ** 2 - (1.5 * w - h) ** 2)}[kind]
    return int(math.ceil(hs + top))


def _plane(axis, x, z, i, k):
    # клетка стены: axis='x' стена вдоль x (проём смотрит на север или юг), 'z' стена вдоль z
    return (x + i, z + k) if axis == 'x' else (x + k, z + i)


def opening(b, x, y, z, axis, w, hs, kind='round', fill=None, frame=None, depth=1, out='south', keystone=None,
            sill=None):
    # проём в стене: левый нижний угол (x,y,z), ширина w, пята hs, depth блоков сквозь стену в сторону от out.
    # fill: чем заполнить (None воздух, 'glass_pane', витраж); frame: блок обрамления по контуру (архивольт)
    # keystone: замковый камень над вершиной. Возвращает клетки проёма.
    n = DIRS[out]
    step = -(n[2] if axis == 'x' else n[0])
    H = arch_height(w, hs, kind) + 1
    cells = []
    for i in range(w):
        for j in range(H + 1):
            if arch_open(i + 0.5 - w / 2.0, j + 0.5, w, hs, kind):
                cells.append((i, j))
    S = set(cells)
    for k in range(depth):
        for i, j in cells:
            px, pz = _plane(axis, x, z, i, k * step)
            b.set(px, y + j, pz, fill or 'air')
    if frame:
        ring = set()
        for i, j in cells:
            for di, dj in ((1, 0), (-1, 0), (0, 1), (1, 1), (-1, 1)):
                c = (i + di, j + dj)
                if c not in S and c[1] >= 0 and (c[1] > hs or di != 0) and (j + dj) >= int(hs):
                    ring.add(c)
        for i, j in ring:
            px, pz = _plane(axis, x, z, i, 0)
            b.set(px, y + j, pz, frame)
    if keystone:
        top = max(j for i, j in cells if abs(i + 0.5 - w / 2.0) < 1)
        mid = [i for i, j in cells if j == top]
        px, pz = _plane(axis, x, z, mid[len(mid) // 2], 0)
        b.set(px, y + top + 1, pz, keystone)
    if sill:
        sx = n[0]; sz = n[2]
        for i in range(w):
            px, pz = _plane(axis, x, z, i, 0)
            b.stairs(px + sx, y - 1, pz + sz, sill, facing=OPP[out], half='top') if 'stairs' in sill else \
                b.set(px + sx, y - 1, pz + sz, sill)
    return [(_plane(axis, x, z, i, 0)[0], y + j, _plane(axis, x, z, i, 0)[1]) for i, j in cells]


def lancet(b, x, y, z, axis, w, hs, glass='glass_pane', frame=None, out='south', mullion=None, kind='pointed', depth=1):
    # готическое окно: стрельчатый проём с витражом, при ширине 3+ средник (mullion, обычно *_wall)
    cells = opening(b, x, y, z, axis, w, hs, kind, fill=glass, frame=frame, out=out, depth=depth)
    if mullion and w >= 3 and w % 2 == 1:
        top = arch_height(w, hs, kind)
        for j in range(0, top - 1):
            px, pz = _plane(axis, x, z, w // 2, 0)
            if (px, y + j, pz) in [(c[0], c[1], c[2]) for c in cells]:
                b.set(px, y + j, pz, mullion)
    return cells


def rose(b, cx, cy, cz, r, axis, glass=('blue_stained_glass', 'red_stained_glass', 'purple_stained_glass'),
         frame='stone_bricks', spokes=12, center='yellow_stained_glass', rings=2):
    # роза-окно: круг в вертикальной плоскости. Обод, тонкие спицы снаружи внутреннего кольца, кольца ажура,
    # витраж секторами. Число спиц само уменьшается на малом радиусе, чтобы стекла было больше камня
    spokes = max(4, min(spokes, int(2 * math.pi * r / 2.6)))
    radii = [(k + 1) * r / (rings + 1.0) for k in range(rings)]
    for i in range(-r - 1, r + 2):
        for j in range(-r - 1, r + 2):
            d = math.hypot(i, j)
            if d > r + 0.5:
                continue
            px, pz = (cx + i, cz) if axis == 'x' else (cx, cz + i)
            yy = cy + j
            if d >= r - 0.5:
                b.set(px, yy, pz, frame); continue
            if d < 1.0:
                b.set(px, yy, pz, center); continue
            a = (math.atan2(j, i) / (2 * math.pi)) % 1.0
            sec = a * spokes
            inner = radii[0] if radii else r / 2.0
            on_spoke = d > inner and abs(sec - round(sec)) * (2 * math.pi * d / spokes) < 0.42
            on_ring = any(abs(d - rk) < 0.4 for rk in radii)
            ring = sum(1 for rk in radii if d > rk)
            if on_spoke or on_ring:
                b.set(px, yy, pz, frame)
            else:
                b.set(px, yy, pz, glass[(int(sec) + ring) % len(glass)])


# ---------- овалы и кольца ----------
class Oval:
    # семейство вложенных овалов: t=0 внутренний (арена), t=1 внешний; глубина d в блоках от внутреннего
    def __init__(self, cx, cz, a0, b0, a1, b1):
        self.cx, self.cz = cx, cz
        self.a0, self.b0, self.a1, self.b1 = float(a0), float(b0), float(a1), float(b1)
        self.D = ((a1 - a0) + (b1 - b0)) / 2.0
        # таблица длины дуги внешнего овала: равные пролёты по периметру, а не по углу
        n = 2048
        pts = [(self.a1 * math.cos(2 * math.pi * i / n), self.b1 * math.sin(2 * math.pi * i / n)) for i in range(n + 1)]
        acc = [0.0]
        for i in range(n):
            acc.append(acc[-1] + math.dist(pts[i], pts[i + 1]))
        self._arc = [a / acc[-1] for a in acc]
        self._n = n
        self._dc = {}
        self._pc = {}

    def ab(self, d):
        t = d / self.D
        return self.a0 + (self.a1 - self.a0) * t, self.b0 + (self.b1 - self.b0) * t

    def depth(self, x, z):
        k = (x, z)
        if k not in self._dc:
            self._dc[k] = self._depth(x, z)
        return self._dc[k]

    def _depth(self, x, z):
        dx, dz = x - self.cx, z - self.cz
        lo, hi = -self.a0 / (self.a1 - self.a0) * self.D * 0.999, self.D * 3
        def f(d):
            a, bb = self.ab(d)
            return (dx / a) ** 2 + (dz / bb) ** 2 - 1
        if f(lo) <= 0:
            return lo
        for _ in range(40):
            m = (lo + hi) / 2
            if f(m) > 0:
                lo = m
            else:
                hi = m
        return (lo + hi) / 2

    def pos(self, x, z):
        # доля периметра 0..1 от востока к югу (по длине дуги), равные пролёты по периметру
        if (x, z) not in self._pc:
            self._pc[(x, z)] = self._pos(x, z)
        return self._pc[(x, z)]

    def _pos(self, x, z):
        d = self.depth(x, z)
        a, bb = self.ab(max(d, 0.5))
        th = math.atan2((z - self.cz) / bb, (x - self.cx) / a) % (2 * math.pi)
        k = th / (2 * math.pi) * self._n
        i = int(k)
        return self._arc[i] + (self._arc[min(i + 1, self._n)] - self._arc[i]) * (k - i)

    def perimeter(self, d):
        a, bb = self.ab(d)
        return math.pi * (3 * (a + bb) - math.sqrt((3 * a + bb) * (a + 3 * bb)))

    def normal(self, x, z):
        # наружная сторона клетки по главной оси: north, south, west, east
        d = max(self.depth(x, z), 0.5)
        a, bb = self.ab(d)
        gx, gz = (x - self.cx) / (a * a), (z - self.cz) / (bb * bb)
        if abs(gx) >= abs(gz):
            return 'east' if gx > 0 else 'west'
        return 'south' if gz > 0 else 'north'

    def cells(self, d1, d2, margin=2):
        # клетки (x,z) кольца с глубиной d1 <= d < d2
        a, bb = self.ab(d2)
        out = []
        for x in range(int(self.cx - a - margin), int(self.cx + a + margin) + 1):
            for z in range(int(self.cz - bb - margin), int(self.cz + bb + margin) + 1):
                d = self.depth(x, z)
                if d1 <= d < d2:
                    out.append((x, z, d))
        return out

    def bay(self, x, z, n, phase=0.0):
        # номер пролёта из n и смещение от оси пролёта в блоках (по периметру на этой глубине)
        p = (self.pos(x, z) + phase / n) % 1.0
        k = int(p * n)
        L = self.perimeter(max(self.depth(x, z), 0)) / n
        return k, (p * n - k - 0.5) * L, L


def ring(b, ov, d1, d2, y1, y2, block):
    # сплошное кольцо (стена, перекрытие) между глубинами d1 и d2
    cs = ov.cells(d1, d2)
    for x, z, d in cs:
        for y in range(y1, y2 + 1):
            b.set(x, y, z, block)
    return cs


def arcade_ring(b, ov, d1, d2, y0, h, n, wall, w=3, hs=4, kind='round', fill=None, frame=None, skip=(),
                phase=0.0, cells=None):
    # ярус аркады по овалу: кольцо стены d1..d2 высотой h от y0 и n равных арочных проёмов шириной w.
    # skip: номера пролётов без проёма (глухие). Возвращает {номер пролёта: [клетки проёма]}
    cs = cells if cells is not None else ov.cells(d1, d2)
    holes = {}
    for x, z, d in cs:
        k, u, L = ov.bay(x, z, n, phase)
        for j in range(h):
            y = y0 + j
            if k not in skip and arch_open(u, j + 0.5, w, hs, kind):
                b.set(x, y, z, fill or 'air')
                holes.setdefault(k, []).append((x, y, z))
            elif frame and k not in skip and abs(u) <= w / 2.0 + 1 and j >= hs - 1 and \
                    arch_open(u, j - 0.5, w + 2, hs, kind):
                b.set(x, y, z, frame)
            else:
                b.set(x, y, z, wall)
    return holes


def pilasters_ring(b, ov, d, y1, y2, n, order='doric', mat=None, phase=0.0, out=1):
    # полуколонны на простенках между арками: столбец на оси каждого простенка, снаружи кольца
    mat = mat or ORDERS_MAT['sandstone']
    done = set()
    for x, z, dd in ov.cells(d, d + out + 0.01):
        k, u, L = ov.bay(x, z, n, phase)
        if abs(abs(u) - L / 2.0) < 0.75:
            key = (x, z)
            if key in done:
                continue
            done.add(key)
            column(b, x, z, y1, y2, order, mat, out=ov.normal(x, z))


def seating(b, ov, d1, d2, y0, rise=0.85, seat='smooth_stone', step=None, under='stone', rows_every=None,
            aisle_n=0, aisle_w=2, aisle_block=None, phase=0.0, solid_from=None):
    # ряды трибун по овалу: высота растёт с глубиной (rise блоков на блок), край ряда ступенью к арене.
    # aisle_n радиальных проходов-лестниц шириной aisle_w. solid_from: с какой высоты заполнять под рядами
    # (по умолчанию от y0). Возвращает функцию высоты ряда top(d)
    def top(d):
        return y0 + int(math.floor((d - d1) * rise))
    for x, z, d in ov.cells(d1, d2):
        t = top(d)
        lo = y0 if solid_from is None else solid_from
        for y in range(lo, t):
            if not b.get(x, y, z):
                b.set(x, y, z, under)
        aisle = False
        if aisle_n:
            k, u, L = ov.bay(x, z, aisle_n, phase)
            aisle = abs(u) < aisle_w / 2.0
        # край ряда: следующий шаг вглубь выше, здесь сиденье ступенью
        inner = top(d - 1) if d - 1 >= d1 else t - 1
        if aisle:
            b.set(x, t, z, aisle_block or seat)
        elif step and t > inner:
            b.stairs(x, t, z, step, facing=ov.normal(x, z))
        else:
            b.set(x, t, z, seat)
    return top


# ---------- колонны, контрфорсы, своды ----------
ORDERS_MAT = {
    'quartz': {'base': 'quartz_bricks', 'shaft': 'quartz_pillar', 'cap': 'chiseled_quartz_block', 'stair': 'quartz_stairs',
               'slab': 'quartz_slab'},
    'sandstone': {'base': 'cut_sandstone', 'shaft': 'smooth_sandstone', 'cap': 'chiseled_sandstone',
                  'stair': 'smooth_sandstone_stairs', 'slab': 'smooth_sandstone_slab'},
    'stone': {'base': 'polished_andesite', 'shaft': 'smooth_stone', 'cap': 'chiseled_stone_bricks',
              'stair': 'stone_brick_stairs', 'slab': 'smooth_stone_slab'},
    'calcite': {'base': 'polished_diorite', 'shaft': 'calcite', 'cap': 'chiseled_quartz_block',
                'stair': 'polished_diorite_stairs', 'slab': 'polished_diorite_slab'},
    'end_stone': {'base': 'stone_bricks', 'shaft': 'end_stone_bricks', 'cap': 'chiseled_stone_bricks',
                  'stair': 'end_stone_brick_stairs', 'slab': 'end_stone_brick_slab'},
}


def column(b, x, z, y1, y2, order='doric', mat=None, out=None):
    # колонна ордера 1x1 от y1 до y2 включительно. out: сторона, куда выступает полуколонна от стены
    # (база и капитель тогда ступенями к стене). doric: простая капитель; ionic: резной блок + ступень;
    # corinthian: два резных блока + ступень; tuscan как doric с полированной базой
    m = mat or ORDERS_MAT['quartz']
    if isinstance(m, str):
        m = ORDERS_MAT[m]
    caps = {'tuscan': 0, 'doric': 0, 'ionic': 1, 'corinthian': 2}[order]
    for y in range(y1, y2 + 1):
        b.set(x, y, z, m['shaft'])
    if out:
        b.stairs(x, y1, z, m['stair'], facing=OPP[out])
        b.stairs(x, y2, z, m['stair'], facing=OPP[out], half='top')
    else:
        b.set(x, y1, z, m['base'])
        b.set(x, y2, z, m['cap'] if caps else m['base'])
    for k in range(caps):
        if y2 - 1 - k > y1:
            b.set(x, y2 - 1 - k, z, m['cap'])


def round_column(b, cx, cz, y1, y2, r=1, shaft='calcite', base=None, cap=None, ring_block=None):
    # толстая круглая колонна (пилон собора, колонна храма): радиус 1 это крест 3x3 без углов, 1.5 полный 3x3
    for y in range(y1, y2 + 1):
        blk = shaft
        if base and y == y1:
            blk = base
        if cap and y == y2:
            blk = cap
        rr = r + (0.5 if (base and y == y1) or (cap and y == y2) else 0)
        for dx in range(-int(rr) - 1, int(rr) + 2):
            for dz in range(-int(rr) - 1, int(rr) + 2):
                if math.hypot(dx, dz) <= rr + 0.3:
                    b.set(cx + dx, y, cz + dz, ring_block if ring_block and y in (y1 + 1, y2 - 1) and
                          math.hypot(dx, dz) > rr - 0.7 else blk)


def buttress(b, x, z, y1, y2, out, depth=3, block='stone_bricks', stair='stone_brick_stairs', width=1, along=None,
             drop=None):
    # контрфорс: прилегает к стене в (x,z), уходит наружу на depth блоков ступенями вниз (out: наружу)
    # along: ось ширины (по умолчанию поперёк out); drop: на сколько ниже каждая следующая ступень
    dx, _, dz = DIRS[out]
    along = along or ('x' if dx == 0 else 'z')
    drop = drop or max(1, (y2 - y1) // (depth + 2))
    for k in range(1, depth + 1):
        top = y2 - (k - 1) * drop
        for w in range(width):
            ox, oz = (w, 0) if along == 'x' else (0, w)
            px, pz = x + dx * k + ox, z + dz * k + oz
            for y in range(y1, top):
                b.set(px, y, pz, block)
            b.stairs(px, top, pz, stair, facing=OPP[out])


def flying_buttress(b, pier, wall, block='stone_bricks', stair='stone_brick_stairs', under=None):
    # аркбутан: от верха опоры pier=(x,y,z) к стене wall=(x,y,z) (стена выше), в любом направлении по горизонтали.
    # Сверху ступени к стене, под ними блок; у опоры и у стены толще, в середине тоньше (дуга снизу)
    (px, py, pz), (wx, wy, wz) = pier, wall
    dx, dz = wx - px, wz - pz
    n = max(abs(dx), abs(dz), 1)
    if abs(dx) >= abs(dz):
        face = 'east' if dx > 0 else 'west'
    else:
        face = 'south' if dz > 0 else 'north'
    last = None
    for k in range(0, n + 1):
        t = k / n
        x, z = int(round(px + dx * t)), int(round(pz + dz * t))
        y = int(round(py + (wy - py) * t))
        if (x, z) == last:
            continue
        last = (x, z)
        b.stairs(x, y, z, stair, facing=face)
        b.set(x, y - 1, z, block)
        sag = int(round((1 - math.sin(math.pi * t)) * 2))
        for j in range(2, 2 + sag):
            b.set(x, y - j, z, block)
        if under:
            b.stairs(x, y - 2 - sag, z, under, facing=OPP[face] if t < 0.5 else face, half='top')


def vault(b, x1, z1, x2, z2, y_spring, axis='x', block='stone_bricks', kind='pointed', stair=None, rib=None,
          rib_every=0, rib_phase=0, top=None):
    # свод над пролётом: axis ось нефа (вдоль неё свод тянется), поперёк профиль арки kind.
    # Заполняет блоками всё между профилем и top (по умолчанию до замка свода).
    # stair: ступени half=top на ступеньках профиля (гладкий свод); rib: блок поперечных нервюр через rib_every
    xa, xb = sorted((x1, x2)); za, zb = sorted((z1, z2))
    if axis == 'x':
        W = zb - za + 1; span = range(xa, xb + 1)
    else:
        W = xb - xa + 1; span = range(za, zb + 1)
    H = arch_height(W, 0, kind)
    yt = top if top is not None else y_spring + H
    prof = []
    for i in range(W):
        u = i + 0.5 - W / 2.0
        h = 0
        while h < H + 2 and arch_open(u, h + 0.5, W, 0, kind):
            h += 1
        prof.append(h)
    for t in span:
        is_rib = rib and rib_every and (t - rib_phase) % rib_every == 0
        for i in range(W):
            for y in range(y_spring + prof[i], yt + 1):
                p = (t, y, za + i) if axis == 'x' else (xa + i, y, t)
                b.set(*p, rib if is_rib and y <= y_spring + prof[i] + 1 else block)
            if stair and not is_rib:
                # ступенька профиля: соседний к оси столбец выше, ставим ступень вниз головой к стене
                for nb, face in ((i - 1, 'north' if axis == 'x' else 'west'), (i + 1, 'south' if axis == 'x' else 'east')):
                    if 0 <= nb < W and prof[nb] > prof[i] and abs(nb + 0.5 - W / 2.0) < abs(i + 0.5 - W / 2.0):
                        pass
                y = y_spring + prof[i] - 1
                if y >= y_spring:
                    lower_side = i + 0.5 < W / 2.0
                    nb = i + 1 if lower_side else i - 1
                    if 0 <= nb < W and prof[nb] > prof[i]:
                        face = ('north' if lower_side else 'south') if axis == 'x' else ('west' if lower_side else 'east')
                        p = (t, y_spring + prof[i] - 1, za + i) if axis == 'x' else (xa + i, y_spring + prof[i] - 1, t)
                        if not b.get(*p) or b.name_at(*p) == 'minecraft:air':
                            b.stairs(*p, stair, facing=face, half='top')
    return prof


def spire(b, cx, cz, y, r, h, block='deepslate_tiles', edge=None, top='lightning_rod', hollow=True, octagon=True):
    # шпиль: восьмигранный (или квадратный) конус от радиуса r на высоте y до острия через h блоков
    for k in range(h):
        R = r * (1 - k / float(h))
        if R < 0.5:
            b.set(cx, y + k, cz, block); continue
        for dx in range(-int(R) - 1, int(R) + 2):
            for dz in range(-int(R) - 1, int(R) + 2):
                inside = max(abs(dx), abs(dz)) <= R + 0.2 and (not octagon or abs(dx) + abs(dz) <= R * 1.42 + 0.2)
                if not inside:
                    continue
                Ri = R - 1
                inner = max(abs(dx), abs(dz)) <= Ri + 0.2 and (not octagon or abs(dx) + abs(dz) <= Ri * 1.42 + 0.2)
                if hollow and inner:
                    continue
                corner = octagon and edge and (abs(abs(dx) - abs(dz)) <= 0 or (dx == 0 or dz == 0)) and \
                    max(abs(dx), abs(dz)) >= int(R)
                b.set(cx + dx, y + k, cz + dz, edge if corner else block)
    b.set(cx, y + h, cz, top, facing='up') if top == 'lightning_rod' else b.set(cx, y + h, cz, top)


def pinnacle(b, x, y, z, base='stone_bricks', wall='stone_brick_wall', h=2, top='lightning_rod'):
    # пинакль на контрфорсе или углу: блок, столбик стены и громоотвод сверху
    b.set(x, y, z, base)
    for j in range(1, h + 1):
        b.set(x, y + j, z, wall)
    b.set(x, y + h + 1, z, top, facing='up') if top == 'lightning_rod' else b.set(x, y + h + 1, z, top)


def statue(b, x, y, z, facing, mat='quartz', head='chiseled_quartz_block'):
    # условная статуя в нише: постамент-плита, фигура в два блока (столбик и ступень-плечи), голова
    m = ORDERS_MAT.get(mat, ORDERS_MAT['quartz'])
    b.set(x, y, z, m['slab'], type='top')
    b.set(x, y + 1, z, m['shaft'])
    b.stairs(x, y + 2, z, m['stair'], facing=OPP[facing], half='top')
    b.set(x, y + 3, z, head)
