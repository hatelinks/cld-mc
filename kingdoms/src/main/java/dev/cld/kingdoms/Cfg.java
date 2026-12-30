package dev.cld.kingdoms;

import net.neoforged.neoforge.common.ModConfigSpec;

// Настройки мира (serverconfig/cld_kingdoms-server.toml). В игре меняются через экран TC Моды.
public final class Cfg {
    public static final ModConfigSpec SPEC;

    // мир
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.EnumValue<Appear> APPEAR;
    public static final ModConfigSpec.IntValue KINGDOMS_MIN, KINGDOMS_MAX;
    public static final ModConfigSpec.BooleanValue NATION_NORTH, NATION_MIDLAND, NATION_DESERT;
    public static final ModConfigSpec.IntValue CITIES, CASTLES, VILLAGES_MIN, VILLAGES_MAX;
    public static final ModConfigSpec.DoubleValue RUIN_CHANCE, MONUMENT_RUINS, MONUMENT_CAVES;
    public static final ModConfigSpec.BooleanValue MONUMENTS, MONUMENT_MAPS, MONUMENT_QUIET;
    public static final ModConfigSpec.IntValue MONUMENT_NEAR, MONUMENT_MS, MONUMENT_GUARDS, MONUMENT_MAP_PRICE;
    public static final ModConfigSpec.IntValue CITY_DIST_MIN, CITY_DIST_MAX, SPAWN_DIST_MIN, SPAWN_DIST_MAX;
    public static final ModConfigSpec.IntValue VILLAGE_DIST_MIN, VILLAGE_DIST_MAX, CAPITAL_GAP, SEARCH_RADIUS;
    public static final ModConfigSpec.BooleanValue PORTS, BLOCK_STRUCTURES;
    public static final ModConfigSpec.EnumValue<Lang> NAMES_LANG;

    // размеры
    public static final ModConfigSpec.IntValue R_CAPITAL, R_CITY, R_CASTLE, R_VILLAGE;
    public static final ModConfigSpec.DoubleValue SCALE;
    public static final ModConfigSpec.BooleanValue CLAIM_TERRITORY;
    public static final ModConfigSpec.BooleanValue SKINS;

    // жители
    public static final ModConfigSpec.IntValue POP_CAPITAL_MIN, POP_CAPITAL_MAX, POP_CITY_MIN, POP_CITY_MAX;
    public static final ModConfigSpec.IntValue POP_CASTLE_MIN, POP_CASTLE_MAX, POP_VILLAGE_MIN, POP_VILLAGE_MAX;
    public static final ModConfigSpec.BooleanValue WATCHES;
    public static final ModConfigSpec.IntValue WATCH_GROUPS, WATCH_DAYS, WATCH_MIN_POP;
    public static final ModConfigSpec.BooleanValue GUARDS_ALWAYS, SUPPLY, FEED;

    // стройка
    public static final ModConfigSpec.IntValue ACTIVATE_DIST, PLOTS_PER_SECOND, COLUMNS_PER_TICK, PLACE_MS;
    public static final ModConfigSpec.BooleanValue WALLS, ROADS, LAMPS, GARDENS, BANNERS, FIELDS, LEVEL_GROUND;
    public static final ModConfigSpec.IntValue LEVEL_MAX, LIGHT_MIN;
    public static final ModConfigSpec.BooleanValue LIGHT_FILL, LIGHT_RUINS, HIGHWAYS;
    public static final ModConfigSpec.IntValue HIGHWAY_WIDTH;

    // рост
    public static final ModConfigSpec.BooleanValue GROWTH;
    public static final ModConfigSpec.IntValue GROWTH_DAYS;
    public static final ModConfigSpec.IntValue START_LEVEL_DROP;

    // законы
    public static final ModConfigSpec.BooleanValue FREE_BLOCKS, CRIME, JAIL, ARREST, JAIL_STASH, JAILER, STOLEN_MARK, WICKET, GUARD_RANKS, GUARD_HELP, QUEST_OUTLAWS, QUEST_REWARD_CHOICE, QUEST_ESSENCE, QUEST_BOSS, QUEST_TAX, QUEST_PARCEL;
    public static final ModConfigSpec.IntValue BANK_RATE, BANK_MAX, GATE_TOLL, CAMPS_PER_KINGDOM, CAMP_MIN, CAMP_MAX, CAMP_GANG, CAMP_RESPAWN, CAMP_REP, CAMP_LEAD_HONOR, CAMP_INCOME, RANK_ABSENCE, FIEF_INCOME, REP_SHUN, REP_BAN, REP_REST_LEVEL, REP_GIFT_LEVEL, REP_GIFT_CHANCE, FENCE_RATE, FENCE_HONOR, QUEST_RELIC_RANGE, ESCORT_AMBUSH, ESCORT_FAIL_REP, ARREST_SECONDS, JAIL_CAUGHT, JAILER_ROUND, ESCAPE_DAYS, WICKET_SECONDS, GUARD_HELP_MAX, QUEST_BOSS_CHANCE, QUEST_TAX_RANK, QUEST_CHAIN_CHANCE, DILEMMA_CHANCE, DILEMMA_COIN, QUEST_ENVOY_RANK, QUEST_SPY_SEEN;
    public static final ModConfigSpec.BooleanValue QUEST_CHAINS, QUEST_BOARD, DILEMMAS, QUEST_ENVOY, QUEST_RELIC, QUEST_ESCORT, REP_EFFECTS, FENCE, RANK_PERKS, RANK_LOSS, CAMPS, BANK, STEWARD, WNT_CHAT, STALLS, GUILDS, STOCK_PRICES, TRADE_TAX, GATE_TOLL_ON;
    public static final ModConfigSpec.IntValue FINE_THEFT, FINE_THEFT_MAX, FINE_DOOR, WITNESS_DARK, REPORT_MIN, REPORT_MAX, WANTED_DAYS, BRIBE_MIN, SCARE_RANK, SCARE_REP, BOUNTY_DEBT, WORK_OFF, PARDON_REP, FINE_BRAWL, FINE_KILL, WANTED_DEBT, WITNESS_RADIUS, JAIL_SECONDS_PER_EMERALD, JAIL_MAX_SECONDS, MOVE_FEE;
    public static final ModConfigSpec.ConfigValue<String> LOCKPICK;
    public static final ModConfigSpec.DoubleValue LOCKPICK_CHANCE;
    public static final ModConfigSpec.BooleanValue MOVE_IN, OPEN_CHESTS;

