# Двор конунга: замок короля северян для столиц cld_kingdoms.
# Образцы: королевские усадьбы и кольцевые крепости Скандинавии IX-XI веков (Лейре, Треллеборг, Фюркат, Борг на Лофотенах):
# вал с каменной подошвой и частоколом, надвратная башня из брёвен, сторожевые вышки, а внутри отдельные срубы
# вокруг большого медового зала. В зале длинный очаг, столы с лавками, высокое место конунга, в торцах кухня и покои.
# Помещения: медовый зал с троном, кухня и кладовая, покои конунга, светлица королевы, людская на полатях,
# казна в подклете, круг тинга (совет), хоф с алтарём и хранилищем рун (капелла и архив), дружинная изба с оружейной,
# кузница, конюшня, пивоварня со складом, поруб (темница), колодец.
# Вход с севера постройки (малые z), мод ставит воротами к площади.
import os, sys, math
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', '..', 'skills', 'minecraft-master-builder', 'scripts'))
from mcb import Build
import furniture as F
import monument as M

# вариант для разных столиц: v1 скруглённый вал и четыре вышки, v2 почти круглая крепость и шесть вышек,
# v3 угловатый вал, пять вышек и дерновая крыша зала
VAR = next((int(a[1]) for a in sys.argv[1:] if a in ('v1', 'v2', 'v3')), 1)
NAME = 'royal_castle_north' + ('' if VAR == 1 else '_%d' % VAR)
b = Build(NAME, mode='vanilla')

STONE = 'cobbled_deepslate'
STONE2 = 'deepslate_bricks'
LOG = 'spruce_log'
DARK = 'dark_oak_log'
PL = 'spruce_planks'
ROOF = {1: 'dark_oak_stairs', 2: 'spruce_stairs', 3: 'dark_oak_stairs'}[VAR]
EMPTY = (None, 'minecraft:air')
OUT = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}

# ---------- участок ----------
MX1, MZ1, MX2, MZ2 = -8, -11, 53, 57
b.fill(MX1, -3, MZ1, MX2, -1, MZ2, 'dirt')
b.fill(MX1, 0, MZ1, MX2, 0, MZ2, 'grass_block')
b.scatter(b.cells(MX1, 0, MZ1, MX2, 0, MZ2), [('grass_block', 9), ('coarse_dirt', 1), ('podzol', 2)], seed=3)

# ---------- вал с частоколом ----------
AX1, AZ1, AX2, AZ2 = -3, -3, 48, 52
RAD = {1: 11, 2: 15, 3: 5}[VAR]

# расстояние до края скруглённого прямоугольника: внутри отрицательное
def sd(x, z):
    cx, cz = (AX1 + AX2) / 2.0, (AZ1 + AZ2) / 2.0
    hx, hz = (AX2 - AX1) / 2.0 - RAD, (AZ2 - AZ1) / 2.0 - RAD
    qx, qz = abs(x - cx) - hx, abs(z - cz) - hz
    return math.hypot(max(qx, 0), max(qz, 0)) + min(max(qx, qz), 0) - RAD

def out_dir(x, z):
    cx, cz = (AX1 + AX2) / 2.0, (AZ1 + AZ2) / 2.0
    dx, dz = x - cx, z - cz
    # у длинных сторон нормаль по оси, на скруглении по большей составляющей
    hx, hz = (AX2 - AX1) / 2.0 - RAD, (AZ2 - AZ1) / 2.0 - RAD
    qx, qz = abs(dx) - hx, abs(dz) - hz
    if qx > qz:
        return 'east' if dx > 0 else 'west'
    return 'south' if dz > 0 else 'north'

WALK = 5
def gate_gap(x, z):
    return 21 <= x <= 24 and z < 6

for x in range(AX1 - 2, AX2 + 3):
    for z in range(AZ1 - 2, AZ2 + 3):
        d = sd(x, z)
        if gate_gap(x, z):
            continue
        if 0 < d <= 1.0:
            # подошва вала откосом наружу
            b.pillar(x, z, -2, 0, STONE)
            b.stairs(x, 1, z, 'cobbled_deepslate_stairs', INV[out_dir(x, z)])
        elif -1.0 < d <= 0:
            # частокол: брёвна разной высоты, заострены стенкой
            h = WALK + 2 + ((x * 7 + z * 13) % 3 == 0)
            b.pillar(x, z, -2, 2, STONE)
            b.pillar(x, z, 3, h, DARK if (x * 3 + z * 5) % 4 == 0 else LOG)
            if (x + z) % 2 == 0:
                b.set(x, h + 1, z, 'spruce_fence')
        elif -3.2 < d <= -1.0:
            b.pillar(x, z, -2, WALK - 2, STONE)
            b.set(x, WALK - 1, z, 'mossy_cobblestone' if (x * 5 + z * 3) % 7 == 0 else STONE)
            b.set(x, WALK, z, PL)
        elif -4.2 < d <= -3.2:
            # внутренняя кромка хода: опорные столбы и перила
            if (x + z) % 3 == 0:
                b.pillar(x, z, 1, WALK - 1, LOG)
                b.set(x, WALK, z, PL)
                b.set(x, WALK + 1, z, 'spruce_fence')
            else:
                b.set(x, WALK, z, 'spruce_slab', type='top')
                b.set(x, WALK + 1, z, 'spruce_fence')

