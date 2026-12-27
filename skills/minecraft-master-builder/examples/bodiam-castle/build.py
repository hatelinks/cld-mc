# Замок Бодиам (Англия, 1385) около 1:1: прямоугольный замок посреди рва
# Куртины 46x50, круглые угловые башни, квадратные башни в середине сторон, надвратная башня с машикулями,
# барбакан на острове, мосты, жилые корпуса вокруг двора: большой зал, кухня, капелла, покои лорда, казармы.
import os, sys, math
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('bodiam_castle', mode='vanilla')
W = 'stone_bricks'
TRIM = 'chiseled_stone_bricks'
ST = 'stone_brick_stairs'
WALL = 'stone_brick_wall'
FLOOR = 'spruce_planks'
X2, Z2 = 45, 49          # куртина x 0..45, z 0..49
TOP = 11                 # крыша корпусов и ходы по стенам, стоять на 12
TT = 17                  # крыша башен
GT = 19                  # крыша надвратной башни

OUT = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}

# ---------- участок и ров ----------
MX1, MZ1, MX2, MZ2 = -13, -27, 58, 62
b.fill(MX1 - 3, -4, MZ1 - 3, MX2 + 3, -4, MZ2 + 3, 'gravel')
b.fill(MX1 - 3, -3, MZ1 - 3, MX2 + 3, -1, MZ2 + 3, 'dirt')
b.fill(MX1 - 3, 0, MZ1 - 3, MX2 + 3, 0, MZ2 + 3, 'grass_block')
b.fill(MX1, -3, MZ1, MX2, 0, MZ2, 'air')
b.fill(MX1, -3, MZ1, MX2, -1, MZ2, 'water')
b.scatter(b.cells(MX1, -4, MZ1, MX2, -4, MZ2), [('gravel', 4), ('mud', 3), ('clay', 1)], seed=2)
# берег: тростник и камыш у кромки
for i, x in enumerate(range(MX1 - 2, MX2 + 3, 3)):
    for z in (MZ1 - 2, MZ2 + 2):
        if (x * 7 + z) % 5 < 2 and not (17 <= x <= 28):
            b.set(x, 1, z, 'short_grass' if i % 2 else 'fern')

# ---------- фундамент и основная масса корпусов ----------
b.fill(0, -3, 0, X2, TOP, Z2, W)
b.fill(0, 0, 0, X2, 0, Z2, 'cobblestone')

def carve(x1, z1, x2, z2, y1, y2, floor=FLOOR, fy=None):
    b.fill(x1, y1, z1, x2, y2, z2, 'air')
    if floor:
        b.fill(x1, (y1 - 1) if fy is None else fy, z1, x2, (y1 - 1) if fy is None else fy, z2, floor)

# двор
b.fill(10, 1, 10, 35, TOP + 3, 39, 'air')
b.fill(10, 0, 10, 35, 0, 39, 'grass_block')
b.fill(10, -1, 10, 35, -1, 39, 'dirt')

# комнаты корпусов: (x1, z1, x2, z2, этажи) этажи 'g' низ 1..5, 'u' верх 7..10, 'h' два света 1..10
ROOMS = {
    'guard': (6, 2, 19, 8, 'g'), 'lodge': (26, 2, 39, 8, 'g'),
    'lodging_n': (6, 2, 19, 8, 'u'), 'armoury': (26, 2, 39, 8, 'u'), 'winch': (21, -5, 24, 8, 'u'),
    'bakehouse': (2, 10, 8, 23, 'g'), 'brewhouse': (2, 25, 8, 39, 'g'), 'dorm': (2, 10, 8, 39, 'u'),
    'chapel': (37, 10, 43, 22, 'h'), 'cellar': (37, 24, 43, 39, 'g'), 'chamber': (37, 24, 43, 39, 'u'),
    'kitchen': (6, 41, 14, 47, 'h'), 'hall': (16, 41, 33, 47, 'h'), 'buttery': (35, 41, 39, 47, 'g'), 'solar': (35, 41, 39, 47, 'u'),
}
for k, (x1, z1, x2, z2, f) in ROOMS.items():
    if f == 'g':
        carve(x1, z1, x2, z2, 1, 5)
    elif f == 'u':
        carve(x1, z1, x2, z2, 7, 10)
    else:
        carve(x1, z1, x2, z2, 1, 10)

# ---------- башни ----------
def ring_cells(cx, cz, r0, r1):
    R = int(r1) + 1
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            d = math.hypot(dx, dz)
            if r0 <= d <= r1:
                yield cx + dx, cz + dz, dx, dz

def normal(dx, dz):
    if abs(dx) >= abs(dz):
        return 'east' if dx > 0 else 'west'
    return 'south' if dz > 0 else 'north'

CORNERS = [(0, 0), (X2, 0), (0, Z2), (X2, Z2)]
def round_tower(cx, cz):
    for x, z, dx, dz in ring_cells(cx, cz, 0, 4.6):
        b.pillar(x, z, -3, TT, W)
    for x, z, dx, dz in ring_cells(cx, cz, 0, 2.95):
        b.pillar(x, z, 1, TT - 1, 'air')
        for fy in (0, 6, 11):
            b.set(x, fy, z, FLOOR)
    # цоколь откосом в воду и машикули наверху
    for x, z, dx, dz in ring_cells(cx, cz, 4.61, 5.5):
        if b.name_at(x, 0, z) in ('minecraft:water', 'minecraft:air', None):
            b.pillar(x, z, -3, -1, W)
            b.stairs(x, 0, z, ST, INV[normal(dx, dz)])
        b.stairs(x, TT - 1, z, ST, INV[normal(dx, dz)], half='top')
        b.set(x, TT, z, W)
        b.set(x, TT + 1, z, W)
    for i, (x, z, dx, dz) in enumerate(sorted(ring_cells(cx, cz, 4.61, 5.5), key=lambda c: math.atan2(c[3], c[2]))):
        if i % 2 == 0:
            b.set(x, TT + 2, z, W)
    b.fill(cx - 4, TT, cz - 4, cx + 4, TT, cz + 4, W, replace='minecraft:air')
    for x, z, dx, dz in ring_cells(cx, cz, 0, 4.6):
        b.set(x, TT, z, 'stone_brick_slab' if (x + z) % 2 else 'smooth_stone_slab')

