# Усадьба рыцаря с башней (крупный проект), 33x27 с двором
# Главный дом в 2 этажа с выносом, круглая каменная башня, флигель-конюшня, стена двора с воротами, колодец, сад.
import os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('medieval_manor_tower', mode='vanilla')
STONE = [('cobblestone', 5), ('stone_bricks', 3), ('mossy_cobblestone', 1), ('andesite', 1)]

b.fill(-2, -1, -2, 34, -1, 28, 'dirt')
b.fill(-2, 0, -2, 34, 0, 28, 'grass_block')

def stone_walls(x1, z1, x2, z2, y1, y2, seed):
    for y in range(y1, y2 + 1):
        cells = [c for c in b.cells(x1, y, z1, x2, y, z2) if c[0] in (x1, x2) or c[2] in (z1, z2)]
        b.scatter(cells, STONE, seed=seed + y)
    for x, z in ((x1, z1), (x2, z1), (x1, z2), (x2, z2)):
        b.pillar(x, z, y1, y2, 'stone_bricks')

def timber_floor(x1, z1, x2, z2, y1, y2, posts=4):
    for y in range(y1, y2 + 1):
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                if x in (x1, x2) or z in (z1, z2):
                    b.set(x, y, z, 'calcite')
    for x in range(x1, x2 + 1, posts):
        for z in (z1, z2):
            b.pillar(x, z, y1, y2, 'stripped_dark_oak_log')
    for z in range(z1, z2 + 1, posts):
        for x in (x1, x2):
            b.pillar(x, z, y1, y2, 'stripped_dark_oak_log')
    for x, z in ((x1, z1), (x2, z1), (x1, z2), (x2, z2)):
        b.pillar(x, z, y1, y2, 'stripped_dark_oak_log')
    for x in range(x1, x2 + 1):
        b.set(x, y2 + 1, z1, 'dark_oak_log', axis='x'); b.set(x, y2 + 1, z2, 'dark_oak_log', axis='x')
    for z in range(z1, z2 + 1):
        b.set(x1, y2 + 1, z, 'dark_oak_log', axis='z'); b.set(x2, y2 + 1, z, 'dark_oak_log', axis='z')

# ---- главный дом: x 4..20, z 2..10 (17x9), каменный низ, деревянный верх с выносом на юг
HX1, HX2, HZ1, HZ2 = 4, 20, 2, 10
b.fill(HX1, 0, HZ1, HX2, 0, HZ2, 'dark_oak_planks')
stone_walls(HX1, HZ1, HX2, HZ2, 1, 4, 100)
b.fill(HX1, 5, HZ1, HX2, 5, HZ2 + 1, 'dark_oak_planks')
for x in range(HX1, HX2 + 1, 2):
    b.stairs(x, 4, HZ2 + 1, 'dark_oak_stairs', 'north', half='top')
timber_floor(HX1, HZ1, HX2, HZ2 + 1, 6, 8)
b.fill(HX1 + 1, 9, HZ1 + 1, HX2 - 1, 9, HZ2, 'dark_oak_planks')
b.gable_roof(HX1 - 1, 10, HZ1 - 1, HX2 + 1, HZ2 + 2, 'deepslate_tile_stairs', axis='x', fill='dark_oak_planks', ridge='deepslate_tile_slab')
# поперечный щипец над входом (южный ризалит x 10..14)
b.fill(10, 6, HZ2 + 2, 14, 8, HZ2 + 2, 'calcite')
for x in (10, 14):
    b.pillar(x, HZ2 + 2, 6, 8, 'stripped_dark_oak_log')
b.set(12, 7, HZ2 + 2, 'glass_pane'); b.set(12, 8, HZ2 + 2, 'glass_pane')
b.gable_roof(9, 9, HZ2 - 2, 15, HZ2 + 3, 'deepslate_tile_stairs', axis='z', fill='calcite', ridge='deepslate_tile_slab')
# окна
for x in (6, 9, 15, 18):
    b.window(x, 2, HZ2, 1, 2, 'x', sill='stone_brick_stairs', shutters='dark_oak_trapdoor', out='south')
    b.window(x, 2, HZ1, 1, 2, 'x', sill='stone_brick_stairs', out='north')
for x in (6, 8, 16, 18):
    b.window(x, 7, HZ2 + 1, 1, 1, 'x', sill='dark_oak_trapdoor', out='south')
    b.window(x, 7, HZ1, 1, 1, 'x', out='north')
