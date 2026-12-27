#!/usr/bin/env python3
# Каталог мебели и декора из ванильных блоков 1.21.1 с поворотом.
# Каждый рецепт записан "лицом на север": игрок стоит с севера и смотрит на предмет на юг,
# спинка стула, задняя стенка шкафа и т.п. с юга. dx на восток, dy вверх, dz на юг.
#   from furniture import place
#   place(b, 'armchair', x, y, z, front='east', wood='spruce')
# Подстановки в ID: {w} дерево (oak, spruce, ...), {c} цвет (red, white, ...), {s} камень (stone_brick, deepslate_brick...)
#   python3 furniture.py --md        печатает справочник references/furniture.md
#   python3 furniture.py --check     проверяет все рецепты валидатором
import sys
from mcb import parse_state, state_str, norm

ROT = {'north': 0, 'east': 1, 'south': 2, 'west': 3}
DIRS4 = ['north', 'east', 'south', 'west']

def rot_dir(d, k):
    return DIRS4[(DIRS4.index(d) + k) % 4] if d in DIRS4 else d

def rot_state(s, k):
    if k % 4 == 0:
        return s
    name, p = parse_state(s)
    q = dict(p)
    if 'facing' in p:
        q['facing'] = rot_dir(p['facing'], k)
    if 'axis' in p and p['axis'] in ('x', 'z') and k % 2:
        q['axis'] = 'z' if p['axis'] == 'x' else 'x'
    if 'rotation' in p:
        q['rotation'] = str((int(p['rotation']) + 4 * k) % 16)
    if all(d in p for d in DIRS4):
        for d in DIRS4:
            q[rot_dir(d, k)] = p[d]
    if 'orientation' in p:
        a, b = p['orientation'].split('_')
        q['orientation'] = rot_dir(a, k) + '_' + rot_dir(b, k)
    return state_str(name, q)

def rot_xy(dx, dz, k):
    for _ in range(k % 4):
        dx, dz = -dz, dx
    return dx, dz

# name: (описание, [(dx,dy,dz,block)], примечание)
R = {}
def r(key, title, cells, note=''):
    R[key] = (title, cells, note)

# ---------- сиденья ----------
r('chair', 'Стул', [(0, 0, 0, '{w}_stairs[facing=south,half=bottom]')], 'сидеть лицом на север; рядом стол')
r('armchair', 'Кресло с подлокотниками', [(0, 0, 0, '{w}_stairs[facing=south,half=bottom]'),
    (-1, 0, 0, '{w}_trapdoor[facing=west,open=true,half=bottom]'), (1, 0, 0, '{w}_trapdoor[facing=east,open=true,half=bottom]')],
  'люки по бокам как подлокотники')
r('sofa', 'Диван на троих',
  [(-1, 0, 0, '{w}_stairs[facing=south,half=bottom]'), (0, 0, 0, '{w}_stairs[facing=south,half=bottom]'),
   (1, 0, 0, '{w}_stairs[facing=south,half=bottom]'), (-2, 0, 0, '{w}_trapdoor[facing=west,open=true]'),
   (2, 0, 0, '{w}_trapdoor[facing=east,open=true]'), (-1, 0, 1, '{c}_wool'), (0, 0, 1, '{c}_wool'), (1, 0, 1, '{c}_wool')],
  'спинка из шерсти за ступенями; цвет {c} подбирай к комнате')
r('bench', 'Лавка', [(-1, 0, 0, '{w}_slab[type=bottom]'), (0, 0, 0, '{w}_slab[type=bottom]'), (1, 0, 0, '{w}_slab[type=bottom]')],
  'для таверны и сада; у стены')
r('garden_bench', 'Садовая скамья со спинкой', [(-1, 0, 0, '{w}_stairs[facing=south,shape=straight]'), (0, 0, 0, '{w}_stairs[facing=south]'),
    (1, 0, 0, '{w}_stairs[facing=south]'), (-2, 0, 0, '{w}_fence'), (2, 0, 0, '{w}_fence')], 'заборы по краям как подлокотники')
r('stool', 'Табурет', [(0, 0, 0, '{w}_fence'), (0, 1, 0, '{w}_pressure_plate')], 'у барной стойки; сидеть нельзя, это декор')
r('throne', 'Трон', [(0, 0, 0, '{s}_stairs[facing=south]'), (0, 0, 1, 'gold_block'), (0, 1, 1, 'gold_block'), (0, 2, 1, '{s}_wall'),
    (-1, 0, 0, '{s}_wall'), (1, 0, 0, '{s}_wall'), (-1, 0, 1, '{s}_wall'), (1, 0, 1, '{s}_wall'), (0, 3, 1, 'lightning_rod[facing=up]')],
  'ставь на подиум из плит, за ним знамёна')