def square_tower(x1, z1, x2, z2, top, out):
    b.fill(x1, -3, z1, x2, top, z2, W)
    b.fill(x1 + 1, 1, z1 + 1, x2 - 1, top - 1, z2 - 1, 'air')
    for fy in (0, 6, 11):
        if fy < top - 2:
            b.fill(x1 + 1, fy, z1 + 1, x2 - 1, fy, z2 - 1, FLOOR)
    ox, oz = OUT[out]
    # пояса на 6 и 12, бойницы на каждой грани
    for x in range(x1 - 1, x2 + 2):
        for z in range(z1 - 1, z2 + 2):
            if (x1 <= x <= x2 and z1 <= z <= z2) or ((x < x1 or x > x2) and (z < z1 or z > z2)):
                continue
            f = 'north' if z > z2 else 'south' if z < z1 else 'west' if x > x2 else 'east'
            if b.name_at(x, 0, z) in (None, 'minecraft:air', 'minecraft:water'):
                b.pillar(x, z, -3, -1, W)
                b.stairs(x, 0, z, ST, f)
            for y in (6, 12):
                if y < top - 2 and b.name_at(x, y, z) in (None, 'minecraft:air', 'minecraft:water'):
                    b.stairs(x, y, z, ST, f, half='top')
    mx, mz = (x1 + x2) // 2, (z1 + z2) // 2
    for x, z in ((mx, z1), (mx, z2), (x1, mz), (x2, mz)):
        for y in (3, 4, 8, 9, 14, 15):
            if y < top - 1:
                b.set(x, y, z, 'glass_pane')
    # машикули: парапет выносом на 1 на ступенях
    cells = []
    for x in range(x1 - 1, x2 + 2):
        for z in range(z1 - 1, z2 + 2):
            if not (x1 <= x <= x2 and z1 <= z <= z2):
                cells.append((x, z))
    for x, z in cells:
        f = 'north' if z > z2 else 'south' if z < z1 else 'west' if x > x2 else 'east'
        if x < x1 and z < z1 or x > x2 and z < z1 or x < x1 and z > z2 or x > x2 and z > z2:
            b.set(x, top - 1, z, W)
        else:
            b.stairs(x, top - 1, z, ST, f, half='top')
        b.set(x, top, z, W)
        b.set(x, top + 1, z, W)
        if (x + z) % 2 == 0:
            b.set(x, top + 2, z, W)
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            b.set(x, top, z, 'stone_brick_slab' if (x + z) % 2 else 'smooth_stone_slab')

for cx, cz in CORNERS:
    round_tower(cx, cz)
# пояса и бойницы на круглых башнях
for cx, cz in CORNERS:
    for x, z, dx, dz in ring_cells(cx, cz, 4.61, 5.5):
        for y in (6, 12):
            if b.name_at(x, y, z) in (None, 'minecraft:air', 'minecraft:water'):
                b.stairs(x, y, z, ST, INV[normal(dx, dz)], half='top')
    for ang in range(0, 360, 45):
        dx, dz = round(4 * math.cos(math.radians(ang))), round(4 * math.sin(math.radians(ang)))
        for y in (3, 4, 8, 9, 14, 15):
            if math.hypot(dx, dz) > 3.5 and b.name_at(cx + dx, y, cz + dz) == 'minecraft:' + W:
                b.set(cx + dx, y, cz + dz, 'glass_pane')
# средние башни: запад, восток, юг (калитка)
square_tower(-4, 21, 1, 28, TT, 'west')
square_tower(44, 21, 49, 28, TT, 'east')
square_tower(19, 48, 26, 53, TT, 'south')
# надвратная башня: две башни и блок над проездом
square_tower(14, -6, 20, 1, GT, 'north')
square_tower(25, -6, 31, 1, GT, 'north')
b.fill(21, -3, -6, 24, GT, -1, W)
b.fill(21, GT, -6, 24, GT, -1, 'stone_brick_slab')
for x in range(21, 25):
    b.stairs(x, GT - 1, -7, ST, 'south', half='top')
    b.set(x, GT, -7, W); b.set(x, GT + 1, -7, W)
    if x % 2 == 0:
        b.set(x, GT + 2, -7, W)
# комната над проездом в надвратном блоке (лебёдка решётки), этаж 12..18
b.fill(15, 12, -5, 30, 18, 0, 'air')
b.fill(15, 11, -5, 30, 11, 0, FLOOR)
for x in (20, 25):
    b.fill(x, 12, -5, x, 18, 0, W)
    b.fill(x, 12, -3, x, 13, -3, 'air')

# проезд ворот
b.fill(21, 1, -7, 24, 5, 9, 'air')
b.fill(21, 0, -7, 24, 0, 9, 'cobblestone')
b.scatter(b.cells(21, 0, -7, 24, 0, 9), [('cobblestone', 4), ('stone_bricks', 2), ('andesite', 1)], seed=4)
for z in (-7, 9):
    for x in (21, 24):
        b.set(x, 5, z, W)
        b.stairs(x + (1 if x == 21 else -1), 5, z, ST, 'west' if x == 21 else 'east', half='top')
    b.set(22, 6, z, TRIM); b.set(23, 6, z, TRIM)
