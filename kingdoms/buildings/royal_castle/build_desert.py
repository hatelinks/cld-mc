# Касба султана: замок короля пустынного народа для столиц cld_kingdoms.
# Образцы: дворцы-крепости Ближнего Востока и Магриба VIII-XIV веков (Ухайдир, Каср аль-Хайр, цитадель Алеппо,
# касба Удайя, Альгамбра): глухая прямоугольная стена с квадратными угловыми и полукруглыми средними башнями,
# высокий портал ворот, внутренний двор с водоёмом и садом, галерея на столбах вокруг двора,
# напротив ворот открытый во двор тронный айван под куполом.
# Помещения: тронный айван, диван (совет), покои султана, гарем (покои королевы), кухня с кладовой, хаммам,
# молельня с михрабом и минаретом (капелла), библиотека (архив), казна за железной дверью, зиндан (темница),
# караульня, оружейная, конюшня, комнаты слуг, колодец-водоём.
# Вход с севера постройки (малые z), мод ставит воротами к площади.
import os, sys, math
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', '..', 'skills', 'minecraft-master-builder', 'scripts'))
from mcb import Build
import furniture as F
import monument as M

# вариант для разных столиц: v1 один большой купол и минарет, v2 три купола над южным корпусом и два минарета,
# v3 ступенчатые зубцы, башни выше, купол из терракоты и пальмы во дворе вместо сада
VAR = next((int(a[1]) for a in sys.argv[1:] if a in ('v1', 'v2', 'v3')), 1)
NAME = 'royal_castle_desert' + ('' if VAR == 1 else '_%d' % VAR)
b = Build(NAME, mode='vanilla')

S = 'sandstone'
CUT = 'cut_sandstone'
SM = 'smooth_sandstone'
CH = 'chiseled_sandstone'
ST = 'sandstone_stairs'
SW = 'sandstone_wall'
FL = 'smooth_sandstone'
DOME = {1: 'waxed_oxidized_cut_copper', 2: 'waxed_oxidized_cut_copper', 3: 'cyan_terracotta'}[VAR]
EMPTY = (None, 'minecraft:air')
OUT = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}

# ---------- участок ----------
MX1, MZ1, MX2, MZ2 = -8, -11, 53, 57
b.fill(MX1, -3, MZ1, MX2, -1, MZ2, 'sandstone')
b.fill(MX1, 0, MZ1, MX2, 0, MZ2, 'sand')

X2, Z2 = 45, 49
RT = 6      # крыша корпусов, по ней ходят
PAR = 8     # верх наружной стены
TT = 12 if VAR != 3 else 14

# ---------- масса крепости и двор ----------
b.fill(0, -2, 0, X2, RT, Z2, S)
b.fill(0, RT + 1, 0, X2, PAR, Z2, S)
b.fill(2, RT + 1, 2, X2 - 2, PAR, Z2 - 2, 'air')
CX1, CZ1, CX2, CZ2 = 10, 10, 35, 37
b.fill(CX1, 1, CZ1, CX2, PAR, CZ2, 'air')
b.fill(CX1, 0, CZ1, CX2, 0, CZ2, SM)

def carve(x1, z1, x2, z2, y2=5, floor=FL):
    b.fill(x1, 1, z1, x2, y2, z2, 'air')
    b.fill(x1, 0, z1, x2, 0, z2, floor)

# пояса и зубцы наружной стены
for x in range(0, X2 + 1):
    for z in range(0, Z2 + 1):
        if not (x in (0, X2) or z in (0, Z2)):
            continue
        b.set(x, 4, z, CUT); b.set(x, PAR, z, CH if (x + z) % 4 == 0 else CUT)
        if VAR == 3:
            if (x + z) % 4 < 2:
                b.set(x, PAR + 1, z, CUT)
                if (x + z) % 4 == 0:
                    b.set(x, PAR + 2, z, SW)
        elif (x + z) % 2 == 0:
            b.set(x, PAR + 1, z, CUT); b.set(x, PAR + 2, z, 'cut_sandstone_slab', type='bottom')
        else:
            b.set(x, PAR + 1, z, SW)
# внутренний парапет крыши над двором
for x in range(CX1 - 1, CX2 + 2):
    for z in range(CZ1 - 1, CZ2 + 2):
        if x in (CX1 - 1, CX2 + 1) or z in (CZ1 - 1, CZ2 + 1):
            b.set(x, RT + 1, z, SW)
