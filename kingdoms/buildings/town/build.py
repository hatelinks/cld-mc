# Городские здания cld_kingdoms: храм, часовня, арена и дом игрока для трёх народов.
# Запуск: build.py <temple|chapel|arena|house|harbor|camp|siege|treasury|truce|rebel1..4|tavern|graveyard> <mid|north|desert> [--mod]
# Осадный лагерь: шатёр воеводы, палатки, костры, требушет, таран под навесом, рогатки в сторону города.
# Лагерь разбойников: частокол кругом, шатёр вожака, палатки, костёр, вышка, клетка для пленных.
# Образцы. Храм срединных земель: приходская церковь XII-XIV веков (башня над входом, неф, апсида, контрфорсы).
# Храм севера: ставкирка (Боргунн, Урнес): ярусы крутых крыш, столбы-ставы, головы драконов на коньках.
# Храм пустыни: купольная мечеть с порталом-айваном и минаретом (Каир, Магриб).
# Арена: овальное ристалище с трибунами, у севера круг хольмганга за частоколом, у пустыни каменный цирк с навесами.
# Дом игрока: фахверк на каменном низе, сруб под крутой кровлей, глинобитный дом с плоской крышей.
# Вход у всех с севера (малые z), мод поворачивает здание входом к улице.
import os, sys, math
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', '..', 'skills', 'minecraft-master-builder', 'scripts'))
from mcb import Build
import furniture as F
import monument as M

KIND = next((a for a in sys.argv[1:] if a in ('temple', 'chapel', 'arena', 'house', 'harbor', 'camp', 'siege', 'treasury', 'truce', 'rebel1', 'rebel2', 'rebel3', 'rebel4', 'tavern', 'graveyard', 'milestone', 'shrine', 'post', 'farm', 'mill', 'sawmill', 'bridge', 'watermill', 'windmill', 'harborc')), 'temple')
NAT = next((a for a in sys.argv[1:] if a in ('mid', 'north', 'desert')), 'mid')
NAME = '%s_%s' % (KIND, NAT)
b = Build(NAME, mode='vanilla')
EMPTY = (None, 'minecraft:air')

# палитры народов
P = {
    'mid': dict(wall=[('cobblestone', 5), ('stone_bricks', 4), ('mossy_stone_bricks', 1), ('andesite', 1)], solid='stone_bricks',
                stair='stone_brick_stairs', slab='stone_brick_slab', fence='stone_brick_wall', log='oak_log', strip='stripped_oak_log',
                plank='spruce_planks', pstair='spruce_stairs', pslab='spruce_slab', wfence='spruce_fence', trap='spruce_trapdoor',
                door='spruce_door', roof='deepslate_tile_stairs', rslab='deepslate_tile_slab', rblock='deepslate_tiles',
                floor=[('polished_andesite', 3), ('stone_bricks', 2)], glass='light_blue_stained_glass_pane', wood='spruce',
                carpet='red_carpet', carpet2='white_carpet', chis='chiseled_stone_bricks', color='red', banner='red'),
    'north': dict(wall=[('spruce_planks', 6), ('dark_oak_planks', 2)], solid='cobbled_deepslate',
                  stair='cobbled_deepslate_stairs', slab='cobbled_deepslate_slab', fence='cobbled_deepslate_wall', log='spruce_log',
                  strip='stripped_spruce_log', plank='spruce_planks', pstair='spruce_stairs', pslab='spruce_slab', wfence='spruce_fence',
                  trap='spruce_trapdoor', door='spruce_door', roof='dark_oak_stairs', rslab='dark_oak_slab', rblock='dark_oak_planks',
                  floor=[('spruce_planks', 4), ('dark_oak_planks', 1)], glass='glass_pane', wood='spruce',
                  carpet='light_blue_carpet', carpet2='white_carpet', chis='chiseled_deepslate', color='light_blue', banner='light_blue'),
    'desert': dict(wall=[('sandstone', 6), ('smooth_sandstone', 3), ('cut_sandstone', 1)], solid='cut_sandstone',
                   stair='sandstone_stairs', slab='sandstone_slab', fence='sandstone_wall', log='acacia_log', strip='stripped_acacia_log',
                   plank='acacia_planks', pstair='acacia_stairs', pslab='acacia_slab', wfence='acacia_fence', trap='acacia_trapdoor',
                   door='acacia_door', roof='smooth_sandstone_stairs', rslab='smooth_sandstone_slab', rblock='smooth_sandstone',
                   floor=[('smooth_sandstone', 3), ('cut_sandstone', 2)], glass='orange_stained_glass_pane', wood='acacia',
                   carpet='orange_carpet', carpet2='yellow_carpet', chis='chiseled_sandstone', color='orange', banner='yellow'),
}[NAT]
SOFT = {'minecraft:grass_block', 'minecraft:coarse_dirt', 'minecraft:podzol', 'minecraft:dirt', 'minecraft:sand'}
TOP = 'sand' if NAT == 'desert' else 'grass_block'


def lot(w, d):
    # участок: два слоя грунта и верхний слой, открытые места при выгрузке в мод станут пустотой
    b.fill(0, -2, 0, w - 1, -1, d - 1, 'sand' if NAT == 'desert' else 'dirt')
    b.fill(0, 0, 0, w - 1, 0, d - 1, TOP)


def free(x, y, z):
    return b.name_at(x, y, z) in EMPTY


def walls(x1, z1, x2, z2, y1, y2, seed):
    for y in range(y1, y2 + 1):
        cells = [c for c in b.cells(x1, y, z1, x2, y, z2) if c[0] in (x1, x2) or c[2] in (z1, z2)]
        b.scatter(cells, P['wall'], seed=seed + y)


def posts(x1, z1, x2, z2, y1, y2, block, step=0):
    # угловые столбы и столбы через step
    pts = {(x1, z1), (x1, z2), (x2, z1), (x2, z2)}
    if step:
        for x in range(x1, x2 + 1, step):
            pts.add((x, z1)); pts.add((x, z2))
        for z in range(z1, z2 + 1, step):
            pts.add((x1, z)); pts.add((x2, z))
    for x, z in pts:
        b.pillar(x, z, y1, y2, block)


def plinth(x1, z1, x2, z2, skip=()):
    # цоколь ступенями наружу вокруг стен
    for x in range(x1, x2 + 1):
        for z, f in ((z1 - 1, 'south'), (z2 + 1, 'north')):
            if (x, z) not in skip and free(x, 1, z):
                b.stairs(x, 1, z, P['stair'], f)
    for z in range(z1, z2 + 1):
        for x, f in ((x1 - 1, 'east'), (x2 + 1, 'west')):
            if (x, z) not in skip and free(x, 1, z):
                b.stairs(x, 1, z, P['stair'], f)


def hang(x, y, z, n=1):
    # фонарь на цепи под блоком на высоте y+n
    for i in range(n):
        b.set(x, y + n - i - 1 + 1, z, 'chain', axis='y')
    b.set(x, y, z, 'lantern', hanging='true')


def lamp(x, z, y=1):
    b.set(x, y, z, P['wfence']); b.set(x, y + 1, z, P['wfence']); b.set(x, y + 2, z, 'lantern')


# ================= лагерь разбойников =================
def tent(x1, z1, x2, z2, wool, wool2, door_z):
    # двускатный шатёр вдоль z: скаты из шерсти, торцы закрыты, вход с торца door_z
    w = x2 - x1 + 1
    h = (w + 1) // 2
    for i in range(h):
        y = 1 + i
        for z in range(z1, z2 + 1):
            b.set(x1 + i, y, z, wool if (z + i) % 3 else wool2)
            b.set(x2 - i, y, z, wool if (z + i) % 3 else wool2)
        for x in range(x1 + i + 1, x2 - i):
            for z in (z1, z2):
                b.set(x, y, z, wool2 if i == h - 2 else wool)
    mx = (x1 + x2) // 2
    # вход: проём в торце и откинутый полог
    b.set(mx, 1, door_z, 'air'); b.set(mx, 2, door_z, 'air')
    # конёк из жердей с выносом
    for z in range(z1 - 1, z2 + 2):
        b.set(mx, h + 1, z, P['wfence'])
    return mx, h


def camp():
    W, D = 21, 21
    lot(W, D)
    CX, CZ, R = 10, 10, 9
    # утоптанная земля внутри
    inner = [c for c in b.cells(1, 0, 1, W - 2, 0, D - 2) if (c[0] - CX) ** 2 + (c[2] - CZ) ** 2 <= (R - 1) ** 2]
    b.scatter(inner, [('coarse_dirt', 5), ('dirt_path' if NAT != 'desert' else 'sand', 2), (TOP, 2), ('gravel', 1)], seed=41)
    # частокол: кольцо брёвен разной высоты, ворота с севера
    ring = set()
    for a in range(720):
        x = CX + int(round(math.cos(a * math.pi / 360) * R)); z = CZ + int(round(math.sin(a * math.pi / 360) * R))
        ring.add((x, z))
    for (x, z) in sorted(ring):
        if z <= CZ - R + 1 and abs(x - CX) <= 1:
            continue
        k = (x * 7 + z * 13) % 5
        top = 3 + k % 2
        b.fill(x, -1, z, x, 0, z, P['log'], axis='y')
        # брёвна вперемешку: кора, тёсаные, тёмные снизу от сырости
        b.pillar(x, z, 1, top, P['strip'] if k == 2 else P['log'], axis='y')
        if k == 4:
            b.set(x, 1, z, 'mossy_cobblestone' if NAT != 'desert' else 'cut_sandstone')
        # заострённый верх: кол, плита или ступень наружу
        dx, dz = x - CX, z - CZ
        out = ('east' if dx > 0 else 'west') if abs(dx) >= abs(dz) else ('south' if dz > 0 else 'north')
        inn = {'east': 'west', 'west': 'east', 'south': 'north', 'north': 'south'}[out]
        if k in (0, 3):
            b.set(x, top + 1, z, P['wfence'])
        elif k == 1:
            b.stairs(x, top + 1, z, P['pstair'], inn)
        else:
            b.set(x, top + 1, z, P['pslab'])
        # снаружи подпорки и щиты из люков
        ox, oz = x + (1 if out == 'east' else -1 if out == 'west' else 0), z + (1 if out == 'south' else -1 if out == 'north' else 0)
        if (ox, oz) not in ring and 0 <= ox < W and 0 <= oz < D:
            if k == 0:
                b.stairs(ox, 1, oz, P['pstair'], inn)
            elif k == 3:
                b.set(ox, 2, oz, P['trap'], facing=out, half='bottom', open='true')
            elif k == 1 and (x + z) % 2 == 0:
                b.set(ox, 1, oz, P['wfence'])
    # ворота: два высоких столба, перекладина, фонарь и череп на колу
    GZ = CZ - R
    for gx in (CX - 2, CX + 2):
        b.fill(gx, -1, GZ, gx, 0, GZ, P['log'], axis='y')
        b.pillar(gx, GZ, 1, 5, P['strip'], axis='y')
    for x in range(CX - 2, CX + 3):
        b.set(x, 6, GZ, P['log'], axis='x')
    b.set(CX, 5, GZ, 'lantern', hanging='true')
    b.set(CX - 2, 7, GZ, 'skeleton_skull', rotation='8'); b.set(CX + 2, 7, GZ, 'skeleton_skull', rotation='8')
    for x in range(CX - 1, CX + 2):
        b.set(x, 0, GZ, 'coarse_dirt'); b.set(x, 0, GZ + 1, 'coarse_dirt')
    # шатёр вожака у южной стены, вход на север к костру
    wool = {'mid': 'red_wool', 'north': 'gray_wool', 'desert': 'brown_wool'}[NAT]
    wool2 = {'mid': 'black_wool', 'north': 'black_wool', 'desert': 'orange_wool'}[NAT]
    mx, h = tent(7, 12, 13, 17, wool, wool2, 12)
    b.fill(8, 0, 13, 12, 0, 16, P['plank'])
    b.set(8, 1, 14, P['carpet'].replace('carpet', 'carpet')); b.set(9, 1, 14, P['carpet']); b.set(10, 1, 14, 'black_carpet'); b.set(11, 1, 14, P['carpet'])
    b.set(10, 1, 13, P['carpet'])
    b.bed(11, 1, 16, 'red_bed', 'east')
    b.set(8, 1, 16, 'chest', facing='north')
    b.set(9, 1, 16, 'barrel', facing='up')
    b.set(8, 1, 15, 'crafting_table')
    b.set(10, 3, 15, 'lantern', hanging='true')
    b.set(12, 1, 13, 'barrel', facing='up')
    # палатки шайки по бокам
    for (x1, z1, face) in ((2, 8, 'east'), (16, 8, 'west')):
        tent(x1, z1, x1 + 2, z1 + 3, 'white_wool' if NAT != 'north' else 'light_gray_wool', wool2, z1)
        b.bed(x1 + 1, 1, z1 + 2, 'brown_bed' if NAT != 'north' else 'gray_bed', 'north')
        b.set(x1 + 1, 0, z1 + 1, P['plank']); b.set(x1 + 1, 0, z1 + 2, P['plank']); b.set(x1 + 1, 0, z1 + 3, P['plank'])
    # костёр в середине: камни, котёл, брёвна вместо лавок
    b.set(CX, 0, CZ - 1, 'cobblestone')
    b.set(CX, 1, CZ - 1, 'campfire', lit='true')
    for (dx, dz) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        b.set(CX + dx, 0, CZ - 1 + dz, 'cobblestone' if (dx + dz) else 'mossy_cobblestone')
    b.set(CX - 2, 1, CZ - 1, P['log'], axis='z'); b.set(CX - 2, 1, CZ - 2, P['log'], axis='z')
    b.set(CX + 2, 1, CZ - 1, P['log'], axis='z'); b.set(CX + 2, 1, CZ, P['log'], axis='z')
    b.set(CX - 1, 1, CZ - 3, P['pslab']); b.set(CX, 1, CZ - 3, P['pslab'])
    b.set(CX + 1, 1, CZ + 1, 'cauldron')
    # вышка у ворот: помост на четырёх столбах с лестницей
    TX, TZ = 14, 3
    for (x, z) in ((TX, TZ), (TX + 2, TZ), (TX, TZ + 2), (TX + 2, TZ + 2)):
        b.fill(x, -1, z, x, 0, z, P['log'], axis='y')
        b.pillar(x, z, 1, 5, P['log'], axis='y')
        b.set(x, 6, z, P['wfence']); b.set(x, 7, z, P['wfence'])
    b.fill(TX, 5, TZ, TX + 2, 5, TZ + 2, P['plank'])
    for (x, z) in ((TX, TZ), (TX + 2, TZ), (TX, TZ + 2), (TX + 2, TZ + 2)):
        b.set(x, 5, z, P['log'], axis='y')
    for x in range(TX, TX + 3):
        if free(x, 6, TZ): b.set(x, 6, TZ, P['wfence'])
        if free(x, 6, TZ + 2): b.set(x, 6, TZ + 2, P['wfence'])
    b.set(TX + 2, 6, TZ + 1, P['wfence'])
    b.fill(TX, 8, TZ, TX + 2, 8, TZ + 2, P['pslab'])
    b.set(TX + 1, 7, TZ + 1, 'lantern', hanging='true')
    # лестница с запада: к столбу помоста, проём в настиле
    b.set(TX - 1, 5, TZ + 1, P['plank'])
    for y in range(1, 6):
        b.set(TX - 1, y, TZ + 2, 'ladder', facing='west')
    b.set(TX - 1, 5, TZ + 1, 'air')
    # клетка для пленных: решётки под дощатой крышей
    KX, KZ = 4, 4
    for y in range(1, 4):
        for c in b.cells(KX, y, KZ, KX + 2, y, KZ + 2):
            if c[0] in (KX, KX + 2) or c[2] in (KZ, KZ + 2):
                b.set(*c, 'iron_bars')
    b.fill(KX, 4, KZ, KX + 2, 4, KZ + 2, P['pslab'])
    b.fill(KX, 0, KZ, KX + 2, 0, KZ + 2, 'cobblestone')
    b.set(KX + 1, 1, KZ + 1, 'hay_block', axis='y')
    b.set(KX + 2, 1, KZ + 1, 'iron_door', facing='west', half='lower', hinge='left', open='false', powered='false')
    b.set(KX + 2, 2, KZ + 1, 'iron_door', facing='west', half='upper', hinge='left', open='false', powered='false')
    # добыча и хозяйство: бочки, сундук, тюки, точило, мишень
    b.set(15, 1, 14, 'barrel', facing='up'); b.set(16, 1, 14, 'barrel', facing='up'); b.set(15, 2, 14, 'barrel', facing='east')
    b.set(16, 1, 13, 'chest', facing='west')
    b.set(15, 1, 15, 'hay_block', axis='x'); b.set(14, 1, 15, 'hay_block', axis='z')
    b.set(4, 1, 13, 'grindstone', face='floor', facing='east')
    b.set(3, 1, 14, 'smithing_table'); b.set(4, 1, 15, 'anvil', facing='north')
    b.set(5, 1, 14, 'target'); b.set(5, 2, 14, 'hay_block', axis='y'); b.set(5, 3, 14, 'carved_pumpkin', facing='east')
    # фонари на кольях
    for (x, z) in ((6, 6), (14, 7), (6, 11), (14, 12), (10, 5)):
        lamp(x, z)
    # знамя шайки у шатра
    b.pillar(6, 12, 1, 4, P['wfence'])
    b.set(6, 5, 12, 'black_banner', rotation='0')
    return W, D


# ================= осадный лагерь =================
def siege():
    W, D = 27, 23
    lot(W, D)
    wool = {'mid': 'red_wool', 'north': 'light_blue_wool', 'desert': 'yellow_wool'}[NAT]
    wool2 = {'mid': 'white_wool', 'north': 'white_wool', 'desert': 'orange_wool'}[NAT]
    plain = 'white_wool' if NAT != 'north' else 'light_gray_wool'
    # утоптанная земля с тропами между шатрами
    b.scatter(list(b.cells(2, 0, 4, W - 3, 0, D - 3)), [('coarse_dirt', 4), (TOP, 4), ('dirt_path' if NAT != 'desert' else 'sand', 2), ('gravel', 1)], seed=57)
    # рогатки в сторону города (север): наклонные колья через один
    for x in range(1, W - 1):
        if x in (12, 13, 14):
            continue
        k = (x * 5) % 4
        if k == 0:
            b.set(x, 1, 1, P['log'], axis='x')
        elif k == 1:
            b.set(x, 1, 1, P['wfence']); b.set(x, 2, 1, P['wfence'])
        elif k == 2:
            b.stairs(x, 1, 1, P['pstair'], 'south'); b.set(x, 1, 0, P['wfence'])
        else:
            b.set(x, 1, 1, P['strip'], axis='x'); b.set(x, 2, 1, P['wfence'])
    # щиты для стрелков перед рогатками
    for x in (4, 9, 17, 22):
        b.set(x, 1, 3, P['wfence']); b.set(x, 2, 3, P['trap'], facing='north', half='bottom', open='true')
        b.set(x + 1, 1, 3, P['wfence']); b.set(x + 1, 2, 3, P['trap'], facing='north', half='bottom', open='true')
    # шатёр воеводы в середине у южного края, вход на север
    mx, h = tent(10, 14, 16, 20, wool, wool2, 14)
    b.fill(11, 0, 15, 15, 0, 19, P['plank'])
    for x in range(11, 16):
        b.set(x, 1, 16, P['carpet'] if x != 13 else P['carpet2'])
    # стол с картой, сундук казны похода, постель, стойка
    b.set(13, 1, 18, P['wfence']); b.set(13, 2, 18, 'brown_carpet')
    b.set(12, 1, 18, P['pstair'], facing='east', half='bottom', shape='straight')
    b.set(14, 1, 18, P['pstair'], facing='west', half='bottom', shape='straight')
    b.set(11, 1, 19, 'chest', facing='north'); b.set(15, 1, 19, 'barrel', facing='up')
    b.bed(15, 1, 17, P['color'] + '_bed', 'south')
    b.set(11, 1, 17, 'cartography_table')
    b.set(13, 3, 17, 'lantern', hanging='true')
    b.set(13, 3, 19, 'lantern', hanging='true')
    # знамёна державы у входа
    for x in (11, 15):
        b.pillar(x, 13, 1, 3, P['wfence'])
        b.set(x, 4, 13, P['banner'] + '_banner', rotation='8')
    # палатки бойцов по бокам, входы к середине
    for (x1, z1) in ((2, 6), (2, 12), (22, 6), (22, 12)):
        tent(x1, z1, x1 + 2, z1 + 3, plain, wool, z1)
        b.bed(x1 + 1, 1, z1 + 2, 'white_bed' if NAT != 'north' else 'gray_bed', 'north')
        for z in range(z1 + 1, z1 + 4):
            b.set(x1 + 1, 0, z, P['plank'])
    # два костра с брёвнами и котлом
    for (cx, cz) in ((7, 9), (19, 9)):
        b.set(cx, 0, cz, 'cobblestone')
        b.set(cx, 1, cz, 'campfire', lit='true')
        for (dx, dz) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            b.set(cx + dx, 0, cz + dz, 'cobblestone' if (dx + dz) else 'gravel')
        b.set(cx - 2, 1, cz, P['log'], axis='z'); b.set(cx + 2, 1, cz, P['log'], axis='z')
        b.set(cx, 1, cz + 2, P['pslab'])
    b.set(8, 1, 11, 'cauldron'); b.set(18, 1, 11, 'barrel', facing='up')
    # требушет слева от прохода: рама из брёвен, ось, длинный рычаг с противовесом, праща
    TX, TZ = 9, 5
    for dx in (0, 2):
        b.set(TX + dx, 1, TZ - 1, P['log'], axis='z'); b.set(TX + dx, 1, TZ, P['log'], axis='z'); b.set(TX + dx, 1, TZ + 1, P['log'], axis='z')
        b.pillar(TX + dx, TZ, 2, 4, P['strip'], axis='y')
        b.stairs(TX + dx, 2, TZ - 1, P['pstair'], 'south'); b.stairs(TX + dx, 2, TZ + 1, P['pstair'], 'north')
    b.set(TX + 1, 4, TZ, P['log'], axis='x')
    # рычаг: короткое плечо с грузом на север, длинное на юг и вверх
    b.set(TX + 1, 4, TZ - 1, P['strip'], axis='z')
    b.set(TX + 1, 3, TZ - 1, 'chain', axis='y'); b.set(TX + 1, 2, TZ - 1, 'cobbled_deepslate' if NAT != 'desert' else 'cut_sandstone')
    b.set(TX + 1, 5, TZ + 1, P['strip'], axis='z'); b.set(TX + 1, 5, TZ, P['pslab'])
    b.set(TX + 1, 6, TZ + 2, P['strip'], axis='z'); b.set(TX + 1, 6, TZ + 1, P['pslab'])
    b.set(TX + 1, 7, TZ + 3, P['wfence']); b.set(TX + 1, 6, TZ + 3, 'chain', axis='y')
    # ядра кучей рядом
    b.set(TX - 2, 1, TZ, 'cobblestone'); b.set(TX - 2, 1, TZ + 1, 'mossy_cobblestone' if NAT != 'desert' else 'cut_sandstone'); b.set(TX - 2, 2, TZ, 'stone_button', face='floor', facing='north')
    # таран справа от прохода: навес на столбах, бревно на цепях, колёса
    RX, RZ = 16, 4
    for (x, z) in ((RX, RZ), (RX + 2, RZ), (RX, RZ + 3), (RX + 2, RZ + 3)):
        b.pillar(x, z, 1, 3, P['wfence'])
    for z in range(RZ - 1, RZ + 5):
        b.stairs(RX, 4, z, P['pstair'], 'east'); b.stairs(RX + 2, 4, z, P['pstair'], 'west'); b.set(RX + 1, 5, z, P['pslab'])
        if RZ <= z <= RZ + 3:
            b.set(RX + 1, 4, z, 'chain' if z in (RZ, RZ + 3) else 'air', axis='y') if z in (RZ, RZ + 3) else None
    for z in range(RZ - 1, RZ + 5):
        b.set(RX + 1, 3, z, P['log'], axis='z')
    b.set(RX + 1, 3, RZ - 2, 'iron_block' if NAT != 'desert' else 'cut_copper')
    for z in (RZ, RZ + 3):
        b.set(RX - 1, 1, z, P['trap'], facing='west', half='bottom', open='true'); b.set(RX + 3, 1, z, P['trap'], facing='east', half='bottom', open='true')
    # обоз: телега с тюками, бочки, сено
    b.fill(20, 1, 17, 23, 1, 18, P['pslab'], type='top')
    b.set(20, 1, 16, P['trap'], facing='north', half='bottom', open='true'); b.set(23, 1, 19, P['trap'], facing='south', half='bottom', open='true')
    b.set(21, 2, 17, 'hay_block', axis='x'); b.set(22, 2, 17, 'barrel', facing='up'); b.set(22, 2, 18, 'hay_block', axis='z'); b.set(21, 2, 18, wool2)
    b.set(19, 1, 17, P['wfence']); b.set(18, 1, 17, P['wfence'])
    b.set(24, 1, 16, 'barrel', facing='up'); b.set(24, 1, 17, 'barrel', facing='up'); b.set(24, 2, 16, 'barrel', facing='west')
    # оружейная стойка и точило у шатра
    b.set(5, 1, 17, 'grindstone', face='floor', facing='east'); b.set(4, 1, 18, 'smithing_table'); b.set(6, 1, 19, 'anvil', facing='north')
    b.set(4, 1, 16, P['wfence']); b.set(5, 1, 16, P['wfence']); b.set(6, 1, 16, P['wfence'])
    b.set(7, 1, 18, 'target'); b.set(7, 2, 18, 'hay_block', axis='y')
    # фонари на кольях вдоль прохода и по углам
    for (x, z) in ((12, 3), (14, 3), (12, 11), (14, 11), (3, 4), (23, 4), (3, 20), (23, 21), (8, 14), (18, 14)):
        lamp(x, z)
    return W, D