# свод проезда: рёбра через 3 блока
for z in range(-5, 9, 3):
    for x in (21, 24):
        b.stairs(x, 5, z, ST, 'west' if x == 21 else 'east', half='top')
# решётки поднятые и бойницы-"убийственные дыры"
for x in range(21, 25):
    b.set(x, 5, -6, 'iron_bars')
    b.set(x, 5, 4, 'iron_bars')
for x, z in ((22, -2), (23, 1), (22, 4)):
    b.set(x, 6, z, 'iron_trapdoor', half='top', facing='north')

# ---------- корпус: стена двора с окнами и дверями ----------
def court_windows():
    for x in range(12, 34, 4):
        for z in (9, 40):
            out = 'north' if z == 9 else 'south'
            if not (20 <= x <= 25):
                b.window(x, 2, z, 1, 2, 'x', sill=ST, out='south' if z == 9 else 'north')
                b.window(x, 8, z, 1, 2, 'x', sill=ST, out='south' if z == 9 else 'north')
    for z in range(12, 39, 4):
        for x in (9, 36):
            b.window(x, 2, z, 1, 2, 'z', sill=ST, out='east' if x == 9 else 'west')
            b.window(x, 8, z, 1, 2, 'z', sill=ST, out='east' if x == 9 else 'west')
court_windows()
# большой зал и капелла: высокие окна со стрельчатым верхом
for x in (18, 22, 26, 30):
    b.fill(x, 2, 40, x + 1, 7, 40, 'glass_pane')
    b.set(x, 8, 40, 'glass_pane')
    b.stairs(x, 8, 40, ST, 'east', half='top')
    b.stairs(x + 1, 8, 40, ST, 'west', half='top')
    b.set(x, 1, 39, 'stone_brick_slab'); b.set(x + 1, 1, 39, 'stone_brick_slab')
for z in (12, 16, 20):
    b.fill(36, 2, z, 36, 7, z + 1, 'glass_pane')
    b.stairs(36, 8, z, ST, 'south', half='top')
    b.stairs(36, 8, z + 1, ST, 'north', half='top')
# двери со двора
DOORS = [(12, 9, 'north', 'guard'), (32, 9, 'north', 'lodge'), (9, 17, 'west', 'bakehouse'), (9, 32, 'west', 'brewhouse'),
         (36, 21, 'east', 'chapel'), (36, 30, 'east', 'cellar'), (11, 40, 'south', 'kitchen'), (17, 40, 'south', 'hall'),
         (37, 40, 'south', 'buttery')]
for x, y_, f, _ in [(d[0], 1, d[2], d[3]) for d in DOORS]:
    pass
for x, z, f, _ in DOORS:
    xx, zz = (x, z)
    if f == 'south' and x == 37:
        xx, zz = 34, 40
    b.door(xx, 1, zz, 'spruce_door', f)
    b.set(xx, 3, zz, TRIM)
# внутренние двери между комнатами
for x, z, f in ((15, 44, 'east'), (34, 44, 'east'), (5, 24, 'west'), (40, 23, 'east')):
    b.door(x, 1, z, 'spruce_door', f)
b.fill(21, 1, 9, 24, 5, 9, 'air')   # выход проезда во двор

# лестницы на верхний этаж и стены: каменные марши во дворе вдоль стены корпуса
def court_stair(x, z, dx, dz, f, n=11):
    for i in range(n):
        xx, zz = x + dx * i, z + dz * i
        b.fill(xx, 1, zz, xx, i, zz, W) if i > 0 else None
        b.stairs(xx, i + 1, zz, ST, f)
court_stair(10, 30, 0, -1, 'north', 6)        # к двери верхнего этажа запада
b.fill(9, 7, 23, 9, 8, 23, 'air'); b.door(9, 7, 23, 'spruce_door', 'west')
b.fill(10, 1, 23, 10, 6, 24, W)
court_stair(35, 30, 0, -1, 'north', 6)        # к покоям лорда
b.fill(36, 7, 23, 36, 8, 23, 'air')
b.fill(37, 7, 23, 43, 7, 23, W, replace='minecraft:air')
b.fill(36, 7, 24, 36, 8, 24, 'air'); b.door(36, 7, 24, 'spruce_door', 'east')
b.fill(35, 1, 23, 35, 6, 24, W)
b.fill(36, 7, 23, 36, 8, 23, W)
court_stair(30, 11, -1, 0, 'west', 6)         # к верхним комнатам севера
b.fill(30, 1, 10, 31, 1, 10, W)
b.fill(25, 1, 11, 25, 6, 11, W)
b.fill(25, 7, 9, 25, 8, 9, 'air'); b.door(25, 7, 9, 'spruce_door', 'south')
for x in range(26, 31):
    b.set(x, 6, 10, W)
b.set(25, 6, 10, W)
# лестницы в верхнем этаже на крышу-галерею (люк)
for x, z, f in ((19, 5, 'west'), (43, 38, 'west'), (2, 38, 'east'), (26, 5, 'east')):
    for y in range(7, TOP):
        b.set(x, y, z, 'ladder', facing=f)
    b.set(x, TOP, z, 'spruce_trapdoor', half='top', facing=f)

# проходы из корпусов в башни на всех этажах
def tower_link(cells, ys=(1, 7, 12)):
    for y in ys:
        for x, z in cells:
            b.set(x, y, z, 'air'); b.set(x, y + 1, z, 'air')
tower_link([(3, 2), (4, 2), (5, 2)])
tower_link([(42, 2), (41, 2), (40, 2)])
tower_link([(3, 47), (4, 47), (5, 47)])
tower_link([(42, 47), (41, 47), (40, 47)])
tower_link([(1, 24), (2, 24)])
tower_link([(44, 24), (43, 24)])
tower_link([(22, 48), (23, 48), (22, 49), (23, 49)])
tower_link([(19, -1), (19, 0)], ys=(1, 7))
tower_link([(26, -1), (26, 0)], ys=(1, 7))
for x in (19, 26):
    b.set(x, 1, 0, 'air'); b.set(x, 1, 1, 'air'); b.set(x, 2, 1, 'air')