r('swing', 'Качели', [(0, 2, 0, '{w}_fence'), (0, 1, 0, 'chain[axis=y]'), (0, 0, 0, '{w}_slab[type=top]')], 'под балкой или деревом; цепь держится на блоке сверху')

# ---------- столы ----------
r('table', 'Стол', [(0, 0, 0, '{w}_fence'), (0, 1, 0, '{w}_pressure_plate')], 'одноместный; столешница прижимная плита')
r('table_wide', 'Обеденный стол 3x1', [(-1, 0, 0, '{w}_trapdoor[half=top,facing=north]'), (0, 0, 0, '{w}_trapdoor[half=top,facing=north]'),
    (1, 0, 0, '{w}_trapdoor[half=top,facing=north]')], 'люки сверху блока дают тонкую столешницу без ножек; вокруг стулья')
r('table_cloth', 'Стол со скатертью', [(0, 0, 0, '{w}_fence'), (0, 1, 0, '{c}_carpet')], 'ковёр на заборе как скатерть')
r('desk', 'Письменный стол', [(0, 0, 0, '{w}_stairs[facing=north,half=top]'), (1, 0, 0, 'barrel[facing=north]'),
    (0, 1, 0, 'candle[candles=1,lit=true]'), (1, 1, 0, 'flower_pot')], 'перевёрнутая ступень как стол, бочка как тумба')
r('coffee_table', 'Журнальный столик', [(0, 0, 0, '{w}_slab[type=bottom]'), (0, 0, 1, '{w}_slab[type=bottom]')], 'перед диваном')
r('bar_counter', 'Барная стойка', [(i, 0, 0, '{w}_stairs[facing=south,half=top]') for i in (-2, -1, 0, 1, 2)] +
  [(i, 0, 1, 'barrel[facing=up]') for i in (-2, -1, 0, 1, 2)], 'за стойкой бочки; сверху свечи и горшки')
r('workbench', 'Верстак мастерской', [(0, 0, 0, 'crafting_table'), (1, 0, 0, 'smithing_table'), (-1, 0, 0, 'fletching_table')],
  'рабочие столы в ряд у стены')

# ---------- хранение ----------
r('cupboard', 'Шкаф', [(0, 0, 0, 'barrel[facing=north]'), (0, 1, 0, 'barrel[facing=north]'), (0, 0, -1, '{w}_trapdoor[facing=north,open=true]'),
    (0, 1, -1, '{w}_trapdoor[facing=north,open=true]')], 'люки спереди как дверцы (откроются)')
r('wardrobe', 'Платяной шкаф', [(0, 0, 0, '{w}_door[facing=north,half=lower,hinge=left]'), (0, 1, 0, '{w}_door[facing=north,half=upper,hinge=left]'),
    (1, 0, 0, '{w}_door[facing=north,half=lower,hinge=right]'), (1, 1, 0, '{w}_door[facing=north,half=upper,hinge=right]'),
    (0, 0, 1, '{w}_planks'), (1, 0, 1, '{w}_planks'), (0, 1, 1, '{w}_planks'), (1, 1, 1, '{w}_planks'),
    (0, 2, 0, '{w}_slab[type=bottom]'), (1, 2, 0, '{w}_slab[type=bottom]')], 'двери в нишу глубиной 0: за ними стена')
r('shelf_wall', 'Настенная полка', [(0, 0, 0, '{w}_slab[type=top]'), (1, 0, 0, '{w}_slab[type=top]'), (0, 1, 0, 'flower_pot'),
    (1, 1, 0, 'candle[candles=2,lit=false]')], 'плита у стены на высоте 2; сверху мелочи')
r('bookcase', 'Книжный стеллаж', [(0, y, 0, 'bookshelf') for y in range(3)] + [(1, y, 0, 'chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true]') for y in range(3)],
  'смешай обычные и резные полки; резные смотрят в комнату')
r('crates', 'Ящики и бочки', [(0, 0, 0, 'barrel[facing=up]'), (1, 0, 0, 'barrel[facing=north]'), (0, 1, 0, 'barrel[facing=up]'),
    (1, 0, -1, '{w}_trapdoor[half=bottom]')], 'груда для склада и кухни')
r('chest_end', 'Сундук в ногах кровати', [(0, 0, 0, 'chest[facing=north,type=single]')], 'ставь у изножья')
r('pantry', 'Кладовая', [(0, 0, 0, 'barrel[facing=up]'), (1, 0, 0, 'hay_block'), (2, 0, 0, 'melon'), (0, 1, 0, 'dried_kelp_block'),
    (1, 1, 0, 'pumpkin'), (2, 1, 0, 'barrel[facing=north]')], 'запасы на кухне')