    // сообщения
    public static final ModConfigSpec.BooleanValue TITLES, TALK;
    public static final ModConfigSpec.BooleanValue QUESTS;
    public static final ModConfigSpec.IntValue QUEST_MAX, QUEST_REAL, QUEST_DROP_REP, QUEST_HUNT_RANGE, QUEST_LETTER_DIST;
    public static final ModConfigSpec.BooleanValue QUEST_LAIRS, QUEST_TRIALS, QUEST_ARROW, QUEST_TRACKER_RIGHT, QUEST_SHARED, PALACE_GATE, BANDITS, STORY, STORY_SCENE, WARS, WAR_NEWS, WAR_PRISON, SQUADS, MARKET, CARAVANS, LOANS, WORKSHOPS, HOMES, FAITH, ARENA, CRESTS, CITY_SOUNDS, WALL_GUARDS, THRONE, QUEST_BOOK, QUEST_HUD, COUNCIL, REALM_CREST, PVP_WAR, RAID_WAR, COLONY_ATTACKS, COURT, RAID_HELP, CULTURE, MERCS, HARDER, COUPS, OATHS, SEA_ROUTES, PALACE, ROYAL_CASTLE, UNIQUE_SHAPES, LANDMARKS, CARAVAN_CART, WITNESSES;
    public static final ModConfigSpec.IntValue WAR_RANDOM, WAR_BORDER, WAR_HIRE, WAR_CALM, WAR_STIR, WAR_CHANCE, WAR_RANSOM, SQUAD_DRAFT, SQUAD_KNIGHT, SQUAD_COUNCIL, SQUAD_KING, CARAVAN_CHANCE, CARAVAN_PAUSE, CARAVAN_GUARDS, CARAVAN_HONOR, CARAVAN_REP, CARAVAN_FINE, LOAN, LOAN_RATE, LOAN_DAYS, WORKSHOP_PRICE, HOME_PRICE, HOME_RADIUS, ARENA_FEE, ARENA_PRIZE, WALL_GUARD_MAX, DONATE, DUEL_HEALTH, DUEL_DAMAGE, COUP_RANK, COUP_SUPPORT, COUP_BETRAY, COUP_FINE, COUP_GUARD, COUP_HONOR, COUP_UNREST, OATH_TAX, OATH_GUARDS, TOURNEY_DAYS, ARENA_BET, FAMINE, GRAIN_COST, RAID_NEWBIE, PROCLAIM_CITIZENS, PROCLAIM_HONOR, COLONY_ATTACK_CHANCE, COLONY_ATTACK_SIZE, CULTURE_RANK, MERC_PRICE, MERC_MAX, HELP_CALM, HELP_HAPPY, COURT_BUILD, RAID_REWARD, SEA_FARE, BANDIT_CHANCE, BANDIT_PAUSE, BANDIT_SAFE, BANDIT_REP;
    public static final ModConfigSpec.DoubleValue QUEST_REWARD;
    public static final ModConfigSpec.EnumValue<Marks> MAP_MARKS;
    public static final ModConfigSpec.BooleanValue MAP_BORDERS;
    public static final ModConfigSpec.BooleanValue DUEL_CAPTAIN, RIVALS, SHIPS, STORY_AFTER, TAX_WEALTH, TAX_WNT;
    public static final ModConfigSpec.IntValue TAX_WNT_SHARE;
    public static final ModConfigSpec.IntValue HOME_BUILD, RIVAL_CHANCE, SHIP_CHANCE;

    public enum Appear { GENERATED, GROWING, COMMAND }
    public enum Lang { RU, EN }
    public enum Marks { OFF, DISCOVERED, ALL }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("world");
        ENABLED = b.comment("Королевства включены. Действует только на новые миры: план составляется один раз при первом запуске мира").define("enabled", true);
        APPEAR = b.comment("Как появляются города. GENERATED сразу отстроенные, GROWING начинают маленькими и растут, COMMAND только по команде /kingdoms place")
                .defineEnum("appear", Appear.GENERATED);
        KINGDOMS_MIN = b.comment("Сколько королевств у каждой нации, не меньше").defineInRange("kingdoms_per_nation_min", 2, 0, 6);
        KINGDOMS_MAX = b.comment("Сколько королевств у каждой нации, не больше").defineInRange("kingdoms_per_nation_max", 3, 0, 6);
        NATION_NORTH = b.comment("Северная нация (холодные биомы)").define("nation_north", true);
        NATION_MIDLAND = b.comment("Срединная нация (леса и равнины)").define("nation_midland", true);
        NATION_DESERT = b.comment("Пустынная нация (жаркие сухие биомы)").define("nation_desert", true);
        CITIES = b.comment("Городов в королевстве кроме столицы").defineInRange("cities_per_kingdom", 2, 0, 6);
        CASTLES = b.comment("Отдельных замков лордов в королевстве").defineInRange("castles_per_kingdom", 2, 0, 6);
        VILLAGES_MIN = b.comment("Деревень вокруг города, не меньше").defineInRange("villages_min", 3, 0, 8);
        VILLAGES_MAX = b.comment("Деревень вокруг города, не больше").defineInRange("villages_max", 6, 0, 8);
        RUIN_CHANCE = b.comment("Шанс, что в королевстве есть руины павшего города").defineInRange("ruin_chance", 0.35, 0.0, 1.0);
        MONUMENTS = b.comment("Памятники: знаменитые здания своего народа у земель королевства").define("monuments", true);
        MONUMENT_RUINS = b.comment("Шанс, что у королевства кроме целых памятников есть ещё руины одного из них").defineInRange("monument_ruins", 0.6, 0.0, 1.0);
        MONUMENT_CAVES = b.comment("Шанс, что у королевства есть пещерный памятник: то же здание в своде под землёй, с ловушками").defineInRange("monument_caves", 0.35, 0.0, 1.0);
        MONUMENT_NEAR = b.comment("За сколько блоков до игрока памятник начинает ставиться").defineInRange("monument_near", 180, 64, 512);
        MONUMENT_MS = b.comment("Сколько миллисекунд за тик уходит на постановку памятника").defineInRange("monument_ms", 6, 1, 40);
        MONUMENT_GUARDS = b.comment("Стражников у целого памятника").defineInRange("monument_guards", 6, 0, 8);
        MONUMENT_QUIET = b.comment("Выключать правило commandBlockOutput, когда ставится пещерный памятник: иначе оператор видит в чате строки командных блоков ловушек").define("monument_quiet_traps", true);
        MONUMENT_MAPS = b.comment("Карты памятников у картографов деревень и на рынках городов").define("monument_maps", true);
        MONUMENT_MAP_PRICE = b.comment("Цена карты памятника в изумрудах").defineInRange("monument_map_price", 32, 1, 64);
        CITY_DIST_MIN = b.comment("Расстояние между городами одного королевства, от").defineInRange("city_distance_min", 3000, 500, 20000);
        CITY_DIST_MAX = b.comment("Расстояние между городами одного королевства, до").defineInRange("city_distance_max", 5000, 600, 30000);
        SPAWN_DIST_MIN = b.comment("Ближайшее поселение не ближе этого к точке появления").defineInRange("spawn_distance_min", 1000, 100, 10000);
        SPAWN_DIST_MAX = b.comment("Ближайший город не дальше этого от точки появления").defineInRange("spawn_distance_max", 2000, 200, 20000);
        VILLAGE_DIST_MIN = b.comment("Деревни от города, от").defineInRange("village_distance_min", 300, 100, 3000);
        VILLAGE_DIST_MAX = b.comment("Деревни от города, до").defineInRange("village_distance_max", 800, 200, 5000);
        CAPITAL_GAP = b.comment("Между столицами разных королевств не меньше").defineInRange("capital_gap", 9000, 2000, 60000);
        SEARCH_RADIUS = b.comment("Как далеко от точки появления искать места для королевств").defineInRange("search_radius", 26000, 4000, 200000);
        PORTS = b.comment("Города у воды получают пристань").define("ports", true);
        BLOCK_STRUCTURES = b.comment("Внутри территории поселения не появляются структуры других модов").define("block_structures", true);
        NAMES_LANG = b.comment("Язык названий городов и имён (название колонии одно на всех игроков)").defineEnum("names_language", Lang.RU);
        b.pop();

        b.push("size");
        R_CAPITAL = b.comment("Территория столицы, блоков от центра").defineInRange("capital_radius", 500, 120, 800);
        R_CITY = b.comment("Территория города").defineInRange("city_radius", 300, 100, 600);
        R_CASTLE = b.comment("Территория замка").defineInRange("castle_radius", 150, 60, 400);
        R_VILLAGE = b.comment("Территория деревни").defineInRange("village_radius", 80, 40, 200);
        SCALE = b.comment("Размер застройки. 1 полный, 0.6 для телефона: меньше построек и стены ближе").defineInRange("build_scale", 1.0, 0.4, 1.0);
        CLAIM_TERRITORY = b.comment("Записать всю территорию за колонией города (граница, запрет чужих колоний)").define("claim_territory", true);
        b.pop();

