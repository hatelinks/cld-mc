# Альгамбра, дворцы Насридов (Гранада, XIV век), около 1:1: гибрид мавританского и средневекового стилей
# Двор Миртов с длинным бассейном и башней Комарес (зал Послов под деревянным куполом),
# Львиный двор с колоннадой, павильонами и фонтаном львов, залы под мукарнами, сады с кипарисами
import os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build
import furniture as F

b = Build('alhambra', mode='vanilla')
EXT = 'terracotta'                 # внешние стены из тапиаля
EXT2 = 'smooth_red_sandstone'      # пилястры и пояса снаружи
EXT2_ST = 'smooth_red_sandstone_stairs'
STUC = 'smooth_sandstone'          # штукатурка внутри
STUC_ST = 'smooth_sandstone_stairs'
LACE = 'chiseled_sandstone'        # резной ганч
COL = 'quartz_pillar'
CAP = 'chiseled_quartz_block'
FL = 'smooth_quartz'               # мраморный пол
ROOF = 'polished_granite_stairs'   # черепица
ROOF_SL = 'polished_granite_slab'
TILES = ['cyan_glazed_terracotta', 'blue_glazed_terracotta', 'green_glazed_terracotta', 'yellow_glazed_terracotta']
OUT = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
INV = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}

def empty(x, y, z):
    return b.name_at(x, y, z) in (None, 'minecraft:air')

def is_(x, y, z, blk):
    return b.name_at(x, y, z) == 'minecraft:' + blk

def lan(x, y, z):
    if empty(x, y, z):
        b.set(x, y, z, 'lantern')

def hang(x, y, z, top):
    # фонарь на цепи до потолка top
    for yy in range(y + 1, top):
        b.set(x, yy, z, 'chain')
    b.set(x, y, z, 'lantern', hanging='true')

def ring(x1, z1, x2, z2):
    for x in range(x1, x2 + 1):
        for z in range(z1, z2 + 1):
            if x in (x1, x2) or z in (z1, z2):
                yield x, z

def dado(x1, z1, x2, z2, y1=1, y2=2, seed=0):
    # плитка азулехо по низу стен и пояс ганча над ней
    for x, z in ring(x1, z1, x2, z2):
        for y in range(y1, y2 + 1):
            if is_(x, y, z, STUC):
                b.set(x, y, z, TILES[(x + z + y + seed) % 4], facing=['north', 'east', 'south', 'west'][(x + 2 * z) % 4])
        if is_(x, y2 + 1, z, STUC):
            b.set(x, y2 + 1, z, 'cut_sandstone')

def octd(dx, dz):
    return max(abs(dx), abs(dz), (abs(dx) + abs(dz)) * 0.7071)

def muqarnas(x1, z1, x2, z2, y0, block=STUC, alt=LACE, stair=STUC_ST, top='gold_block'):
    # купол-сталактит: кольца перевёрнутых ступеней всё ближе к центру, по восьмиграннику
    cx, cz = (x1 + x2) / 2, (z1 + z2) / 2
    rr = max(x2 - x1, z2 - z1) / 2 + 0.5
    i = 0
    while rr > 0.6:
        y = y0 + i
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                dx, dz = x - cx, z - cz
                d = octd(dx, dz)
                if d > rr:
                    b.set(x, y, z, block if i % 2 == 0 else alt)
                elif d > rr - 1:
                    f = ('east' if dx > 0 else 'west') if abs(dx) >= abs(dz) else ('south' if dz > 0 else 'north')
                    b.stairs(x, y, z, stair, f, half='top')
        rr -= 1
        i += 1
    b.fill(x1, y0 + i, z1, x2, y0 + i, z2, block)
    b.set(int(cx), y0 + i, int(cz), top)
    return y0 + i

