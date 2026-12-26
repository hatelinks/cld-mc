# Текстуры 32x для модов сборки (25.12)

Решение владельца (26.12, анкета): готовые паки не ставить, делать свой пак в стиле Faithful скриптом, потом вручную править самое заметное; все моды из списка, блоки, предметы и интерфейсы (мобов и жителей колоний не трогать). Свой пак: `textures32/`, раздел ниже.

В сборке включены Faithful 32x 1.21.1 (только ваниль: namespace `minecraft`) и Improved Create 32x 0.06 (только `create` и 1 текстура `createaddition`). Остальные моды рисуются в 16x. Подсчёт сделан по jar из `mods` копии на Маке (`tc — копия`, 137 jar, вложенные jar тоже) и паков из её `resourcepacks`.

Столбцы: «16x блоки и предметы» это `textures/block` и `textures/item` шириной 16 (их видно больше всего), «покрыто» это сколько из них уже заменяют включённые паки, «GUI и мобы» остальные текстуры мода (интерфейс, сущности, частицы), их перерисовывать во вторую очередь.

## Готовые паки 32x под 1.21.1

Под Faithful 32x на 1.21.1 почти ничего нет. Проект Faithful Mods (faithfulmods.net, github Faithful-Mods) закрыт: репозиторий сайта в архиве. Faithful 32x Modded и Not Enough Pixels на CurseForge только до 1.12.2.

