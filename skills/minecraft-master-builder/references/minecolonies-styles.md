# Режим "совместимо с MineColonies"

Когда игрок просит здание для колонии (хижину профессии, жилой дом, ратушу, стену, декор в стиле колонии) или говорит, что строит рядом с колонией. Блоки модов разрешены (режим сборки), вывод в `.blueprint` с хижиной-якорем. Цифры ниже из 9374 чертежей MineColonies 1.1.1368 в сборке; полные таблицы по каждому стилю и каждой хижине в `minecolonies-data.md` (генерирует `scripts/dev/mc_styles.py`).

## 1. Как MineColonies понимает здание
- **Хижина** (блок `minecolonies:blockhut<профессия>`, свойство `facing`) это якорь. В чертеже её позиция записана как `primary_offset`; при постройке строитель совмещает чертёж так, чтобы хижина встала туда, где игрок её поставил. В 96% чертежей сборки `primary_offset` совпадает с блоком хижины.
- В хижине лежит блок-сущность с id colonybuilding и полем `blueprintDataProvider`: углы чертежа относительно хижины (`corner1`, `corner2`), имя файла, стиль (`pack`) и метки `posTagMap`. `mcb.Build.hut()` пишет это сам.
- **Уровни 1-5:** отдельные файлы `<здание><уровень>.blueprint` (`residence1` ... `residence5`), у 97% зданий **габарит одинаковый на всех уровнях**: уровень добавляет этажи внутри объёма, отделку, мебель, а не расширяет участок. Таверна (`tavern`) и надвратная башня (`gatehouse`) имеют 3 уровня.
- Варианты одного здания в стиле: префикс `alt` (`altresidence1`), другие названия (`grachtenpand` в средневековых стилях это узкий городской дом с хижиной `citizen`).
- Папки внутри стиля: `fundamentals` (ратуша, жильё, строитель, склад, повар, больница, лесоруб, шахтёр), `agriculture` (horticulture, husbandry), `craftsmanship` (carpentry, luxury, masonry, metallurgy, storage), `education`, `military`, `mystic`, `infrastructure` (дороги, мосты, стены, фонари), `decorations`, `walls`. Это подборка для инструмента сборки, на работу здания не влияет.
- **Метки** (`posTagMap`): `groundlevel` (уровень земли), `sit`, `sit_in`, `sit_out`, `stand_in`, `stand_out`, `work`, `leisure` (где жители сидят, стоят, работают), `fishing`, `archer`, `knight`, `gate` и др. Метка `groundlevel` в 35% чертежей; чаще всего земля на 0-2 блока выше низа чертежа (фундамент уходит в землю).

## 2. Блоки подстановки Structurize
- `structurize:blocksubstitution`: "оставить как в мире" (не трогать то, что там уже есть). Им заполняют пустоту вокруг здания в объёме чертежа, чтобы строитель не срывал рельеф.
- `structurize:blocksolidsubstitution`: "любой твёрдый блок" (строитель ставит местную землю или камень, если там воздух). Фундамент и подсыпка под землёй.
- `structurize:blockfluidsubstitution`: "местная жидкость" (вода у причалов, рвов).
- `structurize:blocktagsubstitution`: блок с меткой для `posTagMap`.
- В ванильном `.nbt` этих блоков быть не должно (их нет без мода). В режиме совместимости с колонией используй их в `.blueprint` вместо воздуха вокруг здания и вместо грунта под ним.

## 3. Габариты: держись размеров стиля
Медианы по всем 23 стилям (короткая x длинная сторона x высота); полный список хижин в `minecolonies-data.md`.