# ---------- спальня ----------
r('bed', 'Кровать', [(0, 0, 0, '{c}_bed[facing=south,part=foot]'), (0, 0, 1, '{c}_bed[facing=south,part=head]')], 'изголовье к стене (юг)')
r('bed_canopy', 'Кровать с балдахином', [(0, 0, 0, '{c}_bed[facing=south,part=foot]'), (0, 0, 1, '{c}_bed[facing=south,part=head]'),
    (-1, 0, 0, '{w}_fence'), (-1, 1, 0, '{w}_fence'), (-1, 2, 0, '{w}_fence'), (1, 0, 0, '{w}_fence'), (1, 1, 0, '{w}_fence'), (1, 2, 0, '{w}_fence'),
    (-1, 0, 1, '{w}_fence'), (-1, 1, 1, '{w}_fence'), (-1, 2, 1, '{w}_fence'), (1, 0, 1, '{w}_fence'), (1, 1, 1, '{w}_fence'), (1, 2, 1, '{w}_fence'),
    (-1, 3, 0, '{c}_carpet'), (0, 3, 0, '{c}_carpet'), (1, 3, 0, '{c}_carpet'), (-1, 3, 1, '{c}_carpet'), (0, 3, 1, '{c}_carpet'), (1, 3, 1, '{c}_carpet'),
    (0, 2, 0, '{w}_fence'), (0, 2, 1, '{w}_fence')], 'ковры на заборах как навес; нужна высота 4')
r('bunk_bed', 'Двухъярусная кровать', [(0, 0, 0, '{c}_bed[facing=south,part=foot]'), (0, 0, 1, '{c}_bed[facing=south,part=head]'),
    (0, 1, 0, '{w}_slab[type=bottom]'), (0, 1, 1, '{w}_slab[type=bottom]'), (1, 0, 0, '{w}_fence'), (1, 1, 0, '{w}_fence')],
  'вторая кровать на плите не ставится как кровать: сверху матрас из ковра; стойка из забора, лестница на кровати не держится')
r('nightstand', 'Тумбочка с лампой', [(0, 0, 0, 'barrel[facing=north]'), (0, 1, 0, 'lantern[hanging=false]')], 'у изголовья')
r('vanity', 'Туалетный столик с зеркалом', [(0, 0, 0, '{w}_stairs[facing=north,half=top]'), (0, 1, 1, 'glass_pane'), (0, 2, 1, 'glass_pane'),
    (0, 1, 0, 'flower_pot')], 'стеклянная панель у стены как зеркало')
r('rug', 'Ковёр с каймой', [(x, 0, z, ('{c}_carpet' if abs(x) < 1 and abs(z) < 1 else 'white_carpet')) for x in (-1, 0, 1) for z in (-1, 0, 1)],
  'центр цветной, кайма белая; под ковром можно спрятать свет')

# ---------- кухня ----------
r('stove', 'Плита с вытяжкой', [(0, 0, 0, 'smoker[facing=north,lit=true]'), (0, 1, 0, 'air'), (0, 2, 0, 'bricks'),
    (-1, 2, 0, 'brick_stairs[facing=east,half=top]'), (1, 2, 0, 'brick_stairs[facing=west,half=top]'), (0, 3, 0, 'bricks')],
  'над коптильней кирпичный зонт; труба выводится в крышу')
r('sink', 'Раковина', [(0, 0, 0, 'water_cauldron[level=3]'), (0, 1, 0, 'tripwire_hook[facing=north]')],
  'вплотную к стене: крючок над котлом держится на стене за ним (на стекле и заборе не держится)')
r('counter', 'Кухонная столешница', [(i, 0, 0, 'smooth_stone_slab[type=double]') for i in (-1, 0, 1)] +
  [(i, 0, -1, '{w}_trapdoor[facing=north,open=true]') for i in (-1, 0, 1)], 'люки как дверцы шкафов')
r('fridge', 'Холодильник', [(0, 0, 0, 'iron_block'), (0, 1, 0, 'iron_block'), (0, 0, -1, 'iron_door[facing=north,half=lower,hinge=left]'),
    (0, 1, -1, 'iron_door[facing=north,half=upper,hinge=left]')], 'для модерна; железная дверь открывается только редстоуном')
r('fire_pit', 'Очаг', [(0, 0, 0, 'campfire[lit=true]'), (-1, 0, 0, 'cobblestone_wall'), (1, 0, 0, 'cobblestone_wall'), (0, 1, 0, 'air'),
    (0, 2, 0, 'chain[axis=y]'), (0, 3, 0, '{w}_log[axis=x]'), (-1, 2, 0, '{w}_fence'), (1, 2, 0, '{w}_fence'), (-1, 1, 0, '{w}_fence'), (1, 1, 0, '{w}_fence')],
  'костёр горит, вокруг ничего горючего ближе 1; котёл можно повесить сверху')