b.window(HX1, 2, 6, 1, 2, 'z', sill='stone_brick_stairs', out='west')
# вход
b.door(12, 1, HZ2, 'dark_oak_door', facing='south')
b.set(11, 3, HZ2, 'stone_brick_stairs', facing='west', half='top'); b.set(13, 3, HZ2, 'stone_brick_stairs', facing='east', half='top')
b.stairs(12, 0, HZ2 + 1, 'stone_brick_stairs', 'north')
b.set(11, 3, HZ2 + 1, 'lantern', hanging='false') if False else None
b.set(11, 2, HZ2 + 1, 'wall_torch', facing='south') if False else None
b.set(10, 3, HZ2 + 1, 'lantern', hanging='true') if False else None
# труба на западном торце
for y in range(1, 16):
    b.set(HX1 - 1, y, 6, 'stone_bricks' if y < 11 else 'bricks')
    b.set(HX1 - 1, y, 5, 'cobblestone' if y < 11 else 'bricks'); b.set(HX1 - 1, y, 7, 'cobblestone' if y < 11 else 'bricks')
b.set(HX1 - 1, 16, 6, 'campfire', lit='true')
b.set(HX1 - 1, 3, 4, 'lantern', hanging='false') if False else None

# ---- башня: круг r=4 с центром (25, 6), 5 ярусов, конусная крыша
TX, TZ, R = 25, 6, 4
b.cylinder(TX, 1, TZ, R, 22, 'stone_bricks')
cells = [c for c in b.cells(TX - R, 1, TZ - R, TX + R, 22, TZ + R) if b.name_at(*c) == 'minecraft:stone_bricks']
b.scatter(cells, [('stone_bricks', 6), ('cracked_stone_bricks', 2), ('mossy_stone_bricks', 1), ('andesite', 1)], seed=7)
b.cylinder(TX, 0, TZ, R - 1, 0, 'stone_bricks', filled=True)
for y in (6, 11, 16, 21):
    b.cylinder(TX, y, TZ, R - 1, y, 'spruce_planks', filled=True)
# машикули и зубцы
b.circle(TX, 22, TZ, R + 1, 'stone_brick_slab', type='top')
b.circle(TX, 23, TZ, R + 1, 'stone_brick_wall')
for c in b.cells(TX - R - 1, 23, TZ - R - 1, TX + R + 1, 23, TZ + R + 1):
    if b.name_at(*c) == 'minecraft:stone_brick_wall' and (c[0] + c[2]) % 2:
        b.set(*c, 'stone_bricks')
# конусная крыша
for i, r in enumerate((4, 3, 3, 2, 2, 1, 1, 0)):
    b.circle(TX, 23 + i, TZ, r, 'deepslate_tiles', filled=(r <= 1))
b.set(TX, 31, TZ, 'lightning_rod', facing='up')
# окна-бойницы и вход
for y in (3, 8, 13, 18):
    for dx, dz in ((R, 0), (-R, 0), (0, R), (0, -R)):
        b.set(TX + dx, y, TZ + dz, 'glass_pane'); b.set(TX + dx, y + 1, TZ + dz, 'glass_pane')
b.clear(TX - R, 1, TZ, TX - R + 1, 2, TZ)       # проход из дома в башню
b.clear(HX2, 1, 6, HX2, 2, 6)
b.fill(HX2 + 1, 0, 6, TX - R, 0, 6, 'stone_bricks'); b.fill(HX2 + 1, 3, 5, TX - R, 3, 7, 'stone_bricks')
for x in range(HX2 + 1, TX - R + 1):
    b.set(x, 1, 5, 'stone_bricks'); b.set(x, 2, 5, 'stone_bricks'); b.set(x, 1, 7, 'stone_bricks'); b.set(x, 2, 7, 'stone_bricks')
# винтовая лестница по стене башни: ступени по кругу
import math
for k in range(0, 84):
    ang = k * (2 * math.pi / 16)
    y = 1 + k // 4 * 1
    if y > 21:
        break
    x = TX + round(2.6 * math.cos(ang)); z = TZ + round(2.6 * math.sin(ang))
    b.set(x, y, z, 'spruce_slab', type='top' if k % 4 >= 2 else 'bottom')
    for yy in (y + 1, y + 2):
        if b.name_at(x, yy, z) == 'minecraft:spruce_planks':
            b.set(x, yy, z, 'air')
