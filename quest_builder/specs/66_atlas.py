"""Атлас построек и земель (26.12): квест на каждую постройку сборки, которая генерируется в мире,
и на биомы TelipailoCraft. Список построек сверен с jar модов (worldgen/structure и structure_set,
без построек, которым нужен отсутствующий мод или биом), см. docs/quest_builder.md.

Чинит и старые задачи: Integrated Villages и Integrated Stronghold по умолчанию выключают
обычные деревни и крепость Края, поэтому эти задачи в «Путеводной стрелке» никогда не засчитывались.
"""
G = "Хозяйство и путешествия"
COMPASS = "&7Explorer's Compass ищет её по названию или ID: &f{sid}"

# постройки, которые уже есть в квестах до 26.12 (act_explore, ec_compass), их не дублируем
VANILLA = [
    ("Незер и Край", [("bastion_remnant", "Остатки бастиона"), ("fortress", "Крепость Незера"), ("nether_fossil", "Окаменелость в Незере"),
                      ("ruined_portal_nether", "Разрушенный портал (Незер)"), ("end_city", "Город Края")]),
    ("Суша", [("pillager_outpost", "Аванпост разбойников"), ("jungle_pyramid", "Храм в джунглях"), ("swamp_hut", "Хижина ведьмы"),
              ("igloo", "Иглу"), ("trail_ruins", "Руины древней тропы"), ("trial_chambers", "Испытательные камеры"),
              ("mineshaft_mesa", "Шахта в бесплодных землях"), ("buried_treasure", "Зарытое сокровище")]),
    ("Порталы", [("ruined_portal", "Разрушенный портал"), ("ruined_portal_desert", "Разрушенный портал (пустыня)"),
                 ("ruined_portal_jungle", "Разрушенный портал (джунгли)"), ("ruined_portal_mountain", "Разрушенный портал (горы)"),
                 ("ruined_portal_ocean", "Разрушенный портал (океан)"), ("ruined_portal_swamp", "Разрушенный портал (болото)")]),
    ("Море", [("shipwreck", "Затонувший корабль"), ("shipwreck_beached", "Корабль на мели"),
              ("ocean_ruin_cold", "Подводные руины (холодные)"), ("ocean_ruin_warm", "Подводные руины (тёплые)")]),
]