# ================= храм =================
def temple():
    W, D = 17, 27
    lot(W, D)
    HX1, HZ1, HX2, HZ2 = 3, 7, 13, 24
    TX1, TZ1, TX2, TZ2 = 5, 1, 11, 7
    WH = {'mid': 7, 'north': 6, 'desert': 8}[NAT]
    MX = 8
    # фундамент и пол
    b.fill(HX1, -1, HZ1, HX2, 0, HZ2, P['solid'])
    b.fill(TX1, -1, TZ1, TX2, 0, TZ2, P['solid'])
    b.fill(5, -1, 25, 11, 0, 26, P['solid'])
    b.scatter(b.cells(HX1 + 1, 0, HZ1 + 1, HX2 - 1, 0, HZ2 - 1), P['floor'], seed=4)
    b.scatter(b.cells(TX1 + 1, 0, TZ1 + 1, TX2 - 1, 0, TZ2 - 1), P['floor'], seed=5)
    # стены зала
    walls(HX1, HZ1, HX2, HZ2, 1, WH, 20)
    if NAT == 'north':
        b.fill(HX1, 1, HZ1, HX2, 1, HZ1, P['solid']); b.fill(HX1, 1, HZ2, HX2, 1, HZ2, P['solid'])
        b.fill(HX1, 1, HZ1, HX1, 1, HZ2, P['solid']); b.fill(HX2, 1, HZ1, HX2, 1, HZ2, P['solid'])
        posts(HX1, HZ1, HX2, HZ2, 1, WH, P['log'])
        for z in range(HZ1 + 4, HZ2, 4):
            b.pillar(HX1, z, 1, WH, P['log']); b.pillar(HX2, z, 1, WH, P['log'])
    else:
        posts(HX1, HZ1, HX2, HZ2, 1, WH, P['solid'])
    # апсида или михраб
    walls(5, 24, 11, 26, 1, 5, 40)
    b.fill(6, 1, 24, 10, 4, 25, 'air')
    b.scatter(b.cells(6, 0, 24, 10, 0, 25), P['floor'], seed=6)
    for x in range(5, 12):
        b.stairs(x, 6, 26, P['roof'], 'north')
        b.set(x, 6, 25, P['rblock'])
    b.set(5, 6, 26, P['rslab'], type='bottom'); b.set(11, 6, 26, P['rslab'], type='bottom')
    b.fill(6, 5, 24, 10, 5, 24, P['solid'])
    M.lancet(b, 8, 2, 26, 'x', 1, 2, glass='yellow_stained_glass_pane' if NAT != 'north' else 'glass_pane', out='south')
    for x in (6, 10):
        b.set(x, 3, 26, P['glass'])
    # окна зала
    for z in (11, 15, 19):
        for x, out in ((HX1, 'west'), (HX2, 'east')):
            if NAT == 'north':
                b.set(x, 3, z - 1, P['glass']); b.set(x, 4, z - 1, P['glass'])
                dx = -1 if out == 'west' else 1
                b.set(x + dx, 3, z - 2, P['trap'], facing=out, half='bottom', open='true')
                b.set(x + dx, 3, z, P['trap'], facing=out, half='bottom', open='true')
            else:
                M.lancet(b, x, 3, z, 'z', 1, 3, glass=P['glass'], out=out, kind='pointed')
                dx = -1 if out == 'west' else 1
                b.stairs(x + dx, 2, z, P['stair'], 'east' if out == 'west' else 'west', half='top')
    # контрфорсы и цоколь
    for z in (9, 13, 17, 21):
        for x, f in ((HX1 - 1, 'east'), (HX2 + 1, 'west')):
            if NAT == 'mid':
                b.pillar(x, z, 0, 4, 'stone_bricks'); b.stairs(x, 5, z, 'stone_brick_stairs', f)
                b.set(x, -1, z, 'stone_bricks')
            elif NAT == 'desert':
                b.pillar(x, z, 0, WH - 1, 'cut_sandstone'); b.stairs(x, WH, z, 'sandstone_stairs', f); b.set(x, -1, z, 'cut_sandstone')
            else:
                b.pillar(x, z, 0, 3, P['log']); b.stairs(x, 4, z, 'spruce_stairs', f); b.set(x, -1, z, P['solid'])
    plinth(HX1, HZ1, HX2, HZ2)
    # кровля зала
    if NAT == 'desert':
        b.fill(HX1, WH + 1, HZ1, HX2, WH + 1, HZ2, 'smooth_sandstone')
        for x in range(HX1, HX2 + 1):
            for z in (HZ1, HZ2):
                b.set(x, WH + 2, z, 'cut_sandstone' if x % 2 else 'sandstone_wall')
        for z in range(HZ1, HZ2 + 1):
            for x in (HX1, HX2):
                b.set(x, WH + 2, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
        for z in range(HZ1, HZ2 + 1):
            for x, f in ((HX1 - 1, 'east'), (HX2 + 1, 'west')):
                if free(x, WH + 1, z):
                    b.stairs(x, WH + 1, z, 'sandstone_stairs', f, half='top')
        for x in range(HX1, HX2 + 1):
            if free(x, WH + 1, HZ2 + 1) and x not in range(5, 12):
                b.stairs(x, WH + 1, HZ2 + 1, 'sandstone_stairs', 'north', half='top')
        # купол над серединой зала, изнутри открыт
        b.dome(MX, WH + 2, 16, 4, 'oxidized_cut_copper')
        b.cylinder(MX, WH + 2, 16, 4, WH + 2, 'chiseled_sandstone')
        for x in range(MX - 3, MX + 4):
            for z in range(13, 20):
                if math.hypot(x - MX, z - 16) <= 3.3:
                    b.set(x, WH + 1, z, 'air')
        b.set(MX, WH + 7, 16, 'gold_block'); b.set(MX, WH + 8, 16, 'lightning_rod', facing='up')
        for x, z in ((HX1, HZ1), (HX2, HZ1), (HX1, HZ2), (HX2, HZ2)):
            b.set(x, WH + 2, z, 'cut_sandstone'); b.set(x, WH + 3, z, 'sandstone_wall'); b.set(x, WH + 4, z, 'lantern')
    elif NAT == 'mid':
        b.gable_roof(HX1 - 1, WH + 1, HZ1, HX2 + 1, HZ2, P['roof'], axis='z', fill='stone_bricks')
        for x in range(HX1 + 1, HX2):
            for y in range(WH + 1, WH + 8):
                for z in (HZ1, HZ2):
                    if abs(x - MX) < (WH + 7 - y) and (free(x, y, z) or b.name_at(x, y, z) == 'minecraft:stone_bricks'):
                        b.set(x, y, z, ('cobblestone', 'stone_bricks', 'andesite', 'cobblestone', 'mossy_stone_bricks')[(x * 3 + y * 5 + z) % 5])
        b.set(MX, WH + 4, HZ2, 'yellow_stained_glass_pane')
        b.set(MX, WH + 8, HZ2, 'stone_brick_wall'); b.set(MX, WH + 9, HZ2, 'lightning_rod', facing='up')
    else:
        # нижний ярус кровли и поднятый средний неф со своей крышей
        b.gable_roof(HX1 - 1, WH + 1, HZ1, HX2 + 1, HZ2, P['roof'], axis='z', fill='spruce_planks')
        for x in range(HX1 + 1, HX2):
            for y in range(WH + 1, WH + 8):
                for z in (HZ1, HZ2):
                    if free(x, y, z) and abs(x - MX) < (WH + 7 - y):
                        b.set(x, y, z, 'spruce_planks')
        CX1, CX2 = MX - 3, MX + 3
        for z in range(HZ1 + 2, HZ2 - 1):
            for x in (CX1, CX2):
                for y in range(WH + 4, WH + 8):
                    b.set(x, y, z, 'spruce_planks' if (z - HZ1) % 3 else P['log'])
                if (z - HZ1) % 3 == 1:
                    b.set(x, WH + 6, z, 'glass_pane')
        for x in range(CX1, CX2 + 1):
            for z in (HZ1 + 2, HZ2 - 2):
                for y in range(WH + 4, WH + 11):
                    if abs(x - MX) <= max(0, WH + 11 - y) and (free(x, y, z) or y > WH + 6):
                        b.set(x, y, z, 'spruce_planks')
        b.gable_roof(CX1 - 1, WH + 8, HZ1 + 1, CX2 + 1, HZ2 - 1, P['roof'], axis='z')
        # головы драконов на коньках
        for z, f in ((HZ1 + 1, 'south'), (HZ2 - 1, 'north')):
            b.stairs(MX, WH + 13, z, 'dark_oak_stairs', f, half='top')
            b.set(MX, WH + 12, z, 'dark_oak_fence') if free(MX, WH + 12, z) else None
    # башня над входом, портал или минарет
    walls(TX1, TZ1, TX2, TZ2, 1, WH, 60)
    b.fill(TX1 + 1, 1, TZ1 + 1, TX2 - 1, WH, TZ2 - 1, 'air')
    posts(TX1, TZ1, TX2, TZ2, 1, WH, P['log'] if NAT == 'north' else P['solid'])
    plinth(TX1, TZ1, TX2, TZ2, skip={(MX, 0), (MX - 1, 0), (MX + 1, 0)})
    # проход из притвора в зал
    M.opening(b, MX - 1, 1, TZ2, 'x', 3, 3, kind='pointed' if NAT != 'north' else 'round', out='north')
    # вход
    b.set(MX, 1, TZ1, 'air'); b.set(MX, 2, TZ1, 'air')
    b.door(MX, 1, TZ1, P['door'], 'north')
    b.set(MX, 3, TZ1, P['chis'])
    b.stairs(MX, 0, 0, P['stair'], 'south') if False else None
    for x in (MX - 1, MX + 1):
        b.set(x, 0, 0, P['solid']); b.set(x, 1, 0, P['fence']); b.set(x, 2, 0, 'lantern')
    b.set(MX, 0, 0, P['solid'])
    b.stairs(MX - 1, 3, 0, P['pstair'], 'west', half='top'); b.stairs(MX + 1, 3, 0, P['pstair'], 'east', half='top')
    b.set(MX, 3, 0, P['pslab'], type='top')
    if NAT == 'mid':
        TH = 17
        walls(TX1, TZ1, TX2, TZ2, WH + 1, TH, 70)
        b.fill(TX1 + 1, WH + 1, TZ1 + 1, TX2 - 1, TH, TZ2 - 1, 'air')
        posts(TX1, TZ1, TX2, TZ2, WH + 1, TH, 'stone_bricks')
        # перекрытия: звонница над притвором
        b.fill(TX1 + 1, 6, TZ1 + 1, TX2 - 1, 6, TZ2 - 1, 'spruce_planks')
        b.fill(TX1 + 1, 12, TZ1 + 1, TX2 - 1, 12, TZ2 - 1, 'spruce_planks')
        b.fill(TX1 + 1, TH, TZ1 + 1, TX2 - 1, TH, TZ2 - 1, 'spruce_planks')
        for y in range(1, 13):
            b.set(TX2 - 1, y, TZ1 + 1, 'ladder', facing='west')
        # проёмы звонницы и колокол
        for (x, z, ax, out) in ((MX - 1, TZ1, 'x', 'north'), (MX - 1, TZ2, 'x', 'south'), (TX1, 3, 'z', 'west'), (TX2, 3, 'z', 'east')):
            M.opening(b, x, 13, z, ax, 3, 2, kind='pointed', out=out)
            for i in range(3):
                px, pz = (x + i, z) if ax == 'x' else (x, z + i)
                b.set(px, 13, pz, 'stone_brick_wall')
        b.set(MX, 16, 4, 'bell', attachment='ceiling', facing='north')
        for (x, z, ax, out) in ((MX, TZ1, 'x', 'north'), (TX1, 4, 'z', 'west'), (TX2, 4, 'z', 'east')):
            b.set(x, 9, z, P['glass']); b.set(x, 8, z, P['glass'])
        # пояс и шпиль
        for x in range(TX1 - 1, TX2 + 2):
            for z in (TZ1 - 1, TZ2 + 1):
                b.stairs(x, TH, z, 'stone_brick_stairs', 'south' if z < TZ1 else 'north', half='top')
        for z in range(TZ1, TZ2 + 1):
            b.stairs(TX1 - 1, TH, z, 'stone_brick_stairs', 'east', half='top'); b.stairs(TX2 + 1, TH, z, 'stone_brick_stairs', 'west', half='top')
        M.spire(b, MX, 4, TH + 1, 4, 10, block='deepslate_tiles', octagon=False, hollow=False)
        for c in b.cells(TX1 - 1, TH + 1, TZ1 - 1, TX2 + 1, TH + 11, TZ2 + 1):
            if b.name_at(*c) == 'minecraft:deepslate_tiles' and (c[0] * 7 + c[1] * 3 + c[2] * 5) % 4 == 0:
                b.set(*c, 'cracked_deepslate_tiles' if (c[0] + c[2]) % 2 else 'deepslate_bricks')
        for x, z in ((TX1 - 1, TZ1 - 1), (TX2 + 1, TZ1 - 1), (TX1 - 1, TZ2 + 1), (TX2 + 1, TZ2 + 1)):
            b.set(x, TH, z, 'stone_bricks'); b.set(x, TH + 1, z, 'stone_brick_wall')
        # звонарская: сундук, бочки, свет
        b.set(TX1 + 1, 7, TZ2 - 1, 'chest', facing='north'); b.set(TX1 + 1, 7, TZ1 + 1, 'barrel', facing='up')
        b.set(TX1 + 2, 7, TZ2 - 1, 'barrel', facing='up'); b.set(TX1 + 1, 8, TZ1 + 1, 'lantern')
        F.place(b, 'table', MX, 7, TZ2 - 1, front='north', wood='spruce')
        b.set(TX1 + 1, 13, TZ1 + 1, 'barrel', facing='up'); b.set(TX1 + 1, 14, TZ1 + 1, 'lantern')
        b.set(TX2 - 1, 13, TZ2 - 1, 'chest', facing='north'); b.set(TX1 + 1, 13, TZ2 - 1, 'hay_block', axis='y')
        b.set(TX1 + 2, 13, TZ2 - 1, 'barrel', facing='up'); b.set(TX1 + 1, 14, TZ2 - 1, 'lantern')
        b.set(MX, 15, 4, 'chain', axis='y'); b.set(MX, 14, 4, 'chain', axis='y')
        b.set(TX2 - 1, 6, TZ1 + 1, 'ladder', facing='west'); b.set(TX2 - 1, 12, TZ1 + 1, 'ladder', facing='west')
    elif NAT == 'north':
        TH = 11
        walls(TX1, TZ1, TX2, TZ2, WH + 1, TH, 70)
        b.fill(TX1 + 1, WH + 1, TZ1 + 1, TX2 - 1, TH, TZ2 - 1, 'air')
        posts(TX1, TZ1, TX2, TZ2, WH + 1, TH, P['log'])
        b.fill(TX1 + 1, 6, TZ1 + 1, TX2 - 1, 6, TZ2 - 1, 'spruce_planks')
        for y in range(1, 7):
            b.set(TX2 - 1, y, TZ1 + 1, 'ladder', facing='west')
        # галерея-свес и три яруса шатра
        b.hip_roof(TX1 - 1, 5, TZ1 - 1, TX2 + 1, TZ2 + 1, P['roof']) if False else None
        b.hip_roof(TX1 - 1, TH + 1, TZ1 - 1, TX2 + 1, TZ2 + 1, P['roof'])
        b.fill(MX - 1, TH + 2, 3, MX + 1, TH + 6, 5, 'spruce_planks')
        b.pillar(MX - 1, 3, TH + 2, TH + 6, P['log']); b.pillar(MX + 1, 3, TH + 2, TH + 6, P['log'])
        b.pillar(MX - 1, 5, TH + 2, TH + 6, P['log']); b.pillar(MX + 1, 5, TH + 2, TH + 6, P['log'])
        b.hip_roof(MX - 2, TH + 6, 2, MX + 2, 6, P['roof'])
        b.set(MX, TH + 9, 4, 'dark_oak_fence'); b.set(MX, TH + 10, 4, 'lightning_rod', facing='up')
        for (x, z, f) in ((MX, TZ1, 'north'), (TX1, 4, 'west'), (TX2, 4, 'east')):
            b.set(x, 9, z, 'glass_pane'); b.set(x, 8, z, 'glass_pane')
        b.set(TX1 + 1, 7, TZ2 - 1, 'chest', facing='north'); b.set(TX1 + 1, 7, TZ1 + 1, 'barrel', facing='up')
        b.set(TX1 + 2, 7, TZ2 - 1, 'barrel', facing='up'); b.set(TX1 + 1, 8, TZ1 + 1, 'lantern')
        F.place(b, 'table', MX, 7, TZ2 - 1, front='north', wood='spruce')
        b.set(MX, 10, 4, 'bell', attachment='ceiling', facing='north') if False else None
        hang(MX, 10, 4, 1)
    else:
        # портал: высокая стрельчатая ниша, по сторонам зубцы, минарет справа
        TH = WH + 2
        walls(TX1, TZ1, TX2, TZ2, WH + 1, TH, 70)
        b.fill(TX1 + 1, WH + 1, TZ1 + 1, TX2 - 1, TH - 1, TZ2 - 1, 'air')
        b.fill(TX1 + 1, TH, TZ1 + 1, TX2 - 1, TH, TZ2 - 1, 'smooth_sandstone')
        for x in range(TX1, TX2 + 1):
            b.set(x, TH + 1, TZ1, 'cut_sandstone' if x % 2 else 'sandstone_wall')
        for y in (4, 5, 6):
            for x in range(MX - 1, MX + 2):
                if y < 6 or x == MX:
                    b.set(x, y, TZ1, 'orange_terracotta' if y == 4 and x != MX else 'cyan_terracotta')
        b.set(MX, 3, TZ1, 'chiseled_sandstone')
        # минарет
        NX, NZ = 14, 3
        b.fill(NX - 1, -1, NZ - 1, NX + 1, 0, NZ + 1, 'cut_sandstone')
        for y in range(1, 17):
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    if dx or dz:
                        b.set(NX + dx, y, NZ + dz, 'smooth_sandstone' if (y % 5) else 'cut_sandstone')
        for y in range(1, 15):
            b.set(NX, y, NZ, 'ladder', facing='north')
        b.set(NX, 1, NZ - 1, 'air'); b.set(NX, 2, NZ - 1, 'air')
        b.set(NX, 1, NZ - 1, 'ladder', facing='north') if False else None
        for dx in (-2, -1, 0, 1, 2):
            for dz in (-2, -1, 0, 1, 2):
                if max(abs(dx), abs(dz)) == 2 and NX + dx <= 16:
                    b.set(NX + dx, 14, NZ + dz, 'smooth_sandstone_slab', type='top')
                    if abs(dx) != abs(dz) or True:
                        b.set(NX + dx, 15, NZ + dz, 'sandstone_wall')
        for (dx, dz) in ((0, -1), (0, 1), (-1, 0), (1, 0)):
            b.set(NX + dx, 15, NZ + dz, 'air'); b.set(NX + dx, 16, NZ + dz, 'air')
        b.fill(NX - 1, 17, NZ - 1, NX + 1, 17, NZ + 1, 'cut_sandstone')
        b.dome(NX, 18, NZ, 1, 'oxidized_cut_copper'); b.set(NX, 18, NZ, 'lantern', hanging='true') if False else None
        b.set(NX, 20, NZ, 'gold_block') if free(NX, 20, NZ) else None
        b.set(NX, 16, NZ, 'lantern', hanging='true')
        b.set(NX, 15, NZ, 'air')
    # ---- убранство зала ----
    for z in range(TZ1 + 1, 23):
        if free(MX, 1, z):
            b.set(MX, 1, z, P['carpet'])
    if NAT == 'desert':
        # молельные ковры рядами, колонны под куполом, книги
        for z in range(9, 22, 2):
            for x in range(4, 13):
                if x != MX and free(x, 1, z) and (x not in (5, 11) or z not in (12, 20)):
                    b.set(x, 1, z, ('orange_carpet', 'yellow_carpet', 'cyan_carpet')[(x + z // 2) % 3])
        for x, z in ((5, 12), (11, 12), (5, 20), (11, 20)):
            b.set(x, 1, z, 'air')
            M.column(b, x, z, 1, WH, order='doric', mat='sandstone')
        b.set(4, 1, 23, 'bookshelf'); b.set(4, 2, 23, 'bookshelf'); b.set(5, 1, 23, 'lectern', facing='north')
        b.set(12, 1, 23, 'bookshelf'); b.set(12, 2, 23, 'bookshelf'); b.set(11, 1, 23, 'chest', facing='north')
        # михраб
        b.set(8, 1, 25, 'chiseled_sandstone'); b.set(8, 2, 25, 'candle', candles='4', lit='true')
        b.set(6, 1, 25, 'cut_sandstone'); b.set(6, 2, 25, 'lantern'); b.set(10, 1, 25, 'cut_sandstone'); b.set(10, 2, 25, 'lantern')
        for x in (7, 9):
            b.set(x, 1, 25, 'cyan_carpet')
        for x, z in ((5, 10), (11, 10), (5, 16), (11, 16), (5, 22), (11, 22), (8, 12), (8, 20)):
            hang(x, WH - 1, z, 1)
        for z in (9, 14, 18, 22):
            b.set(4, 4, z, 'yellow_wall_banner', facing='east'); b.set(12, 4, z, 'yellow_wall_banner', facing='west')
    else:
        # скамьи, кафедра, алтарь
        for z in range(10, 21, 2):
            for x in (5, 6, 10, 11):
                b.stairs(x, 1, z, P['pstair'], 'north')
        b.fill(6, 1, 22, 10, 1, 23, P['slab'], type='bottom') if False else None
        b.set(5, 1, 22, 'lectern', facing='north')
        b.set(8, 1, 25, P['chis']); b.set(7, 1, 25, P['solid']); b.set(9, 1, 25, P['solid'])
        b.set(8, 2, 25, 'candle', candles='4', lit='true'); b.set(7, 2, 25, 'candle', candles='2', lit='true'); b.set(9, 2, 25, 'candle', candles='2', lit='true')
        b.set(6, 1, 25, P['wfence']); b.set(6, 2, 25, 'lantern'); b.set(10, 1, 25, P['wfence']); b.set(10, 2, 25, 'lantern')
        b.set(7, 1, 23, P['carpet2']); b.set(9, 1, 23, P['carpet2']); b.set(8, 1, 23, P['carpet']); b.set(8, 1, 24, P['carpet'])
        b.set(4, 1, 23, 'chest', facing='north'); b.set(12, 1, 23, 'bookshelf'); b.set(12, 2, 23, 'bookshelf'); b.set(11, 1, 23, 'bookshelf')
        b.set(4, 1, 8, 'barrel', facing='up'); b.set(12, 1, 8, 'cauldron')
        # затяжки и светильники
        for z in (10, 14, 18, 22):
            for x in range(HX1 + 1, HX2):
                b.set(x, WH, z, P['log'], axis='x')
            hang(MX, WH - 2, z, 1); hang(5, WH - 1, z, 0) if False else None
            b.set(5, WH - 1, z, 'lantern', hanging='true'); b.set(11, WH - 1, z, 'lantern', hanging='true')
        col = P['banner']
        for z in (9, 13, 17, 21):
            b.set(4, 4, z, col + '_wall_banner', facing='east'); b.set(12, 4, z, col + '_wall_banner', facing='west')
        if NAT == 'north':
            # очаг посреди зала и рунный камень вместо алтаря
            b.set(8, 1, 15, 'air'); b.set(8, 0, 15, 'campfire', lit='true')
            b.set(8, 1, 14, 'air'); b.set(8, 1, 16, 'air')
            b.set(8, 2, 25, 'skeleton_skull', rotation='8'); b.set(8, 2, 25, 'candle', candles='4', lit='true')
            b.set(8, 2, 26, 'chiseled_deepslate')
    # притвор
    b.set(TX1 + 1, 1, TZ1 + 1, 'barrel', facing='up'); b.set(TX1 + 1, 2, TZ1 + 1, 'lantern')
    b.stairs(TX1 + 1, 1, 4, P['pstair'], 'west'); b.stairs(TX1 + 1, 1, 5, P['pstair'], 'west')
    b.stairs(TX2 - 1, 1, 4, P['pstair'], 'east'); b.stairs(TX2 - 1, 1, 5, P['pstair'], 'east')
    b.set(TX2 - 1, 1, TZ2 - 1, 'flower_pot') if False else None
    b.set(TX2 - 1, 1, TZ2 - 1, P['chis']); b.set(TX2 - 1, 2, TZ2 - 1, 'lantern')
    hang(MX, 4 if NAT != 'desert' else WH, 4, 1)
    # двор: дорожка, могильные камни или пальмы, свет
    for z in range(0, 1):
        for x in range(MX - 1, MX + 2):
            b.set(x, 0, z, P['solid'])
    if NAT == 'desert':
        for x, z in ((1, 3), (1, 25)):
            b.pillar(x, z, 1, 4, 'jungle_log')
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (0, 0)):
                if 0 <= x + dx <= 16 and 0 <= z + dz <= 26:
                    b.set(x + dx, 5, z + dz, 'jungle_leaves', persistent='true')
        for x, z in ((1, 9), (15, 9), (1, 19), (15, 19), (15, 25)):
            b.set(x, 1, z, 'cut_sandstone'); b.set(x, 2, z, 'sandstone_wall'); b.set(x, 3, z, 'lantern')
        for x, z in ((1, 13), (15, 14), (2, 23), (14, 22)):
            b.set(x, 1, z, 'dead_bush')
    else:
        for x, z in ((1, 12), (1, 16), (15, 11), (15, 15), (15, 19), (1, 20)):
            b.set(x, 1, z, 'mossy_cobblestone_wall' if NAT == 'mid' else 'cobbled_deepslate_wall')
            b.set(x, 0, z, 'coarse_dirt')
        for x, z in ((1, 2), (15, 2), (1, 24), (15, 24), (1, 8), (15, 7)):
            lamp(x, z)
        fl = ('oxeye_daisy', 'poppy', 'azure_bluet') if NAT == 'mid' else ('fern', 'cornflower', 'lily_of_the_valley')
        for i, (x, z) in enumerate(((1, 14), (2, 18), (14, 12), (14, 16), (14, 20), (1, 22), (3, 3), (13, 3), (2, 10), (14, 23))):
            if b.name_at(x, 0, z) == 'minecraft:' + TOP and free(x, 1, z):
                b.set(x, 1, z, fl[i % 3])
    return W, D


# ================= часовня =================
def chapel():
    W, D = 9, 13
    lot(W, D)
    X1, Z1, X2, Z2 = 1, 3, 7, 11
    WH = 4
    MX = 4
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=4)
    walls(X1, Z1, X2, Z2, 1, WH, 20)
    posts(X1, Z1, X2, Z2, 1, WH, P['log'] if NAT == 'north' else P['solid'])
    if NAT == 'north':
        for x in range(X1 + 1, X2):
            b.set(x, 1, Z1, P['solid']); b.set(x, 1, Z2, P['solid'])
        for z in range(Z1 + 1, Z2):
            b.set(X1, 1, z, P['solid']); b.set(X2, 1, z, P['solid'])
    plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1)})
    # вход с навесом
    b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
    b.door(MX, 1, Z1, P['door'], 'north')
    b.set(MX, 3, Z1, P['chis'])
    b.set(MX, 0, Z1 - 1, P['solid']); b.set(MX, 0, Z1 - 2, P['solid']); b.set(MX, 0, 0, P['solid'])
    for x in (MX - 1, MX + 1):
        b.set(x, 0, Z1 - 2, P['solid']); b.set(x, 1, Z1 - 2, P['wfence']); b.set(x, 2, Z1 - 2, P['wfence'])
        b.set(x, 3, Z1 - 2, P['pslab'], type='bottom'); b.set(x, 3, Z1 - 1, P['pslab'], type='bottom')
    b.set(MX, 3, Z1 - 2, P['pslab'], type='bottom'); b.set(MX, 3, Z1 - 1, P['pslab'], type='bottom')
    b.set(MX, 2, Z1 - 2, 'lantern', hanging='true')
    # окна
    for z in (5, 9):
        for x, out in ((X1, 'west'), (X2, 'east')):
            b.set(x, 2, z, P['glass']); b.set(x, 3, z, P['glass'])
            dx = -1 if out == 'west' else 1
            b.stairs(x + dx, 1, z, P['stair'], 'east' if out == 'west' else 'west', half='top') if False else None
    b.set(MX, 3, Z2, 'yellow_stained_glass_pane' if NAT != 'north' else 'glass_pane')
    b.set(MX, 2, Z2, 'yellow_stained_glass_pane' if NAT != 'north' else 'glass_pane')
    # крыша
    if NAT == 'desert':
        b.fill(X1, WH + 1, Z1, X2, WH + 1, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, WH + 2, z, 'cut_sandstone' if x % 2 else 'sandstone_wall')
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, WH + 2, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
        b.dome(MX, WH + 2, 7, 2, 'oxidized_cut_copper')
        b.set(MX, WH + 5, 7, 'gold_block')
        for x in range(MX - 1, MX + 2):
            for z in range(6, 9):
                b.set(x, WH + 1, z, 'air')
    else:
        b.gable_roof(X1 - 1, WH + 1, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='z', fill=P['solid'] if NAT == 'mid' else 'spruce_planks')
        for x in range(X1 + 1, X2):
            for y in range(WH + 1, WH + 5):
                for z in (Z1, Z2):
                    if free(x, y, z) and abs(x - MX) < (WH + 4 - y):
                        b.set(x, y, z, P['solid'] if NAT == 'mid' else 'spruce_planks')
        if NAT == 'mid':
            # звонничка над входом
            b.set(MX - 1, WH + 5, Z1, 'stone_brick_wall'); b.set(MX + 1, WH + 5, Z1, 'stone_brick_wall')
            b.set(MX - 1, WH + 4, Z1, 'stone_bricks'); b.set(MX + 1, WH + 4, Z1, 'stone_bricks')
            b.set(MX - 1, WH + 6, Z1, 'stone_brick_slab', type='bottom'); b.set(MX + 1, WH + 6, Z1, 'stone_brick_slab', type='bottom')
            b.set(MX, WH + 6, Z1, 'stone_bricks'); b.set(MX, WH + 5, Z1, 'bell', attachment='ceiling', facing='north')
            b.set(MX, WH + 7, Z1, 'lightning_rod', facing='up')
        else:
            # второй ярус кровли и дракон
            b.fill(MX - 1, WH + 3, 5, MX + 1, WH + 5, 9, 'spruce_planks')
            b.fill(MX, WH + 3, 5, MX, WH + 4, 9, 'air') if False else None
            b.gable_roof(MX - 2, WH + 5, 4, MX + 2, 10, P['roof'], axis='z')
            b.stairs(MX, WH + 8, 4, 'dark_oak_stairs', 'south', half='top'); b.stairs(MX, WH + 8, 10, 'dark_oak_stairs', 'north', half='top')
    # убранство
    for z in range(Z1 + 1, Z2 - 1):
        b.set(MX, 1, z, P['carpet'])
    b.set(MX, 1, Z2 - 1, P['chis']); b.set(MX, 2, Z2 - 1, 'candle', candles='4', lit='true')
    b.set(MX - 1, 1, Z2 - 1, P['wfence']); b.set(MX - 1, 2, Z2 - 1, 'lantern')
    b.set(MX + 1, 1, Z2 - 1, P['wfence']); b.set(MX + 1, 2, Z2 - 1, 'lantern')
    if NAT == 'desert':
        for z in (5, 7, 9):
            b.set(2, 1, z, 'yellow_carpet'); b.set(6, 1, z, 'cyan_carpet')
        b.set(2, 1, 10, 'bookshelf'); b.set(6, 1, 10, 'chest', facing='north')
    else:
        for z in (6, 8):
            for x in (2, 3, 5, 6):
                b.stairs(x, 1, z, P['pstair'], 'north')
        b.set(2, 1, 10, 'lectern', facing='north'); b.set(6, 1, 10, 'chest', facing='north')
    b.set(2, 1, 4, 'barrel', facing='up'); b.set(6, 1, 4, P['chis']); b.set(6, 2, 4, 'lantern')
    for z in (5, 9):
        b.set(MX, WH, z, 'lantern', hanging='true') if not free(MX, WH + 1, z) else None
    col = P['banner']
    b.set(2, 3, 7, col + '_wall_banner', facing='east'); b.set(6, 3, 7, col + '_wall_banner', facing='west')
    # двор
    for x, z in ((0, 1), (8, 1)):
        if NAT == 'desert':
            b.set(x, 1, z, 'cut_sandstone'); b.set(x, 2, z, 'sandstone_wall'); b.set(x, 3, z, 'lantern')
        else:
            lamp(x, z)
    if NAT == 'desert':
        b.set(0, 1, 6, 'dead_bush'); b.set(8, 1, 12, 'dead_bush')
    else:
        b.set(0, 1, 6, 'fern' if NAT == 'north' else 'poppy'); b.set(8, 1, 12, 'cornflower'); b.set(0, 1, 12, 'oxeye_daisy')
        b.set(8, 1, 7, 'mossy_cobblestone_wall' if NAT == 'mid' else 'cobbled_deepslate_wall'); b.set(8, 0, 7, 'coarse_dirt')
    return W, D


