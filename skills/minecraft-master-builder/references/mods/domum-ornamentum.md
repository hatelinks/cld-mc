# Domum Ornamentum 1.0.228 (`domum_ornamentum`)

Главный архитектурный мод сборки и основа почти всех стилей MineColonies (5338 из 9374 чертежей требуют его). Источник: jar `domum-ornamentum-1.0.228-main.jar` (blockstates, lang, теги материалов, слоты текстур из байткода) и статистика чертежей MineColonies.

## 1. Как устроен блок
Почти все блоки DO **перекрашиваемые**: один ID, а материал (текстура) задаётся блок-сущностью (id materially_retexturable) с полем `textureData`: ключ слота (исходная текстура модели) и блок-материал. В игре материал выбирают на верстаке архитектора `domum_ornamentum:architectscutter` (кладут 1-3 блока-материала). В чертеже это nbt, поэтому:
- в `mcb.py` ставить через `b.do(x, y, z, 'shingle', {'roof': 'minecraft:spruce_planks', 'support': 'minecraft:dark_oak_planks'}, facing='north')`; функция сама пишет `textureData`.
- без `textureData` блок показывается с материалами по умолчанию (дуб, тёмный дуб, глина), это почти всегда не то.
- в `.mcfunction` такие блоки ставятся `setblock ... {textureData:{...}}`, `mcb` пишет это сам.

## 2. Слоты материалов
| Группа | Блоки | Слоты (`mcb` имя: ключ) |
|---|---|---|
| Фахверк (timber frames) | `domum_ornamentum:plain`, `domum_ornamentum:framed`, `domum_ornamentum:double_crossed`, `domum_ornamentum:side_framed`, `domum_ornamentum:side_framed_horizontal`, `domum_ornamentum:up_gated`, `domum_ornamentum:down_gated`, `domum_ornamentum:one_crossed_lr`, `domum_ornamentum:one_crossed_rl`, `domum_ornamentum:horizontal_plain`, `domum_ornamentum:dynamic_timberframe` | frame: `minecraft:block/oak_planks` (балки), center: `minecraft:block/dark_oak_planks` (заполнение) |
| Черепица | `domum_ornamentum:shingle` (скат 45), `domum_ornamentum:shingle_flat` (пологий), `domum_ornamentum:shingle_flat_lower` (пологий нижний) | roof: `minecraft:block/clay` (черепица), support: `minecraft:block/oak_planks` (обрешётка снизу) |
| Плиты черепицы | `domum_ornamentum:shingle_slab` (shape: top, one_way, two_way, three_way, four_way, curved) | roof: `oak_planks` ключ, support: `dark_oak_planks` ключ, cover: `acacia_planks` ключ |
| Тонкие стены | `domum_ornamentum:blockpaperwall` (рама), `domum_ornamentum:blocktiledpaperwall` (рама с плиткой) | frame, center |
| Двери и люки фигурные | `domum_ornamentum:fancy_door`, `domum_ornamentum:fancy_trapdoors` (type full, creeper) | frame, center (`acacia_planks` ключ) |
| Светильники | `domum_ornamentum:center_light`, `domum_ornamentum:crossed_light`, `domum_ornamentum:fancy_light`, `domum_ornamentum:four_light`, `domum_ornamentum:framed_light`, `domum_ornamentum:horizontal_light`, `domum_ornamentum:vertical_light` | frame, center: `minecraft:block/glowstone` (свет: светокамень, морской фонарь, жабосветы, грибосвет) |
| Один материал | `domum_ornamentum:panel`, `domum_ornamentum:post`, `domum_ornamentum:blockpillar`, `domum_ornamentum:blockypillar`, `domum_ornamentum:squarepillar`, `domum_ornamentum:dark_brick`, `domum_ornamentum:dark_brick_stair`, `domum_ornamentum:light_brick`, `domum_ornamentum:light_brick_stair`, `domum_ornamentum:vanilla_stairs_compat`, `domum_ornamentum:vanilla_slab_compat`, `domum_ornamentum:vanilla_wall_compat`, `domum_ornamentum:vanilla_fence_compat`, `domum_ornamentum:vanilla_fence_gate_compat`, `domum_ornamentum:vanilla_doors_compat`, `domum_ornamentum:vanilla_trapdoors_compat` | material: `minecraft:block/oak_planks` |