| Пак | Что покрывает | Версия | Стиль, совместимость с Faithful | Ссылка |
|---|---|---|---|---|
| Improved Create 32x | Create (820 из 821 блоков и предметов) | 1.21.1 | под Faithful, уже стоит | modrinth.com/resourcepack/improved-create-32x |
| Upscaled Supplementaries 32x | Supplementaries | 1.21.1, обновлён 08.2026, MIT | апскейл оригинала, не Faithful; полноту не проверяли (не скачивали) | modrinth.com/resourcepack/upscaled-supplementaries-32x |
| X-Mods-Resources | 225 модов, из наших: farmersdelight, quark, supplementaries, amendments, mysticalagriculture, minecolonies, sophisticatedbackpacks, sophisticatedcore, waystones, domum_ornamentum, moonlight, naturescompass, yungscavebiomes, create | файл 1.21.8, но текстуры по модам 1.20.1 (новых предметов нет) | апскейл ИИ, не Faithful, смотрится иначе | curseforge.com/minecraft/texture-packs/x-mods-resources |
| Faithful 32x AppleSkin Addon | значки AppleSkin в HUD | 1.21.1 и новее | Faithful | modrinth.com/resourcepack/faithful-32x-appleskin-addon |
| Faithfuled JEI | интерфейс JEI | только 1.20.1, ARR | Faithful | modrinth.com/resourcepack/faithfuled-jei |
| Aetas Ferrea (Farmer's Delight, MineColonies) | FD, MineColonies | 1.20.1 | реализм как Patrix, не Faithful | modrinth.com/resourcepack/aetas-ferrea-farmers-delight-integration |
| Quark 32x | Quark | 1.10 (2016) | устарел | curseforge.com/minecraft/texture-packs/quark-32x |
| Knalli's 32xD | Create, Crafts & Additions | 2021, старый Create | свой стиль | curseforge.com/minecraft/texture-packs/knallis-32xd-texture-pack |

Для остальных модов сборки (Mystical Agriculture, Storage Drawers, Sophisticated Storage, MineColonies в Faithful-стиле, Burnt, Create Food, аддоны Create, Aeronautics, Tom's, FTB Quests, Jade, JourneyMap) готовых паков 32x под 1.21.1 не нашлось (поиск Modrinth API и CurseForge через веб-поиск, 25.12).

## Что остаётся в 16x (по namespace)

| Namespace | Мод (jar) | 16x блоки и предметы | покрыто | GUI и мобы |
|---|---|---|---|---|
| createfood | Create Food 3.0.0 | 1776 | 0 | 242 |
| create | Create 6.0.10 | 821 | 820 | 210 (188 покрыто) |
| supplementaries | Supplementaries 4.0.2 | 766 | 0 | 359 |
| mysticalagriculture | Mystical Agriculture 8.0.29 | 594 | 0 | 25 |
| quark | Quark 4.1 | 543 | 0 | 522 |
| burnt | Burnt 1.10.5.4 | 418 | 0 | 737 |
| farmersdelight | Farmer's Delight 1.3.4 | 348 | 0 | 80 |
| minecolonies | MineColonies 1.1.1368 | 291 | 0 | 7317 (почти всё скины жителей) |
| sophisticatedstorage | Sophisticated Storage | 269 | 0 | 72 |
| storagedrawers | Storage Drawers 13.11.4 | 251 | 0 | 7 |
| structurize | Structurize | 201 | 0 | 84 |
| veggiesdelight | Veggies Delight | 170 | 0 | 0 |
| burnt_additions | Burnt | 153 | 0 | 328 |
| createcafe | Create Cafe | 145 | 0 | 5 |
| createthrusters | Gadgets & Gizmos | 145 | 0 | 79 |
| simulated | Create Aeronautics (Simulated) | 112 | 0 | 40 |
| create_things_and_misc | Create Things and Misc | 91 | 0 | 25 |
| createaddition | Create Crafts & Additions | 91 | 1 | 11 |
| create_confectionery | Create Confectionery | 88 | 0 | 10 |
| sophisticatedbackpacks | Sophisticated Backpacks | 81 | 63 (CreateSophBackpacks) | 2 |
| create_connected | Create Connected | 61 | 0 | 1 |
| mysticalagradditions | Mystical Agradditions | 55 | 0 | 0 |
| aeroworks | Aeroworks | 52 | 0 | 9 |
| domum_ornamentum | Domum Ornamentum | 51 | 0 | 2 |
| aeronautics | Create Aeronautics | 47 | 0 | 26 |
| create_submarine (+ high_seas 19) | Create Submarine | 61 | 0 | 14 |
| yungscavebiomes | YUNG's Cave Biomes | 39 | 0 | 11 |
| tracks (+ trackwork 2) | Tracks | 39 | 0 | 1 |
| createpropulsion | Create Propulsion | 36 | 0 | 37 |
| bellsandwhistles | Bells & Whistles | 33 | 0 | 0 |
| explorerscompass, naturescompass | компасы | 32 + 32 | 0 | 0 |
| create_enchantment_industry | Enchantment Industry | 31 | 0 | 9 |
| create_winery | Create Winery | 30 | 0 | 17 |
| toms_storage | Tom's Storage | 23 | 0 | 66 (62 покрыто Create Style Interface) |
| waystones | Waystones | 21 | 0 | 52 |
| ftbquests | FTB Quests | 19 | 3 | 65 (55 покрыто) |
| createornithopterglider | Ornithopter Glider | 18 | 0 | 19 |
| moonlight | Moonlight | 15 | 0 | 45 |
| прочие меньше 15 | compactflap 11, stockmarket 11, sophisticatedcore 11 (6 покрыто), createrailwaysnavigator 10, create_dragons_plus 9, create_power_loader 8, create_aquatic_ambitions 7, integrated_stronghold 6, offroad 5, copycats 4, amendments 4, ftblibrary 4, idas 4, create_train_parts 2, dragonlib 1, tradeworks 1 | около 100 | 0 | |

Итого без 32x около 7800 текстур блоков и предметов (из них 1776 Create Food), плюс интерфейсы и мобы. Только интерфейс и без блоков: JEI, Jade, JourneyMap, Curios, Polymorph, Corpse, Dynamic FPS и другие библиотеки (частично покрыты Create Style Interface). Наши моды своих текстур блоков не имеют, у ресурспака сборки свои фоны квестов.

Около 1000 текстур модов уже 32x и больше (свои у Create и аддонов, Mystical Agriculture 155, Tradeworks 31): их не трогать.

## Как пересчитать
Скрипт был одноразовый: пройти jar в `mods` (и вложенные `META-INF/jarjar/*.jar`), для `assets/<ns>/textures/{block,item}/*.png` прочитать ширину из заголовка PNG (байты 16-20), сравнить путь с путями в zip включённых ресурспаков.

## Свой пак cld_textures32 (`textures32/`)

`textures32/make_pack.py` (Python 3, Pillow, numpy) делает ресурспак из jar модов и Faithful 32x, сборка `MODS=папка_с_jar FAITHFUL=путь/к/Faithful.zip LIBS=... textures32/build.sh` (ванильные 16x берутся из `client-*-extra.jar` в LIBS). Готовый zip в репозиторий и релизы не кладём (это переработка чужих текстур), он лежит в папке проекта `textures/`. Пак ставить в options.txt выше Faithful.

Как увеличивается каждая текстура (счётчики по видам в `dist/stats.json`):
- `copy` и `recolor`: текстура мода совпадает с ванильной целиком или это перекраска (та же форма, яркость меняется так же, корреляция выше 0.93). Берём рисунок Faithful и переносим на цвета мода по яркости. Около 470 текстур.
- `parts`: часть пикселей совпадает с ванильной текстурой на тех же местах (от 32 пикселей и не меньше 5 разных цветов, иначе Faithful добавит шум на ровную заливку). Эти места из Faithful, остальное апскейлом. Около 1300.
- `scale`: свой апскейл пиксель-арта: диагонали как в Scale2x, половина пикселя у близкого по цвету соседа берёт четверть его цвета (мягче переходы), у предметов внутренняя половина тёмного контура светлеет (контур тоньше, как в Faithful). Около 7800.
- `gui`: интерфейсы. По парам ваниль и Faithful (442 картинки) скрипт учит, какой цвет из соседей 3x3 брать в каждую четверть пикселя по узору темнее, такой же, светлее. Рамки и ячейки выходят тонкими, как у Faithful (ошибка к Faithful 26 против 33 у простого увеличения). Около 500.

Что не берётся: namespace `minecraft` и `create` (Faithful и Improved Create), интерфейсы MineColonies, Structurize, BlockUI и Domum Ornamentum (BlockUI режет картинки по пикселям файла, после увеличения поедет), текстуры шире 16 у блоков и предметов (уже высокое разрешение или листы связанных текстур), сущности и частицы, текстуры для модов, которых нет в сборке (берутся только namespace из modId в `[[mods]]` jar плюс `EXTRA_NS`). Оверрайды createfood (`resourcepacks/*_overrides` внутри jar) идут поверх текстур своих модов. У анимаций с заданным в mcmeta размером кадра размер удваивается.

0.1.0 (26.12): 10 374 файла, 23 МБ, моды из `mods` копии на Маке 26.12 (58 jar с текстурами). На Маке в options.txt включён Faithful, а Improved Create 32x нет (zip лежит в resourcepacks).
