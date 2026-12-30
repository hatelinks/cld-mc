# Библиотека ловушек для прохода к пещерному памятнику: каждая ловушка это кусок галереи 13x13 с механизмом в стенах.
# Вид ловушки = спуск (чем игрок её запускает) x механизм (что происходит). Спуск всегда стоит на z=4 и подаёт
# сигнал в шину под полом (y=2, z=4), шина ведёт к двум башням из факелов в стенах (x=1 и x=11), а механизм
# берёт сигнал с башни: на y=5 и y=9 сигнал есть при срабатывании, на y=3 и y=7 наоборот, он есть в покое.
# Координаты куска: x 0..12 (стены 0..4 и 8..12, проход 5..7), y -4..11 (пол y=3, потолок y=8), z 0..12 (игрок идёт по +z).
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'scripts'))
from nbtlib import Byte
from mcb import parse_state, state_str

STYLES = {
    'north': {'wall': 'deepslate_bricks', 'wall2': 'cracked_deepslate_bricks', 'accent': 'polished_deepslate',
              'floor': 'deepslate_tiles', 'line': 'polished_blackstone', 'ceil': 'deepslate_bricks',
              'stair': 'deepslate_brick_stairs', 'slab': 'deepslate_brick_slab', 'pillar': 'chiseled_deepslate',
              'loose': 'gravel', 'light': 'soul_lantern', 'plate': 'polished_blackstone_pressure_plate'},
    'middle': {'wall': 'stone_bricks', 'wall2': 'mossy_stone_bricks', 'accent': 'polished_andesite',
               'floor': 'stone_bricks', 'line': 'polished_andesite', 'ceil': 'stone_bricks',
               'stair': 'stone_brick_stairs', 'slab': 'stone_brick_slab', 'pillar': 'chiseled_stone_bricks',
               'loose': 'gravel', 'light': 'lantern', 'plate': 'stone_pressure_plate'},
    'desert': {'wall': 'cut_sandstone', 'wall2': 'sandstone', 'accent': 'smooth_sandstone',
               'floor': 'smooth_sandstone', 'line': 'cut_red_sandstone', 'ceil': 'cut_sandstone',
               'stair': 'sandstone_stairs', 'slab': 'sandstone_slab', 'pillar': 'chiseled_sandstone',
               'loose': 'sand', 'light': 'lantern', 'plate': 'stone_pressure_plate'},
}
OPP = {'east': 'west', 'west': 'east', 'north': 'south', 'south': 'north', 'up': 'down', 'down': 'up'}
ZT = 4                      # где стоит спуск
ZONE = range(5, 9)          # где срабатывает механизм

class Mod:
    # кусок галереи в постройке b со сдвигом (ox, oy, oz); side 'L' или 'R' зеркалит x для механизмов стен
    def __init__(self, b, ox, oy, oz, nation):
        self.b, self.o, self.st = b, (ox, oy, oz), STYLES[nation]
        self.nation = nation

    def p(self, x, y, z):
        return (self.o[0] + x, self.o[1] + y, self.o[2] + z)

    def s(self, x, y, z, blk, nbt=None, **pr):
        self.b.set(*self.p(x, y, z), blk, nbt=nbt, **pr)

    def get(self, x, y, z):
        return self.b.blocks.get(self.p(x, y, z))

    # ---------- коробка галереи ----------
    def shell(self, pit_floor=-4):
        st = self.st
        for x in range(13):
            for y in range(pit_floor, 12):
                for z in range(13):
                    blk = st['wall2'] if (x * 7 + y * 3 + z * 5) % 11 == 0 else st['wall']
                    self.s(x, y, z, blk)
        for x in range(5, 8):
            for z in range(13):
                for y in range(4, 8):
                    self.s(x, y, z, 'air')
                self.s(x, 3, z, st['line'] if x == 6 and z % 2 == 0 else st['floor'])
                self.s(x, 8, z, st['ceil'])
        # рёбра свода на концах куска и в середине: столбы и консоли
        for z in (0, 12):
            for y in range(4, 8):
                self.s(4, y, z, st['pillar'] if y in (4, 7) else st['accent'])
                self.s(8, y, z, st['pillar'] if y in (4, 7) else st['accent'])
            self.s(5, 7, z, st['stair'], facing='west', half='top')
            self.s(7, 7, z, st['stair'], facing='east', half='top')
        # фонарь под сводом у начала куска
        self.s(6, 7, 0, st['light'], hanging='true')
        self.s(6, 7, 11, st['light'], hanging='true')

    # ---------- проводка ----------
    def dust(self, x, y, z):
        self.s(x, y, z, 'redstone_wire')

    def tower(self, side):
        # башня факелов: основание (1,2,4) получает сигнал шины
        X = 1 if side == 'L' else 11
        for y, lit in ((3, True), (5, False), (7, True), (9, False)):
            self.s(X, y - 1, ZT, self.st['wall'])
            self.s(X, y, ZT, 'redstone_torch', lit='true' if lit else 'false')
        self.s(X, 10, ZT, self.st['wall'])

    def bus(self, rep=True):
        # шина под полом от центра к обеим башням; повторители у центра усиливают слабый сигнал (плиты с весом, скалк)
        for x in range(2, 11):
            self.dust(x, 2, ZT)
        if rep:
            self.s(5, 2, ZT, 'repeater', facing='east', delay='1')
            self.s(7, 2, ZT, 'repeater', facing='west', delay='1')

