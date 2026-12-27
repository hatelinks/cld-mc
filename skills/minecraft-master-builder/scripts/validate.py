#!/usr/bin/env python3
# Проверка постройки и списков блоков для Minecraft Java 1.21.1.
#   python3 validate.py build.nbt                 постройка: ID, состояния, физика, свет
#   python3 validate.py build.blueprint --mode pack   разрешить блоки модов сборки
#   python3 validate.py --ids oak_stairs[facing=north] minecraft:chain ...
#   python3 validate.py --text references/palettes.md   все ID в тексте (в `обратных кавычках`)
# Код выхода 1, если есть ошибки (несуществующие блоки, неверные состояния).
import argparse, re, sys
from collections import Counter, deque
from mcb import parse_state, vanilla, pack, load, DIRS, OPP, DO_KIND
import shapes

# блоки поздних версий (1.21.2 и новее), которых нет в 1.21.1: даём понятную причину
LATER = [
    (r'^pale_oak|^stripped_pale_oak|^pale_moss|^pale_hanging_moss|^creaking_heart', 'бледный сад, 1.21.4'),
    (r'^(chiseled_)?resin|^resin_', 'смола, 1.21.4'),
    (r'eyeblossom', 'глазоцвет, 1.21.4'),
    (r'^leaf_litter$|^wildflowers$|^firefly_bush$|^bush$|^cactus_flower$|^(short|tall)_dry_grass$', 'растения 1.21.5'),
    (r'_shelf$', 'полки, 1.21.9'),
    (r'copper_chest|copper_golem', 'медные сундуки и голем, 1.21.9'),
    (r'copper_lantern$|copper_chain$|copper_bars$|^copper_torch$|copper_wall_torch$', 'медные фонари, цепи, решётки, факел: 1.21.9'),
    (r'^dried_ghast$', 'высохший гаст, 1.21.6'),
    (r'^test_block$|^test_instance_block$', 'тестовые блоки 1.21.5'),
]
COMMON_MOD_PROPS = {'waterlogged', 'powered', 'lit', 'open', 'facing', 'half', 'hinge', 'type', 'shape', 'axis', 'north',
                    'south', 'east', 'west', 'up', 'down', 'in_wall', 'conditional', 'column', 'part', 'occupied', 'rotation'}

LIGHT_STATE = {  # свет, зависящий от состояния (в minecraft-data стоит 0 или максимум)
    'copper_bulb': 15, 'exposed_copper_bulb': 12, 'weathered_copper_bulb': 8, 'oxidized_copper_bulb': 4,
    'waxed_copper_bulb': 15, 'waxed_exposed_copper_bulb': 12, 'waxed_weathered_copper_bulb': 8, 'waxed_oxidized_copper_bulb': 4,
    'redstone_lamp': 15, 'furnace': 13, 'blast_furnace': 13, 'smoker': 13, 'campfire': 15, 'soul_campfire': 10,
    'redstone_ore': 9, 'deepslate_redstone_ore': 9, 'redstone_torch': 7, 'redstone_wall_torch': 7,
}
SOIL = {'grass_block', 'dirt', 'coarse_dirt', 'podzol', 'rooted_dirt', 'mud', 'moss_block', 'farmland', 'mycelium',
        'muddy_mangrove_roots', 'pale_moss_block'}
PLANT = re.compile(r'^(?!potted_)(short_grass|fern|dandelion|poppy|blue_orchid|allium|azure_bluet|.*_tulip|oxeye_daisy|cornflower|'
                   r'lily_of_the_valley|torchflower|wither_rose|pink_petals|.*_sapling|azalea|flowering_azalea|'
                   r'sweet_berry_bush|tall_grass|large_fern|lilac|rose_bush|peony|sunflower|pitcher_plant)$')
FLAMMABLE = re.compile(r'(planks|_log$|_wood$|leaves|wool|carpet|bookshelf|hay_block|_fence|_stairs$|_slab$|scaffolding|'
                       r'bamboo|vine|target|tnt|_banner|lectern|composter|beehive|bee_nest)')
