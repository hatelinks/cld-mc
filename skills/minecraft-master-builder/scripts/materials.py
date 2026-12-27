#!/usr/bin/env python3
# Подсчёт материалов по постройке: предметы, которые нужны в выживании.
# Двери, кровати, высокие растения считаются один раз, двойная плита как две,
# свечи, морские огурцы, слои снега и лепестки по количеству.
# Запуск: python3 materials.py <файл .nbt|.blueprint|.schem>
import sys, json
from collections import Counter
from mcb import parse_state, vanilla, load, DO_SLOTS, DO_KIND

# блоки, которые ставятся другим предметом
FIX = {'wheat': 'wheat_seeds', 'carrots': 'carrot', 'potatoes': 'potato', 'beetroots': 'beetroot_seeds',
       'water_cauldron': 'cauldron+water_bucket', 'lava_cauldron': 'cauldron+lava_bucket',
       'powder_snow_cauldron': 'cauldron+powder_snow_bucket', 'melon_stem': 'melon_seeds', 'pumpkin_stem': 'pumpkin_seeds',
       'sweet_berry_bush': 'sweet_berries', 'cocoa': 'cocoa_beans', 'tripwire': 'string', 'redstone_wire': 'redstone',
       'water': 'water_bucket', 'lava': 'lava_bucket', 'bamboo_sapling': 'bamboo'}
# земля участка: считается отдельно, это не стройматериал
GROUND = ('grass_block', 'dirt', 'sand', 'red_sand', 'coarse_dirt', 'podzol', 'rooted_dirt', 'stone', 'gravel', 'mud',
          'moss_block', 'snow_block', 'mycelium', 'farmland', 'dirt_path', 'clay', 'deepslate', 'tuff', 'andesite', 'diorite', 'granite')

def items_for(state, nbt=None):
    name, p = parse_state(state)
    ns, short = name.split(':', 1)
    if short in ('air', 'cave_air', 'void_air', 'structure_void') or short.startswith('blocksubstitution') \
            or short in ('blocksolidsubstitution', 'blockfluidsubstitution', 'blocktagsubstitution', 'blocksubstitution'):
        return []
    if p.get('half') == 'upper' or p.get('part') == 'head':
        return []
    n = 1
    if p.get('type') == 'double' and short.endswith('slab'):
        n = 2
    for k in ('candles', 'pickles', 'eggs', 'flower_amount', 'layers'):
        if k in p and p[k].isdigit():
            n = int(p[k])
    out = []
    if ns == 'minecraft':
        info = vanilla().get(short, {})
        it = FIX.get(short) or info.get('item', short)
        if it is None:
            return []
        if short == 'tall_seagrass':
            n = 2
        if p.get('waterlogged') == 'true':
            out.append(('minecraft:water_bucket', 0))  # вода в блоке: отметка, без счёта
        for part in it.split('+'):
            out.append(('minecraft:' + part, n))
        return [o for o in out if o[1]]
    if ns == 'domum_ornamentum' and nbt and 'textureData' in nbt:
        kind = DO_KIND.get(short)
        names = {v: k for k, v in DO_SLOTS.get(kind, {}).items()}
        desc = ', '.join('%s=%s' % (names.get(k, k), v) for k, v in sorted(nbt['textureData'].items()))
        return [('%s {%s}' % (name, desc), n)]
    return [(name, n)]

def is_ground(b, pos, s, floor):
    # нижние слои участка из природных блоков (земля, песок, камень рельефа)
    n = parse_state(s)[0].split(':')[1]
    return n in GROUND and (pos[1] <= floor or (pos[1] <= floor + 1 and n in ('grass_block', 'dirt', 'sand', 'red_sand', 'coarse_dirt', 'podzol', 'mud', 'moss_block')))

def count(b, ground=None):
    # ground=None всё вместе; False без земли участка; True только земля участка
    c = Counter()
    floor = b.bounds()[0][1] if b.blocks else 0
    for pos, s in b.blocks.items():
        if ground is not None and is_ground(b, pos, s, floor) != ground:
            continue
        for it, n in items_for(s, b.nbt.get(pos)):
            c[it] += n
    return c

def stacks(n, size=64):
    s, r = divmod(n, size)
    parts = []
    if s: parts.append('%d ст.' % s)
    if r: parts.append('%d' % r)
    return ' + '.join(parts) if parts else '0'

def report(b):
    c = count(b, ground=False)
    g = count(b, ground=True)
    total = sum(c.values())
    sx, sy, sz = b.size()
    lines = ['Материалы: %s (%d x %d x %d), всего %d предметов, %.1f сундука (27 стаков)' % (
        b.name, sx, sy, sz, total, total / 64 / 27), '']
    w = max([len(k) for k in c] + [10])
    for it, n in sorted(c.items(), key=lambda kv: (-kv[1], kv[0])):
        lines.append('%-*s %6d  (%s)' % (w, it, n, stacks(n)))
    if g:
        lines.append('')
        lines.append('Земля участка (нижний слой, обычно уже есть на месте): ' + ', '.join('%s %d' % (k.split(':')[1], v) for k, v in g.most_common()))
    lines.append('')
    lines.append('Посчитано скриптом materials.py по блокам постройки. Книги на полках и кафедрах, предметы в рамках и сундуках не входят.')
    return '\n'.join(lines) + '\n'

if __name__ == '__main__':
    b = load(sys.argv[1])
    if '--json' in sys.argv:
        print(json.dumps(count(b), ensure_ascii=False, indent=1))
    else:
        print(report(b))