def mx(side, x):
    return x if side == 'L' else 12 - x

def mf(side, f):
    return f if side == 'L' or f not in ('east', 'west') else OPP[f]

# ---------- спуски ----------
def trig_plate(m, kind):
    m.bus()
    m.s(6, 4, ZT, kind)

def trig_button(m):
    m.bus()
    m.s(6, 4, ZT, 'stone_button' if m.nation != 'desert' else 'birch_button', face='floor', facing='north')

def trig_lever(m):
    m.bus()
    m.s(6, 4, ZT, 'lever', face='floor', facing='north')

def trig_sculk(m):
    m.bus()
    m.s(6, 3, ZT, 'sculk_sensor')

def trig_chest(m):
    # приманка: сундук-ловушка в нише стены, сигнал входит в шину сбоку, поэтому без повторителей
    m.bus(rep=False)
    m.s(4, 4, ZT, 'trapped_chest', facing='east', nbt={'id': 'minecraft:trapped_chest', 'LootTable': 'mmb:chests/monument_supplies'})
    m.s(4, 5, ZT, m.st['stair'], facing='east', half='top')

def trig_tripwire(m):
    for side in 'LR':
        m.s(mx(side, 4), 4, ZT, 'tripwire_hook', facing=mf(side, 'east'), attached='true')
        m.s(mx(side, 3), 3, ZT, 'redstone_wire')
        m.s(mx(side, 2), 3, ZT, 'air')
        m.s(mx(side, 2), 2, ZT, 'redstone_wire')
    for x in range(5, 8):
        m.s(x, 4, ZT, 'tripwire', attached='true', east='true', west='true')

TRIGGERS = {
    'plate': ('Нажимная плита', lambda m: trig_plate(m, m.st['plate'])),
    'wood_plate': ('Деревянная плита (срабатывает и от брошенного предмета)', lambda m: trig_plate(m, 'spruce_pressure_plate' if m.nation == 'north' else 'oak_pressure_plate')),
    'gold_plate': ('Золотая плита у порога', lambda m: trig_plate(m, 'light_weighted_pressure_plate')),
    'iron_plate': ('Тяжёлая плита', lambda m: trig_plate(m, 'heavy_weighted_pressure_plate')),
    'button': ('Кнопка на полу', trig_button),
    'lever': ('Рычаг на полу', trig_lever),
    'sculk': ('Калибровщик шагов (скалк)', trig_sculk),
    'chest': ('Сундук-приманка', trig_chest),
    'tripwire': ('Растяжка', trig_tripwire),
}

# ---------- механизмы ----------
def item(id_, count=1, potion=None):
    it = {'id': id_ if ':' in id_ else 'minecraft:' + id_, 'count': count}
    if potion:
        it['components'] = {'minecraft:potion_contents': {'potion': 'minecraft:' + potion}}
    return it

def dispenser_nbt(items):
    return {'id': 'minecraft:dispenser', 'Items': [dict(it, Slot=Byte(i)) for i, it in enumerate(items)]}