WOODS = ('oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry', 'bamboo')

def later_reason(short):
    for pat, why in LATER:
        if re.search(pat, short):
            return why
    return None

def check_state(s, mode, errs, warns):
    try:
        name, props = parse_state(s)
    except ValueError as e:
        errs.append(str(e)); return None
    ns, short = name.split(':', 1)
    if ns == 'minecraft':
        info = vanilla().get(short)
        if not info:
            why = later_reason(short)
            errs.append('%s: нет в 1.21.1%s' % (name, (' (' + why + ')') if why else ''))
            return None
        st = info.get('states', {})
        for k, v in props.items():
            if k not in st:
                errs.append('%s: нет свойства %s (есть: %s)' % (name, k, ', '.join(st) or 'нет свойств'))
            elif v not in st[k]:
                errs.append('%s: %s=%s нельзя (можно: %s)' % (name, k, v, ', '.join(st[k])))
        return info
    if mode != 'pack':
        errs.append('%s: блок мода, а режим только ваниль (нужен --mode pack и просьба о стиле сборки)' % name)
        return None
    mod = pack().get(ns)
    if not mod or short not in mod['blocks']:
        errs.append('%s: нет в модах сборки (проверьте ID по references/mods/)' % name)
        return None
    info = mod['blocks'][short]
    if mod.get('names_only'):
        return info
    st = info.get('states', {})
    for k, v in props.items():
        if k in st and v not in st[k] and k not in ('waterlogged',):
            errs.append('%s: %s=%s не встречается в моделях (есть: %s)' % (name, k, v, ', '.join(st[k])))
        elif k not in st and k not in COMMON_MOD_PROPS:
            warns.append('%s: свойство %s не видно в моделях мода, проверьте' % (name, k))
    return info

def light_of(s):
    name, p = parse_state(s)
    if not name.startswith('minecraft:'):
        i = pack().get(name.split(':')[0], {}).get('blocks', {}).get(name.split(':')[1], {})
        n = name.split(':')[1]
        return 15 if re.search(r'(lamp|light|lantern|glow|torch|candle|neon|sconce|brazier|headlight)', n) and p.get('lit', 'true') != 'false' else 0
    short = name[10:]
    if short in LIGHT_STATE:
        return LIGHT_STATE[short] if p.get('lit', 'true') == 'true' else 0
    if short.endswith('candle') or short.endswith('candle_cake'):
        return (3 * int(p.get('candles', '1'))) if p.get('lit') == 'true' else 0
    if short == 'sea_pickle':
        return 3 * (int(p.get('pickles', '1')) + 1) if p.get('waterlogged') == 'true' else 0
    if short == 'light':
        return int(p.get('level', '15'))
    return vanilla().get(short, {}).get('light', 0)

def opaque(name):
    return shapes.is_full(name)