b.set(TX, 1, TZ, 'spruce_log', axis='y')
for y in range(1, 22):
    b.set(TX, y, TZ, 'spruce_log', axis='y')
for y in (4, 9, 14, 19):
    b.set(TX, y, TZ + 1, 'wall_torch', facing='south')
# дозорная площадка наверху: скамья, бочки с припасами, стойка с картой, сигнальный колокол
b.set(TX + 2, 22, TZ - 1, 'spruce_stairs', facing='east'); b.set(TX + 2, 22, TZ, 'spruce_stairs', facing='east')
b.set(TX - 2, 22, TZ + 1, 'barrel', facing='up'); b.set(TX - 2, 23, TZ + 1, 'lantern', hanging='false')
b.set(TX - 1, 22, TZ + 2, 'barrel', facing='up')
b.set(TX + 1, 22, TZ + 2, 'lectern', facing='north')
b.set(TX, 22, TZ - 2, 'bell', attachment='floor', facing='east')
b.set(TX - 2, 22, TZ - 1, 'cartography_table')

# ---- флигель-конюшня: x 2..12, z 16..23, низкий, деревянный на каменном цоколе
SX1, SX2, SZ1, SZ2 = 2, 12, 16, 23
b.fill(SX1, 0, SZ1, SX2, 0, SZ2, 'coarse_dirt')
stone_walls(SX1, SZ1, SX2, SZ2, 1, 1, 300)
timber_floor(SX1, SZ1, SX2, SZ2, 2, 3, posts=5)
b.gable_roof(SX1 - 1, 5, SZ1 - 1, SX2 + 1, SZ2 + 1, 'spruce_stairs', axis='x', fill='spruce_planks')
for x in (4, 7, 10):
    b.clear(x - 1, 1, SZ1, x, 3, SZ1)
    b.set(x - 1, 1, SZ1, 'spruce_fence_gate', facing='north', open='false', in_wall='false', powered='false')
    b.set(x, 1, SZ1, 'spruce_fence_gate', facing='north', open='false', in_wall='false', powered='false')
for x in (4, 7, 10):
    b.set(x, 1, SZ2 - 1, 'hay_block', axis='y'); b.set(x - 1, 1, SZ2 - 1, 'water_cauldron', level='3')
for x in (5, 8):
    b.pillar(x, SZ2 - 1, 1, 3, 'spruce_fence')
for x in (3, 6, 9):   # затяжки под крышей и фонари на них
    for z in range(SZ1, SZ2 + 1):
        b.set(x, 5, z, 'spruce_log', axis='z')
    b.set(x, 4, 19, 'lantern', hanging='true')

# ---- стена двора с воротами на юг
for x in range(0, 33):
    for z in (0, 26):
        if not (z == 26 and 15 <= x <= 17):
            b.pillar(x, z, 1, 3, 'cobblestone'); b.set(x, 4, z, 'cobblestone_wall')
for z in range(0, 27):
    for x in (0, 32):
        b.pillar(x, z, 1, 3, 'cobblestone'); b.set(x, 4, z, 'cobblestone_wall')
cells = [c for c in b.cells(0, 1, 0, 32, 3, 26) if b.name_at(*c) == 'minecraft:cobblestone']
b.scatter(cells, [('cobblestone', 6), ('mossy_cobblestone', 3), ('stone', 1)], seed=21)
for x in (14, 18):
    b.fill(x, 1, 25, x, 6, 27, 'stone_bricks')
b.fill(14, 6, 25, 18, 6, 27, 'stone_bricks')
b.fill(15, 7, 25, 17, 7, 27, 'stone_brick_slab', type='bottom')
for x in (14, 16, 18):
    b.set(x, 7, 25, 'stone_brick_wall'); b.set(x, 7, 27, 'stone_brick_wall')
b.set(15, 5, 26, 'stone_brick_stairs', facing='west', half='top'); b.set(17, 5, 26, 'stone_brick_stairs', facing='east', half='top')
b.set(16, 5, 28, 'lantern', hanging='false') if False else None
b.set(16, 5, 27, 'lantern', hanging='true') if False else None
for x in (15, 17):
    b.set(x, 1, 26, 'spruce_fence_gate', facing='south', open='true', in_wall='false', powered='false')
b.set(16, 5, 25, 'chain', axis='y'); b.set(16, 4, 25, 'lantern', hanging='true')