def side_dispensers(m, items):
    # стрелометы в обеих стенах на высоте головы, питание от y=5 башни
    for side in 'LR':
        for z in range(3, 10):
            m.dust(mx(side, 2), 5, z)
        for z in (3, 5, 7, 9):
            m.s(mx(side, 3), 5, z, 'repeater', facing=mf(side, 'west'), delay='1')
            m.s(mx(side, 4), 5, z, 'dispenser', facing=mf(side, 'east'), nbt=dispenser_nbt(items))

def ceiling_dispensers(m, items, cells=None):
    # раздатчики в потолке смотрят вниз, сверху на них провод от y=9 левой башни
    for x in range(2, 8):
        m.dust(x, 9, ZT)
    cells = cells or [(x, z) for x in (5, 6, 7) for z in ZONE]
    for x in (5, 6, 7):
        for z in ZONE:
            m.dust(x, 9, z)
    for x, z in cells:
        m.s(x, 8, z, 'dispenser', facing='down', nbt=dispenser_nbt(items))

PIT = (7, 8)               # ряды ямы

def pit(m, bottom):
    # пол из железных люков над ямой; люк открывается, когда рядом блок под током. Ток дают факелы под
    # стенами (крайние люки) и под плитами пола до и после ямы (средние люки). Факелы гаснут в покое:
    # их опоры питает сеть от факела y=3 башни, а при срабатывании этот факел гаснет, опоры остаются без тока
    st = m.st
    for x in range(5, 8):
        for z in PIT:
            for y in range(-3, 3):
                m.s(x, y, z, 'air')
            m.s(x, 3, z, 'iron_trapdoor', half='top', facing='north', open='false', powered='false')
    bottom(m)
    for side in 'LR':
        X = lambda x: mx(side, x)
        for z in PIT:
            m.s(X(4), 2, z, 'redstone_torch', lit='false')
            m.s(X(3), 1, z, 'repeater', facing=mf(side, 'west'), delay='1')
        for z in range(6, 10):
            m.dust(X(2), 1, z)
        for z in (6, 9):
            # у опоры крайнего факела не провод, а повторитель: иначе опора под током питает сеть сама и держит люки закрытыми
            m.dust(X(3), 1, z)
            m.s(X(4), 1, z, 'repeater', facing=mf(side, 'west'), delay='1')
            m.s(X(5), 1, z, 'repeater', facing=mf(side, 'west'), delay='1')
        # от факела башни y=3 (горит в покое) вниз к сети опор
        m.dust(X(1), 3, 5); m.s(X(1), 3, 6, 'air')
        m.dust(X(1), 2, 6); m.s(X(2), 2, 6, 'air')
    for z in (6, 9):
        m.s(6, 2, z, 'redstone_torch', lit='false')

def pit_spikes(m):
    for x in range(5, 8):
        for z in PIT:
            m.s(x, -3, z, 'pointed_dripstone', vertical_direction='up', thickness='tip')
            m.s(x, -4, z, 'dripstone_block')

def pit_lava(m):
    for x in range(5, 8):
        for z in PIT:
            m.s(x, -3, z, 'lava'); m.s(x, -2, z, 'lava')

def pit_magma(m):
    for x in range(5, 8):
        for z in PIT:
            m.s(x, -4, z, 'magma_block')
            m.s(x, -3, z, 'cobweb' if (x + z) % 2 else 'air')

def pit_snow(m):
    for x in range(5, 8):
        for z in PIT:
            for y in (-3, -2, -1):
                m.s(x, y, z, 'powder_snow')

def pit_bamboo(m):
    # колья Supplementaries; без мода на дне пусто, остаётся падение
    for x in range(5, 8):
        for z in PIT:
            m.s(x, -4, z, m.st['wall'])
            m.s(x, -3, z, 'supplementaries:bamboo_spikes', facing='north', tipped='false')

def pit_cactus(m):
    for x in range(5, 8):
        for z in PIT:
            m.s(x, -4, z, 'sand')
            if (x + z) % 2 == 0:
                m.s(x, -3, z, 'cactus'); m.s(x, -2, z, 'cactus')

