# Create 6.0.10 в постройках

Режим сборки (`--mode pack`). Данные взяты из jar `create-1.21.1-6.0.10.jar`: ID из blockstates, нагрузки из `AllBlocks` (CStress), пределы из `CKinetics`. В конфиге сервера их можно поменять, это значения по умолчанию.

Содержание: 1. Как работает вращение; 2. Источники и потребители (таблица); 3. Пределы; 4. Блоки для архитектуры; 5. Как прятать и показывать механику; 6. Типовые здания; 7. Поезда и станции; 8. Ошибки.

## 1. Вращение и нагрузка
- **Скорость** в об/мин (RPM), до 256. Источник задаёт скорость, сеть валов передаёт её.
- **Нагрузка** (stress, SU). Потребитель берёт `impact x RPM`. Источник даёт `capacity x RPM`. Если сумма потребителей больше, вся сеть останавливается (перегрузка).
- Шестерни: малая `create:cogwheel` с большой `create:large_cogwheel` под углом удваивают или делят скорость пополам. Направление чередуется у соседних шестерён.
- `create:gearbox` поворачивает ось на 90 градусов и меняет направление, `create:encased_chain_drive` передаёт вращение по цепочке корпусов (без смены скорости), `create:adjustable_chain_gearshift` меняет скорость по редстоуну (x2 при сигнале).
- `create:clutch` с сигналом рвёт передачу, `create:gearshift` с сигналом разворачивает направление, `create:sequenced_gearshift` поворачивает на заданный угол или расстояние (лифты, ворота).
- `create:rotation_speed_controller` (латунь) задаёт точную скорость на большой шестерне сверху.
- `create:speedometer` и `create:stressometer` показывают скорость и запас, у обоих есть выход для компаратора.

## 2. Источники и потребители (значения по умолчанию)
| Блок | Роль | SU на 1 RPM | Заметки |
|---|---|---|---|
| `create:hand_crank` | источник | 8 | ручной, 32 RPM, тратит голод |
| `create:copper_valve_handle` | источник | 8 | то же, цветные `create:red_valve_handle` и др. |
| `create:water_wheel` | источник | 32 | 8 RPM, вода сбоку или сверху течёт по лопастям, лопасти можно обшить любыми досками (ПКМ доской) |
| `create:large_water_wheel` | источник | 128 | 3x3, 4 RPM |
| `create:windmill_bearing` | источник | 512 | минимум 8 парусов, каждые 8 парусов дают 1 RPM, поэтому запас растёт с числом парусов; паруса `create:sail_frame`, `create:white_sail` и цветные |
| `create:steam_engine` | источник | 1024 | на котле из `create:fluid_tank` над `create:blaze_burner`; уровень котла зависит от тепла, воды и объёма |
| `create:creative_motor` | источник | 16384 | только творческий |
| `create:encased_fan` | потребитель | 2 | гонит воздух на 20 блоков, через огонь, лаву, воду обрабатывает предметы |
| `create:turntable` | потребитель | 4 | крутит игрока и мобов |
| `create:millstone` | потребитель | 4 | помол |
| `create:crushing_wheel` | потребитель | 8 | парой, в разные стороны |
| `create:mechanical_press` | потребитель | 8 | над `create:depot` или лентой, сверху на 2 |
| `create:mechanical_mixer` | потребитель | 4 | над `create:basin`, с горелкой под бассейном для нагрева |
| `create:mechanical_pump` | потребитель | 4 | по трубам `create:fluid_pipe` |
| `create:hose_pulley` | потребитель | 4 | качает или сливает целое озеро |
| `create:weighted_ejector` | потребитель | 2 | бросает предметы до 32 блоков |
| `create:mechanical_drill`, `create:mechanical_saw`, `create:deployer` | потребители | 4 | |
| `create:mechanical_bearing`, `create:clockwork_bearing` | потребители | 4 | крутят собранную конструкцию |
| `create:rope_pulley`, `create:elevator_pulley` | потребители | 4 | лифт до 384 блоков веревки |
| `create:mechanical_crafter`, `create:mechanical_arm` | потребители | 2 | |
| `create:chain_conveyor` | потребитель | 1 | цепной конвейер на шестернях, до 32 блоков, до 4 связей |

Валы, шестерни, коробки передач, ремни, `create:flywheel` нагрузку не дают. Ремень `create:belt` до 20 блоков, ставится предметом между двумя валами.