IDAS = [
    ("Дома и мастерские", [("bearclaw_inn", "Трактир Медвежий коготь"), ("apothecary_abode", "Дом аптекаря"),
                           ("beekeepers_house", "Дом пасечника"), ("botanist", "Дом ботаника"), ("brickhouse", "Кирпичный дом"),
                           ("cottage", "Коттедж"), ("farmhouse", "Фермерский дом"), ("fishermans_lodge", "Домик рыбака"),
                           ("hunters_cabin", "Хижина охотника"), ("mason_house", "Дом каменщика"), ("the_log", "Бревенчатый дом"),
                           ("tinkers_workshop", "Мастерская механика"), ("abandonedhouse", "Заброшенный дом"),
                           ("abandoned_vineyard", "Заброшенный виноградник"), ("hermits_hollow", "Логово отшельника"),
                           ("witches_treestump", "Пень ведьмы")]),
    ("Башни и святилища", [("enchantingtower", "Башня зачарований"), ("wizard_tower", "Башня волшебника"), ("nexus", "Нексус"),
                           ("windswept_shrine", "Святилище на ветру"), ("ancient_portal/ancient_portal", "Древний портал"),
                           ("ancient_portal/nether_ancient_portal", "Древний портал в Незере"),
                           ("ancient_statue/ancient_statue_plains", "Древняя статуя (равнины)"),
                           ("ancient_statue/ancient_statue_desert", "Древняя статуя (пустыня)"),
                           ("ancient_statue/ancient_statue_jungle", "Древняя статуя (джунгли)")]),
    ("Лагеря", [("pillager_camp", "Лагерь разбойников"), ("washing_camp", "Лагерь прачек"), ("nether_pump_camp", "Насосный лагерь в Незере"),
                ("underground_camp/underground_camp", "Подземный лагерь"), ("underground_camp/underground_camp_deep", "Глубокий подземный лагерь"),
                ("winter_wagon", "Зимний фургон"), ("desert_camp/desert_camp", "Пустынный лагерь"),
                ("desert_camp/desert_camp_red", "Пустынный лагерь (красный песок)"), ("desert_market/desert_market", "Пустынный рынок"),
                ("desert_market/desert_market_red", "Пустынный рынок (красный песок)")]),
    ("Лесорубы", [("lumber_camp/lumber_camp_oak", "Лагерь лесорубов (дуб)"), ("lumber_camp/lumber_camp_birch", "Лагерь лесорубов (берёза)"),
                  ("lumber_camp/lumber_camp_spruce", "Лагерь лесорубов (ель)"), ("lumber_camp/lumber_camp_dark_oak", "Лагерь лесорубов (тёмный дуб)"),
                  ("lumber_camp/lumber_camp_jungle", "Лагерь лесорубов (джунгли)"), ("lumber_camp/lumber_camp_acacia", "Лагерь лесорубов (акация)"),
                  ("lumber_camp/lumber_camp_bopmahogany", "Лагерь лесорубов (махагони)"),
                  ("lumber_camp/lumber_camp_bygmahogany", "Лагерь лесорубов (махагони, второй)"),
                  ("lumber_camp/lumber_camp_bygredwood", "Лагерь лесорубов (секвойя)")]),
    ("Руины и логова", [("ruined_fort", "Разрушенный форт"), ("ruined_well", "Разрушенный колодец"), ("desert_ruins", "Пустынные руины"),
                        ("desert_pyramid", "Пирамида IDAS"), ("train_ruins", "Руины поезда"), ("dig_site/dig_site", "Раскопки"),
                        ("dig_site/dig_site_desert", "Раскопки в пустыне"), ("sunken_ship/sunken_ship", "Затонувший корабль IDAS"),
                        ("sunken_ship/sunken_ship_coral", "Затонувший корабль в кораллах"),
                        ("sunken_ship/sunken_ship_ruins", "Затонувший корабль среди руин"),
                        ("animal_den/forest_den", "Логово в лесу"), ("animal_den/foxhound_den", "Логово гончих"),
                        ("animal_den/polar_bear_den", "Берлога белого медведя")]),
]

# Repurposed Structures: вид постройки и вариант по биому
RS_KIND = {"village": "Деревня", "mansion": "Особняк", "witch_hut": "Хижина ведьмы", "igloo": "Иглу", "pyramid": "Пирамида",
           "temple_nether": "Храм Незера", "temple": "Храм", "city": "Город", "mineshaft": "Шахта", "outpost": "Аванпост",
           "ruins_land": "Руины", "ruins": "Руины", "shipwreck": "Затонувший корабль", "monument": "Монумент",
           "fortress": "Крепость", "bastion": "Бастион", "stronghold": "Крепость Края", "ancient_city": "Древний город",
           "ruined_portal": "Разрушенный портал"}
RS_VAR = {"end": "Край", "nether": "Незер", "ocean": "океан", "basalt": "базальт", "birch": "березняк", "crimson": "багровый лес",
          "dark_forest": "тёмный лес", "desert": "пустыня", "icy": "лёд", "jungle": "джунгли", "savanna": "саванна", "soul": "долина душ",
          "stone": "камень", "swamp": "болото", "taiga": "тайга", "warped": "искажённый лес", "badlands": "бесплодные земли",
          "giant_tree_taiga": "гигантская тайга", "giant_taiga": "гигантская тайга", "mangrove": "мангры", "nether_brick": "незерский кирпич",
          "nether_bricks": "незерский кирпич", "oak": "дуб", "snowy": "снега", "grassy": "трава", "mushroom": "грибные поля",
          "flower_forest": "цветочный лес", "cold": "холод", "hot": "жара", "warm": "тепло", "wasteland": "пустоши", "bamboo": "бамбук",
          "cherry": "вишня", "mountains": "горы", "overworld": "обычный мир", "underground": "под землёй"}
