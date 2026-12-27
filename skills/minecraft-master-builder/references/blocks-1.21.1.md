# Блоки Java 1.21.1: что есть, чего нет, как они себя ведут

Источник списка: `scripts/data/blocks_vanilla.json` (1060 блоков, minecraft-data pc/1.21.1, сверено с jar клиента 1.21.1). Любой ID проверяй `validate.py --ids` или `--text`, а не по памяти.

## 1. Чего нет в 1.21.1 (появилось позже)
Нельзя использовать, даже если игрок видел в видео:
- бледный дуб и бледный сад (1.21.4): pale_oak_planks, pale_oak_log, pale_moss_block, pale_hanging_moss, creaking_heart, глазоцвет (open_eyeblossom);
- смола (1.21.4): resin_bricks, resin_block, chiseled_resin_bricks, resin_clump;
- растения 1.21.5: leaf_litter, wildflowers, firefly_bush, bush, cactus_flower, short_dry_grass, tall_dry_grass;
- 1.21.6-1.21.9: dried_ghast, полки (oak_shelf и др.), медные сундуки и голем (copper_chest), медные фонари, цепи, решётки и факелы (copper_lantern, copper_chain, copper_bars, copper_torch).

Замены: бледный дуб на `minecraft:birch_planks` и `minecraft:stripped_birch_log` или `minecraft:white_terracotta`; смолу на `minecraft:orange_terracotta`, `minecraft:cut_red_sandstone`; лиственный опад на `minecraft:pink_petals` или `minecraft:moss_carpet`; полки на `minecraft:chiseled_bookshelf`, `minecraft:barrel`, люки; медный фонарь на `minecraft:lantern` или `minecraft:soul_lantern`; медную цепь на `minecraft:chain`.

## 2. Новое в 1.20-1.21 (есть, используй смело)
- Туф целиком: `minecraft:tuff_bricks`, `minecraft:polished_tuff`, `minecraft:chiseled_tuff`, `minecraft:chiseled_tuff_bricks` и их `*_stairs`, `*_slab`, `*_wall` (например `minecraft:tuff_brick_stairs`, `minecraft:polished_tuff_slab`, `minecraft:tuff_wall`).
- Медь: `minecraft:copper_grate` (решётка, пропускает свет), `minecraft:copper_bulb` (лампа-переключатель), `minecraft:copper_door`, `minecraft:copper_trapdoor`, `minecraft:chiseled_copper`, все со стадиями `exposed_`, `weathered_`, `oxidized_` и вощёные `waxed_`.
- `minecraft:crafter`, `minecraft:trial_spawner`, `minecraft:vault`, `minecraft:heavy_core`.
- Вишня `minecraft:cherry_planks`, бамбук `minecraft:bamboo_planks`, `minecraft:bamboo_mosaic`, `minecraft:bamboo_block`; `minecraft:chiseled_bookshelf`, `minecraft:decorated_pot`, `minecraft:suspicious_sand`, подвесные таблички `minecraft:oak_hanging_sign`, `minecraft:calibrated_sculk_sensor`, `minecraft:pink_petals`, `minecraft:pitcher_plant`, `minecraft:torchflower`.
- Имена: трава `minecraft:short_grass` (не grass), цепь `minecraft:chain`, тропа `minecraft:dirt_path`.

## 3. Семейства (что бывает у материала)
| Материал | Блок | Ступени | Плита | Стена | Прочее |
|---|---|---|---|---|---|
| Камень | `minecraft:stone` | `minecraft:stone_stairs` | `minecraft:stone_slab` | нет | `minecraft:smooth_stone`, `minecraft:smooth_stone_slab` |
| Булыжник | `minecraft:cobblestone` | есть | есть | `minecraft:cobblestone_wall` | `minecraft:mossy_cobblestone` (тоже полный набор) |
| Каменный кирпич | `minecraft:stone_bricks` | есть | есть | есть | `minecraft:mossy_stone_bricks`, `minecraft:cracked_stone_bricks`, `minecraft:chiseled_stone_bricks` |
| Андезит, диорит, гранит | `minecraft:andesite` | есть | есть | есть | полированные с плитами и ступенями, без стен |
| Глубинный сланец | `minecraft:cobbled_deepslate` | есть | есть | есть | `minecraft:polished_deepslate`, `minecraft:deepslate_bricks`, `minecraft:deepslate_tiles` (все с набором) |
| Туф | `minecraft:tuff` | есть | есть | есть | полированный, кирпич, резной |
| Чернит | `minecraft:blackstone` | есть | есть | есть | `minecraft:polished_blackstone_bricks`, `minecraft:gilded_blackstone` |
| Песчаник | `minecraft:sandstone` | есть | есть | есть | `minecraft:cut_sandstone` (только плита), `minecraft:smooth_sandstone` (ступени, плита), `minecraft:chiseled_sandstone` |
| Красный песчаник | то же с `red_` | | | | |
| Кирпич | `minecraft:bricks` | есть | есть | есть | `minecraft:mud_bricks` (полный набор), `minecraft:packed_mud` |
| Доски (11 пород) | `minecraft:oak_planks` | есть | есть | нет | забор, калитка, дверь, люк, кнопка, плита давления, табличка, подвесная табличка |
| Бревно | `minecraft:oak_log` | нет | нет | нет | `minecraft:oak_wood` (кора со всех сторон), `minecraft:stripped_oak_log`, `minecraft:stripped_oak_wood` |
| Кварц | `minecraft:quartz_block` | есть | есть | нет | `minecraft:quartz_pillar`, `minecraft:quartz_bricks`, `minecraft:smooth_quartz` |
| Призмарин | `minecraft:prismarine` | есть | есть | есть | `minecraft:prismarine_bricks`, `minecraft:dark_prismarine` (без стены) |
| Медь | `minecraft:cut_copper` | есть | есть | нет | стадии и воск |
| Нижний кирпич | `minecraft:nether_bricks` | есть | есть | есть | `minecraft:nether_brick_fence`, `minecraft:red_nether_bricks` |
| Терракота, бетон, шерсть | 16 цветов | нет | нет | нет | `minecraft:white_glazed_terracotta`, ковры `minecraft:white_carpet` |