Пример расчёта мельницы: ветряк из 24 парусов крутится на 3 RPM и даёт 512x3 = 1536 SU. Передачей шестернями скорость поднимают до 12 RPM, запас не меняется. Жернов на 12 RPM берёт 4x12 = 48 SU, пресс 8x12 = 96 SU. Значит, ветряк держит жернов и до 15 прессов.

## 3. Пределы конструкций (CKinetics)
- `maxBlocksMoved` 2048 блоков в одной движущейся конструкции.
- `maxChassisRange` 16: шасси `create:linear_chassis`, `create:radial_chassis` цепляют блоки на расстоянии до 16.
- `maxPistonPoles` 64: удлинители `create:piston_extension_pole` у `create:mechanical_piston`.
- `maxRopeLength` 384 у шкивов.
- `maxEjectorDistance` 32; вентилятор толкает и тянет на 20.
- Ветряк: минимум 8 парусов, 8 парусов на 1 RPM.
- Блоки конструкции склеивают суперклеем (предмет Super Glue) или шасси; липкие поршни и `create:sticker` цепляют соседей.

## 4. Блоки Create для архитектуры
**Корпуса (как стеновой материал):** `create:andesite_casing` (серый с деревом), `create:brass_casing` (тёплый латунный), `create:copper_casing`, `create:railway_casing` (тёмный, поезда), `create:shadow_steel_casing`, `create:refined_radiance_casing` (светлые, редкие). Корпусами обшивают валы и шестерни: `create:andesite_encased_shaft`, `create:brass_encased_cogwheel`, `create:andesite_encased_large_cogwheel`.

**Камни Create** (у каждого есть формы cut, polished cut, cut bricks, small bricks, layered, pillar, плиты, ступени, стены): `create:asurine` (синий), `create:crimsite` (красный), `create:limestone` (светлый беж), `create:ochrum` (охра), `create:scorchia` (тёмный), `create:scoria` (бурый), `create:veridium` (зелёный). Примеры: `create:cut_limestone_bricks`, `create:small_ochrum_bricks`, `create:polished_cut_scoria`, `create:layered_asurine`, `create:limestone_pillar`. Эти же формы есть у ванильных камней внутри Create: `create:cut_andesite_bricks`, `create:cut_tuff_bricks`, `create:cut_calcite`, `create:cut_dripstone_bricks`, `create:cut_deepslate_bricks`, `create:cut_granite_bricks`, `create:cut_diorite_bricks`.
- Лимстоун и охрум отлично подходят пустынному стилю, скорчия и скория для индустриального и тёмного средневековья, азурин для морских построек.

**Медная кровля:** `create:copper_shingles`, `create:copper_shingle_stairs`, `create:copper_shingle_slab`, `create:copper_tiles` и их стадии (`create:exposed_copper_shingles`, `create:weathered_copper_shingles`, `create:oxidized_copper_shingles`) и вощёные (`create:waxed_copper_shingles` и т. д.). Для крыш, которые не должны менять цвет, только вощёные.

**Стекло:** `create:framed_glass`, `create:tiled_glass`, `create:horizontal_framed_glass`, `create:vertical_framed_glass` и панели (`create:framed_glass_pane`), двери `create:framed_glass_door`, люки `create:framed_glass_trapdoor`. Деревянные окна: `create:oak_window`, `create:spruce_window_pane`, `create:dark_oak_window` и т. д. Железные: `create:ornate_iron_window`, `create:industrial_iron_window`, `create:weathered_iron_window`.

**Металл:** `create:industrial_iron_block`, `create:weathered_iron_block`, `create:brass_block`, `create:zinc_block`, `create:andesite_alloy_block`; решётки `create:andesite_bars`, `create:brass_bars`, `create:copper_bars`; лестницы `create:andesite_ladder`, `create:brass_ladder`, `create:copper_ladder`; леса `create:andesite_scaffolding`, `create:brass_scaffolding`, `create:copper_scaffolding`; балки `create:metal_girder` (фермы мостов, перекрытия), кронштейны `create:wooden_bracket`, `create:metal_bracket` (крепятся к валам и трубам).

**Двери:** `create:andesite_door`, `create:brass_door`, `create:copper_door`, `create:train_door`, `create:train_trapdoor` (раздвижные).