RS_IDS = """ancient_city_end ancient_city_nether ancient_city_ocean bastion_underground city_nether city_overworld fortress_jungle
igloo_grassy igloo_mangrove igloo_mushroom igloo_stone mansion_birch mansion_desert mansion_jungle mansion_mangrove mansion_oak
mansion_savanna mansion_snowy mansion_taiga mineshaft_basalt mineshaft_birch mineshaft_crimson mineshaft_dark_forest mineshaft_desert
mineshaft_end mineshaft_icy mineshaft_jungle mineshaft_nether mineshaft_ocean mineshaft_savanna mineshaft_soul mineshaft_stone
mineshaft_swamp mineshaft_taiga mineshaft_warped monument_desert monument_icy monument_jungle monument_nether outpost_badlands
outpost_basalt outpost_birch outpost_crimson outpost_desert outpost_end outpost_giant_tree_taiga outpost_icy outpost_jungle
outpost_mangrove outpost_nether_brick outpost_oak outpost_ocean outpost_savanna outpost_snowy outpost_soul outpost_taiga outpost_warped
pyramid_badlands pyramid_dark_forest pyramid_end pyramid_flower_forest pyramid_giant_tree_taiga pyramid_icy pyramid_jungle
pyramid_mushroom pyramid_nether pyramid_ocean pyramid_snowy ruined_portal_end ruins_land_cold ruins_land_hot ruins_land_icy
ruins_land_warm ruins_nether shipwreck_crimson shipwreck_end shipwreck_nether_bricks shipwreck_warped stronghold_end stronghold_nether
temple_nether_basalt temple_nether_crimson temple_nether_soul temple_nether_warped temple_nether_wasteland temple_ocean temple_taiga
village_badlands village_bamboo village_birch village_cherry village_crimson village_dark_forest village_giant_taiga village_jungle
village_mountains village_mushroom village_oak village_ocean village_swamp village_warped witch_hut_birch witch_hut_dark_forest
witch_hut_giant_tree_taiga witch_hut_mangrove witch_hut_oak witch_hut_taiga""".split()
RS_HOMES = ("village", "mansion", "witch_hut", "igloo", "pyramid", "temple", "city")

MISC = [
    ("Create: Structures Arise", "create_structures_arise", [
        ("create_bastion", "Бастион инженеров"), ("create_copper_statue", "Медная статуя"), ("create_dungeon_base", "База в подземелье"),
        ("createairdrop", "Сброшенный груз"), ("createcontainer", "Брошенный контейнер"), ("createdesertwell", "Колодец инженеров"),
        ("createfluidtank", "Бак с жидкостью"), ("createhouse", "Дом инженера"), ("createlittleman", "Маленький механик"),
        ("createminiskyvillage", "Небесная деревушка"), ("createmonsterroom", "Комната монстров"), ("createoldruine", "Старые руины"),
        ("createpickaxestatue", "Статуя кирки"), ("createwitchhut", "Хижина ведьмы-механика"), ("deadlordshouse", "Дом мёртвого лорда"),
        ("pillager_boat", "Лодка разбойников")]),
    ("Фермы Farmer's Structures", "farmers_structures", [
        ("cooks_moss", "Ферма повара (мшистая)"), ("cooks_nether_1", "Кухня в Незере"), ("cooks_nether_2", "Кухня в Незере, вторая"),
        ("aquacultures_common", "Рыбная ферма"), ("aquacultures_cod", "Ферма трески"), ("aquacultures_beach", "Рыбная ферма у пляжа"),
        ("cacaos", "Плантация какао"), ("fishs_stew", "Ферма рыбной похлёбки"), ("ratatouilles", "Ферма рататуя"),
        ("shepherd_farms", "Ферма пастуха"), ("squids", "Ферма кальмаров"), ("sushis", "Ферма суши")]),
    ("Заброшенные колонии", "minecolonies", [
        ("medieval_oak_colony", "Средневековая колония (дуб)"), ("medieval_birch_colony", "Средневековая колония (берёза)"),
        ("medieval_spruce_colony", "Средневековая колония (ель)"), ("medieval_dark_oak_colony", "Средневековая колония (тёмный дуб)"),
        ("asian_colony", "Азиатская колония"), ("caledonia_colony", "Каледонская колония"), ("colonial_colony", "Колониальное поселение"),
        ("desert_camp", "Пустынный лагерь колонистов"), ("desertoasis_colony", "Колония в оазисе"), ("incan_colony", "Колония инков"),
        ("lostmesacity_colony", "Затерянный город в месе"), ("shire_colony", "Колония Шир"),
        ("warpednetherlands_colony", "Колония в искажённом лесу Незера"), ("amazon_camp", "Лагерь амазонок"), ("ship", "Корабль колонистов")]),
    ("Мелкие находки", None, [
        ("integrated_villages:quark/minka_village", "Деревня минка"), ("supplementaries:road_sign", "Дорожный указатель")]),
]