# вынос под зубцами на перевёрнутых ступенях и бойницы в парапете
for x in range(-1, X2 + 2):
    for z in range(-1, Z2 + 2):
        if (x in (-1, X2 + 1)) != (z in (-1, Z2 + 1)):
            f = 'east' if x == -1 else 'west' if x == X2 + 1 else 'south' if z == -1 else 'north'
            b.stairs(x, PAR - 1, z, ST, f, half='top')
            b.stairs(x, 4, z, ST, f, half='top')
            if (x + z) % 2 == 0:
                b.stairs(x, 5, z, ST, f)
for x in range(0, X2 + 1):
    for z in range(0, Z2 + 1):
        if (x in (0, X2) or z in (0, Z2)) and (x + z) % 4 == 2:
            b.set(x, PAR - 1, z, SW)
# откос у земли
for x in range(-1, X2 + 2):
    for z in range(-1, Z2 + 2):
        if (x in (-1, X2 + 1)) != (z in (-1, Z2 + 1)):
            f = 'east' if x == -1 else 'west' if x == X2 + 1 else 'south' if z == -1 else 'north'
            b.pillar(x, z, -2, 0, S)
            b.stairs(x, 1, z, ST, f)

# ---------- башни ----------
def square_tower(x1, z1, x2, z2, top):
    b.fill(x1, -2, z1, x2, top, z2, S)
    b.fill(x1 + 1, 1, z1 + 1, x2 - 1, top - 1, z2 - 1, 'air')
    for fy in (0, RT, top - 4):
        b.fill(x1 + 1, fy, z1 + 1, x2 - 1, fy, z2 - 1, FL if fy == 0 else 'acacia_planks')
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if x in (x1, x2) or z in (z1, z2):
                b.set(x, 4, z, CUT); b.set(x, top - 5, z, CH); b.set(x, top, z, CUT)
                if top > 12:
                    b.set(x, 7, z, CUT if (x + z) % 3 else CH)
                if (x + z) % 2 == 0:
                    b.set(x, top + 1, z, CUT)
    mx, mz = (x1 + x2) // 2, (z1 + z2) // 2
    for x, z in ((mx, z1), (mx, z2), (x1, mz), (x2, mz)):
        for y in (RT + 2, top - 2):
            if 0 <= x <= X2 and 0 <= z <= Z2 and not (x in (0, X2) or z in (0, Z2)):
                continue
            b.set(x, y, z, 'iron_bars')
    b.fill(x1 + 1, top, z1 + 1, x2 - 1, top, z2 - 1, SM)
    # пояса башни на перевёрнутых ступенях
    for x in range(x1 - 1, x2 + 2):
        for z in range(z1 - 1, z2 + 2):
            if (x in (x1 - 1, x2 + 1)) != (z in (z1 - 1, z2 + 1)):
                f = 'east' if x == x1 - 1 else 'west' if x == x2 + 1 else 'south' if z == z1 - 1 else 'north'
                for y in (top - 1, top - 5):
                    if b.name_at(x, y, z) in EMPTY:
                        b.stairs(x, y, z, ST, f, half='top')
                if b.name_at(x, 1, z) in EMPTY and b.name_at(x, 0, z) == 'minecraft:sand':
                    b.pillar(x, z, -2, 0, S); b.stairs(x, 1, z, ST, f)
            if (x in (x1, x2) or z in (z1, z2)) and (x + z) % 2 == 0 and b.name_at(x, top + 2, z) in EMPTY:
                b.set(x, top + 2, z, 'cut_sandstone_slab', type='bottom')
    b.dome(mx, top + 1, mz, 2, DOME)
    b.set(mx, top + 4, mz, 'gold_block') if b.name_at(mx, top + 4, mz) in EMPTY else b.set(mx, top + 5, mz, 'gold_block')
    return mx, mz

TOWERS = [(-2, -2, 4, 4), (X2 - 4, -2, X2 + 2, 4), (-2, Z2 - 4, 4, Z2 + 2), (X2 - 4, Z2 - 4, X2 + 2, Z2 + 2)]
TC = [square_tower(*t, TT) for t in TOWERS]

# полукруглые контрфорсы на длинных стенах
def buttress(cx, cz, f):
    ox, oz = OUT[f]
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if math.hypot(dx, dz) <= 2.4 and (dx * ox + dz * oz) >= 0:
                x, z = cx + dx, cz + dz
                if b.name_at(x, 2, z) in EMPTY or b.name_at(x, 2, z) == 'minecraft:' + S and (dx * ox + dz * oz) == 0:
                    b.pillar(x, z, -2, PAR + 1, S)
                    b.set(x, 4, z, CUT); b.set(x, PAR, z, CH)