STONES = [('cobbled_deepslate', 6), ('deepslate_bricks', 2), ('mossy_cobblestone', 1), ('cracked_deepslate_bricks', 1), ('cobblestone', 1)]
b.scatter([c for c in b.cells(AX1 - 2, -2, AZ1 - 2, AX2 + 2, WALK - 1, AZ2 + 2) if b.name_at(*c) == 'minecraft:' + STONE], STONES, seed=5)

# ---------- надвратная башня ----------
GX1, GX2, GZ1, GZ2 = 18, 27, -5, 3
GT = 12
b.fill(GX1, -2, GZ1, GX2, 0, GZ2, STONE)
for x in (GX1, GX2):
    for z in (GZ1, GZ2):
        b.pillar(x, z, 1, GT, DARK)
for x in range(GX1, GX2 + 1):
    for z in range(GZ1, GZ2 + 1):
        edge = x in (GX1, GX2) or z in (GZ1, GZ2)
        side = x <= 20 or x >= 25
        if side:
            # боковые устои: камень понизу, сруб выше
            for y in range(1, GT):
                if edge and b.name_at(x, y, z) in EMPTY:
                    b.set(x, y, z, STONE2 if y <= 3 else LOG, **({} if y <= 3 else {'axis': 'x' if z in (GZ1, GZ2) else 'z'}))
                elif not edge and y <= 4:
                    b.set(x, y, z, STONE)
        b.set(x, WALK, z, PL) if b.name_at(x, WALK, z) in EMPTY else None
        b.set(x, GT - 3, z, PL) if not edge else None
# проезд 4 на 4, над ним настил и стены караульни
for x in range(21, 25):
    for z in range(GZ1, GZ2 + 1):
        for y in range(1, 5):
            b.set(x, y, z, 'air')
        b.set(x, 0, z, 'gravel' if (x + z) % 3 else 'cobblestone')
        b.set(x, 5, z, 'spruce_log', axis='x')
    for y in range(6, GT):
        for z in (GZ1, GZ2):
            b.set(x, y, z, LOG, axis='x')
# решётка поднята: зубья под потолком проезда
for x in range(21, 25):
    b.set(x, 4, GZ1 + 1, 'iron_bars')
# караульня над проездом: бойницы, стойки, жаровня
for y in range(6, GT - 3):
    for x in range(GX1 + 1, GX2):
        for z in range(GZ1 + 1, GZ2):
            b.set(x, y, z, 'air')
for x in (20, 25):
    for z in (GZ1, GZ2):
        b.set(x, 7, z, 'spruce_trapdoor', facing='north' if z == GZ1 else 'south', half='bottom', open='true')
for x in (22, 23):
    b.set(x, 7, GZ1, 'spruce_fence'); b.set(x, 7, GZ2, 'spruce_fence')
F.place(b, 'weapon_rack', 19, 6, GZ1 + 1, front='south', wood='spruce')
b.set(26, 6, GZ1 + 1, 'barrel', facing='up'); b.set(26, 6, GZ1 + 2, 'fletching_table')
b.set(19, 6, GZ2 - 1, 'lantern'); b.set(26, 6, GZ2 - 1, 'lantern')
b.set(22, 8, GZ1 + 3, 'lantern', hanging='true') if False else None
# верхняя площадка под крышей
for x in range(GX1 + 1, GX2):
    for z in range(GZ1 + 1, GZ2):
        for y in range(GT - 2, GT):
            b.set(x, y, z, 'air')
for x in range(GX1, GX2 + 1):
    for z in range(GZ1, GZ2 + 1):
        if (x in (GX1, GX2) or z in (GZ1, GZ2)) and not (x in (GX1, GX2) and z in (GZ1, GZ2)):
            b.set(x, GT - 2, z, 'spruce_fence')
            b.set(x, GT - 1, z, 'air')
b.set(22, GT - 2, 0, 'campfire'); b.set(22, GT - 3, 0, STONE)
b.hip_roof(GX1 - 1, GT, GZ1 - 1, GX2 + 1, GZ2 + 1, ROOF)
for x, z in ((GX1, GZ1), (GX2, GZ1), (GX1, GZ2), (GX2, GZ2)):
    b.set(x, GT, z, DARK)
# ходы внутри устоев: дверь со двора, коридор и лестница у наружной стены до верхней площадки
for lx in (19, 26):
    for z in range(GZ1 + 1, GZ2):
        b.set(lx, 1, z, 'air'); b.set(lx, 2, z, 'air')
    for y in range(1, GT - 2):
        b.set(lx, y, GZ1 + 1, 'ladder', facing='south')
    b.set(lx, 1, GZ2, 'air'); b.set(lx, 2, GZ2, 'air')
    b.door(lx, 1, GZ2, 'spruce_door', 'south')
    b.set(lx, 2, 0, 'lantern', hanging='true') if False else None
    b.set(lx, 3, 0, 'air'); b.set(lx, 3, 0, 'lantern', hanging='true')
# бочки и ящики стражи в проезде
b.set(21, 1, GZ2 - 1, 'barrel', facing='up'); b.set(24, 1, GZ1 + 2, 'barrel', facing='up')
b.set(24, 4, 0, 'lantern', hanging='true'); b.set(21, 4, -2, 'lantern', hanging='true')
# знамёна и черепа у ворот
for x in (20, 25):
    b.set(x, 5, GZ1 - 1, 'red_wall_banner', facing='north')
    b.set(x, 1, GZ1 - 1, 'cobbled_deepslate_wall'); b.set(x, 2, GZ1 - 1, 'lantern')