Нет: ступеней и плит у терракоты, бетона, шерсти, брёвен, гладкого камня-ступеней; стен у досок, кварца, гладкого песчаника. В режиме сборки их дают `domum_ornamentum:vanilla_stairs_compat` и др.

## 4. Свет (уровень блочного света)
- 15: `minecraft:lantern`, `minecraft:glowstone`, `minecraft:sea_lantern`, `minecraft:shroomlight`, жабосветы (`minecraft:ochre_froglight` и др.), `minecraft:jack_o_lantern`, `minecraft:campfire`, `minecraft:redstone_lamp` (включённая), `minecraft:copper_bulb` (горит), `minecraft:beacon`, лава.
- 14: `minecraft:torch`, `minecraft:wall_torch`, `minecraft:end_rod`.
- 13: печи при работе. 12/8/4: медная лампа по окислению.
- 10: `minecraft:soul_lantern`, `minecraft:soul_torch`, `minecraft:soul_campfire`, `minecraft:crying_obsidian`.
- 9: `minecraft:redstone_ore` при касании. 7: `minecraft:redstone_torch`, `minecraft:enchanting_table`, `minecraft:ender_chest`.
- `minecraft:sea_pickle` в воде: 6, 9, 12, 15 для 1-4 штук (на суше не светит). `minecraft:vault` 6. 3 за свечу (`minecraft:candle` до 4 штук = 12, только горящие). 5 `minecraft:amethyst_cluster`, 3 `minecraft:magma_block`, 1 `minecraft:brown_mushroom`.
- `minecraft:glow_lichen` 7, `minecraft:light` (невидимый, творческий) 0-15.
- Мобы спавнятся при блочном свете 0. Свет теряет 1 за блок; лампа 15 держит радиус около 14 блоков по манхэттену.
- Свет проходит через стекло, листву, плиты, ступени, люки, ковры, решётки, `minecraft:copper_grate`, забор; не проходит через полные блоки.

## 5. Физика
- Падают без опоры: `minecraft:sand`, `minecraft:red_sand`, `minecraft:gravel`, все `*_concrete_powder`, наковальни, `minecraft:pointed_dripstone`, `minecraft:scaffolding` (дальше 6 от опоры), `minecraft:dragon_egg`, подозрительные песок и гравий.
- Нужна опора снизу: факелы на полу, ковры, двери, рельсы, нажимные плиты, цветы и трава (на земле), саженцы, кактус (на песке, без блоков рядом по бокам), сахарный тростник (вода рядом с землёй или песком), снег слоями, `minecraft:dirt_path` (без блока сверху).
- Нужна опора сбоку: настенные факелы, таблички, кнопки, рычаги, лестницы `minecraft:ladder`, лоза.
- Фонарь висит под блоком (`hanging=true`) или стоит на нём; цепь держится на любом блоке или фонаре.
- Листва без `persistent=true` опадает дальше 6 блоков от бревна.
- Вода течёт на 7 блоков, лава на 3 (в Нижнем мире на 7); вода и лава дают булыжник или обсидиан.
- Огонь поджигает дерево, шерсть, листву, книжные полки в радиусе; камин делай из камня, огонь только `minecraft:campfire` или на `minecraft:netherrack`.
- Медь без воска темнеет со временем (стадии exposed, weathered, oxidized).
- Мир: высота от -64 до 319; на высоте выше 300 строить можно, но облака на 192 (не путать).

## 6. Состояния блоков, которые чаще всего путают
- Ступени: `facing` это сторона высокой части; `half=top` перевёрнутая; `shape` пересчитывается игрой и `mcb`.
- Плиты: `type=bottom|top|double`.
- Брёвна: `axis=x|y|z`. Двери: `half=lower|upper`, `hinge`, `facing` (куда смотрит лицевая сторона снаружи), обе половины ставятся.
- Кровать: `part=foot|head`, `facing` от ног к изголовью.
- Люки: `half=top` у потолка, `open=true` вертикально у стены.
- Фонарь: `hanging=true|false`. Свечи: `candles=1..4`, `lit=true`.
- Листва: `persistent=true` для декора.
