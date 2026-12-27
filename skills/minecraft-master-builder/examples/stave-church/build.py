# Ставкирка по мотивам Хеддаля (Норвегия, XIII век), масштаб около 3:2: северный памятник
# Ярусы крутых крыш из чёрного гонта, наружная галерея (свалганг), драконы на коньках, башенка на коньке,
# алтарная часть с апсидой, внутри высокий неф на столбах-ставах; вокруг погост со звонницей и рунными камнями
import os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('stave_church', mode='vanilla')
BOARD = 'stripped_dark_oak_log'     # вертикальные доски стен
BOARD2 = 'dark_oak_log'
PL = 'dark_oak_planks'
TR = 'spruce_planks'                # светлая отделка и пол
TR_ST = 'spruce_stairs'
SH = 'deepslate_tiles'              # гонт
SH_ST = 'deepslate_tile_stairs'
SH_SL = 'deepslate_tile_slab'
STAVE = 'stripped_spruce_log'
BASE = 'cobblestone'
INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}

def empty(x, y, z):
    return b.name_at(x, y, z) in (None, 'minecraft:air')

def lan(x, y, z):
    if empty(x, y, z):
        b.set(x, y, z, 'lantern')

def hang(x, y, z, top):
    for yy in range(y + 1, top):
        b.set(x, yy, z, 'chain')
    b.set(x, y, z, 'lantern', hanging='true')

def board(x, y, z):
    # доски в шахматку: тёмные и светлые столбы, у земли каменный цоколь
    b.set(x, y, z, BOARD if (x + z) % 2 else BOARD2, axis='y')

def ring_roof(x1, z1, x2, z2, inner, Y, step=2, skip=None):
    # ярус кровли со всех сторон, поднимается внутрь; inner: прямоугольник без кровли
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if inner and inner[0] <= x <= inner[2] and inner[1] <= z <= inner[3]:
                continue
            if skip and skip(x, z):
                continue
            d = {'east': x - x1, 'west': x2 - x, 'south': z - z1, 'north': z2 - z}
            f = min(d, key=d.get)
            i = d[f]
            base = Y + step * i
            for y in range(base, base + step - 1):
                b.set(x, y, z, SH)
            b.stairs(x, base + step - 1, z, SH_ST, f)

