#!/usr/bin/env python3
# Библиотека построек: около 10000 готовых зданий (экстерьер и обставленный интерьер),
# собираются по номеру из каталога. Тип здания x стиль (или гибрид двух стилей) x размер x крыша x варианты.
#   python3 scripts/library.py catalog [файл]              пересобрать каталог (одинаковый при каждом запуске)
#   python3 scripts/library.py find таверна пустын купол    поиск по каталогу (все слова должны найтись)
#   python3 scripts/library.py build L00042 [папка] [форматы]   собрать: nbt,mcfunction,datapack,blueprint,materials,layers,png
#   python3 scripts/library.py hybrid L00042 L01234 [папка]    тип и размер первой, верх, крыша и отделка от стиля второй
#   python3 scripts/library.py check [N] [тип]             каждая пара тип-стиль и N случайных через валидатор
# Каталог ищется в CLD_LIBRARY или в data/library_catalog.jsonl рядом со скриптами; если его нет, собирается заново.
import hashlib, json, os, random, sys

HERE = os.path.dirname(os.path.abspath(__file__))
SK = HERE
sys.path.insert(0, SK)
CAT = os.environ.get('CLD_LIBRARY') or os.path.join(HERE, 'data', 'library_catalog.jsonl')
from mcb import Build, DIRS, OPP  # noqa: E402
import furniture as F  # noqa: E402

# ---------- стили ----------
# base цоколь, wl стены первого этажа, wu верхних, frame столбы и балки (бревно с осью или блок),
# floor пол, roof ступени крыши, rfill фронтоны, trim подоконники, wood мебель и двери, c цвет ткани,
# s камень для фонарей и стен, roofs какие крыши подходят, timber каркас наружу, ground земля участка
S = {}
def st(key, title, **kw):
    d = dict(key=key, title=title, glass='glass_pane', path='dirt_path', ground='grass_block', timber=True,
             plants=('poppy', 'dandelion', 'cornflower', 'oxeye_daisy'), bush='oak_leaves', fence=None, s='stone_brick')
    d.update(kw)
    d.setdefault('fence', d['wood'] + '_fence')
    S[key] = d

st('med_spruce', 'средневековый еловый фахверк', base='cobblestone', wl='stone_bricks', wu='calcite', frame='stripped_spruce_log',
   floor='spruce_planks', roof='dark_oak_stairs', rfill='spruce_planks', trim='spruce_stairs', wood='spruce', c='red',
   roofs=('gable', 'hip'), grad=['mossy_stone_bricks', 'cracked_stone_bricks', 'stone_bricks', 'stone_bricks'], keystone='chiseled_stone_bricks', accent='spruce_planks', tags='средневековье фахверк ель')
st('med_oak', 'средневековый дубовый', base='stone', wl='cobblestone', wu='oak_planks', frame='oak_log', floor='oak_planks',
   roof='spruce_stairs', rfill='oak_planks', trim='oak_stairs', wood='oak', c='green', roofs=('gable', 'hip'), grad=['mossy_cobblestone', 'cobblestone', 'stone'], keystone='chiseled_stone_bricks', accent='stripped_oak_wood', tags='средневековье дуб деревня')
st('med_dark', 'средневековый тёмный дуб', base='cobbled_deepslate', wl='stone_bricks', wu='dark_oak_planks', frame='dark_oak_log',
   floor='dark_oak_planks', roof='deepslate_tile_stairs', rfill='dark_oak_planks', trim='dark_oak_stairs', wood='dark_oak', c='brown',
   roofs=('gable', 'hip'), grad=['mossy_stone_bricks', 'cracked_stone_bricks', 'stone_bricks', 'stone_bricks'], keystone='chiseled_stone_bricks', accent='stripped_dark_oak_wood', tags='средневековье тёмный дуб сланец')
st('med_stone', 'средневековый каменный', base='mossy_stone_bricks', wl='stone_bricks', wu='stone_bricks', frame='polished_andesite',
   floor='spruce_planks', roof='deepslate_tile_stairs', rfill='stone_bricks', trim='stone_brick_stairs', wood='spruce', c='blue',
   roofs=('gable', 'hip'), timber=False, s='cobblestone', grad=['mossy_stone_bricks', 'cracked_stone_bricks', 'stone_bricks', 'stone_bricks', 'smooth_stone'], keystone='chiseled_stone_bricks', accent='chiseled_stone_bricks', tags='средневековье камень замок')
st('med_tuff', 'средневековый туфовый', base='polished_tuff', wl='tuff_bricks', wu='tuff_bricks', frame='stripped_spruce_log',
   floor='spruce_planks', roof='dark_oak_stairs', rfill='spruce_planks', trim='tuff_brick_stairs', wood='spruce', c='light_gray',
   roofs=('gable', 'hip'), s='tuff_brick', grad=['tuff', 'tuff_bricks', 'tuff_bricks', 'polished_tuff'], keystone='chiseled_tuff_bricks', accent='chiseled_tuff_bricks', tags='средневековье туф 1.21')
st('nordic', 'нордический', base='cobbled_deepslate', wl='spruce_planks', wu='spruce_planks', frame='stripped_spruce_log',
   floor='spruce_planks', roof='spruce_stairs', rfill='stripped_spruce_wood', trim='spruce_stairs', wood='spruce', c='blue',
   roofs=('gable',), s='cobbled_deepslate', bush='spruce_leaves', grad=['dark_oak_planks', 'spruce_planks', 'spruce_planks'], keystone='chiseled_deepslate', accent='stripped_spruce_wood', tags='нордика викинги север ель')
st('birch', 'деревенский берёзовый', base='stone', wl='birch_planks', wu='birch_planks', frame='stripped_birch_log',
   floor='birch_planks', roof='spruce_stairs', rfill='birch_planks', trim='birch_stairs', wood='birch', c='green',
   roofs=('gable', 'hip'), bush='birch_leaves', grad=['oak_planks', 'birch_planks', 'birch_planks'], keystone='chiseled_stone_bricks', accent='stripped_birch_wood', tags='деревня берёза светлый')
st('des_sand', 'пустынный песчаник', base='cut_sandstone', wl='smooth_sandstone', wu='sandstone', frame='cut_sandstone',
   floor='jungle_planks', roof='sandstone_stairs', rfill='smooth_sandstone', trim='sandstone_stairs', wood='jungle', c='orange',
   roofs=('flat', 'dome'), timber=False, s='sandstone', ground='sand', path='smooth_sandstone',
   plants=('dead_bush',), bush='jungle_leaves', grad=['sandstone', 'smooth_sandstone', 'smooth_sandstone'], keystone='chiseled_sandstone', accent='chiseled_sandstone', tags='пустыня песчаник восток')
