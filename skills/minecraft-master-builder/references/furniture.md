# Мебель и декор: 82 решений

Источник один: `scripts/furniture.py` (этот файл генерируется командой `python3 scripts/furniture.py --md`).
Ставить кодом: `from furniture import place; place(b, "armchair", x, y, z, front="east", wood="spruce", color="green")`.
Рецепт записан лицом на север: игрок подходит с севера, спинка и стенка с юга; `front` поворачивает всё вместе с состояниями.
Подстановки: `{w}` дерево (по умолчанию oak), `{c}` цвет (red), `{s}` камень для ступеней и стен (stone_brick).
Рамки, картины, стойки для брони это сущности: в файлы постройки не входят, их ставят руками.

## Стул (`chair`)
сидеть лицом на север; рядом стол

- (0, 0, 0) `{w}_stairs[facing=south,half=bottom]`

## Кресло с подлокотниками (`armchair`)
люки по бокам как подлокотники

- (0, 0, 0) `{w}_stairs[facing=south,half=bottom]`
- (-1, 0, 0) `{w}_trapdoor[facing=west,open=true,half=bottom]`
- (1, 0, 0) `{w}_trapdoor[facing=east,open=true,half=bottom]`

## Диван на троих (`sofa`)
спинка из шерсти за ступенями; цвет {c} подбирай к комнате

- (-1, 0, 0) `{w}_stairs[facing=south,half=bottom]`
- (0, 0, 0) `{w}_stairs[facing=south,half=bottom]`
- (1, 0, 0) `{w}_stairs[facing=south,half=bottom]`
- (-2, 0, 0) `{w}_trapdoor[facing=west,open=true]`
- (2, 0, 0) `{w}_trapdoor[facing=east,open=true]`
- (-1, 0, 1) `{c}_wool`
- (0, 0, 1) `{c}_wool`
- (1, 0, 1) `{c}_wool`

## Лавка (`bench`)
для таверны и сада; у стены

- (-1, 0, 0) `{w}_slab[type=bottom]`
- (0, 0, 0) `{w}_slab[type=bottom]`
- (1, 0, 0) `{w}_slab[type=bottom]`

## Садовая скамья со спинкой (`garden_bench`)
заборы по краям как подлокотники

- (-1, 0, 0) `{w}_stairs[facing=south,shape=straight]`
- (0, 0, 0) `{w}_stairs[facing=south]`
- (1, 0, 0) `{w}_stairs[facing=south]`
- (-2, 0, 0) `{w}_fence`
- (2, 0, 0) `{w}_fence`

## Табурет (`stool`)
у барной стойки; сидеть нельзя, это декор

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `{w}_pressure_plate`

## Трон (`throne`)
ставь на подиум из плит, за ним знамёна

- (0, 0, 0) `{s}_stairs[facing=south]`
- (0, 0, 1) `gold_block`
- (0, 1, 1) `gold_block`
- (0, 2, 1) `{s}_wall`
- (-1, 0, 0) `{s}_wall`
- (1, 0, 0) `{s}_wall`
- (-1, 0, 1) `{s}_wall`
- (1, 0, 1) `{s}_wall`
- (0, 3, 1) `lightning_rod[facing=up]`

## Качели (`swing`)
под балкой или деревом; цепь держится на блоке сверху

- (0, 2, 0) `{w}_fence`
- (0, 1, 0) `chain[axis=y]`
- (0, 0, 0) `{w}_slab[type=top]`

## Стол (`table`)
одноместный; столешница прижимная плита

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `{w}_pressure_plate`

## Обеденный стол 3x1 (`table_wide`)
люки сверху блока дают тонкую столешницу без ножек; вокруг стулья

- (-1, 0, 0) `{w}_trapdoor[half=top,facing=north]`
- (0, 0, 0) `{w}_trapdoor[half=top,facing=north]`
- (1, 0, 0) `{w}_trapdoor[half=top,facing=north]`

## Стол со скатертью (`table_cloth`)
ковёр на заборе как скатерть

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `{c}_carpet`

## Письменный стол (`desk`)
перевёрнутая ступень как стол, бочка как тумба