def falling(m, load):
    # потолок над зоной: крайние ряды держат липкие поршни из стен, средний ряд держится на кнопках сбоку.
    # в покое поршни выдвинуты (их питает факел y=7 башни), при срабатывании втягивают крайние блоки потолка,
    # кнопки отваливаются, груз падает по всей ширине
    st = m.st
    for side in 'LR':
        for z in ZONE:
            # поршень ставится втянутым: провод в шаблоне без тока, игра включит его при постановке
            m.s(mx(side, 3), 8, z, 'sticky_piston', facing=mf(side, 'east'), extended='false')
            m.s(mx(side, 4), 8, z, 'air')
            # провод на стене за поршнем: поршень с выдвинутой головой не держит провод на себе
            m.dust(mx(side, 2), 9, z)
        m.dust(mx(side, 1), 7, 5); m.s(mx(side, 1), 8, 5, 'air')
        m.dust(mx(side, 1), 8, 6); m.s(mx(side, 1), 9, 6, 'air')
        m.dust(mx(side, 1), 9, 7)
    for z in ZONE:
        m.s(6, 8, z, 'stone_button', face='wall', facing='east')
    load(m)

def load_anvil(m):
    for x in range(5, 8):
        for z in ZONE:
            m.s(x, 9, z, 'anvil', facing='north')

def load_sand(m):
    for x in range(5, 8):
        for z in ZONE:
            m.s(x, 9, z, m.st['loose']); m.s(x, 10, z, m.st['loose'])

def load_stalactites(m):
    # сталактиты висят на крайних рядах, над средним лежит щебень
    for z in ZONE:
        for x in (5, 7):
            m.s(x, 7, z, 'pointed_dripstone', vertical_direction='down', thickness='tip')
        m.s(6, 9, z, m.st['loose'])

def command(m, cmd):
    # командный блок у сигнального факела y=5 левой башни (в мире нужен enable-command-block=true на сервере)
    m.s(2, 5, ZT, 'command_block', facing='east', nbt={'id': 'minecraft:command_block', 'Command': cmd, 'auto': Byte(0), 'TrackOutput': Byte(0)})

ARROWS = [item('arrow', 64)]
P = [
    ('arrows', 'Стрелы из стен', lambda m: side_dispensers(m, ARROWS)),
    ('poison', 'Отравленные стрелы', lambda m: side_dispensers(m, [item('tipped_arrow', 64, 'poison')])),
    ('slow', 'Стрелы замедления', lambda m: side_dispensers(m, [item('tipped_arrow', 64, 'slowness')])),
    ('weak', 'Стрелы слабости', lambda m: side_dispensers(m, [item('tipped_arrow', 64, 'weakness')])),
    ('harm', 'Стрелы урона', lambda m: side_dispensers(m, [item('tipped_arrow', 64, 'harming')])),
    ('spectral', 'Светящиеся стрелы', lambda m: side_dispensers(m, [item('spectral_arrow', 64)])),
    ('fire', 'Огненные шары из стен', lambda m: side_dispensers(m, [item('fire_charge', 64)])),
    ('splash_harm', 'Зелья урона из стен', lambda m: side_dispensers(m, [item('splash_potion', 1, 'harming')] * 9)),
    ('splash_poison', 'Ядовитые зелья из стен', lambda m: side_dispensers(m, [item('splash_potion', 1, 'poison')] * 9)),
    ('lingering', 'Облако замедления', lambda m: side_dispensers(m, [item('lingering_potion', 1, 'slowness')] * 9)),
    ('lava_rain', 'Лава с потолка', lambda m: ceiling_dispensers(m, [item('lava_bucket')], [(5, 6), (7, 7)])),
    ('flood', 'Потоп с потолка', lambda m: ceiling_dispensers(m, [item('water_bucket')], [(6, 5), (6, 8)])),
    ('arrow_rain', 'Ливень стрел с потолка', lambda m: ceiling_dispensers(m, ARROWS)),
    ('fire_rain', 'Огонь с потолка', lambda m: ceiling_dispensers(m, [item('fire_charge', 64)], [(5, 5), (7, 6), (5, 7), (7, 8)])),
    ('pit_spikes', 'Яма с острым капельником', lambda m: pit(m, pit_spikes)),
    ('pit_lava', 'Яма с лавой', lambda m: pit(m, pit_lava)),
    ('pit_magma', 'Яма с магмой и паутиной', lambda m: pit(m, pit_magma)),
    ('pit_snow', 'Яма с рыхлым снегом', lambda m: pit(m, pit_snow)),
    ('pit_cactus', 'Яма с кактусами', lambda m: pit(m, pit_cactus)),
    ('anvils', 'Наковальни с потолка', lambda m: falling(m, load_anvil)),
    ('burial', 'Обвал песка', lambda m: falling(m, load_sand)),
    ('stalactites', 'Падающие сталактиты', lambda m: falling(m, load_stalactites)),
    ('darkness', 'Тьма и замедление', lambda m: command(m, 'effect give @a[distance=..14] minecraft:darkness 12 0')),
    ('levitation', 'Подброс к потолку', lambda m: command(m, 'effect give @a[distance=..10] minecraft:levitation 2 3')),
    ('ambush', 'Засада мертвецов', lambda m: command(m, 'execute at @p[distance=..12] run summon minecraft:husk ~ ~ ~')),
    ('fatigue', 'Усталость и голод', lambda m: command(m, 'effect give @a[distance=..14] minecraft:hunger 20 2')),    ('bombs', 'Бомбы из стен (Supplementaries)', lambda m: side_dispensers(m, [item('supplementaries:bomb', 16)])),
    ('pit_bamboo', 'Яма с бамбуковыми кольями (Supplementaries)', lambda m: pit(m, pit_bamboo)),
]
PAYLOADS = {k: (n, f) for k, n, f in P}

