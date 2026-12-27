# Собор Парижской Богоматери (Нотр-Дам де Пари), масштаб около 1:1, 127 x 49, башни 68, шпиль 96
# Западный фасад: три портала с архивольтами, галерея королей, роза с балконом Девы, большая галерея,
# две башни с колокольнями и террасой. Неф с двойными боковыми нефами, трибуны над ними, капеллы между
# контрфорсами, трансепт с розами на торцах, хор и апсида с двойным обходом и капеллами, аркбутаны в один пролёт,
# крутая свинцовая крыша с дубовой "лесной" основой, шпиль над средокрестием с медными апостолами.
# Интерьер: шахматный пол, скамьи, главный алтарь, хоры, орган на западной трибуне, люстры, капеллы с алтарями,
# архив и комната звонарей в башнях, колокола.
import math, os, sys
here = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(here, '..', '..', 'scripts'))
from mcb import Build, OPP
import monument as M

b = Build('notre_dame_de_paris', mode='vanilla')
W = 'end_stone_bricks'             # парижский известняк
WS = 'end_stone_brick_stairs'
WSL = 'end_stone_brick_slab'
WW = 'end_stone_brick_wall'
TR = 'chiseled_stone_bricks'
ROOF = 'deepslate_tiles'
ROOFS = 'deepslate_tile_stairs'
GLASS = ['blue_stained_glass_pane', 'red_stained_glass_pane', 'blue_stained_glass_pane', 'purple_stained_glass_pane']
CZ = 24
ZM = lambda z: 2 * CZ - z          # зеркало север-юг
BAYS_NAVE = list(range(12, 67, 6))     # опоры нефа x = 12..66
BAYS_CHOIR = list(range(78, 103, 6))   # опоры хора x = 78..102
AX, AZ = 102, CZ                      # центр апсиды
TRANS = (66, 78)                      # трансепт x 66..78
SPRING, VTOP = 24, 35                 # пята и верх свода нефа
RB = 36                               # низ крыши


def sym(z):
    return (z, ZM(z)) if z != CZ else (z,)


def in_apse(x, z):
    return x > AX


def section(x):
    # обычный пролёт нефа или хора (не трансепт, не апсида, не башни)
    return 12 <= x <= 102 and not (TRANS[0] <= x <= TRANS[1])


def hang(x, y, z):
    # подвесной фонарь на цепи до ближайшего блока над ним
    b.set(x, y, z, 'lantern', hanging='true')
    yy = y + 1
    while yy < y + 30 and b.name_at(x, yy, z) in (None, 'minecraft:air'):
        b.set(x, yy, z, 'chain'); yy += 1


# ---------- площадь и пол ----------
for x in range(-22, 131):
    for z in range(-6, 55):
        k = (x * 5 + z * 3) % 13
        b.set(x, 0, z, 'stone_bricks' if k < 7 else ('polished_andesite' if k < 11 else 'cracked_stone_bricks'))
for x in range(-22, -2):
    for z in range(4, 45):
        if (x + z) % 6 == 0:
            b.set(x, 0, z, 'smooth_stone')

# ---------- стены пролётов нефа и хора ----------
def bay_walls(x0, x1, apse_cut=False):
    for x in range(x0, x1 + 1):
        for zz in sym(3):
            for y in range(1, 15):
                b.set(x, y, zz, W)              # наружная стена капелл
        for zz in sym(8):
            for y in range(1, 22):
                b.set(x, y, zz, W)              # стена капелл к нефу и наружная стена трибун
        for zz in sym(13):
            for y in range(1, 14):
                b.set(x, y, zz, W)              # между боковыми нефами
        for zz in sym(18):
            for y in range(1, VTOP + 1):
                b.set(x, y, zz, W)              # стена главного нефа
        # перекрытия: своды боковых нефов и пол трибун, крыша капелл
        for zz in list(range(4, 18)) + [ZM(z) for z in range(4, 18)]:
            b.set(x, 13, zz, 'stone_bricks')
        for zz in list(range(9, 18)) + [ZM(z) for z in range(9, 18)]:
            b.set(x, 21, zz, 'stone_bricks')    # потолок трибун
        for z in range(4, 8):
            h = 15 + int((z - 4) * 1.7)
            for zz, f in ((z, 'south'), (ZM(z), 'north')):
                for y in range(14, h):
                    b.set(x, y, zz, 'dark_oak_planks')
                b.stairs(x, h, zz, ROOFS, facing=f)
        for zz in sym(3):
            b.set(x, 15, zz, WW)                # парапет над капеллами
        # свод нефа
    M.vault(b, x0, 19, x1, 29, SPRING, axis='x', block='stone_bricks', kind='pointed', stair='stone_brick_stairs',
            rib=TR, rib_every=6, rib_phase=0, top=VTOP)
    for zl in ((4, 7), (9, 12), (14, 17)):
        for za, zb in (zl, (ZM(zl[1]), ZM(zl[0]))):
            M.vault(b, x0, za, x1, zb, 9, axis='x', block='stone_bricks', kind='pointed', stair='stone_brick_stairs', top=13)


for xa, xb in ((12, 65), (79, 102)):
    bay_walls(xa, xb)