def physics(b, errs, warns, infos, found=None):
    # found: список, куда сложить все места ошибок (для генератора руин)
    blocks = b.blocks
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    def nm(p):
        s = blocks.get(p)
        return parse_state(s)[0][10:] if s and s.startswith('minecraft:') else (parse_state(s)[0] if s else None)
    def has(p):
        return p in blocks and not blocks[p].startswith('minecraft:air')
    def below(p):
        return (p[0], p[1] - 1, p[2])
    issues = Counter()
    ex = {}
    def add(kind, p, lst=warns):
        if found is not None and lst is errs:
            found.append(p)
        issues[(kind, id(lst))] += 1
        ex.setdefault((kind, id(lst)), (p, lst))
    for p, s in blocks.items():
        name, pr = parse_state(s)
        if not name.startswith('minecraft:'):
            continue
        n = name[10:]
        info = vanilla().get(n, {})
        on_ground = p[1] == my
        if n == 'pointed_dripstone' and pr.get('vertical_direction') == 'down':
            # сталактит держится за блок над собой (через весь столбик капельника)
            q = (p[0], p[1] + 1, p[2])
            while nm(q) == 'pointed_dripstone':
                q = (q[0], q[1] + 1, q[2])
            if not has(q):
                add('сталактит без опоры сверху упадёт', p, errs)
        elif info.get('gravity') and not on_ground and not has(below(p)):
            add('сыпучий блок %s висит без опоры и упадёт' % n, p, errs)
        need_below = (n in ('torch', 'soul_torch', 'redstone_torch', 'redstone_wire', 'repeater', 'comparator', 'cake', 'snow')
                      or n.endswith('_carpet') or n.endswith('pressure_plate') or 'rail' in n and n != 'rail_block'
                      or n.endswith('candle') or (n.endswith('_sign') and 'wall' not in n and 'hanging' not in n)
                      or (n.endswith('_banner') and 'wall' not in n) or PLANT.match(n)
                      or (n.endswith('_door') and pr.get('half') == 'lower')
                      or (n in ('lantern', 'soul_lantern') and pr.get('hanging') == 'false'))
        if need_below and not on_ground and not has(below(p)):
            add('%s без опоры снизу' % n, p, errs)
        if (n in ('torch', 'soul_torch', 'redstone_torch') or n.endswith('candle')
                or (n in ('lantern', 'soul_lantern') and pr.get('hanging') == 'false')) and has(below(p)):
            bn, bp = parse_state(blocks[below(p)])
            if (bn.endswith('_slab') and bp.get('type') == 'bottom') or (bn.endswith('_stairs') and bp.get('half') == 'bottom'):
                add('%s на нижней плите или ступени не держится (нужна полная верхняя грань)' % n, p, errs)
        if PLANT.match(n) and has(below(p)) and pr.get('half') != 'upper':
            bn = nm(below(p))
            if bn not in SOIL and not (bn or '').endswith(('_lower',)) and n not in ('pink_petals',) or (n == 'pink_petals' and bn not in SOIL):
                add('%s стоит не на земле (%s)' % (n, bn), p, errs)
        if n in ('lantern', 'soul_lantern') and pr.get('hanging') == 'true' and not has((p[0], p[1] + 1, p[2])):
            add('подвесной фонарь без блока сверху', p, errs)
        if (n.endswith('wall_torch') or n.endswith('_wall_sign') or n.endswith('_wall_banner') or n == 'ladder'
                or n == 'tripwire_hook') and 'facing' in pr:
            dx, dy, dz = DIRS[OPP[pr['facing']]]
            q = (p[0] + dx, p[1], p[2] + dz)
            if not has(q):
                add('%s без стены за спиной (facing=%s)' % (n, pr['facing']), p, errs)
            elif n in ('ladder', 'tripwire_hook') or n.endswith('wall_torch'):
                qn = nm(q) or ''
                if any(k in qn for k in ('pane', 'glass', 'fence', 'leaves', '_wall', 'bars', 'slab', 'stairs', 'door', 'chain')) \
                        and not qn.endswith(('_planks', '_bricks')):
                    add('%s держится только на полной грани, а за ним %s' % (n, qn.split(':')[-1]), p, errs)
        if n == 'cactus':
            for dd in ('north', 'south', 'east', 'west'):
                ddx, _, ddz = DIRS[dd]
                if has((p[0] + ddx, p[1], p[2] + ddz)):
                    add('кактус ломается, если сбоку есть блок', p, errs); break
        if (n.endswith('_button') or n == 'lever') and 'face' in pr:
            if pr['face'] == 'wall':
                dx, dy, dz = DIRS[OPP[pr['facing']]]
                q = (p[0] + dx, p[1], p[2] + dz)
            elif pr['face'] == 'floor':
                q = below(p)
            else:
                q = (p[0], p[1] + 1, p[2])
            if not has(q):
                add('%s висит без опоры' % n, p, errs)
            else:
                qn, qp = parse_state(blocks[q])
                qn = qn.split(':')[-1]
                thin = any(k in qn for k in ('_wall', 'fence', 'pane', 'bars', 'chain', 'lantern', 'candle', 'leaves'))
                half = (qn.endswith('_slab') and qp.get('type') != 'double' and
                        not (pr['face'] == 'floor' and qp.get('type') == 'top') and
                        not (pr['face'] == 'ceiling' and qp.get('type') == 'bottom'))
                if thin or half:
                    add('%s держится только на полной грани, а под ним %s' % (n, qn), p, errs)
        if n.endswith('_door'):
            other = (p[0], p[1] + (1 if pr.get('half') == 'lower' else -1), p[2])
            if parse_state(blocks.get(other, 'minecraft:air'))[0] != name:
                add('у двери %s нет второй половины' % n, p, errs)
        if n.endswith('_bed'):
            dx, _, dz = DIRS[pr['facing']]
            o = (p[0] + dx, p[1], p[2] + dz) if pr.get('part') == 'foot' else (p[0] - dx, p[1], p[2] - dz)
            if parse_state(blocks.get(o, 'minecraft:air'))[0] != name:
                add('у кровати %s нет второй половины' % n, p, errs)
        if n.endswith('leaves') and pr.get('persistent') == 'false':
            found = False
            for dx in range(-6, 7):
                for dy in range(-6, 7):
                    for dz in range(-6, 7):
                        if abs(dx) + abs(dy) + abs(dz) <= 6:
                            q = nm((p[0] + dx, p[1] + dy, p[2] + dz))
                            if q and (q.endswith('_log') or q.endswith('_wood') or q.endswith('_stem') or q.endswith('_hyphae')):
                                found = True; break
                    if found: break
                if found: break
            if not found:
                add('листва без ствола ближе 6 блоков опадёт: ставьте persistent=true', p, errs)
        if n == 'water' or pr.get('waterlogged') == 'true':
            if n == 'water' and pr.get('level', '0') != '0':
                add('текущая вода (level>0): в структуре лучше только источники', p, warns)
            if n == 'water':
                for d in ('north', 'south', 'east', 'west', 'down'):
                    dx, dy, dz = DIRS[d]
                    q = (p[0] + dx, p[1] + dy, p[2] + dz)
                    inside = mx <= q[0] <= Mx and my <= q[1] <= My and mz <= q[2] <= Mz
                    if not has(q) and (inside or d != 'down'):
                        add('вода растечётся: рядом пусто', p, warns); break
        if re.search(r'copper', n) and not n.startswith('waxed') and not n.startswith('oxidized') and n not in ('copper_ore', 'deepslate_copper_ore', 'raw_copper_block', 'lightning_rod'):
            add('неощёный медный блок %s окислится со временем (для постоянного цвета waxed_%s)' % (n, n), p, infos)
        if n in ('fire', 'soul_fire'):
            add('огонь в постройке: на горючих блоках распространится, ставьте на netherrack или soul_sand', p, warns)
        if n == 'lava' or n == 'fire':
            for dx in range(-2, 3):
                for dy in range(-1, 4):
                    for dz in range(-2, 3):
                        q = nm((p[0] + dx, p[1] + dy, p[2] + dz))
                        if q and FLAMMABLE.search(q):
                            add('горючий блок рядом с %s загорится' % n, p, warns); break
    for (kind, _), cnt in issues.items():
        pos, lst = ex[(kind, _)]
        lst.append('%s: %d шт., например %s' % (kind, cnt, pos))