# ================= шатёр перемирия =================
def truce():
    W, D = 11, 11
    lot(W, D)
    MX, MZ = 5, 5
    wool2 = {'mid': 'red_wool', 'north': 'light_blue_wool', 'desert': 'orange_wool'}[NAT]
    # утоптанная площадка и дощатый помост под навесом
    b.scatter(list(b.cells(1, 0, 1, W - 2, 0, D - 2)), [('coarse_dirt', 3), (TOP, 3), ('dirt_path' if NAT != 'desert' else 'sand', 2)], seed=83)
    b.fill(3, 0, 3, 7, 0, 7, P['plank'])
    for x in (2, 8):
        for z in range(3, 8):
            b.set(x, 0, z, P['strip'], axis='z')
    for z in (2, 8):
        for x in range(3, 8):
            b.set(x, 0, z, P['strip'], axis='x')
    # открытый шатёр: четыре столба, белый полог ступенями, конёк с вымпелом
    for x, z in ((2, 2), (8, 2), (2, 8), (8, 8)):
        b.pillar(x, z, 1, 3, P['wfence'])
        b.set(x, 0, z, P['log'])
    for i in range(4):
        y = 4 + i
        for x in range(2 + i, 9 - i):
            for z in range(2 + i, 9 - i):
                if x in (2 + i, 8 - i) or z in (2 + i, 8 - i) or i == 3:
                    b.set(x, y, z, wool2 if i == 0 and (x + z) % 2 == 0 else 'white_wool')
    b.set(MX, 8, MZ, P['wfence']); b.set(MX, 9, MZ, 'white_banner', rotation='8')
    # подзор по краю полога
    for x in range(3, 8):
        b.set(x, 3, 2, 'white_carpet') if False else None
    # стол переговоров с картой и свечами, по два места с каждой стороны
    b.set(MX, 1, MZ, P['wfence']); b.set(MX, 2, MZ, 'white_carpet')
    b.set(MX - 1, 1, MZ, P['pslab'], type='top'); b.set(MX + 1, 1, MZ, P['pslab'], type='top')
    b.set(MX - 1, 2, MZ, 'candle', candles='2', lit='true'); b.set(MX + 1, 2, MZ, 'candle', candles='2', lit='true')
    for x in (MX - 1, MX + 1):
        b.stairs(x, 1, MZ - 2, P['pstair'], 'south'); b.stairs(x, 1, MZ + 2, P['pstair'], 'north')
    for x in range(3, 8):
        b.set(x, 1, 3, P['carpet']) if x not in (MX - 1, MX + 1) else None
        b.set(x, 1, 7, P['carpet2']) if x not in (MX - 1, MX + 1) else None
    # фонари под пологом и сундук с дарами
    b.set(3, 4, 3, P['wfence']) if free(3, 4, 3) else None
    for x, z in ((3, 3), (7, 7)):
        b.set(x, 3, z, 'lantern', hanging='true')
        if free(x, 4, z):
            b.set(x, 4, z, 'chain', axis='y')
    b.set(7, 1, 3, 'barrel', facing='up'); b.set(3, 1, 7, 'chest', facing='north')
    # белые знамёна мира у входов с севера и юга
    for x in (3, 7):
        for z in (0, D - 1):
            b.set(x, 0, z, P['log']); b.pillar(x, z, 1, 2, P['wfence']); b.set(x, 3, z, 'white_banner', rotation='8' if z == 0 else '0')
    # коновязь и оружие, оставленное у входа
    for x in (0, W - 1):
        b.set(x, 1, MZ - 1, P['wfence']); b.set(x, 1, MZ + 1, P['wfence'])
        b.set(x, 1, MZ, P['wfence']); b.set(x, 2, MZ, P['wfence']); b.set(x, 3, MZ, 'lantern')
        b.set(x, 0, MZ, P['log'])
    b.set(1, 1, 1, 'hay_block'); b.set(W - 2, 1, D - 2, 'hay_block')
    return W, D


# ================= сокровищница =================
def treasury():
    W, D = 11, 13
    lot(W, D)
    X1, Z1, X2, Z2 = 1, 3, 9, 11
    WH = 5
    MX = 5
    heavy = P['solid']
    b.fill(X1, -1, Z1, X2, 0, Z2, heavy)
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=61)
    # глухие каменные стены: низ и верх поясом из тёсаного камня, середина кладкой народа
    stone = P['wall'] if NAT != 'north' else [('cobbled_deepslate', 5), ('deepslate_bricks', 3), ('polished_deepslate', 1)]
    for y in range(1, WH + 1):
        cells = [c for c in b.cells(X1, y, Z1, X2, y, Z2) if c[0] in (X1, X2) or c[2] in (Z1, Z2)]
        if y in (1, WH):
            for c in cells:
                b.set(c[0], c[1], c[2], heavy)
        else:
            b.scatter(cells, stone, seed=70 + y)
    # контрфорсы по углам и посередине длинных стен
    for x, z in ((X1, Z1), (X1, Z2), (X2, Z1), (X2, Z2)):
        b.pillar(x, z, 1, WH, P['chis'] if NAT != 'north' else 'polished_deepslate')
    for z in (Z1 + 4,):
        for x, f in ((X1 - 1, 'east'), (X2 + 1, 'west')):
            b.set(x, 1, z, heavy); b.set(x, 2, z, heavy); b.stairs(x, 3, z, P['stair'], f)
    for x in (X1 + 2, X2 - 2):
        b.set(x, 1, Z2 + 1, heavy); b.stairs(x, 2, Z2 + 1, P['stair'], 'north')
    plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1), (X1 - 1, Z1 + 4), (X2 + 1, Z1 + 4), (X1 + 2, Z2 + 1), (X2 - 2, Z2 + 1)})
    # железная дверь в глубокой нише, кнопка только внутри
    b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
    b.door(MX, 1, Z1, 'iron_door', 'north')
    b.set(MX, 3, Z1, P['chis'])
    b.set(MX + 1, 2, Z1 + 1, 'stone_button', face='wall', facing='south')
    for x in (MX - 1, MX + 1):
        b.set(x, 1, Z1 - 1, heavy); b.set(x, 2, Z1 - 1, heavy); b.set(x, 3, Z1 - 1, P['slab'], type='bottom')
    b.set(MX, 3, Z1 - 1, P['slab'], type='top')
    for z in range(0, Z1):
        b.set(MX, 0, z, heavy)
    b.set(MX - 1, 0, Z1 - 1, heavy); b.set(MX + 1, 0, Z1 - 1, heavy)
    # знамёна державы и фонари у входа
    for x in (MX - 2, MX + 2):
        b.set(x, 3, Z1 - 1, P['banner'] + '_wall_banner', facing='north')
    for x in (MX - 3, MX + 3):
        b.set(x, 0, 1, heavy); b.set(x, 1, 1, P['fence']); b.set(x, 2, 1, P['fence']); b.set(x, 3, 1, 'lantern')
    # узкие окна с решётками под самым верхом
    for z in (Z1 + 2, Z1 + 6):
        for x in (X1, X2):
            b.set(x, 4, z, 'iron_bars')
    for x in (X1 + 2, X2 - 2):
        b.set(x, 4, Z2, 'iron_bars')
    # крыша
    if NAT == 'desert':
        b.fill(X1, WH + 1, Z1, X2, WH + 1, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, WH + 2, z, 'cut_sandstone' if x % 2 else 'sandstone_wall')
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, WH + 2, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
        b.dome(MX, WH + 2, Z1 + 4, 3, 'oxidized_cut_copper')
        # купол глухой: внутри кладка, пустого чердака нет
        for x in range(MX - 2, MX + 3):
            for z in range(Z1 + 2, Z1 + 7):
                for y in range(WH + 2, WH + 5):
                    if free(x, y, z) and (x - MX) ** 2 + (z - Z1 - 4) ** 2 + (y - WH - 2) ** 2 < 8:
                        b.set(x, y, z, 'smooth_sandstone')
        b.set(MX, WH + 6, Z1 + 4, 'gold_block')
    elif NAT == 'north':
        b.gable_roof(X1 - 1, WH + 1, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='z', fill='spruce_planks')
        for z in (Z1, Z2):
            for y in range(WH + 1, WH + 6):
                for x in range(X1 + 1, X2):
                    if free(x, y, z) and abs(x - MX) < (WH + 6 - y):
                        b.set(x, y, z, 'spruce_planks')
        top = max(y for (x, y, z) in b.blocks if x == MX and z == Z1 - 1)
        b.stairs(MX, top + 1, Z1 - 1, 'dark_oak_stairs', 'south', half='top'); b.stairs(MX, top + 1, Z2 + 1, 'dark_oak_stairs', 'north', half='top')
    else:
        # плоская кровля с зубцами и караульной вышкой
        b.fill(X1, WH + 1, Z1, X2, WH + 1, Z2, 'stone_bricks')
        for x in range(X1 - 1, X2 + 2):
            for z in (Z1 - 1, Z2 + 1):
                b.stairs(x, WH + 1, z, P['stair'], 'south' if z == Z1 - 1 else 'north', half='top')
        for z in range(Z1, Z2 + 1):
            for x in (X1 - 1, X2 + 1):
                b.stairs(x, WH + 1, z, P['stair'], 'east' if x == X1 - 1 else 'west', half='top')
        for x in range(X1 - 1, X2 + 2):
            for z in (Z1 - 1, Z2 + 1):
                b.set(x, WH + 2, z, 'stone_bricks' if (x + z) % 2 == 0 else 'stone_brick_slab', **({} if (x + z) % 2 == 0 else {'type': 'bottom'}))
        for z in range(Z1, Z2 + 1):
            for x in (X1 - 1, X2 + 1):
                b.set(x, WH + 2, z, 'stone_bricks' if (x + z) % 2 == 0 else 'stone_brick_slab', **({} if (x + z) % 2 == 0 else {'type': 'bottom'}))
        for x in (MX - 1, MX + 1):
            for z in (Z1 + 3, Z1 + 5):
                b.pillar(x, z, WH + 2, WH + 4, 'spruce_fence')
        b.fill(MX - 1, WH + 5, Z1 + 3, MX + 1, WH + 5, Z1 + 5, 'deepslate_tile_slab', type='bottom')
        b.set(MX, WH + 5, Z1 + 4, 'deepslate_tiles'); b.set(MX, WH + 6, Z1 + 4, 'lightning_rod', facing='up')
        b.set(MX, WH + 4, Z1 + 4, 'lantern', hanging='true')
    # решётка делит зал на приёмную и хранилище
    ZB = Z1 + 4
    for x in range(X1 + 1, X2):
        if x == MX:
            continue
        for y in range(1, WH):
            b.set(x, y, ZB, 'iron_bars')
    b.set(MX, 3, ZB, 'iron_bars'); b.set(MX, 4, ZB, 'iron_bars')
    b.door(MX, 1, ZB, 'iron_door', 'north')
    b.set(MX - 1, 1, ZB, heavy); b.set(MX - 1, 2, ZB, heavy); b.set(MX + 1, 1, ZB, heavy); b.set(MX + 1, 2, ZB, heavy)
    b.set(MX + 1, 2, ZB + 1, 'stone_button', face='wall', facing='south')
    b.set(MX - 1, 2, ZB - 1, 'lever', face='wall', facing='north')
    # приёмная: стол казначея с книгой, весы, скамья, ковёр
    for z in range(Z1 + 1, ZB):
        b.set(MX, 1, z, P['carpet'])
    b.set(X1 + 1, 1, Z1 + 2, 'lectern', facing='east'); b.set(X1 + 1, 1, Z1 + 3, P['plank']); b.set(X1 + 1, 2, Z1 + 3, 'candle', candles='3', lit='true')
    b.set(X1 + 1, 1, Z1 + 1, 'barrel', facing='up')
    b.set(X2 - 1, 1, Z1 + 1, 'grindstone', face='floor', facing='north'); b.stairs(X2 - 1, 1, Z1 + 2, P['pstair'], 'west'); b.stairs(X2 - 1, 1, Z1 + 3, P['pstair'], 'west')
    b.set(X1 + 2, 4, Z1 + 2, 'lantern', hanging='true'); b.set(X2 - 2, 4, Z1 + 2, 'lantern', hanging='true')
    for x in (X1 + 2, X2 - 2):
        b.set(x, 5, Z1 + 2, 'chain', axis='y') if free(x, 5, Z1 + 2) else None
    # хранилище: постаменты с золотом вдоль стен, сундуки и бочки у дальней стены
    for z in (ZB + 1, ZB + 3):
        for x in (X1 + 1, X2 - 1):
            b.set(x, 1, z, 'chiseled_polished_blackstone'); b.set(x, 2, z, 'gold_block'); b.set(x, 3, z, 'gold_block')
    for x in (X1 + 1, X2 - 1):
        b.set(x, 1, ZB + 2, 'chiseled_polished_blackstone'); b.set(x, 2, ZB + 2, 'gold_block')
    b.set(MX - 1, 1, Z2 - 1, 'chest', facing='north'); b.set(MX + 1, 1, Z2 - 1, 'chest', facing='north')
    b.set(MX, 1, Z2 - 1, 'chiseled_polished_blackstone'); b.set(MX, 2, Z2 - 1, 'gold_block')
    b.set(MX - 2, 1, Z2 - 1, 'barrel', facing='up'); b.set(MX + 2, 1, Z2 - 1, 'barrel', facing='up')
    b.set(MX, 4, Z2 - 1, P['banner'] + '_wall_banner', facing='north')
    for z in range(ZB + 1, Z2 - 1):
        b.set(MX, 1, z, P['carpet2'])
    b.set(MX, 4, ZB + 2, 'lantern', hanging='true')
    if free(MX, 5, ZB + 2):
        b.set(MX, 5, ZB + 2, 'chain', axis='y')
    # двор: мощёная дорожка, тумбы с цепью
    for x, z in ((0, 0), (W - 1, 0)):
        b.set(x, 1, z, P['fence']); b.set(x, 0, z, heavy)
    if NAT == 'desert':
        b.set(0, 1, 8, 'dead_bush'); b.set(W - 1, 1, 12, 'dead_bush')
    else:
        b.set(0, 1, 8, 'fern'); b.set(W - 1, 1, 12, 'fern' if NAT == 'north' else 'oxeye_daisy')
    return W, D