# опоры и проёмы по пролётам
def bay_openings(x0):
    # x0: ось опоры; пролёт до x0+6
    for zz in sym(18):
        out = 'north' if zz < CZ else 'south'
        # главная аркада: стрельчатая, пролёт 5
        M.opening(b, x0 + 1, 1, zz, 'x', 5, 6, 'pointed', frame=TR, out=out)
        # трибуна: двойной проём
        M.opening(b, x0 + 1, 14, zz, 'x', 2, 3, 'pointed', out=out)
        M.opening(b, x0 + 4, 14, zz, 'x', 2, 3, 'pointed', out=out)
        b.set(x0 + 3, 18, zz, TR)
        # окно верхнего яруса (клеристорий) с витражом
        M.lancet(b, x0 + 2, 26, zz, 'x', 3, 4, glass=GLASS[(x0 // 6) % 4], frame=TR, out=out, mullion=None)
        # пилястры-тяги на опорах внутри нефа до пяты свода
        zin = 19 if zz < CZ else 29
        for y in range(1, SPRING + 1):
            b.set(x0, y, zin, W)
        b.set(x0, 1, zin, 'stone_bricks')
        b.stairs(x0, SPRING + 1, zin, 'stone_brick_stairs', facing='north' if zz < CZ else 'south', half='top')
        b.set(x0, 11, zin, TR)
    for zz in sym(13):
        M.opening(b, x0 + 1, 1, zz, 'x', 5, 4, 'pointed', out='north' if zz < CZ else 'south')
    for zz in sym(8):
        M.opening(b, x0 + 1, 1, zz, 'x', 5, 4, 'pointed', out='north' if zz < CZ else 'south')
        # окна трибун: круглые розочки
        for zz2 in (zz,):
            M.rose(b, x0 + 3, 17, zz2, 2, 'x', glass=('blue_stained_glass_pane', 'red_stained_glass_pane'),
                   frame=W, spokes=6, center='yellow_stained_glass_pane', rings=0)
    for zz in sym(3):
        M.lancet(b, x0 + 2, 4, zz, 'x', 3, 5, glass=GLASS[(x0 // 6 + 1) % 4], frame=TR,
                 out='north' if zz < CZ else 'south', mullion=None)
    # круглые колонны между нефами
    for zz in sym(13):
        M.round_column(b, x0, zz, 1, 12, r=0, shaft='stone_bricks', base='polished_andesite', cap=TR)
    for zz in sym(8):
        for y in range(1, 14):
            b.set(x0, y, zz, W)


for x0 in BAYS_NAVE[:-1] + BAYS_CHOIR[:-1]:
    bay_openings(x0)

# окна верхнего яруса прорезают свод (распалубки)
for x in list(range(12, 66)) + list(range(79, 103)):
    for zz in sym(18):
        if b.name_at(x, 28, zz) and 'glass' in b.name_at(x, 28, zz):
            for y in range(26, 34):
                if 'glass' in (b.name_at(x, y, zz) or ''):
                    zi = 19 if zz < CZ else 29
                    for k in range(2):
                        zk = zi + k if zz < CZ else zi - k
                        if y > SPRING + 1:
                            b.set(x, y, zk, 'air')

# ---------- трансепт ----------
T0, T1 = TRANS
for x in range(T0, T1 + 1):
    for z in range(1, 48):
        if x in (T0, T1) and not (9 <= z <= 39):
            for y in range(1, VTOP + 1):
                b.set(x, y, z, W)
        if x in (T0, T1) and (9 <= z <= 17 or 31 <= z <= 39):
            for y in range(21, VTOP + 1):
                b.set(x, y, z, W)               # верхние стены трансепта над крышами боковых нефов
    for z in (1, 47):
        for y in range(1, VTOP + 1):
            b.set(x, y, z, W)
# крестовый свод средокрестия и своды рукавов трансепта
def groin(x0, x1, z0, z1):
    W1, W2 = z1 - z0 + 1, x1 - x0 + 1
    px = []
    for i in range(W1):
        u = i + 0.5 - W1 / 2.0; h = 0
        while M.arch_open(u, h + 0.5, W1, 0, 'pointed'):
            h += 1
        px.append(h)
    pz = []
    for i in range(W2):
        u = i + 0.5 - W2 / 2.0; h = 0
        while M.arch_open(u, h + 0.5, W2, 0, 'pointed'):
            h += 1
        pz.append(h)
    for i, x in enumerate(range(x0, x1 + 1)):
        for j, z in enumerate(range(z0, z1 + 1)):
            for y in range(SPRING + max(px[j], pz[i]), VTOP + 1):
                diag = abs((x - x0) - (z - z0) * W2 / W1) < 0.8 or abs((x - x0) - (z1 - z) * W2 / W1) < 0.8
                b.set(x, y, z, TR if diag and y <= SPRING + max(px[j], pz[i]) + 1 else 'stone_bricks')
groin(T0 + 1, T1 - 1, 19, 29)
M.vault(b, T0 + 1, 2, T1 - 1, 18, SPRING, axis='z', block='stone_bricks', kind='pointed', stair='stone_brick_stairs',
        rib=TR, rib_every=6, rib_phase=6, top=VTOP)
M.vault(b, T0 + 1, 30, T1 - 1, 46, SPRING, axis='z', block='stone_bricks', kind='pointed', stair='stone_brick_stairs',
        rib=TR, rib_every=6, rib_phase=6, top=VTOP)
# опоры средокрестия
for x in (T0, T1):
    for z in (18, 30):
        M.round_column(b, x, z, 1, SPRING, r=1, shaft=W, base='stone_bricks', cap=TR)
# торцы трансепта: портал, галерея, роза, окна по бокам
for zz, out in ((1, 'north'), (47, 'south')):
    M.opening(b, 70, 1, zz, 'x', 5, 6, 'pointed', fill=None, frame=TR, out=out, depth=1)
    for x in range(70, 75):
        for y in range(1, 3):
            b.set(x, y, zz, 'air')
    b.door(71, 1, zz, 'dark_oak_door', facing=out, hinge='left')
    b.door(73, 1, zz, 'dark_oak_door', facing=out, hinge='right')
    b.set(72, 1, zz, W); b.set(72, 2, zz, W)
    for x in range(70, 75):
        for y in range(3, 13):
            if b.name_at(x, y, zz) == 'minecraft:air':
                b.set(x, y, zz, TR if (x + y) % 2 else 'stone_bricks')   # тимпан
    for x in range(67, 78):
        if x % 2 == 0:
            for y in range(15, 18):
                b.set(x, y, zz, 'air')
            b.set(x, 15, zz, WW)                # галерея над порталом
    M.rose(b, 72, 25, zz, 5, 'x', glass=('blue_stained_glass', 'red_stained_glass', 'purple_stained_glass'),
           frame='stone_bricks', spokes=12, center='yellow_stained_glass', rings=2)
    for x in (67, 76):
        M.lancet(b, x, 6, zz, 'x', 2, 6, glass='blue_stained_glass_pane', frame=TR, out=out)
for x0 in (T0, T1):
    for zl in (10, 14, 32, 36):
        M.lancet(b, x0, 26, zl, 'z', 3, 4, glass=GLASS[zl % 4], frame=TR, out='west' if x0 == T0 else 'east')
# окна в боковых стенах рукавов трансепта
for x0 in (T0, T1):
    for zl in ((3, 7), (41, 45)):
        out = 'west' if x0 == T0 else 'east'
        M.lancet(b, x0, 5, zl[0] + 1, 'z', 3, 6, glass=GLASS[zl[0] % 4], frame=TR, out=out)
        M.lancet(b, x0, 22, zl[0] + 1, 'z', 3, 5, glass=GLASS[(zl[0] + 1) % 4], frame=TR, out=out)

# ---------- апсида: полукруг хора с двойным обходом и капеллами ----------
def polar(x, z):
    return math.hypot(x - AX, z - AZ), math.degrees(math.atan2(z - AZ, x - AX))

for x in range(AX + 1, AX + 25):
    for z in range(0, 49):
        r, a = polar(x, z)
        if r < 6.0:
            continue
        if 6.0 <= r < 7.0:
            for y in range(1, VTOP + 1):
                b.set(x, y, z, W)               # стена хора
        elif r < 16.0:
            b.set(x, 13, z, 'stone_bricks')
            b.set(x, 21, z, 'stone_bricks')
            for y in range(9, 13):
                hh = 9 + int(abs(math.sin(r * 1.1)) * 0)
            for y in range(10, 13):
                b.set(x, y, z, 'stone_bricks') if y >= 11 + (0 if abs(r - 11.5) > 2.2 else 1) else None
        if 15.5 <= r < 16.5:
            for y in range(1, 22):
                b.set(x, y, z, W)               # стена обхода и трибун
        elif 16.5 <= r < 19.5:
            b.set(x, 13, z, 'stone_bricks')
        elif 19.5 <= r < 20.5:
            for y in range(1, 15):
                b.set(x, y, z, W)               # наружная стена капелл
            b.set(x, 15, z, WW)
        # колонны кольца между обходами
        if 11.0 <= r < 12.0 and int(round(a)) % 18 == 0:
            for y in range(1, 13):
                b.set(x, y, z, 'stone_bricks')
        if 15.5 <= r < 16.5 and a % 30 > 6 and a % 30 < 24:
            pass
# проёмы в стене хора (аркада, трибуна, окна) и в стене обхода к капеллам
for x in range(AX + 1, AX + 25):
    for z in range(0, 49):
        r, a = polar(x, z)
        sec = (a + 90) % 30                   # семь секторов по 30 градусов
        u = (sec - 15) / 30.0 * 2 * math.pi * r / 12
        if 6.0 <= r < 7.0:
            for y in range(1, 13):
                if M.arch_open(u, y - 0.5, 4, 5, 'pointed'):
                    b.set(x, y, z, 'air')
            for y in range(14, 21):
                if M.arch_open(u, y - 13.5, 2, 3, 'pointed'):
                    b.set(x, y, z, 'air')
            for y in range(25, 34):
                if M.arch_open(u, y - 24.5, 2, 5, 'pointed'):
                    b.set(x, y, z, GLASS[int((a + 90) // 30) % 4])
        secc = (a + 15) % 30                  # капеллы по осям 0, 30, 60, 90 градусов, опоры между ними
        uc = (secc - 15) / 30.0 * 2 * math.pi * r / 12
        if 15.5 <= r < 16.5:
            for y in range(1, 12):
                if M.arch_open(uc * 1.6, y - 0.5, 4, 5, 'pointed'):
                    b.set(x, y, z, 'air')
            for y in range(15, 20):
                if M.arch_open(uc * 1.6, y - 14.5, 2, 2, 'pointed'):
                    b.set(x, y, z, GLASS[int((a + 105) // 30) % 4])   # окна трибун обхода
        if 16.5 <= r < 17.3 and not b.get(x, 20, z):
            b.stairs(x, 20, z, WS, facing=max(('north', 'south', 'east', 'west'),
                     key=lambda f: -math.hypot(x + {'east': 1, 'west': -1}.get(f, 0) - AX, z + {'south': 1, 'north': -1}.get(f, 0) - AZ)), half='top')
        if 20.5 <= r < 21.3:
            b.stairs(x, 13, z, WS, facing=max(('north', 'south', 'east', 'west'),
                     key=lambda f: -math.hypot(x + {'east': 1, 'west': -1}.get(f, 0) - AX, z + {'south': 1, 'north': -1}.get(f, 0) - AZ)), half='top')
        if 19.5 <= r < 20.5:
            for y in range(4, 13):
                if M.arch_open(uc * 2.0, y - 3.5, 2, 6, 'pointed'):
                    b.set(x, y, z, GLASS[int((a + 90) // 30 + 1) % 4])
# свод апсиды: полукупол над хором
for x in range(AX, AX + 7):
    for z in range(CZ - 6, CZ + 7):
        r, a = polar(x, z)
        if r < 6.0:
            for y in range(SPRING, VTOP + 1):
                dy = y - SPRING
                if math.hypot(r, dy * 0.6) >= 6.0 or y >= 33:
                    b.set(x, y, z, 'stone_bricks')
# дуги свода над обходом
for x in range(AX + 1, AX + 17):
    for z in range(0, 49):
        r, a = polar(x, z)
        if 7.0 <= r < 15.5 and b.name_at(x, 12, z) is None:
            if abs(r - 11.5) > 3.0:
                b.set(x, 12, z, 'stone_bricks')

# ---------- контрфорсы и аркбутаны ----------
def culee(x, z0, z1, top=27):
    for xx in (x - 1, x, x + 1):
        for z in range(z0, z1 + 1):
            for y in range(1, top + 1):
                b.set(xx, y, z, W)
    zc = (z0 + z1) // 2
    out = 'north' if z0 < CZ else 'south'
    zo = z0 if z0 < CZ else z1
    for xx in (x - 1, x, x + 1):
        b.stairs(xx, top + 1, zo, WS, facing=OPP[out])
        b.stairs(xx, 9, zo + (-1 if out == 'north' else 1), WS, facing=OPP[out])
        b.set(xx, 8, zo + (-1 if out == 'north' else 1), W)
        for y in range(1, 8):
            b.set(xx, y, zo + (-1 if out == 'north' else 1), W)
    M.pinnacle(b, x, top + 1, zc, base=W, wall=WW, h=3)
    for xx in (x - 1, x + 1):
        b.set(xx, top + 2, zc, WW)

for x0 in BAYS_NAVE + BAYS_CHOIR:
    if TRANS[0] <= x0 <= TRANS[1]:
        continue
    for z0, z1, zw in ((0, 2, 17), (46, 48, 31)):
        culee(x0, z0, z1)
        zp = 2 if z0 == 0 else 46
        M.flying_buttress(b, (x0, 28, zp), (x0, 33, zw), block=W, stair=WS, under=WS)
# апсида: опоры по радиусам и аркбутаны к стене хора
for ang in (-75, -45, -15, 15, 45, 75):
    t = math.radians(ang)
    for rr in range(21, 24):
        x = int(round(AX + rr * math.cos(t))); z = int(round(AZ + rr * math.sin(t)))
        for y in range(1, 28):
            b.set(x, y, z, W)
            for dx, dz in ((1, 0), (0, 1)):
                b.set(x + dx, y, z + dz, W)
    xt = int(round(AX + 22 * math.cos(t))); zt = int(round(AZ + 22 * math.sin(t)))
    M.pinnacle(b, xt, 28, zt, base=W, wall=WW, h=3)
    xp = int(round(AX + 20.5 * math.cos(t))); zp = int(round(AZ + 20.5 * math.sin(t)))
    xw = int(round(AX + 7.5 * math.cos(t))); zw = int(round(AZ + 7.5 * math.sin(t)))
    M.flying_buttress(b, (xp, 28, zp), (xw, 33, zw), block=W, stair=WS, under=None)

# ---------- крыши ----------
def roof_h(x, z):
    h = None
    if 3 <= x <= AX and 17 <= z <= 31:
        h = RB + 2 * min(z - 17, 31 - z)
    if T0 - 1 <= x <= T1 + 1 and 1 <= z <= 47:
        h2 = RB + 2 * min(x - (T0 - 1), (T1 + 1) - x)
        h = h2 if h is None else max(h, h2)
    if x > AX:
        r = math.hypot(x - AX, z - AZ)
        if r <= 7.4:
            h2 = RB + int(round(2 * (7 - r))) if r <= 7 else RB
            h = h2 if h is None else max(h, h2)
    return h

def aisle_h(x, z):
    if section(x) and (8 <= z <= 17 or 31 <= z <= 40):
        d = z - 8 if z < CZ else 40 - z
        return 22 + d // 3
    if x > AX:
        r = math.hypot(x - AX, z - AZ)
        if 7.0 <= r < 16.5:
            return 22 + int((16.5 - r) // 2)
        if 16.5 <= r < 19.6:
            return 15 + int((19.6 - r) * 1.5)
    return None

H = {}
for x in range(3, AX + 9):
    for z in range(0, 49):
        h = roof_h(x, z)
        if h is not None:
            H[(x, z)] = h
STEP = {'east': (1, 0), 'west': (-1, 0), 'south': (0, 1), 'north': (0, -1)}
for (x, z), h in H.items():
    base = RB if not (x > AX) else RB
    for y in range(base, h):
        b.set(x, y, z, 'dark_oak_planks')     # дубовый "лес" под свинцом
    if h - 1 >= base:
        b.set(x, h - 1, z, ROOF)
    up = max(STEP, key=lambda d: H.get((x + STEP[d][0], z + STEP[d][1]), -1))
    if H.get((x + STEP[up][0], z + STEP[up][1]), -1) > h:
        b.stairs(x, h, z, ROOFS, facing=up)
    else:
        b.set(x, h, z, 'deepslate_tile_wall')   # гребень
# западный щипец нефа за большой галереей
for z in range(17, 32):
    for y in range(RB - 1, RB + 16):
        if b.name_at(3, y, z) in ('minecraft:dark_oak_planks', 'minecraft:deepslate_tiles') or (y == RB - 1):
            b.set(3, y, z, W)
M.rose(b, 3, RB + 5, CZ, 2, 'z', glass=('blue_stained_glass', 'red_stained_glass'), frame=TR, spokes=6,
       center='yellow_stained_glass', rings=0)
b.set(3, RB + 15, CZ, TR); b.set(3, RB + 16, CZ, WW); b.set(3, RB + 17, CZ, 'lightning_rod', facing='up')
# гребень крыши: кованые украшения
for x in range(14, AX, 4):
    if not (T0 <= x <= T1):
        b.set(x, RB + 15, CZ, 'lightning_rod', facing='up')
# торцы рукавов трансепта: каменные щипцы вместо дерева
for zz in (1, 47):
    for x in range(T0 - 1, T1 + 2):
        for y in range(RB, RB + 16):
            if b.name_at(x, y, zz) in ('minecraft:dark_oak_planks', 'minecraft:deepslate_tiles'):
                b.set(x, y, zz, W)
    M.rose(b, 72, RB + 6, zz, 2, 'x', glass=('blue_stained_glass', 'red_stained_glass'), frame=TR, spokes=6,
           center='yellow_stained_glass', rings=0)
    b.set(72, RB + 15, zz, TR); b.set(72, RB + 16, zz, WW); b.set(72, RB + 17, zz, 'lightning_rod', facing='up')
# крыши боковых нефов и обхода
for x in range(12, AX + 22):
    for z in range(0, 49):
        h = aisle_h(x, z)
        if h is None:
            continue
        for y in range(22 if h >= 22 else 14, h):
            b.set(x, y, z, 'dark_oak_planks' if y < h - 2 else ROOF)
        nz = z + (1 if z < CZ else -1)
        hn = aisle_h(x, nz) if x <= AX else None
        if x > AX:
            face = max(STEP, key=lambda d: -math.hypot(x + STEP[d][0] - AX, z + STEP[d][1] - AZ))
            hn = aisle_h(x + STEP[face][0], z + STEP[face][1])
            hn = 99 if hn is None else hn
        else:
            face = 'south' if z < CZ else 'north'
        if hn is not None and hn > h:
            b.stairs(x, h, z, ROOFS, facing=face)
        else:
            b.set(x, h, z, ROOF)
# парапет на стене трибун и водостоки-горгульи
for x in list(range(12, 66)) + list(range(79, 103)):
    for zz in sym(8):
        if x % 6 == 3:
            out = 'north' if zz < CZ else 'south'
            b.stairs(x, 21, zz + (-1 if out == 'north' else 1), 'stone_brick_stairs', facing=OPP[out], half='top')

# ---------- шпиль над средокрестием ----------
SX, SY = 72, RB + 14
for y in range(SY - 2, SY + 10):
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            if max(abs(dx), abs(dz)) <= 4 and abs(dx) + abs(dz) <= 5.7:
                inner = max(abs(dx), abs(dz)) <= 3 and abs(dx) + abs(dz) <= 4.3
                if not inner:
                    b.set(SX + dx, y, CZ + dz, 'polished_deepslate')
for ang in range(0, 360, 45):
    t = math.radians(ang)
    x = SX + int(round(3.6 * math.cos(t))); z = CZ + int(round(3.6 * math.sin(t)))
    for y in range(SY + 1, SY + 8):
        b.set(x, y, z, 'air')
    b.set(x, SY + 1, z, 'iron_bars'); b.set(x, SY + 2, z, 'iron_bars')
for dx in range(-4, 5):
    for dz in range(-4, 5):
        if max(abs(dx), abs(dz)) <= 4 and abs(dx) + abs(dz) <= 5.7:
            b.set(SX + dx, SY + 10, CZ + dz, 'polished_deepslate_slab', type='bottom')
            if max(abs(dx), abs(dz)) == 4 or abs(dx) + abs(dz) >= 5:
                b.set(SX + dx, SY + 10, CZ + dz, 'polished_deepslate_wall')
b.set(SX, SY + 9, CZ, 'dark_oak_planks'); b.set(SX, SY + 8, CZ, 'bell', attachment='ceiling', facing='north')
b.set(SX + 2, SY, CZ, 'lantern'); b.set(SX - 2, SY, CZ, 'barrel', facing='up')
M.spire(b, SX, CZ, SY + 10, 4, 36, block='deepslate_tiles', edge='oxidized_cut_copper', top='lightning_rod')
# медные апостолы на скатах у основания шпиля
for dx, dz in ((-6, -6), (6, -6), (-6, 6), (6, 6)):
    x, z = SX + dx, CZ + dz
    h = H.get((x, z), RB)
    b.set(x, h + 1, z, 'oxidized_copper')
    b.set(x, h + 2, z, 'oxidized_cut_copper_stairs', facing='north', half='top')
    b.set(x, h + 3, z, 'oxidized_chiseled_copper')

# ---------- западный фасад и башни ----------
FZ0, FZ1 = 4, 44
for x in range(0, 12):
    for z in range(FZ0, FZ1 + 1):
        tower = z <= 15 or z >= 33
        top = 62 if tower else 44
        edge = x in (0, 11) or z in (FZ0, 15, 16, 32, 33, FZ1) or (not tower and x == 0)
        for y in range(1, top + 1):
            if edge or not tower and z in (17, 18, 30, 31):
                b.set(x, y, z, W)
# средняя часть между башнями открыта в неф: продолжаем свод нефа
M.vault(b, 1, 19, 11, 29, SPRING, axis='x', block='stone_bricks', kind='pointed', stair='stone_brick_stairs', top=VTOP)
for x in range(1, 3):
    for z in range(FZ0 + 1, FZ1):
        b.set(x, 34, z, 'stone_bricks')         # пол большой галереи
        for y in range(35, 44):
            b.set(x, y, z, 'air') if 16 < z < 32 else None
# полы башен
TFL = (13, 21, 34, 44, 62)
for x in range(1, 11):
    for z in list(range(5, 15)) + list(range(34, 44)):
        for y in TFL:
            b.set(x, y, z, 'stone_bricks' if y != 44 else 'dark_oak_planks')
# лестницы-стремянки в углу каждой башни через все этажи
for z, f in ((5, 'south'), (43, 'north')):
    for y in range(1, 63):
        b.set(5, y, z, 'ladder', facing=f)
# угловые контрфорсы башен, ступенчатые
for z in (FZ0, 15, 33, FZ1):
    out = 'north' if z in (FZ0, 33) else 'south'
    for zz in (z, z + (1 if out == 'south' else -1) * 0):
        M.buttress(b, 0, z, 1, 60, 'west', depth=2, block=W, stair=WS, drop=18)
for z in (FZ0, FZ1):
    for x in (2, 9):
        M.buttress(b, x, z, 1, 60, 'north' if z == FZ0 else 'south', depth=2, block=W, stair=WS, drop=18)

def portal(zc, w, hs, depth=3):
    # глубокий портал: ступенчатые архивольты внутрь стены, двери, центральный столб с статуей, тимпан
    for k in range(depth):
        ww = w - 2 * k
        M.opening(b, k, 1, zc - ww // 2, 'z', ww, hs, 'pointed', fill=None, out='west')
        # архивольты: рамка по контуру на каждом шаге
        hh = M.arch_height(ww, hs, 'pointed')
        for j in range(hh + 1):
            for i in (-1, ww):
                c = (k, 1 + j, zc - ww // 2 + i)
                if b.name_at(*c) == 'minecraft:' + W:
                    b.set(*c, TR if (j + k) % 2 == 0 else 'stone_bricks')
    zb = zc - (w - 2 * depth) // 2
    wi = w - 2 * depth
    xb = depth
    for z in range(zb - 1, zb + wi + 1):
        for y in range(1, M.arch_height(wi, hs, 'pointed') + 2):
            b.set(xb, y, z, TR if (y + z) % 3 == 0 else 'stone_bricks')
    # дверной проём в стене
    for z in range(zb, zb + wi):
        for y in range(1, 3):
            b.set(xb, y, z, 'air')
    if wi >= 3:
        b.door(xb, 1, zb, 'dark_oak_door', facing='west', hinge='right')
        b.door(xb, 1, zb + wi - 1, 'dark_oak_door', facing='west', hinge='left')
        for z in range(zb + 1, zb + wi - 1):
            b.set(xb, 1, z, 'polished_andesite'); b.set(xb, 2, z, 'andesite_wall')
            b.set(xb - 1, 1, z, 'polished_andesite_slab', type='bottom')
            M.statue(b, xb - 1, 1, z, 'west', mat='calcite')
    else:
        b.door(xb, 1, zb, 'dark_oak_door', facing='west', hinge='left')
    b.set(xb, 3, zb - 1, 'polished_andesite'); b.set(xb, 3, zb + wi, 'polished_andesite')
    for z in range(zb, zb + wi):
        b.set(xb, 3, z, 'polished_diorite')     # перемычка
    # статуи святых в откосах портала
    for k in range(depth):
        ww = w - 2 * k
        for z in (zc - ww // 2 - 1, zc - ww // 2 + ww):
            pass

portal(CZ, 9, 6, depth=3)
portal(9, 7, 5, depth=2)
portal(39, 7, 5, depth=2)
for z in range(FZ0 + 1, FZ1):
    if z % 2 == 0 and b.name_at(0, 13, z) and 'end_stone' in b.name_at(0, 13, z):
        for y in range(11, 15):
            if b.name_at(0, y, z) and b.name_at(-1, y, z) is None:
                b.set(-1, y, z, WW)
# галерея королей: 28 ниш со статуями
for z in range(FZ0 + 1, FZ1):
    if z % 3 == 1:
        for y in range(16, 20):
            b.set(0, y, z, 'air')
        b.set(1, 16, z, W)
        b.set(0, 16, z, 'polished_andesite_slab', type='top')
        b.set(0, 17, z, 'polished_andesite')
        b.stairs(0, 18, z, 'polished_andesite_stairs', facing='east', half='top')
        b.set(0, 19, z, TR)
        b.stairs(-1, 20, z, WS, facing='east', half='top')
    else:
        for y in range(16, 20):
            b.set(-1, y, z, WW)
for z in range(FZ0, FZ1 + 1):
    b.set(-1, 15, z, WSL, type='top')
    b.stairs(-1, 20, z, WS, facing='east', half='top')
    b.set(-1, 21, z, WSL, type='bottom')
    b.set(-2, 21, z, WSL, type='top')
    b.set(-2, 22, z, WW)                        # балкон Девы
# статуя Девы с ангелами на балконе
for z, mat in ((CZ, 'quartz'), (CZ - 4, 'calcite'), (CZ + 4, 'calcite')):
    b.set(-1, 22, z, 'air')
    M.statue(b, -1, 21, z, 'west', mat=mat)
    b.set(-1, 21, z, WSL, type='bottom') if False else None
# большая роза
M.rose(b, 0, 28, CZ, 6, 'z', glass=('blue_stained_glass', 'red_stained_glass', 'purple_stained_glass'),
       frame='stone_bricks', spokes=12, center='yellow_stained_glass', rings=2)
for zz in (CZ - 7, CZ + 7):
    for y in range(21, 35):
        b.set(0, y, zz, TR if y % 3 == 0 else W)
# окна башен на уровне розы: парные стрельчатые глухие арки
for zc in (9, 39):
    for zz in (zc - 3, zc + 1):
        M.opening(b, 0, 23, zz, 'z', 2, 6, 'pointed', fill='glass_pane', frame=TR, out='west')
# большая галерея: колоннада во всю ширину
for z in range(FZ0 + 1, FZ1):
    for y in range(35, 44):
        b.set(0, y, z, 'air' if z % 2 == 0 else WW)
    b.set(0, 34, z, WSL, type='top')
    b.set(0, 35, z, W)
    if z % 2 == 0:
        b.stairs(0, 42, z, WS, facing='east', half='top')
    b.set(0, 43, z, W)
    b.set(-1, 44, z, WW)
    b.set(0, 44, z, W)
for z in range(FZ0 + 1, FZ1):
    b.set(1, 34, z, W)
    b.set(-1, 34, z, WSL, type='top')
for z in range(FZ0 + 3, FZ1, 6):
    b.set(2, 35, z, 'lantern')
# химеры на углах галереи
for z in (FZ0, FZ1, 15, 33):
    b.stairs(-1, 45, z, 'stone_brick_stairs', facing='east')
    b.set(-1, 46, z, 'skeleton_skull', rotation='4')
# колокольни: по две высокие стрельчатые арки с жалюзи на каждой стороне башни
LOUV = {'west': 'spruce_trapdoor[facing=west,open=true,half=bottom]', 'east': 'spruce_trapdoor[facing=east,open=true,half=bottom]',
        'north': 'spruce_trapdoor[facing=north,open=true,half=bottom]', 'south': 'spruce_trapdoor[facing=south,open=true,half=bottom]'}
for z0, z1 in ((FZ0, 15), (33, FZ1)):
    for zz in (z0 + 2, z0 + 7):
        M.opening(b, 0, 46, zz, 'z', 3, 13, 'pointed', fill=LOUV['west'], frame=TR, out='west')
        M.opening(b, 11, 46, zz, 'z', 3, 13, 'pointed', fill=LOUV['east'], frame=TR, out='east')
    for zf, out in ((z0, 'north'), (z1, 'south')):
        for xx in (2, 7):
            M.opening(b, xx, 46, zf, 'x', 3, 13, 'pointed', fill=LOUV[out], frame=TR, out=out)
    # терраса и парапет с башенками по углам
    for x in range(-1, 13):
        for z in range(z0 - 1, z1 + 2):
            if x in (-1, 12) or z in (z0 - 1, z1 + 1):
                b.set(x, 62, z, WSL, type='top')
                b.set(x, 63, z, WW)
    for x, z in ((0, z0), (11, z0), (0, z1), (11, z1)):
        for y in range(63, 67):
            b.set(x, y, z, W)
        b.set(x, 67, z, WSL, type='bottom') if False else None
        M.pinnacle(b, x, 67, z, base=TR, wall=WW, h=1)
    for x in range(1, 11):
        for z in range(z0 + 1, z1):
            b.set(x, 62, z, 'stone_bricks')
    b.set(5, 62, z0 + 1 if z0 == FZ0 else z1 - 1, 'ladder', facing='south' if z0 == FZ0 else 'north')
# проходы из башен в боковые нефы и на трибуны
for z0 in (9, 35):
    for z in range(z0, z0 + 4):
        for y in range(1, 6):
            b.set(11, y, z, 'air')
        for y in range(14, 18):
            b.set(11, y, z, 'air')
# стены между башнями и нефом
for x in range(1, 12):
    for zz in (16, 32):
        for y in range(1, 6):
            if 14 <= y:
                pass
# двери из центрального нефа: западный вход уже прорезан порталом

# ---------- интерьер ----------
# шахматный пол нефа, хора и трансепта
for x in range(1, AX + 17):
    for z in range(4, 45):
        if b.name_at(x, 1, z) is None or x > AX:
            if x > AX and math.hypot(x - AX, z - AZ) > 19.5:
                continue
            b.set(x, 0, z, 'polished_deepslate' if (x + z) % 2 else 'calcite')
for x in range(T0, T1 + 1):
    for z in range(1, 48):
        if b.name_at(x, 1, z) is None:
            b.set(x, 0, z, 'polished_deepslate' if (x + z) % 2 else 'calcite')
# скамьи в нефе: два блока рядов с проходом посередине, спинкой на запад
for x in range(16, 62, 2):
    for z in list(range(20, 24)) + list(range(25, 29)):
        b.stairs(x, 1, z, 'spruce_stairs', facing='west')
    for z in (19, 29):
        b.set(x, 1, z, 'spruce_trapdoor', facing='east', half='bottom', open='true') if False else None
# ковровая дорожка к алтарю
for x in range(5, 80):
    if b.name_at(x, 1, CZ) is None:
        b.set(x, 1, CZ, 'red_carpet')
# алтарь в хоре и подсвечники
b.set(84, 1, CZ - 1, 'smooth_quartz_stairs', facing='east')
b.set(84, 1, CZ + 1, 'smooth_quartz_stairs', facing='east')
for z in range(CZ - 1, CZ + 2):
    b.set(86, 1, z, 'chiseled_quartz_block')
    b.set(86, 2, z, 'candle', candles='3', lit='true')
b.set(85, 0, CZ, 'gold_block')
b.set(87, 1, CZ, 'gold_block'); b.set(87, 2, CZ, 'gold_block'); b.set(87, 3, CZ, 'end_rod', facing='up')
for z in (CZ - 3, CZ + 3):
    b.set(86, 1, z, 'gold_block'); b.set(86, 2, z, 'candle', candles='4', lit='true')
# хоры (сиденья каноников) вдоль стен хора
for x in range(90, 102):
    b.stairs(x, 1, 20, 'dark_oak_stairs', facing='north')
    b.stairs(x, 1, 28, 'dark_oak_stairs', facing='south')
    b.set(x, 1, 19, 'dark_oak_planks'); b.set(x, 2, 19, 'dark_oak_fence')
    b.set(x, 1, 29, 'dark_oak_planks'); b.set(x, 2, 29, 'dark_oak_fence')
b.set(96, 1, CZ, 'lectern', facing='west')
# алтарь в глубине апсиды (статуя Богоматери)
b.set(AX + 4, 1, CZ, 'quartz_bricks'); M.statue(b, AX + 4, 2, CZ, 'west', mat='quartz')
for z in (CZ - 2, CZ + 2):
    b.set(AX + 4, 1, z, 'chiseled_quartz_block'); b.set(AX + 4, 2, z, 'candle', candles='2', lit='true')
# кафедра проповедника у опоры нефа
b.set(48, 1, 20, 'dark_oak_planks'); b.set(48, 2, 20, 'dark_oak_planks')
b.stairs(48, 3, 20, 'dark_oak_stairs', facing='north', half='top')
b.set(48, 4, 20, 'lectern', facing='south')
# орган на западной трибуне над входом: корпус и трубы из громоотводов
for z in range(19, 30):
    b.set(12, 13, z, 'dark_oak_planks')
    b.set(13, 13, z, 'dark_oak_planks')
    b.set(13, 14, z, 'dark_oak_fence')
for z in range(19, 30):
    hh = 6 + int(4 * (1 - abs(z - CZ) / 6.0))
    b.set(12, 14, z, 'dark_oak_planks')
    for y in range(15, 15 + hh):
        b.set(12, y, z, 'lightning_rod', facing='up')
    b.set(12, 15 + hh, z, 'dark_oak_slab', type='bottom')
b.set(13, 14, CZ, 'note_block'); b.stairs(14, 14, CZ, 'dark_oak_stairs', facing='east')
for z in (CZ - 3, CZ + 3):
    b.set(13, 14, z, 'dark_oak_planks'); b.set(13, 15, z, 'note_block')
for z in range(19, 30):
    b.set(14, 13, z, 'dark_oak_slab', type='top')
# люстры по пролётам нефа и хора
def chandelier(x, z, ytop, y):
    for yy in range(y + 1, ytop):
        if b.name_at(x, yy, z) is None:
            b.set(x, yy, z, 'chain')
    b.set(x, y, z, 'dark_oak_fence')
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        b.set(x + dx, y, z + dz, 'dark_oak_fence')
        b.set(x + dx, y - 1, z + dz, 'lantern', hanging='true')
    b.set(x, y - 1, z, 'lantern', hanging='true')
for x in list(range(15, 66, 6)) + list(range(82, 102, 6)):
    chandelier(x, CZ, 34, 8)
chandelier(72, CZ, 34, 9)
chandelier(72, 8, 34, 8); chandelier(72, 40, 34, 8)
chandelier(AX + 2, CZ, 34, 8)
chandelier(6, CZ, 34, 8)
# подсвечники на полу у опор, чтобы не было тёмных углов
for x0 in BAYS_NAVE[:-1] + BAYS_CHOIR[:-1]:
    for z in (19, 29):
        b.set(x0 + 1, 1, z, 'lantern')
for x, z in ((68, 20), (76, 20), (68, 28), (76, 28), (69, 2), (75, 2), (69, 46), (75, 46), (68, 12), (76, 12),
             (68, 36), (76, 36), (2, 20), (2, 28), (8, 20), (8, 28)):
    b.set(x, 1, z, 'lantern')
# свет в боковых нефах, трибунах, капеллах и обходе
for x in list(range(15, 66, 6)) + list(range(82, 103, 6)):
    for z in (10, 15, 38, 33):
        hang(x, 8, z)
    for z in (11, 15, 37, 33):
        hang(x, 20, z)
# капеллы: алтарь со свечами и подставкой для свечей
for x0 in BAYS_NAVE[:-1] + BAYS_CHOIR[:-1]:
    for zw, za in ((4, 5), (44, 43)):
        x = x0 + 3
        b.set(x, 1, zw, 'chiseled_quartz_block')
        b.set(x, 2, zw, 'candle', candles='3', lit='true')
        b.set(x - 1, 1, zw, 'polished_andesite_slab', type='top'); b.set(x - 1, 2, zw, 'candle', candles='4', lit='true')
        b.set(x + 1, 1, zw, 'flower_pot') if False else b.set(x + 1, 1, zw, 'potted_white_tulip')
        b.stairs(x, 1, za + (1 if zw == 4 else -1), 'spruce_stairs', facing='north' if zw == 4 else 'south')
        hang(x, 7, za)
# трибуны: скамьи для паломников
for x0 in BAYS_NAVE[:-1] + BAYS_CHOIR[:-1]:
    for z, f in ((10, 'south'), (38, 'north')):
        b.stairs(x0 + 2, 14, z, 'spruce_stairs', facing=f); b.stairs(x0 + 4, 14, z, 'spruce_stairs', facing=f)
        b.set(x0 + 3, 14, z, 'decorated_pot') if x0 % 12 == 0 else None
# обход апсиды: капеллы с алтарями и свет
for ang in (-60, -30, 0, 30, 60):
    t = math.radians(ang)
    x = int(round(AX + 18.5 * math.cos(t))); z = int(round(AZ + 18.5 * math.sin(t)))
    b.set(x, 1, z, 'chiseled_quartz_block'); b.set(x, 2, z, 'candle', candles='3', lit='true')
    x2 = int(round(AX + 11.5 * math.cos(t + 0.26))); z2 = int(round(AZ + 11.5 * math.sin(t + 0.26)))
    hang(x2, 9, z2)
    x3 = int(round(AX + 9 * math.cos(t))); z3 = int(round(AZ + 9 * math.sin(t)))
    hang(x3, 20, z3)
    b.stairs(x3, 14, z3, 'spruce_stairs', facing='west')
# трансепт: скамьи и подсвечники
for x in (68, 70, 74, 76):
    for z in list(range(3, 8)) + list(range(41, 46)):
        b.stairs(x, 1, z, 'spruce_stairs', facing='west' if x < 72 else 'east')
# башни: сокровищница, архив, комната звонарей, колокола
for z0, z1 in ((5, 14), (34, 43)):
    zc = (z0 + z1) // 2
    # первый этаж: лавка свечей у входа
    b.set(9, 1, zc, 'barrel', facing='up'); b.set(9, 1, zc + 1, 'chest', facing='west', type='single')
    for dz in (-3, 3):
        b.set(2, 1, zc + dz, 'lantern'); b.set(9, 1, zc + dz, 'lantern')
    # над порталом: сокровищница
    for z in range(z0 + 2, z1 - 1, 2):
        b.set(10, 14, z, 'chest', facing='west', type='single')
    b.set(5, 20, zc, 'lantern', hanging='true')
    b.set(5, 14, zc, 'gold_block') if False else b.set(5, 14, zc, 'decorated_pot')
    # архив
    for z in range(z0 + 1, z1):
        b.set(10, 22, z, 'bookshelf'); b.set(10, 23, z, 'bookshelf')
    b.set(5, 22, zc, 'lectern', facing='east')
    for dz in (-3, 3):
        b.set(2, 22, zc + dz, 'lantern'); b.set(8, 22, zc + dz, 'lantern'); b.set(2, 35, zc + dz, 'lantern')
        b.set(8, 35, zc + dz, 'lantern'); b.set(2, 14, zc + dz, 'lantern'); b.set(8, 14, zc + dz, 'lantern')
    b.set(6, 22, zc + 2, 'chiseled_bookshelf', facing='west')
    # комната звонарей: верёвки (цепи) от колоколов
    for z in (zc - 2, zc + 2):
        for y in range(36, 44):
            b.set(5, y, z, 'chain')
    b.stairs(8, 35, zc, 'spruce_stairs', facing='east'); b.set(8, 35, zc + 1, 'barrel', facing='up')
    b.set(3, 43, zc, 'lantern', hanging='true')
    # колокола под балкой
    for x in range(2, 10):
        b.set(x, 58, zc, 'dark_oak_log', axis='x')
    for x in (2, 9):
        for y in range(45, 58):
            b.set(x, y, zc, 'dark_oak_log')
    for z in (zc - 2, zc + 2):
        b.set(5, 57, z, 'dark_oak_log', axis='x') if False else None
    b.set(4, 57, zc, 'bell', attachment='ceiling', facing='north')
    b.set(7, 57, zc, 'bell', attachment='ceiling', facing='north')
    b.set(7, 45, zc + 3, 'lantern'); b.set(7, 45, zc - 3, 'lantern')
    b.set(3, 45, zc - 2, 'bell', attachment='floor', facing='east')         # старый колокол на полу
    b.set(3, 45, zc + 2, 'barrel', facing='up')
    b.set(5, 61, zc, 'lantern', hanging='true')

# ---------- колонки и пояса на глухих участках стен ----------
for zz, zo in ((1, 0), (47, 48)):
    for x in range(67, 78):
        b.set(x, 31, zo, WSL, type='top')
        if x % 2 == 0:
            for y in range(32, 41):
                if b.name_at(x, y, zz) in ('minecraft:' + W, 'minecraft:stone_bricks') and b.name_at(x, y + 1, zz) is not None:
                    b.set(x, y, zo, WW)
            b.set(x, 31, zo, WSL, type='top')
for xw, xo in ((T0, T0 - 1), (T1, T1 + 1)):
    for z in list(range(2, 9)) + list(range(40, 47)):
        if z % 3 == 0:
            for y in range(28, 36):
                b.set(xo, y, z, WW)
            b.stairs(xo, 36, z, WS, facing='east' if xo < xw else 'west')
for z0, z1 in ((FZ0, 15), (33, FZ1)):
    for z in range(z0 + 1, z1):
        b.set(-1, 30, z, WSL, type='top')
        if z % 3 == 0:
            for y in range(31, 34):
                b.set(-1, y, z, WW)
    for zf, zo in ((z0, z0 - 1), (z1, z1 + 1)):
        for x in range(1, 11):
            if x % 3 == 0:
                for y in range(24, 34):
                    b.set(x, y, zo, WW)

# ---------- износ и градиент камня ----------
lower = []
for (x, y, z), s in list(b.blocks.items()):
    if 1 <= y <= 30 and s == 'minecraft:' + W:
        lower.append((x, y, z))
b.gradient(lower, ['stone_bricks', W, W, W, W], seed=11, spread=1.6)
b.wear(lower, 'stone_bricks', ['mossy_stone_bricks', 'cracked_stone_bricks'], seed=12, low=4, corner=0.2)

if __name__ == '__main__':
    out = os.path.join(here, 'out')
    os.makedirs(out, exist_ok=True)
    fmts = ('nbt', 'datapack', 'materials', 'png') if '--quick' not in sys.argv else ('nbt', 'png')
    print(b.save_all(os.path.join(out, 'notre_dame_de_paris'), formats=fmts))
    print(b.size(), len(b.blocks))
