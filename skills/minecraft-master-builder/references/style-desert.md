# Пустынный стиль: углублённо

Второй главный стиль. Охватывает Северную Африку, Ближний Восток, Месопотамию, Египет, юго-запад США (адоб, пуэбло) и фэнтезийные пустынные города.

## Что делает постройку пустынной
- **Толстые стены, мало окон.** Жара: окна узкие, глубокие (на 1-2 в стене), часто с решётками (`*_trapdoor`, `iron_bars`, `*_fence`).
- **Плоские крыши-террасы** с парапетом, на них жизнь: навесы из ткани, ковры, горшки. Купола над важными зданиями.
- **Объёмы-кубы** разной высоты, сросшиеся в кварталы; дворы внутри (атриум с фонтаном или деревом).
- **Тени важнее деталей.** Глубокие арки, лоджии, навесы, галереи с колоннами.
- **Светлый тёплый камень** с акцентами бирюзы, синего, терракоты и золота.
- **Зелень редкая и ценная**: пальмы (кастомные из `jungle_log`, `jungle_leaves`), оазис, кадки.

## Реальные пропорции (статистика)
По 384 чертежам стиля `sandstone` MineColonies (без воздуха и земли): `cut_sandstone` 16%, песчаниковые кирпичи (`domum_ornamentum:sand_stone_bricks`, `sand_bricks`) 19%, `sandstone` 6.5%, ступени и плиты 13%, `jungle_planks` 7% (дерево только джунглей), `terracotta` 4%, `jungle_leaves` 3.5% (пальмы, зелень), квадратные колонны 3%, `chiseled_sandstone` 1.2%, акцент `blue_wool` 0.8%, `decorated_pot` 0.5%.

Вывод: почти вся масса из 2-3 оттенков песчаника, дерево одно (джунгли), акцентный цвет один (синий), горшки как фирменная мелочь. В ванили без DO кирпичи заменяет `cut_sandstone` + `smooth_sandstone` + `sandstone`.

## Палитры пустыни (12)
1. **Классический песчаник**: `smooth_sandstone` / `cut_sandstone` / `chiseled_sandstone` / `sandstone` / `smooth_sandstone_slab` / `jungle_planks`, `blue_terracotta`
2. **Красная пустыня**: `smooth_red_sandstone` / `cut_red_sandstone` / `chiseled_red_sandstone` / `red_sandstone` / `smooth_red_sandstone_slab` / `orange_terracotta`
3. **Адоб (глина)**: `mud_bricks` / `packed_mud` / `stripped_jungle_log` (вига, балки торчат из стен) / `terracotta` / `mud_brick_slab` / `brown_terracotta`
4. **Пуэбло**: `smooth_red_sandstone` / `terracotta` / `stripped_spruce_log` (балки) / `orange_terracotta` / `cut_red_sandstone_slab` / `ladder`, `decorated_pot`
5. **Белый город (Средиземноморье, Магриб)**: `white_terracotta` / `smooth_sandstone` / `light_blue_terracotta` / `calcite` / `smooth_quartz_slab` / `cyan_glazed_terracotta`
6. **Египетский храм**: `sandstone` / `cut_sandstone` / `chiseled_sandstone` / `gold_block` (мелко) / `smooth_sandstone_stairs` / `blue_terracotta`, `orange_terracotta` (полосы)
7. **Месопотамия, зиккурат**: `mud_bricks` / `packed_mud` / `blue_glazed_terracotta` (ворота) / `terracotta` / `mud_brick_stairs` / `gold_block`
8. **Дворец султана**: `smooth_quartz` / `smooth_sandstone` / `waxed_oxidized_copper` (купола) / `cut_sandstone` / `waxed_oxidized_cut_copper_stairs` / `cyan_terracotta`, `gold_block`
9. **Рынок-базар**: `sandstone` / `stripped_jungle_log` / `red_wool`, `yellow_wool`, `orange_wool` (навесы) / `cut_sandstone` / `jungle_slab` / `barrel`, `decorated_pot`
10. **Пустынная крепость**: `sandstone` / `cut_sandstone` / `chiseled_sandstone` / `sandstone_wall` (зубцы) / `smooth_sandstone_stairs` / `iron_bars`
11. **Каньонный дом**: `terracotta` / `orange_terracotta` / `white_terracotta` / `smooth_red_sandstone` / `mud_brick_stairs` / `dead_bush`
12. **Оазис**: `smooth_sandstone` / `stripped_jungle_log` / `prismarine_bricks` (бассейн) / `sand` / `jungle_slab` / `jungle_leaves[persistent=true]`, `lily_pad`