# ================= оплоты отступников =================
# Четыре вида отделившихся держав у каждого народа, у каждого свой оплот у стен мятежного поселения:
# 1 вольная лига (гильдейский дом в два яруса с торговым навесом), 2 братство меча (приземистый донжон с зубцами
# и угловыми вышками), 3 мятежный владетель (высокая жилая башня с деревянной галереей), 4 община (длинный дом собраний с крыльцом).
ACC = {1: 'yellow', 2: 'black', 3: 'purple', 4: 'green'}
BAND = {'mid': 'polished_andesite', 'north': 'deepslate_tiles', 'desert': 'cut_red_sandstone'}[NAT]
MOSS = {'mid': 'mossy_cobblestone', 'north': 'mossy_cobblestone', 'desert': 'red_sandstone'}[NAT]
STONE = P['wall'] if NAT != 'north' else [('cobbled_deepslate', 5), ('deepslate_bricks', 3), ('polished_deepslate', 1)]


def shell(x1, z1, x2, z2, y1, y2, seed, mat=None, corner=None):
    for y in range(y1, y2 + 1):
        cells = [c for c in b.cells(x1, y, z1, x2, y, z2) if c[0] in (x1, x2) or c[2] in (z1, z2)]
        b.scatter(cells, mat or P['wall'], seed=seed + y)
    if corner:
        for x, z in ((x1, z1), (x1, z2), (x2, z1), (x2, z2)):
            b.pillar(x, z, y1, y2, corner)


def parapet(x1, z1, x2, z2, y):
    # зубцы через один по кольцу
    for x in range(x1, x2 + 1):
        for z in (z1, z2):
            b.set(x, y, z, P['solid'] if (x + z) % 2 == 0 else P['fence'])
    for z in range(z1 + 1, z2):
        for x in (x1, x2):
            b.set(x, y, z, P['solid'] if (x + z) % 2 == 0 else P['fence'])


def corbel(x1, z1, x2, z2, y, stair):
    # перевёрнутые ступени кольцом: вынос яруса наружу
    for x in range(x1, x2 + 1):
        b.stairs(x, y, z1, stair, 'south', half='top'); b.stairs(x, y, z2, stair, 'north', half='top')
    for z in range(z1 + 1, z2):
        b.stairs(x1, y, z, stair, 'east', half='top'); b.stairs(x2, y, z, stair, 'west', half='top')


def ladder(x, z, y1, y2, facing):
    for y in range(y1, y2 + 1):
        b.set(x, y, z, 'ladder', facing=facing)


def path(mx, z1):
    for z in range(0, z1):
        b.set(mx, 0, z, P['solid'])


def rebel(v):
    acc = ACC[v]
    if v == 1:
        W, D = 13, 13
        lot(W, D)
        X1, Z1, X2, Z2, MX = 2, 3, 10, 11, 6
        b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
        b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=11)
        # каменный низ, верхний ярус с выносом на балках
        shell(X1, Z1, X2, Z2, 1, 4, 20, STONE, P['chis'] if NAT != 'north' else 'polished_deepslate')
        b.fill(X1, 5, Z1, X2, 5, Z2, P['plank'])
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, 5, z, P['strip'], axis='x')
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, 5, z, P['strip'], axis='z')
        upper = [('white_terracotta', 1)] if NAT == 'mid' else P['wall']
        shell(X1, Z1, X2, Z2, 6, 8, 30, upper, P['log'])
        for x in (X1 + 4,):
            for z in (Z1, Z2):
                b.pillar(x, z, 6, 8, P['log'])
        for z in (Z1 + 4,):
            for x in (X1, X2):
                b.pillar(x, z, 6, 8, P['log'])
        plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1)})
        if NAT == 'desert':
            b.fill(X1, 9, Z1, X2, 9, Z2, P['rblock'])
            corbel(X1 - 1, Z1 - 1, X2 + 1, Z2 + 1, 9, P['stair'])
            parapet(X1 - 1, Z1 - 1, X2 + 1, Z2 + 1, 10)
            b.set(MX, 10, Z1 - 1, P['chis']); b.set(MX, 11, Z1 - 1, 'gold_block')
            # подоконники и козырьки верхних окон
            for z in (Z1 + 2, Z1 + 6):
                b.stairs(X1 - 1, 6, z, P['stair'], 'east', half='top'); b.stairs(X2 + 1, 6, z, P['stair'], 'west', half='top')
            for x in (MX - 2, MX + 2):
                b.stairs(x, 6, Z2 + 1, P['stair'], 'north', half='top')
        else:
            b.gable_roof(X1 - 1, 9, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='z', fill=P['plank'])
        # вход и торговый навес цветов лиги
        b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
        b.door(MX, 1, Z1, P['door'], 'north')
        path(MX, Z1)
        for x in (MX - 3, MX + 3):
            b.set(x, 0, 1, P['solid']); b.set(x, 1, 1, P['wfence']); b.set(x, 2, 1, P['wfence'])
        for x in range(MX - 3, MX + 4):
            for z in (1, 2):
                b.set(x, 3, z, acc + '_wool' if (x + z) % 2 == 0 else 'white_wool')
        b.set(MX - 2, 1, 2, 'barrel', facing='up'); b.set(MX + 2, 1, 2, 'barrel', facing='up'); b.set(MX + 2, 1, 1, 'composter')
        b.set(MX - 2, 2, 2, 'lantern'); b.set(MX - 1, 2, 2, 'lantern', hanging='true'); b.set(MX + 1, 2, 2, 'lantern', hanging='true')
        # окна
        for z in (Z1 + 2, Z1 + 6):
            for x in (X1, X2):
                b.set(x, 2, z, P['glass']); b.set(x, 3, z, P['glass']); b.set(x, 7, z, P['glass'])
        for x in (MX - 2, MX + 2):
            b.set(x, 7, Z1, P['glass']); b.set(x, 7, Z2, P['glass']); b.set(x, 2, Z2, P['glass'])
        b.set(MX, 7, Z1 - 1, acc + '_wall_banner', facing='north')
        # низ: лавка с прилавком, весами и товаром
        for x in range(X1 + 2, X2 - 1):
            b.set(x, 1, Z1 + 4, P['plank'] if x % 2 else P['strip'])
        b.set(X1 + 3, 2, Z1 + 4, 'candle', candles='2', lit='true'); b.set(X2 - 3, 2, Z1 + 4, 'flower_pot')
        b.set(X1 + 2, 1, Z2 - 1, 'chest', facing='north'); b.set(X1 + 3, 1, Z2 - 1, 'chest', facing='north')
        b.set(X2 - 1, 1, Z2 - 1, 'barrel', facing='up'); b.set(X2 - 2, 1, Z2 - 1, 'barrel', facing='up'); b.set(X2 - 1, 2, Z2 - 1, 'barrel', facing='north')
        b.set(X1 + 1, 1, Z1 + 1, 'loom', facing='east'); b.set(X2 - 1, 1, Z1 + 1, 'cartography_table')
        for z in range(Z1 + 1, Z1 + 4):
            b.set(MX, 1, z, acc + '_carpet')
        b.set(MX, 4, Z1 + 2, 'lantern', hanging='true'); b.set(MX, 4, Z2 - 2, 'lantern', hanging='true')
        ladder(X1 + 1, Z2 - 1, 1, 5, 'east')
        # верх: зал совета лиги
        for x in range(MX - 1, MX + 2):
            for z in range(Z1 + 3, Z1 + 6):
                b.set(x, 6, z, P['pslab'], type='top')
        b.stairs(MX - 2, 6, Z1 + 4, P['pstair'], 'west'); b.stairs(MX + 2, 6, Z1 + 4, P['pstair'], 'east')
        b.stairs(MX, 6, Z1 + 2, P['pstair'], 'north'); b.stairs(MX, 6, Z1 + 6, P['pstair'], 'south')
        b.set(MX, 7, Z1 + 4, 'lantern'); b.set(MX - 1, 7, Z1 + 3, 'candle', candles='3', lit='true')
        b.set(X2 - 1, 6, Z1 + 1, 'lectern', facing='west')
        b.set(X1 + 1, 6, Z1 + 1, 'bookshelf'); b.set(X1 + 1, 7, Z1 + 1, 'bookshelf'); b.set(X1 + 2, 6, Z1 + 1, 'bookshelf')
        b.set(X2 - 1, 6, Z2 - 1, 'chest', facing='north')
        b.set(MX, 7, Z2 - 1, acc + '_wall_banner', facing='north')
        b.set(X2 - 1, 6, Z2 - 3, 'lantern')
        b.set(0, 1, 0, P['fence']); b.set(W - 1, 1, 0, P['fence']); b.set(0, 0, 0, P['solid']); b.set(W - 1, 0, 0, P['solid'])
        return W, D
    if v == 2:
        W, D = 13, 13
        lot(W, D)
        X1, Z1, X2, Z2, MX = 2, 3, 10, 11, 6
        b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
        b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=12)
        for y in range(1, 9):
            cells = [c for c in b.cells(X1, y, Z1, X2, y, Z2) if c[0] in (X1, X2) or c[2] in (Z1, Z2)]
            if y in (1, 8):
                for c in cells:
                    b.set(c[0], c[1], c[2], 'polished_deepslate' if NAT == 'north' and y == 1 else P['solid'])
            elif y == 4:
                for c in cells:
                    b.set(c[0], c[1], c[2], BAND)
            else:
                b.scatter(cells, STONE if y > 2 else STONE + [(MOSS, 3)], seed=40 + y)
        for x, z in ((X1, Z1), (X1, Z2), (X2, Z1), (X2, Z2)):
            b.pillar(x, z, 1, 8, P['chis'])
        b.fill(X1 + 1, 4, Z1 + 1, X2 - 1, 4, Z2 - 1, P['plank'])
        b.fill(X1, 9, Z1, X2, 9, Z2, P['solid'])
        # вынос боевого хода и зубцы
        corbel(X1 - 1, Z1 - 1, X2 + 1, Z2 + 1, 9, P['stair'])
        parapet(X1 - 1, Z1 - 1, X2 + 1, Z2 + 1, 10)
        # угловые вышки
        for x, z in ((X1 - 1, Z1 - 1), (X1 - 1, Z2 + 1), (X2 + 1, Z1 - 1), (X2 + 1, Z2 + 1)):
            b.set(x, 9, z, P['solid']); b.set(x, 8, z, P['fence'])
            b.pillar(x, z, 10, 11, P['solid']); b.set(x, 12, z, P['slab'], type='bottom')
        plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1)})
        b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
        b.door(MX, 1, Z1, P['door'], 'north')
        b.set(MX, 3, Z1, 'iron_bars')
        path(MX, Z1)
        lamp(MX - 2, 1); lamp(MX + 2, 1)
        b.set(MX - 2, 0, 1, P['solid']); b.set(MX + 2, 0, 1, P['solid'])
        # бойницы
        for z in (Z1 + 2, Z1 + 6):
            for x in (X1, X2):
                b.set(x, 2, z, 'iron_bars'); b.set(x, 6, z, 'iron_bars')
        for x in (MX - 2, MX + 2):
            b.set(x, 6, Z1, 'iron_bars'); b.set(x, 6, Z2, 'iron_bars')
        b.set(MX, 7, Z1 - 1, acc + '_wall_banner', facing='north')
        b.set(MX - 3, 6, Z1 - 1, acc + '_wall_banner', facing='north'); b.set(MX + 3, 6, Z1 - 1, acc + '_wall_banner', facing='north')
        # низ: оружейная
        b.set(X1 + 1, 1, Z1 + 1, 'anvil', facing='north'); b.set(X1 + 2, 1, Z1 + 1, 'smithing_table')
        b.set(X2 - 1, 1, Z1 + 1, 'grindstone', face='floor', facing='north'); b.set(X2 - 1, 1, Z1 + 2, 'blast_furnace', facing='west', lit='false')
        b.set(X1 + 1, 1, Z2 - 1, 'barrel', facing='up'); b.set(X1 + 2, 1, Z2 - 1, 'barrel', facing='up'); b.set(X1 + 1, 2, Z2 - 1, 'barrel', facing='east')
        b.set(X2 - 1, 1, Z2 - 1, 'chest', facing='north'); b.set(X2 - 2, 1, Z2 - 1, 'chest', facing='north')
        for z in range(Z1 + 1, Z2):
            b.set(MX, 1, z, acc + '_carpet' if z % 2 else P['carpet2'])
        b.set(MX, 3, Z1 + 4, 'lantern', hanging='true'); b.set(X2 - 2, 3, Z2 - 2, 'lantern', hanging='true'); b.set(X1 + 2, 3, Z1 + 2, 'lantern', hanging='true')
        ladder(X1 + 1, Z1 + 4, 1, 4, 'east')
        # верх: спальня братьев и стол
        for x in (X1 + 3, X1 + 5, X1 + 7):
            b.bed(x, 5, Z2 - 2, acc + '_bed', 'south')
        b.set(X2 - 1, 5, Z1 + 1, P['pslab'], type='top'); b.set(X2 - 2, 5, Z1 + 1, P['pslab'], type='top'); b.set(X2 - 1, 6, Z1 + 1, 'lantern')
        b.stairs(X2 - 2, 5, Z1 + 2, P['pstair'], 'south')
        b.set(X1 + 1, 5, Z1 + 1, 'chest', facing='south'); b.set(X1 + 2, 5, Z1 + 1, 'bookshelf')
        b.set(MX, 6, Z2 - 1, acc + '_wall_banner', facing='north')
        b.set(MX, 8, Z1 + 4, 'lantern', hanging='true')
        ladder(X1 + 1, Z1 + 5, 5, 9, 'east')
        # кровля: сигнальный огонь и знамя
        b.set(MX, 10, Z1 + 4, P['solid']); b.set(MX, 11, Z1 + 4, 'campfire', lit='true')
        b.set(MX, 10, Z2 - 1, acc + '_banner', rotation='8')
        return W, D
    if v == 3:
        W, D = 11, 11
        lot(W, D)
        X1, Z1, X2, Z2, MX = 2, 2, 8, 8, 5
        b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
        b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=13)
        for y in range(1, 16):
            cells = [c for c in b.cells(X1, y, Z1, X2, y, Z2) if c[0] in (X1, X2) or c[2] in (Z1, Z2)]
            if y in (1, 5, 10, 15):
                for c in cells:
                    b.set(c[0], c[1], c[2], P['solid'])
            else:
                b.scatter(cells, STONE, seed=50 + y)
        for x, z in ((X1, Z1), (X1, Z2), (X2, Z1), (X2, Z2)):
            b.pillar(x, z, 1, 15, P['chis'] if NAT != 'north' else 'polished_deepslate')
        for y in (5, 10, 15):
            b.fill(X1 + 1, y, Z1 + 1, X2 - 1, y, Z2 - 1, P['plank'])
        plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1)})
        b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
        b.door(MX, 1, Z1, P['door'], 'north')
        b.set(MX, 3, Z1, P['chis'])
        path(MX, Z1)
        lamp(MX - 2, 0); lamp(MX + 2, 0)
        b.set(MX - 2, 0, 0, P['solid']); b.set(MX + 2, 0, 0, P['solid'])
        # окна по ярусам
        for y in (3, 8, 13):
            for x, z in ((MX, Z2), (X1, MX), (X2, MX)):
                b.set(x, y, z, P['glass'])
            if y > 3:
                b.set(MX, y, Z1, P['glass'])
                b.stairs(MX, y - 1, Z1 - 1, P['stair'], 'south', half='top')
            b.stairs(MX, y - 1, Z2 + 1, P['stair'], 'north', half='top')
            b.stairs(X1 - 1, y - 1, MX, P['stair'], 'east', half='top'); b.stairs(X2 + 1, y - 1, MX, P['stair'], 'west', half='top')
        b.set(MX, 6, Z1 - 1, acc + '_wall_banner', facing='north'); b.set(MX, 11, Z1 - 1, acc + '_wall_banner', facing='north')
        # деревянная галерея на выносе
        corbel(X1 - 1, Z1 - 1, X2 + 1, Z2 + 1, 15, P['pstair'])
        for y in range(16, 19):
            for x in range(X1 - 1, X2 + 2):
                for z in (Z1 - 1, Z2 + 1):
                    if y != 17 or x % 2 == 0:
                        b.set(x, y, z, P['plank'] if y != 17 else P['strip'])
            for z in range(Z1, Z2 + 1):
                for x in (X1 - 1, X2 + 1):
                    if y != 17 or z % 2 == 0:
                        b.set(x, y, z, P['plank'] if y != 17 else P['strip'])
        if NAT == 'desert':
            b.fill(X1 - 1, 19, Z1 - 1, X2 + 1, 19, Z2 + 1, P['rblock'])
            corbel(X1 - 2, Z1 - 2, X2 + 2, Z2 + 2, 19, P['stair'])
            parapet(X1 - 1, Z1 - 1, X2 + 1, Z2 + 1, 20)
            b.set(MX, 20, MX, P['chis']); b.set(MX, 21, MX, 'gold_block')
        else:
            b.hip_roof(X1 - 2, 19, Z1 - 2, X2 + 2, Z2 + 2, P['roof'])
            b.set(MX, 25, MX, 'lightning_rod', facing='up')
        ladder(X1 + 1, Z2 - 1, 1, 15, 'east')
        # кладовая
        b.set(X2 - 1, 1, Z2 - 1, 'barrel', facing='up'); b.set(X2 - 1, 2, Z2 - 1, 'barrel', facing='up'); b.set(X2 - 2, 1, Z2 - 1, 'barrel', facing='up')
        b.set(X2 - 1, 1, Z1 + 1, 'chest', facing='west'); b.set(X1 + 1, 1, Z1 + 1, 'hay_block', axis='y')
        b.set(MX, 4, MX, 'lantern', hanging='true')
        # зал
        b.set(MX, 6, MX, P['pslab'], type='top'); b.set(MX, 7, MX, 'candle', candles='3', lit='true')
        b.stairs(MX - 1, 6, MX, P['pstair'], 'west'); b.stairs(MX + 1, 6, MX, P['pstair'], 'east')
        b.set(X2 - 1, 6, Z1 + 1, 'lectern', facing='west'); b.set(X1 + 1, 6, Z1 + 1, 'bookshelf'); b.set(X1 + 1, 7, Z1 + 1, 'bookshelf')
        b.set(MX, 7, Z2 - 1, acc + '_wall_banner', facing='north')
        b.set(MX, 6, Z1 + 1, acc + '_carpet'); b.set(MX, 9, MX, 'lantern', hanging='true')
        # опочивальня
        b.bed(X2 - 1, 11, Z1 + 1, acc + '_bed', 'south')
        b.set(X2 - 1, 11, Z2 - 1, 'chest', facing='west'); b.set(MX, 11, Z2 - 1, 'bookshelf'); b.set(MX + 1, 11, Z2 - 1, 'bookshelf')
        b.set(MX, 11, MX, acc + '_carpet'); b.set(MX - 1, 11, MX, acc + '_carpet'); b.set(MX, 14, MX, 'lantern', hanging='true')
        b.set(X1 + 1, 11, Z1 + 1, 'flower_pot')
        # дозорный ярус
        b.set(MX, 16, MX, P['wfence']); b.set(MX, 17, MX, 'lantern')
        b.set(X2, 16, Z1, 'barrel', facing='up'); b.set(X2, 16, Z2, acc + '_banner', rotation='0')
        return W, D
    W, D = 15, 13
    lot(W, D)
    X1, Z1, X2, Z2, MX = 2, 4, 12, 10, 7
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=14)
    shell(X1, Z1, X2, Z2, 1, 3, 60, None, P['log'])
    for x in (X1 + 3, X2 - 3):
        for z in (Z1, Z2):
            b.pillar(x, z, 1, 3, P['log'])
    plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1), (MX - 2, Z1 - 1), (MX + 2, Z1 - 1)})
    if NAT == 'desert':
        b.fill(X1, 4, Z1, X2, 4, Z2, P['rblock'])
        parapet(X1, Z1, X2, Z2, 5)
        # тростниковый навес над двором собраний на кровле
        for x in (X1 + 2, X2 - 2):
            for z in (Z1 + 2, Z2 - 2):
                b.pillar(x, z, 5, 6, P['wfence'])
        b.fill(X1 + 2, 7, Z1 + 2, X2 - 2, 7, Z2 - 2, P['pslab'], type='bottom')
    else:
        b.gable_roof(X1 - 1, 4, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='x', fill=P['plank'])
    # крыльцо на столбах
    for x in (MX - 3, MX + 3):
        b.set(x, 0, 2, P['solid']); b.set(x, 1, 2, P['wfence']); b.set(x, 2, 2, P['wfence'])
    for x in range(MX - 3, MX + 4):
        for z in (2, 3):
            b.set(x, 3, z, P['pslab'], type='top')
    b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
    b.door(MX, 1, Z1, P['door'], 'north')
    path(MX, Z1)
    b.set(MX - 2, 0, 3, P['solid']); b.set(MX + 2, 0, 3, P['solid'])
    b.set(MX - 3, 2, 3, 'lantern', hanging='true'); b.set(MX + 3, 2, 3, 'lantern', hanging='true')
    for x in (X1 + 2, X2 - 2):
        b.set(x, 2, Z1, P['glass']); b.set(x, 2, Z2, P['glass'])
    b.set(MX, 2, Z2, P['glass'])
    for x in (X1, X2):
        b.set(x, 2, Z1 + 3, P['glass'])
    # зал: скамьи рядами лицом к помосту, проход ковром цвета общины
    for x in (X1 + 2, X1 + 4, X1 + 6):
        for z in (Z1 + 1, Z1 + 2, Z2 - 2, Z2 - 1):
            b.stairs(x, 1, z, P['pstair'], 'west')
    for x in range(X1 + 1, X2 - 2):
        b.set(x, 1, Z1 + 3, acc + '_carpet')
    b.fill(X2 - 2, 1, Z1 + 2, X2 - 1, 1, Z2 - 2, P['pslab'], type='bottom')
    b.set(X2 - 2, 1, Z1 + 3, 'lectern', facing='west')
    b.set(X2 - 1, 2, Z1 + 2, acc + '_wall_banner', facing='west'); b.set(X2 - 1, 2, Z2 - 2, acc + '_wall_banner', facing='west')
    b.set(X2 - 1, 1, Z1 + 1, 'barrel', facing='up'); b.set(X2 - 1, 2, Z1 + 1, 'lantern')
    b.set(X2 - 1, 1, Z2 - 1, 'barrel', facing='up'); b.set(X2 - 1, 2, Z2 - 1, 'lantern')
    b.set(X1 + 1, 1, Z1 + 1, 'chest', facing='east'); b.set(X1 + 1, 1, Z2 - 1, 'hay_block', axis='y'); b.set(X1 + 1, 2, Z2 - 1, 'lantern')
    b.set(X1 + 1, 2, Z1 + 1, 'candle', candles='2', lit='true')
    # двор: снопы, изгородь, межевой камень общины
    b.set(1, 1, 1, 'hay_block', axis='y'); b.set(1, 2, 1, 'hay_block', axis='x'); b.set(2, 1, 1, 'hay_block', axis='z')
    b.set(W - 2, 1, 1, 'composter'); b.set(W - 3, 1, 1, 'barrel', facing='up')
    for z in range(0, 4):
        b.set(0, 1, z, P['wfence']); b.set(W - 1, 1, z, P['wfence'])
    b.set(0, 2, 0, 'lantern'); b.set(W - 1, 2, 0, 'lantern')
    b.set(MX + 5, 0, 1, P['solid']); b.set(MX + 5, 1, 1, P['chis']); b.set(MX + 5, 2, 1, acc + '_banner', rotation='0')
    return W, D


