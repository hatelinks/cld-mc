# Собирает lang-файлы cld_kingdoms: python3 -I kingdoms/tools/make_lang.py
import json, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'cld_kingdoms', 'lang')

# ключ: (русский, английский)
T = {
    'type.capital': ('Столица', 'Capital'), 'type.city': ('Город', 'City'), 'type.castle': ('Замок', 'Castle'),
    'type.village': ('Деревня', 'Village'), 'type.ruin': ('Руины', 'Ruins'),
    'nation.north': ('северяне', 'northerners'), 'nation.midland': ('срединный народ', 'midlanders'), 'nation.desert': ('народ пустыни', 'desert folk'),

    'map.title': ('%s %s, держава: %s (%s)', '%s %s, realm: %s (%s)'),
    'map.group': ('Королевства', 'Kingdoms'),

    'cmd.no_kingdom': ('Такой державы нет. Выберите из подсказки или напишите new для новой.', 'No such realm. Pick one from the suggestions or type new.'),
    'cmd.new_kingdom': ('новая держава', 'a new realm'),
    'cmd.click_tp': ('Нажмите, чтобы перенестись (нужны права админа)', 'Click to teleport (needs operator rights)'),
    'cmd.state_built': (' построено', ' built'),
    'cmd.state_founded': (' строится', ' being built'),
    'cmd.state_plan': (' в плане', ' planned'),
    'help.title': ('Королевства: команды (нажмите на команду, она встанет в строку чата)', 'Kingdoms: commands (click one to put it in the chat line)'),
    'help.list': ('державы и их поселения', 'realms and their settlements'),
    'help.locate': ('ближайшее поселение, можно указать вид и народ', 'nearest settlement, optionally by type and nation'),
    'help.here': ('на чьей вы земле', 'whose land you are on'),
    'help.debt': ('ваши долги перед державами', 'your debts to the realms'),
    'help.pay': ('заплатить долг', 'pay your debt'),
    'help.tp': ('перенестись к поселению', 'teleport to a settlement'),
    'help.build': ('построить поселение сейчас', 'build a settlement now'),
    'help.place': ('заложить поселение там, где вы стоите', 'found a settlement where you stand'),
    'help.status': ('состояние стройки и колоний', 'building and colony status'),
    'help.plan': ('составить карту королевств в старом мире', 'draw the map of kingdoms in an old world'),
    'cmd.planning': ('Карта королевств ещё составляется, подождите немного.', 'The map of kingdoms is still being drawn, wait a little.'),
    'cmd.none': ('В этом мире королевств нет.', 'There are no kingdoms in this world.'),
    'cmd.old_world': ('Мир создан до установки мода, королевств в нём нет. Админ может поставить поселение: /kingdoms place <вид> или составить карту: /kingdoms plan.',
                      'This world was created before the mod, it has no kingdoms. An admin can place a settlement with /kingdoms place <type> or draw the map with /kingdoms plan.'),
    'cmd.kingdom': ('%s (%s). Столица %s, городов %s, замков %s, деревень %s, руин %s', '%s (%s). Capital %s, cities %s, castles %s, villages %s, ruins %s'),
    'cmd.nowhere': ('Вы на ничьей земле.', 'You are on no one\'s land.'),
    'cmd.here': ('%s %s, держава: %s (номер %s)', '%s %s, realm: %s (id %s)'),
    'cmd.locate': ('%s %s, держава: %s (%s) %s, до него %s блоков', '%s %s, realm: %s (%s) %s, %s blocks away'),
    'cmd.light': ('%s: тёмных мест %s (проверено чанков %s из %s)', '%s: dark spots %s (chunks checked %s of %s)'),
    'cmd.no_site': ('Такого поселения нет. Начните вводить название, игра подскажет, или смотрите /kingdoms list.', 'No such settlement. Start typing its name for suggestions or see /kingdoms list.'),
    'cmd.no_type': ('Вид поселения: capital, city, castle, village, ruin. Народ: north, midland, desert.', 'Settlement type: capital, city, castle, village, ruin. Nation: north, midland, desert.'),
    'cmd.build': ('%s строится. Следить: /kingdoms status', '%s is being built. Watch with /kingdoms status'),
    'cmd.plan_started': ('Составляю карту королевств, это займёт до минуты.', 'Drawing the map of kingdoms, this takes up to a minute.'),
    'cmd.plan_refused': ('Карта уже составлена или составляется.', 'The map is already drawn or being drawn.'),
    'cmd.too_close': ('Слишком близко к поселению %s.', 'Too close to %s.'),
    'cmd.placed': ('%s %s заложен в державе %s, стройка началась.', '%s %s founded in %s, building has started.'),
    'cmd.no_debt': ('Долгов перед королевствами у вас нет.', 'You owe nothing to any kingdom.'),
    'cmd.debt': ('%s: долг %s изумрудов (розыск с %s)', '%s: you owe %s emeralds (wanted from %s)'),

    'law.reason.theft': ('кражу', 'theft'), 'law.reason.brawl': ('драку', 'a brawl'), 'law.reason.kill': ('убийство жителя', 'killing a citizen'),
    'law.fined': ('Штраф за %s: %s изумрудов. Всего долг %s (%s).', 'Fine for %s: %s emeralds. You now owe %s (%s).'),
    'law.wanted': ('Вы в розыске! Стража державы %s нападёт при встрече. Заплатите долг: /kingdoms pay', 'You are wanted! The guard of %s will attack on sight. Pay your debt: /kingdoms pay'),
    'law.wanted_here': ('Вы здесь в розыске, долг %s изумрудов. Стража нападёт.', 'You are wanted here, you owe %s emeralds. The guard will attack.'),
    'law.pay_hint': ('При долге от %s стража начнёт охоту.', 'From a debt of %s the guard will hunt you.'),
    'law.pay_button': ('[Заплатить]', '[Pay]'),
    'law.paid': ('Уплачено %s изумрудов. Перед державой %s вы чисты.', 'Paid %s emeralds. You are clear with %s.'),
    'law.paid_part': ('Уплачено %s изумрудов, осталось %s (%s).', 'Paid %s emeralds, %s left (%s).'),
    'law.jailed': ('Вы в камере, %s. Срок %s с, долг %s изумрудов. Отсидите, выкупитесь или сбегите.', 'You are in a cell in %s. Term %s s, debt %s emeralds. Serve it, buy out or escape.'),
    'law.jail_pick': ('Дверь можно вскрыть отмычкой: %s. Правый клик по двери.', 'The door can be picked with: %s. Right click the door.'),
    'law.jail_left': ('Осталось %s с. Выкуп: %s изумрудов (/kingdoms pay)', '%s s left. Buy out: %s emeralds (/kingdoms pay)'),
    'law.served': ('Срок вышел, долг списан. %s вас отпускает.', 'Term served, debt cleared. %s lets you go.'),
    'law.pick_need': ('Нужна отмычка: %s', 'You need a lockpick: %s'),
    'law.pick_fail': ('Отмычка сломалась.', 'The lockpick broke.'),
    'law.pick_ok': ('Вы сбежали из камеры. Долг остался, стража вас ищет.', 'You escaped the cell. The debt stays and the guard is looking for you.'),

    'border.in': ('%s, держава: %s', '%s of %s'),
    'border.out': ('Вы покинули земли: %s', 'You have left the lands of %s'),
    'border.found': ('Открыто новое место: %s %s (%s)', 'Discovered: %s %s (%s)'),

    'talk.no_job': ('без дела', 'no trade'),
    'talk.debt': ('За тобой долг: %s изумрудов.', 'You owe %s emeralds.'),
    'talk.no_debt': ('Долгов за тобой нет, ступай с миром.', 'You owe nothing, go in peace.'),
    'talk.paid': ('Долг в %s изумрудов уплачен. Перед законом ты чист.', 'The debt of %s emeralds is paid. You are clear before the law.'),
    'talk.paid_part': ('Был долг %s, осталось %s. Принеси остальное.', 'You owed %s, %s is left. Bring the rest.'),
    'talk.needs.none': ('Сейчас у нас всего хватает. Казна сама снабжает мастеров, а строители раз в %s дней поднимают по постройке. Спасибо, что спросил.',
                        'We have all we need for now. The treasury supplies the craftsmen and the builders raise one building every %s days. Thanks for asking.'),
    'talk.needs.list': ('Мастерам сейчас не хватает: %s. Просить не станем, но если принесёшь и положишь в сундук мастерской или на склад, дело пойдёт быстрее.',
                        'The craftsmen are short of: %s. We will not ask, but if you bring it to a workshop chest or the warehouse, the work will go faster.'),
    'talk.move.offer': ('В твою колонию? Работа есть работа. Подъёмные %s изумрудов, и я соберу вещи. Согласен?', 'To your colony? Work is work. %s emeralds to settle, and I will pack. Agreed?'),
    'talk.move.done': ('По рукам. Соберу вещи и приду в твою колонию.', 'Deal. I will pack and come to your colony.'),
    'talk.move.role': ('У меня здесь должность и присяга. Я своих не брошу.', 'I hold an office and an oath here. I will not leave my people.'),
    'talk.move.child': ('Мне нельзя уходить далеко от дома.', 'I am not allowed to go far from home.'),
    'talk.move.guard': ('Стража пост не оставляет.', 'The guard does not leave its post.'),
    'talk.move.debt': ('К должнику не пойду. Сперва расплатись с казной.', 'I will not follow a debtor. Settle with the treasury first.'),
    'talk.move.no_colony': ('А куда идти? Своей колонии у тебя нет. Поставь ратушу, тогда поговорим.', 'Go where? You have no colony. Build a town hall, then we talk.'),
    'talk.move.no_room': ('У тебя там жить негде. Построй дом, тогда зови.', 'There is nowhere to live in your colony. Build a house, then call me.'),
    'talk.move.no_money': ('Переезд стоит %s изумрудов подъёмных. У тебя столько нет.', 'Moving costs %s emeralds. You do not have that much.'),
    'talk.topic.place': ('Что это за место?', 'What is this place?'),
    'talk.topic.few': ('Почему королевств так мало?', 'Why are there so few kingdoms?'),
    'talk.topic.needs': ('Что нужно городу?', 'What does the town need?'),
    'talk.topic.law': ('Какие тут законы?', 'What are the laws here?'),
    'talk.topic.ruins': ('Что за руины рядом?', 'What about the ruins?'),
    'talk.topic.move': ('Пойдёшь в мою колонию?', 'Will you join my colony?'),
    'talk.topic.move_yes': ('По рукам, идём', 'Deal, let us go'),
    'talk.topic.pay': ('Заплатить штраф (%s)', 'Pay the fine (%s)'),
    'talk.topic.bye': ('Прощай', 'Farewell'),

    'configuration.title': ('Королевства', 'Kingdoms'),
    'configuration.section.cld.kingdoms.server.toml': ('Настройки мира', 'World settings'),
    'configuration.section.cld.kingdoms.server.toml.title': ('Королевства: настройки мира', 'Kingdoms: world settings'),
}