BUTT = {1: (14, 34), 2: (12, 24, 37), 3: (17, 31)}[VAR]
for z in BUTT:
    buttress(-1, z, 'west'); buttress(X2 + 1, z, 'east')
for x in ((11, 34) if VAR != 2 else (9, 22, 36)):
    buttress(x, Z2 + 1, 'south')

# ---------- портал ворот ----------
GX1, GX2 = 16, 29
b.fill(GX1, -2, -3, GX2, 13, 1, S)
b.fill(GX1, 13, -3, GX2, 13, 1, CUT)
for x in range(GX1, GX2 + 1):
    b.set(x, 14, -3, CUT if x % 2 == 0 else 'air') if False else None
    if x % 2 == 0:
        b.set(x, 14, -3, CUT); b.set(x, 14, 1, CUT)
    b.set(x, 9, -3, CH); b.set(x, 4, -3, CUT)
# глубокая стрельчатая ниша и проезд
M.opening(b, 19, 1, -3, 'x', 8, 6, kind='pointed', depth=2, out='north', frame='orange_terracotta')
M.opening(b, 21, 1, -1, 'x', 4, 3, kind='pointed', depth=11, out='north')
for x in range(19, 27):
    for z in (-3, -2):
        b.set(x, 0, z, SM)
for x in range(21, 25):
    for z in range(-1, 10):
        b.set(x, 0, z, 'cut_red_sandstone' if (x + z) % 2 else SM)
for x in (17, 28):
    for y in range(1, 13):
        b.set(x, y, -4, CUT if y % 4 else CH)
    b.set(x, 13, -4, 'cut_sandstone_slab', type='bottom')
for x in (18, 27):
    b.set(x, 7, -4, 'yellow_wall_banner', facing='north')
for x in (19, 26):
    b.set(x, 1, -3, CH); b.set(x, 2, -3, 'lantern')
b.set(21, 5, 0, 'iron_bars'); b.set(24, 5, 0, 'iron_bars') if False else None
for x in range(21, 25):
    if b.name_at(x, 5, 0) in EMPTY:
        b.set(x, 5, 0, 'iron_bars')
b.set(22, 4, 4, 'lantern', hanging='true') if b.name_at(22, 5, 4) not in EMPTY else None
b.set(23, 4, 7, 'lantern', hanging='true') if b.name_at(23, 5, 7) not in EMPTY else None

# ---------- помещения по кругу ----------
ROOMS = {
    'guard':   (2, 2, 19, 8),      # караульня
    'armory':  (26, 2, 43, 8),     # оружейная
    'kitchen': (2, 11, 8, 22),     # кухня и кладовая
    'stable':  (2, 24, 8, 37),     # конюшня
    'diwan':   (37, 11, 43, 20),   # диван, зал совета
    'hammam':  (37, 22, 43, 28),   # баня
    'library': (37, 30, 43, 37),   # библиотека и архив
    'harem':   (2, 40, 14, 47),    # гарем, покои королевы
    'throne':  (16, 39, 29, 47),   # тронный айван
    'sultan':  (31, 40, 43, 47),   # покои султана
}
for k, (x1, z1, x2, z2) in ROOMS.items():
    carve(x1, z1, x2, z2, y2=9 if k == 'throne' else 5, floor='coarse_dirt' if k == 'stable' else FL)

# двери и арки во двор
def door(x, z, f, wood='acacia_door'):
    b.set(x, 1, z, 'air'); b.set(x, 2, z, 'air')
    b.door(x, 1, z, wood, f)

door(12, 9, 'south'); door(33, 9, 'south')
door(9, 16, 'east'); door(9, 30, 'east'); door(9, 31, 'east', ) if False else None
b.set(9, 1, 31, 'air'); b.set(9, 2, 31, 'air'); b.door(9, 1, 31, 'acacia_door', 'east', hinge='right')
door(36, 15, 'west'); door(36, 25, 'west'); door(36, 33, 'west')
door(9, 38, 'north') if False else None
# покои соединены с тронным залом, гарем с двором через сад
door(15, 43, 'east'); door(30, 43, 'west')
b.set(12, 1, 38, 'air'); b.set(12, 2, 38, 'air'); b.set(12, 1, 39, 'air'); b.set(12, 2, 39, 'air'); b.door(12, 1, 38, 'acacia_door', 'north')
b.set(33, 1, 38, 'air'); b.set(33, 2, 38, 'air'); b.set(33, 1, 39, 'air'); b.set(33, 2, 39, 'air'); b.door(33, 1, 38, 'acacia_door', 'north')
# окна во двор с решётками
for z in (13, 19, 26, 34):
    for x in (9, 36):
        if b.name_at(x, 2, z) != 'minecraft:air':
            b.set(x, 2, z, 'iron_bars'); b.set(x, 3, z, 'iron_bars')