# выходы на стену с башен
for cx, cz in CORNERS:
    sx = 1 if cx == 0 else -1
    sz = 1 if cz == 0 else -1
    b.fill(cx + 3 * sx, 12, cz + sz, cx + 4 * sx, 13, cz + sz, 'air')
    b.fill(cx + sx, 12, cz + 3 * sz, cx + sx, 13, cz + 4 * sz, 'air')

# лестницы внутри башен
def ladder(x, z, f, y1, y2, holes):
    for y in range(y1, y2 + 1):
        b.set(x, y, z, 'ladder', facing=f)
LAD = [(-2, 0, 'east'), (X2 + 2, 0, 'west'), (-2, Z2, 'east'), (X2 + 2, Z2, 'west'),
       (-3, 24, 'east'), (48, 24, 'west'), (20, 52, 'east'), (15, -4, 'east'), (30, -4, 'west')]
for x, z, f in LAD:
    top = GT - 1 if z == -4 else TT - 1
    ladder(x, z, f, 1, top, ())
    b.set(x, top + 1, z, 'spruce_trapdoor', half='top', facing=INV[f])

# ---------- куртины: зубцы, бойницы, откос ----------
def edge_cells():
    for x in range(1, X2):
        yield x, 0, 'north'; yield x, Z2, 'south'
    for z in range(1, Z2):
        yield 0, z, 'west'; yield X2, z, 'east'
def in_tower(x, z):
    for cx, cz in CORNERS:
        if math.hypot(x - cx, z - cz) <= 5.5:
            return True
    return (-5 <= x <= 2 and 20 <= z <= 29) or (43 <= x <= 50 and 20 <= z <= 29) or (18 <= x <= 27 and 47 <= z <= 54) \
        or (13 <= x <= 32 and z <= 2)
for x, z, f in edge_cells():
    if in_tower(x, z):
        continue
    ox, oz = OUT[f]
    b.stairs(x + ox, TOP, z + oz, ST, INV[f], half='top')
    b.set(x + ox, TOP + 1, z + oz, W)
    if (x + z) % 2 == 0:
        b.set(x + ox, TOP + 2, z + oz, W)
    if (x + z) % 6 != 3:
        b.stairs(x + ox, 6, z + oz, ST, INV[f], half='top')
    b.pillar(x + ox, z + oz, -3, -1, W)
    b.stairs(x + ox, 0, z + oz, ST, INV[f])
    # контрфорсы через 6 блоков и бойницы между ними
    along = x if f in ('north', 'south') else z
    if along % 6 == 3:
        b.pillar(x + ox, z + oz, 1, 7, W)
        b.stairs(x + ox, 8, z + oz, ST, INV[f])
    elif along % 6 == 0:
        for y in (3, 4, 8, 9):
            if b.name_at(x - ox, y, z - oz) == 'minecraft:air':
                b.set(x, y, z, 'glass_pane')
        if b.name_at(x - ox, 3, z - oz) == 'minecraft:air':
            b.stairs(x + ox, 2, z + oz, ST, INV[f])
# парапет со стороны двора
for x in range(9, 37):
    for z in (9, 40):
        if b.name_at(x, TOP + 1, z) in (None, 'minecraft:air'):
            b.set(x, TOP + 1, z, WALL)
for z in range(10, 40):
    for x in (9, 36):
        b.set(x, TOP + 1, z, WALL)
# пояс-карниз на стенах двора
for x in range(9, 37):
    for z, f in ((9, 'north'), (40, 'south')):
        b.stairs(x, TOP, z + (1 if z == 9 else -1), ST, f, half='top') if b.name_at(x, TOP, z + (1 if z == 9 else -1)) == 'minecraft:air' else None
for z in range(10, 40):
    for x, f in ((9, 'west'), (36, 'east')):
        xx = x + (1 if x == 9 else -1)
        if b.name_at(xx, TOP, z) == 'minecraft:air':
            b.stairs(xx, TOP, z, ST, f, half='top')
# крыша корпусов свинцовыми плитами
for x in range(1, X2):
    for z in range(1, Z2):
        if not (10 <= x <= 35 and 10 <= z <= 39) and b.name_at(x, TOP, z) == 'minecraft:' + W and b.name_at(x, TOP + 1, z) is None:
            pass

# ---------- барбакан и мосты ----------
BZ1, BZ2 = -19, -12
square_tower(18, BZ1, 27, BZ2, 9, 'north')
b.fill(21, 1, BZ1 - 1, 24, 5, BZ2 + 1, 'air')
b.fill(21, 0, BZ1 - 1, 24, 0, BZ2 + 1, 'cobblestone')
b.fill(20, 1, BZ1 + 1, 20, 5, BZ2 - 1, W); b.fill(25, 1, BZ1 + 1, 25, 5, BZ2 - 1, W)
b.fill(19, 1, BZ1 + 1, 19, 5, BZ2 - 1, W); b.fill(26, 1, BZ1 + 1, 26, 5, BZ2 - 1, W)
b.fill(19, 1, -16, 19, 5, -15, 'air'); b.fill(20, 1, -16, 20, 2, -15, 'air')
for y in range(1, 9):
    b.set(19, y, -16, 'ladder', facing='east')
b.set(19, 6, -16, 'ladder', facing='east')
b.fill(19, 6, BZ1 + 1, 26, 6, BZ2 - 1, FLOOR)
b.set(19, 6, -16, 'ladder', facing='east')
for x in range(21, 25):
    b.set(x, 5, BZ1 - 1, W) if x in (21, 24) else b.set(x, 6, BZ1 - 1, TRIM)
    b.set(x, 5, BZ1 + 1, 'iron_bars')
