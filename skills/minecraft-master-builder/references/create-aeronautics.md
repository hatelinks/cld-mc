# Create Aeronautics 1.3.2: воздушные суда, ангары, причалы

Режим сборки. Источник: `create-aeronautics-bundled-1.21.1-1.3.2.jar`, внутри три мода: `aeronautics` (полёт), `simulated` (физика конструкций, датчики, управление), `offroad` (колёса и бур). Физику считает библиотека Sable. Тексты механик взяты из ponder-сцен и подсказок jar.

## 1. Как летает судно
- Судно это **физическая конструкция** (Simulated Contraption). Блоки выделяют суперклеем или медовым клеем (Honey Glue, цепляет только физические конструкции), потом `simulated:physics_assembler`: зажать ПКМ и потянуть рычаг. Блоки по диагонали тоже входят. После сборки сборщик больше не нужен.
- Собранная конструкция живая: на ней можно ходить, открывать сундуки, ставить блоки. Отвалившаяся часть отделяется в отдельную конструкцию; две конструкции склеиваются слизью.
- У блоков есть вес. По тегам Sable: колёсные крепления тяжёлые, `offroad:rockcutting_wheel` сверхтяжёлый, штурвал и пружины лёгкие, ручки, таблички и тросовые крепления сверхлёгкие. Металл и камень тяжелее дерева и ткани, поэтому корпус лучше из досок, шерсти, оболочки.

### Подъёмная сила
1. **Аэростат.** Оболочка `aeronautics:white_envelope` (16 цветов, красятся красителем) замыкает объём; горячий воздух даёт подъём. Воздухонепроницаемы оболочка и любая шерсть (тег airtight). Вал через оболочку проводят в `aeronautics:white_envelope_encased_shaft`.
   - Горелка `aeronautics:adjustable_burner` под отверстием шара по редстоуну наполняет шар сверху вниз. Панель задаёт максимум, сила сигнала масштабирует выход. Подъём ограничен объёмом шара; блоки внутри шара уменьшают объём. Несколько горелок складывают выход. Синий огонь (variant soulful) только для вида.
   - Паровое сопло `aeronautics:steam_vent` то же, но паром: нужен котёл как у парового двигателя Create (тепло, вода, объём котла).
   - С высотой давление падает, подъём слабеет; судно зависает, где подъём равен весу. Меняя подъём, меняют высоту. Точное давление показывает `simulated:altitude_sensor`.
2. **Левитит** `aeronautics:levitite` (и `aeronautics:pearlescent_levitite`): достаточное количество держит конструкцию в воздухе, но сам не поднимает, нужны другие силы. На малой скорости сильно тормозит движение, на большой меньше. Получают кристаллизацией `aeronautics:levitite_blend` (жидкость) от тепла; часть блоков формы разрушается при кристаллизации, так льют форму.
3. **Пропеллеры вверх.** `aeronautics:gyroscopic_propeller_bearing` держит винт вертикально (вертолёты), вниз головой стабилизирует тяжёлый верх. Сигнал редстоуна сбрасывает наклон.

### Тяга и управление
- `aeronautics:propeller_bearing` крепит винт к блоку перед собой. Винт: любая конструкция, где не меньше 2 парусоподобных блоков; больше парусов, выше КПД. Обратное вращение или ключ разворачивают тягу. В набегающем потоке тяга падает.
- Готовые винты-блоки: `aeronautics:wooden_propeller`, `aeronautics:andesite_propeller`, `aeronautics:smart_propeller` (сам наклоняется, чтобы смотреть вверх).
- Паруса Create на движущемся судне дают подъём поперёк поверхности (крылья); `simulated:white_symmetric_sail` (16 цветов) даёт только сопротивление: рули и стабилизаторы. Симметричные паруса цепляются друг к другу без клея, удобно для ветряков.
- Сопло `create:nozzle` на вентиляторе отталкивает судно от стен и воды рядом (зависание у причала).
- Двигатель на борту: `simulated:white_portable_engine` (16 цветов) жжёт топливо, с огненным тортом сильнее.
- Управление: `simulated:steering_wheel` (точный поворот, компаратор читает угол), `simulated:throttle_lever` (аналоговый сигнал), `simulated:linked_typewriter` (клавиши на частоты Redstone Link), `simulated:navigation_table` (сигнал в сторону цели), `simulated:swivel_bearing` (поворотный узел, вал проходит насквозь), `simulated:torsion_spring` (поворот в пределах угла с возвратом), `simulated:directional_gearshift`, `simulated:analog_transmission`.
- Датчики: высоты `simulated:altitude_sensor`, наклона `simulated:gimbal_sensor`, скорости `simulated:velocity_sensor`, луч `simulated:laser_pointer` с `simulated:laser_sensor`, `simulated:optical_sensor` (расстояние до блока). Логика: `simulated:redstone_accumulator`, `simulated:redstone_inductor` (плавное изменение сигнала, задержки до часа), `simulated:redstone_magnet`.
- Связь с землёй: `simulated:docking_connector` (парой, жёсткая стыковка, через неё идут предметы и жидкости; компаратор читает прогресс), `simulated:rope_winch` с `simulated:rope_connector` (лебёдка на тросе), `simulated:spring`.
- Таблички с именем судна `simulated:white_nameplate`, ручки `simulated:iron_handle`, `simulated:copper_handle`.
- Колёса: `offroad:wheel_mount` с шинами (предметы), бур `offroad:borehead_bearing` с `offroad:rockcutting_wheel` (крутится в 4 раза медленнее входа).
- Пушка `aeronautics:mounted_potato_cannon`: заряжается вращением, стреляет по сигналу.