# настройки: ключ в файле, (русское название, английское). Подсказкой служит комментарий из Cfg
C = {
    'world': ('Мир', 'World'), 'size': ('Размеры', 'Size'), 'citizens': ('Жители', 'Citizens'), 'build': ('Стройка', 'Building'),
    'growth': ('Рост', 'Growth'), 'law': ('Законы', 'Law'), 'messages': ('Сообщения', 'Messages'),
    'enabled': ('Королевства включены', 'Kingdoms enabled'), 'appear': ('Как появляются города', 'How cities appear'),
    'kingdoms_per_nation_min': ('Королевств у нации, от', 'Kingdoms per nation, min'), 'kingdoms_per_nation_max': ('Королевств у нации, до', 'Kingdoms per nation, max'),
    'nation_north': ('Северная нация', 'Northern nation'), 'nation_midland': ('Срединная нация', 'Midland nation'), 'nation_desert': ('Пустынная нация', 'Desert nation'),
    'cities_per_kingdom': ('Городов в королевстве', 'Cities per kingdom'), 'castles_per_kingdom': ('Замков в королевстве', 'Castles per kingdom'),
    'villages_min': ('Деревень у города, от', 'Villages per city, min'), 'villages_max': ('Деревень у города, до', 'Villages per city, max'),
    'ruin_chance': ('Шанс руин', 'Ruin chance'),
    'city_distance_min': ('Между городами, от', 'Between cities, min'), 'city_distance_max': ('Между городами, до', 'Between cities, max'),
    'spawn_distance_min': ('От точки появления, от', 'From spawn, min'), 'spawn_distance_max': ('От точки появления, до', 'From spawn, max'),
    'village_distance_min': ('Деревни от города, от', 'Villages from city, min'), 'village_distance_max': ('Деревни от города, до', 'Villages from city, max'),
    'capital_gap': ('Между столицами', 'Between capitals'), 'search_radius': ('Радиус поиска мест', 'Search radius'),
    'ports': ('Пристани', 'Ports'), 'block_structures': ('Без чужих структур в городе', 'No other structures inside'), 'names_language': ('Язык названий', 'Names language'),
    'capital_radius': ('Территория столицы', 'Capital territory'), 'city_radius': ('Территория города', 'City territory'),
    'castle_radius': ('Территория замка', 'Castle territory'), 'village_radius': ('Территория деревни', 'Village territory'),
    'build_scale': ('Размер застройки', 'Build scale'), 'claim_territory': ('Записать территорию за колонией', 'Claim the territory'),
    'capital_min': ('Жителей в столице, от', 'Capital citizens, min'), 'capital_max': ('Жителей в столице, до', 'Capital citizens, max'),
    'city_min': ('Жителей в городе, от', 'City citizens, min'), 'city_max': ('Жителей в городе, до', 'City citizens, max'),
    'castle_min': ('Жителей в замке, от', 'Castle citizens, min'), 'castle_max': ('Жителей в замке, до', 'Castle citizens, max'),
    'village_min': ('Жителей в деревне, от', 'Village citizens, min'), 'village_max': ('Жителей в деревне, до', 'Village citizens, max'),
    'watches': ('Вахты', 'Watches'), 'watch_groups': ('Число смен', 'Watch groups'), 'watch_days': ('Дней в смене', 'Days per watch'),
    'watch_min_citizens': ('Вахты от числа жителей', 'Watches from citizens'), 'guards_always': ('Стража всегда на посту', 'Guards always on duty'),
    'auto_supply': ('Город снабжает работников', 'City supplies workers'), 'auto_feed': ('Жители не голодают', 'Citizens do not starve'),
    'activate_distance': ('Расстояние появления', 'Activation distance'), 'plots_per_second': ('Построек в секунду', 'Buildings per second'),
    'place_ms_per_tick': ('Миллисекунд на здания за тик', 'Building ms per tick'),
    'columns_per_tick': ('Столбцов за тик', 'Columns per tick'), 'walls': ('Стены', 'Walls'), 'roads': ('Улицы', 'Roads'), 'lamps': ('Фонари', 'Lamps'),
    'banners': ('Знамёна', 'Banners'), 'fields': ('Поля', 'Fields'), 'level_ground': ('Выравнивать землю', 'Level the ground'),
    'level_max_height': ('Перепад под постройкой', 'Max height difference'),
    'offline_growth': ('Рост без игрока', 'Growth without players'), 'days_per_upgrade': ('Дней на улучшение', 'Days per upgrade'),
    'start_level_drop': ('Начальный уровень ниже на', 'Start level drop'),
    'free_blocks': ('Свободно ломать и ставить', 'Free to break and place'), 'open_chests': ('Сундуки города открыты', 'City chests can be opened'), 'crime': ('Наказания', 'Punishment'),
    'fine_theft_per_item': ('Штраф за предмет', 'Fine per stolen item'), 'fine_theft_max': ('Штраф за кражу, предел', 'Theft fine cap'),
    'fine_brawl': ('Штраф за драку', 'Brawl fine'), 'fine_kill': ('Штраф за убийство', 'Kill fine'), 'wanted_debt': ('Розыск с долга', 'Wanted from debt'),
    'jail': ('Тюрьма', 'Jail'), 'jail_seconds_per_emerald': ('Секунд за изумруд', 'Seconds per emerald'), 'jail_max_seconds': ('Срок, предел', 'Max term'),
    'lockpick_item': ('Отмычка', 'Lockpick item'), 'lockpick_chance': ('Шанс отмычки', 'Lockpick chance'),
    'move_in': ('Переезд жителей к игроку', 'Citizens can move to the player'), 'move_in_fee': ('Цена переезда', 'Move fee'),
    'map_marks': ('Значки на карте JourneyMap', 'JourneyMap markers'), 'map_borders': ('Границы на карте JourneyMap', 'JourneyMap borders'),
    'border_titles': ('Надписи на границе', 'Border titles'), 'talk': ('Разговор с жителями', 'Talk to citizens'),
}

ru, en = {}, {}
for k, (r, e) in T.items():
    ru['cld_kingdoms.' + k] = r
    en['cld_kingdoms.' + k] = e
for k, (r, e) in C.items():
    ru['cld_kingdoms.configuration.' + k] = r
    en['cld_kingdoms.configuration.' + k] = e
os.makedirs(ROOT, exist_ok=True)
for name, d in (('ru_ru', ru), ('en_us', en)):
    with open(os.path.join(ROOT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(d, f, ensure_ascii=False, indent=2, sort_keys=True)
        f.write('\n')
print(len(ru), 'строк')