r('spice_rack', 'Полка со специями', [(0, 0, 0, '{w}_trapdoor[half=top,facing=north]'), (0, 1, 0, 'candle[candles=3,lit=true]'), (1, 0, 0, '{w}_trapdoor[half=top,facing=north]'),
    (1, 1, 0, 'flower_pot')], 'у стены над столешницей; свечи и горшок стоят на верхних люках')

# ---------- гостиная ----------
r('fireplace', 'Камин', [(0, 0, 0, 'campfire[lit=true]'), (-1, 0, 0, 'stone_bricks'), (1, 0, 0, 'stone_bricks'), (-1, 1, 0, 'stone_bricks'),
    (1, 1, 0, 'stone_bricks'), (0, 1, 0, 'stone_brick_stairs[facing=north,half=top]'), (-1, 2, 0, 'stone_brick_stairs[facing=west,half=top]'),
    (0, 2, 0, 'stone_bricks'), (1, 2, 0, 'stone_brick_stairs[facing=east,half=top]'), (0, 3, 0, 'bricks'), (0, 4, 0, 'bricks'),
    (0, 0, 1, 'stone_bricks'), (0, 1, 1, 'stone_bricks'), (-1, 0, -1, 'iron_bars'), (1, 0, -1, 'iron_bars')],
  'костёр в нише, дым уходит в трубу над ним; трубу ведут наружу')
r('fireplace_simple', 'Простой очаг в стене', [(0, 0, 0, 'netherrack'), (0, 1, 0, 'fire'), (0, 0, -1, 'iron_bars'), (0, 1, -1, 'iron_bars')],
  'огонь на незерраке горит вечно; не ставь рядом дерево и шерсть ближе 2')
r('piano', 'Пианино', [(0, 0, 0, 'note_block[instrument=harp]'), (1, 0, 0, 'note_block[instrument=harp]'), (0, 1, 0, 'black_carpet'),
    (1, 1, 0, 'white_carpet'), (0, 0, -1, 'dark_oak_stairs[facing=south]')], 'ступень перед ним как банкетка')
r('lamp_floor', 'Торшер', [(0, 0, 0, '{w}_fence'), (0, 1, 0, '{w}_fence'), (0, 2, 0, 'lantern[hanging=false]')], 'в углу у кресла')
r('chandelier', 'Люстра', [(0, 0, 0, 'chain[axis=y]'), (0, -1, 0, '{w}_fence'), (-1, -1, 0, '{w}_trapdoor[half=top,facing=west]'),
    (1, -1, 0, '{w}_trapdoor[half=top,facing=east]'), (0, -2, 0, 'lantern[hanging=true]'), (-1, 0, 0, 'candle[lit=true,candles=3]')],
  'якорь (0,0,0) у потолка: цепь висит на блоке над ней')
r('chandelier_big', 'Большая люстра зала', [(0, 0, 0, 'chain[axis=y]'), (0, -1, 0, 'chain[axis=y]'), (0, -2, 0, 'iron_bars'),
    (-1, -2, 0, 'iron_bars'), (1, -2, 0, 'iron_bars'), (0, -2, -1, 'iron_bars'), (0, -2, 1, 'iron_bars'),
    (-1, -3, 0, 'lantern[hanging=true]'), (1, -3, 0, 'lantern[hanging=true]'), (0, -3, -1, 'lantern[hanging=true]'), (0, -3, 1, 'lantern[hanging=true]')],
  'для потолков от 6')
r('clock', 'Напольные часы', [(0, 0, 0, '{w}_planks'), (0, 1, 0, '{w}_trapdoor[facing=north,open=true]'), (0, 2, 0, '{w}_planks'),
    (0, 3, 0, '{w}_slab[type=bottom]')], 'на стене часы ставят в рамке (сущность)')
r('plant_corner', 'Растение в углу', [(0, 0, 0, 'potted_azalea_bush')], 'или `potted_flowering_azalea_bush`, `potted_fern`, `potted_bamboo`')
r('big_plant', 'Большое растение в кадке', [(0, 0, 0, 'composter'), (0, 1, 0, 'oak_leaves[persistent=true]'), (0, 0, -1, '{w}_trapdoor[facing=north,open=true]')],
  'листва persistent=true не опадёт')
r('aquarium', 'Аквариум', [(x, y, 0, 'glass') for x in (-1, 0, 1) for y in (0, 1)] + [(0, 0, 1, 'sea_lantern')],
  'внутри вода и морская трава ставятся вручную (стекло в 1 слой спереди, вода за ним)')