**Какие блоки годятся в материал** (теги DO): рама фахверка: доски, камни, кирпич, глубинный сланец, чернит; центр фахверка ещё булыжник, песчаник, земля, незерак, эндерняк; черепица: глина, кирпич, доски, листья, земля, глубинный сланец, все блоки `domum_ornamentum:*_extra`; плюс общий список DO из 98 блоков (терракота, шерсть, бетон, медь, стекло, брёвна, кварц, туф, грязевой кирпич, бамбук и т. д.). Светильник: только светящиеся блоки выше.

## 3. Варианты (свойства)
- `domum_ornamentum:panel` и `domum_ornamentum:vanilla_trapdoors_compat` как люк (facing, half, open) с узором `type`: full, boss, coffer, horizontal_bars, vertical_bars, horizontally_striped, vertically_striped, horizontally_squiggly_striped, vertically_squiggly_striped, moulding, port_manteau, porthole, roundel, slot, waffle. Ставни, филёнки, решётки окон, иллюминаторы (porthole), обшивка стен (`open=true`).
- `domum_ornamentum:post` (facing вдоль оси столба): plain, double, heavy, pinched, quad, turned. Точёные балясины, ножки, стойки перил.
- Колонны `domum_ornamentum:blockpillar` (круглая), `domum_ornamentum:blockypillar` (воксельная), `domum_ornamentum:squarepillar` (квадратная): `column` = pillar_base (база), pillar_column (ствол), pillar_capital (капитель), full_pillar (одиночный блок).
- `domum_ornamentum:vanilla_doors_compat`: full, port_manteau, vertically_striped, waffle.
- Черепица и кирпичные ступени: как ванильные ступени (facing, half, shape). `shape` пересчитывает `mcb` (shapes.py).
- Фахверк: `facing` направляет рисунок (раскосы, ворота up/down gated).
- `domum_ornamentum:dynamic_timberframe` сам выбирает рисунок по соседям.

## 4. Цельные блоки без материала
- Кирпич: `domum_ornamentum:beige_bricks`, `domum_ornamentum:beige_stone_bricks`, `domum_ornamentum:brown_bricks`, `domum_ornamentum:brown_stone_bricks`, `domum_ornamentum:cream_bricks`, `domum_ornamentum:cream_stone_bricks`, `domum_ornamentum:roan_bricks`, `domum_ornamentum:roan_stone_bricks`, `domum_ornamentum:sand_bricks`, `domum_ornamentum:sand_stone_bricks`.
- Материалы черепицы (extra, используются в слоте roof или как блок): `domum_ornamentum:brick_extra`, `domum_ornamentum:red_brick_extra` (и 16 цветов `*_brick_extra`), `domum_ornamentum:cobblestone_extra`, `domum_ornamentum:mossy_cobblestone_extra`, `domum_ornamentum:blue_cobblestone_extra`, `domum_ornamentum:green_cobblestone_extra`, `domum_ornamentum:purple_cobblestone_extra`, `domum_ornamentum:wheat_extra` (солома), `domum_ornamentum:paper_extra`, `domum_ornamentum:white_paper_extra` (бумага для японских и средневековых стен), `domum_ornamentum:cactus_extra`, `domum_ornamentum:green_cactus_extra`.
- Ковры в воздухе: `domum_ornamentum:white_floating_carpet` (16 цветов), висят без опоры: балдахины, тенты, флаги.
- Бочки: `domum_ornamentum:blockbarreldeco_standing`, `domum_ornamentum:blockbarreldeco_onside`.

