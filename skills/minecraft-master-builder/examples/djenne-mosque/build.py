# Большая мечеть Дженне (Мали, глиняная архитектура Сахеля) в масштабе около 3:4
# Платформа над площадью, стены из сырцового кирпича с пилястрами и конусами наверху, торчащие пальмовые балки,
# три башни на восточном фасаде, молельный зал с лесом столбов, двор с галереями, рынок у подножия.
import os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('djenne_mosque', mode='vanilla')
MUD = 'packed_mud'
BR = 'mud_bricks'
ST = 'mud_brick_stairs'
SL = 'mud_brick_slab'
WL = 'mud_brick_wall'
STICK = 'spruce_fence'
X2, Z2 = 49, 49
PY = 3          # верх платформы (пол мечети)
WT = 15         # верх стен
INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}
OUT = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}

# ---------- площадь и платформа ----------
GX1, GZ1, GX2, GZ2 = -16, -16, 70, 65
b.fill(GX1, -1, GZ1, GX2, -1, GZ2, 'sandstone')
b.fill(GX1, 0, GZ1, GX2, 0, GZ2, 'sand')
b.scatter(b.cells(GX1, 0, GZ1, GX2, 0, GZ2), [('sand', 12), ('coarse_dirt', 1), ('sandstone', 1)], seed=1)
PX1, PZ1, PX2, PZ2 = -5, -5, 58, 54
b.fill(PX1, 1, PZ1, PX2, PY, PZ2, MUD)
b.fill(PX1, PY, PZ1, PX2, PY, PZ2, 'terracotta')
b.scatter(b.cells(PX1, PY, PZ1, PX2, PY, PZ2), [('terracotta', 8), ('packed_mud', 1)], seed=2)
# откос и пояс платформы, лестницы на платформу
for x in range(PX1 - 1, PX2 + 2):
    for z in range(PZ1 - 1, PZ2 + 2):
        if PX1 <= x <= PX2 and PZ1 <= z <= PZ2:
            continue
        f = 'south' if z < PZ1 else 'north' if z > PZ2 else 'east' if x < PX1 else 'west'
        if (x < PX1 or x > PX2) and (z < PZ1 or z > PZ2):
            b.set(x, 1, z, MUD)
        else:
            b.stairs(x, 1, z, ST, f)
def stair_up(x1, x2, z, dz, f):
    for i in range(3):
        for x in range(x1, x2 + 1):
            zz = z + dz * i
            b.fill(x, 1, zz, x, PY - i - 1, zz, MUD) if PY - i - 1 >= 1 else None
            b.stairs(x, PY - i, zz, ST, f)
    for x in (x1 - 1, x2 + 1):
        for i in range(3):
            b.fill(x, 1, z + dz * i, x, PY - i, z + dz * i, BR)
            b.set(x, PY - i + 1, z + dz * i, WL)
stair_up(11, 15, PZ1 - 1, -1, 'south')      # север
stair_up(11, 15, PZ2 + 1, 1, 'north')       # юг
for i in range(3):                           # запад
    for z in range(22, 27):
        b.fill(PX1 - 1 - i, 1, z, PX1 - 1 - i, PY - i - 1, z, MUD) if PY - i - 1 >= 1 else None
        b.stairs(PX1 - 1 - i, PY - i, z, ST, 'east')
    for z in (21, 27):
        b.fill(PX1 - 1 - i, 1, z, PX1 - 1 - i, PY - i, z, BR)
        b.set(PX1 - 1 - i, PY - i + 1, z, WL)
# кладбищенская ограда на платформе (низкий парапет по краю)
for x in range(PX1, PX2 + 1):
    for z in (PZ1, PZ2):
        if not (10 <= x <= 16):
            b.set(x, PY + 1, z, WL)
for z in range(PZ1, PZ2 + 1):
    for x in (PX1, PX2):
        if not (x == PX1 and 21 <= z <= 27):
            b.set(x, PY + 1, z, WL)

# ---------- стены ----------
def wall_box(x1, z1, x2, z2, y1, y2):
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            for z in (z1, z2):
                b.set(x, y, z, MUD)
        for z in range(z1, z2 + 1):
            for x in (x1, x2):
                b.set(x, y, z, MUD)
wall_box(0, 0, X2, Z2, PY + 1, WT)
b.fill(1, PY + 1, 1, X2 - 1, WT, Z2 - 1, 'air')

