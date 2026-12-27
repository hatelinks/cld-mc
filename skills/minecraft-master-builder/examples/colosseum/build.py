# Колизей (амфитеатр Флавиев), масштаб 2:3, 126 x 104, высота 36 над площадью
# Внешнее кольцо в четыре яруса: три аркады по 60 пролётов (тосканский, ионический, коринфский ордер)
# и аттик с окнами и мачтами веллария. Внутри две кольцевые галереи на трёх уровнях с лестницами,
# радиальные проходы к трибунам, трибуны в четыре пояса (мрамор сенаторов, камень, верхний портик с деревянными
# скамьями), ложа императора и ложа магистратов, арена с люками и подземелье (гипогей) с клетками и подъёмниками.
import math, os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build, OPP
import monument as M

b = Build('colosseum', mode='vanilla')
CX, CZ = 64, 53
ov = M.Oval(CX, CZ, 28, 16, 63, 52)
N = 60                       # пролётов по периметру
PH = 0.5                     # пролёт 0 на оси востока, 15 юг, 30 запад, 45 север
AXES = (0, 15, 30, 45)
WALL = 'smooth_sandstone'    # травертин
TRIM = 'cut_sandstone'
BRICK = 'bricks'             # римский кирпич внутренних стен
TIERS = [(1, 'tuscan'), (10, 'ionic'), (19, 'corinthian')]
FLOORS = (0, 9, 18, 27)      # полы галерей
D_OUT, D_IN = 33.6, 35.0     # толщина внешней стены
D_A = 30.5                   # внешняя галерея d 30.5..33.6
D_P = 29.6                   # кольцо столбов между галереями
D_B = 26.5                   # внутренняя галерея d 26.5..29.6
D_W = 25.6                   # внутренняя стена, дальше трибуны

cells = {}
for x, z, d in ov.cells(-40, 42.5):
    cells[(x, z)] = d
ring_cells = lambda d1, d2: [(x, z, d) for (x, z), d in cells.items() if d1 <= d < d2]


def bay(x, z):
    return ov.bay(x, z, N, PH)


# ---------- площадь и основание ----------
for (x, z), d in cells.items():
    if d >= 35.0:
        if d < 37.4:
            b.set(x, 0, z, TRIM)                      # стилобат вдоль стены
        else:
            k = (x * 7 + z * 3) % 11
            b.set(x, 0, z, 'polished_andesite' if k < 6 else ('smooth_stone' if k < 9 else 'andesite'))
    elif d >= 0:
        b.set(x, 0, z, 'smooth_stone')
