# таблицы стилей MineColonies для references/minecolonies-data.md
# чертежи берутся из jar MineColonies: распаковать blueprints/ и передать путь к blueprints/minecolonies
#   python3 dev/mc_styles.py /tmp/bp/blueprints/minecolonies > ../references/minecolonies-data.md
import collections, glob, json, os, re, statistics, sys
import nbtlib

root = sys.argv[1].rstrip('/') + '/'
SKIP = ('minecraft:air', 'structurize:')
styles = {}
huts = collections.defaultdict(list)
for f in sorted(glob.glob(root + '*/**/*.blueprint', recursive=True)):
    rel = f[len(root):].split('/')
    st = rel[0]
    try:
        t = nbtlib.load(f)
    except Exception:
        continue
    pal = [str(p['Name']) for p in t['palette']]
    sx, sy, sz = int(t['size_x']), int(t['size_y']), int(t['size_z'])
    bl = t['blocks']
    cnt = collections.Counter()
    for i in range(sx * sy * sz):
        v = int(bl[i // 2])
        s = (v >> 16) & 0xffff if i % 2 == 0 else v & 0xffff
        cnt[pal[s]] += 1
    S = styles.setdefault(st, {'files': 0, 'blocks': collections.Counter(), 'do': collections.Counter(), 'cat': collections.Counter()})
    S['files'] += 1
    S['cat'][rel[1] if len(rel) > 2 else '-'] += 1
    S['blocks'].update(cnt)
    for te in t['tile_entities']:
        if 'textureData' in te:
            x, y, z = int(te['x']), int(te['y']), int(te['z'])
            i = (y * sz + z) * sx + x
            v = int(bl[i // 2])
            s = (v >> 16) & 0xffff if i % 2 == 0 else v & 0xffff
            mats = ', '.join(sorted(str(m) for m in te['textureData'].values()))
            S['do']['%s (%s)' % (pal[s], mats)] += 1
    hp = [p for p in t['palette'] if ':blockhut' in str(p['Name'])]
    if hp:
        name = os.path.basename(f)[:-10]
        m = re.match(r'([a-z_]+?)(\d+)$', name)
        lvl = int(m.group(2)) if m else 0
        oy = int(t['optional_data']['structurize']['primary_offset']['y'])
        huts[str(hp[0]['Name']).split(':')[1]].append((st, lvl, min(sx, sz), max(sx, sz), sy, oy))

meta = {}
for p in glob.glob(root + '*/pack.json'):
    d = json.load(open(p))
    meta[p.split('/')[-2]] = d
print('# MineColonies: данные стилей из jar\n')
print('Сгенерировано `scripts/dev/mc_styles.py` из чертежей MineColonies 1.1.1368 (%d файлов). Доли блоков без воздуха и блоков подстановки Structurize. Блоки Domum Ornamentum в скобках: материалы текстуры.\n' % sum(s['files'] for s in styles.values()))
print('## Размеры зданий по хижинам (все стили)\n')
print('Ширина и длина: короткая и длинная сторона, мин-макс по стилям и медиана. Размер одинаков на всех уровнях 1-5 (уровень меняет отделку, а не габарит). Хижина: медиана высоты блока хижины над низом чертежа.\n')
print('| Хижина (`minecolonies:blockhut...`) | Стилей | Ширина | Длина | Медиана ШxДxВ | Хижина над низом |')
print('|---|---|---|---|---|---|')
for h, rs in sorted(huts.items()):
    a = [r[2] for r in rs]; b = [r[3] for r in rs]; c = [r[4] for r in rs]; o = [r[5] for r in rs]
    print('| %s | %d | %d-%d | %d-%d | %dx%dx%d | %d |' % (h.replace('blockhut', ''), len(set(r[0] for r in rs)), min(a), max(a), min(b), max(b),
          statistics.median(a), statistics.median(b), statistics.median(c), statistics.median(o)))
print('\n## Стили\n')
for st, S in sorted(styles.items()):
    m = meta.get(st, {})
    tot = sum(c for b, c in S['blocks'].items() if not b.startswith(SKIP))
    top = [(b, c) for b, c in S['blocks'].most_common() if not b.startswith(SKIP)][:16]
    print('### %s (папка `%s`, %d чертежей)\n' % (m.get('name', st), st, S['files']))
    if m.get('desc'):
        print('Описание автора: %s\n' % re.sub(r'\s+', ' ', m['desc']).strip())
    print('Блоки: ' + ', '.join('`%s` %.1f%%' % (b, 100.0 * c / tot) for b, c in top) + '\n')
    if S['do']:
        print('Domum Ornamentum чаще всего: ' + '; '.join('`%s`' % k.split(' ')[0] + ' ' + ' '.join(k.split(' ')[1:]) for k, c in S['do'].most_common(6)) + '\n')