# пилястры с конусами по всему периметру, пальмовые балки рядами
def pilaster(x, z, f, top=WT + 3, cone=True):
    ox, oz = OUT[f]
    px, pz = x + ox, z + oz
    b.pillar(px, pz, PY + 1, top, BR)
    if cone:
        b.set(px, top + 1, pz, WL)
        b.set(px, top + 2, pz, 'end_rod', facing='up')
    b.stairs(px + ox, PY + 1, pz + oz, ST, INV[f])
def sticks(x, z, f, ys):
    ox, oz = OUT[f]
    for y in ys:
        if b.name_at(x + ox, y, z + oz) in (None, 'minecraft:air'):
            b.set(x + ox, y, z + oz, STICK)
EDGES = []
for x in range(0, X2 + 1):
    EDGES.append((x, 0, 'north')); EDGES.append((x, Z2, 'south'))
for z in range(1, Z2):
    EDGES.append((0, z, 'west')); EDGES.append((X2, z, 'east'))
TOWERS_E = (8, 24, 40)           # центры башен восточного фасада по z
def near_tower(x, z, f):
    if f == 'east':
        return any(abs(z - c) <= 3 for c in TOWERS_E)
    if f in ('north', 'south'):
        return 11 <= x <= 15
    return 22 <= z <= 26
for x, z, f in EDGES:
    along = x if f in ('north', 'south') else z
    if near_tower(x, z, f):
        continue
    if along % 3 == 0:
        pilaster(x, z, f)
    else:
        # парапет волной: зубцы через один
        b.set(x, WT + 1, z, MUD)
        if along % 3 == 1:
            b.set(x, WT + 2, z, SL)
        sticks(x, z, f, (PY + 4, PY + 8, PY + 12))

# ---------- башни восточного фасада и ворота ----------
def tower(cx, cz, f, half_w, top, protr):
    ox, oz = OUT[f]
    if f == 'east':
        x1, x2, z1, z2 = X2, X2 + protr, cz - half_w, cz + half_w
    elif f == 'north':
        x1, x2, z1, z2 = cx - half_w, cx + half_w, -protr, 0
    elif f == 'south':
        x1, x2, z1, z2 = cx - half_w, cx + half_w, Z2, Z2 + protr
    else:
        x1, x2, z1, z2 = -protr, 0, cz - half_w, cz + half_w
    b.fill(x1, PY + 1, z1, x2, top, z2, MUD)
    # пилястры по углам и середине, все с конусами выше башни
    pts = []
    if f in ('east', 'west'):
        xo = x2 if f == 'east' else x1
        for z in range(z1, z2 + 1, 2):
            pts.append((xo, z))
    else:
        zo = z1 if f == 'north' else z2
        for x in range(x1, x2 + 1, 2):
            pts.append((x, zo))
    for px, pz in pts:
        pilaster(px, pz, f, top=top + 2)
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if (x + z) % 2 == 0 and (x in (x1, x2) or z in (z1, z2)):
                b.set(x, top + 1, z, MUD)
                b.set(x, top + 2, z, WL)
                b.set(x, top + 3, z, 'end_rod', facing='up')
    # балки торчат рядами
    for px, pz in pts:
        for y in range(PY + 3, top, 3):
            xx, zz = px + ox, pz + oz
            for k in (-1, 1):
                sx, sz = (xx, zz + k) if f in ('east', 'west') else (xx + k, zz)
                if b.name_at(sx - ox, y, sz - oz) == 'minecraft:' + MUD and b.name_at(sx, y, sz) in (None, 'minecraft:air'):
                    b.set(sx, y, sz, STICK)
    return x1, z1, x2, z2
TW = []
TW.append(tower(0, 8, 'east', 3, 23, 4))
TW.append(tower(0, 24, 'east', 3, 26, 5))
TW.append(tower(0, 40, 'east', 3, 23, 4))
TW.append(tower(13, 0, 'north', 2, 20, 3))
TW.append(tower(13, 0, 'south', 2, 20, 3))
TW.append(tower(0, 24, 'west', 2, 20, 3))
# проходы ворот: север, юг, запад
for x1, z1, x2, z2, axis in ((12, -3, 14, 1, 'z'), (12, Z2 - 1, 14, Z2 + 3, 'z'), (-3, 23, 1, 25, 'x')):
    b.fill(x1, PY + 1, z1, x2, PY + 6, z2, 'air')
    if axis == 'z':
        for z in (z1, z2):
            b.stairs(x1, PY + 6, z, ST, 'west', half='top'); b.stairs(x2, PY + 6, z, ST, 'east', half='top')
            b.set(13, PY + 7, z, BR)
    else:
        for x in (x1, x2):
            b.stairs(x, PY + 6, z1, ST, 'north', half='top'); b.stairs(x, PY + 6, z2, ST, 'south', half='top')
            b.set(x, PY + 7, 24, BR)