def lean_roof(x1, x2, z1, z2, y, up):
    # односкатная черепица, up: куда поднимается скат
    if up in ('east', 'west'):
        line = list(range(x1, x2 + 1)) if up == 'east' else list(range(x2, x1 - 1, -1))
    else:
        line = list(range(z1, z2 + 1)) if up == 'south' else list(range(z2, z1 - 1, -1))
    for i, v in enumerate(line):
        cells = [(v, z) for z in range(z1, z2 + 1)] if up in ('east', 'west') else [(x, v) for x in range(x1, x2 + 1)]
        for x, z in cells:
            if i % 2 == 0:
                b.stairs(x, y + i // 2, z, ROOF, up)
            else:
                b.set(x, y + i // 2, z, ROOF_SL, type='top')

def arch(x, y, z, f, width=3):
    # стрельчатая подкова над проёмом шириной 3: плечи из ступеней и ганч сверху
    if f in ('north', 'south'):
        b.stairs(x - 1, y, z, STUC_ST, 'west', half='top'); b.stairs(x + 1, y, z, STUC_ST, 'east', half='top')
    else:
        b.stairs(x, y, z - 1, STUC_ST, 'north', half='top'); b.stairs(x, y, z + 1, STUC_ST, 'south', half='top')
    b.set(x, y + 1, z, LACE)

def opening3(x, z, f, h=4):
    for y in range(1, h + 1):
        for k in (-1, 0, 1):
            if f in ('north', 'south'):
                b.set(x + k, y, z, 'air')
            else:
                b.set(x, y, z + k, 'air')
    b.set(x, h, z, 'air')
    arch(x, h, z, f)

# ---------- участок и сады ----------
GX1, GZ1, GX2, GZ2 = -10, -20, 72, 56
b.fill(GX1, -2, GZ1, GX2, -2, GZ2, 'stone')
b.fill(GX1, -1, GZ1, GX2, -1, GZ2, 'dirt')
b.fill(GX1, 0, GZ1, GX2, 0, GZ2, 'grass_block')

# ---------- двор Миртов ----------
MX1, MZ1, MX2, MZ2 = 0, 7, 24, 45
CZ1, CZ2 = MZ1 + 4, MZ2 - 4            # двор и корпуса между портиками: z 11..41
b.fill(MX1, 1, MZ1, MX2, 10, MZ2, EXT)
b.fill(MX1 + 1, 1, MZ1 + 1, MX2 - 1, 10, MZ2 - 1, 'air')
b.fill(MX1, 0, MZ1, MX2, 0, MZ2, FL)
for x in (5, 19):
    b.fill(x, 1, CZ1, x, 10, CZ2, STUC)
for x1, x2 in ((1, 4), (20, 23)):
    b.fill(x1, 5, CZ1, x2, 5, CZ2, 'cherry_planks')
    b.fill(x1, 10, CZ1, x2, 10, CZ2, 'dark_oak_planks')
    for z in (19, 33):
        b.fill(x1, 1, z, x2, 9, z, STUC)
# портики: сплошная стена с аркадой, широкая арка посредине
for z, f, inner in ((MZ1 + 3, 'south', (MZ1 + 1, MZ1 + 2)), (MZ2 - 3, 'north', (MZ2 - 2, MZ2 - 1))):
    b.fill(MX1 + 1, 1, z, MX2 - 1, 10, z, STUC)
    b.fill(MX1 + 1, 8, inner[0], MX2 - 1, 8, inner[1], 'dark_oak_planks')
    b.fill(MX1 + 1, 9, inner[0], MX2 - 1, 10, inner[1], STUC)
    b.fill(6, 1, z, 18, 4, z, 'air')
    for x in (6, 8, 10, 14, 16, 18):
        b.pillar(x, z, 1, 4, COL); b.set(x, 5, z, CAP)
    for x in (7, 9, 15, 17):
        b.set(x, 5, z, 'birch_trapdoor', half='top', facing=f)
    b.fill(11, 5, z, 13, 5, z, 'air')
    arch(12, 6, z, f)
    for x in range(6, 19):
        if is_(x, 7, z, STUC):
            b.set(x, 7, z, LACE if x % 2 == 0 else 'cut_sandstone')
    dado(MX1 + 1, inner[0] - (0 if f == 'south' else 1), MX2 - 1, inner[1] + (1 if f == 'south' else 0), 1, 1, seed=z)
# двор: бассейн, изгороди мирта, дорожки из кальцита
b.fill(6, 0, CZ1, 18, 0, CZ2, 'calcite')
b.fill(9, -1, CZ1 + 2, 15, -1, CZ2 - 2, FL)
b.fill(9, 0, CZ1 + 2, 15, 0, CZ2 - 2, 'water')
for x in (7, 8, 16, 17):
    for z in range(CZ1 + 2, CZ2 - 1):
        b.set(x, 0, z, 'grass_block')
        b.set(x, 1, z, 'oak_leaves', persistent='true')
for z in (CZ1 + 1, CZ2 - 1):
    b.fill(9, 0, z, 15, 0, z, FL)
    b.set(12, 1, z, 'smooth_quartz_slab')
# корпуса: двери и окна во двор на двух этажах
DOORS = (15, 26, 38)
WINS = (12, 17, 21, 30, 35, 40)
for x, f in ((5, 'east'), (19, 'west')):
    ox, oz = OUT[f]
    for z in DOORS:
        b.door(x, 1, z, 'birch_door', f)
        b.stairs(x + ox, 3, z, STUC_ST, INV[f], half='top')
        b.set(x, 7, z, 'glass_pane'); b.set(x, 8, z, 'glass_pane')
    for z in WINS:
        b.set(x, 2, z, 'glass_pane'); b.set(x, 3, z, 'glass_pane')
        b.set(x, 7, z, 'glass_pane'); b.set(x, 8, z, 'glass_pane')
        b.stairs(x + ox, 1, z, STUC_ST, INV[f])
        b.set(x + ox, 4, z, 'birch_trapdoor', half='top', facing=f)
    for z in range(CZ1, CZ2 + 1):
        b.stairs(x + ox, 6, z, STUC_ST, INV[f], half='top') if empty(x + ox, 6, z) else None
# лестницы на второй этаж корпусов, в средних комнатах
for x in (1, 23):
    for i in range(4):
        b.stairs(x, 1 + i, 28 + i, 'cherry_stairs', 'south')
        b.set(x, 5, 28 + i, 'air')
    b.set(x, 5, 27, 'air')
# проход из корпуса к Львиному двору
b.fill(20, 1, 21, 29, 4, 23, 'air')
b.fill(24, 0, 21, 29, 0, 23, FL)
b.fill(24, 5, 21, 28, 5, 23, 'dark_oak_planks')
b.fill(24, 1, 20, 28, 5, 20, STUC); b.fill(24, 1, 24, 28, 5, 24, STUC)
for x in (25, 27):
    hang(x, 3, 22, 5)
# главный вход с юга
b.set(12, 1, MZ2, 'air'); b.set(12, 2, MZ2, 'air')
b.door(12, 1, MZ2, 'dark_oak_door', 'south')
for x in (10, 14):
    b.pillar(x, MZ2 + 1, 1, 5, EXT2)
for x in (11, 12, 13):
    b.stairs(x, 4 if x != 12 else 5, MZ2 + 1, EXT2_ST, 'north', half='top')
b.set(11, 5, MZ2 + 1, EXT2); b.set(13, 5, MZ2 + 1, EXT2)
b.fill(10, 6, MZ2 + 1, 14, 6, MZ2 + 1, 'smooth_red_sandstone_slab')
# кровли корпусов и портиков
b.hip_roof(-1, 11, CZ1 - 1, 6, CZ2 + 1, ROOF, top=ROOF_SL)
b.hip_roof(18, 11, CZ1 - 1, 25, CZ2 + 1, ROOF, top=ROOF_SL)
b.hip_roof(-1, 11, MZ1, 25, MZ1 + 4, ROOF, top=ROOF_SL)
b.hip_roof(-1, 11, MZ2 - 4, 25, MZ2 + 1, ROOF, top=ROOF_SL)
for z1, z2 in ((MZ1 + 1, MZ1 + 3), (MZ2 - 3, MZ2 - 1)):
    b.fill(MX1, 11, z1, MX2, 12, z2, STUC, replace='air')

# ---------- башня Комарес и зал Послов ----------
TX1, TZ1, TX2, TZ2 = 3, -11, 21, 7
TH = 26
b.fill(TX1, 1, TZ1, TX2, TH, TZ2, EXT)
b.fill(TX1, 0, TZ1, TX2, 0, TZ2, FL)
HX1, HZ1, HX2, HZ2 = TX1 + 2, TZ1 + 2, TX2 - 2, TZ2 - 2
b.fill(HX1, 1, HZ1, HX2, 13, HZ2, 'air')
for x, z in ring(HX1 - 1, HZ1 - 1, HX2 + 1, HZ2 + 1):
    b.pillar(x, z, 1, 14, STUC)
dado(HX1 - 1, HZ1 - 1, HX2 + 1, HZ2 + 1, 1, 3, seed=1)
for y in (8, 12):
    for x, z in ring(HX1 - 1, HZ1 - 1, HX2 + 1, HZ2 + 1):
        if is_(x, y, z, STUC):
            b.set(x, y, z, LACE)
top = muqarnas(HX1, HZ1, HX2, HZ2, 14, block='dark_oak_planks', alt='stripped_dark_oak_wood', stair='dark_oak_stairs')
HCX, HCZ = (HX1 + HX2) // 2, (HZ1 + HZ2) // 2
hang(HCX, top - 4, HCZ, top)
# альковы с двойными окнами (ахимес) в трёх стенах
for side in ('north', 'west', 'east'):
    for k in (-3, 0, 3):
        if side == 'north':
            outer = [(HCX + k + d, TZ1) for d in (-1, 0, 1)]; inner = [(HCX + k + d, TZ1 + 1) for d in (-1, 0, 1)]
        elif side == 'west':
            outer = [(TX1, HCZ + k + d) for d in (-1, 0, 1)]; inner = [(TX1 + 1, HCZ + k + d) for d in (-1, 0, 1)]
        else:
            outer = [(TX2, HCZ + k + d) for d in (-1, 0, 1)]; inner = [(TX2 - 1, HCZ + k + d) for d in (-1, 0, 1)]
        for x, z in inner:
            for y in range(1, 5):
                b.set(x, y, z, 'air')
            b.set(x, 0, z, TILES[(x + z + k) % 4], facing='north')
            b.set(x, 5, z, 'birch_trapdoor', half='top', facing=side)
        for x, z in outer:
            b.set(x, 1, z, STUC)
            for y in (2, 3, 4):
                b.set(x, y, z, 'glass_pane')
            b.set(x, 5, z, LACE)
        mx, mz = outer[1]
        b.pillar(mx, mz, 2, 3, COL); b.set(mx, 4, mz, CAP)
        # узкое окно выше, в поясе ганча
        ix, iz = inner[1]
        for y in (10, 11):
            b.set(mx, y, mz, 'glass_pane'); b.set(ix, y, iz, 'glass_pane')
# трон султана в среднем алькове севера, ковёр, светильники
b.stairs(HCX, 1, TZ1 + 1, 'dark_oak_stairs', 'north')
b.set(HCX - 1, 1, TZ1 + 1, 'red_carpet'); b.set(HCX + 1, 1, TZ1 + 1, 'red_carpet')
for x in range(HX1 + 2, HX2 - 1):
    for z in range(HZ1 + 2, HZ2 - 1):
        edge = x in (HX1 + 2, HX2 - 2) or z in (HZ1 + 2, HZ2 - 2)
        b.set(x, 1, z, 'yellow_carpet' if edge else ('red_carpet' if (x + z) % 2 else 'orange_carpet'))
for x, z in ((HX1, HZ1), (HX2, HZ1), (HX1, HZ2), (HX2, HZ2)):
    lan(x, 1, z)
for x, z in ((HX1 + 1, HCZ), (HX2 - 1, HCZ), (HCX - 4, HZ2), (HCX + 4, HZ2)):
    b.set(x, 1, z, 'decorated_pot')
for z in (HZ1 + 1, HZ2 - 1):
    b.set(HX1, 2, z, 'red_wall_banner', facing='east'); b.set(HX2, 2, z, 'red_wall_banner', facing='west')
# проход из портика в зал (зал Барки)
b.fill(HCX - 1, 1, TZ2 - 1, HCX + 1, 4, TZ2 + 1, 'air')
b.fill(HCX - 1, 0, TZ2 - 1, HCX + 1, 0, TZ2 + 1, FL)
arch(HCX, 4, TZ2 - 1, 'north'); arch(HCX, 4, TZ2 + 1, 'north')
b.set(HCX, 4, TZ2, 'air'); b.set(HCX - 1, 4, TZ2, STUC); b.set(HCX + 1, 4, TZ2, STUC)
# комната стражи над куполом, лестница в толще стены
b.fill(HX1, top + 1, HZ1, HX2, TH - 1, HZ2, 'air')
for y in range(1, TH):
    b.set(TX1 + 1, y, HZ2, 'ladder', facing='east')
b.set(TX1 + 1, TH, HZ2, 'spruce_trapdoor', half='top', facing='east')
b.set(HCX, top + 1, HCZ, 'cartography_table')
b.set(HX1 + 2, top + 1, HZ1, 'chest', facing='south'); b.set(HX2, top + 1, HZ2, 'barrel', facing='up')
F.place(b, 'weapon_rack', HX2 - 3, top + 1, HZ1, front='south')
for x, z in ((HX1 + 1, HZ1 + 1), (HX2 - 1, HZ1 + 1), (HX1 + 3, HZ2 - 1), (HX2 - 1, HZ2 - 1)):
    lan(x, top + 1, z)
for x, z, ix, iz in ((HCX, TZ1, HCX, TZ1 + 1), (TX1, HCZ, TX1 + 1, HCZ), (TX2, HCZ, TX2 - 1, HCZ)):
    for y in (top + 2, top + 3):
        b.set(x, y, z, 'glass_pane'); b.set(ix, y, iz, 'glass_pane')
# плоская кровля и зубцы
b.fill(TX1, TH, TZ1, TX2, TH, TZ2, 'bricks')
b.set(TX1 + 1, TH, HZ2, 'spruce_trapdoor', half='top', facing='east')
for x, z in ring(TX1, TZ1, TX2, TZ2):
    b.set(x, TH + 1, z, 'bricks')
    if (x + z) % 2 == 0:
        b.set(x, TH + 2, z, 'brick_slab')
# пилястры башни через 3
for x in range(TX1, TX2 + 1, 3):
    b.pillar(x, TZ1 - 1, 1, TH - 1, EXT2); b.stairs(x, TH, TZ1 - 1, EXT2_ST, 'south')
for z in range(TZ1, TZ2, 3):
    for x, f in ((TX1 - 1, 'west'), (TX2 + 1, 'east')):
        b.pillar(x, z, 1, TH - 1, EXT2); b.stairs(x, TH, z, EXT2_ST, INV[f])
for x in range(TX1 - 1, TX2 + 2):
    for z in (TZ1 - 1,):
        for y in (9, 18):
            if empty(x, y, z):
                b.stairs(x, y, z, EXT2_ST, 'south', half='top')
for x in range(TX1, TX2 + 1, 3):
    b.pillar(x, TZ2 + 1, 14, TH - 1, EXT2); b.stairs(x, TH, TZ2 + 1, EXT2_ST, 'north')
for x in range(TX1 - 1, TX2 + 2):
    if empty(x, 18, TZ2 + 1):
        b.stairs(x, 18, TZ2 + 1, EXT2_ST, 'north', half='top')
for x in (HCX - 4, HCX, HCX + 4):
    for y in (top + 2, top + 3):
        b.set(x, y, TZ2, 'glass_pane'); b.set(x, y, TZ2 - 1, 'glass_pane')
for z in range(TZ1, TZ2):
    for x, f in ((TX1 - 1, 'west'), (TX2 + 1, 'east')):
        for y in (9, 18):
            if empty(x, y, z):
                b.stairs(x, y, z, EXT2_ST, INV[f], half='top')

# ---------- Львиный двор ----------
LX1, LZ1, LX2, LZ2 = 25, 0, 64, 46
GN, GS, GW, GE = 12, 34, 29, 59
b.fill(LX1, 1, LZ1, LX2, 12, LZ2, EXT)
b.fill(LX1, 0, LZ1, LX2, 0, LZ2, FL)
b.fill(GW, 1, GN, GE, 12, GS, STUC)
b.fill(GW + 1, 1, GN + 1, GE - 1, 12, GS - 1, 'air')
dado(GW, GN, GE, GS, 1, 2, seed=5)
# двор: пол, каналы, фонтан
b.fill(34, 0, 17, 54, 0, 29, 'calcite')
b.scatter(b.cells(34, 0, 17, 54, 0, 29), [('calcite', 5), (FL, 1)], seed=3)
FX, FZ = 44, 23
for x in range(GW + 1, GE):
    if abs(x - FX) > 2:
        b.set(x, -1, FZ, FL); b.set(x, 0, FZ, 'water')
for z in range(GN + 1, GS):
    if abs(z - FZ) > 2:
        b.set(FX, -1, z, FL); b.set(FX, 0, z, 'water')
# фонтан: чаша на двенадцати львах
b.fill(FX - 2, 0, FZ - 2, FX + 2, 0, FZ + 2, FL)
for x, z in ring(FX - 2, FZ - 2, FX + 2, FZ + 2):
    if abs(x - FX) == 2 and abs(z - FZ) == 2:
        continue
    b.set(x, 1, z, LACE)
b.fill(FX - 1, 1, FZ - 1, FX + 1, 1, FZ + 1, FL)
b.fill(FX - 1, 2, FZ - 1, FX + 1, 2, FZ + 1, 'smooth_quartz_slab')
b.set(FX, 2, FZ, COL); b.set(FX, 3, FZ, 'water_cauldron', level=3)
# колоннада: колонны через 3 по кромке двора, арки с решёткой, ганч, карниз
def colonnade_line(cells, f):
    for i, (x, z) in enumerate(cells):
        if is_(x, 1, z, COL):
            continue
        if i % 3 == 0:
            b.pillar(x, z, 1, 4, COL); b.set(x, 5, z, CAP)
        else:
            b.set(x, 5, z, 'birch_trapdoor', half='top', facing=f)
        b.set(x, 6, z, LACE if i % 3 == 0 else STUC)
        b.set(x, 7, z, 'cut_sandstone')
        ox, oz = OUT[f]
        if empty(x + ox, 7, z + oz):
            b.stairs(x + ox, 7, z + oz, ROOF, INV[f])
colonnade_line([(x, 16) for x in range(33, 56)], 'south')
colonnade_line([(x, 30) for x in range(33, 56)], 'north')
colonnade_line([(33, z) for z in range(16, 31)], 'east')
colonnade_line([(55, z) for z in range(16, 31)], 'west')
for x, z in ((34, 17), (54, 17), (34, 29), (54, 29)):
    if not is_(x, 1, z, 'water'):
        b.pillar(x, z, 1, 4, COL); b.set(x, 5, z, CAP)
# кровля галерей: доски потолка и черепица к стенам
for x1, z1, x2, z2, up in ((GW + 1, GN + 1, GE - 1, 15, 'north'), (GW + 1, 31, GE - 1, GS - 1, 'south'),
                           (GW + 1, 16, 32, 30, 'west'), (56, 16, GE - 1, 30, 'east')):
    b.fill(x1, 7, z1, x2, 7, z2, 'dark_oak_planks')
    lean_roof(x1, x2, z1, z2, 8, up)
for x in range(31, 58, 4):
    hang(x, 5, 14, 7); hang(x, 5, 32, 7)
for z in range(18, 30, 4):
    hang(31, 5, z, 7); hang(57, 5, z, 7)
# павильоны на западе и востоке двора
for px1, px2, f in ((34, 37, 'east'), (51, 54, 'west')):
    for x in (px1, px2):
        for z in (20, 26):
            b.pillar(x, z, 1, 4, COL); b.set(x, 5, z, CAP)
    for x in range(px1 + 1, px2):
        for z in (20, 26):
            b.set(x, 5, z, 'birch_trapdoor', half='top', facing='north' if z == 20 else 'south')
    fx = px2 if f == 'east' else px1
    for z in range(21, 26):
        b.set(fx, 5, z, 'birch_trapdoor', half='top', facing=f)
    for x, z in ring(px1, 20, px2, 26):
        b.set(x, 6, z, LACE if (x + z) % 2 == 0 else STUC)
    b.fill(px1, 7, 20, px2, 7, 26, 'dark_oak_planks')
    b.hip_roof(px1 - 1, 8, 19, px2 + 1, 27, ROOF, top=ROOF_SL)
    hang((px1 + px2) // 2, 4, 23, 7)

# ---------- залы вокруг двора ----------
def hall(x1, z1, x2, z2, door, seed, dome=True, ceil=8):
    # зал: штукатурка, плитка, дверь с аркой; купол-мукарны или плоский потолок на балках
    for x, z in ring(x1 - 1, z1 - 1, x2 + 1, z2 + 1):
        b.pillar(x, z, 1, 12, STUC)
    b.fill(x1, 1, z1, x2, 12, z2, 'air')
    dado(x1 - 1, z1 - 1, x2 + 1, z2 + 1, 1, 2, seed)
    if dome:
        t = muqarnas(x1, z1, x2, z2, 8)
    else:
        t = ceil
        b.fill(x1, ceil, z1, x2, ceil, z2, 'dark_oak_planks')
        for x in range(x1, x2 + 1, 2):
            b.fill(x, ceil - 1, z1, x, ceil - 1, z2, 'stripped_dark_oak_log', axis='z')
    b.fill(x1, t + 1, z1, x2, 12, z2, STUC)
    dx, dz, f = door
    opening3(dx, dz, f)
    return t
# зал Двух сестёр (север) с фонтаном в полу и мирадор Линдарахи
t1 = hall(40, 3, 48, 11, (44, 12, 'north'), 2)
hang(44, t1 - 4, 7, t1)
b.set(44, -1, 7, FL); b.set(44, 0, 7, 'water')
for x, z in ((43, 7), (45, 7), (44, 6), (44, 8)):
    b.set(x, 1, z, 'smooth_quartz_slab')
for x, z in ((41, 4), (47, 4), (41, 10), (47, 10)):
    lan(x, 1, z)
for x in (41, 47):
    for z in (6, 7, 8):
        b.set(x, 1, z, 'cyan_carpet' if z != 7 else 'blue_carpet')
F.place(b, 'coffee_table', 42, 1, 6, front='east')
F.place(b, 'coffee_table', 46, 1, 6, front='west')
b.fill(42, 1, -3, 46, 7, 1, STUC)
b.fill(43, 1, -2, 45, 6, 2, 'air')
b.fill(42, 0, -3, 46, 0, 2, FL)
b.fill(43, 5, 2, 45, 6, 2, STUC)
for x in (43, 45):
    b.set(x, 2, -3, 'glass_pane'); b.set(x, 3, -3, 'glass_pane'); b.set(x, 4, -3, 'glass_pane')
b.pillar(44, -3, 2, 3, COL); b.set(44, 4, -3, CAP)
for z in (-1, 0):
    b.set(42, 2, z, 'glass_pane'); b.set(42, 3, z, 'glass_pane'); b.set(46, 2, z, 'glass_pane'); b.set(46, 3, z, 'glass_pane')
b.hip_roof(41, 8, -4, 47, -1, ROOF, top=ROOF_SL)
b.set(44, 1, -2, 'decorated_pot'); b.set(43, 1, -2, 'cyan_carpet'); b.set(45, 1, -2, 'cyan_carpet')
lan(43, 1, 0); lan(45, 1, 0)
# зал Абенсеррахов (юг): фонтан посредине
t2 = hall(40, 35, 48, 43, (44, 34, 'south'), 3)
hang(44, t2 - 4, 39, t2)
b.fill(43, -1, 38, 45, -1, 40, FL)
b.fill(43, 0, 38, 45, 0, 40, 'water')
for x, z in ring(42, 37, 46, 41):
    b.set(x, 1, z, 'smooth_quartz_slab')
for x, z in ((40, 35), (48, 35), (40, 43), (48, 43)):
    lan(x, 1, z)
b.set(40, 1, 39, 'decorated_pot'); b.set(48, 1, 39, 'decorated_pot')
for x in (41, 47):
    b.set(x, 1, 42, 'red_carpet'); b.set(x, 1, 36, 'red_carpet')
# зал Королей (восток): три алькова под куполами
for k, (z1, z2) in enumerate(((14, 18), (20, 26), (28, 32))):
    zc = (z1 + z2) // 2
    t = hall(60, z1, 62, z2, (GE, zc, 'west'), 4 + k)
    hang(61, t - 3, zc, t)
    b.set(62, 2, zc, ['red_wall_banner', 'green_wall_banner', 'blue_wall_banner'][k], facing='west')
    b.stairs(62, 1, zc - 1, 'dark_oak_stairs', 'east'); b.stairs(62, 1, zc + 1, 'dark_oak_stairs', 'east')
    b.set(61, 1, zc, 'red_carpet' if k != 1 else 'yellow_carpet')
    lan(60, 1, z1); lan(60, 1, z2)
# боковые покои
for x1, z1, x2, z2, door, kind in ((30, 2, 37, 11, (34, 12, 'north'), 'bed'), (51, 2, 58, 11, (54, 12, 'north'), 'library'),
                                   (30, 35, 37, 44, (34, 34, 'south'), 'bath'), (51, 35, 58, 44, (54, 34, 'south'), 'kitchen')):
    hall(x1, z1, x2, z2, door, 5, dome=False)
    hang((x1 + x2) // 2, 4, (z1 + z2) // 2, 8)
    lan(x1, 1, z1); lan(x2, 1, z2)
    if kind == 'bed':
        F.place(b, 'bed_canopy', 32, 1, 3, front='south', wood='cherry', color='cyan')
        b.set(36, 1, 2, 'chest', facing='south'); F.place(b, 'vanity', 37, 1, 7, front='west')
        b.set(33, 1, 8, 'cyan_carpet'); b.set(32, 1, 8, 'cyan_carpet'); b.set(30, 1, 10, 'decorated_pot')
    elif kind == 'library':
        for x in range(51, 59):
            b.set(x, 1, 2, 'bookshelf')
            if x % 2:
                b.set(x, 2, 2, 'bookshelf')
            else:
                b.set(x, 2, 2, 'chiseled_bookshelf', facing='south')
        b.set(54, 1, 6, 'lectern', facing='north'); F.place(b, 'globe', 57, 1, 8, front='west')
        F.place(b, 'desk', 52, 1, 9, front='north'); b.stairs(52, 1, 8, 'dark_oak_stairs', 'north')
    elif kind == 'bath':
        b.fill(31, -1, 38, 36, -1, 42, FL)
        b.fill(31, 0, 38, 36, 0, 42, 'water')
        for x, z in ring(30, 37, 37, 43):
            if empty(x, 1, z):
                b.set(x, 1, z, 'smooth_quartz_slab')
        b.set(30, 1, 36, 'cauldron'); b.set(37, 1, 36, 'water_cauldron', level=2)
    else:
        b.set(51, 1, 44, 'smoker', facing='north'); b.set(52, 1, 44, 'furnace', facing='north'); b.set(53, 1, 44, 'blast_furnace', facing='north')
        b.set(58, 1, 38, 'barrel', facing='west'); b.set(58, 1, 39, 'barrel', facing='west'); b.set(58, 2, 38, 'barrel', facing='west')
        b.set(55, 1, 40, 'oak_planks'); b.set(56, 1, 40, 'oak_planks'); b.set(55, 2, 40, 'decorated_pot'); b.set(56, 2, 40, 'oak_pressure_plate')
        b.set(51, 1, 37, 'water_cauldron', level=3); b.set(57, 1, 44, 'crafting_table')
# кровли залов
b.hip_roof(38, 13, 1, 50, 13, ROOF, top=ROOF_SL)
b.hip_roof(38, 13, 33, 50, 45, ROOF, top=ROOF_SL)
for z1, z2 in ((13, 19), (19, 27), (27, 33)):
    b.hip_roof(59, 13, z1, 64, z2, ROOF, top=ROOF_SL)
for x1, z1, x2, z2 in ((29, 1, 38, 12), (50, 1, 59, 12), (29, 34, 38, 45), (50, 34, 59, 45)):
    b.hip_roof(x1, 13, z1, x2, z2, ROOF, top=ROOF_SL)

# ---------- снаружи Львиного двора: зубцы, пилястры, пояс ----------
for x, z in ring(LX1, LZ1, LX2, LZ2):
    if empty(x, 13, z):
        b.set(x, 13, z, 'bricks')
        if (x + z) % 2 == 0:
            b.set(x, 14, z, 'brick_slab')
def outer_side(cells, f, top, step=4):
    ox, oz = OUT[f]
    for i, (x, z) in enumerate(cells):
        px, pz = x + ox, z + oz
        if not is_(x, 3, z, EXT) and not is_(x, top - 1, z, EXT):
            continue
        if not empty(px, 1, pz):
            # пристройка у стены: пилястра начинается над ней
            if i % step == 0:
                free = [y for y in range(1, top) if empty(px, y, pz) and all(empty(px, yy, pz) for yy in range(y, top))]
                if free:
                    b.pillar(px, pz, free[0], top - 1, EXT2)
                    b.stairs(px, top, pz, EXT2_ST, INV[f])
            continue
        if i % step == 0:
            b.pillar(px, pz, 1, top - 1, EXT2)
            b.stairs(px, top, pz, EXT2_ST, INV[f])
        else:
            b.stairs(px, 1, pz, EXT2_ST, INV[f])
            b.stairs(px, 6, pz, EXT2_ST, INV[f], half='top')
outer_side([(x, MZ2) for x in range(MX1, MX2 + 1)], 'south', 10)
outer_side([(MX1, z) for z in range(MZ1, MZ2 + 1)], 'west', 10)
outer_side([(x, MZ1) for x in range(MX1, MX2 + 1)], 'north', 10)
outer_side([(x, LZ1) for x in range(LX1, LX2 + 1)], 'north', 12, step=3)
outer_side([(x, LZ2) for x in range(LX1, LX2 + 1)], 'south', 12, step=3)
outer_side([(LX2, z) for z in range(LZ1, LZ2 + 1)], 'east', 12, step=3)
# окна второго этажа корпусов Миртов наружу
for z in WINS:
    for x, ix in ((MX1, 1), (MX2, 23)):
        if is_(x, 7, z, EXT) and empty(ix, 7, z):
            b.set(x, 7, z, 'glass_pane'); b.set(x, 8, z, 'glass_pane')

# ---------- обстановка корпусов Миртов и портиков ----------
for z1, z2 in ((CZ1, 18), (20, 32), (34, CZ2)):
    zc = (z1 + z2) // 2
    for x1, x2, wall_f in ((1, 4, 'east'), (20, 23, 'west')):
        xw = x1 if x1 == 1 else x2
        b.set(xw, 1, z1, 'chest', facing=wall_f) if empty(xw, 1, z1) else None
        for x in range(x1 + 1, x2):
            if empty(x, 1, zc):
                b.set(x, 1, zc, 'red_carpet')
            if empty(x, 1, zc + 1):
                b.set(x, 1, zc + 1, 'orange_carpet')
        lan(xw, 1, z2); lan(x2 if x1 == 1 else x1, 1, z1)
        b.set(xw, 6, z1, 'barrel', facing='up')
        F.place(b, 'bed', xw, 6, zc, front='south' if xw == 1 else 'south', wood='cherry', color='cyan')
        lan(xw, 6, z2); lan(x2 if x1 == 1 else x1, 6, z1)
        b.set(x2 if x1 == 1 else x1, 6, z2, 'decorated_pot') if empty(x2 if x1 == 1 else x1, 6, z2) else None
for zz in ((MZ1 + 1, MZ1 + 2), (MZ2 - 2, MZ2 - 1)):
    for x in (2, 22):
        b.set(x, 1, zz[0], 'decorated_pot')
    for x in (4, 20):
        lan(x, 1, zz[1])
    for x in range(7, 18, 5):
        b.stairs(x, 1, zz[0] if zz[0] < 20 else zz[1], 'cherry_stairs', 'north' if zz[0] < 20 else 'south')
    for x in (8, 16):
        hang(x, 6, zz[0] if zz[0] < 20 else zz[1], 8)
for x, z in ((7, CZ1 + 1), (17, CZ1 + 1), (7, CZ2 - 1), (17, CZ2 - 1), (36, 18), (52, 18), (36, 28), (52, 28)):
    lan(x, 1, z)

# ---------- сады: кипарисы, изгороди, дорожки, фонтан ----------
def cypress(x, z, h=7):
    b.set(x, 0, z, 'grass_block')
    b.set(x, 1, z, 'spruce_log')
    for y in range(2, h + 1):
        b.set(x, y, z, 'spruce_leaves', persistent='true')
    for y in range(2, h - 1):
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if empty(x + dx, y, z + dz):
                b.set(x + dx, y, z + dz, 'spruce_leaves', persistent='true')
for x in range(-6, 70, 6):
    for z in (-17, 52):
        cypress(x, z, 7 if (x // 6) % 2 else 6)
for z in range(-11, 50, 6):
    for x in (-7, 68):
        cypress(x, z)
b.scatter(b.cells(GX1, 0, 47, GX2, 0, 49), [('gravel', 3), ('dirt_path', 2)], seed=11)
b.scatter(b.cells(GX1, 0, -15, GX2, 0, -13), [('gravel', 3), ('dirt_path', 2)], seed=12)
for x in range(26, 64):
    b.set(x, 1, 50, 'oak_leaves', persistent='true')
for x in range(-5, 24):
    if x not in range(9, 16):
        b.set(x, 1, 50, 'oak_leaves', persistent='true')
for x, z in ((-3, 25), (66, 23), (6, 47), (18, 47), (30, -14), (56, -14)):
    b.set(x, 1, z, 'red_sandstone_wall'); b.set(x, 2, z, 'lantern')
for x, z in ring(10, 51, 14, 55):
    b.set(x, 0, z, FL); b.set(x, 1, z, 'smooth_quartz_slab')
b.fill(11, 0, 52, 13, 0, 54, 'water')
b.set(12, 0, 53, FL); b.set(12, 1, 53, COL); b.set(12, 2, 53, 'water_cauldron', level=3)
for x, z in ((8, 51), (16, 51), (8, 55), (16, 55)):
    b.set(x, 0, z, 'grass_block'); b.set(x, 1, z, 'flowering_azalea')

# ---------- износ и оттенки ----------
ext = [c for c, s in b.blocks.items() if s == 'minecraft:' + EXT and c[1] >= 1]
b.gradient(ext, ['brown_terracotta', EXT, EXT, EXT], seed=21, spread=1.3)
b.wear([c for c, s in b.blocks.items() if s == 'minecraft:' + EXT], EXT, ['red_terracotta', 'orange_terracotta', 'bricks'], seed=22, low=4, corner=0.25)
stuc = [c for c, s in b.blocks.items() if s == 'minecraft:' + STUC]
b.scatter([c for c in stuc if (c[0] * 3 + c[1] * 7 + c[2] * 5) % 17 == 0], [('cut_sandstone', 2), ('sandstone', 1)], seed=23)

# лестницы держатся только на полной грани
LBACK = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}
for (x, y, z), s in list(b.blocks.items()):
    if s.startswith('minecraft:ladder'):
        f = s.split('facing=')[1].split(',')[0].rstrip(']')
        dx, dz = LBACK[f]
        nb = b.name_at(x + dx, y, z + dz) or 'minecraft:air'
        if nb == 'minecraft:air' or 'pane' in nb:
            b.set(x + dx, y, z + dz, EXT)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    fmts = ('nbt', 'png') if '--quick' in sys.argv else ('nbt', 'datapack', 'materials', 'png')
    print(b.save_all(os.path.join(out, 'alhambra'), formats=fmts))
    print(b.size(), len(b.blocks))