b.set(22, 5, BZ1 - 1, 'air'); b.set(23, 5, BZ1 - 1, 'air')
b.stairs(22, 5, BZ1 - 1, ST, 'west', half='top'); b.stairs(23, 5, BZ1 - 1, ST, 'east', half='top')
b.set(22, 5, BZ2 + 1, 'air'); b.set(23, 5, BZ2 + 1, 'air')
for x in (18, 27):
    b.set(x, 3, -15, 'air'); b.set(x, 7, -15, 'air')
# мост от берега к барбакану на арках и подъёмный мост к воротам
def bridge(z1, z2, deck, piers):
    for z in range(z1, z2 + 1):
        for x in range(20, 26):
            b.set(x, 0, z, deck if 21 <= x <= 24 else W)
        b.set(20, 1, z, WALL); b.set(25, 1, z, WALL)
        for x in (20, 25):
            b.stairs(x, -1, z, ST, 'east' if x == 20 else 'west', half='top')
    for z in piers:
        b.fill(20, -3, z, 25, -1, z, W)
        b.stairs(20, -1, z - 1, ST, 'south', half='top'); b.stairs(25, -1, z - 1, ST, 'south', half='top')
bridge(MZ1, BZ1 - 2, 'stone_bricks', (-25, -22))
for z in range(BZ2 + 2, -7):
    for x in range(21, 25):
        b.set(x, 0, z, 'spruce_planks')
    b.set(20, 0, z, 'spruce_log', axis='z'); b.set(25, 0, z, 'spruce_log', axis='z')
b.fill(21, -3, -9, 24, -1, -9, W)
for x in (21, 24):
    b.pillar(x, -7, 1, 4, 'chain') if False else None
# цепи подъёмного моста из ниш над воротами
for x in (21, 24):
    b.set(x, 6, -8, 'chain')
    b.set(x, 7, -8, 'chain')
    b.set(x, 8, -8, W)
for x in (20, 25):
    b.set(x, 1, -8, 'spruce_fence')
    b.set(x, 2, -8, 'lantern')
# дорога на берегу
b.scatter(b.cells(21, 0, MZ1 - 3, 24, 0, MZ1 - 1), [('dirt_path', 4), ('gravel', 1), ('coarse_dirt', 1)], seed=6)
for x in (19, 26):
    b.set(x, 1, MZ1 - 2, 'cobblestone_wall'); b.set(x, 2, MZ1 - 2, 'lantern')

# ---------- интерьеры ----------
def lan(x, y, z):
    if 'slab' in (b.name_at(x, y - 1, z) or ''):
        b.set(x, y - 1, z, W)
    b.set(x, y, z, 'lantern')
def hang(x, y, z):
    b.set(x, y, z, 'lantern', hanging='true')

# большой зал: помост, высокий стол, длинные столы, камин, балки, гобелены
X1h, X2h = 16, 33
b.fill(X1h, 1, 41, X1h + 2, 1, 47, 'spruce_slab', type='top')
b.fill(X1h, 0, 41, X2h, 0, 47, 'spruce_planks')
b.scatter(b.cells(20, 0, 42, 33, 0, 46), [('spruce_planks', 3), ('stripped_spruce_wood', 1)], seed=7)
for z in range(42, 47):
    b.set(X1h + 1, 2, z, 'dark_oak_planks') if z in (43, 44, 45) else None
for z in (43, 44, 45):
    b.stairs(X1h, 2, z, 'dark_oak_stairs', 'west')
F.place(b, 'throne', X1h, 2, 44, front='east') if False else None
for z in (43, 45):
    for x in range(21, 32):
        b.set(x, 1, z, 'spruce_fence')
        b.set(x, 2, z, 'spruce_pressure_plate') if False else None
    for x in range(21, 32):
        b.set(x, 2, z, 'spruce_slab', type='top')
for z, f in ((42, 'south'), (46, 'north')):
    for x in range(21, 32, 2):
        b.stairs(x, 1, z, 'spruce_stairs', f)
for x in range(22, 32, 3):
    b.set(x, 3, 43, 'candle', candles=3, lit='true')
    b.set(x, 3, 45, 'candle', candles=2, lit='true')
# камин в южной стене зала
b.fill(24, 1, 48, 27, 4, 48, 'air')
b.fill(24, 1, 48, 27, 1, 48, 'campfire') if False else None
b.set(25, 1, 48, 'campfire'); b.set(26, 1, 48, 'campfire')
b.set(24, 1, 48, 'stone_bricks'); b.set(27, 1, 48, 'stone_bricks')
b.fill(24, 2, 48, 27, 4, 48, 'air')
b.fill(25, 2, 48, 26, 4, 48, 'air')
b.set(24, 2, 48, W); b.set(27, 2, 48, W)
b.stairs(24, 4, 47, ST, 'south', half='top'); b.stairs(27, 4, 47, ST, 'south', half='top')
for x in (24, 25, 26, 27):
    b.set(x, 5, 47, 'stone_brick_slab', type='top')
b.fill(24, 3, 48, 27, 4, 48, W)
for x in (24, 27):
    b.stairs(x, 1, 47, ST, 'north')
for x in range(18, 33, 4):
    b.set(x, 10, 41, 'dark_oak_log', axis='z')
    for z in range(41, 48):
        b.set(x, 10, z, 'dark_oak_log', axis='z')
    hang(x, 9, 44)
for x in (19, 23, 28, 32):
    b.set(x, 5, 47, 'red_wall_banner', facing='north')
b.set(X1h + 1, 6, 47, 'blue_wall_banner', facing='north')
for z in (42, 46):
    lan(X1h + 2, 2, z)
