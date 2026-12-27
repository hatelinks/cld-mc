#!/usr/bin/env python3
# Оценка "шедевр или коробка": глубина фасадов, длинные плоские участки, разнообразие форм,
# палитра, градиент снизу вверх, наполненность комнат. Числа ниже порогов значат, что постройку надо доработать.
#   python3 critique.py out/tavern.nbt
import re, sys
from collections import Counter
from mcb import load, parse_state
import render
import validate

PARTIAL = ('stairs', 'slab', 'wall', 'fence', 'trapdoor', 'pane', 'bars', 'button', 'lantern', 'chain', 'door',
           'banner', 'sign', 'carpet', 'pot', 'campfire', 'candle', 'leaves', 'rod', 'grate', 'flower', 'bush', 'vine')
SKIP_GROUND = ('grass_block', 'dirt', 'sand', 'red_sand', 'coarse_dirt', 'podzol', 'dirt_path', 'gravel', 'mud', 'stone',
               'rooted_dirt', 'moss_block', 'snow_block', 'water', 'farmland', 'mycelium', 'clay')
# ландшафт перед фасадом не считается фасадом: луч проходит сквозь деревья, кусты и траву
NATURE = re.compile(r'(leaves|short_grass|tall_grass|fern|bamboo|azalea|petals|sapling|vine|mushroom|cactus|dead_bush|'
                    r'sugar_cane|_tulip|poppy|dandelion|orchid|allium|bluet|daisy|cornflower|lily|rose|peony|lilac|'
                    r'sunflower|berry|kelp|seagrass|moss_carpet|water|snow$|wheat|carrots|potatoes|beetroots)')

def lum(st):
    c = render.color_of(st)
    if not c:
        return None
    h = c[0] if isinstance(c, tuple) else c
    try:
        r, g, b = render.hexrgb(h) if isinstance(h, str) else h
    except Exception:
        return None
    return 0.3 * r + 0.59 * g + 0.11 * b

def facades(b):
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    y0 = my + 1   # слой земли участка не считаем
    out = {}
    views = {
        'север': [((x, y), [(x, y, z) for z in range(mz, Mz + 1)]) for x in range(mx, Mx + 1) for y in range(y0, My + 1)],
        'юг': [((x, y), [(x, y, z) for z in range(Mz, mz - 1, -1)]) for x in range(mx, Mx + 1) for y in range(y0, My + 1)],
        'запад': [((z, y), [(x, y, z) for x in range(mx, Mx + 1)]) for z in range(mz, Mz + 1) for y in range(y0, My + 1)],
        'восток': [((z, y), [(x, y, z) for x in range(Mx, mx - 1, -1)]) for z in range(mz, Mz + 1) for y in range(y0, My + 1)],
    }
    for side, rays in views.items():
        cells = {}
        for (u, y), ray in rays:
            for d, p in enumerate(ray):
                s = b.blocks.get(p)
                if s and s != 'minecraft:air' and not NATURE.search(s.split('[')[0]) \
                        and s.split(':')[1].split('[')[0] not in SKIP_GROUND:
                    cells[(u, y)] = (d, s)
                    break
        # подвал, гипогей, фундамент под землёй: ряды уже 60% самого широкого ниже основания фасада не считаем
        cnt = {}
        for (u, y) in cells:
            cnt[y] = cnt.get(y, 0) + 1
        if cnt:
            widest = max(cnt.values())
            base = min(y for y, c in cnt.items() if c >= 0.6 * widest)
            cells = {k: v for k, v in cells.items() if k[1] >= base}
        out[side] = cells
    return out

def flat2(cells, u, y, d, name):
    # плоское пятно, а не балка или пояс: тот же блок на той же глубине сверху и снизу
    up = cells.get((u, y + 1)); dn = cells.get((u, y - 1))
    return all(v and v[0] == d and parse_state(v[1])[0] == name for v in (up, dn))