for x in (5, 8, 15, 30, 37, 40):
    b.set(x, 2, 9, 'iron_bars'); b.set(x, 3, 9, 'iron_bars')
for x in (5, 9, 36, 40):
    b.set(x, 2, 38, 'iron_bars') if b.name_at(x, 2, 38) != 'minecraft:air' else None

# тронный айван: открыт во двор высокой аркой, над ним купол
M.opening(b, 18, 1, 38, 'x', 10, 5, kind='pointed', depth=1, out='north', frame='orange_terracotta')
b.fill(15, RT + 1, 38, 30, 11, 48, S)
b.fill(16, RT + 1, 39, 29, 9, 47, 'air')
b.fill(16, 10, 39, 29, 10, 47, SM)
for x in range(15, 31):
    b.set(x, 11, 38, CUT); b.set(x, 12, 38, CUT if x % 2 else 'air') if False else None
    if x % 2:
        b.set(x, 12, 38, CUT)
    b.set(x, 7, 38, CH) if b.name_at(x, 7, 38) not in EMPTY else None
if VAR == 2:
    for cx in (18, 22, 27):
        b.dome(cx, 11, 43, 2 if cx != 22 else 3, DOME)
    b.set(22, 15, 43, 'gold_block')
else:
    b.dome(22, 11, 43, 5, DOME)
    b.dome(23, 11, 43, 5, DOME)
    b.set(22, 17, 43, 'gold_block'); b.set(23, 17, 43, 'gold_block'); b.set(22, 18, 43, 'lightning_rod', facing='up')
# потолок под куполом открыт: купол виден из зала
for x in range(17, 29):
    for z in range(39, 48):
        if math.hypot(x - 22.5, z - 43) <= 4.2 if VAR != 2 else math.hypot(x - 22, z - 43) <= 2.3:
            b.set(x, 10, z, 'air'); b.set(x, 11, z, 'air')
# помост, трон, ковры, светильники
b.fill(19, 1, 44, 26, 1, 47, 'smooth_red_sandstone')
for x in range(19, 27):
    b.stairs(x, 1, 43, 'smooth_red_sandstone_stairs', 'south')
F.place(b, 'throne', 22, 2, 46, front='north', stone='sandstone')
b.set(23, 2, 46, 'gold_block'); b.set(23, 2, 47, CH)
b.set(19, 2, 47, 'chest', facing='north'); b.set(26, 2, 47, 'chest', facing='north')
for x in (20, 25):
    b.set(x, 2, 47, CH); b.set(x, 3, 47, 'lantern')
    b.set(x, 5, 47, 'yellow_wall_banner', facing='north') if False else None
for x in range(21, 25):
    for z in range(39, 43):
        b.set(x, 1, z, 'red_carpet' if (x + z) % 2 else 'orange_carpet')
for x, z in ((17, 40), (28, 40), (17, 46), (28, 46)):
    b.set(x, 1, z, CH); b.set(x, 2, z, 'lantern')
for x in (18, 27):
    b.set(x, 9, 43, 'chain', axis='y'); b.set(x, 8, 43, 'lantern', hanging='true')
for z in (41, 45):
    b.set(16, 4, z, 'yellow_wall_banner', facing='east'); b.set(29, 4, z, 'yellow_wall_banner', facing='west')

# казна за троном: железная дверь с рычагом из покоев султана
b.fill(31, 1, 45, 35, 3, 47, S) if False else None
TZ = 47
b.fill(38, 1, 45, 43, 5, 47, S)
b.fill(39, 1, 46, 42, 2, 47, 'air')
b.set(38, 1, 46, 'air'); b.set(38, 2, 46, 'air'); b.door(38, 1, 46, 'iron_door', 'west')
b.set(37, 2, 45, 'lever', face='wall', facing='west') if b.name_at(38, 2, 45) not in EMPTY else None
b.set(42, 1, 47, 'gold_block'); b.set(41, 1, 47, 'chest', facing='north'); b.set(40, 1, 47, 'barrel', facing='up')
b.set(42, 1, 46, 'emerald_block'); b.set(42, 2, 47, 'lantern')