- (0, 0, 0) `{w}_stairs[facing=north,half=top]`
- (1, 0, 0) `barrel[facing=north]`
- (0, 1, 0) `candle[candles=1,lit=true]`
- (1, 1, 0) `flower_pot`

## Журнальный столик (`coffee_table`)
перед диваном

- (0, 0, 0) `{w}_slab[type=bottom]`
- (0, 0, 1) `{w}_slab[type=bottom]`

## Барная стойка (`bar_counter`)
за стойкой бочки; сверху свечи и горшки

- (-2, 0, 0) `{w}_stairs[facing=south,half=top]`
- (-1, 0, 0) `{w}_stairs[facing=south,half=top]`
- (0, 0, 0) `{w}_stairs[facing=south,half=top]`
- (1, 0, 0) `{w}_stairs[facing=south,half=top]`
- (2, 0, 0) `{w}_stairs[facing=south,half=top]`
- (-2, 0, 1) `barrel[facing=up]`
- (-1, 0, 1) `barrel[facing=up]`
- (0, 0, 1) `barrel[facing=up]`
- (1, 0, 1) `barrel[facing=up]`
- (2, 0, 1) `barrel[facing=up]`

## Верстак мастерской (`workbench`)
рабочие столы в ряд у стены

- (0, 0, 0) `crafting_table`
- (1, 0, 0) `smithing_table`
- (-1, 0, 0) `fletching_table`

## Шкаф (`cupboard`)
люки спереди как дверцы (откроются)

- (0, 0, 0) `barrel[facing=north]`
- (0, 1, 0) `barrel[facing=north]`
- (0, 0, -1) `{w}_trapdoor[facing=north,open=true]`
- (0, 1, -1) `{w}_trapdoor[facing=north,open=true]`

## Платяной шкаф (`wardrobe`)
двери в нишу глубиной 0: за ними стена

- (0, 0, 0) `{w}_door[facing=north,half=lower,hinge=left]`
- (0, 1, 0) `{w}_door[facing=north,half=upper,hinge=left]`
- (1, 0, 0) `{w}_door[facing=north,half=lower,hinge=right]`
- (1, 1, 0) `{w}_door[facing=north,half=upper,hinge=right]`
- (0, 0, 1) `{w}_planks`
- (1, 0, 1) `{w}_planks`
- (0, 1, 1) `{w}_planks`
- (1, 1, 1) `{w}_planks`
- (0, 2, 0) `{w}_slab[type=bottom]`
- (1, 2, 0) `{w}_slab[type=bottom]`

## Настенная полка (`shelf_wall`)
плита у стены на высоте 2; сверху мелочи

- (0, 0, 0) `{w}_slab[type=top]`
- (1, 0, 0) `{w}_slab[type=top]`
- (0, 1, 0) `flower_pot`
- (1, 1, 0) `candle[candles=2,lit=false]`

## Книжный стеллаж (`bookcase`)
смешай обычные и резные полки; резные смотрят в комнату

- (0, 0, 0) `bookshelf`
- (0, 1, 0) `bookshelf`
- (0, 2, 0) `bookshelf`
- (1, 0, 0) `chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true]`
- (1, 1, 0) `chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true]`
- (1, 2, 0) `chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_3_occupied=true]`

## Ящики и бочки (`crates`)
груда для склада и кухни

- (0, 0, 0) `barrel[facing=up]`
- (1, 0, 0) `barrel[facing=north]`
- (0, 1, 0) `barrel[facing=up]`
- (1, 0, -1) `{w}_trapdoor[half=bottom]`

## Сундук в ногах кровати (`chest_end`)
ставь у изножья

- (0, 0, 0) `chest[facing=north,type=single]`

## Кладовая (`pantry`)
запасы на кухне

- (0, 0, 0) `barrel[facing=up]`
- (1, 0, 0) `hay_block`
- (2, 0, 0) `melon`
- (0, 1, 0) `dried_kelp_block`
- (1, 1, 0) `pumpkin`
- (2, 1, 0) `barrel[facing=north]`

## Кровать (`bed`)
изголовье к стене (юг)

- (0, 0, 0) `{c}_bed[facing=south,part=foot]`
- (0, 0, 1) `{c}_bed[facing=south,part=head]`

