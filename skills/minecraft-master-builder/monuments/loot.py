# Таблицы добычи памятников: редкие вещи своего народа, общая казна и редкий шанс на добычу ванильных структур.
# Только ванильные предметы: таблица с предметом чужого мода без этого мода не читается целиком.
import json

def name(text, color='gold'):
    return {'function': 'minecraft:set_name', 'target': 'item_name',
            'name': {'text': text, 'italic': False, 'color': color}}

def lore(text):
    return {'function': 'minecraft:set_lore', 'mode': 'append',
            'lore': [{'text': text, 'italic': True, 'color': 'gray'}]}

def count(a, b):
    return {'function': 'minecraft:set_count', 'count': {'min': a, 'max': b}}

def ench(levels):
    return {'function': 'minecraft:enchant_with_levels', 'levels': levels}

def dye(rgb):
    return {'function': 'minecraft:set_components', 'components': {'minecraft:dyed_color': {'rgb': rgb}}}

def item(it, w, *fn):
    e = {'type': 'minecraft:item', 'name': 'minecraft:' + it, 'weight': w}
    if fn:
        e['functions'] = list(fn)
    return e

def table(t, w):
    return {'type': 'minecraft:loot_table', 'value': t, 'weight': w}

NATION = {
    'north': [
        item('diamond_axe', 3, ench(30), name('Секира конунга'), lore('Северяне')),
        item('leather_chestplate', 4, dye(0x5C3A1E), ench(20), name('Плащ из медвежьей шкуры'), lore('Северяне')),
        item('shield', 4, name('Щит дружинника', 'yellow'), lore('Северяне')),
        item('goat_horn', 3, {'function': 'minecraft:set_instrument', 'options': '#minecraft:goat_horns'}, name('Рог дозорного', 'yellow')),
        item('honey_bottle', 6, count(1, 3), name('Мёд скальда', 'yellow')),
        item('coast_armor_trim_smithing_template', 2),
        item('amethyst_shard', 5, count(2, 6), name('Рунный осколок', 'light_purple')),
    ],
    'middle': [
        item('diamond_sword', 3, ench(30), name('Меч рыцаря'), lore('Срединные земли')),
        item('iron_helmet', 4, ench(20), name('Шлем стражника'), lore('Срединные земли')),
        item('enchanted_book', 5, {'function': 'minecraft:enchant_randomly'}, name('Псалтырь аббатства', 'yellow')),
        item('golden_apple', 4, count(1, 2)),
        item('white_banner', 3, name('Знамя старого королевства', 'yellow')),
        item('sentry_armor_trim_smithing_template', 2),
        item('book', 4, count(2, 5), name('Летопись', 'yellow')),
    ],
    'desert': [
        item('golden_sword', 3, ench(30), name('Скимитар эмира'), lore('Пустыня')),
        item('leather_helmet', 4, dye(0xF2EBD9), ench(20), name('Тюрбан визиря'), lore('Пустыня')),
        item('sweet_berries', 5, count(3, 8), name('Финики', 'yellow')),
        item('sugar', 5, count(2, 6), name('Пряности', 'yellow')),
        item('gold_block', 2),
        item('dune_armor_trim_smithing_template', 2),
        item('lantern', 3, name('Лампа звездочёта', 'yellow')),
    ],
}

COMMON = [
    item('diamond', 4, count(1, 3)),
    item('emerald', 10, count(2, 8)),
    item('gold_ingot', 10, count(2, 6)),
    item('iron_ingot', 10, count(3, 8)),
    item('enchanted_book', 5, {'function': 'minecraft:enchant_randomly'}),
    item('name_tag', 3),
    item('saddle', 3),
    item('experience_bottle', 5, count(2, 6)),
    item('enchanted_golden_apple', 1),
    item('netherite_upgrade_smithing_template', 1),
]

VANILLA = {
    'north': ['minecraft:chests/igloo_chest', 'minecraft:chests/ancient_city', 'minecraft:chests/pillager_outpost'],
    'middle': ['minecraft:chests/stronghold_library', 'minecraft:chests/woodland_mansion', 'minecraft:chests/simple_dungeon'],
    'desert': ['minecraft:chests/desert_pyramid', 'minecraft:chests/jungle_temple', 'minecraft:chests/buried_treasure'],
}
SHARED_RARE = ['minecraft:chests/bastion_treasure', 'minecraft:chests/end_city_treasure']

def treasure(nation):
    rare = [table(t, 6) for t in VANILLA[nation]] + [table(t, 1) for t in SHARED_RARE]
    return {
        'type': 'minecraft:chest',
        'random_sequence': 'mmb:chests/monument_%s' % nation,
        'pools': [
            {'rolls': {'min': 1, 'max': 2}, 'entries': NATION[nation]},
            {'rolls': {'min': 2, 'max': 5}, 'entries': COMMON},
            {'rolls': 1, 'conditions': [{'condition': 'minecraft:random_chance', 'chance': 0.35}], 'entries': rare},
        ],
    }

def supplies():
    # обычные сундуки и бочки: припасы, без редких вещей
    return {
        'type': 'minecraft:chest',
        'random_sequence': 'mmb:chests/monument_supplies',
        'pools': [{'rolls': {'min': 0, 'max': 4}, 'entries': [
            item('bread', 10, count(1, 4)), item('apple', 6, count(1, 3)), item('coal', 8, count(2, 8)),
            item('arrow', 6, count(4, 12)), item('torch', 6, count(2, 8)), item('candle', 4, count(1, 3)),
            item('paper', 4, count(2, 6)), item('string', 5, count(1, 4)), item('wheat', 6, count(2, 6)),
            item('iron_nugget', 5, count(3, 9)), item('gold_nugget', 4, count(2, 7)), item('emerald', 2, count(1, 2)),
        ]}],
    }

def all_tables():
    t = {'chests/monument_%s' % n: treasure(n) for n in NATION}
    t['chests/monument_supplies'] = supplies()
    return t

if __name__ == '__main__':
    for k, v in all_tables().items():
        print(k, len(json.dumps(v, ensure_ascii=False)))