### Дополнения в сборке (только ID, механику смотреть в игре)
- Aeroworks: `aeroworks:control_desk`, `aeroworks:control_stand`, `aeroworks:joystick`, `aeroworks:gyroscope`, `aeroworks:mechanical_servo`, `aeroworks:stepper_servo` (пульты мостика).
- Create Propulsion: `createpropulsion:thruster`, `createpropulsion:vector_thruster`, `createpropulsion:wing`, `createpropulsion:tempered_wing`, `createpropulsion:copycat_wing`, `createpropulsion:reaction_wheel`, `createpropulsion:stirling_engine`, `createpropulsion:solid_burner`, `createpropulsion:liquid_burner`, `createpropulsion:tilt_adapter`.
- Create Thrusters (Gadgets & Gizmos): `createthrusters:thruster`, `createthrusters:rcs_thruster`, `createthrusters:aileron_bearing`, `createthrusters:ship_dock`, `createthrusters:ship_coupler`, `createthrusters:ship_control_module`, `createthrusters:acc_display`.
- Compact Flap: `compactflap:compact_flap_bearing` (поворотные закрылки).
- Create High Seas (корабли на воде): `create_high_seas:white_sail`, `create_high_seas:rudder`, `create_high_seas:anchor`, `create_high_seas:buoy`, `create_high_seas:boat_engine`, `create_high_seas:wind_vane`.
- Create Submarine: `create_submarine:ballast_tank`, `create_submarine:submarine_propeller`, `create_submarine:sonar`, `create_submarine:floater`.

## 2. Как проектировать судно красиво
- **Силуэт:** корпус лодкой (киль из `minecraft:spruce_log` или `minecraft:stripped_dark_oak_log`, борта ступенями и плитами с изгибом к носу), шар над корпусом длиной 1.5-2 корпуса, между ними стропы из `minecraft:chain` или `create:andesite_bars` и мачты `minecraft:spruce_fence`.
- **Шар:** вытянутый эллипсоид или "сигара" (дирижабль), снизу горловина над горелкой. Полосы цвета вдоль шара (2-3 цвета оболочки), рёбра из `minecraft:dark_oak_fence` или `create:metal_girder` поверх.
- **Палитра (стимпанк):** `minecraft:spruce_planks`, `minecraft:dark_oak_planks`, `create:brass_casing`, `create:copper_casing`, `create:brass_block`, `minecraft:waxed_cut_copper`, `aeronautics:brown_envelope`, `aeronautics:white_envelope`, `aeronautics:red_envelope`.
- **Палитра (средневековая ладья):** `minecraft:oak_planks`, `minecraft:spruce_planks`, `minecraft:spruce_log`, `minecraft:white_wool`, `minecraft:red_wool`, `aeronautics:white_envelope`, `create:andesite_casing`.
- **Вес:** тяжёлые блоки (металл, камень) ближе к центру и вниз, иначе судно кренится. Симметрично по длине.
- **Мостик:** нос или корма, остекление `create:framed_glass_pane`, штурвал `simulated:steering_wheel`, рычаги `simulated:throttle_lever`, `simulated:navigation_table`.
- **Винты:** по бокам кормы на выносных балках или сзади по центру. Не ставь винт в шар.

## 3. Ангары, причалы, порты
- **Причальная мачта:** башня 5x5 высотой 20-40 (каменный низ, деревянный или металлический верх), наверху площадка с `simulated:docking_connector` и лебёдкой `simulated:rope_winch`, лестница или лифт `create:elevator_pulley` внутри. Фонари на верхушке, флажки (шерсть, баннеры).
- **Ангар:** пролёт шире судна на 4-6 блоков и выше на 3-4, длина больше на 6-8. Арочный или двускатный свод из `create:metal_girder` и `create:industrial_iron_block`, кровля медная (`create:waxed_copper_shingles`) или из ели. Ворота огромные: створки на `create:mechanical_bearing` или сдвижные на `create:mechanical_piston`, полотно из досок или `create:framed_glass`. Внутри мостки на высоте палубы из `create:andesite_scaffolding`, причальные стыковки, склад (`create:item_vault`) и заправка (`create:fluid_tank`) рядом.
- **Причал на воде для кораблей:** настил из `minecraft:spruce_planks` и `minecraft:spruce_slab` на сваях `minecraft:stripped_spruce_log`, кнехты `minecraft:spruce_fence` с `minecraft:chain`, краны на `create:mechanical_bearing`, маяк.
- **Небесный порт:** площадка на скале или башнях, несколько мачт по кругу, таможня и таверна рядом, указатели `supplementaries:way_sign` в режиме сборки.

## 4. Ошибки
- Шар без замкнутого объёма (дыры, щели у вала без обшитого вала): воздух уходит, подъёма нет.
- Слишком много блоков внутри шара: объём меньше, подъёма меньше.
- Судно не помещается в ангар при крене: запас по ширине и высоте обязателен.
- Металлические палубы целиком: тяжело, нужен больший шар.
- Огонь горелки рядом с шерстью и деревом не горит от горелки, но обычный огонь, лава и лампы с огнём могут поджечь деревянный корпус.