def analyse(b):
    res = {}
    fac = facades(b)
    depth_share, runs, names, partial, total = [], 0, Counter(), 0, 0
    full = Counter()
    longest = 0
    for side, cells in fac.items():
        if not cells:
            continue
        ds = Counter(d for d, _ in cells.values())
        main = ds.most_common(1)[0][0]
        off = sum(1 for d, _ in cells.values() if d != main)
        depth_share.append(off / len(cells))
        # длинные плоские участки: один блок на одной глубине подряд по горизонтали
        rows = {}
        for (u, y), (d, s) in cells.items():
            rows.setdefault(y, []).append((u, d, parse_state(s)[0]))
        for y, row in rows.items():
            row.sort()
            run = 1
            for a, c in zip(row, row[1:]):
                if c[0] == a[0] + 1 and c[1] == a[1] and c[2] == a[2] and not any(k in c[2] for k in PARTIAL) \
                        and c[2].split(':')[1] not in SKIP_GROUND and flat2(cells, c[0], y, c[1], c[2]):
                    run += 1; longest = max(longest, run)
                else:
                    run = 1
        for d, s in cells.values():
            n = parse_state(s)[0].split(':')[1]
            if n in SKIP_GROUND:
                continue
            total += 1
            names[n] += 1
            if any(k in n for k in PARTIAL):
                partial += 1
            else:
                full[n] += 1
    res['depth'] = sum(depth_share) / max(1, len(depth_share))
    res['flat_run'] = longest
    res['partial'] = partial / max(1, total)
    res['palette'] = len([n for n, c in full.items() if c >= max(4, total * 0.01)])
    # градиент: низ фасада темнее верха стен (крышу не считаем)
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    band = {}
    for side, cells in fac.items():
        for (u, y), (d, s) in cells.items():
            n = parse_state(s)[0].split(':')[1]
            if n in SKIP_GROUND or 'stairs' in n or 'slab' in n:
                continue
            l = lum(s)
            if l is not None:
                band.setdefault(y, []).append(l)
    # подвал или гипогей виден лучами только узкой полосой: низ фасада это первый ряд шириной от 60% самого широкого
    if band:
        widest = max(len(v) for v in band.values())
        ys = sorted(y for y in band if len(band[y]) >= 0.6 * widest)
        ys = [y for y in sorted(band) if ys and y >= ys[0]]
    else:
        ys = []
    # переход от цоколя к стене: два нижних ряда темнее трёх следующих
    if len(ys) >= 5:
        a = sum(sum(band[y]) / len(band[y]) for y in ys[:2]) / 2
        c = sum(sum(band[y]) / len(band[y]) for y in ys[2:5]) / 3
        res['gradient'] = c - a
    else:
        res['gradient'] = 0
    # переходы и износ: сколько разных полных блоков в нижних 5 рядах фасадов
    low = Counter()
    for side, cells in fac.items():
        for (u, y), (d, s) in cells.items():
            n = parse_state(s)[0].split(':')[1]
            if ys and y in ys[:5] and n not in SKIP_GROUND and not any(k in n for k in PARTIAL):
                low[n] += 1
    res['wear'] = len([n for n, k in low.items() if k >= 3])
    total_rooms, empty = validate.rooms(b)
    res['rooms'] = total_rooms
    res['empty_rooms'] = len(empty)
    return res

CHECKS = [
    ('depth', 'доля фасада не в главной плоскости', lambda v: v >= 0.25, 'мало глубины: выдвинуть каркас и пояса на 1, утопить окна и стены, добавить карниз, эркер, крыльцо'),
    ('flat_run', 'самая широкая плоская стена (одинаковый блок в 3 ряда), блоков', lambda v: v <= 6, 'длинная плоская стена: столб, пилястра, окно или смена материала каждые 3-5 блоков'),
    ('partial', 'доля "неполных" блоков на фасаде (ступени, плиты, люки, стены, фонари)', lambda v: v >= 0.18, 'мало мелких форм: подоконники, перемычки, ставни, кронштейны, фонари, ящики с цветами'),
    ('palette', 'заметных полных блоков на фасадах (основа палитры)', lambda v: 4 <= v <= 12, 'палитра бедная (меньше 4) или шумная (больше 12): роли 60/30/10, переходы'),
    ('wear', 'градиент у земли: разных полных блоков в нижних 5 рядах (цоколь, переход, износ)', lambda v: v >= 3, 'нет градиента: цоколь темнее стен, мох и трещины у земли (b.wear), переходный камень кластерами (b.gradient)'),
    ('empty_rooms', 'пустых комнат', lambda v: v == 0, 'каждая комната обставлена по назначению'),
]

def report(b, interior=False):
    r = analyse(b)
    lines, ok = [], 0
    checks = [c for c in CHECKS if not interior or c[0] == 'empty_rooms']
    if interior:
        lines.append('режим интерьера: фасадные проверки пропущены, смотри разрез render.py --cut')
    for k, title, good, tip in checks:
        v = r[k]
        g = good(v)
        ok += g
        vs = ('%.2f' % v) if isinstance(v, float) else str(v)
        lines.append('%s %s: %s%s' % ('+' if g else '-', title, vs, '' if g else '\n    совет: ' + tip))
    score = round(100 * ok / len(checks))
    lines.append('Итог: %d из 100 (%s)' % (score, 'уровень шедевра' if score >= 85 else 'хорошо, но доработать' if score >= 60 else 'коробка, переделать'))
    return '\n'.join(lines), score, r

def main():
    # critique.py out/a.nbt [--interior]   85 и выше значит все проверки пройдены
    interior = '--interior' in sys.argv
    for f in [a for a in sys.argv[1:] if not a.startswith('--')]:
        b = load(f)
        txt, score, _ = report(b, interior)
        print('== %s' % f)
        print(txt)

if __name__ == '__main__':
    main()