# ---------- сторожевые вышки ----------
def watchtower(cx, cz):
    top = 13
    for dx in (-2, 2):
        for dz in (-2, 2):
            b.pillar(cx + dx, cz + dz, -2, 0, STONE)
            b.pillar(cx + dx, cz + dz, 1, top, DARK)
    for y in (WALK, 9):
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if b.name_at(cx + dx, y, cz + dz) in EMPTY:
                    b.set(cx + dx, y, cz + dz, PL)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) == 2 or abs(dz) == 2:
                if abs(dx) != 2 or abs(dz) != 2:
                    for y in (6, 7, 8):
                        if b.name_at(cx + dx, y, cz + dz) in EMPTY and y != 7:
                            b.set(cx + dx, y, cz + dz, LOG, axis='x' if abs(dz) == 2 else 'z')
                    b.set(cx + dx, 10, cz + dz, 'spruce_fence')
    # лаз наверх
    b.set(cx, 9, cz + 1, 'air')
    for y in range(6, 10):
        b.set(cx, y, cz + 1, 'ladder', facing='north')
        b.set(cx, y, cz + 2, LOG, axis='x')
    b.set(cx - 1, 6, cz - 1, 'lantern'); b.set(cx + 1, 10, cz - 1, 'lantern')
    b.set(cx + 1, 6, cz - 1, 'barrel', facing='up'); b.set(cx - 1, 10, cz + 1, 'target')
    b.hip_roof(cx - 3, top, cz - 3, cx + 3, cz + 3, ROOF)

cx0, cz0 = (AX1 + AX2) / 2.0, (AZ1 + AZ2) / 2.0
def on_wall(ang):
    # точка на ходу вала под углом от центра
    dx, dz = math.cos(ang), math.sin(ang)
    t = 1.0
    while sd(cx0 + dx * t, cz0 + dz * t) < -2.2:
        t += 0.25
    return int(round(cx0 + dx * t)), int(round(cz0 + dz * t))

ANG = {1: (45, 135, 225, 315), 2: (30, 90, 150, 210, 330, 270.001), 3: (40, 90, 140, 220, 320)}[VAR]
TOWERS = []
for a in ANG:
    tx, tz = on_wall(math.radians(a))
    if abs(tx - 22.5) < 9 and tz < 8:
        continue
    TOWERS.append((tx, tz))
    watchtower(tx, tz)

# лестницы с двора на ход: приставные у четырёх сторон
def wall_ladder(x, z, f):
    # f: куда смотрит лестница (во двор)
    ox, oz = OUT[f]
    for y in range(1, WALK + 1):
        b.set(x, y, z, 'ladder', facing=f)
    b.set(x, WALK + 1, z, 'air')
    b.set(x - ox, WALK + 1, z - oz, 'air') if b.name_at(x - ox, WALK + 1, z - oz) == 'minecraft:spruce_fence' else None

def find_inner(x, z, dx, dz):
    # идём от точки наружу до первой клетки хода с камнем на всю высоту
    for i in range(40):
        if b.name_at(x, WALK - 1, z) in ('minecraft:' + STONE, 'minecraft:mossy_cobblestone'):
            return x - dx, z - dz
        x += dx; z += dz
    return None

for (sx, sz, dx, dz, f) in ((12, 25, -1, 0, 'east'), (33, 25, 1, 0, 'west'), (12, 40, 0, 1, 'north')):
    p = find_inner(sx, sz, dx, dz)
    if p:
        px, pz = p
        for y in range(1, WALK + 2):
            if b.name_at(px, y, pz) not in EMPTY:
                b.set(px, y, pz, 'air')
        wall_ladder(px, pz, f)

# ---------- срубы двора ----------
def cabin(x1, z1, x2, z2, h, door, axis, base=STONE2, wall=PL, win=True, floor=PL):
    # сруб: каменный венец, угловые брёвна, стены из досок с бревенчатыми поясами, двускатная крыша
    b.fill(x1, 0, z1, x2, 0, z2, floor)
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            edge = x in (x1, x2) or z in (z1, z2)
            corner = x in (x1, x2) and z in (z1, z2)
            if not edge:
                continue
            for y in range(1, h + 1):
                if corner:
                    b.set(x, y, z, DARK)
                elif y == 1:
                    b.set(x, y, z, base)
                elif y == h:
                    b.set(x, y, z, LOG, axis='x' if z in (z1, z2) else 'z')
                else:
                    b.set(x, y, z, wall)
    if win:
        for x in range(x1 + 2, x2 - 1, 3):
            for z in (z1, z2):
                b.set(x, 2, z, 'glass_pane')
        for z in range(z1 + 2, z2 - 1, 3):
            for x in (x1, x2):
                b.set(x, 2, z, 'glass_pane')
    dx, dz, f = door
    b.set(dx, 1, dz, 'air'); b.set(dx, 2, dz, 'air')
    b.door(dx, 1, dz, 'spruce_door', f)
    if axis == 'x':
        b.gable_roof(x1 - 1, h + 1, z1 - 1, x2 + 1, z2 + 1, ROOF, axis='x', fill=PL)
    else:
        b.gable_roof(x1 - 1, h + 1, z1 - 1, x2 + 1, z2 + 1, ROOF, axis='z', fill=PL)

# кузница: навес с горном, открыт во двор
SX1, SZ1, SX2, SZ2 = 4, 8, 11, 14
b.fill(SX1, 0, SZ1, SX2, 0, SZ2, 'cobblestone')
for x, z in ((SX1, SZ1), (SX2, SZ1), (SX1, SZ2), (SX2, SZ2)):
    b.pillar(x, z, 1, 4, DARK)