# ================= арена =================
def arena():
    W, D = 29, 27
    lot(W, D)
    CX, CZ = 14, 13
    AX, AZ = 7.3, 6.3
    PIT = 'sand' if NAT != 'north' else 'coarse_dirt'
    SEAT = {'mid': 'stone_brick_stairs', 'north': 'spruce_stairs', 'desert': 'smooth_sandstone_stairs'}[NAT]
    UNDER = {'mid': 'stone_bricks', 'north': 'cobbled_deepslate', 'desert': 'sandstone'}[NAT]

    def depth(x, z):
        dx, dz = x - CX, z - CZ
        s = math.hypot(dx / AX, dz / AZ)
        return (s - 1) * (AX + AZ) / 2.0

    def normal(x, z):
        gx, gz = (x - CX) / (AX * AX), (z - CZ) / (AZ * AZ)
        if abs(gx) >= abs(gz):
            return 'east' if gx > 0 else 'west'
        return 'south' if gz > 0 else 'north'

    INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}
    TOPW = 7
    for x in range(W):
        for z in range(D):
            d = depth(x, z)
            n = normal(x, z)
            tunnel = abs(x - CX) <= 1 and z < CZ and d > 0
            box = abs(x - CX) <= 2 and z > CZ
            if d <= 0:
                b.fill(x, -1, z, x, 0, z, PIT)
                if NAT == 'north' and (x * 7 + z * 3) % 11 == 0:
                    b.set(x, 0, z, 'gravel')
                continue
            if d > 5.9:
                continue
            b.fill(x, -1, z, x, 0, z, UNDER)
            if tunnel:
                # проход на поле под трибунами
                if d > 4.9:
                    for y in range(4, TOPW + 1):
                        b.set(x, y, z, P['solid'])
                    continue
                b.set(x, 4, z, P['plank'] if NAT != 'desert' else 'smooth_sandstone')
                continue
            if d <= 1.0:
                # борт поля
                b.set(x, 1, z, P['solid']); b.set(x, 2, z, P['fence'])
            elif d <= 4.0:
                t = 1 + int(d)
                for y in range(1, t):
                    b.set(x, y, z, UNDER)
                b.stairs(x, t, z, SEAT, n)
            elif d <= 4.9:
                # верхний обход
                for y in range(1, 5):
                    b.set(x, y, z, UNDER)
            else:
                # наружная стена
                if NAT == 'north':
                    h = TOPW + ((x * 7 + z * 13) % 3 == 0)
                    k = (x * 5 + z * 3) % 4
                    b.pillar(x, z, 1, h, 'dark_oak_log' if k == 0 else 'spruce_log' if k < 3 else 'stripped_spruce_log')
                    b.set(x, 1, z, 'cobbled_deepslate'); b.set(x, 2, z, 'mossy_cobblestone' if k == 1 else 'cobbled_deepslate')
                    b.set(x, 5, z, 'spruce_planks' if k else 'dark_oak_log')
                    b.set(x, h + 1, z, 'spruce_fence' if k % 2 else 'cobbled_deepslate_wall')
                else:
                    for y in range(1, TOPW):
                        b.set(x, y, z, P['solid'] if y in (1, 4) else UNDER)
                    b.scatter([(x, y, z) for y in (2, 3, 5, 6)], P['wall'], seed=x * 31 + z)
                    if NAT == 'desert':
                        b.set(x, 4, z, 'orange_terracotta' if (x + z) % 2 else 'cyan_terracotta'); b.set(x, 6, z, 'smooth_sandstone')
                    b.set(x, TOPW, z, P['solid'] if (x + z) % 2 else P['fence'])
    # откосы снаружи стены
    for x in range(W):
        for z in range(D):
            d = depth(x, z)
            if 5.9 < d <= 6.9 and (x + z) % 3 == 0 and free(x, 1, z):
                b.set(x, 0, z, UNDER); b.set(x, -1, z, UNDER)
                b.stairs(x, 1, z, P['stair'], INV[normal(x, z)])
                if NAT == 'north' and (x + z) % 6 == 0:
                    b.set(x, 1, z, 'cobbled_deepslate'); b.stairs(x, 2, z, 'spruce_stairs', INV[normal(x, z)])
    # проход: арка ворот, решётка у поля, лестницы на трибуны
    for z in range(0, CZ):
        if depth(CX, z) > 0:
            for x in (CX - 1, CX, CX + 1):
                b.set(x, 0, z, 'gravel' if NAT == 'north' else P['solid'])
                for y in (1, 2, 3):
                    b.set(x, y, z, 'air')
    gz = next(z for z in range(0, CZ) if depth(CX, z) <= 5.9)
    for x in (CX - 2, CX + 2):
        b.pillar(x, gz, 1, TOPW + 1, P['log'] if NAT == 'north' else P['solid'])
        b.set(x, TOPW + 2, gz, 'lantern')
    for x in range(CX - 1, CX + 2):
        b.set(x, TOPW + 1, gz, P['solid'] if NAT != 'north' else 'spruce_planks')
    b.stairs(CX - 1, 3, gz, P['stair'] if NAT != 'north' else 'spruce_stairs', 'west', half='top')
    b.stairs(CX + 1, 3, gz, P['stair'] if NAT != 'north' else 'spruce_stairs', 'east', half='top')
    col = P['banner']
    b.set(CX - 2, 5, gz - 1, col + '_wall_banner', facing='north'); b.set(CX + 2, 5, gz - 1, col + '_wall_banner', facing='north')
    pz = max(z for z in range(0, CZ) if depth(CX, z) > 0)
    for x in (CX - 1, CX + 1):
        b.set(x, 1, pz, 'iron_bars'); b.set(x, 2, pz, 'iron_bars'); b.set(x, 3, pz, 'iron_bars')
    b.set(CX, 3, pz, 'iron_bars')
    b.set(CX, 3, pz - 2, 'lantern', hanging='true')
    b.set(CX, 3, gz + 1, 'lantern', hanging='true')
    # лестницы из прохода на обход: по обе стороны
    lz = next(z for z in range(0, CZ) if depth(CX + 2, z) <= 4.9 and depth(CX + 2, z) > 4.0)
    for sx, face in ((CX - 2, 'east'), (CX + 2, 'west')):
        for y in range(1, 5):
            b.set(sx, y, lz, 'ladder', facing=face)
        b.set(sx, 5, lz, 'air')
        if sx < CX:
            b.set(sx - 1, 1, lz, UNDER)
        for y in range(1, 5):
            if free(sx + (-1 if sx < CX else 1), y, lz):
                b.set(sx + (-1 if sx < CX else 1), y, lz, UNDER)
    # ложа правителя на южной стороне
    bz = max(z for z in range(CZ, D) if depth(CX, z) <= 4.0)
    for x in range(CX - 2, CX + 3):
        for z in range(bz - 1, bz + 2):
            for y in range(1, 5):
                b.set(x, y, z, UNDER)
            b.set(x, 4, z, P['plank'] if NAT != 'desert' else 'cut_sandstone')
            b.set(x, 5, z, 'air'); b.set(x, 6, z, 'air')
    for x in range(CX - 2, CX + 3):
        b.set(x, 5, bz - 1, P['wfence'])
    F.place(b, 'throne', CX, 5, bz + 1, front='north', stone=P['stair'].replace('_stairs', ''))
    b.set(CX - 1, 5, bz, P['carpet']); b.set(CX + 1, 5, bz, P['carpet']); b.set(CX, 5, bz, P['carpet'])
    for x in (CX - 2, CX + 2):
        b.pillar(x, bz - 1, 5, 7, P['wfence']); b.pillar(x, bz + 1, 5, 7, P['wfence'])
    for x in range(CX - 2, CX + 3):
        for z in range(bz - 1, bz + 2):
            b.set(x, 8, z, col + '_wool' if (x + z) % 2 else 'white_wool')
    b.set(CX, 7, bz, 'lantern', hanging='true')
    # свет: столбы на борту поля и на обходе
    for x in range(W):
        for z in range(D):
            d = depth(x, z)
            if 0 < d <= 1.0 and (x * 3 + z * 5) % 7 == 0 and b.name_at(x, 2, z) == 'minecraft:' + P['fence']:
                b.set(x, 3, z, 'lantern')
            if 4.0 < d <= 4.9 and (x * 5 + z * 3) % 6 == 0 and free(x, 5, z) and b.name_at(x, 4, z) == 'minecraft:' + UNDER:
                b.set(x, 5, z, P['wfence']); b.set(x, 6, z, 'lantern')
    # навесы над трибунами у пустыни, щиты и стойки с оружием
    if NAT == 'desert':
        for x in range(W):
            for z in range(D):
                d = depth(x, z)
                if 2.0 < d <= 4.9 and abs(x - CX) > 5 and (x - CX) * (1 if z > CZ else -1) % 4 < 2 and free(x, 8, z) and abs(z - CZ) > 2:
                    b.set(x, 8, z, ('orange_carpet', 'yellow_carpet')[(x // 2) % 2]) if False else None
    # поле: стойки, чучела, метка середины
    F.place(b, 'training_dummy', CX - 4, 1, CZ + 2, front='north')
    F.place(b, 'training_dummy', CX + 4, 1, CZ + 2, front='north')
    F.place(b, 'weapon_rack', CX - 5, 1, CZ - 1, front='east') if False else None
    b.set(CX, 0, CZ, P['chis'])
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        b.set(CX + dx, 0, CZ + dz, P['solid'])
    # снаружи: коновязь, бочки, свет у ворот
    for x in (CX - 3, CX + 3):
        if free(x, 1, 0):
            lamp(x, 0)
    for x, z in ((1, 1), (27, 1), (1, 25), (27, 25)):
        if free(x, 1, z):
            lamp(x, z)
    for x, z in ((2, 2), (26, 2), (3, 1), (25, 1)):
        if free(x, 1, z) and depth(x, z) > 6.9:
            b.set(x, 1, z, 'barrel', facing='up' if x % 2 else 'north')
    for x, z in ((2, 24), (26, 24)):
        if depth(x, z) > 6.9:
            b.set(x, 1, z, 'hay_block', axis='y')
    return W, D


# ================= дом игрока =================
def house():
    W, D = 9, 11
    lot(W, D)
    X1, Z1, X2, Z2 = 1, 2, 7, 9
    MX = 4
    WH = 4
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.fill(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1, P['plank'] if NAT != 'desert' else 'smooth_sandstone')
    if NAT == 'mid':
        walls(X1, Z1, X2, Z2, 1, 2, 20)
        for y in (3, 4):
            for c in b.cells(X1, y, Z1, X2, y, Z2):
                if c[0] in (X1, X2) or c[2] in (Z1, Z2):
                    b.set(*c, 'calcite')
        posts(X1, Z1, X2, Z2, 1, WH, 'stripped_spruce_log', step=3)
        for x in range(X1, X2 + 1):
            b.set(x, WH, Z1, 'spruce_log', axis='x'); b.set(x, WH, Z2, 'spruce_log', axis='x')
        for z in range(Z1 + 1, Z2):
            b.set(X1, WH, z, 'spruce_log', axis='z'); b.set(X2, WH, z, 'spruce_log', axis='z')
    elif NAT == 'north':
        for y in range(1, WH + 1):
            for c in b.cells(X1, y, Z1, X2, y, Z2):
                if c[0] in (X1, X2):
                    b.set(*c, 'spruce_log', axis='z')
                elif c[2] in (Z1, Z2):
                    b.set(*c, 'spruce_log', axis='x')
        posts(X1, Z1, X2, Z2, 1, WH, 'dark_oak_log')
    else:
        walls(X1, Z1, X2, Z2, 1, WH, 20)
        posts(X1, Z1, X2, Z2, 1, WH, 'cut_sandstone')
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, WH, Z2 - 1, 'air')
    # дверь и крыльцо
    b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
    b.door(MX, 1, Z1, P['door'], 'north')
    b.set(MX, 0, 1, P['solid']); b.set(MX, 0, 0, P['solid'])
    b.set(MX - 1, 0, 1, P['solid']); b.set(MX + 1, 0, 1, P['solid'])
    b.stairs(MX - 1, 3, 1, P['pstair'], 'south', half='top'); b.stairs(MX + 1, 3, 1, P['pstair'], 'south', half='top')
    b.stairs(MX, 3, 1, P['pstair'], 'south', half='top')
    b.set(MX + 1, 3, 1, P['plank']); b.set(MX + 1, 2, 1, 'lantern', hanging='true')
    # окна со ставнями
    for (x, z, ax, out) in ((2, Z1, 'x', 'north'), (6, Z1, 'x', 'north'), (X1, 5, 'z', 'west'), (X2, 5, 'z', 'east'), (4, Z2, 'x', 'south')):
        b.set(x, 2, z, P['glass'])
        if ax == 'z':
            dx = -1 if out == 'west' else 1
            b.set(x + dx, 2, z - 1, P['trap'], facing=out, half='bottom', open='true')
            b.set(x + dx, 2, z + 1, P['trap'], facing=out, half='bottom', open='true')
            b.stairs(x + dx, 1, z, P['pstair'], 'east' if out == 'west' else 'west', half='top')
        elif out == 'south':
            b.stairs(x, 1, z + 1, P['pstair'], 'north', half='top')
    # крыша
    if NAT == 'desert':
        b.fill(X1, WH + 1, Z1, X2, WH + 1, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, WH + 2, z, 'cut_sandstone' if x % 2 else 'sandstone_wall')
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, WH + 2, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
        for z in (3, 5, 7, 8):
            b.set(X1 - 1, WH, z, 'acacia_trapdoor', facing='west', half='top', open='false') if False else None
            b.set(X1 - 1, WH, z, 'acacia_fence'); b.set(X2 + 1, WH, z, 'acacia_fence')
        for x, z, f in ((X1 - 1, Z1, 'east'), (X2 + 1, Z1, 'west'), (X1 - 1, Z2, 'east'), (X2 + 1, Z2, 'west')):
            b.set(x, 0, z, 'cut_sandstone'); b.set(x, 1, z, 'sandstone'); b.stairs(x, 2, z, 'sandstone_stairs', f)
        for x, f in ((X1, 'north'), (X2, 'north')):
            b.set(x, 0, Z2 + 1, 'cut_sandstone'); b.stairs(x, 1, Z2 + 1, 'sandstone_stairs', 'north')
        b.set(4, 3, 0, 'acacia_slab', type='top'); b.set(3, 3, 0, 'acacia_slab', type='top'); b.set(5, 3, 0, 'acacia_slab', type='top')
        b.set(3, 1, 0, 'acacia_fence'); b.set(3, 2, 0, 'acacia_fence'); b.set(5, 1, 0, 'acacia_fence'); b.set(5, 2, 0, 'acacia_fence')
        b.set(3, 0, 0, 'cut_sandstone'); b.set(5, 0, 0, 'cut_sandstone')
        # лестница на крышу, навес и подушки
        for y in range(1, WH + 1):
            b.set(X2 - 1, y, Z2 - 1, 'ladder', facing='north')
        b.set(X2 - 1, WH + 1, Z2 - 1, 'acacia_trapdoor', facing='north', half='top', open='false')
        for x, z in ((2, 4), (5, 4), (2, 7), (5, 7)):
            b.set(x, WH + 2, z, 'acacia_fence'); b.set(x, WH + 3, z, 'acacia_fence')
        for x in range(2, 6):
            for z in range(4, 8):
                b.set(x, WH + 4, z, 'orange_carpet' if (x + z) % 2 else 'yellow_carpet') if False else None
                b.set(x, WH + 4, z, 'orange_wool' if (x + z) % 2 else 'yellow_wool')
        b.set(3, WH + 2, 5, 'red_carpet'); b.set(4, WH + 2, 6, 'yellow_carpet'); b.set(3, WH + 3, 6, 'lantern', hanging='true') if False else None
        b.set(4, WH + 3, 5, 'lantern', hanging='true')
    else:
        b.fill(X1 + 1, WH + 1, Z1 + 1, X2 - 1, WH + 1, Z2 - 1, P['plank'])
        b.gable_roof(X1 - 1, WH + 1, Z1 - 1, X2 + 1, Z2 + 1, P['roof'] if NAT == 'north' else 'dark_oak_stairs', axis='z',
                     fill='spruce_planks')
        for x in range(X1 + 1, X2):
            for y in range(WH + 1, WH + 5):
                for z in (Z1, Z2):
                    if free(x, y, z) and abs(x - MX) < (WH + 4 - y):
                        b.set(x, y, z, 'spruce_planks')
        b.set(MX, WH + 2, Z1, 'glass_pane'); b.set(MX, WH + 2, Z2, 'glass_pane')
        # чердак: лестница, сундуки
        for y in range(1, WH + 2):
            b.set(X2 - 1, y, Z2 - 1, 'ladder', facing='north')
        b.set(2, WH + 2, 8, 'chest', facing='north'); b.set(2, WH + 2, 3, 'barrel', facing='up'); b.set(3, WH + 2, 3, 'hay_block', axis='y')
        b.set(5, WH + 2, 8, 'lantern')
        # труба
        cx = X2
        for y in range(1, WH + 6):
            b.set(cx, y, 6, 'bricks' if y > WH else 'stone_bricks' if NAT == 'mid' else 'cobbled_deepslate')
        b.set(cx, WH + 6, 6, 'campfire', lit='true') if False else None
        b.set(cx, WH + 6, 6, 'brick_wall')
    # убранство
    F.place(b, 'bed', 2, 1, 8, front='north', color=P['color'])
    b.set(3, 1, 8, 'chest', facing='north'); b.set(2, 1, 3, 'crafting_table'); b.set(2, 1, 4, 'furnace', facing='east')
    b.set(2, 1, 6, 'barrel', facing='up'); b.set(2, 2, 6, 'flower_pot') if False else None
    F.place(b, 'table', 5, 1, 5, front='north', wood=P['wood'])
    F.place(b, 'chair', 5, 1, 6, front='north', wood=P['wood'])
    b.set(6, 1, 3, 'chest', facing='south'); b.set(5, 1, 3, 'bookshelf') if False else None
    b.set(5, 1, 8, P['chis']) if False else None
    for x in (3, 4):
        for z in (4, 5, 6):
            b.set(x, 1, z, P['carpet'] if (x + z) % 2 else P['carpet2'])
    if NAT == 'desert':
        hang(4, WH, 5, 0) if False else None
        b.set(4, WH, 5, 'lantern', hanging='true'); b.set(3, WH, 8, 'lantern', hanging='true'); b.set(5, WH, 3, 'lantern', hanging='true')
    else:
        b.set(4, WH, 5, 'lantern', hanging='true'); b.set(3, WH, 8, 'lantern', hanging='true'); b.set(5, WH, 3, 'lantern', hanging='true')
        # очаг у трубы
        b.set(X2, 1, 6, 'campfire', lit='true'); b.set(X2, 2, 6, 'air')
        b.set(X2 + 1, 0, 6, P['solid']); b.set(X2 + 1, 1, 6, P['solid']); b.set(X2 + 1, 2, 6, P['solid']); b.stairs(X2 + 1, 3, 6, P['stair'], 'west')
    # двор: цветы, поленница, свет
    if NAT == 'desert':
        b.set(0, 1, 0, 'cut_sandstone'); b.set(0, 2, 0, 'sandstone_wall'); b.set(0, 3, 0, 'lantern')
        b.set(8, 1, 0, 'dead_bush'); b.set(2, 1, 0, 'flower_pot'); b.set(0, 1, 10, 'cactus') if False else None
        b.set(6, 1, 1, 'barrel', facing='up')
    else:
        lamp(0, 0)
        b.set(8, 1, 0, 'oxeye_daisy' if NAT == 'mid' else 'fern'); b.set(2, 1, 1, 'poppy' if NAT == 'mid' else 'cornflower')
        b.set(6, 1, 1, 'barrel', facing='up')
        b.set(0, 1, 10, P['log'], axis='x'); b.set(1, 1, 10, P['log'], axis='x'); b.set(0, 2, 10, P['log'], axis='x') if False else None
        b.set(8, 1, 10, 'composter')
    return W, D


# ================= портовый склад =================
# Образец: ганзейский пакгауз с краном-журавлём, у севера лодочный сарай-науст, у пустыни караван-сарай у воды.
def harbor():
    W, D = 13, 11
    lot(W, D)
    X1, Z1, X2, Z2 = 1, 2, 9, 9
    MX = 5
    WH = 4
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=4)
    if NAT == 'north':
        for y in range(1, WH + 1):
            for c in b.cells(X1, y, Z1, X2, y, Z2):
                if c[0] in (X1, X2):
                    b.set(*c, 'spruce_log', axis='z')
                elif c[2] in (Z1, Z2):
                    b.set(*c, 'spruce_log', axis='x')
        b.fill(X1, 1, Z1, X2, 1, Z1, P['solid']); b.fill(X1, 1, Z2, X2, 1, Z2, P['solid'])
        b.fill(X1, 1, Z1, X1, 1, Z2, P['solid']); b.fill(X2, 1, Z1, X2, 1, Z2, P['solid'])
        posts(X1, Z1, X2, Z2, 1, WH, 'dark_oak_log', step=4)
    elif NAT == 'mid':
        walls(X1, Z1, X2, Z2, 1, 2, 20)
        for y in (3, 4):
            for c in b.cells(X1, y, Z1, X2, y, Z2):
                if c[0] in (X1, X2) or c[2] in (Z1, Z2):
                    b.set(*c, 'bricks' if (c[0] + c[1] + c[2]) % 5 else 'granite')
        posts(X1, Z1, X2, Z2, 1, WH, 'stripped_spruce_log', step=4)
    else:
        walls(X1, Z1, X2, Z2, 1, WH, 20)
        posts(X1, Z1, X2, Z2, 1, WH, 'cut_sandstone', step=4)
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, WH, Z2 - 1, 'air')
    plinth(X1, Z1, X2, Z2, skip={(MX - 1, Z1 - 1), (MX, Z1 - 1), (MX + 1, Z1 - 1)})
    # ворота склада в два блока и калитка сбоку
    for x in (MX - 1, MX):
        for y in (1, 2, 3):
            b.set(x, y, Z1, 'air')
        b.set(x, 0, Z1 - 1, P['solid']); b.set(x, 0, 0, P['solid'])
    b.set(MX - 1, 1, Z1, P['wfence'].replace('_fence', '_fence_gate'), facing='north', open='false')
    b.set(MX, 1, Z1, P['wfence'].replace('_fence', '_fence_gate'), facing='north', open='false')
    b.stairs(MX - 2, 4, Z1 - 1, P['pstair'], 'south', half='top'); b.stairs(MX + 1, 4, Z1 - 1, P['pstair'], 'south', half='top')
    b.set(MX - 1, 4, Z1 - 1, P['pslab'], type='top'); b.set(MX, 4, Z1 - 1, P['pslab'], type='top')
    b.set(MX - 2, 1, Z1 - 1, P['wfence']); b.set(MX - 2, 2, Z1 - 1, P['wfence']); b.set(MX - 2, 3, Z1 - 1, P['wfence'])
    b.set(MX + 1, 1, Z1 - 1, P['wfence']); b.set(MX + 1, 2, Z1 - 1, P['wfence']); b.set(MX + 1, 3, Z1 - 1, P['wfence'])
    b.set(MX - 2, 0, Z1 - 1, P['solid']); b.set(MX + 1, 0, Z1 - 1, P['solid'])
    # окна
    for (x, z, out) in ((X1, 4, 'west'), (X1, 7, 'west'), (3, Z2, 'south'), (7, Z2, 'south'), (8, Z1, 'north'), (2, Z1, 'north')):
        b.set(x, 2, z, P['glass']); b.set(x, 3, z, P['glass'])
        if out == 'west':
            b.stairs(x - 1, 1, z, P['pstair'], 'east', half='top') if False else None
            b.set(x - 1, 3, z - 1, P['trap'], facing='west', half='bottom', open='true')
            b.set(x - 1, 3, z + 1, P['trap'], facing='west', half='bottom', open='true')
    # крыша
    if NAT == 'desert':
        b.fill(X1, WH + 1, Z1, X2, WH + 1, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, WH + 2, z, 'cut_sandstone' if x % 2 else 'sandstone_wall')
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, WH + 2, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
        for z in (3, 5, 7):
            b.set(X1 - 1, WH, z, 'acacia_fence')
        b.dome(MX, WH + 2, 6, 2, 'oxidized_cut_copper') if False else None
        # тюки и кувшины на крыше под навесом
        for x, z in ((3, 4), (7, 4), (3, 7), (7, 7)):
            b.set(x, WH + 2, z, 'acacia_fence'); b.set(x, WH + 3, z, 'acacia_fence')
        for x in range(3, 8):
            for z in range(4, 8):
                b.set(x, WH + 4, z, 'cyan_wool' if (x + z) % 2 else 'white_wool')
        b.set(4, WH + 2, 5, 'barrel', facing='up'); b.set(5, WH + 2, 6, 'decorated_pot'); b.set(6, WH + 2, 5, 'hay_block', axis='y')
        b.set(5, WH + 3, 5, 'lantern', hanging='true')
        for y in range(1, WH + 1):
            b.set(X2 - 1, y, Z2 - 1, 'ladder', facing='north')
        b.set(X2 - 1, WH + 1, Z2 - 1, 'acacia_trapdoor', facing='north', half='top', open='false')
    else:
        b.fill(X1 + 1, WH + 1, Z1 + 1, X2 - 1, WH + 1, Z2 - 1, P['plank'])
        b.gable_roof(X1 - 1, WH + 1, Z1 - 1, X2 + 1, Z2 + 1, P['roof'] if NAT == 'north' else 'dark_oak_stairs', axis='x', fill='spruce_planks')
        for z in range(Z1 + 1, Z2):
            for y in range(WH + 1, WH + 6):
                for x in (X1, X2):
                    if free(x, y, z) and abs(z - 5.5) < (WH + 5 - y):
                        b.set(x, y, z, 'spruce_planks')
        b.set(X1, WH + 2, 5, 'glass_pane'); b.set(X1, WH + 2, 6, 'glass_pane')
        # чердак с товаром
        for y in range(1, WH + 1):
            b.set(X2 - 1, y, Z2 - 1, 'ladder', facing='north')
        b.set(X2 - 1, WH + 1, Z2 - 1, P['trap'], facing='north', half='top', open='false')
        b.set(2, WH + 2, 5, 'barrel', facing='up'); b.set(3, WH + 2, 6, 'chest', facing='north'); b.set(5, WH + 2, 5, 'hay_block', axis='y')
        b.set(6, WH + 2, 6, 'barrel', facing='north'); b.set(4, WH + 2, 6, 'lantern')
        # люк чердака с балкой над краном
        b.set(X2, WH + 2, 5, 'air'); b.set(X2, WH + 2, 6, 'air')
        b.set(X2, WH + 2, 5, P['trap'], facing='east', half='bottom', open='true'); b.set(X2, WH + 2, 6, P['trap'], facing='east', half='bottom', open='true')
    # кран: столб, стрела, цепь с грузом, площадка
    KX, KZ = 11, 6
    b.fill(10, -1, 3, 12, 0, 9, P['solid'])
    b.scatter(b.cells(10, 0, 3, 12, 0, 9), [(P['plank'], 3), (P['solid'], 1)], seed=8)
    b.pillar(KX, KZ, 1, 6, P['log'])
    b.set(KX, 7, KZ, P['log'], axis='z')
    for z in (KZ - 1, KZ - 2, KZ - 3):
        b.set(KX, 7, z, P['log'], axis='z')
    b.set(KX, 7, KZ + 1, P['log'], axis='z')
    b.stairs(KX, 6, KZ - 1, P['pstair'], 'south', half='top'); b.stairs(KX, 6, KZ + 1, P['pstair'], 'north', half='top')
    if KIND == 'harborc':
        # работающий кран Create (ответ 117): канатный шкив на конце стрелы, вал вниз по мачте, ручка у настила; груз под шкивом едет вниз и вверх
        b.set(KX, 7, KZ - 3, 'create:rope_pulley', axis='x')
        b.set(KX, 6, KZ - 3, 'barrel', facing='up')
        b.set(KX - 1, 7, KZ - 3, 'create:gearbox', axis='z')
        for y in range(2, 7):
            b.set(KX - 1, y, KZ - 3, 'create:shaft', axis='y')
        b.set(KX - 1, 1, KZ - 3, 'create:gearbox', axis='x')
        b.set(KX - 1, 1, KZ - 2, 'create:hand_crank', facing='south')
    else:
        for y in (6, 5, 4):
            b.set(KX, y, KZ - 3, 'chain', axis='y')
        b.set(KX, 3, KZ - 3, 'barrel', facing='up')
    b.set(KX, 8, KZ, 'lantern')
    b.set(10, 1, 8, 'barrel', facing='up'); b.set(11, 1, 8, 'barrel', facing='up'); b.set(10, 2, 8, 'barrel', facing='north')
    b.set(12, 1, 8, 'hay_block', axis='y'); b.set(12, 1, 4, 'composter'); b.set(10, 1, 9, P['wfence']); b.set(10, 2, 9, 'lantern')
    b.set(12, 1, 9, 'chest', facing='north')
    # убранство склада: ряды бочек и ящиков, конторка, весы
    for z in (3, 4, 6, 7):
        b.set(2, 1, z, 'barrel', facing='up' if z % 2 else 'east')
    b.set(2, 2, 3, 'barrel', facing='east'); b.set(2, 1, 8, 'chest', facing='east'); b.set(2, 2, 7, 'lantern')
    for x in (4, 5, 6):
        b.set(x, 1, 8, 'chest' if x != 5 else 'barrel', facing='north')
    b.set(4, 2, 8, 'barrel', facing='north'); b.set(6, 2, 8, 'hay_block', axis='y')
    F.place(b, 'desk', 8, 1, 4, front='west', wood=P['wood']) if False else None
    b.set(8, 1, 4, 'lectern', facing='west'); b.set(8, 1, 5, 'cartography_table'); b.set(8, 1, 6, 'smithing_table') if False else None
    b.set(8, 1, 6, 'barrel', facing='up'); b.set(8, 2, 6, 'lantern')
    b.set(8, 1, 3, 'composter') if False else None
    for x in (4, 5, 6):
        for z in (4, 5, 6):
            b.set(x, 1, z, P['carpet'] if (x + z) % 2 else P['carpet2'])
    b.set(4, WH, 5, 'lantern', hanging='true'); b.set(6, WH, 7, 'lantern', hanging='true'); b.set(3, WH, 3, 'lantern', hanging='true')
    col = P['banner']
    b.set(MX - 2, 3, Z1 - 1, P['wfence']); b.set(X2, 3, Z1 - 1, col + '_wall_banner', facing='north')
    # двор
    if NAT == 'desert':
        b.set(0, 1, 0, 'cut_sandstone'); b.set(0, 2, 0, 'sandstone_wall'); b.set(0, 3, 0, 'lantern')
        b.set(12, 1, 0, 'cut_sandstone'); b.set(12, 2, 0, 'sandstone_wall'); b.set(12, 3, 0, 'lantern')
        b.set(0, 1, 10, 'dead_bush')
    else:
        lamp(0, 0); lamp(12, 0)
        b.set(0, 1, 10, P['log'], axis='x'); b.set(1, 1, 10, P['log'], axis='x'); b.set(8, 1, 0, 'fern' if NAT == 'north' else 'oxeye_daisy')
    return W, D

