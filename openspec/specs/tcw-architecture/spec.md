# tcw-architecture Specification

## Purpose
Слои мода tcw (тип мира TelipailoCraft) и что от чего может зависеть. Подробная карта классов в `docs/tcw.md`, здесь только правила, которые нельзя нарушать при изменениях. Проверка: `python3 -I openspec/check_deps.py`.

Слои:
- `dev.cld.tcw.gen`: модель рельефа на чистой Java (Macro, Hydro, Terrain, Caves, Rocks, Islands, Archipelago, EndLands, Options, MapRender, Simplex).
- `dev.cld.tcw`: связь с Minecraft (регистрация, функция плотности, источник биомов, фичи, спавн, команды, помощники ускорений).
- `dev.cld.tcw.mixin`: миксины в генерацию игры, все записаны в `tcw.mixins.json`.
- `dev.cld.tcw.client`, `mixin.client`, `mixin.cirrus`: только клиент (экран карты, настройки мира, кнопки, облака Cirrus).
- `tcw/tools`: превью и замеры вне игры.
- `tools/build_data.py`: все json мира генерируются из ванильных файлов при сборке.

## Requirements

### Requirement: Пакет gen без Minecraft
Классы `dev.cld.tcw.gen` SHALL ссылаться только на `java.*` и на сам `dev.cld.tcw.gen`. Импорты и полные имена классов Minecraft, NeoForge, Mojang и других пакетов мода в нём запрещены.

#### Scenario: Генератор собирается без libs
- **WHEN** в облаке без libs NeoForge выполняется `javac -d /tmp/tcw tcw/src/main/java/dev/cld/tcw/gen/*.java tcw/tools/*.java`
- **THEN** сборка проходит, и Preview, Bench, Find, Sky, Sea, EndView, Dbg запускаются

#### Scenario: В gen попал класс игры
- **WHEN** в файл из `gen` добавлен `import net.minecraft.core.BlockPos`
- **THEN** `check_deps.py` выдаёт ошибку `tcw-gen-pure` и код выхода 1

### Requirement: tcw не зависит от cld_far
Код tcw SHALL NOT ссылаться на `dev.cld.far`. Связь только в одну сторону: cld_far читает tcw.

#### Scenario: Ссылка на cld_far из tcw
- **WHEN** любой класс tcw упоминает `dev.cld.far.*`
- **THEN** `check_deps.py` выдаёт ошибку `tcw-no-far`

### Requirement: Клиентский код отдельно от общего
Общий код (всё, кроме клиентских пакетов) SHALL NOT ссылаться на `net.minecraft.client` и `com.mojang.blaze3d`, потому что tcw ставится и на выделенный сервер. Клиентские пакеты мода из общего кода вызываются только полным именем внутри проверки `FMLEnvironment.dist.isClient()`, без import.

#### Scenario: Клиентская регистрация
- **WHEN** `TcwMod` запускается на сервере
- **THEN** `dev.cld.tcw.client.ClientSetup` не загружается, потому что вызов стоит внутри `if (... dist.isClient())`

#### Scenario: Общий класс импортирует клиент
- **WHEN** в `Spawn` добавлен `import net.minecraft.client.Minecraft`
- **THEN** `check_deps.py` выдаёт ошибку `client-isolation`

### Requirement: Все миксины записаны в конфиг
Каждый класс в `dev.cld.tcw.mixin` и подпакетах SHALL быть записан в `tcw.mixins.json` (подпакет `client` в раздел `client`) или в `tcw.cirrus.mixins.json` (подпакет `cirrus`), и каждая запись SHALL иметь файл. Вложенные аксессоры пишутся как `Класс$Вложенный`.

#### Scenario: Забыли записать миксин
- **WHEN** в `mixin/` есть файл, которого нет в конфиге
- **THEN** `check_deps.py` выдаёт ошибку `mixin-registry`

### Requirement: Ускорения не меняют мир
Миксины и помощники ускорений (`SkyBound`, `NoiseFillMixin`, `AquiferMixin`, `BeardifierMixin`, `Precheck`, `OreSkip`, `ReplaceBlobsMixin`, `FluidPostProcessMixin`, `RingCache`) SHALL давать тот же мир, что без них. Новое ускорение генерации принимается только со сверкой мира до и после и с замером `qa/bench/server_pregen.sh`.

#### Scenario: Новое ускорение
- **WHEN** в предложении изменения есть новое ускорение генерации
- **THEN** в tasks.md есть шаг сверки мира с той же версией без ускорения и шаг замера скорости

### Requirement: Версия и карта кода
Каждое изменение кода tcw SHALL поднимать `VERSION` в `tcw/build.sh` и обновлять `docs/tcw.md` в том же PR. Новая версия выходит только пререлизом (`tools/publish_prerelease.sh`).

#### Scenario: Изменение без версии
- **WHEN** `check_deps.py --base origin/main` видит изменения в `tcw/src/` без изменения `VERSION=` или `docs/tcw.md`
- **THEN** печатается предупреждение