# каменные столбики-тумбы по краю площади (как цоколи веллария у настоящего Колизея)
for x, z, d in ring_cells(40.0, 40.9):
    k, u, L = ov.bay(x, z, N // 2, 0.5)
    if abs(u) < 0.5:
        b.set(x, 1, z, 'sandstone_wall'); b.set(x, 2, z, 'chiseled_sandstone')

# ---------- внешняя стена в четыре яруса ----------
outer = ring_cells(D_OUT, D_IN)
holes = {}
for y0, order in TIERS:
    h = M.arcade_ring(b, ov, D_OUT, D_IN, y0, 8, N, WALL, w=3, hs=5 if y0 == 1 else 4, phase=PH, cells=outer)
    holes[y0] = h
    # антаблемент над ярусом: пояс и карниз на выносе
    ye = y0 + 8
    for x, z, d in ring_cells(D_OUT, 36.3):
        if d < 35.0:
            b.set(x, ye, z, TRIM)
        else:
            b.stairs(x, ye, z, 'smooth_sandstone_stairs', facing=OPP[ov.normal(x, z)], half='top')
    # полуколонны ордера на простенках
    for x, z, d in ring_cells(D_IN, 36.0):
        k, u, L = bay(x, z)
        if abs(abs(u) - L / 2.0) < 0.8:
            M.column(b, x, z, y0, y0 + 7, order, 'sandstone', out=ov.normal(x, z))
# парапеты в арках второго и третьего ярусов и статуи в них
for y0 in (10, 19):
    for k, cs in holes[y0].items():
        for x, y, z in cs:
            if y == y0:
                b.set(x, y, z, 'sandstone_wall')
        if k in AXES:
            continue
        mid = min((c for c in cs if c[1] == y0 + 1), key=lambda c: abs(bay(c[0], c[2])[1]) + abs(cells[(c[0], c[2])] - 34.3))
        M.statue(b, mid[0], y0 + 1, mid[2], ov.normal(mid[0], mid[2]), mat='quartz')
# замковые камни над арками первого яруса и номера входов (резной блок)
for k, cs in holes[1].items():
    top = max(c[1] for c in cs)
    for x, y, z in cs:
        if y == top:
            b.set(x, y + 1, z, 'chiseled_sandstone')
# аттик: глухая стена с окнами через пролёт, пилястры, консоли и карниз
for x, z, d in outer:
    k, u, L = bay(x, z)
    for y in range(28, 35):
        b.set(x, y, z, WALL)
    if k % 2 == 1 and abs(u) < 1.0:
        b.set(x, 30, z, 'air'); b.set(x, 31, z, 'air')
for x, z, d in ring_cells(D_IN, 36.0):
    k, u, L = bay(x, z)
    if abs(abs(u) - L / 2.0) < 0.8:
        for y in range(28, 34):
            b.set(x, y, z, TRIM)
        b.stairs(x, 34, z, 'smooth_sandstone_stairs', facing=OPP[ov.normal(x, z)], half='top')
    elif k % 2 == 0 and abs(u) < 0.5:
        b.stairs(x, 33, z, 'sandstone_stairs', facing=OPP[ov.normal(x, z)], half='top')   # консоли веллария
for x, z, d in ring_cells(D_OUT, 36.3):
    if d < 35.0:
        b.set(x, 35, z, TRIM)
    else:
        b.stairs(x, 35, z, 'smooth_sandstone_stairs', facing=OPP[ov.normal(x, z)], half='top')
# мачты веллария на аттике
for x, z, d in ring_cells(34.0, 34.9):
    k, u, L = bay(x, z)
    if k % 4 == 0 and abs(u) < 0.5:
        for y in range(36, 41):
            b.set(x, y, z, 'spruce_fence')
        b.set(x, 41, z, 'lightning_rod', facing='up')

# ---------- галереи на трёх уровнях ----------
for f, fy in enumerate(FLOORS[:3]):
    top = FLOORS[f + 1]
    # перекрытие над уровнем
    for x, z, d in ring_cells(D_W, D_OUT):
        b.set(x, top, z, 'smooth_stone' if f < 2 else 'smooth_sandstone')
    # кольцо столбов между галереями: аркада из кирпича
    M.arcade_ring(b, ov, D_P, D_A, fy + 1, top - fy - 1, N, BRICK, w=3, hs=4 if f == 0 else 3, phase=PH)
    # внутренняя стена галереи
    for x, z, d in ring_cells(D_W, D_B):
        for y in range(fy + 1, top):
            b.set(x, y, z, BRICK)
    # пяты сводов: ступени вниз головой под потолком у стен
    for x, z, d in ring_cells(D_B, D_A):
        pass
    for x, z, d in ring_cells(D_A, D_OUT):
        if d >= D_OUT - 0.9 and not b.get(x, top - 1, z):
            b.stairs(x, top - 1, z, 'smooth_sandstone_stairs', facing=ov.normal(x, z), half='top')
    for x, z, d in ring_cells(D_B, D_B + 0.9):
        if not b.get(x, top - 1, z):
            b.stairs(x, top - 1, z, 'brick_stairs', facing=OPP[ov.normal(x, z)], half='top')

# лестницы между уровнями во внутренней галерее, у малой оси (север и юг)
def flight(side, level):
    # марш вдоль x по средней линии галереи B, 8 ступеней вверх на 9 блоков
    fy, top = FLOORS[level], FLOORS[level + 1]
    zline = [z for (x, z), d in cells.items() if x == CX and 27.6 <= d < 28.6 and (z > CZ) == (side == 'south')]
    z0 = zline[0]
    dirx = 1 if level == 0 else -1
    x0 = CX + (2 if dirx > 0 else -2)
    for i in range(top - fy):
        x = x0 + dirx * i
        zz = min(((xx, zz) for (xx, zz), d in cells.items() if xx == x and 27.4 <= d < 28.8 and (zz > CZ) == (side == 'south')),
                 key=lambda c: abs(cells[c] - 28.1))[1]
        y = fy + 1 + i
        face = 'east' if dirx > 0 else 'west'
        if y < top:
            b.stairs(x, y, zz, 'stone_brick_stairs', facing=face)
            for yy in range(fy + 1, y):
                b.set(x, yy, zz, 'stone_bricks')
        # проём в перекрытии над маршем
        for yy in range(y + 1, y + 3):
            if yy == top:
                b.set(x, yy, zz, 'air')
        if y == top:
            b.set(x, y, zz, 'smooth_stone')
for side in ('north', 'south'):
    for lv in (0, 1):
        flight(side, lv)

# ---------- трибуны ----------
def seat_top(d):
    # высота ряда: подиум 4, дальше ступенями по блоку, проходы-пояса на 11 и 19
    if d < 1.5:
        return None
    if d < 4.0:
        return 4
    y = 4 + int(math.floor(d - 3.0))
    return min(y, 27)

ZONES = [(1.5, 4.0, 'smooth_quartz', 'quartz_stairs'),          # места сенаторов
         (4.0, 11.0, 'smooth_quartz', 'quartz_stairs'),         # первый пояс, всадники
         (11.0, 12.0, 'polished_diorite', None),                # проход
         (12.0, 19.0, 'smooth_stone', 'stone_stairs'),          # граждане
         (19.0, 20.0, 'polished_diorite', None),
         (20.0, D_W, 'polished_andesite', 'polished_andesite_stairs')]

def zone(d):
    for z in ZONES:
        if z[0] <= d < z[1]:
            return z
    return None

for x, z, d in ring_cells(-0.5, D_W):
    if d < 1.5:
        # подиум арены: стена в 3 блока с облицовкой и мраморным парапетом
        for y in range(1, 4):
            b.set(x, y, z, 'polished_diorite' if y < 3 else 'quartz_bricks')
        b.set(x, 4, z, 'quartz_bricks')
        if d < 0.5:
            b.set(x, 5, z, 'quartz_slab', type='bottom')
        continue
    t = seat_top(d)
    zn = zone(d)
    for y in range(1, t):
        b.set(x, y, z, 'stone' if y < t - 1 else 'stone_bricks')
    if zn[3] and d >= 4.0:
        b.stairs(x, t, z, zn[3], facing=ov.normal(x, z))
    else:
        b.set(x, t, z, zn[2])
# парапеты-балтеи за проходами и лестницы-проходы по рядам через 4 пролёта
for x, z, d in ring_cells(11.6, 12.0) + ring_cells(19.6, 20.0):
    pass
for x, z, d in ring_cells(4.0, D_W):
    k, u, L = ov.bay(x, z, 20, 0.5)
    if abs(u) < 0.5 and zone(d)[3]:
        b.set(x, seat_top(d), z, zone(d)[2])         # лестница прохода: ровные ступени без спинок

# ---------- радиальные проходы под трибунами ----------
# внутренний кольцевой коридор за подиумом
for x, z, d in ring_cells(6.0, 8.5):
    for y in range(1, 5):
        b.set(x, y, z, 'air')
    b.set(x, 5, z, 'stone_bricks')
for x, z, d in ring_cells(6.0, 6.9):
    b.stairs(x, 4, z, 'stone_brick_stairs', facing=OPP[ov.normal(x, z)], half='top')
for x, z, d in ring_cells(7.6, 8.5):
    b.stairs(x, 4, z, 'stone_brick_stairs', facing=ov.normal(x, z), half='top')
vomit = [k for k in range(N) if k % 5 == 2 or k % 5 == 3 and False]
for x, z, d in ring_cells(-0.6, D_P):
    k, u, L = bay(x, z)
    if k in AXES:
        # ворота по осям: сквозной проход 3 в ширину и 6 в высоту до арены
        if abs(u) < 1.6:
            for y in range(1, 7):
                if d < 1.5 or y <= 6:
                    b.set(x, y, z, 'air')
            if d >= 1.5:
                b.set(x, 7, z, 'stone_bricks')
    elif k % 5 == 2 and d >= 7.0 and abs(u) < 1.1:
        for y in range(1, 5):
            b.set(x, y, z, 'air')                     # первый уровень: к внутреннему коридору
for lv, (fy, emerge) in enumerate(((9, 9.0), (18, 18.0))):
    for x, z, d in ring_cells(emerge, D_B):
        k, u, L = bay(x, z)
        if k % 5 == 2 and abs(u) < 1.1:
            for y in range(fy + 1, fy + 5):
                b.set(x, y, z, 'air')
            if seat_top(d) is not None and seat_top(d) > fy + 4:
                b.set(x, fy + 5, z, 'stone_bricks')   # свод прохода
            b.set(x, fy, z, 'smooth_stone')
        elif k % 5 == 2 and abs(u) < 2.1 and seat_top(d) is not None and fy + 1 <= seat_top(d) <= fy + 4:
            b.set(x, fy + 1, z, 'stone_brick_wall')   # парапет у выхода вомитория

# ---------- верхний портик с деревянными скамьями ----------
for x, z, d in ring_cells(D_W, D_OUT):
    for y in range(28, 34):
        b.set(x, y, z, 'air')
    b.set(x, 34, z, 'smooth_stone')
    # деревянные скамьи в три ряда
    row = None
    if 26.6 <= d < 28.0: row = 28
    elif 28.0 <= d < 29.4: row = 29
    elif 29.4 <= d < 30.8: row = 30
    if row:
        for y in range(28, row):
            b.set(x, y, z, 'spruce_planks')
        k, u, L = bay(x, z)
        if k % 4 == 2 and abs(u) < 0.5:
            b.set(x, row, z, 'decorated_pot', facing=OPP[ov.normal(x, z)])   # кувшин в конце ряда скамей
        else:
            b.stairs(x, row, z, 'spruce_stairs', facing=ov.normal(x, z))
for x, z, d in ring_cells(D_W, 26.6):
    k, u, L = bay(x, z)
    if abs(abs(u) - L / 2.0) < 0.8:
        M.column(b, x, z, 28, 33, 'corinthian', 'quartz')
    else:
        b.set(x, 28, z, 'quartz_slab', type='bottom') if abs(u) > 1.2 else None
for x, z, d in ring_cells(D_W, D_OUT):
    k, u, L = bay(x, z)
    if abs(u) < 0.5 and 31.0 <= d < 32.0:
        b.set(x, 33, z, 'chain'); b.set(x, 32, z, 'lantern', hanging='true')
    if abs(u) < 0.5 and 32.6 <= d < D_OUT and k % 2 == 0:
        b.set(x, 28, z, 'decorated_pot', facing=OPP[ov.normal(x, z)])        # амфоры с водой и вином у стены
    if abs(u) < 0.5 and 26.6 <= d < 27.6 and k % 2 == 1:
        b.set(x, 28, z, 'candle', candles='3', lit='true') if False else None

# ---------- ложи императора (юг) и магистратов (север) ----------
def box(side, color):
    zs = [(x, z, d) for x, z, d in ring_cells(1.5, 4.0) if abs(x - CX) <= 4 and (z > CZ) == (side == 'south')]
    for x, z, d in zs:
        b.set(x, 4, z, 'smooth_quartz')
        b.set(x, 5, z, color + '_carpet')
    for x, z, d in zs:
        if abs(x - CX) == 4 and (d < 2.4 or d > 3.2):
            for y in range(5, 9):
                b.set(x, y, z, 'quartz_pillar')
    for x, z, d in zs:
        b.set(x, 9, z, 'smooth_quartz_slab', type='bottom')
        if abs(x - CX) == 4 or d >= 3.2:
            b.set(x, 9, z, 'chiseled_quartz_block')
    back = max(zs, key=lambda c: c[2])[2]
    for x, z, d in zs:
        if d >= back - 0.6 and abs(x - CX) <= 1:
            b.stairs(x, 5, z, 'quartz_stairs', facing=ov.normal(x, z))       # трон и кресла
            b.set(x, 6, z, 'air')
    mid = min(zs, key=lambda c: abs(c[0] - CX) + abs(c[2] - 3.0))
    b.set(mid[0], 8, mid[1], 'lantern', hanging='true')
    for x, z, d in zs:
        if d >= back - 0.6 and abs(x - CX) == 3:
            b.set(x, 5, z, color + '_banner', rotation='8' if side == 'south' else '0')
        if d >= back - 0.6 and abs(x - CX) == 2:
            b.set(x, 5, z, 'decorated_pot', facing=OPP[ov.normal(x, z)])
box('south', 'purple')
box('north', 'red')

# ---------- арена и подземелье ----------
arena = [(x, z, d) for (x, z), d in cells.items() if d < -0.5]
for x, z, d in arena:
    b.set(x, 0, z, 'sand')
    b.set(x, -1, z, 'spruce_planks')                 # деревянный настил над гипогеем
    for y in range(-8, -1):
        b.set(x, y, z, 'stone_bricks' if y == -8 else BRICK)
# ряды коридоров гипогея вдоль большой оси и поперечные проходы
hyp = set()
for x, z, d in arena:
    dz = z - CZ
    if d < -1.2 and (abs(dz) <= 1 or abs(abs(dz) - 5) <= 0 or abs(abs(dz) - 9) <= 0) or \
            (d < -1.2 and (x - CX) % 7 == 0 and abs(dz) <= 9):
        hyp.add((x, z))
for x, z in hyp:
    for y in range(-7, -2):
        b.set(x, y, z, 'air')
    b.set(x, -8, z, 'tuff_bricks')
# клетки для зверей между коридорами: решётки, сено, цепи и подъёмники с люками в арену
import random
rnd = random.Random(7)
cages = []
for x, z, d in arena:
    dz = z - CZ
    if (x, z) in hyp or d >= -2.2:
        continue
    if abs(dz) in (3, 7) and (x - CX) % 7 in (3, 4) and abs(x - CX) <= 21:
        cages.append((x, z))
for x, z in cages:
    dz = z - CZ
    for y in range(-7, -3):
        b.set(x, y, z, 'air')
    b.set(x, -7, z, 'hay_block' if rnd.random() < 0.5 else 'air')
    # решётка к коридору
    toward = 1 if abs(dz) in (3, 7) and dz > 0 else -1
    side = (x, z - toward) if abs(dz) in (3, 7) else None
    for (sx, sz) in ((x, z - 1), (x, z + 1)):
        if (sx, sz) in hyp:
            for y in range(-7, -4):
                b.set(sx, y, sz, 'iron_bars')
            b.set(sx, -7, sz, 'air') if False else None
for x, z in cages:
    if (x - CX) % 7 == 4:
        b.set(x, -4, z, 'lantern', hanging='true')
lifts = [c for c in cages if (c[0] - CX) % 7 == 3]
for x, z in lifts:
    for y in range(-3, 0):
        b.set(x, y, z, 'air')
    b.set(x, 0, z, 'spruce_trapdoor', facing='north', half='top', open='false', powered='false', waterlogged='false')
    b.set(x, -1, z, 'chain'); b.set(x, -2, z, 'chain')
    b.set(x, -3, z, 'oak_fence')
# свет и утварь в гипогее
for x, z in hyp:
    if (x - CX) % 7 in (0, 4) and abs(z - CZ) in (0, 5, 9) or (x - CX) % 7 == 0 and abs(z - CZ) in (3, 7):
        b.set(x, -3, z, 'chain'); b.set(x, -4, z, 'lantern', hanging='true')
for x, z in hyp:
    dz = z - CZ
    if abs(dz) == 1 and (x - CX) % 7 == 2:
        b.set(x, -7, z, 'barrel', facing='up')
    if abs(dz) == 1 and (x - CX) % 7 == 5:
        b.set(x, -7, z, 'water_cauldron', level='3')
    if abs(dz) == 9 and (x - CX) % 7 == 3:
        b.set(x, -7, z, 'chest', facing='south' if dz < 0 else 'north', type='single')
# лестница из гипогея на арену у восточных ворот (вход в преисподнюю)
for i in range(7):
    x = CX + 18 + i
    for zz in (CZ - 1, CZ, CZ + 1):
        b.set(x, -6 + i, zz, 'stone_brick_stairs', facing='east')
        for y in range(-7 + i + 1, 1):
            if y > -6 + i:
                b.set(x, y, zz, 'air')
for zz in (CZ - 2, CZ + 2):
    for i in range(8):
        b.set(CX + 18 + i, 1, zz, 'sandstone_wall') if i < 7 else None

# ---------- свет и обстановка галерей ----------
for f, fy in enumerate(FLOORS[:3]):
    top = FLOORS[f + 1]
    for x, z, d in ring_cells(D_A, D_OUT):
        k, u, L = bay(x, z)
        if abs(u) < 0.5 and 31.6 <= d < 32.6:
            b.set(x, top - 1, z, 'chain') if top - fy > 4 else None
            b.set(x, top - 2, z, 'lantern', hanging='true')
    for x, z, d in ring_cells(D_B, D_P):
        k, u, L = bay(x, z)
        if abs(u) < 0.5 and 27.6 <= d < 28.6 and k % 2 == 0:
            b.set(x, top - 1, z, 'lantern', hanging='true')
        # лавки торговцев и фонтанчики у внутренней стены
        if 26.5 <= d < 27.4 and k not in AXES and k % 5 != 2:
            if k % 6 == 1 and abs(u) < 1.5:
                if int(u + 1.5) % 3 == 1:
                    b.set(x, fy + 1, z, 'decorated_pot', facing=OPP[ov.normal(x, z)])
                else:
                    b.set(x, fy + 1, z, 'barrel', facing='up')
            elif k % 6 == 4 and abs(u) < 0.5:
                b.set(x, fy + 1, z, 'water_cauldron', level='3')
            elif k % 6 == 3 and abs(u) < 0.5 and f == 0:
                b.set(x, fy + 1, z, 'smoker', facing=OPP[ov.normal(x, z)], lit='false')
# внутренний коридор за подиумом: свет
for x, z, d in ring_cells(7.0, 7.9):
    k, u, L = bay(x, z)
    if abs(u) < 0.5 and k % 2 == 1:
        b.set(x, 3, z, 'lantern', hanging='true') if False else b.set(x, 1, z, 'lantern')
# радиальные проходы: свет
for x, z, d in ring_cells(8.5, D_W):
    k, u, L = bay(x, z)
    if k % 5 == 2 and abs(u) < 0.5:
        if abs(d - 16) < 0.5:
            b.set(x, 1, z, 'lantern')
        for fy in (9, 18):
            if abs(d - 23) < 0.5:
                b.set(x, fy + 1, z, 'lantern')
for x, z, d in ring_cells(-0.6, D_P):
    k, u, L = bay(x, z)
    if k in AXES and abs(u) < 0.5 and abs(d - 18) < 0.5:
        b.set(x, 6, z, 'lantern', hanging='true')

# ---------- износ и градиент травертина ----------
facade = [(x, y, z) for x, z, d in ring_cells(D_OUT, 36.3) for y in range(1, 36) if b.name_at(x, y, z) == 'minecraft:' + WALL]
b.gradient(facade, ['sandstone', WALL, WALL, WALL], seed=3, spread=1.4)
b.wear(facade, WALL, ['white_terracotta', 'mud_bricks'], seed=5, low=6, corner=0.0)
inner = [(x, y, z) for x, z, d in ring_cells(D_W, D_OUT) for y in range(1, 27) if b.name_at(x, y, z) == 'minecraft:' + BRICK]
b.scatter([c for c in inner if (c[0] * 3 + c[1] * 5 + c[2]) % 9 == 0], [('mud_bricks', 2), ('tuff_bricks', 1)], seed=9)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    fmts = ('nbt', 'datapack', 'materials', 'png') if '--quick' not in sys.argv else ('nbt', 'png')
    print(b.save_all(os.path.join(out, 'colosseum'), formats=fmts))
    print(b.size(), len(b.blocks))