## Кровать с балдахином (`bed_canopy`)
ковры на заборах как навес; нужна высота 4

- (0, 0, 0) `{c}_bed[facing=south,part=foot]`
- (0, 0, 1) `{c}_bed[facing=south,part=head]`
- (-1, 0, 0) `{w}_fence`
- (-1, 1, 0) `{w}_fence`
- (-1, 2, 0) `{w}_fence`
- (1, 0, 0) `{w}_fence`
- (1, 1, 0) `{w}_fence`
- (1, 2, 0) `{w}_fence`
- (-1, 0, 1) `{w}_fence`
- (-1, 1, 1) `{w}_fence`
- (-1, 2, 1) `{w}_fence`
- (1, 0, 1) `{w}_fence`
- (1, 1, 1) `{w}_fence`
- (1, 2, 1) `{w}_fence`
- (-1, 3, 0) `{c}_carpet`
- (0, 3, 0) `{c}_carpet`
- (1, 3, 0) `{c}_carpet`
- (-1, 3, 1) `{c}_carpet`
- (0, 3, 1) `{c}_carpet`
- (1, 3, 1) `{c}_carpet`
- (0, 2, 0) `{w}_fence`
- (0, 2, 1) `{w}_fence`

## Двухъярусная кровать (`bunk_bed`)
вторая кровать на плите не ставится как кровать: сверху матрас из ковра; стойка из забора, лестница на кровати не держится

- (0, 0, 0) `{c}_bed[facing=south,part=foot]`
- (0, 0, 1) `{c}_bed[facing=south,part=head]`
- (0, 1, 0) `{w}_slab[type=bottom]`
- (0, 1, 1) `{w}_slab[type=bottom]`
- (1, 0, 0) `{w}_fence`
- (1, 1, 0) `{w}_fence`

## Тумбочка с лампой (`nightstand`)
у изголовья

- (0, 0, 0) `barrel[facing=north]`
- (0, 1, 0) `lantern[hanging=false]`

## Туалетный столик с зеркалом (`vanity`)
стеклянная панель у стены как зеркало

- (0, 0, 0) `{w}_stairs[facing=north,half=top]`
- (0, 1, 1) `glass_pane`
- (0, 2, 1) `glass_pane`
- (0, 1, 0) `flower_pot`

## Ковёр с каймой (`rug`)
центр цветной, кайма белая; под ковром можно спрятать свет

- (-1, 0, -1) `white_carpet`
- (-1, 0, 0) `white_carpet`
- (-1, 0, 1) `white_carpet`
- (0, 0, -1) `white_carpet`
- (0, 0, 0) `{c}_carpet`
- (0, 0, 1) `white_carpet`
- (1, 0, -1) `white_carpet`
- (1, 0, 0) `white_carpet`
- (1, 0, 1) `white_carpet`

## Плита с вытяжкой (`stove`)
над коптильней кирпичный зонт; труба выводится в крышу

- (0, 0, 0) `smoker[facing=north,lit=true]`
- (0, 1, 0) `air`
- (0, 2, 0) `bricks`
- (-1, 2, 0) `brick_stairs[facing=east,half=top]`
- (1, 2, 0) `brick_stairs[facing=west,half=top]`
- (0, 3, 0) `bricks`

## Раковина (`sink`)
вплотную к стене: крючок над котлом держится на стене за ним (на стекле и заборе не держится)

- (0, 0, 0) `water_cauldron[level=3]`
- (0, 1, 0) `tripwire_hook[facing=north]`

## Кухонная столешница (`counter`)
люки как дверцы шкафов

- (-1, 0, 0) `smooth_stone_slab[type=double]`
- (0, 0, 0) `smooth_stone_slab[type=double]`
- (1, 0, 0) `smooth_stone_slab[type=double]`
- (-1, 0, -1) `{w}_trapdoor[facing=north,open=true]`
- (0, 0, -1) `{w}_trapdoor[facing=north,open=true]`
- (1, 0, -1) `{w}_trapdoor[facing=north,open=true]`

## Холодильник (`fridge`)
для модерна; железная дверь открывается только редстоуном