# сложность механизма: 1 пугает, 2 ранит, 3 убивает неосторожного. В галерее идут по возрастанию
TIER = {'arrows': 1, 'slow': 1, 'weak': 1, 'spectral': 1, 'pit_snow': 1, 'flood': 1, 'fatigue': 1, 'darkness': 1,
        'poison': 2, 'fire': 2, 'splash_poison': 2, 'lingering': 2, 'pit_cactus': 2, 'pit_magma': 2, 'burial': 2,
        'levitation': 2, 'arrow_rain': 2, 'ambush': 2, 'pit_bamboo': 2, 'bombs': 2,
        'harm': 3, 'splash_harm': 3, 'lava_rain': 3, 'fire_rain': 3, 'pit_lava': 3, 'pit_spikes': 3, 'anvils': 3,
        'stalactites': 3,
        'drills': 1, 'path': 2, 'levers_l': 2, 'levers_r': 2, 'weights': 3}

# подсказка у начала куска: четыре строки таблички, русский текст и английский
HINTS = {
    'arrows': (('Стены смотрят', 'сотней глаз.', 'Не буди их', 'шагом.'), ('The walls watch', 'with many eyes.', 'Do not wake', 'them.')),
    'poison': (('Змеи спят', 'в камне стен.', 'Их жало', 'летит далеко.'), ('Snakes sleep', 'in the walls.', 'Their sting', 'flies far.')),
    'slow': (('Кто спешит,', 'тот увязнет.', 'Смотри', 'под ноги.'), ('Who hurries', 'gets stuck.', 'Watch', 'your feet.')),
    'weak': (('Сильный войдёт,', 'слабый выйдет.', 'Порог', 'не трогай.'), ('The strong go in,', 'the weak leave.', 'Mind the', 'threshold.')),
    'harm': (('Здесь стены', 'бьют насмерть.', 'Один шаг', 'мимо черты.'), ('These walls', 'kill.', 'One step', 'past the line.')),
    'spectral': (('Тебя увидят', 'сквозь камень.', 'Не наступай', 'на свет.'), ('You will be seen', 'through stone.', 'Do not step', 'on the mark.')),
    'fire': (('Огонь живёт', 'в стенах.', 'Не зови', 'его.'), ('Fire lives', 'in the walls.', 'Do not', 'call it.')),
    'splash_harm': (('Склянки бьются', 'больно.', 'Обойди', 'метку.'), ('Flasks break', 'and hurt.', 'Go around', 'the mark.')),
    'splash_poison': (('Зелёный дым', 'не лечит.', 'Обойди', 'метку.'), ('Green smoke', 'does not heal.', 'Go around', 'the mark.')),
    'lingering': (('Туман держит', 'за ноги.', 'Пережди', 'у входа.'), ('The mist holds', 'your legs.', 'Wait at', 'the door.')),
    'lava_rain': (('Потолок плачет', 'огнём.', 'Беги', 'не глядя.'), ('The ceiling', 'weeps fire.', 'Run and', 'do not look.')),
    'flood': (('Вода придёт', 'сверху.', 'Держись', 'стены.'), ('Water comes', 'from above.', 'Keep to', 'the wall.')),
    'arrow_rain': (('Дождь здесь', 'железный.', 'Щит над', 'головой.'), ('The rain here', 'is iron.', 'Shield over', 'your head.')),
    'fire_rain': (('Небо в камне', 'горит.', 'Щит над', 'головой.'), ('The stone sky', 'burns.', 'Shield over', 'your head.')),
    'pit_spikes': (('Пол лжёт.', 'Под железом', 'каменные', 'зубы.'), ('The floor lies.', 'Stone teeth', 'under', 'the iron.')),
    'pit_lava': (('Пол лжёт.', 'Под железом', 'красное', 'озеро.'), ('The floor lies.', 'A red lake', 'under', 'the iron.')),
    'pit_magma': (('Пол лжёт.', 'Под железом', 'жар', 'и паутина.'), ('The floor lies.', 'Heat and webs', 'under', 'the iron.')),
    'pit_snow': (('Пол лжёт.', 'Под железом', 'белая', 'могила.'), ('The floor lies.', 'A white grave', 'under', 'the iron.')),
    'pit_cactus': (('Пол лжёт.', 'Под железом', 'колючий', 'сад.'), ('The floor lies.', 'A thorn garden', 'under', 'the iron.')),
    'pit_bamboo': (('Пол лжёт.', 'Под железом', 'острые', 'колья.'), ('The floor lies.', 'Sharp stakes', 'under', 'the iron.')),
    'anvils': (('Кузнец забыл', 'наковальни', 'на потолке.', 'Не стой.'), ('The smith left', 'his anvils', 'on the ceiling.', 'Keep moving.')),
    'burial': (('Свод держится', 'на слове.', 'Молчи', 'и беги.'), ('The vault holds', 'on a word.', 'Be quiet', 'and run.')),
    'stalactites': (('Каменные зубы', 'над головой.', 'Беги', 'по краю.'), ('Stone teeth', 'overhead.', 'Run along', 'the edge.')),
    'darkness': (('Дальше свет', 'гаснет.', 'Считай', 'шаги.'), ('The light dies', 'ahead.', 'Count', 'your steps.')),
    'levitation': (('Земля здесь', 'не держит.', 'Пригни', 'голову.'), ('The ground here', 'lets go.', 'Mind', 'your head.')),
    'ambush': (('Мёртвые', 'ждут гостей.', 'Меч', 'наготове.'), ('The dead wait', 'for guests.', 'Sword', 'ready.')),
    'fatigue': (('Этот зал', 'ест силы.', 'Поешь', 'заранее.'), ('This hall', 'eats strength.', 'Eat', 'beforehand.')),
    'bombs': (('Порох в стенах', 'сухой.', 'Щит перед', 'собой.'), ('The powder is', 'dry in the walls.', 'Shield in', 'front.')),
    'drills': (('Камень грызут', 'железные зубы.', 'Прыгай', 'через них.'), ('Iron teeth', 'chew the stone.', 'Jump', 'over them.')),
    'path': (('Ступай только', 'по тёмному', 'камню.', ''), ('Step only', 'on the dark', 'stone.', '')),
    'levers_l': (('Правда слева,', 'у самой двери.', 'Остальные', 'лгут.'), ('Truth is left,', 'by the door.', 'The others', 'lie.')),
    'levers_r': (('Правда справа,', 'у самой двери.', 'Остальные', 'лгут.'), ('Truth is right,', 'by the door.', 'The others', 'lie.')),
    'weights': (('Плита ждёт', 'тебя и шесть', 'разных вещей', 'на ней.'), ('The plate wants', 'you and six', 'different things', 'on it.')),
}
SIGN = {'north': 'spruce_wall_sign', 'middle': 'oak_wall_sign', 'desert': 'birch_wall_sign'}