## Приёмы
- **Плоская крыша с парапетом**: верх стены на 1 выше крыши, по краю `sandstone_wall` или ступени `half=top` наружу, водостоки (`*_trapdoor` торчит из стены или `lightning_rod[facing=east]` горизонтально).
- **Торчащие балки (вига)**: в адобе и пуэбло брёвна `stripped_jungle_log` или `stripped_spruce_log` выходят из стены на 1 под крышей ряд через 2 блока.
- **Арки**: стрельчатые (из ступеней `half=top`, 3-5 шириной, вершина блок) и подковообразные (шире в верхней части: ступени `half=top` развёрнуты внутрь у основания арки).
- **Решётки-машрабия**: окна закрыты `*_trapdoor` (джунгли, берёза), `*_fence`, `iron_bars`; на светлой стене тёмное дерево.
- **Навесы из ткани**: `*_wool` или ковры `*_carpet` на заборах над рынком и террасами, полосы двух цветов.
- **Купола**: `Build.dome` из `smooth_sandstone`, `white_terracotta`, медь `waxed_oxidized_copper` или синий акцент; барабан под куполом с узкими окнами; на вершине `lightning_rod` или `end_rod` как шпиль.
- **Минарет**: тонкая башня 3x3 до 5x5, балкон с кольцом ступеней `half=top`, наверху маленький купол.
- **Внутренний двор**: квадрат с фонтаном (`water` в чаше из `smooth_sandstone_slab`), пальма или кадка, галерея с колоннами вокруг.
- **Узоры**: полосы `chiseled_sandstone` раз в 3-4 блока высоты, рамки из `cut_sandstone`, плитка из глазурованной терракоты в одном месте (портал, фонтан).
- **Свет**: `lantern` на `chain` в арках, `soul_lantern` реже, свечи в нишах, `campfire` на рынке.

## Типы построек
| Постройка | Черты |
|---|---|
| Жилой дом 7x7 | куб с террасой, лестница снаружи на крышу, окна-щели, навес |
| Дом с двором 13x13 | кольцо комнат вокруг двора, галерея, фонтан |
| Рынок | улица прилавков с тканевыми навесами, горшки, бочки, верблюжья коновязь |
| Мечеть, храм | купол, минарет, двор с колоннадой, арочные порталы |
| Пирамида | ступенчатая или гладкая из `sandstone` и `smooth_sandstone`, вход с колоннами |
| Зиккурат | 3-5 ступенчатых террас, лестница в центре фасада, храм наверху |
| Пуэбло | кубы уступами вверх, лестницы между террасами, круглые печи |
| Караван-сарай | квадрат 21x21+ с двором, арочная галерея, ворота |
| Крепость | толстые стены с башнями, зубцы, ворота с аркой |
| Глиняная мечеть Сахеля (Дженне, Тимбукту) | платформа над площадью, стены `packed_mud` с пилястрами из `mud_bricks` через 3 блока, на каждой конус (`mud_brick_wall` и `end_rod`), торчащие балки `spruce_fence` рядами через 4 по высоте, башни на фасаде к Мекке, плоская кровля на балках с горшками над световыми колодцами, внутри лес столбов с арками, циновки из ковров; пример `examples/djenne-mosque/` |

## Растения пустыни
`cactus` (только на песке, ничего вплотную рядом), `dead_bush`, `short_grass` в оазисе, `sugar_cane` у воды, пальмы (`jungle_log` ствол 5-8 с изгибом, сверху крестом `jungle_leaves[persistent=true]` свисающими концами), `azalea` кустами, `potted_cactus`, `flowering_azalea` в кадках во дворе.

## Ошибки
- Песок как стройматериал (падает) и сплошной `sandstone` с шумной текстурой на всю стену без гладкого.
- Двускатные деревянные крыши в пустыне без причины.
- Большие окна во всю стену.
- Ноль тени: нет навесов, арок, галерей.
- Слишком много цветов: выбери один акцент (синий или бирюза) плюс золото мелко.
- Зелень всюду, как в лесу.