## 5. Сочетания по стилям (из чертежей MineColonies)
| Стиль | Кровля (roof, support) | Стены |
|---|---|---|
| Средневековье дуб | `domum_ornamentum:shingle` из `domum_ornamentum:brick_extra` или `domum_ornamentum:red_brick_extra` по `minecraft:oak_planks` | `domum_ornamentum:plain` рама `minecraft:oak_log` центр `domum_ornamentum:paper_extra` (белёная штукатурка) |
| Средневековье ель | `domum_ornamentum:cobblestone_extra`, `domum_ornamentum:black_brick_extra`, `domum_ornamentum:gray_brick_extra` по `minecraft:spruce_planks` | то же с `minecraft:spruce_log` |
| Средневековье тёмный дуб | `domum_ornamentum:red_brick_extra` по `minecraft:dark_oak_planks` | рама `minecraft:dark_oak_log`, центр `minecraft:dark_oak_planks` или бумага |
| Nordic | `minecraft:spruce_planks`, `minecraft:spruce_wood` или `domum_ornamentum:brown_brick_extra` | брёвна, доски |
| Shire | `domum_ornamentum:green_brick_extra` | `domum_ornamentum:panel` из `minecraft:oak_planks`, `domum_ornamentum:double_crossed` с булыжником |
| Пустыня (Desert Oasis) | плоские крыши; ступени и плиты `domum_ornamentum:vanilla_stairs_compat` и `domum_ornamentum:vanilla_slab_compat` из `domum_ornamentum:sand_stone_bricks` | `domum_ornamentum:sand_bricks`, `domum_ornamentum:sand_stone_bricks`, колонны `domum_ornamentum:squarepillar` из `minecraft:cut_sandstone`, стены `domum_ornamentum:vanilla_wall_compat` из `minecraft:cut_sandstone` |
| Меза (Lost City) | `domum_ornamentum:shingle` из `minecraft:oak_wood` | `domum_ornamentum:plain` с `minecraft:red_terracotta`, `domum_ornamentum:double_crossed` с `minecraft:yellow_terracotta` |
| Античность | `domum_ornamentum:shingle_flat_lower` из `minecraft:oak_wood` или `domum_ornamentum:brick_extra` | `domum_ornamentum:beige_bricks`, `domum_ornamentum:cream_stone_bricks`, `domum_ornamentum:squarepillar` |
| Пагода | `domum_ornamentum:shingle` из `domum_ornamentum:wheat_extra` или `domum_ornamentum:green_cobblestone_extra`, `domum_ornamentum:shingle_slab` на коньке | `domum_ornamentum:framed` рама дерево, центр `domum_ornamentum:paper_extra` |
| Колониальный | `domum_ornamentum:cobblestone_extra` | `domum_ornamentum:side_framed` с `minecraft:polished_diorite`, `domum_ornamentum:blockpaperwall` со стеклом (окна в раме) |

## 6. Приёмы
- **Фахверк без "шахматки":** чередуй `domum_ornamentum:plain` (прямые пролёты) с `domum_ornamentum:double_crossed` и `domum_ornamentum:one_crossed_lr`/`rl` только в акцентных пролётах (фронтон, над входом), раскосы симметрично относительно оси.
- **Окна:** `domum_ornamentum:blockpaperwall` с центром из стекла (`minecraft:glass` или витражное) даёт переплёт; ставни `domum_ornamentum:panel[type=vertically_striped,open=true]`.
- **Крыша:** скаты из `domum_ornamentum:shingle`, верх у конька `domum_ornamentum:shingle_slab[shape=top]`, пологие участки и навесы `domum_ornamentum:shingle_flat`, загиб у карниза `domum_ornamentum:shingle_flat_lower`. Обрешётка (support) показывается снизу ската: дерево под цвет каркаса.
- **Колоннада:** `domum_ornamentum:squarepillar` или `domum_ornamentum:blockpillar` с base снизу и capital сверху, высота ствола 3-6.
- **Перила:** `domum_ornamentum:post[type=turned]` через 1 блок, поручень из плит или `domum_ornamentum:vanilla_fence_compat`.
- **Свет:** `domum_ornamentum:framed_light` в потолке как светильник в раме, `domum_ornamentum:crossed_light` в окнах фонарей.
- Ступени, плиты, стены, заборы любого материала из списка (`*_compat`), когда у ванили нет нужной формы (ступени из терракоты, плиты из шерсти, заборы из камня).