for z in range(SZ1, SZ2 + 1):
    for y in range(1, 5):
        b.set(SX1, y, z, STONE2 if y < 3 else PL) if b.name_at(SX1, y, z) in EMPTY else None
for x in range(SX1, SX2 + 1):
    for y in range(1, 5):
        b.set(x, y, SZ1, STONE2 if y < 3 else PL) if b.name_at(x, y, SZ1) in EMPTY else None
b.gable_roof(SX1 - 1, 5, SZ1 - 1, SX2 + 1, SZ2 + 1, ROOF, axis='x', fill=PL)
F.place(b, 'forge', 7, 1, SZ1 + 1, front='south')
b.set(9, 1, SZ1 + 1, 'water_cauldron', level=3); b.set(5, 1, SZ2 - 1, 'smithing_table')
b.set(5, 1, SZ1 + 1, 'barrel', facing='up'); b.set(10, 1, SZ2 - 1, 'chest', facing='west')
b.set(8, 4, 11, 'lantern', hanging='true'); b.set(8, 5, 11, 'spruce_fence')

# конюшня: стойла с сеном
TX1, TZ1, TX2, TZ2 = 4, 17, 11, 26
cabin(TX1, TZ1, TX2, TZ2, 4, (TX2, 21, 'east'), 'z', win=False, floor='coarse_dirt')
b.set(TX2, 1, 22, 'air'); b.set(TX2, 2, 22, 'air'); b.door(TX2, 1, 22, 'spruce_door', 'east', hinge='right')
for z in (19, 22, 25):
    for x in range(TX1 + 1, TX1 + 4):
        b.set(x, 1, z if z != 22 else 23, 'spruce_fence')
for z in (18, 21, 24):
    b.set(TX1 + 1, 1, z, 'hay_block'); b.set(TX1 + 3, 1, z if z != 24 else 24, 'spruce_fence_gate', facing='east') if False else None
b.set(TX2 - 1, 1, 18, 'water_cauldron', level=3); b.set(TX2 - 1, 1, 25, 'hay_block'); b.set(TX2 - 1, 2, 25, 'hay_block')
b.set(TX2 - 2, 1, 25, 'barrel', facing='up')
for z in (19, 24):
    b.set(8, 4, z, 'lantern', hanging='true')
    for x in range(TX1, TX2 + 1):
        b.set(x, 5, z, DARK, axis='x')

# дружинная изба с оружейной
BX1, BZ1, BX2, BZ2 = 34, 8, 41, 16
cabin(BX1, BZ1, BX2, BZ2, 4, (BX1, 12, 'west'), 'z')
for z in (9, 11, 13, 15):
    b.bed(BX2 - 1, 1, z, 'red_bed', 'east') if z != 12 else None
F.place(b, 'weapon_rack', BX1 + 1, 1, BZ1 + 1, front='south', wood='spruce')
b.set(BX1 + 1, 1, BZ2 - 1, 'chest', facing='north'); b.set(BX1 + 2, 1, BZ2 - 1, 'barrel', facing='up')
b.set(BX1 + 3, 1, BZ1 + 1, 'grindstone', face='floor', facing='north'); b.set(BX1 + 4, 1, BZ1 + 1, 'target')
for z in (10, 14):
    b.set(37, 4, z, 'lantern', hanging='true')
    for x in range(BX1, BX2 + 1):
        b.set(x, 5, z, DARK, axis='x')

# пивоварня и склад
PX1, PZ1, PX2, PZ2 = 34, 19, 41, 26
cabin(PX1, PZ1, PX2, PZ2, 4, (PX1, 22, 'west'), 'z', win=False)
F.place(b, 'keg_wall', PX2 - 1, 1, 22, front='west', wood='spruce')
F.place(b, 'pantry', PX1 + 2, 1, PZ2 - 1, front='north')
b.set(PX1 + 1, 1, PZ1 + 1, 'brewing_stand'); b.set(PX1 + 2, 1, PZ1 + 1, 'water_cauldron', level=3)
b.set(PX1 + 4, 1, PZ1 + 1, 'composter'); b.set(PX1 + 5, 1, PZ1 + 1, 'barrel', facing='up')
for z in (21, 24):
    b.set(37, 4, z, 'lantern', hanging='true')
    for x in range(PX1, PX2 + 1):
        b.set(x, 5, z, DARK, axis='x')

# поруб: каменная темница у ворот
JX1, JZ1, JX2, JZ2 = 29, 6, 32, 10
b.fill(JX1, 0, JZ1, JX2, 4, JZ2, STONE2)
b.fill(JX1 + 1, 1, JZ1 + 1, JX2 - 1, 3, JZ2 - 1, 'air')
b.set(JX1, 1, 8, 'air'); b.set(JX1, 2, 8, 'air'); b.door(JX1, 1, 8, 'iron_door', 'west')
b.set(JX1 - 1, 2, 7, 'lever', face='wall', facing='west')
b.set(JX2, 2, 8, 'iron_bars'); b.set(JX1 + 1, 3, JZ2 - 1, 'lantern', hanging='true')
b.set(JX2 - 1, 1, JZ1 + 1, 'hay_block'); b.set(JX2 - 1, 1, JZ2 - 1, 'cauldron')
for x in range(JX1, JX2 + 1):
    for z in range(JZ1, JZ2 + 1):
        b.set(x, 5, z, 'cobbled_deepslate_slab', type='bottom')

