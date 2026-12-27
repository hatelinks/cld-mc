# Дом купца с внутренним двором (пустыня), 15x15, средний проект
# Кольцо комнат вокруг двора с фонтаном и пальмой, северный корпус в 2 этажа с куполом, плоские крыши-террасы с парапетом.
import os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('desert_courtyard_house', mode='vanilla')
N = 14                                  # x и z 0..14

# песок вокруг и пол
b.fill(-4, -1, -4, N + 4, -1, N + 6, 'sandstone')
b.fill(-4, 0, -4, N + 4, 0, N + 6, 'sand')
b.fill(0, 0, 0, N, 0, N, 'smooth_sandstone')

def wall_box(x1, z1, x2, z2, y1, y2):
    b.walls(x1, y1, z1, x2, y2, z2, 'smooth_sandstone')
    for x in range(x1, x2 + 1):            # цоколь из грубого песчаника
        for z in (z1, z2):
            b.set(x, y1, z, 'sandstone')
    for z in range(z1, z2 + 1):
        for x in (x1, x2):
            b.set(x, y1, z, 'sandstone')

# корпуса: север 2 этажа, остальные 1 этаж (внутри 3 воздуха)
wall_box(0, 0, N, 4, 1, 8)               # северный корпус
wall_box(0, 4, 3, N, 1, 4)               # западный
wall_box(11, 4, N, N, 1, 4)              # восточный
wall_box(3, 10, 11, N, 1, 4)             # южный
# угловые пилоны выше стен
for x, z in ((0, 0), (N, 0), (0, N), (N, N)):
    b.pillar(x, z, 1, 6 if z == N else 10, 'cut_sandstone')
# пояс из резного песчаника по верху первого этажа снаружи
for x in range(0, N + 1):
    b.set(x, 4, N, 'cut_sandstone')
for z in range(0, N + 1):
    b.set(0, 4, z, 'cut_sandstone'); b.set(N, 4, z, 'cut_sandstone')

# перекрытия и крыши
b.fill(1, 5, 1, N - 1, 5, 3, 'smooth_sandstone')       # пол второго этажа севера
b.fill(1, 9, 1, N - 1, 9, 3, 'smooth_sandstone')       # крыша севера
b.fill(0, 5, 4, 3, 5, N, 'smooth_sandstone'); b.fill(11, 5, 4, N, 5, N, 'smooth_sandstone'); b.fill(3, 5, 10, 11, 5, N, 'smooth_sandstone')
# парапеты с зубцами
def parapet(x1, z1, x2, z2, y):
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if x in (x1, x2) or z in (z1, z2):
                b.set(x, y, z, 'cut_sandstone')
                if (x + z) % 2 == 0:
                    b.set(x, y + 1, z, 'sandstone_wall')
parapet(0, 0, N, 4, 9)
for x in range(0, N + 1):          # парапет террас первого этажа по внешнему краю
    b.set(x, 6, N, 'cut_sandstone' if x % 2 else 'sandstone_wall')