        b.push("citizens");
        POP_CAPITAL_MIN = b.defineInRange("capital_min", 60, 4, 250);
        POP_CAPITAL_MAX = b.defineInRange("capital_max", 80, 4, 250);
        POP_CITY_MIN = b.defineInRange("city_min", 30, 4, 250);
        POP_CITY_MAX = b.defineInRange("city_max", 50, 4, 250);
        POP_CASTLE_MIN = b.defineInRange("castle_min", 10, 4, 100);
        POP_CASTLE_MAX = b.defineInRange("castle_max", 20, 4, 100);
        POP_VILLAGE_MIN = b.defineInRange("village_min", 5, 2, 50);
        POP_VILLAGE_MAX = b.defineInRange("village_max", 8, 2, 50);
        WATCHES = b.comment("Вахты: в мире стоят только жители текущей смены, остальные не грузят игру").define("watches", true);
        WATCH_GROUPS = b.comment("На сколько смен делятся профессии. 2 значит в мире половина работников").defineInRange("watch_groups", 3, 1, 6);
        WATCH_DAYS = b.comment("Сколько игровых дней длится смена").defineInRange("watch_days", 1, 1, 14);
        WATCH_MIN_POP = b.comment("Вахты включаются, если жителей в поселении больше этого").defineInRange("watch_min_citizens", 12, 0, 250);
        GUARDS_ALWAYS = b.comment("Стража на посту всегда, вне смен").define("guards_always", true);
        SUPPLY = b.comment("Город сам снабжает своих работников: запросы инструментов и материалов закрываются без игрока").define("auto_supply", true);
        FEED = b.comment("Жители города NPC не голодают").define("auto_feed", true);
        b.pop();

        b.push("build");
        ACTIVATE_DIST = b.comment("За сколько блоков до края застройки город начинает появляться").defineInRange("activate_distance", 220, 64, 600);
        PLOTS_PER_SECOND = b.comment("Сколько построек в секунду ставится, пока город появляется").defineInRange("plots_per_second", 2, 1, 20);
        COLUMNS_PER_TICK = b.comment("Сколько столбцов стен и улиц ставится за тик").defineInRange("columns_per_tick", 600, 50, 5000);
        PLACE_MS = b.comment("Сколько миллисекунд за тик уходит на постановку блоков зданий. Меньше значит город появляется дольше, но игра идёт ровнее").defineInRange("place_ms_per_tick", 8, 1, 40);
        WALLS = b.comment("Стены с башнями и воротами").define("walls", true);
        ROADS = b.comment("Мощёные улицы").define("roads", true);
        LAMPS = b.comment("Фонари вдоль улиц").define("lamps", true);
        GARDENS = b.comment("Свободная земля внутри стен занята садами, клумбами, дворами, поленницами и памятными столбами").define("gardens", true);
        BANNERS = b.comment("Знамёна королевства на башнях и воротах").define("banners", true);
        HIGHWAYS = b.comment("Мощёные дороги между поселениями державы: столица с городами, города с замками и деревнями. Маршрут считается в плане мира, камень кладётся, когда чанк загружен").define("highways", true);
        HIGHWAY_WIDTH = b.comment("Ширина дороги между поселениями в блоках").defineInRange("highway_width", 3, 1, 7);
        LIGHT_FILL = b.comment("Досветка: фонари везде на земле поселения и в постройках, где ночью мог бы появиться монстр").define("light_fill", true);
        LIGHT_MIN = b.comment("Свет от блоков на полу не ниже этого. Монстры появляются только при 0, поэтому хватает 1-2; чем больше число, тем гуще фонари").defineInRange("light_level", 2, 1, 12);
        LIGHT_RUINS = b.comment("Досвечивать и руины").define("light_ruins", true);
        FIELDS = b.comment("Поля за стенами").define("fields", true);
        LEVEL_GROUND = b.comment("Подсыпать и срезать землю под постройкой").define("level_ground", true);
        LEVEL_MAX = b.comment("Самый большой перепад высот под постройкой, который город выравнивает").defineInRange("level_max_height", 12, 2, 40);
        b.pop();

        b.push("growth");
        GROWTH = b.comment("Город растёт без игрока по быстрому расчёту: постройки улучшаются со временем").define("offline_growth", true);
        GROWTH_DAYS = b.comment("Раз в сколько игровых дней улучшается одна постройка").defineInRange("days_per_upgrade", 4, 1, 100);
        START_LEVEL_DROP = b.comment("На сколько уровней ниже полного построены здания в начале (в режиме GROWING на 2 больше)").defineInRange("start_level_drop", 1, 0, 4);
        b.pop();

        b.push("law");
        FREE_BLOCKS = b.comment("Чужак может ломать и ставить блоки в городе без наказания").define("free_blocks", true);
        OPEN_CHESTS = b.comment("Чужак может открывать сундуки и стойки построек города. Взял чужое, получил штраф. Выключить, и сундуки города для чужих закрыты").define("open_chests", true);
        CRIME = b.comment("Наказание за кражу и драку").define("crime", true);
        FINE_THEFT = b.comment("Штраф за каждый украденный предмет, изумрудов").defineInRange("fine_theft_per_item", 1, 0, 64);
        FINE_THEFT_MAX = b.comment("Самый большой штраф за одну кражу").defineInRange("fine_theft_max", 32, 1, 1000);
        FINE_BRAWL = b.comment("Штраф за удар жителя").defineInRange("fine_brawl", 4, 0, 1000);
        FINE_KILL = b.comment("Штраф за убийство жителя").defineInRange("fine_kill", 48, 0, 10000);
        WANTED_DEBT = b.comment("С какого долга стража нападает на игрока").defineInRange("wanted_debt", 24, 1, 10000);
        WITNESSES = b.comment("Свидетели: штраф и розыск держатся, пока жив хоть один житель или боец, видевший преступление. Убиты все свидетели или никто не видел: долг по делу списывается").define("witnesses", true);
        FINE_DOOR = b.comment("Штраф за выломанную дверь в поселении").defineInRange("fine_door", 3, 0, 1000);
        WITNESS_DARK = b.comment("На сколько блоков свидетель видит в темноте").defineInRange("witness_dark", 6, 1, 64);
        REPORT_MIN = b.comment("Свидетель бежит к страже не меньше стольких секунд").defineInRange("report_min", 30, 5, 600);
        REPORT_MAX = b.comment("И не больше стольких секунд").defineInRange("report_max", 120, 5, 1800);
        WANTED_DAYS = b.comment("Через сколько игровых дней после последнего дела долг и розыск снимаются сами").defineInRange("wanted_days", 7, 1, 1000);
        BRIBE_MIN = b.comment("Самая малая взятка свидетелю, изумрудов. Обычно половина штрафа").defineInRange("bribe_min", 2, 1, 1000);
        SCARE_RANK = b.comment("С какого ранга в державе свидетеля можно запугать и при хорошей чести").defineInRange("scare_rank", 4, 0, 20);
        SCARE_REP = b.comment("Сколько отношения поселения стоит запугивание").defineInRange("scare_rep", 10, 0, 1000);
        BOUNTY_DEBT = b.comment("С какого долга за игроком раз в день приходят охотники за головами").defineInRange("bounty_debt", 60, 1, 100000);
        WORK_OFF = b.comment("Сколько долга списывает одно сделанное задание державы").defineInRange("work_off", 5, 0, 1000);
        PARDON_REP = b.comment("Отношение державы, при котором правитель милует").defineInRange("pardon_rep", 100, 0, 100000);
        WITNESS_RADIUS = b.comment("На сколько блоков житель видит преступление").defineInRange("witness_radius", 24, 4, 64);
        JAIL = b.comment("Тюрьма: кто погиб в розыске на земле королевства, просыпается в камере. Можно отсидеть, выкупиться или вскрыть дверь отмычкой").define("jail", true);
        JAIL_SECONDS_PER_EMERALD = b.comment("Секунд в камере за изумруд долга").defineInRange("jail_seconds_per_emerald", 10, 1, 600);
        JAIL_MAX_SECONDS = b.comment("Самый долгий срок").defineInRange("jail_max_seconds", 600, 10, 7200);
        ARREST = b.comment("Стража сначала требует сдаться: заплатить, пойти в камеру или драться. Выключено: нападает сразу").define("arrest_demand", true);
        ARREST_SECONDS = b.comment("Сколько секунд стража ждёт ответа").defineInRange("arrest_seconds", 20, 5, 120);
        JAIL_STASH = b.comment("Вещи узника забирают в бочки стражи у камеры, краденое забирают совсем").define("jail_stash", true);
        STOLEN_MARK = b.comment("Взятое из чужих сундуков помечается как краденое").define("stolen_mark", true);
        JAILER = b.comment("У камеры ходит тюремщик: вскрывать дверь можно, пока он далеко").define("jailer", true);
        JAILER_ROUND = b.comment("Сколько секунд тюремщик стоит у двери и столько же ходит к площади").defineInRange("jailer_round_seconds", 10, 4, 120);
        JAIL_CAUGHT = b.comment("Секунд к сроку, если тюремщик застал с отмычкой").defineInRange("jail_caught_seconds", 30, 0, 600);
        ESCAPE_DAYS = b.comment("Сколько игровых суток после побега держится удвоенный розыск и идут охотники").defineInRange("escape_days", 2, 1, 30);
        WICKET = b.comment("Ночью ворота закрыты, стражник у ворот открывает калитку по правому клику (по нему или по решётке)").define("night_wicket", true);
        WICKET_SECONDS = b.comment("Сколько секунд калитка открыта").defineInRange("night_wicket_seconds", 10, 3, 120);
        GUARD_RANKS = b.comment("Сила стражи на стенах по рангу поселения: столица в железе, арбалеты на башнях столиц и замков").define("guard_ranks", true);
        GUARD_HELP = b.comment("Стража выходит за стены на помощь игроку, на которого напала нечисть").define("guard_help", true);
        GUARD_HELP_MAX = b.comment("Сколько стражников идёт на помощь").defineInRange("guard_help_max", 2, 1, 8);
        QUEST_OUTLAWS = b.comment("Капитан стражи даёт задания на розыск беглых преступников").define("quest_outlaws", true);
        LOCKPICK = b.comment("Предмет, которым вскрывают дверь камеры (отмычка). Тратится при каждой попытке").define("lockpick_item", "minecraft:tripwire_hook");
        LOCKPICK_CHANCE = b.comment("Шанс вскрыть дверь одной отмычкой").defineInRange("lockpick_chance", 0.25, 0.0, 1.0);
        MOVE_IN = b.comment("Жителя города можно позвать в свою колонию через разговор").define("move_in", true);
        MOVE_FEE = b.comment("Сколько изумрудов стоит увести жителя в свою колонию").defineInRange("move_in_fee", 16, 0, 1000);
        b.pop();

