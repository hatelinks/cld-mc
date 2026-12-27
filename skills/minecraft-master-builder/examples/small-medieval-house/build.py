# Уютный средневековый дом для выживания, низ 11x9 (тест 1 из задания)
# Каменный первый этаж, деревянный второй с выносом на 1 блок, крыша из тёмного дуба, труба с камином.
import os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('small_medieval_house', mode='vanilla')
W, D = 10, 8          # первый этаж x 0..10, z 0..8 (11x9), фасад со входом на юг (z=8)

# участок и фундамент
b.fill(-4, -1, -3, 14, -1, 14, 'dirt')
b.fill(-4, 0, -3, 14, 0, 14, 'grass_block')
b.scatter(b.cells(-1, 0, -1, W + 1, 0, D + 1), [('cobblestone', 6), ('mossy_cobblestone', 2), ('andesite', 2)], seed=3)
b.fill(0, 0, 0, W, 0, D, 'spruce_planks')                       # пол
b.fill(1, 0, 1, W - 1, 0, D - 1, 'spruce_planks')

# первый этаж: камень, углы из каменного кирпича
for y in range(1, 5):
    cells = [c for c in b.cells(0, y, 0, W, y, D) if c[0] in (0, W) or c[2] in (0, D)]
    b.scatter(cells, [('cobblestone', 5), ('stone_bricks', 3), ('mossy_stone_bricks', 1), ('andesite', 1)], seed=10 + y)
for x, z in ((0, 0), (W, 0), (0, D), (W, D)):
    b.pillar(x, z, 1, 4, 'stone_bricks')
# полка цоколя снаружи
for x in range(-1, W + 2):
    b.stairs(x, 1, -1, 'cobblestone_stairs', 'south'); b.stairs(x, 1, D + 1, 'cobblestone_stairs', 'north')
for z in range(0, D + 1):
    b.stairs(-1, 1, z, 'cobblestone_stairs', 'east'); b.stairs(W + 1, 1, z, 'cobblestone_stairs', 'west')

# перекрытие и вынос второго этажа на север и юг (z -1..9)
b.fill(0, 5, -1, W, 5, D + 1, 'spruce_planks')
for x in range(0, W + 1):
    b.set(x, 5, -1, 'spruce_log', axis='x'); b.set(x, 5, D + 1, 'spruce_log', axis='x')
for x in range(0, W + 1, 2):   # консоли под выносом
    b.stairs(x, 4, -1, 'spruce_stairs', 'south', half='top'); b.stairs(x, 4, D + 1, 'spruce_stairs', 'north', half='top')

# второй этаж: фахверк, z -1..9
Z0, Z1 = -1, D + 1
for y in range(6, 9):
    for x in range(0, W + 1):
        for z in (Z0, Z1):
            b.set(x, y, z, 'calcite')
    for z in range(Z0, Z1 + 1):
        for x in (0, W):
            b.set(x, y, z, 'calcite')
for x in (0, 3, 7, W):
    for z in (Z0, Z1):
        b.pillar(x, z, 6, 8, 'stripped_spruce_log')
for z in (Z0, 2, 6, Z1):
    for x in (0, W):
        b.pillar(x, z, 6, 8, 'stripped_spruce_log')
for x in range(0, W + 1):          # верхняя обвязка
    b.set(x, 9, Z0, 'spruce_log', axis='x'); b.set(x, 9, Z1, 'spruce_log', axis='x')
for z in range(Z0, Z1 + 1):
    b.set(0, 9, z, 'spruce_log', axis='z'); b.set(W, 9, z, 'spruce_log', axis='z')
# раскосы в средних пролётах фасада (ступени как подкосы)
b.stairs(5, 6, Z1, 'spruce_stairs', 'east', half='top'); b.stairs(5, 6, Z0, 'spruce_stairs', 'west', half='top')