# покои султана
F.place(b, 'bed_canopy', 41, 1, 41, front='north', wood='acacia', color='orange')
b.set(32, 1, 46, 'chest', facing='north'); b.set(33, 1, 46, 'chest', facing='north')
F.place(b, 'map_table', 35, 1, 47, front='north')
for x in range(33, 38):
    for z in range(42, 45):
        b.set(x, 1, z, 'orange_carpet' if (x + z) % 2 else 'yellow_carpet')
b.set(32, 4, 42, 'lantern', hanging='true') if False else None
for x, z in ((32, 41), (37, 47), (43, 44)):
    if b.name_at(x, 1, z) in EMPTY:
        b.set(x, 1, z, CH); b.set(x, 2, z, 'lantern')

# гарем: покои королевы с ткацким углом и купальней
F.place(b, 'bed_canopy', 4, 1, 41, front='north', wood='acacia', color='magenta')
F.place(b, 'loom_corner', 7, 1, 47, front='north', color='magenta')
b.set(13, 1, 47, 'water_cauldron', level=3); b.set(12, 1, 47, 'flower_pot') if False else None
b.set(3, 1, 47, 'chest', facing='north'); b.set(11, 1, 47, 'bookshelf'); b.set(11, 2, 47, 'bookshelf')
for x in range(6, 12):
    for z in range(42, 45):
        b.set(x, 1, z, 'magenta_carpet' if (x + z) % 2 else 'pink_carpet')
for x, z in ((2, 44), (14, 41), (9, 47)):
    if b.name_at(x, 1, z) in EMPTY:
        b.set(x, 1, z, CH); b.set(x, 2, z, 'lantern')

# караульня и комнаты слуг
for x in (3, 6, 9):
    b.bed(x, 1, 3, 'yellow_bed', 'north')
F.place(b, 'weapon_rack', 14, 1, 2, front='south', wood='acacia')
b.set(17, 1, 2, 'barrel', facing='up'); b.set(18, 1, 2, 'chest', facing='south')
F.place(b, 'tavern_table', 6, 1, 7, front='north', wood='acacia')
for x in (4, 11, 17):
    b.set(x, 5, 5, 'lantern', hanging='true')
# ход из караульни в проезд
b.set(20, 1, 5, 'air'); b.set(20, 2, 5, 'air'); b.door(20, 1, 5, 'acacia_door', 'east')

# оружейная
for x in (27, 31, 35):
    F.place(b, 'weapon_rack', x, 1, 2, front='south', wood='acacia')
b.set(40, 1, 2, 'anvil', facing='west'); b.set(41, 1, 2, 'grindstone', face='floor', facing='north'); b.set(42, 1, 2, 'smithing_table')
b.set(42, 1, 8, 'chest', facing='north'); b.set(41, 1, 8, 'chest', facing='north'); b.set(39, 1, 8, 'target'); b.set(28, 1, 8, 'fletching_table')
for x in (29, 36, 41):
    b.set(x, 5, 5, 'lantern', hanging='true')
b.set(25, 1, 5, 'air'); b.set(25, 2, 5, 'air'); b.door(25, 1, 5, 'acacia_door', 'west')

# кухня и кладовая
F.place(b, 'stove', 2, 1, 12, front='east')
b.set(2, 1, 14, 'smoker', facing='east', lit='false'); b.set(2, 1, 15, 'crafting_table'); b.set(2, 1, 17, 'water_cauldron', level=3)
F.place(b, 'pantry', 3, 1, 22, front='north')
F.place(b, 'crates', 6, 1, 11, front='south', wood='acacia')
b.set(8, 1, 22, 'composter'); b.set(7, 1, 22, 'barrel', facing='up')
for z in (13, 20):
    b.set(5, 5, z, 'lantern', hanging='true')

# конюшня: стойла для коней и верблюдов
for z in (27, 31, 35):
    for x in (2, 3, 4):
        b.set(x, 1, z if z != 31 else 32, 'acacia_fence')
for z in (25, 29, 34):
    b.set(2, 1, z, 'hay_block')