        b.push("quests");
        QUESTS = b.comment("Задания от жителей и ратуши городов NPC").define("quests", true);
        QUEST_MAX = b.comment("Сколько заданий игрок может вести сразу").defineInRange("quest_max_active", 5, 1, 20);
        QUEST_REAL = b.comment("Как часто задание берётся из настоящих нужд города, в процентах; остальные по ремеслу жителя").defineInRange("quest_real_needs_percent", 60, 0, 100);
        QUEST_REWARD = b.comment("Множитель награды изумрудами").defineInRange("quest_reward_scale", 1.0, 0.1, 10.0);
        QUEST_DROP_REP = b.comment("Сколько отношения снимает отказ от взятого задания. По анкете механик отказ без штрафа").defineInRange("quest_drop_rep", 0, 0, 100);
        QUEST_REWARD_CHOICE = b.comment("При сдаче задания игрок выбирает награду: изумруды, вещь или двойное отношение").define("quest_reward_choice", true);
        QUEST_ESSENCE = b.comment("Жители просят эссенции Mystical Agriculture, чем лучше отношение, тем реже эссенция").define("quest_essence", true);
        QUEST_BOSS = b.comment("У логова изредка сидит именное чудовище с особой добычей").define("quest_boss", true);
        QUEST_BOARD = b.comment("Раз в неделю правитель, советник и капитан дают крупное дело: большое логово с вожаком").define("quest_board", true);
        DILEMMAS = b.comment("Случаи с моральным выбором в разговорах с жителями").define("dilemmas", true);
        DILEMMA_CHANCE = b.comment("Шанс, что у жителя сегодня есть такой случай, процентов").defineInRange("dilemma_chance", 12, 0, 100);
        DILEMMA_COIN = b.comment("Сколько изумрудов на кону в случае с выбором").defineInRange("dilemma_coin", 6, 1, 64);
        QUEST_ENVOY = b.comment("Посольские дела при дворе: письмо, подарок или разведка в столице другой державы").define("quest_envoy", true);
        QUEST_ENVOY_RANK = b.comment("С какого ранга в державе доверяют посольские дела").defineInRange("quest_envoy_rank", 2, 0, 7);
        QUEST_SPY_SEEN = b.comment("Шанс, что разведчика приметят в чужой столице, процентов").defineInRange("quest_spy_seen", 25, 0, 100);
        QUEST_RELIC = b.comment("Задания вернуть реликвию державы, которую стережёт нежить").define("quest_relics", true);
        QUEST_RELIC_RANGE = b.comment("Как далеко от поселения искать памятник для задания с реликвией, блоки").defineInRange("quest_relic_range", 1500, 0, 10000);
        REP_EFFECTS = b.comment("Отношение и честь меняют цены, разговоры, ночлег, подарки и вход в город").define("rep_effects", true);
        REP_SHUN = b.comment("При таком отношении и ниже простые жители не разговаривают").defineInRange("rep_shun", -50, -1000, 0);
        REP_BAN = b.comment("При таком отношении и ниже в город не пускают: ворота и калитка закрыты").defineInRange("rep_ban", -150, -1000, 0);
        REP_REST_LEVEL = b.comment("С какого уровня отношения жители дают ночлег").defineInRange("rep_rest_level", 2, 0, 5);
        REP_GIFT_LEVEL = b.comment("С какого уровня отношения жители дарят гостинцы").defineInRange("rep_gift_level", 3, 0, 5);
        REP_GIFT_CHANCE = b.comment("Шанс гостинца при разговоре раз в день, проценты").defineInRange("rep_gift_chance", 25, 0, 100);
        FENCE = b.comment("Скупщик краденого и запретные товары ночью в городах").define("fence", true);
        FENCE_RATE = b.comment("Сколько процентов цены даёт скупщик за краденое").defineInRange("fence_rate", 50, 1, 100);
        FENCE_HONOR = b.comment("Сколько чести стоит сделка со скупщиком").defineInRange("fence_honor", 1, 0, 100);
        RANK_PERKS = b.comment("Подарки и привилегии рангов, церемония у правителя, деревня в лен рыцарю").define("rank_perks", true);
        RANK_LOSS = b.comment("Ранг падает у разыскиваемых (раз в день) и у тех, кого давно не видели в державе").define("rank_loss", true);
        RANK_ABSENCE = b.comment("Через сколько игровых дней без визита в державу ранг от ополченца и выше падает на один").defineInRange("rank_absence_days", 30, 1, 1000);
        FIEF_INCOME = b.comment("Подать с лена за игровой день, изумруды").defineInRange("fief_income", 2, 0, 64);
        CAMPS = b.comment("Лагеря разбойников у земель держав: выбить или возглавить").define("camps", true);
        CAMPS_PER_KINGDOM = b.comment("Сколько лагерей у каждой державы").defineInRange("camps_per_kingdom", 2, 0, 8);
        CAMP_MIN = b.comment("Ближе этого к столице лагерь не ставится, блоки").defineInRange("camp_min", 450, 100, 5000);
        CAMP_MAX = b.comment("Дальше этого от столицы лагерь не ставится, блоки").defineInRange("camp_max", 1000, 200, 10000);
        CAMP_GANG = b.comment("Сколько разбойников в лагере кроме атамана").defineInRange("camp_gang", 4, 0, 12);
        CAMP_RESPAWN = b.comment("Через сколько игровых дней выбитый лагерь занимает новая шайка").defineInRange("camp_respawn_days", 14, 1, 1000);
        CAMP_REP = b.comment("Отношение в поселениях державы за выбитый лагерь").defineInRange("camp_rep", 15, 0, 200);
        CAMP_LEAD_HONOR = b.comment("При такой чести и ниже убивший атамана сам встаёт во главе шайки").defineInRange("camp_lead_honor", -10, -1000, 0);
        CAMP_INCOME = b.comment("Доля атамана с дороги за игровой день, изумруды").defineInRange("camp_income", 4, 0, 64);
        STALLS = b.comment("Лавка игрока в городах, замках и столицах: товар сдаётся купцу или советнику, горожане раскупают по дням").define("stalls", true);
        STALL_PRICE = b.comment("Цена места под лавку, изумрудов").defineInRange("stall_price", 24, 0, 1000);
        STALL_DEMAND = b.comment("На сколько изумрудов товара горожане берут в лавке за день (город в 1.5 раза больше, столица вдвое)").defineInRange("stall_demand", 6, 1, 200);
        STALL_MARGIN = b.comment("Выручка лавки в процентах от цены товара").defineInRange("stall_margin", 130, 50, 300);
        STALL_STOCK = b.comment("Сколько товара лавка держит, в изумрудах").defineInRange("stall_stock", 200, 10, 5000);
        GUILDS = b.comment("Гильдии купцов, кузнецов и воров: вступление у купца, мастера и ночного скупщика, ранги и заказы").define("guilds", true);
        GUILD_FEE = b.comment("Взнос за вступление в гильдию, изумрудов").defineInRange("guild_fee", 16, 0, 1000);
        SQUAD_LIFE = b.comment("Жизнь дружины: люди с ранга ополченца, рода войск, имена, жалованье раз в неделю, раненые лечатся в лазарете").define("squad_life", true);
        SQUAD_WAGE = b.comment("Жалованье бойцу за неделю, изумрудов").defineInRange("squad_wage", 2, 0, 64);
        SQUAD_HEAL_DAYS = b.comment("Сколько дней раненый боец лежит в лазарете").defineInRange("squad_heal_days", 3, 0, 30);
        ENVOY = b.comment("Дела войны своей колонии (ответ на вызов, мир, сдача, вассалы) через капитана, команды чата War n Taxes об этом только операторам").define("war_envoy", true);
        SKINS = b.comment("Свои скины жителей держав: вид по народу, профессии, рангу поселения и месту (в обычных колониях MineColonies не включаются)").define("citizen_skins", true);
        CONQUEST = b.comment("Захваченное поселение меняет знамёна и стражу").define("conquest", true);
        SIEGE_CAMPS = b.comment("Осадный лагерь у стен поселения, которое хотят отнять в войне").define("siege_camps", true);
        SIEGE_MEN = b.comment("Бойцов в осадном лагере").defineInRange("siege_men", 6, 0, 20);
        SIEGE_DAMAGE = b.comment("Разрушения при осаде: камни из лагеря и заряды сапёров ломают стены взрывами, после войны проломы заделывают").define("siege_damage", true);
        GAMES = b.comment("Игры арены у капитана столицы: бои со зверями, состязание лучников, конная сшибка").define("games", true);
        GAMES_PRIZE = b.comment("Приз за победу в игре арены").defineInRange("games_prize", 20, 0, 6400);
        VASSAL_ASK = b.comment("Доля подати, которую просят у колонии при предложении вассалитета через капитана, процентов").defineInRange("vassal_ask", 20, 1, 100);
        CHEST_STEP = b.comment("Сколько изумрудов за раз кладут в казну войны колонии и берут из неё у капитана").defineInRange("war_chest_step", 16, 1, 6400);
        GROW = b.comment("Новая столица (отделившийся город или замок) со временем растёт: новые дома и дворы за стеной, земля шире").define("capital_growth", true);
        GROW_DAYS = b.comment("Через сколько дней новая столица прибавляет ступень роста").defineInRange("capital_growth_days", 5, 1, 120);
        GROW_MAX = b.comment("Сколько ступеней роста у новой столицы").defineInRange("capital_growth_steps", 3, 0, 4);
        GROW_ROOM = b.comment("Сколько блоков земли сверх своей можно занять за ступень роста, если рядом нет соседей").defineInRange("capital_growth_room", 50, 0, 120);
        CANNONS = b.comment("Пушки Create Big Cannons на стенах столиц и у осадного лагеря (только если мод стоит)").define("cannons", true);
        SIEGE_SHOT_S = b.comment("Секунд между выстрелами осадного лагеря по стенам").defineInRange("siege_shot_s", 40, 5, 3600);
        SIEGE_MINE_S = b.comment("Секунд между вылазками сапёров с зарядом, 0 выключает").defineInRange("siege_mine_s", 150, 0, 3600);
        SIEGE_DAMAGE_MAX = b.comment("Сколько блоков одного поселения осада может выбить, пока их не починят").defineInRange("siege_damage_max", 600, 0, 5000);
        SIEGE_REPAIR = b.comment("Сколько блоков пролома в секунду заделывают после войны").defineInRange("siege_repair", 2, 1, 50);
        TREASURY = b.comment("Сокровищница в новых столицах: казна державы видна золотом и изумрудами, её можно ограбить").define("treasury_vault", true);
        TREASURY_PILE = b.comment("Сколько изумрудов казны показывает один золотой блок в сокровищнице").defineInRange("treasury_pile", 100, 1, 100000);
        INN = b.comment("Таверна в новых городах и столицах и трактирщик: ночлег, слухи, наёмники, кости").define("inn", true);
        INN_BED = b.comment("Цена ночлега в таверне, изумрудов").defineInRange("inn_bed", 4, 0, 1000);
        INN_DICE = b.comment("Сколько раз в день трактирщик играет в кости с одним гостем").defineInRange("inn_dice", 10, 0, 1000);
        GRAVES = b.comment("Погост за стеной новых поселений и плиты с именами погибших должностных лиц").define("graves", true);
        RIOTS = b.comment("Бунт на улицах: при большом недовольстве жители выходят на площадь и бьются со стражей").define("riots", true);
        RIOT_AT = b.comment("Недовольство поселения, с которого начинается бунт").defineInRange("riot_at", 80, 10, 100);
        RIOT_END = b.comment("Недовольство, ниже которого бунт расходится").defineInRange("riot_end", 50, 0, 99);
        RIOT_MEN = b.comment("Сколько бунтовщиков выходит на площадь").defineInRange("riot_men", 8, 1, 30);
        RIOT_BREAD = b.comment("Сколько хлеба надо дать зачинщику, чтобы унять толпу").defineInRange("riot_bread", 16, 1, 64);
        RIOT_GIFT = b.comment("Сколько изумрудов надо дать зачинщику, чтобы унять толпу").defineInRange("riot_gift", 12, 1, 64);
        EXODUS = b.comment("Сколько процентов простых жителей уходит из захваченного поселения (0 выключает)").defineInRange("conquest_exodus", 20, 0, 60);
        EXODUS_DAYS = b.comment("Через сколько дней в захваченное поселение приходят новые жители").defineInRange("conquest_settlers_days", 10, 1, 120);
        SECEDE = b.comment("Город или замок с долгим большим недовольством отделяется в новую державу отступников").define("secession", true);
        SECEDE_AT = b.comment("Недовольство, с которого идёт счёт дней до отделения").defineInRange("secession_unrest", 90, 30, 100);
        SECEDE_DAYS = b.comment("Сколько дней подряд недовольство должно держаться").defineInRange("secession_days", 5, 1, 60);
        DYNASTY = b.comment("Династии: у правителя дом, супруга и наследник, правители сменяются поколениями").define("dynasties", true);
        REIGN_DAYS = b.comment("Сколько игровых дней длится правление (к этому прибавляется до половины)").defineInRange("reign_days", 60, 5, 2000);
        PACTS = b.comment("Договоры держав: союз, торговля, брак династий").define("pacts", true);
        PACT_TRADE = b.comment("Сколько казны стоит королю-игроку торговый договор").defineInRange("pact_trade_cost", 60, 0, 5000);
        PACT_ALLY = b.comment("Сколько казны стоит союз").defineInRange("pact_ally_cost", 120, 0, 5000);
        PACT_WED = b.comment("Сколько казны стоит брак династий").defineInRange("pact_wed_cost", 200, 0, 5000);
        PACT_INCOME = b.comment("Доход казны в день от одного торгового договора").defineInRange("pact_trade_income", 12, 0, 500);
        AUDIENCE = b.comment("Сколько прошений в день разбирает король-игрок на приёме у советника (0 выключает)").defineInRange("audience_per_day", 2, 0, 10);
        TRUCE = b.comment("Шатёр перемирия у осаждённого поселения после нескольких дней осады: послы, гонец, мир через игрока").define("truce_tent", true);
        TRUCE_DAYS = b.comment("На какой день осады встаёт шатёр перемирия (при большом перевесе одной стороны раньше)").defineInRange("truce_after_days", 3, 0, 30);
        TRUCE_GIFT = b.comment("Сколько изумрудов просит каждый посол за согласие на мир").defineInRange("truce_gift", 16, 1, 64);
        HONOR_DUEL = b.comment("Поединок чести на арене столицы: без брони, оружие на выбор, ставка").define("honor_duel", true);
        DUEL_STAKE = b.comment("Ставка в поединке чести, изумрудов").defineInRange("duel_stake", 12, 0, 640);
        STEWARD = b.comment("Подать своей колонии (War n Taxes) забирают и долг гасят у банкира, разговором").define("steward", true);
        WNT_CHAT = b.comment("Оставить игрокам команды чата War n Taxes про подать (claimtax, checktax, taxdebt): по умолчанию только разговор с банкиром").define("wnt_chat_commands", false);
        BANK = b.comment("Банк у купца в городах, замках и столицах: вклад под процент, один счёт на все города").define("bank", true);
        BANK_RATE = b.comment("Процент по вкладу за игровой день, в десятых долях процента (5 это 0,5%)").defineInRange("bank_rate", 5, 0, 100);
        BANK_MAX = b.comment("Выше этой суммы вклад от процентов не растёт").defineInRange("bank_max", 2000, 0, 100000);
        STOCK_PRICES = b.comment("Цены рынка зависят от запасов: привёз много, цена упала").define("stock_prices", true);
        TRADE_TAX = b.comment("Налог державы со сделок на рынке, по её ставке налога").define("trade_tax", true);
        GATE_TOLL_ON = b.comment("Пошлина за вход в город для чужаков раз в день").define("gate_toll_on", true);
        GATE_TOLL = b.comment("Пошлина за вход, изумруды").defineInRange("gate_toll", 2, 0, 64);
        QUEST_ESCORT = b.comment("Задания проводить караван по дороге до другого поселения").define("quest_escort", true);
        ESCORT_AMBUSH = b.comment("Шанс засады на караван с провожатым за проверку раз в 10 секунд, проценты").defineInRange("escort_ambush", 20, 0, 100);
        ESCORT_FAIL_REP = b.comment("Сколько отношения теряется, если караванщик погиб в дороге").defineInRange("escort_fail_rep", 10, 0, 100);
        QUEST_CHAINS = b.comment("Цепочки заданий: после сданного задания житель может дать ещё 2-4 подряд, в конце премия").define("quest_chains", true);
        QUEST_CHAIN_CHANCE = b.comment("Шанс, что сданное задание начнёт цепочку, процентов").defineInRange("quest_chain_chance", 30, 0, 100);
        QUEST_BOSS_CHANCE = b.comment("Шанс чудовища у логова, процентов").defineInRange("quest_boss_chance", 15, 0, 100);
        QUEST_PARCEL = b.comment("Ратуша даёт задания отвезти груз в другой город").define("quest_parcel", true);
        QUEST_TAX = b.comment("Правитель и советник поручают игроку высокого ранга собрать налог с поселения").define("quest_tax", true);
        QUEST_TAX_RANK = b.comment("С какого ранга в державе доверяют сбор налога").defineInRange("quest_tax_rank", 3, 0, 7);
        QUEST_HUNT_RANGE = b.comment("Как далеко от земли поселения засчитывается охота на монстров, в блоках").defineInRange("quest_hunt_range", 200, 32, 2000);
        QUEST_LAIRS = b.comment("Задания разорить логово нечисти рядом с поселением").define("quest_lairs", true);
        QUEST_TRIALS = b.comment("С третьего ранга повышение через испытание, а не сразу").define("quest_rank_trials", true);
        QUEST_TRACKER_RIGHT = b.comment("Трекер заданий у правого края экрана (там миникарта JourneyMap), иначе у левого").define("quest_tracker_right", false);
        WARS = b.comment("Жизнь держав: казна, налоги с поселений, недовольство, отношения, войны и мир. Считается раз в игровой день по плану мира").define("realm_life", true);
        WAR_CHANCE = b.comment("Шанс в процентах за день, что две враждующие державы начнут войну").defineInRange("war_chance", 20, 0, 100);
        WAR_RANDOM = b.comment("Случайные войны: множитель шанса в процентах, 0 выключает. Шанс раз в неделю складывается из обстоятельств: граница, сила, голод, нрав правителя, обиды, зима").defineInRange("war_random", 100, 0, 500);
        WAR_BORDER = b.comment("На каком расстоянии между ближайшими поселениями державы считаются соседями, блоков").defineInRange("war_border", 3000, 200, 100000);
        WAR_HIRE = b.comment("Плата наёмнику-игроку от капитана воюющей державы, изумрудов, раз за войну").defineInRange("war_hire_pay", 25, 0, 10000);
        WAR_CALM = b.comment("Дар, которым игрок улаживает пограничный конфликт, изумрудов. Кого уважают обе державы, мирит даром").defineInRange("war_calm_gift", 40, 0, 10000);
        WAR_STIR = b.comment("Цена подмётного письма у ночного скупщика, изумрудов").defineInRange("war_stir_price", 15, 0, 10000);
        WAR_NEWS = b.comment("Новости держав в чат: войны, мир, бунты").define("realm_news_in_chat", true);
        WAR_PRISON = b.comment("Плен: игрок, павший от вражеского отряда, должен державе врага выкуп и приходит в себя в её камере").define("war_prison", true);
        WAR_RANSOM = b.comment("Выкуп из плена в изумрудах").defineInRange("war_ransom", 40, 1, 1000);
        DONATE = b.comment("Взнос в казну державы за один раз, в изумрудах").defineInRange("treasury_gift", 10, 1, 640);
        SQUADS = b.comment("Дружина: с ранга рыцаря капитан стражи даёт бойцов, которые идут за игроком").define("squads", true);
        SQUAD_KNIGHT = b.comment("Бойцов у рыцаря").defineInRange("squad_knight", 5, 0, 30);
        SQUAD_COUNCIL = b.comment("Бойцов у советника").defineInRange("squad_councillor", 10, 0, 30);
        SQUAD_DRAFT = b.comment("Сколько бойцов королю добавляет закон о призыве").defineInRange("squad_draft_bonus", 5, 0, 20);
        SQUAD_KING = b.comment("Бойцов у короля").defineInRange("squad_king", 20, 0, 40);
        STORY = b.comment("Сюжет: пролог у ворот, главы державы у правителя, советников и капитана, хроника в журнале").define("story", true);
        STORY_SCENE = b.comment("Пролог сценкой: житель сам подходит к игроку, который впервые вошёл в поселение").define("story_prologue_scene", true);
        QUEST_SHARED = b.comment("Охота и логова вместе: добыча игрока рядом идёт в счёт, награда делится поровну").define("quest_shared", true);
        PALACE_GATE = b.comment("Правитель столицы говорит только с теми, кого в городе знают (отношение от знакомого или ранг от гостя)").define("palace_by_standing", true);
        DUEL_HEALTH = b.comment("Здоровье бойца капитана в поединке на звание рыцаря").defineInRange("duel_health", 60, 20, 400);
        DUEL_DAMAGE = b.comment("Урон бойца капитана за удар (в половинках сердца)").defineInRange("duel_damage", 5, 1, 40);
        MARKET = b.comment("Рынок: у старосты гильдии товары по местным ценам, своё дёшево, привозное дорого").define("market", true);
        CARAVANS = b.comment("Караваны на дорогах держав рядом с игроком").define("caravans", true);
        CARAVAN_CHANCE = b.comment("Шанс встретить караван в процентах, проверка раз в 10 секунд у дороги днём").defineInRange("caravan_chance", 12, 0, 100);
        CARAVAN_PAUSE = b.comment("Не чаще одного каравана на игрока за столько минут").defineInRange("caravan_pause_minutes", 10, 1, 600);
        CARAVAN_CART = b.comment("Лошадь с повозкой в караване вместо одной ламы").define("caravan_cart", true);
        CARAVAN_GUARDS = b.comment("Охранников у каравана").defineInRange("caravan_guards", 2, 0, 6);
        CARAVAN_HONOR = b.comment("Сколько чести теряет грабитель каравана").defineInRange("caravan_rob_honor", 5, 0, 100);
        CARAVAN_REP = b.comment("Сколько отношения теряет грабитель во всех поселениях державы").defineInRange("caravan_rob_standing", 40, 0, 1000);
        CARAVAN_FINE = b.comment("Штраф за ограбленный караван").defineInRange("caravan_rob_fine", 40, 0, 1000);
        LOANS = b.comment("Заём изумрудами у старосты гильдии и советников").define("loans", true);
        LOAN = b.comment("Размер займа").defineInRange("loan_size", 30, 1, 640);
        LOAN_RATE = b.comment("Сколько процентов сверху надо вернуть").defineInRange("loan_rate", 10, 0, 100);
        LOAN_DAYS = b.comment("Через сколько дней невозвращённый заём становится долгом перед законом").defineInRange("loan_days", 10, 1, 100);
        WORKSHOPS = b.comment("Доля в мастерской у мастера гильдии: доход каждый день").define("workshops", true);
        WORKSHOP_PRICE = b.comment("Цена доли в мастерской").defineInRange("workshop_price", 120, 1, 6400);
        HOMES = b.comment("Свой дом в поселении: у дома сундуки игрока не считаются городскими").define("homes", true);
        HOME_PRICE = b.comment("Цена права на дом").defineInRange("home_price", 80, 1, 6400);
        HOME_RADIUS = b.comment("Сколько блоков вокруг отмеченного места считается домом").defineInRange("home_radius", 8, 2, 32);
        FAITH = b.comment("Задания жреца: милостыня за благословение").define("faith", true);
        ARENA = b.comment("Арена в столице: три круга боёв у капитана стражи").define("arena", true);
        ARENA_FEE = b.comment("Взнос за выход на арену").defineInRange("arena_fee", 5, 0, 640);
        ARENA_PRIZE = b.comment("Приз за три круга").defineInRange("arena_prize", 30, 0, 6400);
        CRESTS = b.comment("Герб игрока: знамя из рук у капитана стражи, его несёт дружина").define("crests", true);
        CITY_SOUNDS = b.comment("Звуки города: колокол, рынок, кузница").define("city_sounds", true);
        WALL_GUARDS = b.comment("Часовые на башнях и у ворот и дозор на улицах, пока игрок рядом").define("wall_guards", true);
        WALL_GUARD_MAX = b.comment("Не больше стольких часовых на башнях одного поселения").defineInRange("wall_guards_max", 10, 0, 40);
        THRONE = b.comment("Тронный помост под навесом на дворцовой площади столицы (только в новых столицах)").define("throne_dais", true);
        QUEST_BOOK = b.comment("Книга квестов спрашивает, что открыть: квесты сборки или дела королевств").define("quest_book_choice", true);
        COUPS = b.comment("Переворот: вторая дорога к трону. Сторонники среди жителей и стражи, потом бой за дворец").define("coups", true);
        COUP_RANK = b.comment("С какого ранга в державе можно собирать сторонников").defineInRange("coup_rank", 3, 0, 8);
        COUP_SUPPORT = b.comment("Сколько сторонников нужно, чтобы поднять восстание").defineInRange("coup_support", 12, 1, 200);
        COUP_BETRAY = b.comment("Шанс в процентах, что незнакомый житель донесёт о заговоре").defineInRange("coup_betray", 20, 0, 100);
        COUP_FINE = b.comment("Штраф за раскрытый заговор; за проигранное восстание втрое больше").defineInRange("coup_fine", 40, 0, 10000);
        COUP_GUARD = b.comment("Сколько защитников дворца надо одолеть").defineInRange("coup_guard", 10, 1, 60);
        COUP_HONOR = b.comment("Сколько чести теряет тот, кто взял трон силой").defineInRange("coup_honor", 10, 0, 100);
        COUP_UNREST = b.comment("На сколько растёт недовольство в поселениях державы после переворота").defineInRange("coup_unrest", 30, 0, 90);
        OATHS = b.comment("Присяга своей колонией: держава даёт гарнизон, колония платит подать").define("oaths", true);
        OATH_TAX = b.comment("Подать вассальной колонии в день, изумруды").defineInRange("oath_tax", 4, 0, 1000);
        OATH_GUARDS = b.comment("Сколько воинов державы стоит в колонии вассала").defineInRange("oath_guards", 4, 0, 16);
        SEA_ROUTES = b.comment("Морские пути между портами: корабли с товаром и проезд за плату").define("sea_routes", true);
        SEA_FARE = b.comment("Плата за проезд морем на каждые 500 блоков пути, изумруды").defineInRange("sea_fare", 3, 0, 1000);
        PALACE = b.comment("Большой дворец с тронным залом в новых столицах вместо помоста на площади").define("grand_palace", true);
        ROYAL_CASTLE = b.comment("Замок короля в новых столицах: куртины с башнями, большой зал с троном, кухня, покои, совет, казна, темница, конюшня, кузница. Ратуша тогда стоит рядом на главной улице").define("royal_castle", true);
        LANDMARKS = b.comment("Храм, часовня и арена в новых поселениях: здания по своим проектам, у каждого народа свои").define("landmarks", true);
        UNIQUE_SHAPES = b.comment("Свой контур стен у каждого нового поселения: формы в мире не повторяются. Выключить, чтобы вернуть общие контуры по видам").define("unique_shapes", true);
        TOURNEY_DAYS = b.comment("Турнир на арене раз в столько дней: пять кругов и тройной приз (0 выключить)").defineInRange("arena_tourney_days", 5, 0, 365);
        TAX_WEALTH = b.comment("Налог с построенного поселения зависит от числа построек и счастья жителей").define("tax_by_wealth", true);
        TAX_WNT = b.comment("Построенные поселения платят державе тот налог, который их колонии начислил War n Taxes (постройки, счастье, стража); в рейд и войну колоний не платят").define("tax_from_colonies", true);
        TAX_WNT_SHARE = b.comment("Какая доля налога War n Taxes идёт в казну при ставке 10, в процентах").defineInRange("tax_from_colonies_share", 100, 1, 1000);
        DUEL_CAPTAIN = b.comment("На звание рыцаря выходит сам капитан стражи, а не его боец").define("duel_captain", true);
        HOME_BUILD = b.comment("Цена готового дома, который город ставит игроку на его месте (0 выключить)").defineInRange("home_build_price", 60, 0, 6400);
        RIVALS = b.comment("Соперник: житель державы, который идёт по рангам вместе с игроком").define("rivals", true);
        RIVAL_CHANCE = b.comment("Шанс в день, что соперник получит следующий ранг, в процентах").defineInRange("rival_chance", 10, 0, 100);
        SHIPS = b.comment("Корабли горожан у пристаней портов").define("npc_ships", true);
        SHIP_CHANCE = b.comment("Шанс раз в 10 секунд, что у пристани рядом с игроком отчалит лодка, в процентах").defineInRange("npc_ship_chance", 30, 0, 100);
        STORY_AFTER = b.comment("Хроника после коронации: король собирает Высокую Корону из трёх осколков").define("story_after_crown", true);
        ARENA_BET = b.comment("Ставка на себя на арене, изумруды: при победе возвращается вдвое (0 выключить)").defineInRange("arena_bet", 10, 0, 1000);
        COURT = b.comment("Двор короля: советы и поручения советников, улучшение поселений из казны").define("court", true);
        COURT_BUILD = b.comment("Сколько казны стоит приказ улучшить одну постройку").defineInRange("court_build_cost", 60, 0, 100000);
        RAID_HELP = b.comment("Помощь при рейде на поселение: награда тем, кто бил налётчиков").define("raid_help", true);
        RAID_REWARD = b.comment("Изумрудов за каждого убитого налётчика при обороне поселения").defineInRange("raid_reward", 2, 0, 100);
        CULTURE = b.comment("Бонус культуры на земле державы, где игрок принят: север стойкость, срединные земли удача, пустыня скорость").define("culture_bonus", true);
        CULTURE_RANK = b.comment("С какого ранга в державе действует бонус её культуры").defineInRange("culture_bonus_rank", 2, 0, 8);
        MERCS = b.comment("Наёмники: глава торговой гильдии нанимает бойцов за изумруды без ранга").define("mercenaries", true);
        MERC_PRICE = b.comment("Цена одного наёмника, изумруды").defineInRange("mercenary_price", 24, 1, 10000);
        MERC_MAX = b.comment("Сколько наёмников можно держать сверх своей дружины").defineInRange("mercenary_max", 3, 0, 20);
        HARDER = b.comment("Сила врагов по сложности игры: на лёгкой воины слабее, на сложной сильнее").define("difficulty_scaling", true);
        HELP_CALM = b.comment("На сколько сделанное задание снижает недовольство в поселении").defineInRange("help_calms_unrest", 1, 0, 20);
        HELP_HAPPY = b.comment("На сколько дней сделанное задание поднимает счастье жителей поселения (0 выключить)").defineInRange("help_happy_days", 3, 0, 30);
        PVP_WAR = b.comment("Игроки двух держав бьют друг друга, только если державы воюют; своих бить нельзя. Игроков без державы правило не касается").define("pvp_only_at_war", true);
        RAID_WAR = b.comment("Рейд War n Taxes на колонию только в войну держав, на города NPC тоже").define("raids_only_at_war", true);
        RAID_NEWBIE = b.comment("Колония игрока без державы меньше стольких жителей от рейдов защищена").defineInRange("raid_newbie_citizens", 12, 0, 500);
        PROCLAIM_CITIZENS = b.comment("Сколько жителей нужно колонии, чтобы провозгласить своё королевство").defineInRange("proclaim_citizens", 25, 1, 500);
        PROCLAIM_HONOR = b.comment("Сколько чести нужно для своего королевства").defineInRange("proclaim_honor", 50, 0, 1000);
        COLONY_ATTACKS = b.comment("Держава шлёт отряд на колонию своего врага: того, кто у неё в розыске или воюет с ней").define("colony_attacks", true);
        COLONY_ATTACK_CHANCE = b.comment("Шанс такого похода в день, проценты").defineInRange("colony_attack_chance", 15, 0, 100);
        COLONY_ATTACK_SIZE = b.comment("Сколько воинов в отряде").defineInRange("colony_attack_size", 6, 1, 40);
        COUNCIL = b.comment("Совет при короле-игроке: войну объявляет голосование совета, мир идёт переговорами").define("council", true);
        FAMINE = b.comment("Шанс неурожая в державе за день, в десятых долях процента (0 выключить)").defineInRange("famine_chance", 15, 0, 1000);
        GRAIN_COST = b.comment("Сколько казны стоит закупить зерно и снять голод").defineInRange("grain_cost", 80, 0, 100000);
        REALM_CREST = b.comment("Герб державы: свой узор на знамёнах её поселений").define("realm_crest", true);
        QUEST_HUD = b.comment("Плашка с заданиями королевств на экране во время игры").define("quest_tracker_hud", false);
        BANDITS = b.comment("Засады бандитов на дорогах между поселениями").define("road_bandits", true);
        BANDIT_CHANCE = b.comment("Шанс засады в процентах, проверка раз в 10 секунд на дороге").defineInRange("road_bandit_chance", 8, 0, 100);
        BANDIT_PAUSE = b.comment("Не чаще одной засады на игрока за столько минут").defineInRange("road_bandit_pause_minutes", 20, 1, 600);
        BANDIT_SAFE = b.comment("Ближе стольких блоков от земли поселения засад нет").defineInRange("road_bandit_safe_distance", 150, 0, 2000);
        BANDIT_REP = b.comment("Сколько отношения ближайшего поселения даёт убитый бандит").defineInRange("road_bandit_standing", 1, 0, 50);
        QUEST_ARROW = b.comment("Стрелка и расстояние до цели задания в трекере на экране").define("quest_arrow", true);
        QUEST_LETTER_DIST = b.comment("Самое дальнее поселение, куда могут послать с письмом, в блоках").defineInRange("quest_letter_distance", 6000, 500, 30000);
        b.pop();