**Мелочи:** сиденья `create:red_seat` (16 цветов), скатерти `create:white_table_cloth`, `create:andesite_table_cloth`, лампы `create:rose_quartz_lamp`, плитка `create:rose_quartz_tiles`, `create:small_rose_quartz_tiles`, часы `create:cuckoo_clock`, табло `create:display_board`, `create:nixie_tube`, табличка `create:placard`, почтовый ящик `create:white_postbox`, колокол `create:desk_bell`, свисток `create:steam_whistle`, ящик для инструментов `create:white_toolbox`, буфер `create:item_vault` (большой склад, растёт блоками), бочки `create:fluid_tank`.

## 5. Как вписать механику в здание
- **Показать:** главный механизм (водяное колесо, ветряк, маховик) делается фасадом здания. Колесо в нише стены с аркой, ветряк на башне над крышей, паровой двигатель за большими окнами.
- **Спрятать передачу:** валы в стенах в обшивке (`create:andesite_encased_shaft`, `create:brass_encased_shaft`), под полом с люками для обслуживания, вертикальные валы в колоннах; `create:encased_chain_drive` вместо длинной видимой цепочки.
- **Материалы:** андезитовый корпус дружит с елью, тёмным дубом, булыжником, туфом; латунь с тёмным дубом, кирпичом, песчаником; медь с кирпичом и тёмным деревом; railway casing с глубинным сланцем и чёрным бетоном.
- **Масштаб:** механизмы читаются как "машинное отделение". Дай им помещение высотой 5-8, мостки из `create:andesite_scaffolding`, решётки, лестницы.
- **Звук и свет:** `create:steam_whistle` на крыше фабрики, свет `create:rose_quartz_lamp` по редстоуну.
- Ремни и депо ставятся только по одному уровню; ремень можно обшить корпусом (`casing=` в состоянии), тогда он похож на конвейер в коробе.

## 6. Типовые здания
- **Водяная мельница (средневековье):** дом 9x7 из булыжника и ели, колесо `create:water_wheel` (или `create:large_water_wheel`) с торца в канале, вал в стене до жернова `create:millstone` в центре зала, мешки (бочки) вокруг. Канал с водой источниками и течением сверху на колесо.
- **Ветряная мельница:** каменная башня-усечённый конус 7x7 наверху 5x5, `create:windmill_bearing` в стене на высоте 10-14, крылья из `create:sail_frame` и `create:white_sail` 4 луча по 4-6 парусов (16-24 паруса, 2-3 RPM, 1024-1536 SU), вертикальный вал в центре башни вниз к жерновам и прессам.
- **Пекарня и кухня Create:** миксер над бассейном, пресс, печь; деревянный фахверк, витрина `create:spruce_window`.
- **Котельная:** котёл 3x3x3 из `create:fluid_tank` с горелками под ним, паровой двигатель на стенке бака, вал наружу; кирпичный корпус, высокая труба из `minecraft:bricks` с `minecraft:campfire[lit=true,signal_fire=true]` для дыма.
- **Лифт:** `create:elevator_pulley` над шахтой, кабина из досок и `create:framed_glass` на суперклее, `create:elevator_contact` на каждом этаже. Шахта открытая с решётками или в стеклянной башне.
- **Мост с подъёмом:** пролёт на `create:mechanical_bearing` или `create:mechanical_piston`, фермы `create:metal_girder`.
- **Ворота замка:** решётка опускается на `create:rope_pulley` или поршнях, механизм в надвратной башне.

## 7. Поезда (Create, Steam 'n' Rails)
- Путь `create:track` (и деревянные и другие пути Steam 'n' Rails `railways:*_track`), станция `create:track_station`, сигнал `create:track_signal`, наблюдатель `create:track_observer`.
- Тележки: `create:small_bogey`, `create:large_bogey`, на них корпус из любых блоков, `create:controls` в кабине. Поезд собирается на станции.
- Габарит под пути: свободно 3-4 блока в ширину на путь, над рельсом 4-5 в высоту; платформа на 1 выше рельса (`bellsandwhistles:station_platform`).
- Вокзал: навес из `create:metal_girder` и стекла, часы `create:cuckoo_clock` или `create:display_board` с расписанием через `create:display_link`.

## 8. Ошибки
- Перегрузка сети: проверяй расчёт SU, ставь `create:stressometer`.
- Колесо без потока: вода должна течь по лопастям, неподвижный источник не крутит.
- Шестерни рядом с неправильным направлением блокируют друг друга (сеть ломается). Соседние малые шестерни крутятся навстречу.
- Скорость выше 256 невозможна, вентиляторы на высокой скорости дают больше дальности обработки, а не дальше 20.
- Медь без воска на кровле позеленеет. Вощёные варианты сохраняют цвет.