def steep_gable(x1, x2, z1, z2, Y, wall_from, step=2):
    # крутая двускатная кровля, конёк вдоль x, фронтоны на x1+1 и x2-1 до низа кровли
    w = z2 - z1 + 1
    for z in range(z1, z2 + 1):
        i = min(z - z1, z2 - z)
        mid = w % 2 == 1 and i == w // 2
        base = Y + step * i
        for x in range(x1, x2 + 1):
            if mid:
                for y in range(base - step, base):
                    b.set(x, y, z, SH)
                b.set(x, base, z, SH_SL)
            else:
                for y in range(base, base + step - 1):
                    b.set(x, y, z, SH)
                b.stairs(x, base + step - 1, z, SH_ST, 'south' if z - z1 < z2 - z else 'north')
        for x in (x1 + 1, x2 - 1):
            top = (base - step) if mid else base
            for y in range(wall_from, top):
                if empty(x, y, z):
                    board(x, y, z)
    return Y + step * (w // 2)

def dragon(x, y, z, out):
    # голова дракона на конце конька: шея загибается вверх
    dx = -1 if out == 'west' else 1
    b.set(x, y, z, 'dark_oak_fence')
    b.set(x + dx, y + 1, z, 'dark_oak_fence')
    b.set(x + dx, y, z, 'dark_oak_fence')
    b.stairs(x + 2 * dx, y + 1, z, 'dark_oak_stairs', INV[out], half='top')
    b.set(x + 2 * dx, y + 2, z, 'dark_oak_trapdoor', half='bottom', facing=out, open='true')

# ---------- участок ----------
GX1, GZ1, GX2, GZ2 = -14, -12, 48, 40
b.fill(GX1, -2, GZ1, GX2, -2, GZ2, 'stone')
b.fill(GX1, -1, GZ1, GX2, -1, GZ2, 'dirt')
b.fill(GX1, 0, GZ1, GX2, 0, GZ2, 'grass_block')

# ---------- неф: наружные стены, центральная часть на ставах ----------
NX1, NZ1, NX2, NZ2 = 4, 4, 24, 24          # стены боковых нефов
CX1, CZ1, CX2, CZ2 = 8, 8, 20, 20          # центральный неф
b.fill(NX1 - 4, 0, NZ1 - 4, NX2 + 4, 0, NZ2 + 4, BASE)
b.fill(NX1, 0, NZ1, NX2, 0, NZ2, TR)
for x in range(NX1, NX2 + 1):
    for z in range(NZ1, NZ2 + 1):
        if x in (NX1, NX2) or z in (NZ1, NZ2):
            b.set(x, 0, z, BASE)
            for y in range(1, 8):
                board(x, y, z)
# центральный неф: ставы через 2, между ними арки с андреевскими крестами, выше световой ярус
for x in range(CX1, CX2 + 1):
    for z in range(CZ1, CZ2 + 1):
        if not (x in (CX1, CX2) or z in (CZ1, CZ2)):
            continue
        if (x - CX1) % 3 == 0 and (z - CZ1) % 3 == 0 or (x in (CX1, CX2) and z in (CZ1, CZ2)):
            b.pillar(x, z, 1, 21, STAVE)
        else:
            corner_line = x in (CX1, CX2)
            f_in = ('east' if x == CX1 else 'west') if corner_line else ('south' if z == CZ1 else 'north')
            k = (z - CZ1) % 3 if corner_line else (x - CX1) % 3
            b.stairs(x, 5, z, TR_ST, ('north' if k == 1 else 'south') if corner_line else ('west' if k == 1 else 'east'), half='top')
            b.set(x, 6, z, 'dark_oak_planks')
            for y in range(7, 22):
                b.set(x, y, z, PL if y not in (12, 13) else 'spruce_planks')
# круглые окошки светового яруса над кровлей боковых нефов
for t in (11, 14, 17):
    for x, z in ((CX1, t), (CX2, t), (t, CZ1), (t, CZ2)):
        b.set(x, 17, z, 'glass_pane'); b.set(x, 18, z, 'glass_pane')
# кровля боковых нефов и галереи
ring_roof(NX1, NZ1, NX2, NZ2, (CX1, CZ1, CX2, CZ2), 8)
for x in range(NX1, NX2 + 1):
    for z in range(NZ1, NZ2 + 1):
        if x in (NX1, NX2) or z in (NZ1, NZ2):
            board(x, 8, z) if b.name_at(x, 8, z) == 'minecraft:' + SH else None
TOP = steep_gable(CX1 - 1, CX2 + 1, CZ1 - 1, CZ2 + 1, 22, 21)
dragon(CX1 - 2, TOP, 14, 'west'); dragon(CX2 + 2, TOP, 14, 'east')
for x in (CX1 - 1, CX2 + 1):
    b.set(x, TOP - 1, 14, SH)
# башенка на коньке: звонница с арками, ярус кровли, шпиль
for y in range(TOP - 3, TOP + 6):
    for x in range(13, 16):
        for z in range(13, 16):
            b.set(x, y, z, PL if (x, z) != (14, 14) else 'air')
for x, z in ((13, 13), (15, 13), (13, 15), (15, 15)):
    b.pillar(x, z, TOP - 3, TOP + 5, STAVE)
for x, z in ((14, 13), (14, 15), (13, 14), (15, 14)):
    for y in (TOP + 2, TOP + 3):
        b.set(x, y, z, 'air')
b.set(14, TOP + 3, 14, 'bell', attachment='ceiling')
b.set(14, TOP + 4, 14, PL)
ring_roof(12, 12, 16, 16, (13, 13, 15, 15), TOP + 6, step=1)
b.fill(13, TOP + 6, 13, 15, TOP + 8, 15, STAVE, axis='y')
ring_roof(12, 12, 16, 16, None, TOP + 9, step=2)
b.set(14, TOP + 13, 14, SH)
b.set(14, TOP + 14, 14, 'dark_oak_fence'); b.set(14, TOP + 15, 14, 'lightning_rod')
for x, z, f in ((12, 14, 'west'), (16, 14, 'east')):
    b.set(x, TOP + 12, z, 'dark_oak_fence') if False else None

# ---------- алтарная часть и апсида ----------
b.fill(NX2, 0, 9, 32, 0, 19, BASE)
b.fill(NX2 + 1, 0, 10, 31, 0, 18, TR)
for x in range(NX2, 33):
    for z in range(9, 20):
        if x == 32 or z in (9, 19):
            for y in range(1, 11):
                board(x, y, z)
b.fill(NX2, 1, 12, NX2, 6, 16, 'air')
b.fill(CX2, 1, 12, CX2, 4, 16, 'air') if False else None
CT = steep_gable(NX2 + 1, 33, 8, 20, 11, 11)
dragon(34, CT, 14, 'east')
b.fill(32, 0, 11, 36, 0, 17, BASE)
b.fill(33, 0, 12, 35, 0, 16, TR)
for x in range(33, 37):
    for z in range(11, 18):
        if x == 36 or z in (11, 17):
            for y in range(1, 8):
                board(x, y, z)
b.fill(32, 1, 12, 32, 6, 16, 'air')
ring_roof(33, 10, 37, 18, None, 8, skip=lambda x, z: False)
b.set(35, 14, 14, SH); b.set(35, 15, 14, 'dark_oak_fence'); b.set(35, 16, 14, 'lightning_rod')

# ---------- свалганг: наружная галерея с арочками ----------
SKIP = lambda x, z: x >= NX2 + 1 and 7 <= z <= 21
ring_roof(0, 0, 28, 28, (NX1, NZ1, NX2, NZ2), 4, step=1, skip=SKIP)
for x in range(1, 28):
    for z in range(1, 28):
        if not (x in (1, 27) or z in (1, 27)) or SKIP(x, z) or (NX1 <= x <= NX2 and NZ1 <= z <= NZ2):
            continue
        b.set(x, 0, z, BASE)
        along = z if x in (1, 27) else x
        if along % 2 == 0:
            b.pillar(x, z, 1, 4, STAVE)
        else:
            b.set(x, 1, z, PL)
            b.set(x, 4, z, 'dark_oak_trapdoor', half='top', facing='north' if x in (1, 27) else 'east', open='false')
for x in range(2, 27):
    for z in range(2, 27):
        if (NX1 <= x <= NX2 and NZ1 <= z <= NZ2) or SKIP(x, z) or not (2 <= x <= 3 or 25 <= x <= 26 or 2 <= z <= 3 or 25 <= z <= 26):
            continue
        b.set(x, 0, z, TR)
# входы: западный портал с резьбой и южная дверь
for x, z, f in ((NX1, 14, 'west'), (14, NZ2, 'south')):
    b.door(x, 1, z, 'dark_oak_door', f)
    if f == 'west':
        b.set(1, 1, 14, 'air'); b.set(1, 1, 13, 'air'); b.set(1, 1, 15, 'air')
        for zz in (13, 15):
            b.set(x - 1, 1, zz, 'dark_oak_trapdoor', facing='west', open='true'); b.set(x - 1, 2, zz, 'dark_oak_trapdoor', facing='west', open='true')
        b.stairs(x - 1, 3, 14, 'dark_oak_stairs', 'east', half='top')
    else:
        b.set(14, 1, 27, 'air'); b.set(13, 1, 27, 'air'); b.set(15, 1, 27, 'air')
        for xx in (13, 15):
            b.set(xx, 1, z + 1, 'dark_oak_trapdoor', facing='south', open='true'); b.set(xx, 2, z + 1, 'dark_oak_trapdoor', facing='south', open='true')
        b.stairs(14, 3, z + 1, 'dark_oak_stairs', 'north', half='top')
# окошки в стенах боковых нефов
for t in (8, 11, 17, 20):
    for x, z in ((NX1, t), (t, NZ1), (t, NZ2)):
        b.set(x, 5, z, 'glass_pane')
# лестницы на звонницу не нужны: колокол виден снаружи

# ---------- интерьер ----------
# скамьи в центральном нефе лицом к алтарю
for z in (10, 11, 12, 16, 17, 18):
    for x in range(10, 18, 3):
        b.stairs(x, 1, z, TR_ST, 'west')
        b.stairs(x + 1, 1, z, TR_ST, 'west')
for x in range(9, 20):
    b.set(x, 1, 14, 'red_carpet')
for x in range(21, 32):
    b.set(x, 1, 14, 'red_carpet')
# купель и кафедра
b.set(10, 1, 14, 'cauldron') if False else None
b.set(6, 1, 6, 'water_cauldron', level=3)
b.set(19, 1, 9, TR); b.set(19, 2, 9, 'spruce_trapdoor', half='bottom', facing='south', open='true'); b.set(19, 3, 9, 'lectern', facing='west') if False else b.set(19, 2, 10, 'lectern', facing='south')
# люстры с потолка нефа
for x, z in ((11, 11), (17, 11), (11, 17), (17, 17)):
    hang(x, 9, z, TOP - 8)
hang(14, 10, 14, TOP - 4)
# боковые нефы: лавки вдоль стен, свечи, знамёна
for z in (7, 21):
    for x in (7, 13, 19):
        F.place(b, 'bench', x, 1, z, front='north' if z == 21 else 'south', wood='spruce')
for x in (6, 22):
    for z in (10, 18):
        F.place(b, 'bench', x, 1, z, front='east' if x == 6 else 'west', wood='spruce')
for x, z in ((5, 5), (23, 5), (5, 23), (23, 23), (5, 9), (5, 19), (23, 9), (23, 19)):
    lan(x, 1, z)
for t in (10, 18):
    b.set(NX1 + 1, 3, t, 'red_wall_banner', facing='east')
# алтарь в апсиде, хор
b.fill(29, 0, 10, 31, 0, 18, 'spruce_planks')
b.set(34, 1, 14, 'chiseled_stone_bricks')
b.set(34, 2, 14, 'candle', candles=3, lit='true')
for z in (13, 15):
    b.set(34, 1, z, 'polished_andesite'); b.set(34, 2, z, 'candle', candles=2, lit='true')
b.set(35, 2, 14, 'blue_wall_banner', facing='west')
b.set(35, 2, 12, 'red_wall_banner', facing='west'); b.set(35, 2, 16, 'red_wall_banner', facing='west')
for z in (12, 16):
    b.set(35, 1, z, 'chest', facing='west')
for z in (11, 17):
    b.stairs(28, 1, z, TR_ST, 'east'); b.stairs(29, 1, z, TR_ST, 'east'); b.stairs(30, 1, z, TR_ST, 'east')
for x, z in ((25, 10), (25, 18), (31, 10), (31, 18), (33, 12), (33, 16)):
    lan(x, 1, z)
hang(28, 6, 14, CT - 4)
# галерея: лавки и фонари
for x, z in ((3, 6), (3, 22), (6, 3), (22, 3), (6, 25), (22, 25)):
    lan(x, 1, z)
for x, z, f in ((2, 9, 'east'), (2, 19, 'east'), (10, 2, 'south'), (18, 2, 'south'), (10, 26, 'north'), (18, 26, 'north')):
    F.place(b, 'bench', x, 1, z, front=f, wood='spruce')

# ---------- погост: ограда, звонница, рунные камни, могилы ----------
for x in range(-10, 45):
    for z in (-8, 36):
        b.set(x, 1, z, 'mossy_cobblestone_wall' if (x * 7) % 5 == 0 else 'cobblestone_wall')
for z in range(-8, 37):
    for x in (-10, 44):
        b.set(x, 1, z, 'mossy_cobblestone_wall' if (z * 7) % 5 == 0 else 'cobblestone_wall')
for z in (13, 14, 15):
    b.set(-10, 1, z, 'air')
b.pillar(-10, 12, 1, 2, 'stone_bricks'); b.pillar(-10, 16, 1, 2, 'stone_bricks')
b.set(-10, 3, 12, 'lantern'); b.set(-10, 3, 16, 'lantern')
b.scatter(b.cells(-9, 0, 13, 0, 0, 15), [('gravel', 3), ('dirt_path', 2), ('coarse_dirt', 1)], seed=5)
b.scatter(b.cells(13, 0, 28, 15, 0, 35), [('gravel', 3), ('dirt_path', 2)], seed=6)
# звонница (стапул)
SX1, SZ1, SX2, SZ2 = -7, 26, -3, 30
b.fill(SX1, 0, SZ1, SX2, 0, SZ2, BASE)
for x in range(SX1, SX2 + 1):
    for z in range(SZ1, SZ2 + 1):
        if x in (SX1, SX2) or z in (SZ1, SZ2):
            for y in range(1, 9):
                board(x, y, z)
b.fill(SX1 + 1, 1, SZ1 + 1, SX2 - 1, 8, SZ2 - 1, 'air')
b.fill(SX1 + 1, 0, SZ1 + 1, SX2 - 1, 0, SZ2 - 1, TR)
for x, z in ((SX1, SZ1), (SX2, SZ1), (SX1, SZ2), (SX2, SZ2)):
    b.pillar(x, z, 1, 12, STAVE)
for y in range(9, 13):
    for x in range(SX1 + 1, SX2):
        for z in (SZ1, SZ2):
            b.set(x, y, z, 'air' if 10 <= y <= 11 else PL)
    for z in range(SZ1 + 1, SZ2):
        for x in (SX1, SX2):
            b.set(x, y, z, 'air' if 10 <= y <= 11 else PL)
b.fill(SX1 + 1, 9, SZ1 + 1, SX2 - 1, 9, SZ2 - 1, TR)
b.set(SX1 + 2, 12, SZ1 + 2, PL); b.set(SX1 + 2, 11, SZ1 + 2, 'bell', attachment='ceiling')
ring_roof(SX1 - 1, SZ1 - 1, SX2 + 1, SZ2 + 1, None, 13)
b.set(SX1 + 2, 19, SZ1 + 2, 'lightning_rod')
b.door(SX2, 1, SZ1 + 2, 'dark_oak_door', 'east')
for y in range(1, 9):
    b.set(SX1 + 1, y, SZ1 + 1, 'ladder', facing='south')
b.set(SX1 + 1, 9, SZ1 + 1, 'spruce_trapdoor', half='top', facing='south')
lan(SX2 - 1, 1, SZ2 - 1); lan(SX1 + 2, 10, SZ2 - 1)
b.set(SX2 - 1, 1, SZ1 + 1, 'barrel', facing='up'); b.set(SX1 + 1, 1, SZ2 - 1, 'chest', facing='east')
# рунные камни
for x, z in ((-4, 8), (-4, 20), (36, 4), (36, 24), (6, 33), (22, 33)):
    b.set(x, 0, z, 'mossy_cobblestone')
    b.set(x, 1, z, 'stone'); b.set(x, 2, z, 'chiseled_stone_bricks'); b.set(x, 3, z, 'stone_slab')
    b.set(x, 1, z + 1, 'moss_carpet')
# могилы
for i, (x, z) in enumerate([(30, 26), (33, 26), (36, 28), (39, 26), (30, 31), (33, 31), (39, 31), (41, 28), (-6, 0), (-3, 0), (-6, -5), (-3, -5), (32, -4), (36, -4), (40, -4)]):
    F.place(b, 'grave', x, 1, z, front='north')
    b.set(x + 1, 1, z + 1, ['poppy', 'cornflower', 'oxeye_daisy', 'blue_orchid'][i % 4])
# ели
def spruce(x, z, h):
    b.set(x, 0, z, 'podzol')
    for y in range(1, h):
        b.set(x, y, z, 'spruce_log')
    for y in range(3, h + 2):
        r = max(0, (h + 1 - y) // 2)
        r = min(r, 2)
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if abs(dx) + abs(dz) <= r + (1 if r > 1 else 0) and empty(x + dx, y, z + dz):
                    b.set(x + dx, y, z + dz, 'spruce_leaves', persistent='true')
    b.set(x, h + 1, z, 'spruce_leaves', persistent='true')
for x, z, h in ((-8, -6, 11), (42, -6, 12), (42, 34, 10), (-8, 34, 12), (40, 10, 9), (40, 18, 11), (-8, 4, 9), (-8, 22, 10)):
    spruce(x, z, h)
b.scatter([c for c in b.cells(GX1, 0, GZ1, GX2, 0, GZ2) if b.name_at(*c) == 'minecraft:grass_block'], [('grass_block', 90), ('podzol', 2), ('coarse_dirt', 1), ('moss_block', 4)], seed=9)
for (x, y, z) in b.cells(GX1, 0, GZ1, GX2, 0, GZ2):
    if (x * 31 + z * 17) % 23 == 0 and b.name_at(x, 0, z) in ('minecraft:grass_block', 'minecraft:moss_block') and empty(x, 1, z):
        b.set(x, 1, z, 'fern' if (x + z) % 2 else 'short_grass')

# свет: щели под коньком, звонница башенки, ниша под шатром, фонари у апсиды
for x in range(CX1, CX2 + 1):
    for z in (CZ1, CZ2):
        for y in (22, 23):
            if empty(x, y, z):
                b.set(x, y, z, PL)
b.set(14, TOP + 1, 14, PL); b.set(14, TOP + 2, 14, 'lantern')
b.fill(13, TOP + 9, 13, 15, TOP + 10, 15, PL)
b.fill(14, TOP + 11, 14, 14, TOP + 12, 14, PL)
for x, z in ((34, 9), (34, 19), (37, 14)):
    lan(x, 1, z)

# ---------- цоколь и износ ----------
base = [c for c, s in b.blocks.items() if s == 'minecraft:' + BASE]
b.scatter(base, [(BASE, 10), ('mossy_cobblestone', 4), ('stone', 1), ('andesite', 1)], seed=11)
low = [c for c, s in b.blocks.items() if c[1] in (1, 2) and ('dark_oak_log' in s)]
b.scatter([c for c in low if (c[0] + c[2]) % 3 == 0], [('mossy_cobblestone', 1), ('cobblestone', 1)], seed=12)
sh = [c for c, s in b.blocks.items() if s == 'minecraft:' + SH]
b.scatter([c for c in sh if (c[0] * 5 + c[1] * 3 + c[2]) % 13 == 0], [('cracked_deepslate_tiles', 2), ('mossy_cobblestone', 1)], seed=13)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    fmts = ('nbt', 'png') if '--quick' in sys.argv else ('nbt', 'datapack', 'materials', 'png')
    print(b.save_all(os.path.join(out, 'stave_church'), formats=fmts))
    print(b.size(), len(b.blocks))