- (0, 0, 0) `iron_block`
- (0, 1, 0) `iron_block`
- (0, 0, -1) `iron_door[facing=north,half=lower,hinge=left]`
- (0, 1, -1) `iron_door[facing=north,half=upper,hinge=left]`

## Очаг (`fire_pit`)
костёр горит, вокруг ничего горючего ближе 1; котёл можно повесить сверху

- (0, 0, 0) `campfire[lit=true]`
- (-1, 0, 0) `cobblestone_wall`
- (1, 0, 0) `cobblestone_wall`
- (0, 1, 0) `air`
- (0, 2, 0) `chain[axis=y]`
- (0, 3, 0) `{w}_log[axis=x]`
- (-1, 2, 0) `{w}_fence`
- (1, 2, 0) `{w}_fence`
- (-1, 1, 0) `{w}_fence`
- (1, 1, 0) `{w}_fence`

## Полка со специями (`spice_rack`)
у стены над столешницей; свечи и горшок стоят на верхних люках

- (0, 0, 0) `{w}_trapdoor[half=top,facing=north]`
- (0, 1, 0) `candle[candles=3,lit=true]`
- (1, 0, 0) `{w}_trapdoor[half=top,facing=north]`
- (1, 1, 0) `flower_pot`

## Камин (`fireplace`)
костёр в нише, дым уходит в трубу над ним; трубу ведут наружу

- (0, 0, 0) `campfire[lit=true]`
- (-1, 0, 0) `stone_bricks`
- (1, 0, 0) `stone_bricks`
- (-1, 1, 0) `stone_bricks`
- (1, 1, 0) `stone_bricks`
- (0, 1, 0) `stone_brick_stairs[facing=north,half=top]`
- (-1, 2, 0) `stone_brick_stairs[facing=west,half=top]`
- (0, 2, 0) `stone_bricks`
- (1, 2, 0) `stone_brick_stairs[facing=east,half=top]`
- (0, 3, 0) `bricks`
- (0, 4, 0) `bricks`
- (0, 0, 1) `stone_bricks`
- (0, 1, 1) `stone_bricks`
- (-1, 0, -1) `iron_bars`
- (1, 0, -1) `iron_bars`

## Простой очаг в стене (`fireplace_simple`)
огонь на незерраке горит вечно; не ставь рядом дерево и шерсть ближе 2

- (0, 0, 0) `netherrack`
- (0, 1, 0) `fire`
- (0, 0, -1) `iron_bars`
- (0, 1, -1) `iron_bars`

## Пианино (`piano`)
ступень перед ним как банкетка

- (0, 0, 0) `note_block[instrument=harp]`
- (1, 0, 0) `note_block[instrument=harp]`
- (0, 1, 0) `black_carpet`
- (1, 1, 0) `white_carpet`
- (0, 0, -1) `dark_oak_stairs[facing=south]`

## Торшер (`lamp_floor`)
в углу у кресла

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `{w}_fence`
- (0, 2, 0) `lantern[hanging=false]`

## Люстра (`chandelier`)
якорь (0,0,0) у потолка: цепь висит на блоке над ней

- (0, 0, 0) `chain[axis=y]`
- (0, -1, 0) `{w}_fence`
- (-1, -1, 0) `{w}_trapdoor[half=top,facing=west]`
- (1, -1, 0) `{w}_trapdoor[half=top,facing=east]`
- (0, -2, 0) `lantern[hanging=true]`
- (-1, 0, 0) `candle[lit=true,candles=3]`

## Большая люстра зала (`chandelier_big`)
для потолков от 6

- (0, 0, 0) `chain[axis=y]`
- (0, -1, 0) `chain[axis=y]`
- (0, -2, 0) `iron_bars`
- (-1, -2, 0) `iron_bars`
- (1, -2, 0) `iron_bars`
- (0, -2, -1) `iron_bars`
- (0, -2, 1) `iron_bars`
- (-1, -3, 0) `lantern[hanging=true]`
- (1, -3, 0) `lantern[hanging=true]`
- (0, -3, -1) `lantern[hanging=true]`
- (0, -3, 1) `lantern[hanging=true]`