| Здание | Хижина | Типичный участок | Высота |
|---|---|---|---|
| Ратуша | `minecolonies:blockhuttownhall` | 26x31 (14-40 x 19-43) | 28 |
| Жилой дом | `minecolonies:blockhutcitizen` | 13x15 (8-20 x 11-29) | 16 |
| Строитель | `minecolonies:blockhutbuilder` | 12x15 | 16 |
| Склад | `minecolonies:blockhutwarehouse` | 20x24 | 18 |
| Курьер | `minecolonies:blockhutdeliveryman` | 9x13 | 11 |
| Повар (ресторан) | `minecolonies:blockhutcook` | 16x19 | 16 |
| Пекарь | `minecolonies:blockhutbaker` | 13x15 | 17 |
| Лесоруб | `minecolonies:blockhutlumberjack` | 12x17 | 13 |
| Шахтёр | `minecolonies:blockhutminer` | 17x18 | 20 |
| Фермер | `minecolonies:blockhutfarmer` | 15x18 | 16 |
| Рыбак | `minecolonies:blockhutfisherman` | 16x20 | 15 (у воды) |
| Кузнец | `minecolonies:blockhutblacksmith` | 13x18 | 15 |
| Таверна | `minecolonies:blockhuttavern` | 13x16 | 19 |
| Больница | `minecolonies:blockhuthospital` | 16x17 | 17 |
| Школа | `minecolonies:blockhutschool` | 13x17 | 17 |
| Библиотека | `minecolonies:blockhutlibrary` | 20x24 | 21 |
| Университет | `minecolonies:blockhutuniversity` | 25x32 | 22 |
| Казарма | `minecolonies:blockhutbarracks` | 23x31 | 21 (внутри 4 башни `minecolonies:blockhutbarrackstower`) |
| Сторожевая башня | `minecolonies:blockhutguardtower` | 9x11 | 20 |
| Надвратная башня | `minecolonies:blockhutgatehouse` | 9x19 | 20 |

Сторона входа с хижиной не связана: в чертежах сборки хижины смотрят на все 4 стороны почти поровну. Вход делай к улице, а поворот здания игрок задаёт в инструменте сборки.

## 4. Где ставить хижину
- Внутри здания, на уровне пола первого этажа (обычно 1 блок над полом, на полу или на столе у входа), рядом с рабочим местом профессии: у верстака строителя, у печей пекаря, у стойки таверны. Медиана высоты хижины над низом чертежа 2-5 блоков, у ратуши и шахтёра выше из-за фундамента.
- Не за стеной и не в потолке: житель должен дойти до неё. Не на краю чертежа (снаружи чертежа нельзя).
- Перед хижиной 1 свободный блок, игроку нужно её открыть.
- Вход в здание ведёт к хижине без прыжков: двери на уровне дорожки, ступени `*_stairs` или плиты.

## 5. Стили сборки и как в них попасть
Названия как в игре (в скобках папка). Приоритет скилла: средневековые и пустынные.

**Средневековые** (палитры почти одинаковы, отличается дерево):
- Medieval Oak (`medievaloak`): булыжник 18%, дубовые брёвна 11%, каменный кирпич 9%, дубовые ступени, кровля `domum_ornamentum:shingle` (глина из `domum_ornamentum:brick_extra`, `domum_ornamentum:red_brick_extra`), стены `domum_ornamentum:plain` с бумажным центром `domum_ornamentum:paper_extra`. Альтернативная ратуша замок, обычная поместье.
- Medieval Spruce (`medievalspruce`), Medieval Birch (`medievalbirch`), Medieval Dark Oak (`medievaldarkoak`): то же с елью, берёзой (диорит), тёмным дубом (андезит).
- Nordic Spruce (`nordic`): ель 25% досок и 16% брёвен, булыжник, кровля DO из `minecraft:spruce_planks` и `domum_ornamentum:brown_brick_extra`, мало камня, длинные дома.
- Shire (`shire`): дуб, булыжник, землянки в холмах, круглые двери, зелёная кровля `domum_ornamentum:green_brick_extra`.
- Fortress (`fortress`): каменный кирпич 35%, тёмный дуб, решётки, всё внутри стен, без дыр.
- Caledonia (`caledonia`): каменный кирпич, полированный диорит, ель, синяя кровля `domum_ornamentum:blue_cobblestone_extra`, плотная городская застройка.
- Colonial (`colonial`, стиль по умолчанию), Original (`original`): ранняя промышленная эпоха и классика мода.