def hint(m, key):
    # табличка на левой стене у входа в кусок; текст через ключи перевода мода, запасной английский
    import json
    ru, en = HINTS[key]
    msgs = [json.dumps({'translate': 'cld_kingdoms.trap.%s.%d' % (key, i), 'fallback': en[i]}, ensure_ascii=False) if en[i] else '""' for i in range(4)]
    text = lambda mm: {'messages': mm, 'color': 'black', 'has_glowing_text': Byte(0)}
    m.s(5, 5, 1, SIGN[m.nation], facing='east', nbt={'id': 'minecraft:sign', 'is_waxed': Byte(1), 'front_text': text(msgs), 'back_text': text(['""'] * 4)})

def build(b, ox, oy, oz, nation, trigger, payload):
    m = Mod(b, ox, oy, oz, nation)
    m.shell()
    m.tower('L'); m.tower('R')
    TRIGGERS[trigger][1](m)
    PAYLOADS[payload][1](m)
    hint(m, payload)
    return m

# ---------- головоломки и постоянные механизмы: без спуска ----------
def door_wall(m, z=9):
    # стена поперёк прохода с железной дверью посередине
    st = m.st
    for x in range(5, 8):
        for y in range(4, 8):
            m.s(x, y, z, st['accent'] if y in (4, 7) else st['wall'])
    m.s(6, 4, z, 'iron_door', half='lower', facing='south', hinge='left', open='false', powered='false')
    m.s(6, 5, z, 'iron_door', half='upper', facing='south', hinge='left', open='false', powered='false')
    m.s(6, 6, z, st['pillar'])