# ================= таверна =================
# Образец: постоялый двор у дороги. Срединные земли: каменный низ и фахверковый верх с выносом над входом.
# Север: сруб с тёмными столбами под крутой кровлей. Пустыня: хан в два этажа с балконом и плоской крышей под навесом.
# Внизу зал со стойкой, очагом и столами, наверху комнаты для гостей. Трактирщик стоит за стойкой (клетка 8, 12).
def tavern():
    W, D = 15, 16
    lot(W, D)
    X1, Z1, X2, Z2 = 2, 3, 12, 13
    MX = 7
    J = 0 if NAT == 'desert' else 1
    UZ = Z1 - J
    pl = P['plank']
    opp = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}

    def win(x, y, z, out):
        # окно с подоконником и ставнями
        b.set(x, y, z, P['glass'])
        dx, dz = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}[out]
        ox, oz = x + dx, z + dz
        if free(ox, y - 1, oz):
            b.stairs(ox, y - 1, oz, P['pstair'], opp[out], half='top')
        px, pz = (1, 0) if dz else (0, 1)
        for k in (-1, 1):
            if free(ox + px * k, y, oz + pz * k):
                b.set(ox + px * k, y, oz + pz * k, P['trap'], facing=out, half='bottom', open='true')

    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=91)
    # нижний этаж
    if NAT == 'north':
        for y in range(1, 5):
            for c in b.cells(X1, y, Z1, X2, y, Z2):
                if c[0] in (X1, X2):
                    b.set(*c, 'spruce_log', axis='z')
                elif c[2] in (Z1, Z2):
                    b.set(*c, 'spruce_log', axis='x')
        posts(X1, Z1, X2, Z2, 1, 4, 'dark_oak_log', step=5)
    else:
        walls(X1, Z1, X2, Z2, 1, 4, 90)
        posts(X1, Z1, X2, Z2, 1, 4, P['strip'] if NAT == 'mid' else 'cut_sandstone', step=5)
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, 4, Z2 - 1, 'air')
    # перекрытие и пояс балок
    b.fill(X1, 5, UZ, X2, 5, Z2, pl)
    for x in range(X1, X2 + 1):
        for z in (UZ, Z2):
            b.set(x, 5, z, P['log'], axis='x') if NAT != 'desert' else b.set(x, 5, z, 'cut_sandstone')
    for z in range(UZ + 1, Z2):
        for x in (X1, X2):
            b.set(x, 5, z, P['log'], axis='z') if NAT != 'desert' else b.set(x, 5, z, 'cut_sandstone')
    # верхний этаж
    if NAT == 'mid':
        for y in range(6, 9):
            for c in b.cells(X1, y, UZ, X2, y, Z2):
                if c[0] in (X1, X2) or c[2] in (UZ, Z2):
                    b.set(*c, 'calcite')
        posts(X1, UZ, X2, Z2, 6, 8, 'stripped_spruce_log', step=5)
        for z in (Z1 + 2, Z2 - 3):
            b.pillar(X1, z, 6, 8, 'stripped_spruce_log'); b.pillar(X2, z, 6, 8, 'stripped_spruce_log')
    elif NAT == 'north':
        walls(X1, UZ, X2, Z2, 6, 8, 95)
        posts(X1, UZ, X2, Z2, 6, 8, 'dark_oak_log', step=5)
    else:
        for y in range(6, 9):
            for c in b.cells(X1, y, UZ, X2, y, Z2):
                if c[0] in (X1, X2) or c[2] in (UZ, Z2):
                    b.set(*c, 'smooth_sandstone' if y < 8 else 'cut_sandstone')
        posts(X1, UZ, X2, Z2, 6, 8, 'chiseled_sandstone', step=5)
    b.fill(X1 + 1, 6, UZ + 1, X2 - 1, 8, Z2 - 1, 'air')
    # вход
    b.set(MX, 1, Z1, 'air'); b.set(MX, 2, Z1, 'air')
    b.door(MX, 1, Z1, P['door'], 'north')
    for z in range(0, Z1):
        b.set(MX, 0, z, P['solid'])
    b.set(MX - 1, 0, Z1 - 1, P['solid']); b.set(MX + 1, 0, Z1 - 1, P['solid'])
    # окна
    for x in (4, 10):
        win(x, 2, Z1, 'north'); win(x, 2, Z2, 'south')
    for z in (6,):
        win(X1, 2, z, 'west')
    for z in (5, 11):
        win(X2, 2, z, 'east')
    for x in (5, 9):
        win(x, 7, UZ, 'north'); win(x, 7, Z2, 'south')
    for z in (5, 10):
        win(X1, 7, z, 'west')
    for z in (4, 7, 11):
        win(X2, 7, z, 'east')
    # труба с очагом у восточной стены
    cz = 8
    top = 14 if J else 11
    for y in range(0, top + 1):
        b.set(X2 + 1, y, cz, P['solid'] if y < 5 else ('bricks' if NAT != 'desert' else 'cut_sandstone'))
    b.set(X2 + 1, top + 1, cz, 'brick_wall' if NAT != 'desert' else 'sandstone_wall')
    b.set(X2, 1, cz, 'campfire', lit='true'); b.set(X2, 2, cz, 'air'); b.set(X2, 3, cz, P['chis'])
    b.set(X2, 0, cz, 'bricks')
    b.stairs(X2 + 1, 1, cz - 1, P['stair'], 'south'); b.stairs(X2 + 1, 1, cz + 1, P['stair'], 'north')
    b.set(X2 - 1, 1, cz - 1, 'iron_bars'); b.set(X2 - 1, 1, cz + 1, 'iron_bars')
    # крыша
    if J:
        b.fill(X1 + 1, 9, UZ + 1, X2 - 1, 9, Z2 - 1, pl)
        rs = P['roof'] if NAT == 'north' else 'dark_oak_stairs'
        keep = {(X2 + 1, y, cz): b.get(X2 + 1, y, cz) for y in range(9, top + 2)}
        b.gable_roof(X1 - 1, 9, UZ - 1, X2 + 1, Z2 + 1, rs, axis='z', fill='spruce_planks' if NAT == 'north' else 'calcite')
        for (x, y, z), v in keep.items():
            b.blocks[(x, y, z)] = v
        for z in (UZ, Z2):
            b.pillar(MX, z, 9, 13, 'stripped_spruce_log' if NAT == 'mid' else 'dark_oak_log')
            b.set(MX - 2, 10, z, P['glass']); b.set(MX + 2, 10, z, P['glass'])
        # коньковые украшения
        for z in (UZ - 1, Z2 + 1):
            b.set(MX, 16, z, P['wfence'])
        if NAT == 'north':
            b.stairs(MX, 16, UZ - 1, 'dark_oak_stairs', 'south'); b.stairs(MX, 16, Z2 + 1, 'dark_oak_stairs', 'north')
        # выносы под верхним этажом
        for x in (X1, 5, 9, X2):
            b.stairs(x, 4, UZ, P['pstair'], 'south', half='top')
        b.set(MX - 1, 4, UZ, 'lantern', hanging='true'); b.set(MX + 1, 4, UZ, 'lantern', hanging='true')
    else:
        b.fill(X1, 9, Z1, X2, 9, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, 10, z, 'cut_sandstone' if x % 2 == 0 else 'sandstone_wall')
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, 10, z, 'cut_sandstone' if z % 2 else 'sandstone_wall')
        # балкон над входом
        for x in range(4, 11):
            b.set(x, 5, Z1 - 1, 'acacia_planks'); b.set(x, 6, Z1 - 1, 'acacia_fence'); b.set(x, 8, Z1 - 1, 'acacia_slab', type='top')
        for x in (4, 10):
            b.pillar(x, Z1 - 1, 1, 4, 'acacia_fence'); b.set(x, 7, Z1 - 1, 'acacia_fence'); b.set(x, 0, Z1 - 1, 'cut_sandstone')
        b.set(MX, 6, Z1, 'air'); b.set(MX, 7, Z1, 'air'); b.door(MX, 6, Z1, P['door'], 'north')
        b.set(MX - 1, 4, Z1 - 1, 'lantern', hanging='true'); b.set(MX + 1, 4, Z1 - 1, 'lantern', hanging='true')
        # балки под крышей наружу
        for z in (4, 6, 10, 12):
            b.set(X1 - 1, 8, z, 'acacia_fence'); b.set(X2 + 1, 8, z, 'acacia_fence')
        # навес на крыше
        for x, z in ((4, 5), (9, 5), (4, 10), (9, 10)):
            b.set(x, 10, z, 'acacia_fence'); b.set(x, 11, z, 'acacia_fence')
        for x in range(4, 10):
            for z in range(5, 11):
                b.set(x, 12, z, 'orange_wool' if (x + z) % 2 else 'yellow_wool')
        b.set(6, 10, 7, 'red_carpet'); b.set(7, 10, 8, 'yellow_carpet'); b.set(6, 10, 8, 'orange_carpet'); b.set(7, 10, 7, 'lantern')
        b.set(5, 10, 9, 'barrel', facing='up'); b.set(8, 10, 6, 'flower_pot')
    # знамя и вывеска у входа
    b.set(5, 3, Z1 - 1, P['banner'] + '_wall_banner', facing='north')
    b.set(9, 3, Z1 - 1, P['banner'] + '_wall_banner', facing='north')
    # зал: стойка, полки, столы, табуреты
    F.place(b, 'bar_counter', 8, 1, 10, front='north', wood=P['wood'])
    b.set(6, 2, 10, 'candle', candles=3, lit='true'); b.set(10, 2, 10, 'flower_pot'); b.set(8, 2, 10, 'candle', candles=1, lit='true')
    for x in range(6, 11):
        b.set(x, 3, Z2 - 1, P['pslab'], type='top')
    b.set(6, 4, Z2 - 1, 'flower_pot'); b.set(8, 4, Z2 - 1, 'candle', candles=2, lit='false'); b.set(10, 4, Z2 - 1, 'flower_pot')
    for x in (7, 9):
        F.place(b, 'stool', x, 1, 9, wood=P['wood'])
    for x, z in ((5, 5), (9, 5), (5, 8)):
        F.place(b, 'table', x, 1, z, wood=P['wood'])
        b.stairs(x - 1, 1, z, P['pstair'], 'west'); b.stairs(x + 1, 1, z, P['pstair'], 'east')
    b.set(9, 1, 4, P['pslab'], type='bottom'); b.set(10, 1, 4, P['pslab'], type='bottom') if False else None
    for z in (4, 5, 6):
        b.set(MX, 1, z, P['carpet'])
    for x, z in ((10, 7), (10, 8), (10, 9), (11, 7), (11, 9)):
        b.set(x, 1, z, P['carpet2'] if (x + z) % 2 else P['carpet'])
    b.set(11, 1, 4, 'chest', facing='west'); b.set(3, 1, 4, 'barrel', facing='up'); b.set(3, 2, 4, 'barrel', facing='east')
    b.set(3, 1, 5, 'barrel', facing='up')
    for x, z in ((5, 6), (9, 7), (7, 8), (4, 11), (10, 12), (4, 4)):
        b.set(x, 4, z, 'lantern', hanging='true')
    # лестница наверх вдоль западной стены
    b.fill(3, 5, 9, 3, 5, 12, 'air')
    for i, z in enumerate(range(12, 7, -1)):
        b.stairs(3, 1 + i, z, P['pstair'], 'north')
        if i:
            b.stairs(3, i, z, P['pstair'], 'south', half='top')
    b.set(3, 1, 9, 'barrel', facing='up'); b.set(3, 1, 8, 'barrel', facing='east'); b.set(3, 2, 8, 'barrel', facing='up')
    for z in range(8, 13):
        b.set(4, 6, z, P['wfence'])
    # комнаты гостей
    col = P['color']
    for z in (4, 7, 10):
        b.bed(10, 6, z, col + '_bed', 'east')
        b.set(11, 6, z + 1, 'barrel', facing='west'); b.set(11, 7, z + 1, 'lantern')
        b.set(9, 6, z + 1, 'chest', facing='west')
    for z in (6, 9):
        for x in (9, 10, 11):
            b.pillar(x, z, 6, 8, pl)
        b.set(8, 8, z, P['pslab'], type='top')
    b.set(9, 6, 5, 'air'); b.set(9, 6, 8, 'air'); b.set(9, 6, 11, 'air')
    b.set(11, 6, 5, 'barrel', facing='west'); b.set(11, 6, 8, 'barrel', facing='west'); b.set(11, 6, 11, 'barrel', facing='west')
    for x in (6, 8):
        b.bed(x, 6, 11, 'white_bed', 'south')
    b.set(7, 6, 12, 'barrel', facing='north'); b.set(7, 7, 12, 'lantern')
    b.set(5, 6, 12, 'chest', facing='north')
    F.place(b, 'table', 5, 6, 5, wood=P['wood'])
    b.stairs(4, 6, 5, P['pstair'], 'west'); b.stairs(6, 6, 5, P['pstair'], 'east')
    b.set(3, 6, UZ + 1, 'bookshelf'); b.set(3, 7, UZ + 1, 'bookshelf'); b.set(4, 6, UZ + 1, 'barrel', facing='south')
    for z in range(4, 12):
        b.set(7 if z < 10 else 7, 6, z, P['carpet']) if free(7, 6, z) and z < 10 else None
    for x, z in ((5, 7), (8, 4), (8, 8), (5, 10)):
        b.set(x, 8, z, 'lantern', hanging='true')
    # лаз на чердак или на крышу
    for y in range(6, 10):
        b.set(11, y, 12, 'ladder', facing='north')
    if J:
        b.set(11, 10, 12, 'ladder', facing='north') if False else None
        b.set(5, 10, 5, 'barrel', facing='up'); b.set(5, 10, 6, 'hay_block', axis='y'); b.set(6, 10, 10, 'chest', facing='north')
        b.set(8, 10, 7, 'hay_block', axis='x'); b.set(9, 10, 4, 'barrel', facing='south'); b.set(7, 10, 11, 'lantern'); b.set(7, 10, 4, 'lantern')
        b.set(4, 10, 9, 'barrel', facing='up')
    else:
        b.set(11, 9, 12, 'ladder', facing='north')
    # двор: коновязь, поилка, лавка, бочки, поленница
    plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1), (MX - 1, Z1 - 1), (MX + 1, Z1 - 1)})
    for z in (6, 7, 8, 9):
        b.set(0, 1, z, P['wfence'])
    b.set(0, 2, 6, P['wfence']); b.set(0, 2, 9, P['wfence'])
    b.set(0, 1, 5, 'water_cauldron', level=3); b.set(0, 1, 11, 'hay_block', axis='y'); b.set(0, 1, 12, 'hay_block', axis='x')
    b.set(0, 2, 12, 'hay_block', axis='x') if False else None
    b.set(3, 1, 1, P['pslab'], type='bottom'); b.set(4, 1, 1, P['pslab'], type='bottom')
    b.set(10, 1, 1, 'barrel', facing='up'); b.set(11, 1, 1, 'barrel', facing='up'); b.set(11, 2, 1, 'barrel', facing='north')
    if NAT == 'desert':
        for x, z in ((0, 0), (14, 0), (14, 15), (0, 15)):
            b.set(x, 1, z, 'cut_sandstone'); b.set(x, 2, z, 'sandstone_wall'); b.set(x, 3, z, 'lantern')
        b.set(14, 1, 5, 'dead_bush'); b.set(14, 1, 11, 'flower_pot')
    else:
        lamp(0, 0); lamp(14, 0); lamp(14, 15); lamp(0, 15)
        b.set(14, 1, 5, 'fern' if NAT == 'north' else 'oxeye_daisy'); b.set(14, 1, 11, 'fern' if NAT == 'north' else 'poppy')
        b.set(4, 1, 15, P['log'], axis='x'); b.set(5, 1, 15, P['log'], axis='x'); b.set(6, 1, 15, P['log'], axis='x')
        b.set(5, 2, 15, P['log'], axis='x')
    b.set(9, 1, 15, 'composter'); b.set(10, 1, 15, 'barrel', facing='up')
    return W, D