# двери из дерева с металлическими кольцами
b.door(12, PY + 1, -3, 'spruce_door', 'north', hinge='left'); b.door(14, PY + 1, -3, 'spruce_door', 'north', hinge='right')
b.door(12, PY + 1, Z2 + 3, 'spruce_door', 'south', hinge='right'); b.door(14, PY + 1, Z2 + 3, 'spruce_door', 'south', hinge='left')
b.door(-3, PY + 1, 23, 'spruce_door', 'west', hinge='right'); b.door(-3, PY + 1, 25, 'spruce_door', 'west', hinge='left')
for x, z in ((13, -3), (13, Z2 + 3)):
    b.set(x, PY + 1, z, 'spruce_trapdoor', facing='north' if z < 0 else 'south', open='true')
    b.set(x, PY + 2, z, 'spruce_trapdoor', facing='north' if z < 0 else 'south', open='true')
b.set(-3, PY + 1, 24, 'spruce_trapdoor', facing='west', open='true'); b.set(-3, PY + 2, 24, 'spruce_trapdoor', facing='west', open='true')

# ---------- молельный зал (восток): лес столбов, арки, кровля на балках ----------
HX1 = 27
b.fill(26, PY + 1, 1, 26, WT, Z2 - 1, MUD)        # стена между залом и двором
RY = 11                                             # кровля зала
b.fill(HX1, RY, 1, X2 - 1, RY, Z2 - 1, MUD)
b.fill(HX1, RY - 1, 1, X2 - 1, RY - 1, Z2 - 1, 'stripped_spruce_log', axis='z')
for x in range(HX1, X2, 2):
    b.fill(x, RY - 1, 1, x, RY - 1, Z2 - 1, 'spruce_planks')
b.fill(HX1, RY + 1, 1, X2 - 1, RY + 1, Z2 - 1, 'terracotta')
b.scatter(b.cells(HX1, RY + 1, 1, X2 - 1, RY + 1, Z2 - 1), [('terracotta', 5), ('packed_mud', 2)], seed=3)
PIL_X = list(range(30, 48, 4))
PIL_Z = list(range(4, 47, 4))
for x in PIL_X:
    for z in PIL_Z:
        b.fill(x, PY + 1, z, x, RY - 2, z, MUD)
        b.set(x, PY + 1, z, BR)
        # арки вдоль оси z между столбами
        for dz in (1, 3):
            b.stairs(x, RY - 2, z + (dz if dz == 1 else -1), ST, 'north' if dz == 1 else 'south', half='top') if False else None
        b.stairs(x, RY - 2, z + 1, ST, 'north', half='top')
        b.stairs(x, RY - 2, z - 1, ST, 'south', half='top')
        b.set(x, RY - 2, z + 2, BR) if z + 2 < Z2 else None