b.set(8, 1, 25, 'water_cauldron', level=3); b.set(8, 1, 37, 'hay_block'); b.set(7, 1, 37, 'hay_block'); b.set(8, 2, 37, 'hay_block')
for z in (26, 35):
    b.set(5, 5, z, 'lantern', hanging='true')

# диван: низкий стол совета, подушки-ступени вокруг
for z in range(14, 18):
    b.set(40, 1, z, 'acacia_slab', type='top')
    b.stairs(42, 1, z, 'sandstone_stairs', 'west'); b.stairs(38, 1, z, 'sandstone_stairs', 'east')
b.set(40, 2, 15, 'candle', candles=3, lit='true')
b.stairs(40, 1, 19, 'smooth_red_sandstone_stairs', 'north'); b.set(40, 1, 20, 'gold_block') if False else None
for x in (37, 43):
    b.set(x, 1, 11, CH); b.set(x, 2, 11, 'lantern')
b.set(43, 1, 20, 'lectern', facing='west'); b.set(37, 1, 20, 'cartography_table')
b.set(40, 5, 13, 'lantern', hanging='true'); b.set(40, 5, 18, 'lantern', hanging='true')
for z in range(13, 19):
    b.set(39, 1, z, 'cyan_carpet') if b.name_at(39, 1, z) in EMPTY else None
    b.set(41, 1, z, 'cyan_carpet') if b.name_at(41, 1, z) in EMPTY else None

# хаммам: купель и лавки
b.fill(39, 0, 24, 42, 0, 27, 'prismarine_bricks')
for x in (40, 41):
    for z in (25, 26):
        b.set(x, 0, z, 'water')
b.fill(39, -1, 24, 42, -1, 27, 'prismarine_bricks')
for z in (22, 28):
    b.stairs(43, 1, z, 'smooth_sandstone_stairs', 'west')
b.set(37, 1, 22, 'water_cauldron', level=3); b.set(37, 1, 28, 'barrel', facing='up')
b.set(43, 1, 25, 'campfire') if False else None
b.set(38, 5, 25, 'lantern', hanging='true'); b.set(42, 5, 25, 'lantern', hanging='true')

# библиотека и архив с молельней: михраб в восточной стене
for z in (30, 37):
    for x in range(37, 43, 2):
        for y in (1, 2, 3):
            b.set(x, y, z, 'bookshelf' if (x + y) % 2 else 'chiseled_bookshelf', **({} if (x + y) % 2 else {'facing': 'south' if z == 30 else 'north'}))
b.set(43, 1, 33, 'air'); b.set(43, 2, 33, 'air'); b.set(43, 3, 33, CH)
b.set(44, 1, 33, 'orange_terracotta'); b.set(44, 2, 33, 'orange_terracotta')
b.set(43, 1, 34, 'lectern', facing='west'); b.set(43, 1, 32, 'lantern')
for z in (32, 33, 34):
    for x in (40, 41):
        b.set(x, 1, z, 'green_carpet')
b.set(40, 5, 31, 'lantern', hanging='true'); b.set(40, 5, 36, 'lantern', hanging='true')

# зиндан: темница в основании северо-западной башни, решётка в полу караульни
b.fill(-1, -2, -1, 3, -1, 3, 'air')
b.fill(-1, -3, -1, 3, -3, 3, S)
b.set(1, 0, 1, 'iron_bars'); b.set(0, 0, 1, 'iron_bars')
b.set(3, -2, 1, 'lantern'); b.set(-1, -2, -1, 'hay_block'); b.set(3, -2, -1, 'cauldron')
b.set(2, 0, 3, 'iron_trapdoor', facing='north', half='top', open='false'); b.set(2, -1, 3, 'ladder', facing='north') if False else None
for y in (-2, -1):
    b.set(2, y, 2, 'ladder', facing='north'); b.set(2, y, 3, S)
b.set(2, 0, 2, 'iron_trapdoor', facing='north', half='top', open='false'); b.set(2, 0, 3, FL)