# ================= кладбище =================
# Погост за оградой: ряды могил с плитами (на плитах таблички, мод пишет на них имена погибших), склеп в глубине, скамья и фонари.
# Срединные земли: каменные плиты и склеп под черепицей. Север: рунные камни и курган. Пустыня: стелы из песчаника и гробница с куполом.
def graveyard():
    W, D = 13, 14
    lot(W, D)
    MX = 6
    soil = 'sand' if NAT == 'desert' else 'coarse_dirt'
    stone = {'mid': 'mossy_cobblestone', 'north': 'cobbled_deepslate', 'desert': 'cut_sandstone'}[NAT]
    alt = {'mid': 'cracked_stone_bricks', 'north': 'polished_deepslate', 'desert': 'sandstone'}[NAT]
    alt2 = {'mid': 'andesite', 'north': 'mossy_cobblestone', 'desert': 'smooth_sandstone'}[NAT]
    cap = {'mid': 'stone_brick_slab', 'north': 'cobbled_deepslate_slab', 'desert': 'sandstone_slab'}[NAT]
    sign = {'mid': 'spruce', 'north': 'dark_oak', 'desert': 'acacia'}[NAT] + '_wall_sign'
    # ограда с воротами
    for x in range(W):
        for z in (0, D - 1):
            if z == 0 and abs(x - MX) <= 1:
                continue
            b.set(x, 1, z, P['fence'] if x % 4 else P['log'])
            if x % 4 == 0:
                b.set(x, 2, z, P['fence'])
    for z in range(1, D - 1):
        for x in (0, W - 1):
            b.set(x, 1, z, P['fence'] if z % 4 else P['solid'])
            if z % 4 == 0:
                b.set(x, 2, z, P['fence'])
    for x in (MX - 2, MX + 2):
        b.set(x, 1, 0, P['solid']); b.set(x, 2, 0, P['solid']); b.set(x, 3, 0, P['chis']); b.set(x, 4, 0, 'lantern')
    for x in (MX - 1, MX, MX + 1):
        b.set(x, 3, 0, P['slab'], type='top')
    b.set(MX - 1, 1, 0, P['wfence'] + '_gate', facing='north', open='true') if False else None
    # дорожка
    for z in range(0, 9):
        b.set(MX, 0, z, 'gravel' if NAT != 'desert' else 'smooth_sandstone')
    for x in range(2, 11):
        b.set(x, 0, 6, 'gravel' if NAT != 'desert' else 'smooth_sandstone') if x != MX else None
    # могилы: плита с табличкой и холмик перед ней
    n = 0
    for z in (4, 8):
        for x in (2, 4, 8, 10):
            b.set(x, 0, z, P['solid'])
            b.set(x, 1, z, [P['chis'], stone, alt, stone, alt2, P['chis'], stone, alt][n])
            if n % 2 == 0:
                b.set(x, 2, z, cap, type='bottom')
            b.set(x, 1, z - 1, sign, facing='north')
            b.set(x, 0, z - 1, soil); b.set(x, 0, z - 2, soil)
            flower = [None, 'poppy', None, 'oxeye_daisy', 'cornflower', None, 'azure_bluet', None][n] if NAT != 'desert' else [None, 'dead_bush', None, None, 'dead_bush', None, None, None][n]
            if flower:
                b.set(x, 1, z - 2, flower)
            n += 1
    # склеп в глубине
    X1, Z1, X2, Z2 = 4, 9, 8, 12
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    walls(X1, Z1, X2, Z2, 1, 3, 120)
    posts(X1, Z1, X2, Z2, 1, 3, P['chis'])
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, 3, Z2 - 1, 'air')
    b.set(MX, 1, Z1, 'iron_bars'); b.set(MX, 2, Z1, 'iron_bars')
    b.set(MX - 1, 2, Z1, P['fence']) if False else None
    b.set(MX, 1, Z2 - 1, P['chis']); b.set(MX, 2, Z2 - 1, P['slab'], type='bottom')
    b.set(MX - 1, 1, Z2 - 1, 'candle', candles=3, lit='true'); b.set(MX + 1, 1, Z2 - 1, 'candle', candles=2, lit='true')
    b.set(MX, 3, Z1 + 1, 'lantern', hanging='true')
    if NAT == 'desert':
        b.fill(X1, 4, Z1, X2, 4, Z2, 'smooth_sandstone')
        b.fill(X1 + 1, 5, Z1 + 1, X2 - 1, 5, Z2 - 1, 'cut_sandstone')
        b.set(MX, 6, Z1 + 1, 'smooth_sandstone_slab', type='bottom'); b.set(MX, 6, Z1 + 2, 'smooth_sandstone_slab', type='bottom')
        for x in (X1, X2):
            for z in (Z1, Z2):
                b.set(x, 5, z, 'sandstone_wall')
    elif NAT == 'north':
        # курган: дёрн поверх каменного свода
        b.fill(X1, 4, Z1, X2, 4, Z2, 'cobbled_deepslate')
        b.fill(X1, 5, Z1, X2, 5, Z2, 'grass_block')
        b.fill(X1 + 1, 6, Z1 + 1, X2 - 1, 6, Z2 - 1, 'grass_block')
        for x in (X1 - 1, X2 + 1):
            for z in range(Z1, Z2 + 1):
                b.set(x, 1, z, 'grass_block'); b.stairs(x, 2, z, 'cobbled_deepslate_stairs', 'east' if x < X1 else 'west')
        b.set(MX, 7, Z1 + 1, 'fern'); b.set(MX + 1, 7, Z1 + 2, 'short_grass')
    else:
        b.fill(X1 + 1, 4, Z1 + 1, X2 - 1, 4, Z2 - 1, P['solid'])
        b.gable_roof(X1 - 1, 4, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='z', fill='stone_bricks')
    b.stairs(MX - 1, 3, Z1 - 1, P['stair'], 'south', half='top') if free(MX - 1, 3, Z1 - 1) else None
    b.stairs(MX + 1, 3, Z1 - 1, P['stair'], 'south', half='top') if free(MX + 1, 3, Z1 - 1) else None
    plinth(X1, Z1, X2, Z2, skip={(MX, Z1 - 1)})
    # две могилы у склепа, скамья, фонари
    for x in (2, 10):
        b.set(x, 0, 12, P['solid']); b.set(x, 1, 12, P['chis']); b.set(x, 1, 11, sign, facing='north')
        b.set(x, 0, 11, soil); b.set(x, 0, 10, soil)
    b.set(1, 1, 6, P['pslab'], type='bottom') if False else None
    b.stairs(11, 1, 6, P['pstair'], 'east'); b.stairs(1, 1, 6, P['pstair'], 'west')
    for x, z in ((1, 1), (11, 1), (1, 9), (11, 9)):
        if NAT == 'desert':
            b.set(x, 1, z, 'sandstone_wall'); b.set(x, 2, z, 'lantern')
        else:
            b.set(x, 1, z, P['wfence']); b.set(x, 2, z, P['wfence']); b.set(x, 3, z, 'lantern')
    if NAT != 'desert':
        b.set(1, 1, 12, 'fern'); b.set(11, 1, 3, 'short_grass'); b.set(3, 1, 10, 'short_grass'); b.set(9, 1, 2, 'fern')
    return W, D


# ================= места у дорог =================
def milestone():
    # верстовой столб: камень с табличками к дороге и от неё, фонарь, мощёный пятачок
    W, D = 5, 5
    lot(W, D)
    pave = {'mid': ['cobblestone', 'gravel', 'mossy_cobblestone'], 'north': ['cobbled_deepslate', 'gravel', 'coarse_dirt'], 'desert': ['smooth_sandstone', 'cut_sandstone', 'sandstone']}[NAT]
    sign = {'mid': 'spruce', 'north': 'dark_oak', 'desert': 'acacia'}[NAT] + '_wall_sign'
    for x in range(1, 4):
        for z in range(0, 4):
            b.set(x, 0, z, pave[(x * 3 + z * 5) % 3])
    b.set(2, 0, 2, P['solid'])
    if NAT == 'north':
        # рунный камень: грубый валун с резным верхом
        b.set(2, 1, 2, 'mossy_cobblestone'); b.set(2, 2, 2, 'cobbled_deepslate'); b.set(2, 3, 2, 'chiseled_deepslate')
        b.set(2, 4, 2, 'cobbled_deepslate_wall'); b.set(2, 5, 2, 'lantern')
        b.stairs(1, 1, 2, 'cobbled_deepslate_stairs', 'east'); b.stairs(3, 1, 2, 'cobbled_deepslate_stairs', 'west')
        b.stairs(2, 1, 3, 'cobbled_deepslate_stairs', 'north')
    elif NAT == 'desert':
        # обелиск из песчаника
        b.set(2, 1, 2, 'cut_sandstone'); b.set(2, 2, 2, 'smooth_sandstone'); b.set(2, 3, 2, 'chiseled_sandstone')
        b.set(2, 4, 2, 'sandstone_wall'); b.set(2, 5, 2, 'lantern')
        b.stairs(1, 1, 2, 'sandstone_stairs', 'east'); b.stairs(3, 1, 2, 'sandstone_stairs', 'west')
        b.stairs(2, 1, 3, 'sandstone_stairs', 'north')
    else:
        b.set(2, 1, 2, 'stone_bricks'); b.set(2, 2, 2, 'mossy_stone_bricks'); b.set(2, 3, 2, 'chiseled_stone_bricks')
        b.set(2, 4, 2, 'stone_brick_wall'); b.set(2, 5, 2, 'lantern')
        b.stairs(1, 1, 2, 'stone_brick_stairs', 'east'); b.stairs(3, 1, 2, 'stone_brick_stairs', 'west')
        b.stairs(2, 1, 3, 'cobblestone_stairs', 'north')
    b.set(2, 2, 1, sign, facing='north'); b.set(2, 3, 1, sign, facing='north')
    # тыльная опора и валуны рядом
    rock = {'mid': ['polished_andesite', 'andesite', 'tuff'], 'north': ['polished_deepslate', 'tuff', 'andesite'], 'desert': ['sandstone', 'terracotta', 'red_sandstone']}[NAT]
    b.set(2, 1, 3, rock[0]); b.set(0, 1, 3, rock[1]); b.set(0, 0, 3, rock[1]); b.set(3, 1, 4, rock[2]); b.set(3, 0, 4, rock[2])
    b.set(0, 1, 2, rock[1]); b.set(0, 2, 3, rock[1]); b.set(2, 1, 4, rock[0]); b.set(2, 2, 3, rock[0]); b.set(4, 1, 2, rock[2]); b.set(4, 0, 2, rock[2])
    # скамья путника и зелень
    b.stairs(0, 1, 3, P['pstair'], 'east') if False else None
    b.set(4, 1, 3, P['pslab'], type='bottom'); b.set(4, 1, 4, P['pslab'], type='bottom')
    if NAT == 'desert':
        b.set(0, 1, 4, 'dead_bush'); b.set(0, 1, 1, 'dead_bush')
    else:
        b.set(0, 1, 4, 'fern'); b.set(0, 1, 1, 'short_grass'); b.set(1, 1, 4, 'oxeye_daisy' if NAT == 'mid' else 'fern')
    return W, D


def shrine():
    # придорожное святилище: алтарь под навесом, свечи, скамья
    W, D = 7, 7
    lot(W, D)
    MX = 3
    pave = 'smooth_sandstone' if NAT == 'desert' else 'gravel'
    for z in range(0, 3):
        b.set(MX, 0, z, pave)
    b.fill(1, 0, 3, 5, 0, 5, P['solid'])
    for x, z in ((1, 3), (5, 3), (2, 4), (4, 5)):
        b.set(x, 0, z, {'mid': 'mossy_stone_bricks', 'north': 'polished_deepslate', 'desert': 'smooth_sandstone'}[NAT])
    # алтарь
    b.set(MX, 1, 5, P['chis']); b.set(MX, 2, 5, P['slab'], type='bottom')
    b.set(MX - 1, 1, 5, P['solid']); b.set(MX + 1, 1, 5, P['solid'])
    b.set(MX - 1, 2, 5, 'candle', candles=3, lit='true'); b.set(MX + 1, 2, 5, 'candle', candles=2, lit='true')
    if NAT == 'north':
        # круг стоячих камней вокруг алтаря
        for x, z, h in ((1, 3, 3), (5, 3, 2), (1, 5, 2), (5, 5, 3), (3, 6, 4)):
            for y in range(1, h + 1):
                b.set(x, y, z, ['cobbled_deepslate', 'mossy_cobblestone', 'stone', 'andesite'][(y + x) % 4] if y < h else 'chiseled_deepslate')
        b.set(1, 4, 3, 'cobbled_deepslate_slab', type='bottom'); b.set(5, 4, 5, 'cobbled_deepslate_slab', type='bottom')
        b.set(3, 5, 6, 'cobbled_deepslate_wall'); b.set(3, 6, 6, 'lantern')
        b.set(MX, 1, 3, 'campfire', lit='false') if False else None
        b.set(0, 1, 6, 'fern'); b.set(6, 1, 4, 'short_grass'); b.set(5, 1, 1, 'fern'); b.set(1, 1, 1, 'sweet_berry_bush', age=2)
    elif NAT == 'desert':
        # купол на четырёх столбах
        for x in (1, 5):
            for z in (3, 5):
                b.set(x, 1, z, 'sandstone' if (x + z) % 4 else 'terracotta'); b.set(x, 2, z, 'sandstone_wall'); b.set(x, 3, z, 'chiseled_sandstone')
        b.fill(1, 4, 3, 5, 4, 5, 'smooth_sandstone')
        b.fill(2, 5, 4, 4, 5, 4, 'cut_sandstone')
        for x in (1, 5):
            b.set(x, 5, 3, 'smooth_sandstone_slab', type='bottom'); b.set(x, 5, 5, 'smooth_sandstone_slab', type='bottom')
        b.set(MX, 6, 4, 'sandstone_wall'); b.set(MX, 3, 4, 'lantern', hanging='true')
        b.set(MX, 4, 2, 'smooth_sandstone_slab', type='top') if False else None
        b.set(0, 1, 6, 'dead_bush'); b.set(6, 1, 1, 'dead_bush')
        b.set(5, 1, 1, 'cauldron')
    else:
        # двускатный навес на дубовых столбах
        for x in (1, 5):
            for z in (3, 5):
                b.pillar(x, z, 1, 3, P['log'])
        b.gable_roof(0, 4, 2, 6, 6, P['roof'], axis='z', fill=P['plank'])
        b.fill(1, 4, 4, 5, 4, 4, P['strip'], axis='x')
        b.set(MX, 3, 4, 'lantern', hanging='true')
        b.set(1, 1, 4, P['wfence']); b.set(5, 1, 4, P['wfence'])
        b.set(0, 1, 6, 'fern'); b.set(6, 1, 1, 'poppy'); b.set(1, 1, 1, 'cornflower'); b.set(5, 1, 0, 'short_grass')
    # скамья перед алтарём
    b.stairs(MX - 2, 1, 1, P['pstair'], 'east') if NAT != 'north' else None
    b.set(MX + 1, 1, 6, 'flower_pot') if False else None
    return W, D


def post():
    # застава у дороги: караульня с очагом и койками, навес с бочками, шлагбаум
    W, D = 11, 9
    lot(W, D)
    pave = 'smooth_sandstone' if NAT == 'desert' else 'gravel'
    for x in range(W):
        for z in range(0, 3):
            if (x + z) % 4 != 3:
                b.set(x, 0, z, pave)
    # караульня
    X1, Z1, X2, Z2 = 1, 3, 6, 7
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=7)
    walls(X1, Z1, X2, Z2, 1, 3, 310)
    posts(X1, Z1, X2, Z2, 1, 3, P['log'])
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, 3, Z2 - 1, 'air')
    b.door(3, 1, Z1, P['door'], 'south')
    b.set(5, 2, Z1, P['glass']); b.set(X1, 2, 5, P['glass']); b.set(3, 2, Z2, P['glass'])
    if NAT == 'desert':
        b.fill(X1, 4, Z1, X2, 4, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1):
            for z in (Z1, Z2):
                b.set(x, 5, z, 'sandstone_wall' if (x - X1) % 2 == 0 else 'smooth_sandstone_slab', **({} if (x - X1) % 2 == 0 else {'type': 'bottom'}))
        for z in range(Z1 + 1, Z2):
            for x in (X1, X2):
                b.set(x, 5, z, 'sandstone_wall' if (z - Z1) % 2 == 0 else 'smooth_sandstone_slab', **({} if (z - Z1) % 2 == 0 else {'type': 'bottom'}))
    else:
        b.gable_roof(X1 - 1, 4, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='x', fill=P['plank'])
    # внутри: койка, сундук, стол, очаг
    b.bed(X2 - 1, 1, Z2 - 1, P['color'] + '_bed', 'west')
    b.set(X1 + 1, 1, Z2 - 1, 'chest', facing='north')
    b.set(X1 + 1, 1, Z1 + 1, 'barrel', facing='up')
    b.set(X2 - 1, 1, Z1 + 1, 'crafting_table')
    b.set(X2 - 1, 1, Z1 + 2, P['wfence']); b.set(X2 - 1, 2, Z1 + 2, P['wood'] + '_pressure_plate')
    if NAT != 'desert':
        b.fill(X1 + 1, 4, 5, X2 - 1, 4, 5, P['strip'], axis='x')
    b.set(3, 3, 5, 'lantern', hanging='true')
    b.set(X1 + 2, 1, Z2 - 1, P['carpet']) if False else None
    b.set(X1 + 1, 2, Z2 - 1, P['banner'] + '_wall_banner', facing='north') if False else None
    # шлагбаум у дороги: два столба и перекладина
    for x in (7, 10):
        b.set(x, 1, 1, P['log']); b.set(x, 2, 1, P['fence'])
    b.set(7, 3, 1, 'lantern'); b.set(10, 3, 1, 'lantern')
    b.set(8, 1, 1, P['wfence']); b.set(9, 1, 1, P['wfence'] + '_gate', facing='north')
    # навес с припасами и костёр
    for x, z in ((8, 4), (10, 4), (8, 7), (10, 7)):
        b.pillar(x, z, 1, 2, P['wfence'])
    for x in range(8, 11):
        for z in range(4, 8):
            b.set(x, 3, z, P['pslab'], type='bottom')
    b.set(10, 1, 6, 'barrel', facing='up'); b.set(10, 1, 5, 'hay_block', axis='y'); b.set(10, 2, 6, 'lantern')
    b.set(9, 1, 7, 'composter') if False else None
    b.set(8, 0, 5, 'campfire', lit='true') if False else None
    b.set(8, 1, 3, 'campfire', lit='true'); b.set(8, 0, 3, P['solid'])
    b.stairs(9, 1, 6, P['pstair'], 'north')
    b.set(0, 1, 1, P['banner'] + '_banner', rotation=0); b.set(0, 0, 1, P['solid'])
    b.set(0, 1, 8, 'dead_bush' if NAT == 'desert' else 'fern'); b.set(7, 1, 8, 'dead_bush' if NAT == 'desert' else 'short_grass')
    plinth(X1, Z1, X2, Z2, skip={(3, Z1 - 1)})
    return W, D


