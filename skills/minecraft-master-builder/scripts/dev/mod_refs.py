# справочники ID блоков модов сборки: references/mods/<мод>.md из data/blocks_pack.json
#   python3 dev/mod_refs.py ../references/mods
import json, os, re, sys
from collections import OrderedDict

here = os.path.dirname(os.path.abspath(__file__))
data = json.load(open(os.path.join(here, '..', 'data', 'blocks_pack.json')))['mods']
out = sys.argv[1]
os.makedirs(out, exist_ok=True)

COLORS = 'white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black'
WOODS = 'oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|crimson|warped'
# заметки для архитектуры: что из мода брать в постройки
NOTES = {
    'quark': 'Много строительных блоков: вертикальные плиты (`*_vertical_slab`), кирпичи и плитка из камней, соломенная крыша, рамы, фонари, полки. Часть модулей Quark можно выключить в конфиге сборки; перед использованием редкого блока проверь, что модуль включён (`pack/minecraft/config/quark-common.toml`).',
    'supplementaries': 'Декор быта: указатели `supplementaries:way_sign`, навесы `supplementaries:awning_red`, часы `supplementaries:clock_block`, флаги `supplementaries:flag_red`, цветочные ящики `supplementaries:flower_box`, банки, кувшины, часы, фонари, флажки, верёвки, ставни. Хороши для средневековья и рынков.',
    'create': 'Подробно в `references/create.md`.',
    'copycats': 'Копирующие формы Create: блок принимает вид любого материала (ставится ПКМ блоком). В чертеже материал хранится в nbt; без материала выглядит как заготовка. Склоны `copycats:copycat_slope`, тонкие балки, кубики: тонкая детализация.',
    'railways': 'Steam \'n\' Rails: пути из разных пород, сцепки, семафоры, конденсаторы, трубы. Для вокзалов и депо.',
    'bellsandwhistles': 'Детали поездов и станций: платформы `bellsandwhistles:station_platform`, путеочистители, поручни, метро-панели.',
    'farmersdelight': 'Кухни и фермы: плита `farmersdelight:stove`, котёл `farmersdelight:cooking_pot`, разделочная доска, корзины, ящики с овощами, соломенная циновка `farmersdelight:straw_bale`, верёвки, гнилой холст. Отлично для таверн и кухонь.',
    'storagedrawers': 'Ящики-комоды для складов и мастерских, деревянные и рамочные.',
    'sophisticatedstorage': 'Сундуки, бочки и полки с апгрейдами; красятся и выглядят по-разному.',
    'waystones': 'Путевые камни в разных камнях (`waystones:waystone`, `waystones:mossy_waystone`, `waystones:sandy_waystone`), площадка у камня в центре поселения.',
    'minecolonies': 'Хижины, стройки, ворота, баннеры колонии. Режим совместимости в `references/minecolonies-styles.md`.',
    'structurize': 'Блоки подстановки для чертежей (`structurize:blocksubstitution` и др.), см. `references/minecolonies-styles.md`.',
    'domum_ornamentum': 'Подробно в `references/mods/domum-ornamentum.md`.',
    'aeronautics': 'Подробно в `references/create-aeronautics.md`.',
    'simulated': 'Подробно в `references/create-aeronautics.md`.',
    'yungscavebiomes': 'Блоки пещерных биомов YUNG: ледяной и песчаный камень, ледяные сосульки, песчаные блоки. Для пустынных и снежных подземелий.',
    'tradeworks': 'Рыночные прилавки и вывески для торговых площадей.',
    'create_connected': 'Дополнения Create: копирующие блоки, переключатели, вентиляторы, датчики.',
    'create_things_and_misc': 'Дополнения Create: декоративные части, лампы, корпуса.',
}

def group(names):
    g = OrderedDict()
    for n in sorted(names):
        k = re.sub(r'(^|_)(' + COLORS + r')(_|$)', r'\1{color}\3', n, count=1)
        if k == n:
            k = re.sub(r'(^|_)(' + WOODS + r')(_|$)', r'\1{wood}\3', n, count=1)
        g.setdefault(k, []).append(n)
    return g

idx = []
for ns, mod in sorted(data.items()):
    bl = mod['blocks']
    lines = ['# %s (`%s`)' % (ns, ns), '', 'Источник: `%s`. Блоков: %d.%s' % (mod.get('jar', ''), len(bl),
             ' Только имена блоков (jar не разбирался), свойства смотреть в игре.' if mod.get('names_only') else ''), '']
    if ns in NOTES:
        lines += [NOTES[ns], '']
    lines += ['| ID | Название | Свойства |', '|---|---|---|']
    for k, members in group(bl).items():
        i = bl[members[0]]
        nm = i.get('ru_ru') or i.get('en_us') or ''
        if len(members) > 2:
            idk = '`%s:%s` (%d вариантов: %s)' % (ns, members[0], len(members), ', '.join(members[1:6]) + (', ...' if len(members) > 6 else ''))
        else:
            idk = ', '.join('`%s:%s`' % (ns, m) for m in members)
        st = '; '.join('%s=%s' % (a, '/'.join(b)) for a, b in i.get('states', {}).items())
        lines.append('| %s | %s | %s |' % (idk, nm.replace('|', '/'), st[:160]))
    fn = 'domum-ornamentum-ids.md' if ns == 'domum_ornamentum' else ns + '.md'
    open(os.path.join(out, fn), 'w').write('\n'.join(lines) + '\n')
    idx.append((ns, len(bl), fn, mod.get('jar', '')))
with open(os.path.join(out, 'index.md'), 'w') as f:
    f.write('# Моды сборки: справочники ID\n\nСгенерировано `scripts/dev/mod_refs.py` из `scripts/data/blocks_pack.json`. Ручные справочники: `domum-ornamentum.md`, `../create.md`, `../create-aeronautics.md`, `../minecolonies-styles.md`.\n\n| Мод | Блоков | Файл | jar |\n|---|---|---|---|\n')
    for ns, n, fn, jar in idx:
        f.write('| `%s` | %d | `%s` | %s |\n' % (ns, n, fn, jar))
print(len(idx))