## Напольные часы (`clock`)
на стене часы ставят в рамке (сущность)

- (0, 0, 0) `{w}_planks`
- (0, 1, 0) `{w}_trapdoor[facing=north,open=true]`
- (0, 2, 0) `{w}_planks`
- (0, 3, 0) `{w}_slab[type=bottom]`

## Растение в углу (`plant_corner`)
или `potted_flowering_azalea_bush`, `potted_fern`, `potted_bamboo`

- (0, 0, 0) `potted_azalea_bush`

## Большое растение в кадке (`big_plant`)
листва persistent=true не опадёт

- (0, 0, 0) `composter`
- (0, 1, 0) `oak_leaves[persistent=true]`
- (0, 0, -1) `{w}_trapdoor[facing=north,open=true]`

## Аквариум (`aquarium`)
внутри вода и морская трава ставятся вручную (стекло в 1 слой спереди, вода за ним)

- (-1, 0, 0) `glass`
- (-1, 1, 0) `glass`
- (0, 0, 0) `glass`
- (0, 1, 0) `glass`
- (1, 0, 0) `glass`
- (1, 1, 0) `glass`
- (0, 0, 1) `sea_lantern`

## Уголок для чтения (`reading_nook`)
кафедра с книгой рядом с креслом

- (0, 0, 0) `{w}_stairs[facing=south]`
- (1, 0, 0) `lectern[facing=west,has_book=true]`
- (-1, 0, 0) `lantern[hanging=false]`

## Глобус (`globe`)
для кабинета

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `light_blue_stained_glass`

## Стол картографа (`map_table`)
карты в рамках на стене ставятся вручную

- (0, 0, 0) `cartography_table`
- (1, 0, 0) `lectern[facing=north,has_book=true]`
- (0, 1, 0) `candle[candles=1,lit=true]`

## Алхимический стол (`alchemy`)
для мага

- (0, 0, 0) `{w}_stairs[facing=north,half=top]`
- (0, 1, 0) `brewing_stand`
- (1, 0, 0) `cauldron`
- (-1, 0, 0) `barrel[facing=up]`
- (-1, 1, 0) `amethyst_cluster[facing=up]`

## Хрустальный шар (`crystal_ball`)
на подставке

- (0, 0, 0) `polished_deepslate_wall`
- (0, 1, 0) `purple_stained_glass`

## Ванна (`bathtub`)
плиты с водой внутри не растекаются; плита на торце как полочка

- (0, 0, 0) `smooth_quartz_slab[type=bottom,waterlogged=true]`
- (1, 0, 0) `smooth_quartz_slab[type=bottom,waterlogged=true]`
- (-1, 0, 0) `smooth_quartz`
- (2, 0, 0) `smooth_quartz`
- (0, 0, -1) `smooth_quartz`
- (1, 0, -1) `smooth_quartz`
- (0, 0, 1) `smooth_quartz`
- (1, 0, 1) `smooth_quartz`
- (2, 1, 0) `smooth_quartz_slab[type=bottom]`

## Туалет (`toilet`)
шутка, но в модерне ожидают

- (0, 0, 0) `cauldron`
- (0, 0, 1) `quartz_stairs[facing=south,half=top]`
- (0, 1, 1) `stone_button[face=floor,facing=north]`

## Душ (`shower`)
вода не ставится, иначе зальёт; лейка из люка

- (0, 0, 0) `smooth_quartz_slab[type=bottom]`
- (0, 2, 0) `iron_trapdoor[half=top,facing=north]`
- (0, 2, 1) `tripwire_hook[facing=north]`

## Горн кузнеца (`forge`)
сажа ковром перед горном

- (0, 0, 0) `blast_furnace[facing=north,lit=true]`
- (1, 0, 0) `anvil[facing=west]`
- (-1, 0, 0) `grindstone[face=floor,facing=north]`
- (0, 1, 0) `bricks`
- (0, 2, 0) `bricks`
- (-1, 1, 0) `brick_stairs[facing=east,half=top]`
- (1, 1, 0) `brick_stairs[facing=west,half=top]`
- (0, 0, -1) `black_carpet`