def puzzle_weights(m):
    # лёгкая весовая плита считает сущности: игрок и шесть разных предметов дают силу 7, провод до двери длиной 6.
    # плита не у самой двери: рядом с дверью она открыла бы её любым весом
    m.shell(pit_floor=0)
    door_wall(m)
    m.s(6, 3, 7, m.st['line'])
    m.s(6, 4, 7, 'light_weighted_pressure_plate')
    for x in (6, 5, 4):
        m.dust(x, 2, 7)
    m.s(4, 3, 7, 'air')
    for z in (7, 8, 9):
        m.dust(3, 3, z)
        m.s(3, 4, z, 'air')
    m.dust(4, 4, 9)
    m.s(4, 5, 9, m.st['wall'])
    # полки с мелочью для веса
    m.s(5, 4, 3, 'barrel', facing='east', nbt={'id': 'minecraft:barrel', 'LootTable': 'mmb:chests/monument_supplies'})
    hint(m, 'weights')
    return m

def puzzle_levers(m, right):
    # четыре рычага на стенах: верный у двери открывает её, под остальными стреляют раздатчики
    m.shell(pit_floor=0)
    door_wall(m)
    good = 'R' if right else 'L'
    for side in 'LR':
        for z in (5, 7):
            m.s(mx(side, 5), 5, z, 'lever', face='wall', facing=mf(side, 'east'), powered='false')
            ok = side == good and z == 7
            items = [] if ok else [item('tipped_arrow', 16, 'poison')]
            m.s(mx(side, 4), 4, z, 'dispenser', facing=mf(side, 'east'), nbt=dispenser_nbt(items))
    for z in (7, 8, 9):
        m.dust(mx(good, 3), 5, z)
        m.s(mx(good, 3), 6, z, m.st['wall'])
    m.dust(mx(good, 4), 5, 9)
    hint(m, 'levers_r' if right else 'levers_l')
    return m

PATHS = ((5, 5, 6, 6, 7), (7, 7, 6, 6, 5), (6, 5, 5, 6, 6), (6, 7, 7, 6, 6), (5, 6, 6, 7, 7), (7, 6, 6, 5, 5))

def puzzle_path(m, n):
    # поле плит: тёмный камень под плитой безопасен, остальные будят стрелы из стен
    m.shell()
    m.tower('L'); m.tower('R')
    m.bus()
    side_dispensers(m, ARROWS)
    path = PATHS[n % len(PATHS)]
    safe = set()
    for i, z in enumerate(range(5, 10)):
        safe.add((path[i], z))
        if i and path[i] != path[i - 1]:
            safe.add((path[i - 1], z))
    for z in range(5, 10):
        for x in (4, 8):
            m.dust(x, 2, z)
        for x in range(5, 8):
            m.s(x, 4, z, m.st['plate'])
            if (x, z) in safe:
                m.s(x, 3, z, m.st['line'])
            else:
                m.s(x, 3, z, m.st['floor'])
                m.dust(x, 2, z)
    hint(m, 'path')
    return m