# ---------- библиотека и кабинет ----------
r('reading_nook', 'Уголок для чтения', [(0, 0, 0, '{w}_stairs[facing=south]'), (1, 0, 0, 'lectern[facing=west,has_book=true]'),
    (-1, 0, 0, 'lantern[hanging=false]')], 'кафедра с книгой рядом с креслом')
r('globe', 'Глобус', [(0, 0, 0, '{w}_fence'), (0, 1, 0, 'light_blue_stained_glass')], 'для кабинета')
r('map_table', 'Стол картографа', [(0, 0, 0, 'cartography_table'), (1, 0, 0, 'lectern[facing=north,has_book=true]'),
    (0, 1, 0, 'candle[candles=1,lit=true]')], 'карты в рамках на стене ставятся вручную')
r('alchemy', 'Алхимический стол', [(0, 0, 0, '{w}_stairs[facing=north,half=top]'), (0, 1, 0, 'brewing_stand'),
    (1, 0, 0, 'cauldron'), (-1, 0, 0, 'barrel[facing=up]'), (-1, 1, 0, 'amethyst_cluster[facing=up]')], 'для мага')
r('crystal_ball', 'Хрустальный шар', [(0, 0, 0, 'polished_deepslate_wall'), (0, 1, 0, 'purple_stained_glass')], 'на подставке')

# ---------- ванная ----------
r('bathtub', 'Ванна', [(0, 0, 0, 'smooth_quartz_slab[type=bottom,waterlogged=true]'), (1, 0, 0, 'smooth_quartz_slab[type=bottom,waterlogged=true]'),
    (-1, 0, 0, 'smooth_quartz'), (2, 0, 0, 'smooth_quartz'), (0, 0, -1, 'smooth_quartz'), (1, 0, -1, 'smooth_quartz'),
    (0, 0, 1, 'smooth_quartz'), (1, 0, 1, 'smooth_quartz'), (2, 1, 0, 'smooth_quartz_slab[type=bottom]')],
  'плиты с водой внутри не растекаются; плита на торце как полочка')
r('toilet', 'Туалет', [(0, 0, 0, 'cauldron'), (0, 0, 1, 'quartz_stairs[facing=south,half=top]'), (0, 1, 1, 'stone_button[face=floor,facing=north]')],
  'шутка, но в модерне ожидают')
r('shower', 'Душ', [(0, 0, 0, 'smooth_quartz_slab[type=bottom]'), (0, 2, 0, 'iron_trapdoor[half=top,facing=north]'), (0, 2, 1, 'tripwire_hook[facing=north]')],
  'вода не ставится, иначе зальёт; лейка из люка')

# ---------- мастерские ----------
r('forge', 'Горн кузнеца', [(0, 0, 0, 'blast_furnace[facing=north,lit=true]'), (1, 0, 0, 'anvil[facing=west]'), (-1, 0, 0, 'grindstone[face=floor,facing=north]'),
    (0, 1, 0, 'bricks'), (0, 2, 0, 'bricks'), (-1, 1, 0, 'brick_stairs[facing=east,half=top]'), (1, 1, 0, 'brick_stairs[facing=west,half=top]'),
    (0, 0, -1, 'black_carpet')], 'сажа ковром перед горном')
r('tool_rack', 'Стойка инструментов', [(0, 0, 0, '{w}_fence'), (1, 0, 0, '{w}_fence'), (0, 1, 0, 'chain[axis=x]'), (1, 1, 0, 'tripwire_hook[facing=north]')],
  'инструменты в рамках (сущности) вешаются вручную')
r('weapon_rack', 'Оружейная стойка', [(0, 0, 0, '{w}_slab[type=top]'), (1, 0, 0, '{w}_slab[type=top]'), (0, 1, 0, 'lightning_rod[facing=up]'),
    (1, 1, 0, 'lightning_rod[facing=up]')], 'громоотводы как копья')
r('mill_stone', 'Жернов', [(0, 0, 0, 'grindstone[face=floor,facing=north]'), (0, 1, 0, 'smooth_stone_slab[type=bottom]')], 'для мельницы')
r('loom_corner', 'Ткацкий угол', [(0, 0, 0, 'loom[facing=north]'), (1, 0, 0, 'white_wool'), (1, 1, 0, '{c}_wool'), (-1, 0, 0, 'barrel[facing=up]')],
  'рулоны ткани из шерсти')
r('anvil_stand', 'Наковальня на пне', [(0, 0, 0, '{w}_log[axis=y]'), (0, 1, 0, 'chipped_anvil[facing=east]')], 'для старой кузни')