# крыша: конёк вдоль x, свес 1
b.gable_roof(-1, 10, Z0 - 1, W + 1, Z1 + 1, 'dark_oak_stairs', axis='x', fill='spruce_planks')
b.fill(0, 9, 0, W, 9, D, 'spruce_planks')       # потолок второго этажа (чердак)
# фронтоны из досок с окошком
for x in (0, W):
    b.set(x, 11, 4, 'spruce_trapdoor', facing='east' if x == 0 else 'west', half='bottom', open='true')
    b.set(x, 12, 4, 'glass_pane')

# окна первого этажа (юг и север), глубина 1, ставни
for x in (2, 8):
    b.window(x, 2, D, 1, 2, 'x', glass='glass_pane', sill='spruce_stairs', lintel=None, shutters='spruce_trapdoor', out='south')
    b.window(x, 2, 0, 1, 2, 'x', glass='glass_pane', sill='spruce_stairs', out='north')
b.window(0, 2, 4, 1, 2, 'z', glass='glass_pane', sill='spruce_stairs', out='west')
# окна второго этажа
for x in (2, 8):
    b.window(x, 7, Z1, 1, 1, 'x', glass='glass_pane', sill='spruce_trapdoor', out='south')
    b.window(x, 7, Z0, 1, 1, 'x', glass='glass_pane', out='north')
for x in (5,):
    b.window(x, 7, Z0, 1, 1, 'x', glass='glass_pane', out='north')

# вход: дверь в центре юга, навес и ступени
b.door(5, 1, D, 'spruce_door', facing='south')
b.set(4, 3, D + 1, 'lantern', hanging='false') if False else None
b.stairs(5, 0, D + 1, 'cobblestone_stairs', 'north')
b.stairs(4, 3, D + 1, 'spruce_stairs', 'west', half='top'); b.stairs(6, 3, D + 1, 'spruce_stairs', 'east', half='top')
b.set(4, 4, D + 2, 'spruce_slab', type='bottom'); b.set(5, 4, D + 2, 'spruce_slab', type='bottom'); b.set(6, 4, D + 2, 'spruce_slab', type='bottom')
b.set(4, 3, D + 2, 'lantern', hanging='true')

# труба на востоке (снаружи) с камином внутри
for y in range(0, 15):
    for z in (3, 4, 5):
        b.set(W + 1, y, z, 'bricks' if y > 9 else ('cobblestone' if z != 4 else 'stone_bricks'))
for y in range(1, 15):
    b.set(W + 1, y, 4, 'bricks' if y > 9 else 'stone_bricks')
b.set(W + 1, 15, 4, 'campfire', lit='true', signal_fire='false')
b.set(W + 1, 15, 3, 'brick_slab', type='bottom'); b.set(W + 1, 15, 5, 'brick_slab', type='bottom')
# камин в восточной стене
b.set(W, 1, 4, 'campfire', lit='true'); b.set(W, 2, 4, 'air'); b.set(W, 3, 4, 'stone_brick_stairs', facing='west', half='top')
b.set(W - 1, 1, 3, 'stone_brick_wall'); b.set(W - 1, 1, 5, 'stone_brick_wall')
b.set(W, 2, 3, 'stone_bricks'); b.set(W, 2, 5, 'stone_bricks')

# интерьер первого этажа: кухня и гостиная
b.set(1, 1, 1, 'crafting_table'); b.set(2, 1, 1, 'furnace', facing='south'); b.set(3, 1, 1, 'smoker', facing='south')
b.set(4, 1, 1, 'barrel', facing='up'); b.set(1, 1, 2, 'chest', facing='east', type='single')
F.place(b, 'table', 5, 1, 4, front='north', wood='spruce')
F.place(b, 'chair', 4, 1, 4, front='east', wood='spruce'); F.place(b, 'chair', 6, 1, 4, front='west', wood='spruce')
F.place(b, 'chair', 5, 1, 5, front='north', wood='spruce')
b.set(9, 1, 1, 'barrel', facing='up'); b.set(9, 2, 1, 'flower_pot')
b.set(8, 1, 7, 'barrel', facing='up'); b.set(9, 1, 7, 'composter')
for x in range(3, 8):
    for z in range(3, 7):
        if b.name_at(x, 1, z) is None:
            b.set(x, 1, z, 'brown_carpet') if (x, z) not in ((5, 4), (4, 4), (6, 4), (5, 5)) else None