## Стойка инструментов (`tool_rack`)
инструменты в рамках (сущности) вешаются вручную

- (0, 0, 0) `{w}_fence`
- (1, 0, 0) `{w}_fence`
- (0, 1, 0) `chain[axis=x]`
- (1, 1, 0) `tripwire_hook[facing=north]`

## Оружейная стойка (`weapon_rack`)
громоотводы как копья

- (0, 0, 0) `{w}_slab[type=top]`
- (1, 0, 0) `{w}_slab[type=top]`
- (0, 1, 0) `lightning_rod[facing=up]`
- (1, 1, 0) `lightning_rod[facing=up]`

## Жернов (`mill_stone`)
для мельницы

- (0, 0, 0) `grindstone[face=floor,facing=north]`
- (0, 1, 0) `smooth_stone_slab[type=bottom]`

## Ткацкий угол (`loom_corner`)
рулоны ткани из шерсти

- (0, 0, 0) `loom[facing=north]`
- (1, 0, 0) `white_wool`
- (1, 1, 0) `{c}_wool`
- (-1, 0, 0) `barrel[facing=up]`

## Наковальня на пне (`anvil_stand`)
для старой кузни

- (0, 0, 0) `{w}_log[axis=y]`
- (0, 1, 0) `chipped_anvil[facing=east]`

## Стол таверны с лавками (`tavern_table`)
длинный стол, лавки с двух сторон

- (0, 0, 0) `{w}_planks`
- (1, 0, 0) `{w}_planks`
- (0, 0, -1) `{w}_slab[type=bottom]`
- (1, 0, -1) `{w}_slab[type=bottom]`
- (0, 0, 1) `{w}_slab[type=bottom]`
- (1, 0, 1) `{w}_slab[type=bottom]`
- (0, 1, 0) `candle[candles=2,lit=true]`
- (1, 1, 0) `flower_pot`

## Стена бочонков (`keg_wall`)
бочки торцом в зал

- (-1, 0, 0) `barrel[facing=north]`
- (-1, 1, 0) `barrel[facing=north]`
- (0, 0, 0) `barrel[facing=north]`
- (0, 1, 0) `barrel[facing=north]`
- (1, 0, 0) `barrel[facing=north]`
- (1, 1, 0) `barrel[facing=north]`
- (-1, 2, 0) `{w}_slab[type=bottom]`
- (0, 2, 0) `{w}_slab[type=bottom]`
- (1, 2, 0) `{w}_slab[type=bottom]`

## Рыночный прилавок (`market_stall`)
навес из шерсти с козырьком из люков; товары в бочках

- (-1, 0, 0) `{w}_fence`
- (1, 0, 0) `{w}_fence`
- (0, 0, 0) `barrel[facing=up]`
- (-1, 1, 0) `{w}_fence`
- (1, 1, 0) `{w}_fence`
- (-1, 2, 0) `{c}_wool`
- (0, 2, 0) `{c}_wool`
- (1, 2, 0) `{c}_wool`
- (-1, 2, -1) `{w}_trapdoor[half=top,facing=north]`
- (0, 2, -1) `{w}_trapdoor[half=top,facing=north]`
- (1, 2, -1) `{w}_trapdoor[half=top,facing=north]`
- (-1, 0, 1) `barrel[facing=north]`
- (1, 0, 1) `hay_block`

## Доска объявлений (`notice_board`)
таблички на доске

- (0, 0, 0) `{w}_fence`
- (2, 0, 0) `{w}_fence`
- (0, 1, 0) `{w}_planks`
- (1, 1, 0) `{w}_planks`
- (2, 1, 0) `{w}_planks`
- (1, 1, -1) `{w}_wall_sign[facing=north]`
- (1, 2, 0) `{w}_slab[type=bottom]`
- (0, 2, 0) `{w}_slab[type=bottom]`
- (2, 2, 0) `{w}_slab[type=bottom]`

## Вывеска над дверью (`hanging_sign`)
висит на стене; текст через редактирование

- (0, 0, 0) `{w}_wall_hanging_sign[facing=east]`

## Уличный фонарь (`street_lamp`)
кронштейн с подвесным фонарём