# ---------- таверна, рынок ----------
r('tavern_table', 'Стол таверны с лавками', [(0, 0, 0, '{w}_planks'), (1, 0, 0, '{w}_planks'), (0, 0, -1, '{w}_slab[type=bottom]'),
    (1, 0, -1, '{w}_slab[type=bottom]'), (0, 0, 1, '{w}_slab[type=bottom]'), (1, 0, 1, '{w}_slab[type=bottom]'),
    (0, 1, 0, 'candle[candles=2,lit=true]'), (1, 1, 0, 'flower_pot')], 'длинный стол, лавки с двух сторон')
r('keg_wall', 'Стена бочонков', [(x, y, 0, 'barrel[facing=north]') for x in (-1, 0, 1) for y in (0, 1)] +
  [(x, 2, 0, '{w}_slab[type=bottom]') for x in (-1, 0, 1)], 'бочки торцом в зал')
r('market_stall', 'Рыночный прилавок', [(-1, 0, 0, '{w}_fence'), (1, 0, 0, '{w}_fence'), (0, 0, 0, 'barrel[facing=up]'),
    (-1, 1, 0, '{w}_fence'), (1, 1, 0, '{w}_fence'), (-1, 2, 0, '{c}_wool'), (0, 2, 0, '{c}_wool'), (1, 2, 0, '{c}_wool'),
    (-1, 2, -1, '{w}_trapdoor[half=top,facing=north]'), (0, 2, -1, '{w}_trapdoor[half=top,facing=north]'), (1, 2, -1, '{w}_trapdoor[half=top,facing=north]'), (-1, 0, 1, 'barrel[facing=north]'), (1, 0, 1, 'hay_block')],
  'навес из шерсти с козырьком из люков; товары в бочках')
r('notice_board', 'Доска объявлений', [(0, 0, 0, '{w}_fence'), (2, 0, 0, '{w}_fence'), (0, 1, 0, '{w}_planks'), (1, 1, 0, '{w}_planks'),
    (2, 1, 0, '{w}_planks'), (1, 1, -1, '{w}_wall_sign[facing=north]'), (1, 2, 0, '{w}_slab[type=bottom]'), (0, 2, 0, '{w}_slab[type=bottom]'),
    (2, 2, 0, '{w}_slab[type=bottom]')], 'таблички на доске')
r('hanging_sign', 'Вывеска над дверью', [(0, 0, 0, '{w}_wall_hanging_sign[facing=east]')], 'висит на стене; текст через редактирование')

# ---------- улица ----------
r('street_lamp', 'Уличный фонарь', [(0, 0, 0, 'cobblestone_wall'), (0, 1, 0, '{w}_fence'), (0, 2, 0, '{w}_fence'), (0, 3, 0, '{w}_fence'),
    (0, 3, -1, '{w}_fence'), (0, 2, -1, 'lantern[hanging=true]')], 'кронштейн с подвесным фонарём')
r('lamp_post', 'Фонарный столб', [(0, 0, 0, '{s}_wall'), (0, 1, 0, '{s}_wall'), (0, 2, 0, '{s}_wall'), (0, 3, 0, 'lantern[hanging=false]')], 'вдоль дорог')
r('well', 'Колодец', [(x, 0, z, 'cobblestone') for x in (-1, 0, 1) for z in (-1, 0, 1) if (x, z) != (0, 0)] + [(0, 0, 0, 'water')] +
  [(x, 1, z, 'cobblestone_wall') for x, z in ((-1, -1), (1, -1), (-1, 1), (1, 1))] +
  [(x, 2, z, '{w}_fence') for x, z in ((-1, -1), (1, -1), (-1, 1), (1, 1))] +
  [(x, 3, z, '{w}_stairs[facing=south]') for x in (-1, 0, 1) for z in (-1,)] + [(x, 3, z, '{w}_stairs[facing=north]') for x in (-1, 0, 1) for z in (1,)] +
  [(x, 3, 0, '{w}_slab[type=bottom]') for x in (-1, 0, 1)] + [(0, 2, 0, 'chain[axis=y]'), (0, 1, 0, 'bucket_placeholder')],
  'вода источник в центре; ведро не блок, вместо него ничего')
r('bench_lamp', 'Скамья с фонарём', [(0, 0, 0, '{w}_stairs[facing=south]'), (1, 0, 0, '{w}_stairs[facing=south]'), (2, 0, 0, '{w}_fence'),
    (2, 1, 0, '{w}_fence'), (2, 2, 0, 'lantern[hanging=false]')], 'для парков')
r('flower_box', 'Цветочный ящик', [(0, 0, 0, '{w}_trapdoor[facing=north,open=true]'), (1, 0, 0, '{w}_trapdoor[facing=north,open=true]'),
    (0, 0, 1, 'rooted_dirt'), (1, 0, 1, 'rooted_dirt'), (0, 1, 1, 'red_tulip'), (1, 1, 1, 'azure_bluet')], 'под окном снаружи')