# пол: песок под циновками рядами
b.fill(HX1, PY, 1, X2 - 1, PY, Z2 - 1, 'smooth_sandstone')
for x in range(HX1, X2):
    col = ['red_carpet', 'yellow_carpet', 'brown_carpet', 'orange_carpet'][((x - HX1) // 2) % 4]
    for z in range(1, Z2):
        if b.name_at(x, PY + 1, z) in (None, 'minecraft:air'):
            b.set(x, PY + 1, z, col)
# окна-отверстия в восточной и боковых стенах и световые колодцы с крышками-горшками
for z in range(3, Z2 - 2, 3):
    if not any(abs(z - c) <= 4 for c in TOWERS_E):
        for y in (PY + 3, PY + 4):
            b.set(X2, y, z, 'brown_stained_glass_pane')
for x in range(HX1 + 2, X2 - 1, 3):
    for z in (0, Z2):
        b.set(x, PY + 4, z, 'brown_stained_glass_pane')
for x in range(29, 48, 4):
    for z in range(6, 46, 8):
        b.set(x, RY, z, 'air'); b.set(x, RY - 1, z, 'air'); b.set(x, RY + 1, z, 'air')
        b.set(x, RY + 1, z, 'glass') if False else None
        b.set(x, RY, z, 'glass')
        b.set(x + 1, RY + 2, z, 'decorated_pot') if False else None
for x in range(28, 48, 4):
    for z in range(2, 48, 4):
        if b.name_at(x, RY + 2, z) is None:
            b.set(x, RY + 2, z, 'decorated_pot')
# михраб в центральной башне: ниша, рядом минбар
b.fill(X2, PY + 1, 23, X2 + 2, PY + 6, 25, 'air')
b.set(X2 + 2, PY + 1, 24, 'chiseled_sandstone')
b.stairs(X2, PY + 6, 23, ST, 'north', half='top'); b.stairs(X2, PY + 6, 25, ST, 'south', half='top')
b.set(X2 + 1, PY + 6, 24, 'air'); b.stairs(X2 + 1, PY + 6, 23, ST, 'north', half='top'); b.stairs(X2 + 1, PY + 6, 25, ST, 'south', half='top')
b.fill(X2, PY + 1, 23, X2 + 1, PY + 1, 25, 'green_carpet')
b.set(X2 + 2, PY + 2, 24, 'lantern')
for i, z in enumerate((20, 19, 18)):
    b.stairs(X2 - 1, PY + 1 + i, z, 'dark_oak_stairs', 'north')
    for k in range(i):
        b.set(X2 - 1, PY + 1 + k, z, 'dark_oak_planks')
b.set(X2 - 1, PY + 4, 17, 'dark_oak_planks'); b.set(X2 - 2, PY + 1, 18, 'dark_oak_fence'); b.set(X2 - 2, PY + 2, 18, 'dark_oak_fence')
b.set(X2 - 2, PY + 1, 20, 'lectern', facing='east')
# двери в боковых башнях (лестницы на крышу)
for (x1, z1, x2, z2) in TW[:3]:
    cz = (z1 + z2) // 2
    b.fill(x1 + 1, PY + 1, cz - 1, x2 - 1, WT + 3, cz + 1, 'air') if cz != 24 else None
    if cz != 24:
        b.fill(x1, PY + 1, cz, x1, PY + 2, cz, 'air')
        for y in range(PY + 1, WT + 4):
            b.set(x2 - 1, y, cz, 'ladder', facing='west')
        b.fill(x1 + 1, PY, cz - 1, x2 - 1, PY, cz + 1, 'smooth_sandstone')
        b.set(x1 + 1, PY + 1, cz - 1, 'barrel', facing='up'); b.set(x1 + 1, PY + 1, cz + 1, 'lantern')
        b.fill(x1 + 1, WT + 4, cz - 1, x2 - 1, WT + 4, cz + 1, MUD)
        b.set(x2 - 1, WT + 4, cz, 'spruce_trapdoor', half='top', facing='west')
# фонари под кровлей: цепи с балок
for x in range(32, 48, 4):
    for z in range(6, 46, 4):
        if b.name_at(x, RY - 1, z) not in (None, 'minecraft:air'):
            b.set(x, RY - 2, z, 'chain'); b.set(x, RY - 3, z, 'lantern', hanging='true')
for z in range(2, 48, 6):
    b.set(HX1, PY + 1, z, 'lantern') if b.name_at(HX1, PY + 1, z) != 'minecraft:air' else None
    b.set(HX1, PY + 1, z, 'lantern')
for z in range(4, 46, 8):
    b.set(X2 - 1, PY + 1, z, 'lantern')
# проходы из двора в зал: стрельчатые проёмы глиняной архитектуры
for z in range(4, 47, 4):
    b.fill(26, PY + 1, z - 1, 26, PY + 5, z + 1, 'air')
    b.stairs(26, PY + 5, z - 1, ST, 'north', half='top'); b.stairs(26, PY + 5, z + 1, ST, 'south', half='top')

# ---------- двор и галереи (запад) ----------
GW = 4
b.fill(1, PY, 1, 25, PY, Z2 - 1, 'sand')
b.scatter(b.cells(5, PY, 5, 25, PY, Z2 - 5), [('sand', 5), ('smooth_sandstone', 1)], seed=5)
# галереи по северу, югу и западу двора: кровля на 9, арки во двор
GY = 9
for x1, z1, x2, z2 in ((1, 1, 25, GW), (1, Z2 - GW, 25, Z2 - 1), (1, 1, GW, Z2 - 1)):
    b.fill(x1, GY, z1, x2, GY, z2, MUD)
    b.fill(x1, GY - 1, z1, x2, GY - 1, z2, 'stripped_spruce_log', axis='x' if x2 - x1 > z2 - z1 else 'z')
    b.fill(x1, GY + 1, z1, x2, GY + 1, z2, 'terracotta')
    b.fill(x1, PY, z1, x2, PY, z2, 'smooth_sandstone')
# стенка с арками на внутренней кромке галерей
for x in range(GW + 1, 26):
    for z in (GW + 1, Z2 - GW - 1):
        b.fill(x, PY + 1, z, x, GY + 1, z, MUD)
for z in range(GW + 1, Z2 - GW):
    b.fill(GW + 1, PY + 1, z, GW + 1, GY + 1, z, MUD)
for x in range(GW + 2, 25, 3):
    for z, f in ((GW + 1, 'south'), (Z2 - GW - 1, 'north')):
        b.fill(x, PY + 1, z, x + 1, PY + 4, z, 'air')
        b.stairs(x, PY + 4, z, ST, 'west', half='top'); b.stairs(x + 1, PY + 4, z, ST, 'east', half='top')
for z in range(GW + 2, Z2 - GW - 1, 3):
    b.fill(GW + 1, PY + 1, z, GW + 1, PY + 4, z + 1, 'air')
    b.stairs(GW + 1, PY + 4, z, ST, 'north', half='top'); b.stairs(GW + 1, PY + 4, z + 1, ST, 'south', half='top')
# пилястры и балки со стороны двора, парапет над галереями
for x in range(GW + 1, 26, 3):
    for z, f in ((GW + 1, 'south'), (Z2 - GW - 1, 'north')):
        ox, oz = OUT[f]
        b.pillar(x, z + oz, PY + 1, GY + 3, BR); b.set(x, GY + 4, z + oz, 'end_rod', facing='up')
        b.set(x, GY + 2, z, MUD)
for z in range(GW + 1, Z2 - GW, 3):
    b.pillar(GW + 2, z, PY + 1, GY + 3, BR); b.set(GW + 2, GY + 4, z, 'end_rod', facing='up')
for x in range(GW + 1, 26):
    for z in (GW + 1, Z2 - GW - 1):
        if (x + z) % 2 == 0:
            b.set(x, GY + 2, z, SL)
for z in range(GW + 1, Z2 - GW):
    if z % 2 == 0:
        b.set(GW + 1, GY + 2, z, SL)
# стена зала со стороны двора: пилястры и балки
for z in range(2, Z2 - 1, 3):
    if b.name_at(25, PY + 2, z) in (None, 'minecraft:air', 'minecraft:sand') and b.name_at(26, PY + 2, z) == 'minecraft:' + MUD:
        b.pillar(25, z, PY + 1, WT + 2, BR); b.set(25, WT + 3, z, WL); b.set(25, WT + 4, z, 'end_rod', facing='up')
    for y in (PY + 7, PY + 10):
        if b.name_at(25, y, z + 1) in (None, 'minecraft:air'):
            b.set(25, y, z + 1, STICK)
# двор: колодец для омовения, деревья в кадках, кувшины
F.place(b, 'well', 14, PY + 1, 24, front='north')
for x, z in ((10, 12), (20, 12), (10, 37), (20, 37)):
    b.set(x, PY, z, 'coarse_dirt'); b.set(x, PY + 1, z, 'acacia_log'); b.set(x, PY + 2, z, 'acacia_log')
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            b.set(x + dx, PY + 3, z + dz, 'acacia_leaves', persistent='true')
    b.set(x, PY + 4, z, 'acacia_leaves', persistent='true')
for x, z in ((8, 24), (20, 24), (14, 8), (14, 41)):
    b.set(x, PY + 1, z, 'decorated_pot')
for x, z in ((7, 7), (23, 7), (7, 42), (23, 42)):
    b.set(x, PY + 1, z, 'lantern')

# ---------- интерьеры галерей: медресе, библиотека, склад ----------
for x in range(3, 25, 4):
    b.set(x, PY + 1, 1, 'bookshelf'); b.set(x, PY + 2, 1, 'bookshelf'); b.set(x + 1, PY + 1, 1, 'chiseled_bookshelf', facing='south')
    b.set(x, PY + 1, 3, 'lectern', facing='north')
    b.set(x + 1, PY + 1, 3, 'brown_carpet'); b.set(x + 2, PY + 1, 3, 'brown_carpet')
for x in range(3, 25, 6):
    b.set(x, GY - 2, 2, 'chain') if False else None
    b.set(x, GY - 2, 2, 'lantern', hanging='true')
    b.set(x, GY - 2, Z2 - 3, 'lantern', hanging='true')
for z in range(6, Z2 - 5, 6):
    b.set(2, GY - 2, z, 'lantern', hanging='true')
for x in range(3, 25, 3):
    b.set(x, PY + 1, Z2 - 1, 'barrel', facing='up')
    b.set(x + 1, PY + 1, Z2 - 1, 'decorated_pot')
    b.set(x, PY + 1, Z2 - 3, 'red_carpet')
b.set(24, PY + 1, Z2 - 2, 'chest', facing='west'); b.set(24, PY + 1, Z2 - 4, 'loom', facing='west')
for z in range(6, Z2 - 5, 3):
    b.set(1, PY + 1, z, 'white_carpet') if False else None
    b.set(1, PY + 1, z, 'barrel', facing='east') if z % 2 == 0 else b.set(1, PY + 1, z, 'decorated_pot')
    b.set(3, PY + 1, z, 'yellow_carpet'); b.set(3, PY + 1, z + 1, 'yellow_carpet')
b.set(2, PY + 1, 16, 'composter'); b.set(2, PY + 1, 32, 'cauldron')
# башни ворот внутри: каморки привратника
for x1, z1, x2, z2 in TW[3:]:
    b.set((x1 + x2) // 2, PY + 1, (z1 + z2) // 2, 'lantern') if False else None

# ---------- рынок у подножия: лавки и навесы ----------
for x, z, f in ((-11, -11, 'south'), (2, -11, 'south'), (28, -11, 'south'), (40, -11, 'south'), (-11, 34, 'east'), (-11, 8, 'east'),
                (64, 10, 'west'), (64, 38, 'west'), (28, 60, 'north'), (2, 60, 'north')):
    F.place(b, 'market_stall', x, 1, z, front=f, color='orange' if x % 2 else 'red')
for x, z in ((-8, -8), (20, -12), (60, -6), (-9, 50), (62, 58), (40, 60)):
    b.set(x, 1, z, 'acacia_log'); b.set(x, 2, z, 'acacia_log'); b.set(x, 3, z, 'acacia_log')
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) + abs(dz) < 4:
                b.set(x + dx, 4, z + dz, 'acacia_leaves', persistent='true')
    b.set(x, 5, z, 'acacia_leaves', persistent='true')
for x, z in ((-13, -2), (-13, 22), (67, 24), (24, 62)):
    b.set(x, 1, z, 'mud_brick_wall'); b.set(x, 2, z, 'lantern')
b.set(-6, 1, -13, 'hay_block'); b.set(-5, 1, -13, 'hay_block'); b.set(-6, 2, -13, 'hay_block')
b.set(52, 1, -13, 'barrel', facing='up'); b.set(53, 1, -13, 'decorated_pot'); b.set(54, 1, -13, 'decorated_pot')

# ---------- фасады: штукатурка пятнами, тёмный низ после дождей ----------
facade = [c for c, s in b.blocks.items() if s == 'minecraft:' + MUD and c[1] >= 1]
b.gradient(facade, ['brown_terracotta', MUD, MUD, MUD, MUD], seed=7, spread=1.3)
b.wear(facade, MUD, ['mud_bricks', 'terracotta', 'brown_terracotta'], seed=8, low=5, corner=0.2)
rest = [c for c in facade if b.name_at(*c) == 'minecraft:' + MUD]
b.scatter([c for c in rest if (c[0] * 7 + c[1] * 3 + c[2] * 5) % 13 == 0], [('terracotta', 2), ('mud_bricks', 1)], seed=9)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    fmts = ('nbt', 'datapack', 'materials', 'png') if '--quick' not in sys.argv else ('nbt', 'png')
    print(b.save_all(os.path.join(out, 'djenne_mosque'), formats=fmts))
    print(b.size(), len(b.blocks))