TCW_BIOMES = [("subalpine_forest", "Субальпийский лес"), ("alpine_meadow", "Альпийский луг"), ("alpine_tundra", "Альпийская тундра"),
              ("scree_slopes", "Осыпи"), ("glacier", "Ледник"), ("volcanic_slopes", "Склоны вулкана"),
              ("volcanic_island", "Вулканический остров"), ("polar_sea", "Полярное море"), ("ice_mountain", "Ледяная гора"),
              ("sunken_forest", "Провальный лес"), ("pillar_forest", "Лес столбов"), ("cherry_pillar_forest", "Вишнёвый лес столбов"),
              ("bamboo_pillar_forest", "Бамбуковый лес столбов"), ("canyon", "Каньоны"), ("green_canyon", "Зелёный каньон")]


def rs_name(sid):
    for k in sorted(RS_KIND, key=len, reverse=True):
        if sid.startswith(k + "_"):
            v = sid[len(k) + 1:]
            return f"{RS_KIND[k]} ({RS_VAR.get(v, v)})"
    return sid


def section(b, key, sec, items, kind="structure"):
    # первый квест раздела висит на вступлении главы, остальные на первом
    first = None
    for sid, title in items:
        task = {"type": kind, "id": sid, "title": title}
        if kind == "structure":
            text = [f"Найдите постройку «{title}» и войдите в неё: квест засчитается сам.", COMPASS.format(sid=sid)]
        else:
            text = [f"Посетите биом «{title}» в мире TelipailoCraft: квест засчитается сам.",
                    "&7Найти его поможет Nature's Compass или команда /locate tcw."]
        k = sid.split(":")[1].replace("/", "_")
        r = b.custom(key, k, title, [task], deps=[first] if first else [b.root(key)], xp=40, text=text, sub=sec)
        first = first or r
    return first