r('hay_cart', 'Телега с сеном', [(0, 0, 0, '{w}_slab[type=top]'), (1, 0, 0, '{w}_slab[type=top]'), (0, 1, 0, 'hay_block[axis=x]'),
    (1, 1, 0, 'hay_block[axis=x]'), (-1, 0, 0, '{w}_fence'), (0, 0, -1, 'spruce_trapdoor[facing=north,open=true]'),
    (1, 0, -1, 'spruce_trapdoor[facing=north,open=true]'), (0, 0, 1, 'spruce_trapdoor[facing=south,open=true]'), (1, 0, 1, 'spruce_trapdoor[facing=south,open=true]')],
  'люки по бокам как колёса')
r('mailbox', 'Почтовый ящик', [(0, 0, 0, '{w}_fence'), (0, 1, 0, 'barrel[facing=north]')], 'у калитки')
r('scarecrow', 'Пугало', [(0, 0, 0, '{w}_fence'), (0, 1, 0, '{w}_fence'), (-1, 1, 0, '{w}_fence'), (1, 1, 0, '{w}_fence'), (0, 2, 0, 'carved_pumpkin[facing=north]')],
  'для огорода')
r('training_dummy', 'Манекен для тренировки', [(0, 0, 0, '{w}_fence'), (0, 1, 0, 'hay_block'), (0, 2, 0, 'hay_block'), (-1, 1, 0, '{w}_fence'), (1, 1, 0, '{w}_fence')],
  'для казарм')
r('beehive_stand', 'Пасека', [(0, 0, 0, '{w}_slab[type=top]'), (0, 1, 0, 'beehive[facing=north]'), (1, 0, 0, '{w}_slab[type=top]'),
    (1, 1, 0, 'beehive[facing=north]'), (0, 0, -1, 'sunflower[half=lower]'), (0, 1, -1, 'sunflower[half=upper]')], 'подсолнух на земле перед ульями')
r('fountain', 'Фонтан', [(x, 0, z, 'stone_brick_slab[type=bottom]') for x in (-1, 0, 1) for z in (-1, 0, 1) if (x, z) != (0, 0)] +
  [(x, 0, z, 'stone_brick_wall') for x, z in ((-2, 0), (2, 0), (0, -2), (0, 2))] + [(0, 0, 0, 'stone_bricks'), (0, 1, 0, 'stone_brick_wall'),
  (0, 2, 0, 'water')], 'вода сверху стечёт в чашу; чашу ставь на твёрдое')
r('campfire_seat', 'Костёр с бревнами', [(0, 0, 0, 'campfire[lit=true]'), (0, 0, -2, '{w}_log[axis=x]'), (0, 0, 2, '{w}_log[axis=x]'),
    (-2, 0, 0, '{w}_log[axis=z]'), (2, 0, 0, '{w}_log[axis=z]')], 'для лагеря')
r('grave', 'Надгробие', [(0, 0, 0, 'stone_brick_wall'), (0, 1, 0, 'stone_button[face=floor,facing=north]'), (0, 0, 1, 'coarse_dirt'), (0, 0, 2, 'coarse_dirt')],
  'для кладбища, с цветами')

# ---------- 1.21: медь и туф ----------
r('copper_lamp', 'Медная лампа 1.21', [(0, 0, 0, 'waxed_copper_bulb[lit=true]'), (0, 1, 0, 'waxed_copper_grate')],
  'лампа горит без редстоуна, если lit=true при установке (переключается сигналом)')
r('vent', 'Вентиляция', [(0, 0, 0, 'waxed_copper_grate'), (1, 0, 0, 'waxed_exposed_copper_grate'), (0, -1, 0, 'waxed_copper_bulb[lit=true]')],
  'решётка пропускает свет: лампа под ней светит в комнату')
r('tuff_pedestal', 'Пьедестал из туфа', [(0, 0, 0, 'chiseled_tuff_bricks'), (0, 1, 0, 'polished_tuff_wall'), (0, 2, 0, 'heavy_core')],
  'для трофеев 1.21')
r('vault_display', 'Хранилище-витрина', [(0, 0, 0, 'polished_tuff'), (0, 1, 0, 'vault[facing=north]')], 'декоративно, работает только с ключом испытаний')
r('crafter_wall', 'Стена автокрафтеров', [(0, 0, 0, 'crafter[orientation=north_up]'), (1, 0, 0, 'crafter[orientation=north_up]'), (0, 1, 0, 'waxed_copper_grate'),
    (1, 1, 0, 'waxed_copper_grate')], 'для мастерских стимпанка')