b.set(5, 4, 2, 'chain', axis='y'); b.set(5, 3, 2, 'lantern', hanging='true')
b.set(2, 4, 6, 'chain', axis='y'); b.set(2, 3, 6, 'lantern', hanging='true')
b.set(8, 4, 3, 'lantern', hanging='true')
# лестница на второй этаж вдоль западной стены (z 7..3), подъём на 5
for i in range(5):
    b.stairs(1, 1 + i, 7 - i, 'spruce_stairs', 'north')
    for y in range(1, 1 + i):
        b.set(1, y, 7 - i, 'spruce_planks')
for z in (2, 3, 4, 5, 6, 7):
    b.set(1, 5, z, 'air')      # проём в перекрытии
for z in (2, 3, 4, 5, 6, 7):
    b.set(2, 6, z, 'spruce_fence')   # перила наверху
b.set(2, 6, 2, 'air')

# второй этаж: спальня
F.place(b, 'bed', 8, 6, 0, front='north', color='red')
b.set(9, 6, 0, 'barrel', facing='up'); b.set(9, 7, 0, 'lantern', hanging='false')
b.set(7, 6, 2, 'chest', facing='west', type='single')
F.place(b, 'bookcase', 9, 6, 7, front='west')
b.set(4, 6, 7, 'crafting_table'); b.set(5, 6, 7, 'spruce_stairs', facing='south', half='bottom')
b.set(6, 6, 7, 'barrel', facing='up'); b.set(6, 7, 7, 'candle', candles='3', lit='true')
for x in range(4, 9):
    for z in range(2, 6):
        if b.name_at(x, 6, z) is None:
            b.set(x, 6, z, 'green_carpet')
b.set(5, 8, 3, 'lantern', hanging='true')
b.set(3, 8, 7, 'lantern', hanging='true')
b.set(5, 10, 4, 'lantern', hanging='false')   # свет на чердаке

# участок: тропа, огород, цветы, кусты, забор
for z in range(D + 2, D + 7):
    for x in (4, 5, 6):
        b.set(x, 0, z, 'dirt_path' if x == 5 or z % 2 else 'coarse_dirt')
b.fill(-3, 0, 2, -2, 0, 7, 'farmland', moisture='7')
b.set(-3, 0, 1, 'water'); b.set(-2, 0, 1, 'water')
for z in range(2, 8):
    b.set(-3, 1, z, 'wheat', age='7'); b.set(-2, 1, z, 'carrots', age='7')
for x in range(-4, -1 + 1):
    b.set(x, 1, 0, 'spruce_fence'); b.set(x, 1, 8, 'spruce_fence')
for z in range(0, 9):
    b.set(-4, 1, z, 'spruce_fence')
b.set(-4, 1, 4, 'spruce_fence_gate', facing='east', open='false', in_wall='false', powered='false')
for x, z, f in ((2, 10, 'poppy'), (3, 10, 'dandelion'), (7, 10, 'cornflower'), (8, 10, 'poppy'), (12, 2, 'azure_bluet'), (13, 6, 'allium')):
    b.set(x, 1, z, f)
for x, z in ((1, 10), (9, 10), (12, 8), (-1, 10), (12, 0)):
    b.set(x, 1, z, 'azalea_leaves', persistent='true')
b.set(11, 1, 9, 'oak_leaves', persistent='true')
F.place(b, 'street_lamp', 7, 1, 13, front='north', wood='spruce')

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    print(b.save_all(os.path.join(out, 'small_medieval_house')))