- (0, 0, 0) `cobblestone_wall`
- (0, 1, 0) `{w}_fence`
- (0, 2, 0) `{w}_fence`
- (0, 3, 0) `{w}_fence`
- (0, 3, -1) `{w}_fence`
- (0, 2, -1) `lantern[hanging=true]`

## Фонарный столб (`lamp_post`)
вдоль дорог

- (0, 0, 0) `{s}_wall`
- (0, 1, 0) `{s}_wall`
- (0, 2, 0) `{s}_wall`
- (0, 3, 0) `lantern[hanging=false]`

## Колодец (`well`)
вода источник в центре; ведро не блок, вместо него ничего

- (-1, 0, -1) `cobblestone`
- (-1, 0, 0) `cobblestone`
- (-1, 0, 1) `cobblestone`
- (0, 0, -1) `cobblestone`
- (0, 0, 1) `cobblestone`
- (1, 0, -1) `cobblestone`
- (1, 0, 0) `cobblestone`
- (1, 0, 1) `cobblestone`
- (0, 0, 0) `water`
- (-1, 1, -1) `cobblestone_wall`
- (1, 1, -1) `cobblestone_wall`
- (-1, 1, 1) `cobblestone_wall`
- (1, 1, 1) `cobblestone_wall`
- (-1, 2, -1) `{w}_fence`
- (1, 2, -1) `{w}_fence`
- (-1, 2, 1) `{w}_fence`
- (1, 2, 1) `{w}_fence`
- (-1, 3, -1) `{w}_stairs[facing=south]`
- (0, 3, -1) `{w}_stairs[facing=south]`
- (1, 3, -1) `{w}_stairs[facing=south]`
- (-1, 3, 1) `{w}_stairs[facing=north]`
- (0, 3, 1) `{w}_stairs[facing=north]`
- (1, 3, 1) `{w}_stairs[facing=north]`
- (-1, 3, 0) `{w}_slab[type=bottom]`
- (0, 3, 0) `{w}_slab[type=bottom]`
- (1, 3, 0) `{w}_slab[type=bottom]`
- (0, 2, 0) `chain[axis=y]`

## Скамья с фонарём (`bench_lamp`)
для парков

- (0, 0, 0) `{w}_stairs[facing=south]`
- (1, 0, 0) `{w}_stairs[facing=south]`
- (2, 0, 0) `{w}_fence`
- (2, 1, 0) `{w}_fence`
- (2, 2, 0) `lantern[hanging=false]`

## Цветочный ящик (`flower_box`)
под окном снаружи

- (0, 0, 0) `{w}_trapdoor[facing=north,open=true]`
- (1, 0, 0) `{w}_trapdoor[facing=north,open=true]`
- (0, 0, 1) `rooted_dirt`
- (1, 0, 1) `rooted_dirt`
- (0, 1, 1) `red_tulip`
- (1, 1, 1) `azure_bluet`

## Телега с сеном (`hay_cart`)
люки по бокам как колёса

- (0, 0, 0) `{w}_slab[type=top]`
- (1, 0, 0) `{w}_slab[type=top]`
- (0, 1, 0) `hay_block[axis=x]`
- (1, 1, 0) `hay_block[axis=x]`
- (-1, 0, 0) `{w}_fence`
- (0, 0, -1) `spruce_trapdoor[facing=north,open=true]`
- (1, 0, -1) `spruce_trapdoor[facing=north,open=true]`
- (0, 0, 1) `spruce_trapdoor[facing=south,open=true]`
- (1, 0, 1) `spruce_trapdoor[facing=south,open=true]`

## Почтовый ящик (`mailbox`)
у калитки

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `barrel[facing=north]`

## Пугало (`scarecrow`)
для огорода

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `{w}_fence`
- (-1, 1, 0) `{w}_fence`
- (1, 1, 0) `{w}_fence`
- (0, 2, 0) `carved_pumpkin[facing=north]`

## Манекен для тренировки (`training_dummy`)
для казарм

- (0, 0, 0) `{w}_fence`
- (0, 1, 0) `hay_block`
- (0, 2, 0) `hay_block`
- (-1, 1, 0) `{w}_fence`
- (1, 1, 0) `{w}_fence`