for z in range(5, N + 1):
    b.set(0, 6, z, 'cut_sandstone' if z % 2 else 'sandstone_wall'); b.set(N, 6, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
# бортики террас у двора (плиты)
for x in range(4, 11):
    b.set(x, 6, 10, 'smooth_sandstone_slab', type='bottom')
for z in range(5, 10):
    b.set(3, 6, z, 'smooth_sandstone_slab', type='bottom'); b.set(11, 6, z, 'smooth_sandstone_slab', type='bottom')

# торчащие балки под крышей севера
for x in range(1, N, 2):
    b.set(x, 8, -1, 'stripped_jungle_log', axis='z')

# купол над северным корпусом: барабан и купол
b.cylinder(7, 10, 2, 2, 10, 'cut_sandstone')
b.dome(7, 11, 2, 2, 'smooth_sandstone')
b.set(7, 14, 2, 'lightning_rod', facing='up')
for x, z in ((5, 2), (9, 2), (7, 0), (7, 4)):
    b.set(x, 10, z, 'jungle_fence')          # окна барабана
# купол открыт в зал под ним: свод над комнатой, фонарь на цепи под вершиной
for x in range(6, 9):
    for z in range(1, 4):
        b.set(x, 9, z, 'air'); b.set(x, 10, z, 'air')
b.set(7, 12, 2, 'chain', axis='y'); b.set(7, 11, 2, 'lantern', hanging='true')

# вход: арка в южной стене
b.clear(6, 1, N, 8, 3, N)
b.set(6, 3, N, 'smooth_sandstone_stairs', facing='west', half='top')
b.set(8, 3, N, 'smooth_sandstone_stairs', facing='east', half='top')
b.door(7, 1, N, 'jungle_door', facing='south')
b.set(6, 1, N, 'smooth_sandstone'); b.set(8, 1, N, 'smooth_sandstone')
b.set(6, 2, N, 'smooth_sandstone'); b.set(8, 2, N, 'smooth_sandstone')
b.set(7, 3, N, 'chiseled_sandstone')
for x in (5, 9):
    b.pillar(x, N + 1, 1, 3, 'cut_sandstone'); b.set(x, 4, N + 1, 'cut_sandstone_slab', type='bottom')
    b.set(x, 3, N + 2, 'lantern', hanging='false') if False else None
b.fill(5, 4, N + 1, 9, 4, N + 1, 'cut_sandstone_slab', type='bottom')
b.set(7, 3, N + 1, 'lantern', hanging='true')
b.set(6, 4, N + 1, 'blue_terracotta'); b.set(8, 4, N + 1, 'blue_terracotta'); b.set(7, 4, N + 1, 'chiseled_sandstone')

# окна-щели с решёткой из джунглевого забора
for x in (2, 12):
    b.set(x, 2, N, 'jungle_fence'); b.set(x, 3, N, 'jungle_fence')
for z in (7, 12):
    for x in (0, N):
        b.set(x, 2, z, 'jungle_fence'); b.set(x, 3, z, 'jungle_fence')
for x in (3, 7, 11):
    b.set(x, 6, 0, 'jungle_fence'); b.set(x, 7, 0, 'jungle_fence'); b.set(x, 2, 0, 'jungle_fence')

# стены во двор: арки и двери
for x0 in (5, 8):          # аркада северного корпуса
    b.clear(x0, 1, 4, x0 + 1, 3, 4)
    b.set(x0, 3, 4, 'smooth_sandstone_stairs', facing='west', half='top'); b.set(x0 + 1, 3, 4, 'smooth_sandstone_stairs', facing='east', half='top')
b.clear(3, 1, 7, 3, 2, 7); b.door(3, 1, 7, 'jungle_door', facing='east')
b.clear(11, 1, 7, 11, 2, 7); b.door(11, 1, 7, 'jungle_door', facing='west')
b.clear(7, 1, 10, 7, 3, 10)
b.set(7, 3, 10, 'chiseled_sandstone')
for x in (5, 9):
    b.set(x, 2, 10, 'jungle_fence'); b.set(x, 3, 10, 'jungle_fence')

# двор: дорожка по краю, фонтан, пальма, горшки
b.fill(4, 0, 5, 10, 0, 9, 'cut_sandstone')
b.fill(6, 0, 6, 8, 0, 8, 'smooth_sandstone')
# чаша фонтана: бортик из гладкого песчаника, внутри источники воды, в центре колонна с водой наверху
for x in range(5, 10):
    for z in range(5, 10):
        if x in (5, 9) or z in (5, 9):
            b.set(x, 1, z, 'smooth_sandstone_slab', type='double')
        else:
            b.set(x, 1, z, 'water')
b.set(7, 1, 7, 'chiseled_sandstone'); b.set(7, 2, 7, 'chiseled_sandstone'); b.set(7, 3, 7, 'water')
for x, z in ((6, 6), (8, 6), (6, 8), (8, 8)):
    b.set(x, 0, z, 'blue_terracotta')
# пальма в углу двора
b.set(4, 0, 9, 'grass_block')   # пальма в углу двора, у края чаши
for y, dx in ((1, 0), (2, 0), (3, 0), (4, 1), (5, 1), (6, 1), (7, 1)):
    b.set(4 + dx, y, 9, 'jungle_log', axis='y')
top = (5, 8, 9)
for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
    for k in (1, 2, 3):
        b.set(top[0] + dx * k, top[1] - (1 if k == 3 else 0), top[2] + dz * k, 'jungle_leaves', persistent='true')
b.set(*top, 'jungle_leaves', persistent='true')
for x, z in ((10, 5), (4, 5), (10, 9), (4, 7)):
    b.set(x, 1, z, 'decorated_pot', facing='north')
b.set(7, 1, 5, 'potted_cactus') if False else None

# интерьер: север внизу гостиная, наверху спальня
for x in range(2, 13):
    for z in range(1, 4):
        b.set(x, 1, z, 'red_carpet' if (x + z) % 4 else 'orange_carpet')
F.place(b, 'coffee_table', 7, 1, 2, front='north', wood='jungle')
for x in (4, 10):
    b.set(x, 1, 1, 'jungle_stairs', facing='north'); b.set(x, 1, 3, 'jungle_stairs', facing='south')
b.set(1, 1, 1, 'decorated_pot', facing='east'); b.set(13, 1, 1, 'barrel', facing='up')
b.set(4, 4, 2, 'lantern', hanging='true'); b.set(10, 4, 2, 'lantern', hanging='true'); b.set(7, 4, 2, 'lantern', hanging='true')
# лестница наверх в северо-западном углу (лестница-стремянка)
for y in range(1, 6):
    b.set(1, y, 3, 'ladder', facing='north')
b.set(1, 5, 3, 'air'); b.set(1, 5, 3, 'ladder', facing='north')
F.place(b, 'bed', 12, 6, 1, front='north', color='blue')
b.set(13, 6, 3, 'chest', facing='west', type='single'); b.set(11, 6, 1, 'barrel', facing='up'); b.set(11, 7, 1, 'lantern', hanging='false')
for x in range(4, 10):
    b.set(x, 6, 2, 'blue_carpet')
b.set(5, 6, 1, 'jungle_stairs', facing='north'); b.set(6, 6, 1, 'jungle_trapdoor', facing='north', half='top', open='false')
b.set(4, 8, 2, 'lantern', hanging='true'); b.set(9, 8, 2, 'lantern', hanging='true'); b.set(2, 8, 2, 'lantern', hanging='true')
# запад: кухня
b.set(1, 1, 5, 'smoker', facing='east', lit='false'); b.set(1, 1, 6, 'furnace', facing='east'); b.set(1, 1, 8, 'barrel', facing='up')
b.set(1, 1, 9, 'decorated_pot', facing='east'); b.set(2, 1, 13, 'crafting_table'); b.set(1, 1, 13, 'barrel', facing='up')
b.set(1, 1, 11, 'water_cauldron', level='3'); b.set(2, 1, 9, 'composter')
b.set(2, 4, 6, 'lantern', hanging='true'); b.set(2, 4, 11, 'lantern', hanging='true')
# восток: кладовая и гостевая
F.place(b, 'crates', 12, 1, 5, front='west')
F.place(b, 'bed', 12, 1, 11, front='south', color='yellow')
b.set(13, 1, 13, 'chest', facing='west', type='single')
b.set(12, 4, 6, 'lantern', hanging='true'); b.set(12, 4, 11, 'lantern', hanging='true')
# юг: прихожая
b.set(4, 1, 13, 'jungle_stairs', facing='south'); b.set(10, 1, 13, 'jungle_stairs', facing='south')
b.set(4, 1, 11, 'decorated_pot', facing='north'); b.set(10, 1, 11, 'decorated_pot', facing='north')
b.set(7, 4, 12, 'lantern', hanging='true'); b.set(4, 4, 12, 'lantern', hanging='true'); b.set(10, 4, 12, 'lantern', hanging='true')

# навес из ткани на восточной террасе
for x, z in ((11, 5), (11, 9), (14, 5), (14, 9)):
    b.pillar(x, z, 6, 8, 'jungle_fence')
for x in range(11, 15):
    for z in range(5, 10):
        b.set(x, 9, z, 'white_wool' if z % 2 else 'red_wool')
b.set(12, 6, 7, 'red_carpet'); b.set(13, 6, 7, 'red_carpet'); b.set(12, 6, 6, 'decorated_pot', facing='north')
b.set(12, 8, 7, 'lantern', hanging='true')

# снаружи: кактусы, мёртвые кусты, пальма у входа
for x, z in ((-2, 2), (17, 10), (-3, 12)):
    b.set(x, 1, z, 'cactus')
for x, z in ((-1, 8), (16, 3), (3, 18), (12, 17)):
    b.set(x, 1, z, 'dead_bush')
for z in range(N + 1, N + 7):
    b.set(7, 0, z, 'smooth_sandstone'); b.set(6, 0, z, 'cut_sandstone'); b.set(8, 0, z, 'cut_sandstone')


# ---- глубина фасадов: пилястры через 4 блока, карниз под парапетом, ставни у окон, градиент у земли
WALLS = ('minecraft:smooth_sandstone', 'minecraft:sandstone', 'minecraft:cut_sandstone')
def facade(side):
    # side: (ось вдоль стены, координата стены, шаг наружу)
    for u in range(2, N - 1):
        if u % 4:
            continue
        if side == 'n': wx, wz, ox, oz, f = u, 0, u, -1, 'south'
        elif side == 's': wx, wz, ox, oz, f = u, N, u, N + 1, 'north'
        elif side == 'w': wx, wz, ox, oz, f = 0, u, -1, u, 'east'
        else: wx, wz, ox, oz, f = N, u, N + 1, u, 'west'
        top = 7 if side == 'n' or (side in ('w', 'e') and u <= 4) else 3
        if any(b.name_at(wx, y, wz) not in WALLS for y in range(1, top + 1)) or b.get(ox, 1, oz):
            continue
        for y in range(1, top + 1):
            b.set(ox, y, oz, 'cut_sandstone')
        b.stairs(ox, top + 1, oz, 'sandstone_stairs', f, half='top')
        b.stairs(ox, 0, oz, 'sandstone_stairs', f) if b.name_at(ox, 0, oz) == 'minecraft:sand' else None
for sd in 'nswe':
    facade(sd)
# карниз: перевёрнутые ступени по верху стен снаружи
for x in range(-1, N + 2):
    for z, f in ((-1, 'south'), (N + 1, 'north')):
        y = 8 if z == -1 else 5
        if not b.get(x, y, z):
            b.stairs(x, y, z, 'smooth_sandstone_stairs', f, half='top')
for z in range(0, N + 1):
    for x, f in ((-1, 'east'), (N + 1, 'west')):
        y = 8 if z <= 4 else 5
        if not b.get(x, y, z):
            b.stairs(x, y, z, 'smooth_sandstone_stairs', f, half='top')
# ставни у окон наружных стен
for (x, y, z), st in list(b.blocks.items()):
    if 'glass_pane' not in st:
        continue
    for (dx, dz, out) in ((0, -1, 'north'), (0, 1, 'south'), (-1, 0, 'west'), (1, 0, 'east')):
        if (out == 'north' and z == 0) or (out == 'south' and z == N) or (out == 'west' and x == 0) or (out == 'east' and x == N):
            for sx, sz in ((dz, dx), (-dz, -dx)):
                q = (x + dx + sx, y, z + dz + sz)
                if not b.get(*q) and b.name_at(x + sx, y, z + sz) in WALLS:
                    b.set(*q, 'jungle_trapdoor', facing=out, half='bottom', open='true', powered='false', waterlogged='false')
# износ у земли: песчаник и резной кластерами на нижних рядах
low = [c for c in b.cells(0, 1, 0, N, 2, N) if b.name_at(*c) == 'minecraft:smooth_sandstone' and (c[0] in (0, N) or c[2] in (0, N))]
b.gradient(low, ['sandstone', 'smooth_sandstone'], seed=3)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    print(b.save_all(os.path.join(out, 'desert_courtyard_house'))['png'])