st('des_mud', 'пустынный глинобитный', base='packed_mud', wl='mud_bricks', wu='mud_bricks', frame='stripped_acacia_log',
   floor='acacia_planks', roof='mud_brick_stairs', rfill='mud_bricks', trim='mud_brick_stairs', wood='acacia', c='yellow',
   roofs=('flat', 'dome'), s='mud_brick', ground='sand', path='packed_mud', plants=('dead_bush',), bush='acacia_leaves',
   grad=['packed_mud', 'mud_bricks', 'mud_bricks'], keystone='chiseled_sandstone', accent='stripped_acacia_wood', tags='пустыня глина саманный кирпич')
st('des_red', 'пустынный красный песчаник', base='cut_red_sandstone', wl='smooth_red_sandstone', wu='red_sandstone',
   frame='cut_red_sandstone', floor='acacia_planks', roof='red_sandstone_stairs', rfill='smooth_red_sandstone', trim='red_sandstone_stairs',
   wood='acacia', c='orange', roofs=('flat', 'dome', 'hip'), timber=False, s='red_sandstone', ground='red_sand',
   path='smooth_red_sandstone', plants=('dead_bush',), bush='acacia_leaves', grad=['terracotta', 'smooth_red_sandstone', 'smooth_red_sandstone'], keystone='chiseled_red_sandstone', accent='chiseled_red_sandstone', tags='пустыня меза красный песчаник')
st('mediter', 'средиземноморский', base='stone_bricks', wl='calcite', wu='calcite', frame='stripped_oak_log', floor='oak_planks',
   roof='granite_stairs', rfill='calcite', trim='polished_granite_stairs', wood='oak', c='light_blue', roofs=('hip', 'gable'),
   timber=False, s='stone_brick', plants=('allium', 'blue_orchid', 'poppy'), grad=['andesite', 'smooth_stone', 'calcite', 'calcite'], keystone='chiseled_quartz_block', accent='polished_granite', tags='средиземноморье юг белый')
st('japan', 'японский', base='stone_bricks', wl='calcite', wu='calcite', frame='dark_oak_log', floor='spruce_planks',
   roof='deepslate_tile_stairs', rfill='dark_oak_planks', trim='dark_oak_stairs', wood='dark_oak', c='red', roofs=('hip',),
   s='stone_brick', plants=('pink_tulip', 'lily_of_the_valley'), bush='cherry_leaves', grad=['stone_bricks', 'calcite', 'calcite'], keystone='chiseled_stone_bricks', accent='stripped_dark_oak_wood', tags='япония азия восток вишня')
st('dwarf', 'дварфийский', base='polished_deepslate', wl='deepslate_bricks', wu='deepslate_bricks', frame='polished_blackstone',
   floor='dark_oak_planks', roof='deepslate_brick_stairs', rfill='deepslate_bricks', trim='deepslate_brick_stairs', wood='dark_oak',
   c='orange', roofs=('gable', 'hip', 'flat'), timber=False, s='deepslate_brick', grad=['cobbled_deepslate', 'deepslate_bricks', 'deepslate_bricks', 'deepslate_tiles'], keystone='chiseled_deepslate', accent='polished_blackstone_bricks', tags='дварфы гномы сланец горы')
st('cherry', 'сказочный вишнёвый', base='stone_bricks', wl='stone_bricks', wu='cherry_planks', frame='stripped_cherry_log',
   floor='cherry_planks', roof='cherry_stairs', rfill='cherry_planks', trim='cherry_stairs', wood='cherry', c='pink',
   roofs=('gable', 'hip'), bush='cherry_leaves', plants=('pink_tulip', 'allium'), grad=['mossy_stone_bricks', 'cracked_stone_bricks', 'stone_bricks'], keystone='chiseled_stone_bricks', accent='stripped_cherry_wood', tags='сказка вишня фэнтези розовый')
st('modern', 'модерн', base='polished_tuff', wl='white_concrete', wu='white_concrete', frame='polished_tuff', floor='birch_planks',
   roof='polished_tuff_stairs', rfill='white_concrete', trim='polished_tuff_stairs', wood='birch', c='light_gray', roofs=('flat',),
   timber=False, s='polished_tuff', path='smooth_stone', grad=['polished_tuff', 'white_concrete', 'white_concrete'], keystone='chiseled_tuff', accent='light_gray_concrete', tags='модерн современный бетон туф')

# гибриды: низ от первого стиля, верх, крыша и отделка от второго
HYB = [('med_spruce', 'des_sand'), ('des_mud', 'med_dark'), ('nordic', 'japan'), ('mediter', 'des_red'),
       ('med_stone', 'des_sand'), ('med_tuff', 'modern'), ('birch', 'cherry'), ('dwarf', 'nordic'),
       ('japan', 'cherry'), ('des_sand', 'mediter')]
def hybrid(a, b):
    A, B = S[a], S[b]
    d = dict(B)
    d.update(base=A['base'], wl=A['wl'], ground=A['ground'], path=A['path'], plants=A['plants'], grad=A['grad'], keystone=A['keystone'])
    d['key'] = a + '+' + b
    d['title'] = 'гибрид: %s + %s' % (A['title'], B['title'])
    d['tags'] = 'гибрид ' + A['tags'] + ' ' + B['tags']
    return d
for a, b in HYB:
    S[a + '+' + b] = hybrid(a, b)

# ---------- свои рецепты мебели (как в furniture.py: лицом на север, спинка с юга) ----------
F.r('kitchen', 'Кухонный угол', [(-1, 0, 0, 'smoker[facing=north]'), (0, 0, 0, 'furnace[facing=north]'),
                                (1, 0, 0, 'barrel[facing=up]'), (1, 1, 0, 'flower_pot')], 'печь и коптильня у стены')
F.r('hay', 'Сено', [(0, 0, 0, 'hay_block[axis=x]'), (1, 0, 0, 'hay_block[axis=x]'), (0, 1, 0, 'hay_block[axis=z]')], 'стог у стены')
F.r('stall', 'Стойло', [(-1, 0, -1, '{w}_fence'), (-1, 0, 0, '{w}_fence'), (1, 0, -1, '{w}_fence'), (1, 0, 0, '{w}_fence'),
                       (0, 0, 0, 'hay_block[axis=x]'), (0, 1, 0, 'composter')], 'перегородки забором, сено в кормушке')
