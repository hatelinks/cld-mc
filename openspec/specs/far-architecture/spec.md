# far-architecture Specification

## Purpose
Слои мода cld_far (дальний рельеф по сиду tcw) и что от чего может зависеть. Карта классов в `docs/cld_far.md`. Проверка: `python3 -I openspec/check_deps.py`.

Слои:
- `dev.cld.far.gen`: выбор тайлов (`LodTree`), выборка и сетка тайла (`TileMesh`, пост-режимы `ColumnTile`), столбы (`Pillars`), породы скал (`RockLook`), посещённые чанки (`Seen`). Чистая Java поверх `dev.cld.tcw.gen`.
- `dev.cld.far`: общий код (точка входа `FarMod`, пакет с сидом `SeedPayload`, настройки `FarConfig`). Работает и на сервере.
- `dev.cld.far.client`: рендер, маска чанков, кэш тайлов, палитра биомов, клавиши и команды. Только клиент.
- `shaders/core/far_terrain.*`: шейдер.
- `far/tools/FarPreview.java`: проверка вне игры без libs.

## Requirements

### Requirement: Пакет gen без Minecraft
Классы `dev.cld.far.gen` SHALL ссылаться только на `java.*`, `dev.cld.far.gen` и `dev.cld.tcw.gen`. Настройки вида приходят в `TileMesh.Style`, палитра через интерфейс `TileMesh.Palette`, а не из `FarConfig` или `BiomePalette` напрямую.

#### Scenario: FarPreview без libs
- **WHEN** выполняется `javac -d /tmp/far tcw/src/main/java/dev/cld/tcw/gen/*.java far/src/main/java/dev/cld/far/gen/*.java far/tools/FarPreview.java`
- **THEN** сборка проходит, и FarPreview рисует кадр

#### Scenario: gen берёт настройки из конфига
- **WHEN** в `Pillars` или `TileMesh` добавлен `import dev.cld.far.FarConfig`
- **THEN** `check_deps.py` выдаёт ошибку `far-gen-pure`

### Requirement: Клиентский код отдельно от общего
`FarMod`, `SeedPayload` и `FarConfig` SHALL NOT ссылаться на `net.minecraft.client` и `com.mojang.blaze3d`: мод ставится на сервер, чтобы передать сид. Клиент (`dev.cld.far.client`) вызывается только полным именем внутри `FMLEnvironment.dist.isClient()` или из обработчика пакета, который регистрируется только для клиента.

#### Scenario: Сервер с cld_far
- **WHEN** выделенный сервер грузит cld_far
- **THEN** классы `dev.cld.far.client` не загружаются

### Requirement: Без рельефа в пещерах и под водой
Дальний рельеф SHALL рисоваться только на этапе `AFTER_SKY`, когда камера не в жидкости, без слепоты и не под землёй, а после него буфер глубины очищается, чтобы чанки игры рисовались поверх.

#### Scenario: Игрок в пещере
- **WHEN** камера под землёй
- **THEN** `FarClient` не вызывает `FarRenderer.render`

### Requirement: Кэш тайлов и его формат
Изменение того, что пишется в `TileMesh.Samples`, SHALL поднимать `TileCache.FORMAT`, иначе с диска (`cld_far_cache/`) читается старый кэш в новом формате. Поля выборки за краем тайла (индексы 0 и m-1) считаются полностью, с палитрой.

#### Scenario: Поменяли выборку
- **WHEN** `check_deps.py --base origin/main` видит изменения `Samples` или `sample(` в `TileMesh.java` без изменения `TileCache.java`
- **THEN** печатается предупреждение поднять `FORMAT`

### Requirement: Версия и карта кода
Каждое изменение кода cld_far SHALL поднимать `VERSION` в `far/build.sh` и обновлять `docs/cld_far.md` в том же PR. Шейдер проверяется `glslangValidator` до выпуска.

#### Scenario: Изменение без версии
- **WHEN** `check_deps.py --base origin/main` видит изменения в `far/src/` без изменения `VERSION=` или `docs/cld_far.md`
- **THEN** печатается предупреждение