# хоф: высокий сруб с ярусной крышей, алтарь и хранилище рун
HX1, HZ1, HX2, HZ2 = 27, 13, 32, 21
cabin(HX1, HZ1, HX2, HZ2, 6, (HX1, 17, 'west'), 'z', win=False, floor='polished_deepslate')
b.set(HX1 - 1, 0, 17, 'cobblestone')
M.spire(b, 29, 17, 11, 2, 6, 'dark_oak_planks', octagon=False) if False else None
for y in range(1, 4):
    b.set(HX2 - 1, y, HZ1 + 1, 'bookshelf'); b.set(HX2 - 1, y, HZ2 - 1, 'chiseled_bookshelf', facing='west')
b.set(HX2 - 1, 1, 17, 'chiseled_deepslate'); b.set(HX2 - 1, 2, 17, 'candle', candles=4, lit='true')
b.set(HX2 - 1, 1, 16, 'lectern', facing='west'); b.set(HX2 - 1, 1, 18, 'lectern', facing='west')
b.set(HX2 - 2, 1, 15, 'carved_pumpkin', facing='south') if False else None
for z in (HZ1 + 1, HZ2 - 1):
    b.set(HX1 + 1, 1, z, 'stripped_dark_oak_log'); b.set(HX1 + 1, 2, z, 'stripped_dark_oak_log'); b.set(HX1 + 1, 3, z, 'skeleton_skull', rotation=4)
b.set(29, 0, 17, 'red_carpet') if False else None
for x in (29, 30):
    b.set(x, 1, 17, 'red_carpet')
for z in (15, 19):
    b.set(29, 6, z, 'lantern', hanging='true')
    for x in range(HX1, HX2 + 1):
        b.set(x, 7, z, DARK, axis='x')
b.set(HX1, 3, 15, 'glass_pane'); b.set(HX1, 3, 19, 'glass_pane')

# круг тинга: совет конунга под открытым небом
CXT, CZT = 15, 20
if VAR == 2:
    CXT, CZT = 16, 21
for a in range(12):
    ang = a * math.pi / 6
    x, z = int(round(CXT + math.cos(ang) * 3.4)), int(round(CZT + math.sin(ang) * 3.4))
    if a == 0:
        continue
    f = 'west' if abs(math.cos(ang)) > abs(math.sin(ang)) and math.cos(ang) > 0 else 'east' if abs(math.cos(ang)) > abs(math.sin(ang)) else 'north' if math.sin(ang) > 0 else 'south'
    b.stairs(x, 1, z, 'cobbled_deepslate_stairs', INV[f])
for x in range(CXT - 2, CXT + 3):
    for z in range(CZT - 2, CZT + 3):
        if math.hypot(x - CXT, z - CZT) <= 2.6:
            b.set(x, 0, z, 'gravel' if (x + z) % 2 else 'coarse_dirt')
b.set(CXT, 0, CZT, 'netherrack') if False else None
b.set(CXT, 1, CZT, 'campfire')
# камень закона с рунами
b.set(CXT - 4, 1, CZT - 3, 'chiseled_deepslate'); b.set(CXT - 4, 2, CZT - 3, 'chiseled_deepslate'); b.set(CXT - 4, 3, CZT - 3, 'cobbled_deepslate_wall')

# колодец и двор
F.place(b, 'well', 22, 1, 13, front='north', wood='spruce')
F.place(b, 'hay_cart', 30, 1, 25, front='west')
F.place(b, 'training_dummy', 15, 1, 9, front='south')
b.scatter([c for c in b.cells(21, 0, 4, 24, 0, 28) if b.name_at(*c) in ('minecraft:grass_block', 'minecraft:coarse_dirt', 'minecraft:podzol')],
          [('dirt_path', 3), ('gravel', 2), ('cobblestone', 1)], seed=11)
b.scatter([c for c in b.cells(12, 0, 27, 33, 0, 28) if b.name_at(*c) in ('minecraft:grass_block', 'minecraft:coarse_dirt', 'minecraft:podzol')],
          [('dirt_path', 3), ('gravel', 1)], seed=12)

# ---------- медовый зал ----------
LX1, LZ1, LX2, LZ2 = 5, 30, 40, 44
LH = 6
b.fill(LX1, 0, LZ1, LX2, 0, LZ2, PL)
b.fill(LX1, -2, LZ1, LX2, -1, LZ2, STONE)
for x in range(LX1, LX2 + 1):
    for z in range(LZ1, LZ2 + 1):
        edge = x in (LX1, LX2) or z in (LZ1, LZ2)
        if not edge:
            continue
        post = (x - LX1) % 5 == 0 and z in (LZ1, LZ2) or (z - LZ1) % 7 == 0 and x in (LX1, LX2)
        for y in range(1, LH + 1):
            if post:
                b.set(x, y, z, DARK)
            elif y == 1:
                b.set(x, y, z, STONE2)
            elif y == LH:
                b.set(x, y, z, LOG, axis='x' if z in (LZ1, LZ2) else 'z')
            else:
                b.set(x, y, z, 'stripped_spruce_log' if y == 4 else PL, **({'axis': 'x' if z in (LZ1, LZ2) else 'z'} if y == 4 else {}))
# окна под кровлей, со ставнями
for x in range(LX1 + 2, LX2 - 1, 5):
    for dx in (0, 1):
        for z in (LZ1, LZ2):
            if not (z == LZ1 and 21 <= x + dx <= 24):
                b.set(x + dx, 3, z, 'glass_pane')
