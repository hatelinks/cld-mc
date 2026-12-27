# Палитры и текстурирование

## Роли блоков
- **Основной** (60%): стены. Спокойная текстура средней яркости.
- **Вторичный** (30%): каркас, цоколь, углы, перекрытия. Контраст с основным по яркости хотя бы на "шаг".
- **Акцент** (до 10%): двери, ставни, рамы окон, отделка, витражи. Самый насыщенный цвет.
- **Переход**: блоки между двумя материалами (между камнем цоколя и деревом стен; между стеной и крышей). Похожий оттенок с одним и разной текстурой с другим.
- **Крыша**: отдельная роль, обычно самый тёмный или самый насыщенный большой массив.

## Как сочетать
1. **Яркость важнее цвета.** Сначала расставь блоки от светлого к тёмному, потом проверяй оттенок, потом текстуру (так учат и гайды больших серверов, см. `sources.md`).
2. **Тёплое с тёплым, холодное с холодным**, акцент можно противоположный (зелёная медь к красному кирпичу).
3. **Зерно текстуры.** Гладкие (`smooth_stone`, `calcite`, `quartz_block`, бетон) с гладкими; шумные (`cobblestone`, `andesite`, `tuff`, `gravel`) дают текстуру. Одна шумная плоскость рядом с гладкой отлично, две шумные рядом спорят.
4. **Не больше 4-6 блоков в одной плоскости**, 6-8 на весь фасад (без деталей).

## Градиенты и износ по логике
- **Влага снизу:** мшистые и потрескавшиеся варианты у земли, выше чистые. `mossy_cobblestone` → `cobblestone` → `stone_bricks`.
- **Износ на углах и краях:** потрескавшиеся блоки на углах, у проёмов, под карнизом, где течёт вода.
- **Мох в тени**, на северной стороне, под свесом, у воды.
- **Тёмное внизу, светлое вверху:** цоколь темнее стен, стены темнее карниза, крыша самая тёмная.
- Градиент кластерами с центром в точке, куда должен смотреть глаз, а не полосами (полосы "бутербродом" подчёркивают верхний край) и не случайными одиночными пятнами ("оспа").

Плохо: стена из `stone_bricks` и случайных `mossy_stone_bricks` по всей площади поровну.
Хорошо: у земли 60% мшистого, на высоте 2-3 блока 20%, выше 0; трещины `cracked_stone_bricks` у углов и под окнами.

### Готовые градиенты (от тёмного к светлому)
- Камень: `cobbled_deepslate` → `tuff` → `cobblestone` → `andesite` → `stone` → `stone_bricks` → `smooth_stone` → `diorite` → `calcite`
- Туф (1.21): `tuff` → `tuff_bricks` → `polished_tuff` → `chiseled_tuff_bricks`
- Тёплый камень: `packed_mud` → `mud_bricks` → `granite` → `terracotta` → `smooth_sandstone` → `sandstone`
- Дерево тёмное в светлое: `dark_oak_planks` → `spruce_planks` → `jungle_planks` → `oak_planks` → `birch_planks`
- Земля: `mud` → `podzol` → `rooted_dirt` → `coarse_dirt` → `dirt_path` → `grass_block`
- Медь по окислению: `copper_block` → `exposed_copper` → `weathered_copper` → `oxidized_copper` (для неизменного цвета `waxed_*`)

## 30 готовых палитр

Формат: основной / вторичный / акцент / переход / крыша / детали.

