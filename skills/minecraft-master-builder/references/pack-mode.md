# Стиль сборки: моды и правила

Сборка cld-mc "Create + MineColonies + Mystical Agriculture" для Java 1.21.1, NeoForge 21.1.248. Данные блоков взяты из jar копии сборки владельца (декабрь 2026): 53 мода с блоками, 7017 блоков, `scripts/data/blocks_pack.json`. Полный список с ID: `mods/index.md`.

## Когда включать
Только по просьбе: "для нашей сборки", "для колонии", "с модами", "с Create", "дирижабль", "Domum Ornamentum". Иначе ваниль. Если игрок играет на этой сборке, можно предложить вариант со стилем сборки одной строкой.

## Что брать для архитектуры (по важности)
1. **Domum Ornamentum** (`mods/domum-ornamentum.md`): фахверк любых материалов, черепица, колонны, панели, двери, светильники. Основа MineColonies.
2. **Ванильные блоки** остаются основой: моды дополняют, а не заменяют.
3. **Create** (`create.md`): камни (лимстоун, охрум, скория, азурин...), медная черепица, корпуса, окна, механизмы как архитектурный акцент.
4. **Quark** (`mods/quark.md`): вертикальные плиты, столбы, изгороди из листвы, книжные полки и сундуки всех пород, кирпичи из камней.
5. **Supplementaries** (`mods/supplementaries.md`): навесы, флаги, указатели, цветочные ящики, банки, часы, верёвки.
6. **Farmer's Delight** (`mods/farmersdelight.md`): кухни и кладовые.
7. **Copycats+** (`mods/copycats.md`): тонкие формы любых материалов (материал в nbt).
8. **Steam 'n' Rails, Bells and Whistles, Create Train Parts**: вокзалы и поезда.
9. **Create Aeronautics, Simulated, Offroad, Aeroworks, Create Propulsion, Create Thrusters** (`create-aeronautics.md`): суда.
10. **MineColonies и Structurize** (`minecolonies-styles.md`): хижины и подстановки.
11. Хранилища (Storage Drawers, Sophisticated Storage, Tom's Storage), Waystones, YUNG's Cave Biomes, Tradeworks, Trading Floor, кухни Create (Create Food, Confectionery, Winery, Cafe).

## Правила
- Каждый модовый ID проверяй: `python3 scripts/validate.py --mode pack --ids <id>` или по файлу постройки. Свойства есть у 23 модов из разобранных jar; у остальных 30 есть только имена (валидатор проверяет имя, свойства нет).
- Блоки с материалом в nbt (Domum Ornamentum, Copycats+) ставь только через `b.do(...)` или с `nbt=`; без nbt они выглядят как заготовка.
- `.nbt` с модовыми блоками загружается только в мире с этими модами. Для ванильного друга делай отдельный ванильный вариант.
- Версии модов могут обновиться: если блока нет в игре, смотри `mods/<мод>.md` и сообщи, какой jar был источником.
- Quark: часть модулей может быть выключена в конфиге сборки (`quark-common.toml`), редкие блоки Quark проверяй в игре.