def run(b):
    # ---------- починка старых задач ----------
    ec = b.ch.get("ec_compass")
    if ec:
        for q in ec["quests"]:
            for t in q["tasks"]:
                if t.get("id") == "minecraft:village_plains":
                    # обычные деревни выключены Integrated Villages, тег засчитывает любую деревню
                    t["id"] = "#minecraft:village"
                    t["title"] = "Любая деревня"
                    q["desc"] = q.get("desc", []) + ["&7Подойдёт любая деревня: Integrated Villages и Repurposed Structures заменяют обычные."]
                elif t.get("id") == "minecraft:stronghold":
                    t["id"] = "integrated_stronghold:stronghold"
                    q["desc"] = q.get("desc", []) + ["&7В сборке обычную крепость заменяет крепость Integrated Stronghold."]

    have = set()
    for c in b.ch.values():
        for q in c["quests"]:
            for t in q["tasks"]:
                if t["type"] in ("structure", "biome"):
                    have.add(t["id"])

    def fresh(lst, ns=None):
        out = []
        for sid, t in lst:
            full = sid if ":" in sid else f"{ns}:{sid}"
            if full not in have:
                out.append((full, t))
                have.add(full)
        return out

    intro_text = ["Здесь собраны постройки сборки, которых нет в «Дальних горизонтах». Задача засчитывается сама, когда вы входите в постройку.",
                  "Explorer's Compass из главы «Путеводная стрелка» ищет любую постройку по названию."]
    dep_compass = ["ec_compass/explorerscompass"] if "ec_compass/explorerscompass" in b.ref2q else []

    K = "atlas_vanilla"
    b.chapter(K, "Атлас: постройки Minecraft", "Все обычные постройки мира, Незера и Края", G, "minecraft:filled_map", 19.1,
              intro=("Атлас: постройки Minecraft", "Обычные постройки", intro_text, dep_compass))
    for sec, lst in VANILLA:
        section(b, K, sec, fresh(lst, "minecraft"))

    K = "atlas_idas"
    b.chapter(K, "Атлас: постройки IDAS", "Дома, башни, лагеря и руины Integrated Dungeons and Structures", G, "minecraft:lantern", 19.2,
              intro=("Атлас: постройки IDAS", "Integrated Dungeons and Structures", intro_text, dep_compass))
    for sec, lst in IDAS:
        section(b, K, sec, fresh(lst, "idas"))

    homes = [(s, rs_name(s)) for s in RS_IDS if s.startswith(RS_HOMES)]
    deep = [(s, rs_name(s)) for s in RS_IDS if not s.startswith(RS_HOMES)]
    K = "atlas_rs_homes"
    b.chapter(K, "Атлас: деревни и храмы RS", "Деревни, особняки, хижины, пирамиды и храмы Repurposed Structures", G, "minecraft:bell", 19.3,
              intro=("Атлас: деревни и храмы", "Repurposed Structures", intro_text, dep_compass))
    for sec, pre in [("Деревни", "village"), ("Особняки и города", ("mansion", "city")), ("Хижины и иглу", ("witch_hut", "igloo")),
                     ("Пирамиды и храмы", ("pyramid", "temple"))]:
        section(b, K, sec, fresh([x for x in homes if x[0].startswith(pre)], "repurposed_structures"))
    K = "atlas_rs_deep"
    b.chapter(K, "Атлас: шахты и руины RS", "Шахты, аванпосты, руины, корабли и крепости Repurposed Structures", G, "minecraft:iron_pickaxe", 19.4,
              intro=("Атлас: шахты и руины", "Repurposed Structures", intro_text, dep_compass))
    for sec, pre in [("Шахты", "mineshaft"), ("Аванпосты", "outpost"), ("Руины и порталы", ("ruins", "ruined_portal")),
                     ("Корабли", "shipwreck"), ("Крепости и древние города", ("monument", "fortress", "bastion", "stronghold", "ancient_city"))]:
        section(b, K, sec, fresh([x for x in deep if x[0].startswith(pre)], "repurposed_structures"))

    K = "atlas_misc"
    b.chapter(K, "Атлас: фабрики, фермы и колонии", "Постройки Create, фермы Farmer's Structures и заброшенные колонии", G, "create:cogwheel", 19.5,
              intro=("Атлас: фабрики, фермы и колонии", "Create, фермы и колонии", intro_text, dep_compass))
    for sec, ns, lst in MISC:
        section(b, K, sec, fresh(lst, ns))

    # земли TelipailoCraft в «Дальних горизонтах»
    X = "act_explore"
    if X in b.ch:
        lst = fresh([(f"tcw:{s}", t) for s, t in TCW_BIOMES])
        first = None
        for sid, title in lst:
            r = b.custom(X, "tcw_" + sid.split(":")[1], title, [{"type": "biome", "id": sid, "title": title}],
                         deps=[first] if first else [b.root(X)], xp=40, sub="Земли TelipailoCraft",
                         text=[f"Посетите биом «{title}» в мире TelipailoCraft: квест засчитается сам.",
                               "&7Эти биомы есть только в типе мира TelipailoCraft. Найти поможет Nature's Compass."])
            first = first or r