1. **Средневековый фахверк**: `white_terracotta` (штукатурка) / `stripped_spruce_log` (каркас) / `spruce_trapdoor` (ставни) / `cobblestone` (цоколь) / `dark_oak_stairs` / `spruce_fence`, `lantern`
2. **Каменная деревня**: `stone_bricks` / `spruce_log` / `spruce_door` / `mossy_cobblestone` / `spruce_stairs` / `cobblestone_wall`, `chain`
3. **Уютный коттедж**: `birch_planks` / `stripped_oak_log` / `green_terracotta` (ставни из `jungle_trapdoor`) / `mossy_stone_bricks` / `mud_brick_stairs` / `flowering_azalea_leaves[persistent=true]`
4. **Тёмная готика**: `deepslate_bricks` / `polished_deepslate` / `red_stained_glass_pane` / `cobbled_deepslate` / `deepslate_tile_stairs` / `deepslate_brick_wall`, `soul_lantern`
5. **Белый собор**: `calcite` / `polished_diorite` / `light_blue_stained_glass_pane` / `smooth_stone` / `dark_prismarine_stairs` / `quartz_pillar`
6. **Японский храм**: `stripped_birch_log` (стены-сёдзи на `white_concrete`) / `stripped_dark_oak_log` / `crimson_planks` / `polished_andesite` / `deepslate_tile_stairs` / `bamboo_fence`, фонари `lantern` на `chain`
7. **Японский дом**: `smooth_quartz` / `dark_oak_log` / `cherry_planks` / `andesite` / `dark_oak_stairs` / `bamboo_mosaic`, `scaffolding`
8. **Скандинавский**: `spruce_planks` / `stripped_spruce_log` / `red_terracotta` / `cobblestone` / `dark_oak_stairs` + мох `moss_carpet` / `spruce_trapdoor`
9. **Викторианский**: `bricks` / `white_concrete` (наличники `quartz_slab`) / `dark_oak_door` / `granite` / `deepslate_tile_stairs` / `iron_bars`
10. **Модерн белый**: `white_concrete` / `smooth_quartz` / `oak_planks` (тёплые вставки) / `light_gray_concrete` / `smooth_stone_slab` / `glass_pane`, `light_gray_stained_glass`
11. **Модерн тёмный**: `black_concrete` / `polished_basalt` / `stripped_mangrove_log` / `gray_concrete` / `polished_blackstone_slab` / `tinted_glass`
12. **Брутализм**: `light_gray_concrete` / `gray_concrete` / `polished_tuff` / `smooth_stone` / плоская `smooth_stone_slab` / `iron_bars`, `tuff_brick_wall`
13. **Стимпанк**: `bricks` / `exposed_copper` / `copper_bulb` / `polished_blackstone` / `weathered_cut_copper_stairs` / `chain`, `copper_grate`
14. **Индустриальный (туф и медь, 1.21)**: `tuff_bricks` / `waxed_cut_copper` / `waxed_copper_bulb` / `polished_tuff` / `waxed_weathered_cut_copper_stairs` / `waxed_copper_grate`, `iron_bars`
15. **Античный**: `smooth_sandstone` / `quartz_pillar` / `gold_block` (мелко) / `cut_sandstone` / `smooth_quartz_stairs` / `sandstone_wall`
16. **Пустынный**: `sandstone` / `smooth_red_sandstone` / `cyan_terracotta` / `cut_sandstone` / `smooth_sandstone_stairs` / `birch_trapdoor` как решётки, `decorated_pot`
17. **Эльфийский**: `stripped_birch_log` / `moss_block` / `light_blue_stained_glass` / `calcite` / `prismarine_brick_stairs` / `flowering_azalea_leaves[persistent=true]`, `cave_vines`
18. **Дварфийский**: `polished_deepslate` / `deepslate_tiles` / `gold_block` / `tuff_bricks` / `deepslate_brick_stairs` / `chiseled_deepslate`, `lantern`
19. **Лесной домик**: `spruce_planks` / `spruce_log` / `oak_door` / `cobblestone` / `spruce_stairs` / `oak_leaves[persistent=true]`
20. **Тёплый кирпич**: `bricks` / `stripped_oak_log` / `green_stained_glass_pane` / `granite` / `brick_stairs` / `oak_fence`
21. **Вишнёвый сад**: `cherry_planks` / `stripped_cherry_log` / `pink_terracotta` / `calcite` / `cherry_stairs` / `pink_petals`, `cherry_leaves[persistent=true]`
22. **Болотный дом**: `mangrove_planks` / `mangrove_log` / `mud_bricks` / `mud` / `mangrove_stairs` / `moss_carpet`, `hanging_roots`
23. **Морской порт**: `spruce_planks` / `stripped_dark_oak_log` / `prismarine_bricks` / `stone_bricks` / `dark_prismarine_stairs` / `chain`, `barrel`
24. **Нижний мир**: `nether_bricks` / `polished_blackstone_bricks` / `crimson_planks` / `blackstone` / `red_nether_brick_stairs` / `soul_lantern`
25. **Крепость**: `stone_bricks` / `andesite` / `red_wool` (знамёна `red_banner`) / `cobblestone` / `stone_brick_stairs` / `cobblestone_wall`, `iron_bars`
26. **Бамбуковый тропик**: `bamboo_planks` / `bamboo_block` / `jungle_trapdoor` / `mud_bricks` / `bamboo_mosaic_stairs` / `bamboo_fence`
27. **Ледяной северный**: `packed_ice` / `spruce_log` / `blue_ice` / `snow_block` / `spruce_stairs` / `snow`, `light_blue_stained_glass_pane`
28. **Тёмный лес, ведьма**: `dark_oak_planks` / `stripped_dark_oak_log` / `purple_stained_glass_pane` / `mossy_cobblestone` / `deepslate_tile_stairs` / `brewing_stand`, `cauldron`
29. **Ферма, амбар**: `stripped_spruce_wood` / `dark_oak_log` / `red_terracotta` (амбар) / `cobblestone` / `spruce_stairs` / `hay_block`, `composter`
30. **Медный модерн (1.21)**: `smooth_quartz` / `waxed_oxidized_copper` / `waxed_copper_door` / `polished_tuff` / `waxed_oxidized_cut_copper_slab` / `waxed_oxidized_copper_grate`

Все ID выше проверены скриптом: `python3 scripts/validate.py --text references/palettes.md`.

## Пары контраста, которые работают
- `stripped_spruce_log` + `white_terracotta` или `calcite`: классический фахверк.
- `dark_oak` + `birch`: самый сильный деревянный контраст.
- `bricks` + `oxidized_copper` (или `waxed_oxidized_copper`): красный с бирюзой.
- `deepslate_tiles` + `polished_tuff`: холодная серая пара 1.21.
- `mud_bricks` + `stripped_oak_log`: тёплая, для пустынь и деревень.
- `quartz` + `prismarine`: светлая роскошь.

## Чего избегать
- `oak_planks` на всю стену без каркаса и смены материала.
- Шерсть как стена (выглядит дёшево; бетон и терракота лучше).
- `glass` на всё окно без рамы: используй `glass_pane`, они тоньше и дают глубину.
- Больше 2 сильных акцентных цветов на фасаде.
- Блоки с яркой "игровой" текстурой (`diamond_block`, `emerald_block`, `lapis_block`) как стена.