# ---- двор: дорожки, колодец, сад, деревья
for z in range(HZ2 + 2, 27):
    for x in (15, 16, 17):
        b.set(x, 0, z, 'gravel' if (x + z) % 3 == 0 else ('dirt_path' if x == 16 else 'coarse_dirt'))
for x in range(12, 16):
    b.set(x, 0, HZ2 + 2, 'dirt_path'); b.set(x, 0, HZ2 + 3, 'coarse_dirt')
F.place(b, 'well', 22, 1, 18, front='north')
for x in range(24, 31):
    for z in range(13, 24):
        if (x + z) % 5 == 0:
            b.set(x, 1, z, ['poppy', 'dandelion', 'cornflower', 'allium', 'azure_bluet'][(x * 3 + z) % 5])
# кастомный дуб в саду
for y in range(1, 7):
    b.set(28, y, 20, 'oak_log', axis='y')
b.set(29, 5, 20, 'oak_log', axis='x'); b.set(29, 4, 20, 'lantern', hanging='true'); b.set(27, 6, 20, 'oak_log', axis='x'); b.set(28, 6, 21, 'oak_log', axis='z')
for dx in range(-3, 4):
    for dz in range(-3, 4):
        for dy in range(6, 10):
            d = abs(dx) + abs(dz) + abs(dy - 7.5)
            if d <= 4.2 and b.get(28 + dx, dy, 20 + dz) is None:
                b.set(28 + dx, dy, 20 + dz, 'oak_leaves' if (dx + dz + dy) % 4 else 'azalea_leaves', persistent='true')
for x, z in ((2, 12), (2, 14), (30, 2), (30, 10), (13, 24), (20, 24)):
    b.set(x, 1, z, 'azalea_leaves', persistent='true')
for x, z in ((14, 13), (19, 13)):
    F.place(b, 'street_lamp', x, 1, z, front='north', wood='dark_oak')
F.place(b, 'hay_cart', 8, 1, 13, front='east', wood='spruce')
F.place(b, 'training_dummy', 25, 1, 14, front='north', wood='spruce')

# ---- интерьер главного дома
# первый этаж: зал x 5..15 и кухня x 16..19
b.fill(15, 1, 3, 15, 4, 9, 'stone_bricks'); b.clear(15, 1, 6, 15, 2, 6)
F.place(b, 'tavern_table', 9, 1, 6, front='north', wood='dark_oak')
F.place(b, 'fireplace', 5, 1, 6, front='east')
F.place(b, 'chandelier', 9, 4, 6, front='north', wood='dark_oak')
F.place(b, 'keg_wall', 13, 1, 3, front='south')
b.set(12, 4, 8, 'lantern', hanging='true'); b.set(6, 4, 3, 'lantern', hanging='true'); b.set(6, 4, 9, 'lantern', hanging='true')
F.place(b, 'stove', 18, 1, 3, front='south')
F.place(b, 'counter', 17, 1, 9, front='north', stone='stone')
b.set(19, 1, 6, 'barrel', facing='up'); b.set(19, 1, 7, 'barrel', facing='up'); b.set(16, 1, 4, 'crafting_table')
b.set(17, 4, 6, 'lantern', hanging='true')
# лестница на второй этаж у северной стены, x 6..10
for i in range(5):
    b.stairs(10 - i, 1 + i, 3, 'dark_oak_stairs', 'west')
    for y in range(1, 1 + i):
        b.set(10 - i, y, 3, 'dark_oak_planks')
for x in range(5, 11):
    b.set(x, 5, 3, 'air')
for x in range(5, 11):
    b.set(x, 6, 4, 'dark_oak_fence')
b.set(5, 6, 4, 'air')
# второй этаж: покои и кабинет
F.place(b, 'bed_canopy', 17, 6, 4, front='south', wood='dark_oak', color='red')
F.place(b, 'desk', 12, 6, 10, front='north', wood='dark_oak')
F.place(b, 'bookcase', 5, 6, 9, front='east')
F.place(b, 'rug', 12, 6, 6, front='north', color='red')
b.set(19, 6, 9, 'chest', facing='west', type='single'); b.set(19, 6, 8, 'barrel', facing='west')
for x, z in ((8, 7), (15, 7), (12, 4), (18, 9)):
    b.set(x, 8, z, 'lantern', hanging='true')
for x in (6, 11, 17):   # свет на чердаке
    b.set(x, 10, 6, 'lantern', hanging='false')

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    print(b.save_all(os.path.join(out, 'medieval_manor_tower'))['png'])