F.r('pew', 'Скамья', [(-1, 0, 0, '{w}_stairs[facing=south]'), (0, 0, 0, '{w}_stairs[facing=south]'), (1, 0, 0, '{w}_stairs[facing=south]')],
    'ряды лицом к алтарю')
F.r('altar', 'Алтарь', [(-1, 0, 0, 'chiseled_stone_bricks'), (0, 0, 0, 'chiseled_stone_bricks'), (1, 0, 0, 'chiseled_stone_bricks'),
                       (-1, 1, 0, 'candle[candles=3,lit=true]'), (1, 1, 0, 'candle[candles=3,lit=true]'), (0, 1, 0, 'lectern[facing=north]')],
    'на подиуме у дальней стены')

# ---------- типы зданий ----------
# sizes: (ширина по x, глубина по z, этажей); h высота этажа; program мебель по этажам (последний список повторяется)
BED = ['bed', 'nightstand', 'wardrobe', 'chest_end', 'rug', 'desk', 'chair', 'plant_corner']
T = {
    'cottage': dict(title='домик', sizes=((7, 7, 1), (9, 7, 1), (9, 9, 1)), h=4,
                    program=[['bed', 'kitchen', 'nightstand', 'chest_end', 'table', 'chair', 'counter', 'plant_corner', 'cupboard']],
                    tags='дом жильё выживание маленький'),
    'house': dict(title='жилой дом', sizes=((9, 9, 2), (11, 9, 2), (13, 11, 2)), h=4,
                  program=[['kitchen', 'counter', 'sink', 'pantry', 'table_wide', 'chair', 'chair', 'cupboard', 'armchair', 'bookcase', 'plant_corner'], BED],
                  tags='дом жильё семья'),
    'townhouse': dict(title='городской дом', sizes=((7, 11, 3), (7, 13, 3), (9, 13, 3)), h=4,
                      program=[['kitchen', 'counter', 'sink', 'table', 'chair', 'pantry', 'plant_corner'],
                               ['sofa', 'coffee_table', 'bookcase', 'armchair', 'clock', 'plant_corner', 'lamp_floor'], BED],
                      tags='дом город узкий улица'),
    'tavern': dict(title='таверна', sizes=((13, 11, 2), (15, 11, 2), (17, 13, 2)), h=4,
                   program=[['bar_counter', 'keg_wall', 'keg_wall', 'tavern_table', 'tavern_table', 'tavern_table', 'kitchen',
                             'bench', 'crates', 'notice_board', 'plant_corner'],
                            ['bed', 'nightstand', 'bed', 'nightstand', 'bed', 'chest_end', 'wardrobe', 'bed', 'chest_end', 'table', 'chair']],
                   tags='таверна трактир постоялый двор пиво'),
    'smithy': dict(title='кузница', sizes=((9, 9, 1), (11, 9, 1), (11, 11, 1)), h=5,
                   program=[['forge', 'anvil_stand', 'tool_rack', 'weapon_rack', 'crates', 'workbench', 'chest_end', 'table', 'anvil_stand']],
                   tags='кузница кузнец мастерская'),
    'bakery': dict(title='пекарня', sizes=((9, 9, 2), (11, 9, 2), (11, 11, 2)), h=4,
                   program=[['kitchen', 'kitchen', 'counter', 'counter', 'crates', 'pantry', 'table', 'chair', 'spice_rack'], BED],
                   tags='пекарня хлеб еда лавка'),
    'shop': dict(title='лавка', sizes=((9, 9, 2), (9, 11, 2), (11, 11, 2)), h=4,
                 program=[['counter', 'shelf_wall', 'shelf_wall', 'crates', 'chest_end', 'pantry', 'table', 'chair', 'crates'], BED],
                 tags='лавка магазин торговля рынок'),
    'library': dict(title='библиотека', sizes=((11, 11, 2), (13, 11, 2), (15, 13, 2)), h=4,
                    program=[['bookcase', 'bookcase', 'bookcase', 'bookcase', 'bookcase', 'desk', 'chair', 'reading_nook', 'globe',
                              'table_wide', 'chair', 'lamp_floor', 'bookcase'],
                             ['bookcase', 'bookcase', 'map_table', 'desk', 'armchair', 'bed', 'nightstand', 'bookcase', 'globe']],
                    tags='библиотека книги учёный архив'),
    'chapel': dict(nochimney=True, title='часовня', sizes=((9, 15, 1), (11, 17, 1), (13, 19, 1)), h=7, long=True,
                   program=[['altar', 'pew', 'pew', 'pew', 'pew', 'pew', 'pew', 'pew', 'pew', 'tuff_pedestal', 'tuff_pedestal', 'chest_end']],
                   tags='часовня храм церковь молитва'),
    'watchtower': dict(nochimney=True, title='сторожевая башня', sizes=((5, 5, 4), (7, 7, 4), (9, 9, 5)), h=4, ladder=True,
                       program=[['crates', 'chest_end', 'weapon_rack'], ['weapon_rack', 'table', 'chair'], ['bed', 'chest_end'],
                                ['map_table', 'chest_end', 'weapon_rack']],
                       tags='башня дозор стража оборона'),
    'barn': dict(nochimney=True, title='амбар', sizes=((11, 15, 1), (13, 17, 1), (15, 19, 1)), h=6, long=True,
                 program=[['hay', 'hay', 'hay', 'crates', 'workbench', 'hay_cart', 'hay', 'chest_end', 'crates', 'tool_rack', 'hay']],
                 tags='амбар ферма сено сарай'),
    'warehouse': dict(nochimney=True, title='склад', sizes=((11, 11, 1), (13, 13, 1), (15, 15, 1)), h=5,
                      program=[['crates', 'crates', 'chest_end', 'chest_end', 'pantry', 'pantry', 'workbench', 'crates', 'chest_end',
                                'crates', 'table', 'chair']],
                      tags='склад хранилище торговля порт'),
    'guardhouse': dict(title='казарма', sizes=((9, 11, 2), (11, 13, 2), (13, 15, 2)), h=4,
                       program=[['weapon_rack', 'weapon_rack', 'training_dummy', 'table_wide', 'chair', 'chair', 'chest_end', 'map_table'],
                                ['bunk_bed', 'bunk_bed', 'bunk_bed', 'chest_end', 'chest_end', 'bunk_bed', 'table', 'chair']],
                       tags='казарма стража гарнизон'),
    'mage_tower': dict(nochimney=True, title='башня мага', sizes=((7, 7, 3), (9, 9, 4), (11, 11, 4)), h=4, ladder=True,
                       program=[['bookcase', 'alchemy', 'chest_end', 'bookcase'], ['crystal_ball', 'desk', 'bookcase', 'globe'],
                                ['bed', 'nightstand', 'wardrobe', 'chest_end'], ['map_table', 'bookcase', 'crystal_ball']],
                       tags='маг волшебник башня алхимия'),
    'stable': dict(nochimney=True, title='конюшня', sizes=((9, 13, 1), (11, 15, 1), (13, 17, 1)), h=5, long=True,
                   program=[['stall', 'stall', 'stall', 'stall', 'hay', 'chest_end', 'tool_rack', 'stall', 'hay']],
                   tags='конюшня лошади ферма'),
    'farmhouse': dict(title='фермерский дом', sizes=((11, 9, 2), (13, 11, 2), (15, 11, 2)), h=4,
                      program=[['kitchen', 'counter', 'sink', 'table_wide', 'chair', 'chair', 'pantry', 'crates', 'loom_corner'],
                               ['bed', 'nightstand', 'bed', 'wardrobe', 'chest_end', 'rug']],
                      tags='ферма дом деревня'),
    'townhall': dict(title='ратуша', sizes=((15, 13, 2), (17, 15, 2), (19, 15, 2)), h=5,
                     program=[['throne', 'table_wide', 'table_wide', 'chair', 'chair', 'chair', 'chair', 'bookcase', 'bookcase',
                               'map_table', 'notice_board', 'plant_corner', 'plant_corner'],
                              ['desk', 'chair', 'desk', 'chair', 'bookcase', 'bookcase', 'bookcase', 'globe', 'map_table', 'bed', 'nightstand']],
                     tags='ратуша власть город совет'),
}
CENTER = {'table', 'table_wide', 'tavern_table', 'rug', 'coffee_table', 'training_dummy', 'globe', 'map_table', 'pew', 'hay_cart'}
ROOFS = {'gable': 'двускатная', 'hip': 'вальмовая', 'flat': 'плоская с парапетом', 'dome': 'плоская с куполом'}
FLAGS = (('porch', 'крыльцо с навесом'), ('garden', 'сад с оградой'), ('chimney', 'труба'))