def lighting(b):
    # блочный свет от источников внутри постройки, без неба: ищем закрытые места, где свет 0
    blocks = b.blocks
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    light = {}
    q = deque()
    for p, s in blocks.items():
        l = light_of(s)
        if l > 0:
            light[p] = l; q.append(p)
    def passable(p):
        s = blocks.get(p)
        return not s or not opaque(parse_state(s)[0])
    while q:
        p = q.popleft(); l = light[p]
        if l <= 1:
            continue
        for d in DIRS.values():
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if not (mx - 1 <= n[0] <= Mx + 1 and my <= n[1] <= My + 1 and mz - 1 <= n[2] <= Mz + 1):
                continue
            if passable(n) and light.get(n, 0) < l - 1:
                light[n] = l - 1; q.append(n)
    dark, dim, floors = [], [], 0
    for x in range(mx, Mx + 1):
        for z in range(mz, Mz + 1):
            for y in range(my + 1, My):
                p = (x, y, z)
                if blocks.get(p, 'minecraft:air') != 'minecraft:air' and not passable(p):
                    continue
                bel = blocks.get((x, y - 1, z))
                if not bel or not opaque(parse_state(bel)[0]):
                    continue
                if blocks.get((x, y + 1, z), 'minecraft:air') != 'minecraft:air' and not passable((x, y + 1, z)):
                    continue
                if not any(blocks.get((x, yy, z)) and opaque(parse_state(blocks[(x, yy, z)])[0]) and not
                           parse_state(blocks[(x, yy, z)])[0].endswith('leaves') for yy in range(y + 2, My + 1)):
                    continue  # под открытым небом или под кроной: днём светло
                cur = blocks.get(p, 'minecraft:air')
                if cur != 'minecraft:air' and not any(k in cur for k in ('carpet', 'moss_carpet', 'pressure_plate', 'snow[layers=1')):
                    continue
                floors += 1
                l = light.get(p, 0)
                if l == 0:
                    dark.append(p)
                elif l < 7:
                    dim.append(p)
    return floors, dark, dim