for x in (20, 32):
    lan(x, 1, 41)
# ширма у входа (screens passage)
for z in range(41, 48):
    if z not in (44,):
        b.set(34 - 1, 1, z, 'spruce_fence') if False else None
# кухня: два очага, столы, бочки, котлы
K = (6, 41, 14, 47)
b.fill(6, 0, 41, 14, 0, 47, 'cobblestone')
b.scatter(b.cells(6, 0, 41, 14, 0, 47), [('cobblestone', 3), ('stone_bricks', 2), ('mossy_cobblestone', 1)], seed=8)
for x in (7, 12):
    b.fill(x, 1, 48, x + 1, 3, 48, 'air')
    b.set(x, 1, 48, 'campfire'); b.set(x + 1, 1, 48, 'campfire')
    b.fill(x, 4, 48, x + 1, 4, 48, W)
    b.set(x, 2, 47, 'iron_bars') if False else None
for z in range(42, 46):
    b.set(6, 1, z, 'barrel', facing='up')
b.set(6, 2, 42, 'barrel', facing='up')
b.set(9, 1, 44, 'oak_planks'); b.set(10, 1, 44, 'oak_planks')
b.set(9, 2, 44, 'cake') if False else None
b.set(9, 2, 44, 'bread') if False else None
b.set(9, 2, 44, 'oak_pressure_plate'); b.set(10, 2, 44, 'decorated_pot')
b.set(14, 1, 42, 'smoker', facing='west'); b.set(14, 1, 43, 'furnace', facing='west')
b.set(14, 1, 46, 'water_cauldron', level=3); b.set(13, 1, 47, 'cauldron')
b.set(6, 1, 47, 'crafting_table'); b.set(7, 1, 47, 'chest', facing='north') if False else None
for x in (8, 11):
    hang(x, 9, 44)
    b.set(x, 10, 44, 'chain')
lan(14, 2, 42); lan(6, 3, 42)
b.set(10, 1, 41, 'composter')
# кладовая и солар
b.fill(35, 1, 41, 35, 1, 46, 'barrel', facing='east')
b.fill(35, 2, 41, 35, 2, 44, 'barrel', facing='east')
b.set(39, 1, 47, 'chest', facing='north'); b.set(38, 1, 47, 'chest', facing='north')
b.set(37, 1, 44, 'brewing_stand'); lan(39, 1, 42); lan(36, 4, 47) if False else None
b.set(36, 1, 47, 'decorated_pot')
F.place(b, 'bed_canopy', 38, 7, 45, front='north', wood='dark_oak', color='blue')
F.place(b, 'desk', 36, 7, 42, front='east', wood='dark_oak')
b.set(39, 7, 42, 'bookshelf'); b.set(39, 8, 42, 'bookshelf'); lan(36, 7, 47); hang(37, 10, 44)
b.set(35, 7, 47, 'chest', facing='north')
# сторожевая и привратницкая
F.place(b, 'weapon_rack', 7, 1, 8, front='north')
F.place(b, 'table', 12, 1, 5, front='north')
for x in (11, 13):
    b.stairs(x, 1, 5, 'spruce_stairs', 'east' if x == 13 else 'west')
F.place(b, 'bed', 16, 1, 3, front='south', color='red'); F.place(b, 'bed', 18, 1, 3, front='south', color='red')
b.set(6, 1, 2, 'chest', facing='south'); b.set(19, 1, 8, 'barrel', facing='up')
lan(9, 1, 2); hang(12, 5, 5); lan(18, 1, 8)
F.place(b, 'table', 33, 1, 5, front='north', wood='spruce')
b.set(30, 1, 2, 'lectern', facing='south'); b.set(39, 1, 2, 'chest', facing='south')
b.set(26, 1, 2, 'barrel', facing='up'); b.set(27, 1, 2, 'barrel', facing='up')
F.place(b, 'bed', 37, 1, 7, front='north', color='brown')
lan(26, 1, 8); hang(33, 5, 5); lan(39, 1, 8)
# верх севера: покои гостей и оружейная, комната лебёдки
F.place(b, 'bed', 7, 7, 3, front='south', color='green'); F.place(b, 'bed', 10, 7, 3, front='south', color='green')
F.place(b, 'wardrobe', 14, 7, 2, front='south') if False else None
b.set(13, 7, 2, 'chest', facing='south'); b.set(17, 7, 8, 'bookshelf'); b.set(18, 7, 8, 'bookshelf')
F.place(b, 'table', 15, 7, 5, front='north')
lan(6, 7, 8); hang(12, 10, 5); lan(19, 7, 2)
F.place(b, 'weapon_rack', 27, 7, 2, front='south'); F.place(b, 'weapon_rack', 33, 7, 2, front='south')
b.set(38, 7, 2, 'anvil', facing='west'); b.set(39, 7, 8, 'grindstone', face='floor', facing='north')
b.set(30, 7, 8, 'smithing_table'); b.set(35, 7, 8, 'barrel', facing='up')
lan(26, 7, 8); hang(32, 10, 5); lan(39, 7, 5)
# лебёдка решётки: барабан из брёвен и цепи
for x in (21, 24):
    b.set(x, 7, -3, 'dark_oak_log', axis='z'); b.set(x, 8, -3, 'chain')