# ---------- каталог ----------
def combos():
    out = []
    for tk, t in T.items():
        for sk, s in S.items():
            for si, (w, d, fl) in enumerate(t['sizes']):
                for roof in s['roofs']:
                    for m in range(8):
                        flags = [f for i, (f, _) in enumerate(FLAGS) if m >> i & 1]
                        if 'chimney' in flags and (roof == 'dome' or t.get('nochimney')):
                            continue
                        out.append(dict(type=tk, style=sk, size=si, w=w, d=d, floors=fl, roof=roof, flags=flags))
    return out

def pick(n=10000):
    allc = combos()
    key = lambda c: hashlib.sha1(json.dumps(c, sort_keys=True).encode()).hexdigest()
    # каждая пара тип-стиль хотя бы по разу, остальное по хешу
    seen, first, rest = set(), [], []
    for c in sorted(allc, key=key):
        k = (c['type'], c['style'])
        (rest if k in seen else first).append(c); seen.add(k)
    sel = (first + rest)[:n]
    sel.sort(key=lambda c: (list(T).index(c['type']), list(S).index(c['style']), c['size'], c['roof'], c['flags']))
    for i, c in enumerate(sel):
        c['id'] = 'L%05d' % (i + 1)
        t, s = T[c['type']], S[c['style']]
        h = t['h']
        c['height'] = c['floors'] * h + {'gable': (c['d'] if c['w'] >= c['d'] else c['w']) // 2 + 2,
                                         'hip': min(c['w'], c['d']) // 2 + 2, 'flat': 2, 'dome': min(c['w'], c['d']) // 2}[c['roof']]
        c['name'] = '%s, %s, %dx%d, %d эт., крыша %s%s' % (t['title'].capitalize(), s['title'], c['w'], c['d'], c['floors'],
                                                       ROOFS[c['roof']], ''.join(', ' + dict(FLAGS)[f] for f in c['flags']))
    return sel

def tags(c):
    return T[c['type']]['tags'] + ' ' + S[c['style']]['tags']

def catalog():
    if not os.path.exists(CAT):
        save_catalog()
    return [json.loads(l) for l in open(CAT, encoding='utf-8')]

def save_catalog(path=None):
    sel = pick()
    with open(path or CAT, 'w', encoding='utf-8') as f:
        for c in sel:
            f.write(json.dumps(c, ensure_ascii=False, separators=(',', ':')) + '\n')
    return sel

# ---------- сборка ----------
class G:
    def __init__(self, c, style=None):
        self.c = c
        self.t = T[c['type']]
        self.s = style or S[c['style']]
        self.b = Build((c.get('id', 'lib') + '_' + c['type']).lower(), mode='vanilla')
        self.W, self.D, self.n, self.h = c['w'], c['d'], c['floors'], self.t['h']
        self.top = self.n * self.h
        self.rnd = random.Random(c.get('id', 'x'))
        self.reserved = set()   # (x,y,z) клетки, куда мебель не ставится

    def wood(self, kind):
        return self.s['wood'] + '_' + kind

    def build(self):
        self.ground(); self.shell(); self.stairs_between(); self.roof()
        for k in range(self.n):
            self.furnish(k)
        self.lights()
        if self.c['type'] == 'chapel':
            self.belfry()
        self.outside()
        self.fix_ladders()
        self.fix_dark()
        return self.b

    # участок и цоколь
    def ground(self):
        b, W, D, s = self.b, self.W, self.D, self.s
        b.fill(-3, -1, -3, W + 2, -1, D + 4, s['ground'])
        b.fill(0, 0, 0, W - 1, 0, D - 1, s['base'])
        stair = s['base'] + '_stairs' if s['base'] + '_stairs' in VAN else s['trim']
        for x in range(-1, W + 1):
            b.stairs(x, 0, -1, stair, 'south'); b.stairs(x, 0, D, stair, 'north')
        for z in range(0, D):
            b.stairs(-1, 0, z, stair, 'east'); b.stairs(W, 0, z, stair, 'west')

    def is_post(self, i, n):
        return i == 0 or i == n - 1 or (i % 4 == 0 and i < n - 2)

    def shell(self):
        b, W, D, s, h = self.b, self.W, self.D, self.s, self.h
        frame = s['frame']
        log = frame.endswith(('_log', '_stem'))
        for k in range(self.n):
            f = k * h
            wall = s['wl'] if k == 0 else s['wu']
            b.walls(0, f + 1, 0, W - 1, f + h - 1, D - 1, wall)
            if k > 0 or not s['timber'] or True:
                b.fill(1, f, 1, W - 2, f, D - 2, s['floor'] if k > 0 else s['floor'])
            # столбы
            if s['timber'] or k == 0 or True:
                for x in range(W):
                    for z in (0, D - 1):
                        if self.is_post(x, W) and (s['timber'] or x in (0, W - 1)):
                            b.fill(x, f + 1, z, x, f + h - 1, z, frame, **({'axis': 'y'} if log else {}))
                for z in range(D):
                    for x in (0, W - 1):
                        if self.is_post(z, D) and (s['timber'] or z in (0, D - 1)):
                            b.fill(x, f + 1, z, x, f + h - 1, z, frame, **({'axis': 'y'} if log else {}))
            # пояс-балка на уровне перекрытия
            if k > 0:
                for x in range(W):
                    b.set(x, f, 0, frame, **({'axis': 'x'} if log else {})); b.set(x, f, D - 1, frame, **({'axis': 'x'} if log else {}))
                for z in range(D):
                    b.set(0, f, z, frame, **({'axis': 'z'} if log else {})); b.set(W - 1, f, z, frame, **({'axis': 'z'} if log else {}))
            self.windows(k)
        # верхнее перекрытие
        b.fill(1, self.top, 1, W - 2, self.top, D - 2, s['floor'])
        for x in range(W):
            b.set(x, self.top, 0, frame, **({'axis': 'x'} if log else {})); b.set(x, self.top, D - 1, frame, **({'axis': 'x'} if log else {}))
        for z in range(D):
            b.set(0, self.top, z, frame, **({'axis': 'z'} if log else {})); b.set(W - 1, self.top, z, frame, **({'axis': 'z'} if log else {}))
        # градиент первого этажа: темнее и с износом у земли, светлее к поясу
        cells = [c for c in b.cells(0, 1, 0, W - 1, h - 1, D - 1) if b.name_at(*c) == 'minecraft:' + s['wl']]
        b.gradient(cells, s['grad'], seed=len(self.c.get('id', 'x')) + W * 7 + D)
        # фриз под карнизом и руст на углах каменных стилей
        top_wall = self.top - 1
        for c in b.cells(0, top_wall, 0, W - 1, top_wall, D - 1):
            n = b.name_at(*c) or ''
            if (c[0] in (0, W - 1) or c[2] in (0, D - 1)) and n not in ('minecraft:' + s['frame'],) and not any(
                    k in n for k in ('glass', 'door', 'stairs', 'ladder', 'air')) and n:
                b.set(*c, s['accent'])
        if not s['timber']:
            for x in (0, W - 1):
                for z in (0, D - 1):
                    for y in range(2, self.top, 2):
                        b.set(x, y, z, s['accent'])
        # нижний ряд цоколем по периметру
        for c in b.cells(0, 1, 0, W - 1, 1, D - 1):
            if c[0] in (0, W - 1) or c[2] in (0, D - 1):
                if b.name_at(*c) not in (None, 'minecraft:' + s['frame']) and 'glass' not in (b.name_at(*c) or ''):
                    b.set(*c, s['base'])
        # карниз под свесом крыши: перевёрнутые ступени дают тень
        if self.c['roof'] in ('gable', 'hip'):
            for x in range(-1, W + 1):
                b.stairs(x, self.top, -1, s['trim'], 'south', half='top'); b.stairs(x, self.top, D, s['trim'], 'north', half='top')
            for z in range(0, D):
                b.stairs(-1, self.top, z, s['trim'], 'east', half='top'); b.stairs(W, self.top, z, s['trim'], 'west', half='top')
        # дверь
        dx = W // 2
        b.door(dx, 1, D - 1, self.wood('door'), 'south')
        b.set(dx, 3, D - 1, s['keystone'])
        b.set(dx - 1, 3, D - 1, s['frame'], **({'axis': 'x'} if log else {})); b.set(dx + 1, 3, D - 1, s['frame'], **({'axis': 'x'} if log else {}))
        self.reserved |= {(dx, y, z) for z in (D - 2, D - 3) for y in (1, 2, 3)}
        b.set(dx, 0, D, s['path'] if s['path'] in VAN else 'dirt_path')

    def windows(self, k):
        b, W, D, s, h = self.b, self.W, self.D, self.s, self.h
        f = k * h
        wh = h - 2
        y = f + 2
        sh = None  # ставни на каждом окне при шаге 4 закрывают всю стену
        self.win = getattr(self, 'win', set())
        def ok(i, n):
            return not self.is_post(i, n) and not self.is_post(i - 1, n) is False and i % 4 == 2 and 1 < i < n - 2
        for x in range(W):
            if x % 4 == 2 and 1 < x < W - 2 and not (k == 0 and abs(x - W // 2) <= 1):
                b.window(x, y, 0, 1, wh, 'x', glass=s['glass'], sill=s['trim'], out='north', shutters=sh)
                b.window(x, y, D - 1, 1, wh, 'x', glass=s['glass'], sill=s['trim'], out='south', shutters=sh)
                self.win |= {(x, 0, k), (x, D - 1, k)}
        for z in range(D):
            if z % 4 == 2 and 1 < z < D - 2:
                b.window(0, y, z, 1, wh, 'z', glass=s['glass'], sill=s['trim'], out='west', shutters=sh)
                b.window(W - 1, y, z, 1, wh, 'z', glass=s['glass'], sill=s['trim'], out='east', shutters=sh)
                self.win |= {(0, z, k), (W - 1, z, k)}

    def stairs_between(self):
        b, W, D, h = self.b, self.W, self.D, self.h
        up = self.n - 1 + (1 if self.c['roof'] in ('flat', 'dome') else 0)
        lad = self.t.get('ladder') or W < 7 or D < 7
        for k in range(up):
            f = k * h
            if lad or k == self.n - 1:
                # лестница-стремянка у северной стены, люк в перекрытии
                x = W - 2 if not lad else W // 2
                for y in range(f + 1, f + h + 1):
                    b.set(x, y, 1, 'ladder', facing='south')
                self.reserved |= {(x, y, z) for y in range(f + 1, f + h + 2) for z in (1, 2)}
                self.reserved |= {(x, f + h + y, z) for y in (1, 2) for z in (1, 2)}
            else:
                # прямой марш вдоль западной стены на север
                zs = D - 3
                for i in range(h - 1):
                    b.stairs(1, f + 1 + i, zs - i, self.wood('stairs'), 'north')
                    for yy in range(f + 2 + i, f + h + 2):
                        if yy >= f + h:
                            b.set(1, yy, zs - i, 'air')
                b.set(1, f + h, zs - h + 1, self.s['floor'])
                for i in range(h - 1):
                    b.set(2, f + h + 1, zs - i, self.s['fence'])
                self.reserved |= {(x, f + y, z) for x in (1, 2) for y in range(1, h + 1) for z in range(zs - h, zs + 2)}
                self.reserved |= {(x, f + h + y, z) for x in (1, 2) for y in range(1, 3) for z in range(zs - h, zs + 2)}

    def roof(self):
        b, W, D, s, top = self.b, self.W, self.D, self.s, self.top
        r = self.c['roof']
        if r == 'gable':
            axis = 'x' if W >= D else 'z'
            b.gable_roof(-1, top + 1, -1, W, D, s['roof'], axis=axis, fill=s['rfill'])
            self.gable_detail(axis)
            self.attic(axis)
        elif r == 'hip':
            b.hip_roof(-1, top + 1, -1, W, D, s['roof'])
            self.attic(None)
        else:
            for x in range(-1, W + 1):
                for z in (-1, D):
                    b.set(x, top, z, s['base'])
            for z in range(-1, D + 1):
                for x in (-1, W):
                    b.set(x, top, z, s['base'])
            par = s['s'] + '_wall' if s['s'] + '_wall' in VAN else 'stone_brick_wall'
            for x in range(-1, W + 1):
                for z in (-1, D):
                    b.set(x, top + 1, z, par)
            for z in range(-1, D + 1):
                for x in (-1, W):
                    b.set(x, top + 1, z, par)
            for x, z in ((-1, -1), (W, -1), (-1, D), (W, D)):
                b.set(x, top + 1, z, s['base']); b.set(x, top + 2, z, 'lantern', hanging='false')
            b.fill(0, top, 0, W - 1, top, D - 1, s['base'] if r == 'flat' else s['floor'])
            b.fill(1, top, 1, W - 2, top, D - 2, s['floor'])
            if r == 'dome':
                rr = max(2, min(W, D) // 2 - 2)
                cx, cz = W // 2, D // 2 + (1 if D > W else 0)
                b.dome(cx, top + 1, cz, rr, s['wu'])
                b.set(cx, top + 2 + rr, cz, 'lightning_rod', facing='up')
                b.set(cx, top + 1 + rr, cz, s['wu'])
                # под куполом беседка: арка на юг, ковёр, подушки, фонарь под вершиной
                b.clear(cx, top + 1, cz + rr, cx, top + 2, cz + rr)
                b.set(cx, top + rr, cz, 'lantern', hanging='true')
                for ddx in (-1, 0, 1):
                    for ddz in (-1, 0, 1):
                        b.set(cx + ddx, top + 1, cz + ddz, s['c'] + '_carpet')
                b.set(cx - 1, top + 1, cz - 1, s['c'] + '_wool'); b.set(cx + 1, top + 1, cz - 1, s['c'] + '_wool')
                b.set(cx, top + 1, cz - 1, 'potted_azalea_bush')
                self.reserved |= {(x, top + 1, z) for x in range(cx - rr, cx + rr + 1) for z in range(cz - rr, cz + rr + 1)}
            self.terrace()

    def gable_detail(self, axis):
        # фронтоны: стойки каркаса через 2 блока и слуховое окно по центру, чтобы не было плоского треугольника
        b, W, D, s, top = self.b, self.W, self.D, self.s, self.top
        f = s['frame']; log = f.endswith(('_log', '_stem'))
        ends = [(0, 'x'), (W - 1, 'x')] if axis == 'x' else [(0, 'z'), (D - 1, 'z')]
        n = D if axis == 'x' else W
        mid = n // 2
        for e, _ in ends:
            for u in range(1, n - 1):
                for y in range(top + 1, top + n // 2 + 2):
                    p = (e, y, u) if axis == 'x' else (u, y, e)
                    if b.name_at(*p) != 'minecraft:' + s['rfill']:
                        continue
                    if (u - mid) % 3 == 0 and u != mid:
                        b.set(*p, f, **({'axis': 'y'} if log else {}))
            for y in (top + 2, top + 3):
                p = (e, y, mid) if axis == 'x' else (mid, y, e)
                if b.name_at(*p) == 'minecraft:' + s['rfill']:
                    b.set(*p, s['glass'])

    def attic(self, axis):
        # чердак: запасы и свет, вход люком по лестнице
        b, W, D, top = self.b, self.W, self.D, self.top
        cx, cz = W // 2, D // 2
        x = W - 2 if not (self.t.get('ladder') or W < 7 or D < 7) else W // 2
        f = (self.n - 1) * self.h
        for y in range(f + 1, top + 1):
            b.set(x, y, 1, 'ladder', facing='south')
        self.reserved |= {(x, y, z) for y in range(f + 1, top + 3) for z in (1, 2)}
        b.set(cx, top + 1, cz, 'lantern', hanging='false')
        b.set(cx - 1, top + 1, cz, 'barrel', facing='up')
        b.set(cx + 1, top + 1, cz, 'chest', facing='south', type='single')

    def terrace(self):
        b, W, D, top = self.b, self.W, self.D, self.top
        y = top + 1
        F.place(b, 'bench', W // 2, y, D - 2, front='north', wood=self.s['wood'])
        b.set(1, y, D - 2, 'potted_azalea_bush'); b.set(W - 2, y, D - 2, 'potted_azalea_bush')
        if self.c['roof'] == 'flat':
            b.set(W // 2, y, D // 2, 'lantern', hanging='false')
            F.place(b, 'table', W // 2 - 2, y, D // 2, wood=self.s['wood']) if W > 7 else None

    # мебель
    def fits(self, cells, x, y, z, rect, occ):
        x1, z1, x2, z2 = rect
        for dx, dy, dz, _ in cells:
            p = (x + dx, y + dy, z + dz)
            if not (x1 <= p[0] <= x2 and z1 <= p[2] <= z2) or dy > self.h - 2 or dy < 0:
                return False
            if p in occ or p in self.reserved or self.b.get(*p):
                return False
        return True

    def furnish(self, k):
        b, W, D, h = self.b, self.W, self.D, self.h
        f = k * h
        y = f + 1
        prog = self.t['program'][min(k, len(self.t['program']) - 1)]
        rect = (1, 1, W - 2, D - 2)
        occ = set()
        x1, z1, x2, z2 = rect
        wallspots = []
        for x in range(x1, x2 + 1):
            wallspots.append((x, z1, 'south', (x, 0)))
            wallspots.append((x, z2, 'north', (x, D - 1)))
        for z in range(z1, z2 + 1):
            wallspots.append((x1, z, 'east', (0, z)))
            wallspots.append((x2, z, 'west', (W - 1, z)))
        self.rnd.shuffle(wallspots)
        centers = [(x, z) for x in range(x1 + 2, x2 - 1) for z in range(z1 + 2, z2 - 1)]
        self.rnd.shuffle(centers)
        long = self.t.get('long')
        placed = 0
        for key in prog:
            cl0 = F.cells(key, 'north', w=self.s['wood'], c=self.s['c'], s=self.s['s'])
            done = False
            if key in CENTER:
                fronts = ['north'] if long else ['north', 'east']
                for (x, z) in centers:
                    for fr in fronts:
                        cl = F.cells(key, fr, w=self.s['wood'], c=self.s['c'], s=self.s['s'])
                        if self.fits(cl, x, y, z, (x1 + 1, z1 + 1, x2 - 1, z2 - 2), occ):
                            self.put(cl, x, y, z, occ, halo=True); done = True; break
                    if done:
                        break
            else:
                tall = max(dy for _, dy, _, _ in cl0) >= 1
                for (x, z, fr, wpos) in wallspots:
                    if tall and (wpos[0], wpos[1], k) in getattr(self, 'win', set()):
                        continue
                    if key == 'altar' and fr != 'south':
                        continue
                    cl = F.cells(key, fr, w=self.s['wood'], c=self.s['c'], s=self.s['s'])
                    # предмет прижат к стене; выше пола за ним не должно быть окна (крюки и полки на стекле не держатся)
                    bx, _, bz = DIRS[OPP[fr]]
                    if any(dy >= 1 and 'glass' in (self.b.get(x + dx + bx, y + dy, z + dz + bz) or '') for dx, dy, dz, _ in cl):
                        continue
                    if self.fits(cl, x, y, z, rect, occ):
                        self.put(cl, x, y, z, occ, halo=False, front=fr); done = True; break
            placed += done
        return placed

    def put(self, cl, x, y, z, occ, halo, front=None):
        for dx, dy, dz, s in cl:
            self.b.set(x + dx, y + dy, z + dz, s)
            occ.add((x + dx, y + dy, z + dz))
        cells = {(x + dx, y, z + dz) for dx, dy, dz, _ in cl}
        # проход перед предметом и вокруг стола
        for (cx, cy, cz) in cells:
            for d in (['north', 'south', 'east', 'west'] if halo else [front]):
                ddx, _, ddz = DIRS[d]
                q = (cx + ddx, cy, cz + ddz)
                if q not in cells:
                    for yy in range(0, 3):
                        occ.add((q[0], cy + yy, q[2]))

    def lights(self):
        b, W, D, h = self.b, self.W, self.D, self.h
        for k in range(self.n):
            f = k * h
            ceil = f + h
            ys = f + h - 1
            xs = list(range(2, W - 2, 4)) or [W // 2]
            zs = list(range(2, D - 2, 4)) or [D // 2]
            if W <= 5:
                xs = [W // 2]
            if D <= 5:
                zs = [D // 2]
            for x in xs:
                for z in zs:
                    for (xx, zz) in ((x, z), (x + 1, z), (x, z + 1), (x - 1, z), (x, z - 1)):
                        if 0 < xx < W - 1 and 0 < zz < D - 1 and not b.get(xx, ys, zz) and b.get(xx, ceil, zz) \
                                and 'ladder' not in (b.get(xx, ceil, zz) or '') and (xx, ys, zz) not in self.reserved \
                                and not b.get(xx, ys - 1, zz):
                            if h >= 6:
                                b.fill(xx, f + 4, zz, xx, ys, zz, 'chain', axis='y', waterlogged='false')
                                b.set(xx, f + 3, zz, 'lantern', hanging='true')
                            else:
                                b.set(xx, ys, zz, 'lantern', hanging='true')
                            break

    def fix_ladders(self):
        # лестница держится только на полной грани: окно за ней закладываем стеной
        b = self.b
        for (x, y, z), st in list(b.blocks.items()):
            if st.startswith('minecraft:ladder') and z == 1 and 'glass' in (b.get(x, y, 0) or ''):
                b.set(x, y, 0, self.s['wu'] if y > self.h else self.s['wl'])

    def fix_dark(self):
        # оставшиеся тёмные клетки (углы у лестниц, под навесом): свеча или фонарь на пол
        import validate
        for _ in range(6):
            _, dark, _ = validate.lighting(self.b)
            if not dark:
                return
            p = sorted(dark)[0]
            self.b.set(*p, 'lantern', hanging='false')

    def belfry(self):
        # колокольня у северного торца: сплошная башня 3x3, сверху открытый ярус с колоколом и шатёр
        b, s, W, top = self.b, self.s, self.W, self.top
        cx = W // 2
        hgt = top + 5 + (self.D if W < self.D else W) // 4
        b.fill(cx - 1, 0, -3, cx + 1, hgt, -1, s['wl'])
        f = s['frame']; log = f.endswith('_log')
        for x in (cx - 1, cx + 1):
            for z in (-3, -1):
                b.fill(x, 1, z, x, hgt + 2, z, f, **({'axis': 'y'} if log else {}))
        b.clear(cx - 1, hgt + 1, -3, cx + 1, hgt + 2, -1)
        for x in (cx - 1, cx + 1):
            for z in (-3, -1):
                b.fill(x, hgt + 1, z, x, hgt + 2, z, f, **({'axis': 'y'} if log else {}))
        b.set(cx, hgt + 1, -2, 'bell', attachment='floor', facing='south')
        b.fill(cx - 1, hgt + 3, -3, cx + 1, hgt + 3, -1, s['rfill'])
        b.hip_roof(cx - 2, hgt + 3, -4, cx + 2, 0, s['roof'])
        b.set(cx, hgt + 6, -2, 'lightning_rod', facing='up')
        for x, z in ((cx, -3), (cx, -1), (cx - 1, -2), (cx + 1, -2)):
            b.set(x, hgt + 2, z, 'lantern', hanging='true')

    # снаружи
    def outside(self):
        b, W, D, s, c = self.b, self.W, self.D, self.s, self.c
        dx = W // 2
        for z in range(D + 1, D + 5):
            b.set(dx, -1, z, s['path'] if s['path'] in VAN else 'dirt_path')
        plants = [p for p in s['plants']]
        rnd = self.rnd
        if 'porch' in c['flags']:
            for xx in (dx - 1, dx + 1):
                b.fill(xx, 0, D + 1, xx, 2, D + 1, s['fence'])
            for xx in range(dx - 1, dx + 2):
                for zz in (D, D + 1):
                    b.set(xx, 3, zz, self.wood('slab') if self.wood('slab') in VAN else 'oak_slab', type='bottom')
            b.set(dx - 1, 0, D, s['fence']); b.set(dx + 1, 0, D, s['fence'])
            b.set(dx + 1, 2, D, 'lantern', hanging='true')
        if 'chimney' in c['flags']:
            cz = D // 2
            b.fill(W, 1, cz, W, self.top + (min(W, D) // 2 + 3 if c['roof'] in ('gable', 'hip') else 2), cz, s['base'])
            b.fill(W + 1, 1, cz, W + 1, 2, cz, s['base'])
            ytop = self.top + (min(W, D) // 2 + 3 if c['roof'] in ('gable', 'hip') else 2)
            b.set(W, ytop + 1, cz, 'campfire', lit='true', facing='north', signal_fire='false', waterlogged='false')
        if 'garden' in c['flags']:
            fence = s['fence']
            for x in range(-3, W + 3):
                b.set(x, 0, D + 4, fence); b.set(x, 0, -3, fence)
            for z in range(-3, D + 5):
                b.set(-3, 0, z, fence); b.set(W + 2, 0, z, fence)
            F.place(b, 'lamp_post', dx + 2, 0, D + 4, wood=s['wood'], stone=s['s'])
            b.set(dx, 0, D + 4, self.wood('fence_gate') if self.wood('fence_gate') in VAN else 'oak_fence_gate', facing='south')
            for z in range(D + 2, D + 4):
                for x in list(range(-2, dx - 1)) + list(range(dx + 2, W + 2)):
                    if rnd.random() < 0.45 and not b.get(x, 0, z):
                        if s['ground'] in ('sand', 'red_sand'):
                            if rnd.random() < 0.3:
                                b.set(x, 0, z, 'cactus', age='0') if not any(b.get(x + a, 0, z + e) for a, e in ((1, 0), (-1, 0), (0, 1), (0, -1))) else None
                            else:
                                b.set(x, 0, z, 'dead_bush')
                        else:
                            b.set(x, -1, z, 'grass_block'); b.set(x, 0, z, rnd.choice(plants))
            # кактус ломается от соседнего блока: такие меняем на сухой куст
            for (x, y, z), st in list(b.blocks.items()):
                if 'cactus' in st and any(b.get(x + a, y, z + e) for a, e in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    b.set(x, y, z, 'dead_bush')
            for (x, z) in ((-2, -2), (W + 1, -2)):
                b.set(x, 0, z, s['bush'], persistent='true')

def build(c, style=None):
    g = G(c, style)
    b = g.build()
    b.notes.append(c.get('name', ''))
    return b

VAN = set()
def _van():
    from mcb import vanilla
    VAN.update(vanilla().keys())
_van()

def by_id(i):
    for c in catalog():
        if c['id'] == i.upper():
            return c
    raise SystemExit('нет постройки ' + i)

def main():
    a = sys.argv[1:]
    if not a or a[0] in ('-h', '--help'):
        print(__doc__ or open(__file__).read().split('import')[0]); return
    if a[0] == 'catalog':
        sel = save_catalog(a[1] if len(a) > 1 else None)
        print('каталог: %d построек, типов %d, стилей %d (из них гибридов %d)' % (len(sel), len(T), len(S), len(HYB)))
    elif a[0] == 'find':
        words = [w.lower() for w in a[1:]]
        res = [c for c in catalog() if all(w in (c['name'] + ' ' + tags(c) + ' ' + c['id']).lower() for w in words)]
        for c in res[:40]:
            print(c['id'], c['name'])
        print('найдено', len(res))
    elif a[0] in ('build', 'hybrid'):
        c = dict(by_id(a[1]))
        style = None
        rest = a[2:]
        if a[0] == 'hybrid':
            c2 = by_id(a[2]); rest = a[3:]
            sa, sb = c['style'].split('+')[0], c2['style'].split('+')[-1]
            style = hybrid(sa, sb)
            c['id'] = c['id'] + 'x' + c2['id']
            c['name'] = c['name'].split(',')[0] + ', ' + style['title']
            if c['roof'] not in style['roofs']:
                c['roof'] = style['roofs'][0]
        out = rest[0] if rest else 'out'
        fm = tuple(rest[1].split(',')) if len(rest) > 1 else ('nbt', 'mcfunction', 'datapack', 'blueprint', 'materials', 'layers', 'png')
        b = build(c, style)
        print(c['name'])
        print(b.save_all(os.path.join(out, b.name), formats=fm))
    elif a[0] == 'check':
        import subprocess, tempfile
        n = int(a[1]) if len(a) > 1 else 50
        cat = catalog()
        rnd = random.Random(7)
        seen, sample = set(), []
        for c in cat:
            k = (c['type'], c['style'])
            if k not in seen:
                seen.add(k); sample.append(c)
        if len(a) > 2:
            sample = [c for c in sample if c['type'] == a[2]]
        sample += rnd.sample(cat, n)
        bad = 0
        tmp = tempfile.mkdtemp()
        for c in sample:
            b = build(c)
            p = b.save_nbt(os.path.join(tmp, c['id'] + '.nbt'))
            r = subprocess.run([sys.executable, os.path.join(SK, 'validate.py'), p], capture_output=True, text=True).stdout
            if 'OK: ошибок нет' not in r or 'тёмные' in r:
                bad += 1
                print('---', c['id'], c['name'])
                print('\n'.join(l for l in r.splitlines() if l.strip().startswith('-') or 'Комнат' in l)[:1500])
        print('проверено %d, с замечаниями %d' % (len(sample), bad))

if __name__ == '__main__':
    main()
