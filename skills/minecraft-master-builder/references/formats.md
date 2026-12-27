# mcb.py и форматы файлов

## 1. Координаты
`x` на восток, `y` вверх, `z` на юг, `(0,0,0)` северо-западный нижний угол. При сохранении постройка сдвигается в начало координат (`normalized`). Направления `facing`: north (к -z), south (к +z), west (к -x), east (к +x).

## 2. API `Build`
```python
import sys; sys.path.insert(0, '<скилл>/scripts')
from mcb import Build, write_style_pack
import furniture
b = Build('name', mode='vanilla')        # 'pack' для модов сборки
```
| Метод | Что делает |
|---|---|
| `set(x,y,z, block, nbt=None, **props)` | один блок; `block` с ID без `minecraft:` тоже можно; `None` удаляет |
| `get(x,y,z)`, `name_at(x,y,z)` | прочитать состояние или имя |
| `fill(x1,y1,z1,x2,y2,z2, block, hollow=False, replace=None)` | прямоугольник; `replace` меняет только этот блок |
| `clear(...)` | убрать блоки (станет воздух) |
| `walls(x1,y1,z1,x2,y2,z2, block)` | 4 стены коробки без пола и крыши |
| `pillar(x,z,y1,y2, block)`, `line(p1,p2, block)` | столб, линия (Брезенхем) |
| `circle(cx,y,cz,r, block, filled)`, `cylinder(cx,y1,cz,r,y2, block)`, `dome(cx,y,cz,r, block)` | круглые формы |
| `scatter(cells, blocks, seed)` | смесь блоков по весам: `[('cobblestone', 6), ('mossy_cobblestone', 2)]` |
| `gradient(cells, steps, seed, axis='y', only=None)` | градиент кластерами снизу вверх: `['mossy_stone_bricks', 'cracked_stone_bricks', 'stone_bricks']`, состояния блока сохраняются |
| `wear(cells, block, variants, seed)` | износ по логике: варианты блока гуще у земли и на углах |
| `layers_text(by_name=True, region=None)` | послойные планы; легенда по блокам, `region=(x1, z1, x2, z2)` для части большой постройки |
| `cells(x1,...,only=None)` | список клеток области (для своих циклов) |
| `door(x,y,z, block, facing, hinge)` | дверь обеими половинами |
| `bed(x,y,z, block, facing)` | кровать, `facing` от ног к изголовью |
| `tall(x,y,z, block)` | двухблочные растения и прочее с `half=lower/upper` |
| `stairs(x,y,z, block, facing, half)` | ступень (форма углов считается сама) |
| `gable_roof(x1,y,z1,x2,z2, stair, axis, ridge, fill, gable, top_slab)` | двускатная крыша со свесом и фронтонами |
| `hip_roof(x1,y,z1,x2,z2, stair, top)` | вальмовая |
| `window(x,y,z,w,h, axis, glass, sill, lintel, shutters, out)` | окно с подоконником, перемычкой, ставнями |
| `do(x,y,z, block, slots, **props)`, `do_fill(...)` | блок Domum Ornamentum с материалами (`mods/domum-ornamentum.md`) |
| `hut(kind, x,y,z, facing, ground_y, pack, tags)` | хижина MineColonies, якорь чертежа (`minecolonies-styles.md`) |
| `mirror_x(x1,x2,cx)` | отразить часть (симметричный фасад) |
| `furniture.place(b, key, x,y,z, front, wood, color, stone)` | мебель из каталога (`furniture.md`) |

Формы ступеней, заборов, стен, панелей пересчитываются при сохранении (`shapes.finalize`, `b.auto_shapes = False` выключает).

## 3. Сохранение
`b.save_all('out/name')` пишет:
- `name.nbt` ванильная структура (DataVersion 3955, с воздухом, чтобы вырезать место);
- `name.mcfunction` и `name_datapack.zip` (pack_format 48: структура `data/mmb/structure/name.nbt` и функция `mmb:name`);
- `name.blueprint` для Structurize и MineColonies;
- `name_materials.txt` (стаки, предметы, а не блоки: дверь 1 штука, двойная плита 2 плиты);
- `name_layers.txt` (слои с легендой);
- `name.png` превью, `name_info.json`.
По просьбе: `b.save_schem('name.schem')` (Sponge v2, WorldEdit, FAWE, Axiom) и `b.save_litematic('name.litematic')` (Litematica, нужен `litemapy`).

Конвертер: `python3 mcb.py convert файл.(nbt|blueprint|schem) out/name [nbt,mcfunction,...]`. Слои: `python3 mcb.py layers файл`.

## 4. Как вставить в мир
- **Датапак:** zip в `saves/<мир>/datapacks/`, `/reload`, затем `/place template mmb:name ~ ~ ~` (поворот: `/place template mmb:name ~ ~ ~ clockwise_90`). Или `/function mmb:name` ставит блоки относительно игрока.
- **Только .nbt:** положить в `saves/<мир>/generated/minecraft/structures/name.nbt`, тогда /place template minecraft:name ~ ~ ~ или блок структуры (`/give @s structure_block`, режим Load, имя minecraft:name). Блок структуры грузит до 48x48x48, `/place` без такого предела.
- **.mcfunction без датапака** не запускается: только внутри датапака.
- **Blueprint:** в папку `blueprints/<стиль>/` в папке игры (там же Structurize держит свой пакет со сканами), потом инструмент сборки Structurize (Build Tool) или хижина MineColonies. На сервере тот же путь на сервере.
- Предел `fill` в ванили 32768 блоков за команду. `mcb` пишет `fill` по рядам, так что предел не превышается; очистку объёма больше 32768 блоков (первая строка функции) делай частями, файл об этом предупреждает.

## 5. Чтение чужих файлов
`mcb.load(путь)` читает `.nbt`, `.blueprint`, `.schem`. Так можно взять постройку игрока или из библиотеки, проверить `validate.py`, посчитать материалы, сделать гибрид (вырезать часть и переставить).

Превью: `render.py file.nbt out.png [--views se,nw] [--scale 12] [--cut <y>]`; `--cut` срезает всё с высоты y (разрез для интерьера). Материалы: земля участка (нижние слои травы, земли, песка, камня рельефа) пишется отдельной строкой.