## Пасека (`beehive_stand`)
подсолнух на земле перед ульями

- (0, 0, 0) `{w}_slab[type=top]`
- (0, 1, 0) `beehive[facing=north]`
- (1, 0, 0) `{w}_slab[type=top]`
- (1, 1, 0) `beehive[facing=north]`
- (0, 0, -1) `sunflower[half=lower]`
- (0, 1, -1) `sunflower[half=upper]`

## Фонтан (`fountain`)
вода сверху стечёт в чашу; чашу ставь на твёрдое

- (-1, 0, -1) `stone_brick_slab[type=bottom]`
- (-1, 0, 0) `stone_brick_slab[type=bottom]`
- (-1, 0, 1) `stone_brick_slab[type=bottom]`
- (0, 0, -1) `stone_brick_slab[type=bottom]`
- (0, 0, 1) `stone_brick_slab[type=bottom]`
- (1, 0, -1) `stone_brick_slab[type=bottom]`
- (1, 0, 0) `stone_brick_slab[type=bottom]`
- (1, 0, 1) `stone_brick_slab[type=bottom]`
- (-2, 0, 0) `stone_brick_wall`
- (2, 0, 0) `stone_brick_wall`
- (0, 0, -2) `stone_brick_wall`
- (0, 0, 2) `stone_brick_wall`
- (0, 0, 0) `stone_bricks`
- (0, 1, 0) `stone_brick_wall`
- (0, 2, 0) `water`

## Костёр с бревнами (`campfire_seat`)
для лагеря

- (0, 0, 0) `campfire[lit=true]`
- (0, 0, -2) `{w}_log[axis=x]`
- (0, 0, 2) `{w}_log[axis=x]`
- (-2, 0, 0) `{w}_log[axis=z]`
- (2, 0, 0) `{w}_log[axis=z]`

## Надгробие (`grave`)
для кладбища, с цветами

- (0, 0, 0) `stone_brick_wall`
- (0, 1, 0) `stone_button[face=floor,facing=north]`
- (0, 0, 1) `coarse_dirt`
- (0, 0, 2) `coarse_dirt`

## Медная лампа 1.21 (`copper_lamp`)
лампа горит без редстоуна, если lit=true при установке (переключается сигналом)

- (0, 0, 0) `waxed_copper_bulb[lit=true]`
- (0, 1, 0) `waxed_copper_grate`

## Вентиляция (`vent`)
решётка пропускает свет: лампа под ней светит в комнату

- (0, 0, 0) `waxed_copper_grate`
- (1, 0, 0) `waxed_exposed_copper_grate`
- (0, -1, 0) `waxed_copper_bulb[lit=true]`

## Пьедестал из туфа (`tuff_pedestal`)
для трофеев 1.21

- (0, 0, 0) `chiseled_tuff_bricks`
- (0, 1, 0) `polished_tuff_wall`
- (0, 2, 0) `heavy_core`

## Хранилище-витрина (`vault_display`)
декоративно, работает только с ключом испытаний

- (0, 0, 0) `polished_tuff`
- (0, 1, 0) `vault[facing=north]`

## Стена автокрафтеров (`crafter_wall`)
для мастерских стимпанка

- (0, 0, 0) `crafter[orientation=north_up]`
- (1, 0, 0) `crafter[orientation=north_up]`
- (0, 1, 0) `waxed_copper_grate`
- (1, 1, 0) `waxed_copper_grate`

## Медная дверь в туфе (`copper_door_frame`)
медная дверь открывается рукой (в отличие от железной)

- (0, 0, 0) `waxed_copper_door[facing=north,half=lower,hinge=left]`
- (0, 1, 0) `waxed_copper_door[facing=north,half=upper,hinge=left]`
- (-1, 0, 0) `polished_tuff`
- (-1, 1, 0) `polished_tuff`
- (1, 0, 0) `polished_tuff`
- (1, 1, 0) `polished_tuff`
- (-1, 2, 0) `tuff_brick_stairs[facing=east,half=top]`
- (0, 2, 0) `chiseled_tuff`
- (1, 2, 0) `tuff_brick_stairs[facing=west,half=top]`