# башни: лестницы, ходы и дозорные площадки
for (x1, z1, x2, z2), (mx, mz) in zip(TOWERS, TC):
    ix = x2 - 1 if mx < 20 else x1 + 1
    iz = z2 - 1 if mz < 20 else z1 + 1
    # дверь во внутренний угол корпуса и выход на крышу
    dx = 1 if mx < 20 else -1
    dz = 1 if mz < 20 else -1
    for y in (1, 2, RT + 1, RT + 2):
        b.set(ix + dx, y, iz, 'air') if b.name_at(ix + dx, y, iz) not in EMPTY and 1 <= ix + dx <= X2 - 1 else None
    ly = z1 + 1 if mz < 20 else z2 - 1
    for y in range(1, TT - 3):
        b.set(mx + 1, y, ly, 'ladder', facing='south' if mz < 20 else 'north')
    b.set(mx, TT + 1, mz, 'lantern')
    b.set(mx - 1, RT + 1, mz, 'barrel', facing='up'); b.set(mx + 1, RT + 1, mz, 'lantern')
    b.set(mx - 1, TT - 3, mz, 'target'); b.set(mx + 1, TT - 3, mz, 'lantern'); b.set(mx, TT - 3, mz + (1 if mz < 20 else -1), 'fletching_table')
    b.set(mx + 1, 1, mz, 'lantern') if not (mx < 20 and mz < 20) else b.set(mx + 1, 1, mz - 1, 'lantern')
    if not (mx < 20 and mz < 20):
        b.set(mx - 1, 1, mz, 'chest', facing='south'); b.bed(mx + 1, 1, mz + (1 if mz < 20 else -1), 'brown_bed', 'north') if False else None

# ---------- двор: галерея, водоём, сад ----------
for x in range(CX1, CX2 + 1):
    for z in range(CZ1, CZ2 + 1):
        ring = x in (CX1 + 2, CX2 - 2) and CZ1 + 2 <= z <= CZ2 - 2 or z in (CZ1 + 2, CZ2 - 2) and CX1 + 2 <= x <= CX2 - 2
        inside = CX1 + 2 < x < CX2 - 2 and CZ1 + 2 < z < CZ2 - 2
        if not inside:
            # навес галереи на столбах, перед воротами и троном разрыв
            gap = 20 <= x <= 25 and (z <= CZ1 + 2 or z >= CZ2 - 2)
            if not gap:
                b.set(x, 5, z, 'smooth_sandstone_slab', type='top')
            if ring and not gap:
                col = (x + z) % 3 == 0
                if col:
                    b.pillar(x, z, 1, 3, CUT); b.set(x, 4, z, CH)
                else:
                    b.set(x, 4, z, 'sandstone_stairs', facing='east', half='top') if False else b.set(x, 4, z, 'sandstone_slab', type='top')
                    if (x * 7 + z) % 6 == 0:
                        b.set(x, 3, z, 'lantern', hanging='true')
            b.set(x, 0, z, 'cut_red_sandstone' if (x + z) % 2 else SM)
# сад на четыре части с водоёмом посередине
GX, GZ = 22, 23
for x in range(CX1 + 3, CX2 - 2):
    for z in range(CZ1 + 3, CZ2 - 2):
        path = x in (22, 23) or z in (GZ, GZ + 1)
        if path:
            b.set(x, 0, z, 'smooth_sandstone')
        elif VAR == 3:
            b.set(x, 0, z, 'sand')
        else:
            b.set(x, 0, z, 'grass_block')
            if (x * 5 + z * 3) % 7 == 0:
                b.set(x, 1, z, ['poppy', 'dandelion', 'blue_orchid', 'allium'][(x + z) % 4])
b.fill(20, 1, GZ - 2, 25, 1, GZ + 3, 'air')
b.fill(20, 0, GZ - 2, 25, 0, GZ + 3, 'cut_sandstone')
b.fill(21, 0, GZ - 1, 24, 0, GZ + 2, 'water')
b.fill(20, -1, GZ - 2, 25, -1, GZ + 3, 'prismarine_bricks')
b.set(22, 0, GZ, CH); b.set(23, 0, GZ + 1, CH) if False else None
b.set(22, 1, GZ, 'sea_lantern') if False else None
for x, z in ((20, GZ - 2), (25, GZ - 2), (20, GZ + 3), (25, GZ + 3)):
    b.set(x, 1, z, SW); b.set(x, 2, z, 'lantern')
# пальмы или кусты по углам сада
def palm(x, z):
    for y in range(1, 6):
        b.set(x, y, z, 'jungle_log')
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)):
        b.set(x + dx, 6 if abs(dx) + abs(dz) == 1 else 5, z + dz, 'jungle_leaves', persistent='true')
    b.set(x, 6, z, 'jungle_leaves', persistent='true')