# что считается обстановкой комнаты (ступени, плиты, окна и стены сюда не входят: это части здания)
FURN = ('bed', 'chest', 'barrel', 'table', 'bookshelf', 'lectern', 'furnace', 'smoker', 'stand', 'anvil', 'loom',
        'cauldron', 'composter', 'pot', 'carpet', 'banner', 'stonecutter', 'grindstone', 'campfire', 'candle',
        'sign', 'jukebox', 'note_block', 'beehive', 'crafter', 'chiseled_bookshelf', 'bell', 'hay_block',
        'decorated_pot', 'skull', 'head', 'shulker', 'end_rod',
        'bell', 'enchanting_table', 'brewing', 'respawn_anchor', 'lodestone', 'vault', 'spawner', 'flower', 'loom', 'frame', 'armor_stand')

def rooms(b):
    # закрытые комнаты (пол под крышей), связные по горизонтали; комната без единой вещи считается пустой
    blocks = b.blocks
    (mx, my, mz), (Mx, My, Mz) = b.bounds()
    def free(p):
        s = blocks.get(p)
        return not s or not opaque(parse_state(s)[0])
    def floor(p):
        x, y, z = p
        bel = blocks.get((x, y - 1, z))
        if not bel or not opaque(parse_state(bel)[0]) or not free(p) or not free((x, y + 1, z)):
            return False
        return any(blocks.get((x, yy, z)) and opaque(parse_state(blocks[(x, yy, z)])[0]) for yy in range(y + 2, My + 1))
    cells = {(x, y, z) for x in range(mx, Mx + 1) for z in range(mz, Mz + 1) for y in range(my + 1, My) if floor((x, y, z))}
    seen, empty, total = set(), [], 0
    for c in cells:
        if c in seen:
            continue
        reg, q = [], deque([c]); seen.add(c)
        while q:
            p = q.popleft(); reg.append(p)
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                n = (p[0] + dx, p[1], p[2] + dz)
                if n in cells and n not in seen and not ('door' in parse_state(blocks.get(n, 'minecraft:air'))[0]):
                    seen.add(n); q.append(n)
        if len(reg) < 9:
            continue
        # навес, свес крыши, крыльцо: рядом открытое небо, это не комната
        def sky(q):
            return free(q) and free((q[0], q[1] + 1, q[2])) and not any(
                blocks.get((q[0], yy, q[2])) and opaque(parse_state(blocks[(q[0], yy, q[2])])[0]) for yy in range(q[1] + 2, My + 1))
        edge = sum(1 for x, y, z in reg if any(sky((x + dx, y, z + dz)) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
                                               if (x + dx, y, z + dz) not in cells))
        if edge >= 0.3 * len(reg):
            continue
        total += 1
        near = set()
        for x, y, z in reg:
            for dy in (0, 1, 2):
                for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                    near.add((x + dx, y + dy, z + dz))
        stuff = [parse_state(blocks[p])[0] for p in near if p in blocks]
        # лестничная клетка или проход башни: марш ступеней или лестница-стремянка, это не пустая комната
        steps = sum(1 for p in near if p in blocks and ('ladder' in blocks[p] or
                    (any(k in blocks[p] for k in ('_stairs', '_slab')) and p[1] > min(r[1] for r in reg))))
        if steps >= 3 and len(reg) <= 30:
            continue
        if not any(any(k in n for k in FURN) for n in stuff):
            empty.append((len(reg), min(reg)))
    return total, empty

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('file', nargs='?')
    ap.add_argument('--mode', default=None, choices=['vanilla', 'pack'])
    ap.add_argument('--ids', nargs='*')
    ap.add_argument('--text')
    ap.add_argument('--no-light', action='store_true')
    a = ap.parse_args()
    errs, warns, infos = [], [], []
    mode = a.mode or 'vanilla'
    if a.ids or a.text:
        ids = list(a.ids or [])
        if a.text:
            t = open(a.text, encoding='utf-8').read()
            ids += re.findall(r'`((?:minecraft|' + '|'.join(sorted(pack().keys())) + r'):[a-z0-9_/]+(?:\[[^\]`]*\])?)`', t)
            # ключи текстур DO вида minecraft:block/clay это не блоки
            ids = [m for m in ids if ':block/' not in m]
            bare = re.findall(r'`([a-z][a-z0-9_]*(?:\[[^\]`]*\])?)`', t)
            ids += [m for m in bare if parse_state(m)[0][10:] in vanilla() or later_reason(parse_state(m)[0][10:])]
            unknown = sorted({m for m in bare if '_' in m and m not in pack() and '[' not in m and m not in vanilla() and not later_reason(m)})
            if unknown:
                warns.append('слова в `кавычках`, похожие на ID, но не блоки 1.21.1 (проверьте: предмет, свойство или опечатка): '
                             + ', '.join(unknown))
        seen = set()
        for s in ids:
            if s in seen:
                continue
            seen.add(s)
            check_state(s, mode, errs, warns)
        print('Проверено ID: %d, ошибок: %d' % (len(seen), len(errs)))
    if a.file:
        b = load(a.file)
        if a.mode is None:
            mode = 'pack' if any(not s.startswith('minecraft:') for s in b.blocks.values()) else 'vanilla'
        st = Counter(b.blocks.values())
        for s in st:
            check_state(s, mode, errs, warns)
        physics(b, errs, warns, infos)
        sx, sy, sz = b.size()
        print('Постройка %s: %d x %d x %d, блоков %d, разных состояний %d, режим %s' % (b.name, sx, sy, sz, len(b.blocks), len(st), mode))
        if not a.no_light:
            floors, dark, dim = lighting(b)
            if floors:
                print('Свет: закрытых клеток пола %d, без света %d, полутёмных (1-6) %d' % (floors, len(dark), len(dim)))
                if dark:
                    warns.append('тёмные места (свет 0, там спавнятся мобы): %d клеток, например %s' % (len(dark), dark[:5]))
        total, empty = rooms(b)
        if total:
            print('Комнат (от 9 клеток пола): %d, пустых: %d' % (total, len(empty)))
            for n, p in empty:
                errs.append('пустая комната (%d клеток пола, угол %s): постройка выдаётся только с готовым интерьером' % (n, p))
    for title, lst in (('ОШИБКИ', errs), ('Предупреждения', warns), ('Заметки', infos)):
        if lst:
            print('\n%s (%d):' % (title, len(lst)))
            for e in lst[:60]:
                print('  - ' + e)
            if len(lst) > 60:
                print('  ... ещё %d' % (len(lst) - 60))
    if not errs:
        print('\nOK: ошибок нет')
    sys.exit(1 if errs else 0)

if __name__ == '__main__':
    main()