        b.push("messages");
        TITLES = b.comment("Надпись при входе на территорию и выходе").define("border_titles", true);
        TALK = b.comment("Разговор с жителем города NPC по правому клику (свой экран с вариантами ответа)").define("talk", true);
        MAP_MARKS = b.comment("Значки поселений на карте JourneyMap. DISCOVERED: только открытые игроками, ALL: все сразу, OFF: без значков").defineEnum("map_marks", Marks.DISCOVERED);
        MAP_BORDERS = b.comment("Граница земли поселения на карте JourneyMap цветом нации").define("map_borders", true);
        b.pop();

        SPEC = b.build();
    }

    private Cfg() {}

    public static ModConfigSpec.IntValue STALL_PRICE, STALL_DEMAND, STALL_MARGIN, STALL_STOCK, GUILD_FEE, SQUAD_WAGE, SQUAD_HEAL_DAYS, DUEL_STAKE, SIEGE_MEN, SIEGE_SHOT_S, SIEGE_MINE_S, SIEGE_DAMAGE_MAX, SIEGE_REPAIR, TREASURY_PILE, INN_BED, INN_DICE, RIOT_AT, RIOT_END, RIOT_MEN, RIOT_BREAD, RIOT_GIFT, TRUCE_DAYS, TRUCE_GIFT, EXODUS, EXODUS_DAYS, SECEDE_AT, SECEDE_DAYS, REIGN_DAYS, PACT_TRADE, PACT_ALLY, PACT_WED, PACT_INCOME, AUDIENCE, GAMES_PRIZE, VASSAL_ASK, CHEST_STEP, GROW_DAYS, GROW_MAX, GROW_ROOM;
    public static ModConfigSpec.BooleanValue SQUAD_LIFE, HONOR_DUEL, SIEGE_CAMPS, CONQUEST, ENVOY, SIEGE_DAMAGE, TREASURY, INN, GRAVES, RIOTS, TRUCE, SECEDE, DYNASTY, PACTS, CANNONS, GAMES, GROW;

    // команды чата War n Taxes про подать: игрокам только если разрешено в настройках, операторам всегда
    public static boolean wntChat(net.minecraft.commands.CommandSourceStack src) {
        if (src.hasPermission(2)) return true;
        try {
            return WNT_CHAT.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