SPOTS = ((15, 16), (30, 16), (15, 31), (30, 31))
for x, z in SPOTS:
    if VAR == 3:
        b.set(x, 0, z, 'sand'); palm(x, z)
    else:
        b.set(x, 1, z, 'flowering_azalea')
        b.set(x + 1, 0, z, 'smooth_sandstone'); b.set(x + 1, 1, z, SW); b.set(x + 1, 2, z, 'lantern')
for x, z in ((17, 20), (28, 20), (17, 27), (28, 27)):
    b.set(x, 0, z, 'smooth_sandstone'); b.set(x, 1, z, SW); b.set(x, 2, z, 'lantern')

# лестницы со двора на крышу: два марша у северной стены двора
for i in range(6):
    for sx, d in ((CX1 + 3 + i, 'east'), (CX2 - 3 - i, 'west')):
        b.stairs(sx, 1 + i, CZ1, ST, d)
        for y in range(1, 1 + i):
            b.set(sx, y, CZ1, S)
        b.set(sx, 5, CZ1, 'air') if i >= 4 else None
        b.set(sx, 6, CZ1 - 1, 'air') if False else None
for sx in (CX1 + 9, CX2 - 9):
    b.set(sx, RT + 1, CZ1 - 1, 'air')
    b.set(sx, 5, CZ1, 'air'); b.set(sx, RT, CZ1, 'smooth_sandstone_slab', type='bottom') if False else None
    b.stairs(sx - (1 if sx < 22 else -1), 5, CZ1, ST, 'east' if sx < 22 else 'west')

# свет на крыше
for x in range(3, X2 - 1, 6):
    for z in (4, Z2 - 4):
        if b.name_at(x, RT + 1, z) in EMPTY and b.name_at(x, RT, z) not in EMPTY:
            b.set(x, RT + 1, z, 'lantern')
for z in range(10, Z2 - 6, 6):
    for x in (4, X2 - 4):
        if b.name_at(x, RT + 1, z) in EMPTY and b.name_at(x, RT, z) not in EMPTY:
            b.set(x, RT + 1, z, 'lantern')

# ---------- минареты ----------
def minaret(cx, cz, top):
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            b.pillar(cx + dx, cz + dz, RT + 1, top, S if (dx or dz) else 'air')
            b.set(cx + dx, RT + 5, cz + dz, CUT) if (dx or dz) else None
            b.set(cx + dx, top - 4, cz + dz, CH) if (dx or dz) else None
    b.pillar(cx, cz, RT + 1, top, S)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if max(abs(dx), abs(dz)) == 2:
                b.set(cx + dx, top - 3, cz + dz, 'sandstone_slab', type='top')
                if (dx + dz) % 2 == 0:
                    b.set(cx + dx, top - 2, cz + dz, SW)
    b.dome(cx, top + 1, cz, 1, DOME)
    b.set(cx, top + 3, cz, 'gold_block') if b.name_at(cx, top + 3, cz) in EMPTY else b.set(cx, top + 4, cz, 'gold_block')

minaret(40, 38, 22)
if VAR == 2:
    minaret(5, 38, 22)

# ---------- подход ----------
for x in range(19, 27):
    for z in range(MZ1, -3):
        b.set(x, 0, z, 'cut_red_sandstone' if (x + z) % 3 == 0 else SM)

# ---------- износ и оттенки стен ----------
outer = [c for c in b.cells(-3, 1, -4, X2 + 3, 14, Z2 + 3) if b.name_at(*c) == 'minecraft:' + S]
b.scatter(outer, [('sandstone', 7), ('smooth_sandstone', 2), ('cut_sandstone', 1)], seed=9)
low = [c for c in b.cells(-3, -2, -4, X2 + 3, 2, Z2 + 3) if b.name_at(*c) in ('minecraft:sandstone', 'minecraft:smooth_sandstone')]
b.scatter(low, [('sandstone', 5), ('red_sandstone', 1), ('cut_sandstone', 2), ('smooth_sandstone', 2)], seed=10)

# Шаблон для мода: песок вокруг крепости заменён пустотой, мод оставляет на его месте землю города.
def export_mod(path):
    soft = {'minecraft:sand', 'minecraft:sandstone'}
    keep = dict(b.blocks)
    for x in range(MX1, MX2 + 1):
        for z in range(MZ1, MZ2 + 1):
            if (-3 <= x <= X2 + 3 and -3 <= z <= Z2 + 3) or (19 <= x <= 26 and z <= -3):
                continue
            if b.blocks.get((x, 0, z)) != 'minecraft:sand' or b.blocks.get((x, 1, z), 'minecraft:air') != 'minecraft:air':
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