b.fill(22, 7, -3, 23, 7, -3, 'stripped_dark_oak_log', axis='x')
b.set(22, 7, 6, 'barrel', facing='up'); b.set(23, 7, 7, 'chest', facing='west')
lan(21, 7, 2); lan(24, 7, 6); hang(22, 10, 0)
b.set(21, 6, 3, 'spruce_trapdoor', half='top', facing='north') if False else None
# пекарня и пивоварня
b.set(2, 1, 12, 'smoker', facing='east'); b.set(2, 1, 13, 'furnace', facing='east'); b.set(2, 1, 14, 'smoker', facing='east')
F.place(b, 'table_wide', 5, 1, 18, front='east') if False else None
b.set(5, 1, 17, 'oak_planks'); b.set(5, 1, 18, 'oak_planks'); b.set(5, 2, 17, 'oak_pressure_plate'); b.set(5, 2, 18, 'decorated_pot')
b.set(2, 1, 22, 'barrel', facing='east'); b.set(2, 1, 21, 'barrel', facing='east'); b.set(8, 1, 22, 'composter')
b.set(8, 1, 11, 'hay_block'); b.set(8, 2, 11, 'hay_block')
lan(4, 1, 10); lan(7, 1, 23); hang(5, 5, 14)
F.place(b, 'keg_wall', 2, 1, 30, front='east') if 'keg_wall' in F.R else None
for z in range(26, 39, 3):
    b.set(2, 1, z, 'barrel', facing='east'); b.set(2, 2, z, 'barrel', facing='east')
b.set(6, 1, 32, 'cauldron'); b.set(6, 1, 33, 'water_cauldron', level=2); b.set(8, 1, 38, 'brewing_stand')
lan(8, 1, 26); lan(4, 1, 39); hang(5, 5, 32)
# казарма верхнего запада
for z in range(11, 39, 4):
    F.place(b, 'bed', 2, 7, z, front='east', color='red')
    b.set(2, 7, z + 2, 'chest', facing='east') if z + 2 < 39 else None
for z in (14, 22, 30, 37):
    b.set(8, 7, z, 'barrel', facing='up')
for z in (12, 20, 28, 36):
    hang(5, 10, z)
lan(8, 7, 11); lan(8, 7, 25)
# капелла два света: алтарь у востока, скамьи, витражи на внешней стене
b.fill(37, 0, 10, 43, 0, 22, 'polished_andesite')
b.scatter([c for c in b.cells(37, 0, 10, 43, 0, 22) if (c[0] + c[2]) % 2 == 0], [('polished_diorite', 1)], seed=1)
b.fill(43, 1, 14, 43, 1, 18, 'smooth_stone_slab') if False else None
b.set(42, 1, 16, 'chiseled_stone_bricks'); b.set(42, 1, 15, 'polished_andesite'); b.set(42, 1, 17, 'polished_andesite')
b.set(42, 2, 16, 'candle', candles=4, lit='true'); b.set(42, 2, 15, 'candle', candles=1, lit='true'); b.set(42, 2, 17, 'candle', candles=1, lit='true')
b.set(43, 4, 16, 'white_wall_banner', facing='west')
for x in range(38, 41, 2):
    for z in list(range(11, 15)) + list(range(18, 22)):
        b.stairs(x, 1, z, 'dark_oak_stairs', 'west')
for z in (13, 16, 19):
    b.fill(44, 3, z, 45, 7, z, 'air') if False else None
    b.fill(44, 3, z, 44, 7, z, 'blue_stained_glass_pane'); b.fill(45, 3, z, 45, 7, z, 'red_stained_glass_pane')
for z in (12, 20):
    hang(40, 8, z); b.set(40, 9, z, 'chain'); b.set(40, 10, z, 'chain')
lan(37, 1, 10); lan(37, 1, 22); lan(43, 1, 10); lan(43, 1, 22)
# винный погреб и покои лорда
for z in range(25, 39, 2):
    b.set(43, 1, z, 'barrel', facing='west'); b.set(43, 2, z, 'barrel', facing='west')
b.set(37, 1, 38, 'chest', facing='east'); b.set(37, 1, 37, 'chest', facing='east'); b.set(40, 1, 31, 'decorated_pot')
lan(37, 1, 25); lan(40, 1, 39); hang(40, 5, 31)
F.place(b, 'bed_canopy', 41, 7, 27, front='west', wood='dark_oak', color='red')
F.place(b, 'fireplace', 43, 7, 33, front='west') if 'fireplace' in F.R else None
F.place(b, 'desk', 38, 7, 37, front='north', wood='dark_oak')
b.set(37, 7, 25, 'bookshelf'); b.set(37, 8, 25, 'bookshelf'); b.set(38, 7, 25, 'chest', facing='south')
b.set(40, 7, 31, 'red_carpet'); b.set(39, 7, 31, 'red_carpet'); b.set(40, 7, 32, 'red_carpet'); b.set(39, 7, 32, 'red_carpet')
lan(37, 7, 30); lan(43, 7, 38); hang(40, 10, 34)

# башни: кладовые внизу, спальни, караульни наверху
TROOMS = [(0, 0), (X2, 0), (0, Z2), (X2, Z2)]
for i, (cx, cz) in enumerate(TROOMS):
    sx = 1 if cx == 0 else -1
    b.set(cx + sx * 2, 1, cz - 1 if cz else cz + 1, 'barrel', facing='up')
    b.set(cx, 1, cz + (2 if cz == 0 else -2), 'chest', facing='north' if cz == 0 else 'south')
    b.set(cx - sx, 1, cz + (2 if cz == 0 else -2), 'barrel', facing='up')
    lan(cx + sx, 1, cz - sx * 0 + (-1 if cz == 0 else 1))
    b.set(cx, 7, cz + (2 if cz == 0 else -2), 'red_bed' if False else 'chest', facing='north' if cz == 0 else 'south')
    b.set(cx - sx * 2, 7, cz + (1 if cz == 0 else -1), 'barrel', facing='up')
    lan(cx + sx, 7, cz - (1 if cz == 0 else -1))
    b.set(cx + sx * 0, 12, cz - (2 if cz == 0 else -2), 'crafting_table')
    b.set(cx - sx, 12, cz - (2 if cz == 0 else -2), 'barrel', facing='up')
    lan(cx + sx * 0, 12, cz)
    b.set(cx + 1, 12, cz + 1, 'lantern') if False else None
    hang(cx, 16, cz) if False else None
    lan(cx, 18, cz)
