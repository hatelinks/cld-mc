# tcw-far-contract Specification

## Purpose
Договор между tcw и cld_far: что cld_far берёт из tcw, что повторяет у себя и что из-за этого нельзя менять в одном моде, не тронув другой. Самое хрупкое место сборки: cld_far собирается против исходников `../tcw`, но в игре стоит отдельный jar tcw любой версии из диапазона в `neoforge.mods.toml`.

## Requirements

### Requirement: Открытая часть tcw для cld_far
cld_far SHALL брать из tcw только пакет `dev.cld.tcw.gen` (Terrain, Macro, Options, MapRender, Simplex, Archipelago, Islands и др.) и класс `dev.cld.tcw.Worlds` (на сервере: тип мира, `seedFrom`, `SEED_NOISE`, `currentOptions`). Фичи, источник биомов, миксины и клиент tcw cld_far не трогает.

#### Scenario: cld_far лезет в источник биомов
- **WHEN** в cld_far добавлен `import dev.cld.tcw.TcwBiomeSource`
- **THEN** `check_deps.py` выдаёт ошибку `far-tcw-api`

#### Scenario: Нужен новый класс tcw
- **WHEN** cld_far нужно что-то из tcw вне gen и Worlds
- **THEN** сначала меняется этот договор (предложение в `openspec/changes/`), список `FAR_TCW_API` в `check_deps.py` и `docs/cld_far.md`

### Requirement: Нижняя версия tcw
Нижняя граница `versionRange` у зависимости `tcw` в `far/src/main/resources/META-INF/neoforge.mods.toml` SHALL быть не больше версии в `tcw/build.sh` и SHALL подниматься, когда cld_far начинает пользоваться новым в `tcw.gen` (поле, метод, значение `Options.world`).

#### Scenario: Требуемый tcw ещё не вышел
- **WHEN** в toml стоит `[0.9.0,)`, а в `tcw/build.sh` 0.8.0
- **THEN** `check_deps.py` выдаёт ошибку `far-needs-tcw`

### Requirement: Копии логики tcw в cld_far
Четыре места в cld_far повторяют tcw и SHALL меняться вместе с оригиналом:
- `far/gen/Pillars` повторяет `Terrain.pillars` (центр, радиус, высота из хеша ячейки);
- `far/client/BiomePalette` повторяет выбор биома `TcwBiomeSource.pick` у поверхности;
- `far/gen/RockLook` и `ColumnTile.rocks` повторяют `RockFeature` и `Palette` (скала по перепаду к соседям, стиль столбца по весам, порода по слою в 4 блока, осыпи);
- `SeedPayload` передаёт все поля `Options` (при новом поле растёт версия канала в `FarMod.onPayloads`).

#### Scenario: Поменяли столбы в tcw
- **WHEN** `check_deps.py --base origin/main` видит изменение строк с `pillars` в `Terrain.java` без изменения `Pillars.java`
- **THEN** печатается предупреждение

#### Scenario: Поменяли скалы в tcw
- **WHEN** изменён `RockFeature.java` или `Palette.java` без `RockLook.java`
- **THEN** печатается предупреждение

#### Scenario: Поменяли биомы или настройки
- **WHEN** изменён `TcwBiomeSource.java` без `BiomePalette.java` или `Options.java` без `SeedPayload.java`
- **THEN** печатается предупреждение

### Requirement: Кэш помнит версию tcw
Ключ дискового кэша cld_far SHALL включать сид генератора, настройки мира и версию установленного tcw (`FarRenderer`, `worldId`), чтобы после обновления tcw старые тайлы не показывались.

#### Scenario: Обновили tcw
- **WHEN** игрок ставит новую версию tcw и заходит в старый мир
- **THEN** cld_far считает тайлы заново в новой папке кэша

### Requirement: Сид генератора, а не сид мира
cld_far SHALL получать сид `Terrain` от сервера (`Worlds.seedFrom` по шуму `tcw:seed`), а не считать его из сида мира. Без пакета `SeedPayload` дальний рельеф не рисуется и показывается подсказка.

#### Scenario: Сервер без cld_far
- **WHEN** клиент с cld_far заходит на сервер без cld_far
- **THEN** пакета с сидом нет, дальний рельеф выключен, игра работает