def drills(m):
    # свёрла Create в полу крутит водяное колесо за стеной; без мода в полу два ряда ям по колено
    m.shell(pit_floor=0)
    for x in range(5, 8):
        m.s(x, 2, 6, 'create:gearbox', axis='z')
        m.s(x, 1, 6, 'create:gearbox', axis='x')
        m.s(x, 1, 7, 'create:gearbox', axis='x')
        m.s(x, 2, 7, 'create:shaft', axis='y')
        for z in (6, 7):
            m.s(x, 3, z, 'create:mechanical_drill', facing='up')
    m.s(4, 2, 6, 'create:shaft', axis='x')
    m.s(3, 2, 6, 'create:shaft', axis='x')
    m.s(2, 2, 6, 'create:water_wheel', facing='east')
    # жёлоб: источник выше и севернее колеса, поток идёт над колесом и падает в колодец
    m.s(2, 3, 5, 'water')
    m.s(2, 3, 6, 'air')
    for y in range(1, 4):
        m.s(2, y, 7, 'air')
    hint(m, 'drills')
    return m

SPECIAL = {
    'weights': ('Весовая плита и дверь', puzzle_weights),
    'levers_l': ('Четыре рычага, верный слева', lambda m: puzzle_levers(m, False)),
    'levers_r': ('Четыре рычага, верный справа', lambda m: puzzle_levers(m, True)),
    'path': ('Поле плит с безопасной тропой', lambda m: puzzle_path(m, m.o[2])),
    'drills': ('Свёрла в полу (Create)', drills),
}

def special(b, ox, oy, oz, nation, key):
    m = Mod(b, ox, oy, oz, nation)
    return SPECIAL[key][1](m)

def plain(b, ox, oy, oz, nation):
    m = Mod(b, ox, oy, oz, nation)
    m.shell(pit_floor=0)
    return m

def all_kinds():
    return [(t, p) for t in TRIGGERS for p in PAYLOADS]

# ---------- провод: форма и сила в покое ----------
HOR = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
SOURCES = ('redstone_torch', 'lever', 'button', 'redstone_block', 'tripwire_hook', 'pressure_plate', 'trapped_chest',
           'sculk_sensor', 'observer', 'daylight_detector', 'target', 'comparator', 'repeater', 'command_block')

def _n(b, p):
    s = b.blocks.get(p)
    return parse_state(s)[0].split(':')[-1] if s else 'air'

def wire_shapes(b):
    import shapes
    wires = [p for p, s in b.blocks.items() if parse_state(s)[0] == 'minecraft:redstone_wire']
    def solid(p):
        s = b.blocks.get(p)
        return s is not None and shapes.is_full(parse_state(s)[0])
    def connects(p, d):
        dx, dz = HOR[d]
        q = (p[0] + dx, p[1], p[2] + dz)
        n, pr = parse_state(b.blocks.get(q, 'minecraft:air'))
        n = n.split(':')[-1]
        if n == 'redstone_wire':
            return 'side'
        if n in ('repeater',):
            f = pr.get('facing')
            return 'side' if f in (d, OPP[d]) else None
        if n == 'observer':
            return 'side' if pr.get('facing') == d else None
        if any(k in n for k in SOURCES) and n not in ('command_block',):
            return 'side'
        up = (q[0], q[1] + 1, q[2])
        if _n(b, up) == 'redstone_wire' and not solid((p[0], p[1] + 1, p[2])):
            return 'up'
        dn = (q[0], q[1] - 1, q[2])
        if _n(b, dn) == 'redstone_wire' and not solid(q):
            return 'side'
        return None
    for p in wires:
        c = {d: connects(p, d) for d in HOR}
        on = [d for d in HOR if c[d]]
        if len(on) == 1:
            c[OPP[on[0]]] = 'side'
        pr = {d: (c[d] or 'none') for d in HOR}
        pr['power'] = '0'
        b.blocks[p] = state_str('minecraft:redstone_wire', pr)
    # силу провода считает игра при постановке: в шаблоне 0, тогда провод сам обновит поршни и опоры