for x1, z1, x2, z2, top in ((-4, 21, 1, 28, TT), (44, 21, 49, 28, TT), (19, 48, 26, 53, TT), (14, -6, 20, 1, GT), (25, -6, 31, 1, GT)):
    mx, mz = (x1 + x2) // 2, (z1 + z2) // 2
    for fy in (1, 7, 12):
        lan(mx, fy, mz)
        b.set(mx + 1, fy, z1 + 1, 'barrel', facing='up')
        b.set(mx - 1 if mx - 1 > x1 else mx + 1, fy, z2 - 1, 'chest', facing='north')
    lan(mx, top + 1, mz)
# караульня над воротами
F.place(b, 'table', 17, 12, -2, front='east'); b.set(29, 12, -4, 'chest', facing='west'); lan(22, 12, -1); lan(16, 12, -4)
F.place(b, 'weapon_rack', 28, 12, 0, front='north'); b.set(22, 12, -5, 'barrel', facing='up'); lan(28, 12, -2)
for x in range(15, 31, 3):
    b.set(x, 15, -6, 'air') if b.name_at(x, 15, -6) == 'minecraft:' + W else None
# барбакан наверху
F.place(b, 'table', 22, 7, -15, front='north'); b.set(26, 7, -13, 'barrel', facing='up'); b.set(26, 7, -18, 'chest', facing='west')
lan(21, 7, -13); lan(24, 7, -18); lan(22, 10, -15)
lan(21, 1, BZ1 + 2) if False else None

for x, z in ((21, 3), (24, -2), (21, -4)):
    b.set(x, 1, z, 'barrel', facing='up')
b.set(24, 1, 6, 'hay_block'); b.set(24, 2, 6, 'hay_block'); lan(21, 1, 7); lan(24, 1, -5)
b.set(21, 1, -13, 'barrel', facing='up'); b.set(24, 1, -18, 'barrel', facing='up'); lan(24, 1, -13); lan(21, 1, -18)

# двор: колодец, повозка, дорожки, мишени
F.place(b, 'well', 22, 1, 25, front='north')
F.place(b, 'hay_cart', 13, 1, 34, front='east')
F.place(b, 'training_dummy', 31, 1, 14, front='south')
b.scatter([c for c in b.cells(21, 0, 10, 24, 0, 39)], [('dirt_path', 3), ('cobblestone', 2), ('gravel', 1)], seed=11)
b.scatter([c for c in b.cells(10, 0, 39, 35, 0, 39)], [('dirt_path', 3), ('cobblestone', 1)], seed=12)
for x, z in ((12, 12), (33, 12), (12, 37), (33, 37), (17, 25), (28, 25)):
    b.set(x, 1, z, 'cobblestone_wall'); b.set(x, 2, z, 'lantern')
b.set(30, 1, 36, 'hay_block'); b.set(31, 1, 36, 'hay_block'); b.set(30, 2, 36, 'hay_block')
b.set(16, 1, 12, 'barrel', facing='up'); b.set(16, 1, 13, 'barrel', facing='up')
for x, z in ((11, 19), (11, 21), (34, 32)):
    b.set(x, 1, z, 'flowering_azalea') if False else b.set(x, 1, z, 'potted_red_tulip')

# ---------- фасады: градиент, мох у воды, износ ----------
outer = []
for (x, y, z), s in list(b.blocks.items()):
    if s == 'minecraft:' + W and y >= -1 and (x <= 1 or x >= X2 - 1 or z <= 1 or z >= Z2 - 1 or x < 0 or z < 0 or x > X2 or z > Z2):
        outer.append((x, y, z))
b.gradient(outer, ['mossy_stone_bricks', W, W, W, W], seed=13, spread=1.3)
b.wear(outer, W, ['cracked_stone_bricks', 'mossy_stone_bricks', 'andesite'], seed=14, low=4, corner=0.3)
# кладка неровная: разные камни кластерами, как у старых замков
rest = [c for c in outer if b.name_at(*c) == 'minecraft:' + W]
b.scatter(rest, [(W, 12), ('cracked_stone_bricks', 3), ('tuff_bricks', 2), ('andesite', 1)], seed=16)
inner = [(x, y, z) for (x, y, z), s in b.blocks.items() if s == 'minecraft:' + W and 9 <= x <= 36 and 9 <= z <= 40]
b.scatter([c for c in inner if (c[0] * 5 + c[1] * 3 + c[2]) % 11 == 0], [('cracked_stone_bricks', 2), ('tuff_bricks', 1)], seed=15)
# плющ на старых стенах
for x, z, f in ((10, -1, 'south'), (36, -1, 'south'), (-1, 12, 'east'), (X2 + 1, 36, 'west')):
    for y in range(1, 6):
        if b.name_at(x, y, z) in (None, 'minecraft:air'):
            b.set(x, y, z, 'vine', **{f: 'true'})

# лестницы держатся только на полной грани: бойницы за ними закладываем
LBACK = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}
for (x, y, z), s in list(b.blocks.items()):
    if s.startswith('minecraft:ladder'):
        f = s.split('facing=')[1].split(',')[0].rstrip(']')
        dx, dz = LBACK[f]
        if b.name_at(x + dx, y, z + dz) != 'minecraft:' + W and 'pane' in (b.name_at(x + dx, y, z + dz) or ''):
            b.set(x + dx, y, z + dz, W)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    fmts = ('nbt', 'datapack', 'materials', 'png') if '--quick' not in sys.argv else ('nbt', 'png')
    print(b.save_all(os.path.join(out, 'bodiam_castle'), formats=fmts))
    print(b.size(), len(b.blocks))