# главный вход с крыльцом
for x in (22, 23):
    for y in (1, 2, 3):
        b.set(x, y, LZ1, 'air')
b.door(22, 1, LZ1, 'dark_oak_door', 'north', hinge='left'); b.door(23, 1, LZ1, 'dark_oak_door', 'north', hinge='right')
b.set(22, 3, LZ1, 'dark_oak_trapdoor', facing='north', half='top', open='false') if False else None
for x in (22, 23):
    b.set(x, 3, LZ1, 'stripped_dark_oak_log', axis='x')
for x in (20, 25):
    b.pillar(x, LZ1 - 2, 1, 4, DARK)
    b.set(x, 0, LZ1 - 2, 'cobblestone'); b.set(x, 3, LZ1 - 1, LOG, axis='z') if False else None
for x in range(20, 26):
    for z in (LZ1 - 2, LZ1 - 1):
        b.set(x, 0, z, 'cobblestone')
        b.set(x, 5, z, 'dark_oak_slab', type='bottom')
b.set(20, 4, LZ1 - 1, 'lantern', hanging='true'); b.set(25, 4, LZ1 - 1, 'lantern', hanging='true')
# крутая кровля, дерновая в третьем варианте
b.gable_roof(LX1 - 1, LH + 1, LZ1 - 1, LX2 + 1, LZ2 + 1, ROOF, axis='x', fill=PL)
RIDGE = LH + 1 + (LZ2 - LZ1 + 3) // 2
if VAR == 3:
    for x in range(LX1 - 1, LX2 + 2):
        for i in range(0, 5):
            for z in (LZ1 - 1 + i, LZ2 + 1 - i):
                if b.name_at(x, LH + 1 + i, z) == 'minecraft:' + ROOF and (x * 3 + i) % 4:
                    b.set(x, LH + 1 + i, z, 'moss_block')