# ================= посад: хутор, мельница, лесопилка =================
def farm():
    # хутор: дом с очагом, огороженное поле с водой, стог и пугало
    W, D = 15, 13
    lot(W, D)
    pave = 'smooth_sandstone' if NAT == 'desert' else 'gravel'
    for z in range(0, 3):
        b.set(4, 0, z, pave)
    X1, Z1, X2, Z2 = 1, 3, 7, 8
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=11)
    walls(X1, Z1, X2, Z2, 1, 3, 410)
    posts(X1, Z1, X2, Z2, 1, 3, P['log'])
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, 3, Z2 - 1, 'air')
    b.door(4, 1, Z1, P['door'], 'south')
    b.set(2, 2, Z1, P['glass']); b.set(6, 2, Z1, P['glass']); b.set(X1, 2, 6, P['glass']); b.set(4, 2, Z2, P['glass'])
    if NAT == 'desert':
        b.fill(X1, 4, Z1, X2, 4, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1, 2):
            b.set(x, 5, Z1, 'sandstone_wall'); b.set(x, 5, Z2, 'sandstone_wall')
        for x in range(X1 + 1, X2, 2):
            b.set(x, 5, Z1, 'smooth_sandstone_slab', type='bottom'); b.set(x, 5, Z2, 'smooth_sandstone_slab', type='bottom')
        b.set(X2, 5, 5, 'sandstone_wall'); b.set(X1, 5, 5, 'sandstone_wall')
    else:
        b.gable_roof(X1 - 1, 4, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='x', fill=P['plank'])
        b.fill(X1 + 1, 4, 5, X2 - 1, 4, 5, P['strip'], axis='x')
        # труба
        b.pillar(X2, Z2 - 1, 4, 7, 'bricks'); b.set(X2, 8, Z2 - 1, 'brick_wall') if False else None
    b.set(4, 3, 5, 'lantern', hanging='true')
    b.bed(X1 + 1, 1, Z2 - 1, P['color'] + '_bed', 'east')
    b.set(X2 - 1, 1, Z2 - 1, 'furnace', facing='north', lit='false')
    b.set(X2 - 1, 1, Z2 - 2, 'crafting_table')
    b.set(X2 - 1, 1, Z1 + 1, 'barrel', facing='up')
    b.set(X1 + 1, 1, Z1 + 1, 'chest', facing='south')
    b.set(X1 + 3, 1, Z2 - 1, P['wfence']); b.set(X1 + 3, 2, Z2 - 1, P['wood'] + '_pressure_plate')
    b.set(X1 + 4, 1, Z2 - 1, P['pstair'], facing='west') if False else None
    plinth(X1, Z1, X2, Z2, skip={(4, Z1 - 1)})
    # поле за оградой
    FX1, FZ1, FX2, FZ2 = 9, 2, 14, 10
    for x in range(FX1, FX2 + 1):
        for z in range(FZ1, FZ2 + 1):
            edge = x in (FX1, FX2) or z in (FZ1, FZ2)
            if edge:
                corner = (x in (FX1, FX2)) and (z in (FZ1, FZ2))
                if x == FX1 and z == 6:
                    b.set(x, 1, z, P['wfence'] + '_gate', facing='east')
                else:
                    b.set(x, 1, z, P['log'] if corner else P['wfence'])
                    if corner:
                        b.set(x, 0, z, P['solid'])
            elif x == 12:
                b.set(x, 0, z, 'water')
            else:
                b.set(x, 0, z, 'farmland', moisture=7)
                crop = [('wheat', 7), ('carrots', 7), ('wheat', 5), ('potatoes', 7)][(x + z) % 4] if NAT != 'desert' else [('beetroots', 3), ('wheat', 7), ('beetroots', 2), ('melon_stem', 7)][(x + z) % 4]
                b.set(x, 1, z, crop[0], age=crop[1])
    b.set(FX1, 2, FZ1, 'lantern'); b.set(FX2, 2, FZ2, 'lantern')
    # стог, пугало, поилка
    b.set(1, 1, 11, 'hay_block', axis='x'); b.set(2, 1, 11, 'hay_block', axis='x'); b.set(1, 2, 11, 'hay_block', axis='z'); b.set(1, 1, 10, 'hay_block', axis='y')
    b.set(6, 1, 11, P['wfence']); b.set(6, 2, 11, 'hay_block', axis='y'); b.set(6, 3, 11, 'carved_pumpkin', facing='north')
    b.set(4, 1, 11, 'composter'); b.set(8, 1, 1, 'cauldron') if False else None
    b.set(0, 1, 1, P['wfence']); b.set(0, 2, 1, P['wfence']); b.set(0, 3, 1, 'lantern')
    if NAT != 'desert':
        b.set(3, 1, 10, 'short_grass'); b.set(8, 1, 12, 'fern'); b.set(0, 1, 6, 'poppy' if NAT == 'mid' else 'fern'); b.set(8, 1, 0, 'short_grass')
    else:
        b.set(8, 1, 12, 'dead_bush'); b.set(0, 1, 6, 'dead_bush')
    return W, D


def mill():
    # ветряная мельница: каменный низ, деревянный верх, крылья крестом над входом
    W, D = 11, 11
    lot(W, D)
    pave = 'smooth_sandstone' if NAT == 'desert' else 'gravel'
    for z in range(0, 4):
        b.set(5, 0, z, pave)
    X1, Z1, X2, Z2 = 3, 4, 7, 8
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    walls(X1, Z1, X2, Z2, 1, 4, 510)
    top = {'mid': [('spruce_planks', 4), ('stripped_spruce_log', 1)], 'north': [('dark_oak_planks', 4), ('spruce_planks', 2)], 'desert': [('smooth_sandstone', 4), ('cut_sandstone', 2)]}[NAT]
    for y in range(5, 10):
        b.scatter([c for c in b.cells(X1, y, Z1, X2, y, Z2) if c[0] in (X1, X2) or c[2] in (Z1, Z2)], top, seed=520 + y)
    posts(X1, Z1, X2, Z2, 1, 9, P['log'])
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, 9, Z2 - 1, 'air')
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=13)
    # пояс между камнем и деревом
    for x in range(X1, X2 + 1):
        for z, f in ((Z1 - 1, 'south'), (Z2 + 1, 'north')):
            if free(x, 5, z) and not (x == 5 and z == Z1 - 1):
                b.stairs(x, 5, z, P['stair'], f, half='top')
    for z in range(Z1, Z2 + 1):
        for x, f in ((X1 - 1, 'east'), (X2 + 1, 'west')):
            b.stairs(x, 5, z, P['stair'], f, half='top')
    b.door(5, 1, Z1, P['door'], 'south')
    b.set(X1, 3, 6, P['glass']); b.set(X2, 3, 6, P['glass']); b.set(5, 7, Z2, P['glass']); b.set(X1, 7, 6, P['glass']); b.set(X2, 7, 6, P['glass'])
    # перекрытие второго яруса с люком и лестницей
    b.fill(X1 + 1, 5, Z1 + 1, X2 - 1, 5, Z2 - 1, P['plank'])
    b.set(6, 5, 7, 'air')
    for y in range(1, 6):
        b.set(6, y, 7, 'ladder', facing='north')
    # жернов, мешки, лари
    b.set(4, 1, 7, 'grindstone', face='floor', facing='north')
    b.set(4, 1, 5, 'hay_block', axis='y'); b.set(6, 1, 5, 'barrel', facing='up')
    b.set(5, 4, 6, 'lantern', hanging='true')
    b.set(4, 6, 5, 'barrel', facing='up'); b.set(4, 6, 7, 'hay_block', axis='x'); b.set(5, 6, 7, 'chest', facing='north')
    b.set(5, 9, 6, 'lantern', hanging='true')
    # шатровая крыша
    if NAT == 'desert':
        b.fill(X1, 10, Z1, X2, 10, Z2, 'smooth_sandstone')
        b.fill(X1 + 1, 11, Z1 + 1, X2 - 1, 11, Z2 - 1, 'cut_sandstone')
        b.set(5, 12, 6, 'sandstone_wall')
        for x in (X1, X2):
            for z in (Z1, Z2):
                b.set(x, 11, z, 'sandstone_wall')
    else:
        b.fill(X1 + 1, 10, Z1 + 1, X2 - 1, 10, Z2 - 1, P['plank'])
        b.hip_roof(X1 - 1, 10, Z1 - 1, X2 + 1, Z2 + 1, P['roof'])
    HY = 8
    if KIND == 'windmill':
        # работающая мельница Create (ответ 117): подшипник в стене, ступица и крылья из парусов, мод собирает их после постановки
        b.set(5, HY, 4, 'create:shaft', axis='z')
        b.set(5, HY, 3, 'create:windmill_bearing', facing='north')
        b.set(5, HY, 2, P['strip'], axis='z')
        for i in range(1, 5):
            for x, y in ((5, HY + i), (5, HY - i), (5 + i, HY), (5 - i, HY)):
                b.set(x, y, 2, 'create:white_sail', facing='north')
        for i in range(2, 5):
            for x, y in ((6, HY + i), (4, HY - i), (5 + i, HY - 1), (5 - i, HY + 1)):
                b.set(x, y, 2, 'create:white_sail', facing='north')
    else:
        # вал и крылья: крест из жердей с полотном, ниже двери не опускается
        b.set(5, HY, 3, P['strip'], axis='z'); b.set(5, HY, 2, P['strip'], axis='z')
        for i in range(1, 5):
            b.set(5, HY + i, 2, P['wfence']); b.set(5, HY - i, 2, P['wfence'])
            b.set(5 + i, HY, 2, P['wfence']); b.set(5 - i, HY, 2, P['wfence'])
        for i in range(2, 5):
            b.set(6, HY + i, 2, 'white_wool'); b.set(4, HY - i, 2, 'white_wool')
            b.set(5 + i, HY - 1, 2, 'white_wool'); b.set(5 - i, HY + 1, 2, 'white_wool')
    # двор
    b.set(1, 1, 9, 'hay_block', axis='x'); b.set(1, 1, 8, 'hay_block', axis='z'); b.set(1, 2, 9, 'hay_block', axis='y')
    b.set(9, 1, 9, 'barrel', facing='up'); b.set(9, 1, 8, 'composter')
    for x in (1, 9):
        b.set(x, 1, 1, P['wfence']); b.set(x, 2, 1, P['wfence']); b.set(x, 3, 1, 'lantern')
    if NAT != 'desert':
        b.set(0, 1, 5, 'fern'); b.set(10, 1, 4, 'short_grass'); b.set(2, 1, 10, 'short_grass'); b.set(8, 1, 10, 'oxeye_daisy' if NAT == 'mid' else 'fern')
    else:
        b.set(0, 1, 5, 'dead_bush'); b.set(10, 1, 10, 'dead_bush')
    plinth(X1, Z1, X2, Z2, skip={(5, Z1 - 1)})
    return W, D


def sawmill():
    # лесопилка: навес с пилой и козлами, штабеля брёвен и досок, каморка пильщика
    W, D = 13, 11
    lot(W, D)
    pave = 'smooth_sandstone' if NAT == 'desert' else 'gravel'
    for z in range(0, 3):
        b.set(4, 0, z, pave)
    wood = P['wood']
    # навес
    X1, Z1, X2, Z2 = 1, 3, 7, 8
    for x in range(X1, X2 + 1):
        for z in range(Z1, Z2 + 1):
            b.set(x, 0, z, 'coarse_dirt' if NAT != 'desert' else 'smooth_sandstone')
    for x in (X1, 4, X2):
        for z in (Z1, Z2):
            b.set(x, 0, z, P['solid'])
            b.pillar(x, z, 1, 3, P['log'])
    if NAT == 'desert':
        for x in range(X1, X2 + 1):
            for z in range(Z1, Z2 + 1):
                if not (x in (X1, 4, X2) and z in (Z1, Z2)):
                    b.set(x, 3, z, 'acacia_slab', type='top')
        for x in (X1, 4, X2):
            for z in (Z1, Z2):
                b.set(x, 4, z, 'acacia_slab', type='bottom')
    else:
        b.gable_roof(X1 - 1, 4, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='x')
        b.fill(X1, 4, Z1, X2, 4, Z1, P['strip'], axis='x'); b.fill(X1, 4, Z2, X2, 4, Z2, P['strip'], axis='x')
        b.fill(X1 + 1, 4, 5, X2 - 1, 4, 5, P['strip'], axis='x')
    # задняя стенка от ветра
    for x in range(X1 + 1, X2):
        if x != 4:
            b.set(x, 1, Z2, P['plank'] if NAT == 'desert' else ('cobblestone' if x % 2 else 'mossy_cobblestone')); b.set(x, 2, Z2, P['wfence'] if x % 2 else P['plank'])
    if NAT != 'desert':
        for z in range(Z1 + 1, Z2):
            b.set(X1, 1, z, 'cobblestone' if z % 2 else 'mossy_cobblestone')
    # пила, козлы с бревном, верстак
    b.set(3, 1, 5, 'stonecutter', facing='north'); b.set(2, 1, 5, P['strip'], axis='x'); b.set(5, 1, 5, P['wfence']); b.set(6, 1, 5, P['wfence'])
    b.set(5, 2, 5, P['strip'], axis='x'); b.set(6, 2, 5, P['strip'], axis='x')
    b.set(2, 1, 7, 'crafting_table'); b.set(3, 1, 7, 'chest', facing='north'); b.set(6, 1, 7, 'barrel', facing='up')
    b.set(5, 3, 5, 'lantern', hanging='true') if NAT != 'desert' else b.set(5, 2, 7, 'lantern') if False else None
    if NAT == 'desert':
        b.set(6, 2, 7, 'lantern')
    # штабеля
    for i, x in enumerate((9, 10, 11)):
        b.set(x, 1, 4, P['log'], axis='z'); b.set(x, 1, 5, P['log'], axis='z'); b.set(x, 1, 6, P['log'], axis='z')
    b.set(9, 2, 4, P['log'], axis='z'); b.set(9, 2, 5, P['log'], axis='z'); b.set(10, 2, 5, P['strip'], axis='z'); b.set(10, 2, 6, P['strip'], axis='z')
    b.set(9, 1, 8, P['plank']); b.set(10, 1, 8, P['plank']); b.set(11, 1, 8, wood + '_slab', type='bottom'); b.set(9, 2, 8, wood + '_slab', type='bottom')
    b.set(11, 1, 9, wood + '_stairs', facing='north'); b.set(9, 1, 9, P['plank'])
    b.set(12, 1, 2, P['wfence']); b.set(12, 2, 2, P['wfence']); b.set(12, 3, 2, 'lantern')
    b.set(0, 1, 1, P['wfence']); b.set(0, 2, 1, P['wfence']); b.set(0, 3, 1, 'lantern')
    # колода с топором и пень
    b.set(9, 1, 1, P['strip'], axis='y'); b.set(1, 1, 10, P['log'], axis='y')
    if NAT != 'desert':
        b.set(11, 1, 1, 'fern'); b.set(0, 1, 9, 'short_grass'); b.set(8, 1, 10, 'fern'); b.set(12, 1, 10, 'short_grass')
    else:
        b.set(11, 1, 1, 'dead_bush'); b.set(0, 1, 9, 'dead_bush')
    return W, D


# ================= мост на дороге =================
def bridge():
    # Образец моста: мод кладёт такой же по столбцам вдоль дороги любой длины (world/Roads.bridge).
    # Настил на два блока выше воды, быки через шесть блоков, у быков перевёрнутые ступени аркой, перила с фонарями.
    W, D = 7, 25
    lot(W, D)
    brick = {'mid': 'stone_bricks', 'north': 'deepslate_bricks', 'desert': 'cut_sandstone'}[NAT]
    deckmix = {'mid': ['cobblestone', 'stone_bricks', 'andesite', 'cobblestone'], 'north': ['cobblestone', 'cobbled_deepslate', 'cobblestone', 'deepslate_bricks'], 'desert': ['smooth_sandstone', 'cut_sandstone', 'sandstone', 'smooth_sandstone']}[NAT]
    base = {'mid': 'cobblestone', 'north': 'cobbled_deepslate', 'desert': 'sandstone'}[NAT]
    cap = {'mid': 'smooth_stone', 'north': 'polished_deepslate', 'desert': 'chiseled_sandstone'}[NAT]
    wall = {'mid': 'stone_brick_wall', 'north': 'cobbled_deepslate_wall', 'desert': 'sandstone_wall'}[NAT]
    stair = {'mid': 'stone_brick_stairs', 'north': 'deepslate_brick_stairs', 'desert': 'sandstone_stairs'}[NAT]
    Z1, Z2 = 3, 21
    n = Z2 - Z1 + 1
    # русло
    for x in range(W):
        for z in range(Z1, Z2 + 1):
            b.set(x, 0, z, 'water'); b.set(x, -1, z, 'water'); b.set(x, -2, z, 'gravel' if (x + z) % 3 else 'sand')
    # подходы дороги
    for z in list(range(0, Z1)) + list(range(Z2 + 1, D)):
        for x in range(2, 5):
            b.set(x, 0, z, deckmix[(x + z) % 4])
    for z in range(Z1, Z2 + 1):
        i = z - Z1 + 1
        bank = min(i, n - i + 1)
        deck = min(2, bank)
        pier = i % 6 == 0 and bank >= 3
        for x in range(1, 6):
            edge = x in (1, 5)
            if edge:
                v = (x * 7 + z * 13) % 10
                b.set(x, deck, z, brick if v < 5 else base if v < 8 else cap); b.set(x, deck + 1, z, wall)
                if i % 6 == 3:
                    b.set(x, deck + 2, z, 'lantern')
            else:
                b.set(x, deck, z, deckmix[(x * 3 + z) % 4])
            if pier:
                for y in range(deck - 1, -3, -1):
                    b.set(x, y, z, brick if y > 0 else base)
            elif not edge and i % 6 in (1, 5) and bank >= 3:
                b.stairs(x, deck - 1, z, stair, 'north' if i % 6 == 1 else 'south', half='top')
    return W, D


# ================= водяная мельница с Create =================
def watermill():
    # Работающая мельница (ответ 117): водяное колесо Create в жёлобе у стены, вал сквозь стену, редуктор и жёрнов в доме.
    # Вода: источник в начале жёлоба, течёт над колесом и падает в колодец за ним.
    W, D = 11, 11
    lot(W, D)
    pave = 'smooth_sandstone' if NAT == 'desert' else 'gravel'
    for z in range(0, 3):
        b.set(3, 0, z, pave)
    X1, Z1, X2, Z2 = 1, 3, 6, 8
    b.fill(X1, -1, Z1, X2, 0, Z2, P['solid'])
    b.scatter(b.cells(X1 + 1, 0, Z1 + 1, X2 - 1, 0, Z2 - 1), P['floor'], seed=17)
    walls(X1, Z1, X2, Z2, 1, 3, 610)
    posts(X1, Z1, X2, Z2, 1, 3, P['log'])
    b.fill(X1 + 1, 1, Z1 + 1, X2 - 1, 3, Z2 - 1, 'air')
    b.door(3, 1, Z1, P['door'], 'south')
    b.set(5, 2, Z1, P['glass']); b.set(X1, 2, 5, P['glass']); b.set(X1, 2, 6, P['glass']); b.set(3, 2, Z2, P['glass'])
    if NAT == 'desert':
        b.fill(X1, 4, Z1, X2, 4, Z2, 'smooth_sandstone')
        for x in range(X1, X2 + 1, 2):
            b.set(x, 5, Z1, 'sandstone_wall'); b.set(x, 5, Z2, 'sandstone_wall')
        b.set(X1, 5, 5, 'sandstone_wall'); b.set(X1, 5, 6, 'smooth_sandstone_slab', type='bottom')
    else:
        b.gable_roof(X1 - 1, 4, Z1 - 1, X2 + 1, Z2 + 1, P['roof'], axis='z', fill=P['plank'])
        b.fill(3, 4, Z1 + 1, 3, 4, Z2 - 1, P['strip'], axis='z')
    b.set(3, 3, 6, 'lantern', hanging='true') if NAT != 'desert' else b.set(2, 1, 7, 'lantern')
    # механизм: колесо снаружи у восточной стены, вал в стене, редуктор и жёрнов внутри
    WX, WZ = 7, 5
    b.set(WX, 1, WZ, 'create:water_wheel', facing='east')
    b.set(X2, 1, WZ, 'create:shaft', axis='x')
    b.set(X2 - 1, 1, WZ, 'create:gearbox', axis='z')
    b.set(X2 - 1, 2, WZ, 'create:millstone')
    # жёлоб: источник, поток над колесом, падение в колодец
    stone = P['solid']
    b.set(WX, 0, WZ, stone); b.set(WX, 0, WZ - 1, stone); b.set(WX, 1, WZ - 1, stone)
    b.set(WX, 2, WZ - 1, 'water')
    b.set(WX, 1, WZ - 2, stone); b.set(WX, 2, WZ - 2, stone); b.set(WX, 0, WZ - 2, stone)
    for z in range(WZ - 2, WZ + 3):
        b.set(WX + 1, 2, z, stone if z % 2 else P['chis'])
        b.set(WX + 1, 0, z, stone)
        if z != WZ:
            b.set(WX + 1, 1, z, stone)
    b.set(WX, 0, WZ + 1, 'air'); b.set(WX, -1, WZ + 1, 'air'); b.set(WX, -2, WZ + 1, stone)
    for x, z in ((WX, WZ + 2), (WX - 1, WZ + 1), (WX + 1, WZ + 1)):
        b.set(x, -1, z, stone)
    b.set(WX, 0, WZ + 2, stone); b.set(WX, 1, WZ + 2, stone); b.set(WX, 2, WZ + 2, stone)
    for z in range(WZ - 2, WZ + 3):
        b.set(WX + 1, 3, z, P['slab'], type='bottom') if z in (WZ - 2, WZ + 2) else None
    # внутри: мешки, лари, верстак
    b.set(X1 + 1, 1, Z2 - 1, 'hay_block', axis='y'); b.set(X1 + 1, 2, Z2 - 1, 'hay_block', axis='x'); b.set(X1 + 2, 1, Z2 - 1, 'hay_block', axis='x')
    b.set(X1 + 1, 1, Z1 + 1, 'barrel', facing='up'); b.set(X2 - 1, 1, Z2 - 1, 'chest', facing='north')
    b.set(X2 - 1, 1, Z1 + 1, 'crafting_table'); b.set(X1 + 1, 1, 6, 'composter')
    # двор
    b.set(1, 1, 10, 'hay_block', axis='x'); b.set(2, 1, 10, 'barrel', facing='up')
    b.set(9, 1, 1, P['wfence']); b.set(9, 2, 1, P['wfence']); b.set(9, 3, 1, 'lantern')
    b.set(0, 1, 1, P['wfence']); b.set(0, 2, 1, P['wfence']); b.set(0, 3, 1, 'lantern')
    if NAT != 'desert':
        b.set(10, 1, 9, 'fern'); b.set(5, 1, 10, 'short_grass'); b.set(0, 1, 6, 'fern'); b.set(9, 1, 3, 'short_grass')
    else:
        b.set(10, 1, 9, 'dead_bush'); b.set(0, 1, 9, 'dead_bush')
    plinth(X1, Z1, X2, Z2, skip={(3, Z1 - 1)})
    # слив за колесом открыт: вода падает мимо лопастей в колодец
    b.set(WX, 1, WZ + 1, 'air')
    return W, D


W, D = {'temple': temple, 'chapel': chapel, 'arena': arena, 'house': house, 'harbor': harbor, 'camp': camp, 'siege': siege, 'treasury': treasury, 'truce': truce,
        'rebel1': lambda: rebel(1), 'rebel2': lambda: rebel(2), 'rebel3': lambda: rebel(3), 'rebel4': lambda: rebel(4), 'tavern': tavern, 'graveyard': graveyard, 'milestone': milestone, 'shrine': shrine, 'post': post, 'farm': farm, 'mill': mill, 'sawmill': sawmill, 'bridge': bridge, 'watermill': watermill, 'windmill': mill, 'harborc': harbor}[KIND]()


# Шаблон для мода: открытый грунт участка заменён пустотой, мод оставляет на его месте землю города.
def export_mod(path):
    keep = dict(b.blocks)
    for x in range(W):
        for z in range(D):
            if b.blocks.get((x, 0, z)) not in SOFT or b.blocks.get((x, 1, z), 'minecraft:air') != 'minecraft:air':
                continue
            for y in range(-2, 1):
                if b.blocks.get((x, y, z)) in SOFT:
                    b.blocks[(x, y, z)] = 'minecraft:structure_void'
    b.save_nbt(path)
    b.blocks.clear(); b.blocks.update(keep)


if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    print(b.save_all(os.path.join(out, NAME), formats=('nbt', 'png', 'datapack') if '--dp' in sys.argv else ('nbt', 'png')))
    print(NAME, b.size(), len(b.blocks))
    if '--mod' in sys.argv:
        export_mod(os.path.join(here, '..', '..', 'src', 'main', 'resources', 'data', 'cld_kingdoms', 'structure', NAME + '.nbt'))