**Пустынные:**
- Desert Oasis (`sandstone`): `minecraft:cut_sandstone` 15%, `domum_ornamentum:sand_stone_bricks` 11%, `domum_ornamentum:sand_bricks` 6%, `minecraft:jungle_planks` 6% (балки, двери), терракота, пальмы из `minecraft:jungle_leaves`, ступени и плиты DO из песчаника (`domum_ornamentum:vanilla_stairs_compat` с материалом `domum_ornamentum:sand_stone_bricks`), колонны `domum_ornamentum:squarepillar` из резного песчаника, вода в бассейнах. Плоские крыши, купола.
- Lost Mesa City (`lostcity`): акация, терракота (красная, жёлтая), кровля из `minecraft:oak_wood`, фахверк `domum_ornamentum:double_crossed` с терракотой, руины.
- Space Wars (`spacewars`): песчаник, гладкий песчаник, чёрный бетон, кактусовые DO, крупные формы.
- Incan (`incan`): булыжник, андезит, ель, соломенная кровля `domum_ornamentum:wheat_extra`, террасы на склонах.
- Ancient Athens (`ancientathens`): бежевые и кремовые кирпичи DO (`domum_ornamentum:beige_bricks`, `domum_ornamentum:cream_stone_bricks`), плоская черепица `domum_ornamentum:shingle_flat_lower`, колонны `domum_ornamentum:squarepillar`.

**Прочие:** Urban Savanna (`acacia`), Urban Birch (`birch`), Pagoda (`pagoda`: дуб, кровля `domum_ornamentum:shingle` из соломы `domum_ornamentum:wheat_extra`, бумажные стены `domum_ornamentum:framed`), Jungle Treehouse (`jungle`), Dark Oak Treehouse (`darkoak`), Cavern (`cavern`: камень и каменный кирпич под землёй), Stalactite Caves (`truedwarven`), Warped Netherlands (`warped`: незерак, искажённые доски).

## 6. Как спроектировать здание "в стиле колонии"
1. Узнай стиль колонии игрока (или выбери по биому: равнины и лес средневековые, тайга Nordic или Medieval Spruce, пустыня Desert Oasis, меза Lost Mesa City, вишнёвая роща Pagoda).
2. Возьми габарит из таблицы для этой хижины (медиана стиля в `minecolonies-data.md`), не больше максимума: строитель и участок колонии на это рассчитаны.
3. Палитра: первые 8-10 блоков стиля в тех же пропорциях (основной камень, дерево каркаса, ступени, кровля DO с тем же материалом). Это главное, что делает здание "своим" рядом с готовыми.
4. Кровля и стены из Domum Ornamentum, как в стиле: `domum_ornamentum:shingle` с материалом стиля, фахверк `domum_ornamentum:plain` или `domum_ornamentum:double_crossed`; см. `mods/domum-ornamentum.md` про слоты материалов.
5. Хижина внутри у рабочего места, `b.hut('baker', x, y, z, facing='south', ground_y=..., pack='Medieval Oak')`.
6. Вокруг здания в объёме чертежа `structurize:blocksubstitution`, под полом и в фундаменте `structurize:blocksolidsubstitution`.
7. Сделай 5 уровней в одном габарите: 1 простой (стены, крыша, хижина, минимум мебели), 2-3 больше комнат и мебели, 4-5 полная отделка, сад, декор. Для жилого дома число кроватей растёт с уровнем (обычно уровень = число жителей).
8. Сохрани `save_blueprint('<здание><уровень>.blueprint')` в папку стиля с `pack.json` (`mcb.write_style_pack`). Свой стиль лучше назвать отдельно, а не подменять чертежи мода.
9. Проверка: `validate.py --mode pack`, превью, в игре инструмент сборки покажет призрак здания.

## 7. Ошибки
- Здание больше участка стиля: перекрывает соседей и дороги колонии.
- Хижина снаружи или замурована: колония не находит здание.
- Разные габариты у уровней: при улучшении строитель сносит и строит соседние блоки, ломая рельеф.
- Ванильный воздух вокруг здания вместо подстановки: строитель вырубит холм и деревья в объёме.
- Палитра не из стиля: здание выглядит чужим среди готовых.