# скрещённые драконьи головы на коньках
for x in (LX1 - 1, LX2 + 1):
    b.set(x, RIDGE + 1, (LZ1 + LZ2) // 2, 'dark_oak_fence'); b.set(x, RIDGE + 2, (LZ1 + LZ2) // 2, 'dark_oak_fence')
    b.set(x, RIDGE + 3, (LZ1 + LZ2) // 2, 'dragon_head', rotation=12 if x < 20 else 4)
# дымовое окно над очагом
MZ = (LZ1 + LZ2) // 2
for x in (17, 18, 27, 28):
    b.set(x, RIDGE, MZ, 'air')
    b.set(x, RIDGE + 1, MZ, 'dark_oak_trapdoor', facing='north', half='bottom', open='false') if False else None
# затяжки и стропила: балки поперёк зала
for x in range(LX1 + 5, LX2, 5):
    for z in range(LZ1 + 1, LZ2):
        if b.name_at(x, LH + 1, z) in EMPTY:
            b.set(x, LH + 1, z, DARK, axis='z')
    b.pillar(x, MZ, LH + 2, RIDGE - 2, 'dark_oak_fence')

# перегородки: кухня на западе, покои на востоке
KX, QX = 12, 33
for z in range(LZ1 + 1, LZ2):
    for y in range(1, LH + 1):
        b.set(KX, y, z, PL if y != 4 else 'stripped_spruce_log', **({'axis': 'z'} if y == 4 else {}))
        b.set(QX, y, z, PL if y != 4 else 'stripped_spruce_log', **({'axis': 'z'} if y == 4 else {}))
for x0 in (KX, QX):
    b.set(x0, 1, MZ, 'air'); b.set(x0, 2, MZ, 'air')
    b.door(x0, 1, MZ, 'spruce_door', 'east' if x0 == KX else 'west')
# полати над кухней и светлица над покоями: настил на высоте 4
for x in range(LX1 + 1, KX):
    for z in range(LZ1 + 1, LZ2):
        b.set(x, 4, z, PL)
for x in range(QX + 1, LX2):
    for z in range(LZ1 + 1, LZ2):
        b.set(x, 4, z, PL)
# фронтоны перегородок до кровли
for x0 in (KX, QX):
    for y in range(LH + 1, RIDGE):
        for z in range(LZ1 + 1, LZ2):
            if b.name_at(x0, y, z) in EMPTY:
                inside = (z - LZ1 + 1) > (y - LH) and (LZ2 + 1 - z) > (y - LH)
                if inside:
                    b.set(x0, y, z, PL)

# зал: длинный очаг, столы, лавки, высокое место
for x in range(16, 30):
    b.set(x, 0, MZ, 'cobblestone')
    b.set(x, 0, MZ - 1, 'cobblestone'); b.set(x, 0, MZ + 1, 'cobblestone')
for x in (17, 18, 22, 23, 27, 28):
    b.set(x, 1, MZ, 'campfire')
for x in (16, 20, 25, 29):
    b.set(x, 1, MZ, 'cobbled_deepslate_wall')
for x in range(15, 30, 3):
    for z in (LZ1 + 3, LZ2 - 3):
        b.set(x, 1, z, 'spruce_fence'); b.set(x, 2, z, 'spruce_pressure_plate')
        b.set(x + 1, 1, z, 'spruce_fence'); b.set(x + 1, 2, z, 'spruce_pressure_plate')
        side = -1 if z < MZ else 1
        b.stairs(x, 1, z + side, 'spruce_stairs', 'south' if side == -1 else 'north')
        b.stairs(x + 1, 1, z + side, 'spruce_stairs', 'south' if side == -1 else 'north')
        b.stairs(x, 1, z - side, 'spruce_stairs', 'north' if side == -1 else 'south')
# помост и высокое место конунга у восточной перегородки
for z in range(MZ - 3, MZ + 4):
    for x in (QX - 2, QX - 1):
        if z != MZ or x != QX - 1:
            b.set(x, 1, z, 'dark_oak_slab', type='bottom') if z not in (MZ,) else b.set(x, 1, z, 'dark_oak_slab', type='bottom')
b.set(QX - 1, 1, MZ, 'air')
for z in (MZ - 2, MZ + 2):
    b.set(QX - 1, 1, z, 'dark_oak_planks')
    b.stairs(QX - 1, 2, z, 'dark_oak_stairs', 'west')
    b.set(QX - 1, 3, z - (1 if z < MZ else -1), 'air')
b.set(QX - 1, 1, MZ - 3, 'dark_oak_planks'); b.set(QX - 1, 2, MZ - 3, 'gold_block'); b.set(QX - 1, 3, MZ - 3, 'lantern')
b.set(QX - 1, 1, MZ + 3, 'dark_oak_planks'); b.set(QX - 1, 2, MZ + 3, 'gold_block'); b.set(QX - 1, 3, MZ + 3, 'lantern')
for z in (MZ - 4, MZ + 4):
    b.set(QX - 1, 3, z, 'red_wall_banner', facing='west')
# щиты и шкуры на стенах: знамёна и ковры
for x in range(16, 30, 4):
    b.set(x, 3, LZ1 + 1, 'red_wall_banner', facing='south'); b.set(x, 3, LZ2 - 1, 'white_wall_banner', facing='north')
for x in range(14, 32, 5):
    b.set(x, LH, MZ - 3, 'chain', axis='y') if False else None
    b.set(x, LH, MZ - 3, 'lantern', hanging='true'); b.set(x, LH, MZ + 3, 'lantern', hanging='true')
    b.set(x, LH + 1, MZ - 3, DARK, axis='z') if b.name_at(x, LH + 1, MZ - 3) in EMPTY else None
    b.set(x, LH + 1, MZ + 3, DARK, axis='z') if b.name_at(x, LH + 1, MZ + 3) in EMPTY else None
b.set(13, 1, LZ1 + 1, 'barrel', facing='up'); b.set(13, 1, LZ2 - 1, 'barrel', facing='up')
b.set(14, 1, LZ2 - 1, 'note_block'); b.set(32, 1, LZ1 + 1, 'jukebox') if False else None

# кухня и кладовая
F.place(b, 'stove', LX1 + 1, 1, MZ - 3, front='east')
b.set(LX1 + 1, 1, MZ - 1, 'smoker', facing='east', lit='false'); b.set(LX1 + 1, 1, MZ, 'crafting_table')
b.set(LX1 + 1, 1, MZ + 1, 'water_cauldron', level=3)
F.place(b, 'pantry', LX1 + 2, 1, LZ2 - 1, front='north')
F.place(b, 'crates', LX1 + 2, 1, LZ1 + 1, front='south', wood='spruce')
b.set(KX - 1, 1, LZ1 + 1, 'barrel', facing='up'); b.set(KX - 1, 2, LZ1 + 1, 'barrel', facing='up')
b.set(KX - 2, 1, LZ2 - 1, 'composter')
for z in (LZ1 + 3, LZ2 - 3):
    b.set(8, 3, z, 'lantern', hanging='true')
# лестница на полати
for y in range(1, 5):
    b.set(KX - 1, y, LZ2 - 1, 'ladder', facing='west') if False else None
for i in range(4):
    b.stairs(KX - 1, 1 + i, LZ2 - 2 - i, 'spruce_stairs', 'north')
    for y in range(2 + i, 5):
        b.set(KX - 1, y, LZ2 - 2 - i, 'air') if y > 1 + i else None
b.set(KX - 1, 4, LZ2 - 2, 'air'); b.set(KX - 1, 4, LZ2 - 3, 'air'); b.set(KX - 1, 4, LZ2 - 4, 'air'); b.set(KX - 1, 4, LZ2 - 5, 'air')
b.stairs(KX - 1, 4, LZ2 - 5, 'spruce_stairs', 'north')
# людская на полатях
for z in (LZ1 + 2, LZ1 + 5, LZ1 + 8):
    b.bed(LX1 + 2, 5, z, 'brown_bed', 'west')
b.set(LX1 + 1, 5, LZ2 - 1, 'chest', facing='north'); b.set(LX1 + 4, 5, LZ2 - 1, 'lantern')
b.set(LX1 + 4, 5, LZ1 + 1, 'lantern')
for z in range(LZ1 + 1, LZ2 - 5):
    b.set(KX - 1, 5, z, 'spruce_fence') if b.name_at(KX - 1, 4, z) == 'minecraft:' + PL else None

# покои конунга
F.place(b, 'bed_canopy', LX2 - 2, 1, LZ1 + 2, front='north', wood='dark_oak', color='red')
b.set(QX + 1, 1, LZ1 + 1, 'chest', facing='south'); b.set(QX + 2, 1, LZ1 + 1, 'chest', facing='south')
F.place(b, 'map_table', QX + 1, 1, LZ2 - 1, front='north')
b.set(LX2 - 1, 1, LZ2 - 1, 'bookshelf'); b.set(LX2 - 1, 2, LZ2 - 1, 'bookshelf')
b.set(LX2 - 1, 1, MZ, 'campfire') if False else None
for z in range(MZ - 1, MZ + 2):
    for x in range(QX + 2, LX2 - 1):
        b.set(x, 1, z, 'red_carpet')
for z in (LZ1 + 3, LZ2 - 3):
    b.set(36, 3, z, 'lantern', hanging='true')
# лестница в светлицу
for i in range(4):
    b.stairs(QX + 1, 1 + i, LZ2 - 2 - i, 'spruce_stairs', 'north')
for z in range(LZ2 - 5, LZ2 - 1):
    b.set(QX + 1, 4, z, 'air')
b.stairs(QX + 1, 4, LZ2 - 5, 'spruce_stairs', 'north')
# светлица королевы
F.place(b, 'bed_canopy', LX2 - 2, 5, LZ1 + 2, front='north', wood='spruce', color='white') if False else None
b.bed(LX2 - 2, 5, LZ1 + 2, 'white_bed', 'south')
F.place(b, 'loom_corner', QX + 3, 5, LZ1 + 1, front='south', color='red')
b.set(LX2 - 1, 5, LZ2 - 1, 'chest', facing='west'); b.set(LX2 - 1, 5, MZ, 'flower_pot') if False else None
b.set(LX2 - 2, 5, LZ2 - 1, 'lantern'); b.set(QX + 3, 5, LZ2 - 1, 'lantern') if False else None
b.set(LX2 - 1, 5, LZ1 + 1, 'lantern')
for z in range(LZ1 + 1, LZ2 - 5):
    b.set(QX + 1, 5, z, 'spruce_fence') if b.name_at(QX + 1, 4, z) == 'minecraft:' + PL else None
for x in range(QX + 3, LX2 - 1):
    b.set(x, 5, MZ, 'white_carpet')

# казна в подклете под покоями: люк в полу, железная дверь
VX1, VZ1, VX2, VZ2 = QX + 2, LZ1 + 5, LX2 - 2, LZ2 - 2
b.fill(VX1 - 1, -3, VZ1 - 1, VX2 + 1, -1, VZ2 + 1, STONE2)
b.fill(VX1, -2, VZ1, VX2, -1, VZ2, 'air')
b.set(VX1, 0, VZ1, 'spruce_trapdoor', facing='south', half='top', open='false')
b.set(VX1, -1, VZ1, 'ladder', facing='south'); b.set(VX1, -2, VZ1, 'ladder', facing='south')
b.set(VX1, -1, VZ1 - 1, STONE2); b.set(VX1, -2, VZ1 - 1, STONE2)
for x in range(VX1 + 1, VX2 + 1):
    b.set(x, -2, VZ2, 'chest' if x % 2 else 'barrel', facing='north')
b.set(VX2, -2, VZ1, 'gold_block'); b.set(VX2, -1, VZ1, 'lantern')
b.set(VX2, -2, VZ1 + 1, 'emerald_block'); b.set(VX1 + 1, -1, VZ2 - 2, 'lantern', hanging='true') if False else None
b.set(VX1 + 2, -2, VZ1, 'lantern')

# ---------- свет во дворе ----------
for x, z in ((14, 5), (33, 4), (13, 28), (32, 28), (18, 14), (26, 10), (13, 15), (25, 22), (20, 25), (2, 30), (2, 40), (43, 30), (43, 40), (10, 47), (22, 47), (35, 47), (2, 20), (43, 20), (2, 10), (43, 12), (42, 46), (3, 46)):
    if b.name_at(x, 1, z) in EMPTY and b.name_at(x, 0, z) not in EMPTY:
        b.set(x, 1, z, 'spruce_fence'); b.set(x, 2, z, 'spruce_fence'); b.set(x, 3, z, 'lantern')
# свет на ходу вала
n = 0
for x in range(AX1, AX2 + 1):
    for z in range(AZ1, AZ2 + 1):
        if -3.0 < sd(x, z) <= -2.0 and b.name_at(x, WALK, z) == 'minecraft:' + PL and b.name_at(x, WALK + 1, z) in EMPTY and (x * 31 + z * 17) % 23 == 0:
            b.set(x, WALK + 1, z, 'lantern')

# ---------- подход к воротам ----------
for x in range(20, 26):
    for z in range(MZ1, GZ1):
        b.set(x, 0, z, 'gravel' if (x * 3 + z) % 4 else 'cobblestone')

# Шаблон для мода: открытая земля вокруг вала и во дворе заменена пустотой, мод оставляет на её месте
# землю города со снегом. Дорожки, площадка тинга и всё под срубами остаются.
def export_mod(path):
    soft = {'minecraft:grass_block', 'minecraft:coarse_dirt', 'minecraft:podzol', 'minecraft:dirt'}
    keep = dict(b.blocks)
    for x in range(MX1, MX2 + 1):
        for z in range(MZ1, MZ2 + 1):
            if b.blocks.get((x, 0, z)) not in soft or b.blocks.get((x, 1, z), 'minecraft:air') != 'minecraft:air':
                continue
            for y in range(-3, 1):
                if b.blocks.get((x, y, z)) in soft:
                    b.blocks[(x, y, z)] = 'minecraft:structure_void'
    b.save_nbt(path)
    b.blocks.clear(); b.blocks.update(keep)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    print(b.save_all(os.path.join(out, NAME), formats=('nbt', 'png')))
    print(b.size(), len(b.blocks))
    if '--mod' in sys.argv:
        export_mod(os.path.join(here, '..', '..', 'src', 'main', 'resources', 'data', 'cld_kingdoms', 'structure', NAME + '.nbt'))