r('copper_door_frame', 'Медная дверь в туфе', [(0, 0, 0, 'waxed_copper_door[facing=north,half=lower,hinge=left]'), (0, 1, 0, 'waxed_copper_door[facing=north,half=upper,hinge=left]'),
    (-1, 0, 0, 'polished_tuff'), (-1, 1, 0, 'polished_tuff'), (1, 0, 0, 'polished_tuff'), (1, 1, 0, 'polished_tuff'),
    (-1, 2, 0, 'tuff_brick_stairs[facing=east,half=top]'), (0, 2, 0, 'chiseled_tuff'), (1, 2, 0, 'tuff_brick_stairs[facing=west,half=top]')],
  'медная дверь открывается рукой (в отличие от железной)')

DEFAULTS = {'w': 'oak', 'c': 'red', 's': 'stone_brick'}

def resolve(block, **subs):
    d = dict(DEFAULTS); d.update({k: v for k, v in subs.items() if v})
    out = block.format(**d)
    # у бамбука и незерских деревьев нет *_log
    out = out.replace('bamboo_log', 'bamboo_block').replace('crimson_log', 'crimson_stem').replace('warped_log', 'warped_stem')
    return out

def cells(key, front='north', **subs):
    title, cl, note = R[key]
    k = ROT[front]
    out = []
    for dx, dy, dz, blk in cl:
        if blk == 'bucket_placeholder':
            continue
        rx, rz = rot_xy(dx, dz, k)
        out.append((rx, dy, rz, rot_state(norm(resolve(blk, **subs)), k)))
    return out

def place(b, key, x, y, z, front='north', wood=None, color=None, stone=None):
    # front: куда "смотрит" предмет (с какой стороны к нему подходят)
    for dx, dy, dz, s in cells(key, front, w=wood, c=color, s=stone):
        b.set(x + dx, y + dy, z + dz, s)

def md():
    out = ['# Мебель и декор: %d решений' % len(R), '',
           'Источник один: `scripts/furniture.py` (этот файл генерируется командой `python3 scripts/furniture.py --md`).',
           'Ставить кодом: `from furniture import place; place(b, "armchair", x, y, z, front="east", wood="spruce", color="green")`.',
           'Рецепт записан лицом на север: игрок подходит с севера, спинка и стенка с юга; `front` поворачивает всё вместе с состояниями.',
           'Подстановки: `{w}` дерево (по умолчанию oak), `{c}` цвет (red), `{s}` камень для ступеней и стен (stone_brick).',
           'Рамки, картины, стойки для брони это сущности: в файлы постройки не входят, их ставят руками.', '']
    for key, (title, cl, note) in R.items():
        out.append('## %s (`%s`)' % (title, key))
        if note:
            out.append(note)
        out.append('')
        for dx, dy, dz, blk in cl:
            if blk == 'bucket_placeholder':
                continue
            out.append('- (%d, %d, %d) `%s`' % (dx, dy, dz, blk))
        out.append('')
    return '\n'.join(out)

def check():
    from validate import check_state
    errs, warns = [], []
    n = 0
    for key in R:
        for front in DIRS4:
            for wood in ('oak', 'spruce', 'dark_oak', 'cherry', 'bamboo', 'crimson'):
                for dx, dy, dz, s in cells(key, front, w=wood, c='light_blue', s='deepslate_brick'):
                    n += 1
                    e = []
                    check_state(s, 'vanilla', e, warns)
                    errs += ['%s/%s/%s: %s' % (key, front, wood, x) for x in e]
    # физика: каждый рецепт в комнате (пол, стена за спиной вплотную, потолок на высоте 4)
    from mcb import Build
    import validate
    for key in R:
        b = Build('t')
        cl = cells(key, 'north', w='oak', c='red', s='stone_brick')
        bz = max(dz for _, _, dz, _ in cl) + 1
        top = max(4, max(dy for _, dy, _, _ in cl) + 1)
        b.fill(-4, -1, -4, 4, -1, bz, 'grass_block')
        b.fill(-4, 0, bz, 4, top, bz, 'stone')
        b.fill(-4, top, -4, 4, top, bz, 'stone')
        for dx, dy, dz, st in cl:
            b.set(dx, dy, dz, st)
        e, w, i = [], [], []
        validate.physics(b, e, w, i)
        errs += ['%s (физика): %s' % (key, x) for x in e]
    print('рецептов %d, проверено состояний %d, ошибок %d' % (len(R), n, len(errs)))
    for e in sorted(set(errs))[:40]:
        print(' ', e)
    return not errs

if __name__ == '__main__':
    if '--md' in sys.argv:
        print(md())
    elif '--check' in sys.argv:
        sys.exit(0 if check() else 1)
    else:
        print('\n'.join('%-18s %s' % (k, v[0]) for k, v in R.items()))
