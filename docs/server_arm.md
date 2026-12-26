# Сервер сборки на ARM (Oracle Cloud Ampere A1, Linux aarch64)

Проверка 20.12: все ли моды сборки запускаются на выделенном сервере NeoForge 21.1.248 под Linux arm64 с Java 21. Набор взят из копии сборки на Маке (`original-mc-pack/tc копия/minecraft/mods`, 134 jar, сверены по SHA-1) и глобальных датапаков `moonlight-global-datapacks` (8 zip).

## Итог

- Нативные библиотеки есть только у трёх модов, и у всех есть сборка linux arm64: Sable (Rapier, `sable_rapier_aarch64_linux.so` внутри `natives/sable_rapier/sable_rapier_binaries.zip.l4z`, glibc 2.17, выравнивание 64К, значит и ядра с 64К страницами подходят), Gadgets & Gizmos (SQLite в `createthrusters/META-INF/optional-libs/sqlite-jdbc-bundled.jar`, есть `Linux/aarch64`), Spark (async-profiler `linux/aarch64`). Остальные моды на чистой Java, байткод не новее Java 21.
- Серверный набор: 113 jar (все, кроме 21 клиентского ниже). На x86 сервер стартует за 22 с, создаёт мир tcw, грузит наши датапаки без ошибок.
- Тот же набор в эмуляции Linux arm64 (qemu-user, Ubuntu 24.04 arm64, OpenJDK 21.0.13): все моды загрузились, Rapier под aarch64 поднял физику во всех измерениях, сервер дошёл до Done, прогрузил чанки и сохранился. Ошибки в логе те же, что на x86 (лут-таблицы create_connected и IDAS на чужие моды, теги tracks), безвредные.
- Первый прогон на arm64 упал с SIGSEGV в фоновом профайлере Spark (`AsyncGetCallTrace` из `libasyncProfiler.so`). С `backgroundProfiler: false` в `config/spark/config.json` прогон прошёл. На сервере ставить так; было ли это только из-за эмуляции, проверится на настоящем A1.
- SQLite Gadgets & Gizmos отдельно проверен на arm64: `sqlite ok 3.46.1 arch aarch64`.

## Клиентские моды (на сервер не ставить)

Каждый проверен отдельно: серверный набор плюс один мод.

| Мод | На сервере |
|---|---|
| Sodium | валит запуск (`NoClassDefFoundError: org/lwjgl/Version` ещё до загрузки модов) |
| Atmospherics | валит запуск |
| Cirrus | валит запуск (`ClientPlayerEvent ... invalid dist DEDICATED_SERVER`) |
| cld_test_panel | валит запуск |
| Controlling | без Searchables не запускается, с ним грузится |
| BadOptimizations, Configured, Dynamic FPS, Enchantment Descriptions, Entity Culling, ImmediatelyFast, KeyBind Bundles, LambDynamicLights, Mouse Tweaks, Searchables, cld_earlywindow, cld_menu, cld_perf, cld_pregen, cld_questjei, cld_tunnel | сервер запускается, но они там не нужны |

`qa/check_mods.py` знает только часть этого списка (`CLIENT_ONLY`), для сервера список брать отсюда.

## Все моды

| Мод | Файл | Где нужен | Риск на ARM | Что делать |
|---|---|---|---|---|
| Create: Aeroworks | `aeroworks-1.5.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| AppleSkin | `appleskin-neoforge-mc1.21-3.0.9.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Architectury | `architectury-13.0.11-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Atmospherics | `atmospherics-2.6.5-mc-1.21.1.jar` | только клиент | валит запуск (классы клиента) | на сервер не ставить |
| BadOptimizations | `BadOptimizations-2.4.1-1.21.1.jar` | только клиент | не нужен | на сервер не ставить |
| Balm | `balm-neoforge-1.21.1-21.0.66.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Bells & Whistles | `bellsandwhistles-0.4.7-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| UI Library Mod | `blockui-1.0.199-1.21.1-snapshot.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Bookshelf | `bookshelf-neoforge-1.21.1-21.1.81.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Caelus API | `caelus-neoforge-7.0.1+1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Carry On | `carryon-neoforge-1.21.1-2.2.6.13.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Cirrus | `cirrus-neoforge-1.21.1-1.4.1.jar` | только клиент | валит запуск (классы клиента) | на сервер не ставить |
| Бомбы с уровнями | `cld_bombs-neoforge-1.21.1-1.0.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Совместимость модов сборки | `cld_compat-neoforge-1.21.1-1.0.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| cld_earlywindow | `cld_earlywindow-1.21.1-1.0.1.jar` | только клиент | не нужен | на сервер не ставить |
| Дальний рельеф | `cld_far-neoforge-1.21.1-1.1.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер (передаёт сид) |
| Пила рубит деревья целиком | `cld_lumber-neoforge-1.21.1-1.0.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Главное меню сборки | `cld_menu-neoforge-1.21.1-1.5.2.jar` | только клиент | не нужен | на сервер не ставить |
| Ускорения клиента сборки | `cld_perf-neoforge-1.21.1-0.1.0.jar` | только клиент | не нужен | на сервер не ставить |
| Предпросмотр мира | `cld_pregen-neoforge-1.21.1-1.3.2.jar` | только клиент | не нужен | на сервер не ставить |
| Квесты и JEI | `cld_questjei-neoforge-1.21.1-1.0.0.jar` | только клиент | не нужен | на сервер не ставить |
| Структуры без наложений | `cld_structures-neoforge-1.21.1-1.0.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| CLD Test Panel | `cld_test_panel-neoforge-1.21.1-0.7.2.jar` | только клиент | валит запуск (классы клиента) | на сервер не ставить |
| Игра по сети | `cld_tunnel-neoforge-1.21.1-0.1.0.jar` | только клиент | не нужен | на сервер не ставить; relay отдельно, чистая Java |
| Climbable Ropes for Create Aeronautics | `climbable_ropes-2.2.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Cloth Config v15 API | `cloth-config-15.0.140-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Clumps | `Clumps-neoforge-1.21.1-19.0.0.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Compact Flap | `compactflap-neoforge-1.21.1-1.0.4.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Configurable | `configurable-3.5.3+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Configured | `configured-neoforge-1.21.1-2.6.3.jar` | только клиент | не нужен | на сервер не ставить |
| Controlling | `Controlling-neoforge-1.21.1-19.0.5.jar` | только клиент | без Searchables не запускается; с ним грузится, но на сервере не нужен | на сервер не ставить |
| Create: Copycats+ | `copycats-3.0.9+mc.1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Corpse | `corpse-neoforge-1.21.1-1.1.22.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create | `create-1.21.1-6.0.10.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Aeronautics | `create-aeronautics-bundled-1.21.1-1.3.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Confectionery | `create-confectionery1.21.1_v1.1.3b.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Enchantment Industry | `create-enchantment-industry-2.5.4b.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Stock Market | `create-stockmarket-1.1.1+mc1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Structures Arise | `Create-Structures-Arise-1.21.1-NeoForge-176.49.49.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Aquatic Ambitions | `create_aquatic_ambitions-1.21.1-2.0.4.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Connected | `create_connected-1.3.3-mc1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Power Loader | `create_power_loader-2.0.5-mc1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Deep Seas | `create_submarine-3.3.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| create: things and misc | `create_things_and_misc-4.1.1-neoforge-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Train Parts | `create_train_parts-0.5.2-1.21.1-6.0.10-281.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Ultimate Factory | `create_ultimate_factory-2.2.4-neoforge-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Winery | `create_winery-2.0.3-neoforge-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Crafts & Additions | `createaddition-1.7.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Cafe | `createcafe-1.4.3.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Contraption Terminals | `createcontraptionterminals-1.21-1.4.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Dragons Plus | `CreateDragonsPlus-1.11.9.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Food | `createfood-neoforge-1.21.1-3.0.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Ornithopter Glider | `createornithopterglider-1.2.1-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Propulsion: Simulated | `createpropulsion-1.1.3.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Railways Navigator | `createrailwaysnavigator-neoforge-1.21.1-beta-0.10.0-C6.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Cristel Lib | `cristellib-neoforge-1.21.1-3.1.7.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Cucumber Library | `Cucumber-1.21.1-8.0.16.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Cupboard mod | `cupboard-1.21.1-4.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Curios API | `curios-neoforge-9.5.1+1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Domum Ornamentum | `domum-ornamentum-1.0.228-main.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| DragonLib | `dragonlib-3.0.29+mc1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Dynamic FPS | `dynamic-fps-3.11.4+minecraft-1.21.0-neoforge.jar` | только клиент | не нужен | на сервер не ставить |
| EnchantmentDescriptions | `enchdesc-neoforge-1.21.1-21.1.11.jar` | только клиент | не нужен | на сервер не ставить |
| EntityCulling | `entityculling-neoforge-1.11.3-mc1.21.1.jar` | только клиент | не нужен | на сервер не ставить |
| Explorer's Compass | `ExplorersCompass-1.21.1-3.4.0-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Farmer's Delight | `FarmersDelight-1.21.1-1.3.4.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| FarmersStructures | `FarmersStructures-1.0.6-1.21.1_neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Ferrite Core | `ferritecore-7.0.3-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| FTB Library | `ftb-library-neoforge-2101.1.37.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| FTB Quests | `ftb-quests-neoforge-2101.1.36.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| FTB Teams | `ftb-teams-neoforge-2101.1.11.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Gadgets & Gizmos Bundled | `gadgets-and-gizmos-bundled-V1.2.10.jar` | сервер и клиент | SQLite: есть linux arm64, проверен на arm64 | ставить на сервер |
| GeckoLib 4 | `geckolib-neoforge-1.21.1-4.9.3.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Integrated Dungeons and Structures | `idas-1.13.7+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| ImmediatelyFast | `ImmediatelyFast-NeoForge-1.6.15+1.21.1.jar` | только клиент | не нужен | на сервер не ставить |
| Improved Mobs Mod | `improvedmobs-1.21.1-1.16.0.b-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Integrated API | `integrated_api-neoforge-1.21.1-1.9.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Integrated Stronghold | `integrated_stronghold-1.1.4+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Integrated Villages | `integrated_villages-1.3.3+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Jade | `Jade-1.21.1-NeoForge-15.10.6.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Jade-VS | `Jade-VS-neoforge-1.21.1-2.0.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Jade Addons | `JadeAddons-1.21.1-NeoForge-6.1.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Just Enough Items | `jei-1.21.1-neoforge-19.70.0.468.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Journeymap | `journeymap-neoforge-1.21.1-6.0.9.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Just Enough Breeding | `justenoughbreeding-neoforge-1.21.1-3.3.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Just Enough Professions (JEP) | `JustEnoughProfessions-neoforge-1.21.1-4.0.5.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Just Enough Resources | `JustEnoughResources-NeoForge-1.21.1-1.6.0.57.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| KeyBind Bundles | `keybindbundles-1.4.0.jar` | только клиент | не нужен | на сервер не ставить |
| LambDynamicLights | `lambdynamiclights-4.8.11+1.21.1.jar` | только клиент | не нужен | на сервер не ставить |
| Lithium | `lithium-neoforge-0.15.4+mc1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Lootintegrations mod | `lootintegrations-1.21.1-4.7.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| MineColonies | `minecolonies-1.1.1368-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| ModernFix | `modernfix-neoforge-5.27.27+mc1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Moonlight Lib | `moonlight-1.21.1-3.7.2-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Mouse Tweaks | `MouseTweaks-neoforge-mc1.21-2.26.1.jar` | только клиент | не нужен | на сервер не ставить |
| Multi-Piston | `multipiston-1.2.58-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Mystical Agradditions | `MysticalAgradditions-1.21.1-8.0.15.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Mystical Agriculture | `MysticalAgriculture-1.21.1-8.0.29.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Nature's Compass | `NaturesCompass-1.21.1-3.4.0-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Nemo's Inventory Sorting | `nemos-inventory-sorting-NeoForge-1.21.1-1.8.2.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Neruina | `neruina-3.3.5+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Noisiumed | `noisiumed-3.0.6-neoforge-1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| PacketFixer | `packetfixer-3.3.1-1.20.5-1.21.X-merged.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Polymorph | `polymorph-neoforge-1.1.0+1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| PrickleMC | `prickle-neoforge-1.21.1-21.1.11.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Quark | `Quark-4.1-486.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Repurposed Structures | `repurposed_structures-7.5.22+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Sable | `sable-neoforge-1.21.1-2.0.6.jar` | сервер и клиент | Rapier: есть linux arm64 (.so), на arm64 загрузился | ставить на сервер |
| Searchables | `Searchables-neoforge-1.21.1-1.0.2.jar` | только клиент | не нужен | на сервер не ставить |
| Sodium | `sodium-neoforge-0.8.13+mc1.21.1.jar` | только клиент | валит запуск (Sodium лезет в LWJGL) | на сервер не ставить |
| Sophisticated Backpacks | `sophisticatedbackpacks-1.21.1-3.26.18.2235.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Sophisticated Core | `sophisticatedcore-1.21.1-1.5.21.2439.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Sophisticated Storage | `sophisticatedstorage-1.21.1-1.6.11.2211.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| spark | `spark-1.10.124-neoforge.jar` | сервер и клиент | async-profiler: есть linux arm64; фоновый профайлер уронил JVM в эмуляции, выключить | ставить, в config/spark/config.json backgroundProfiler=false |
| Storage Drawers | `StorageDrawers-neoforge-1.21.1-13.11.4.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Structurize | `structurize-1.0.832-1.21.1-snapshot.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Supplementaries | `supplementaries-1.21.1-4.0.2-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| TelipailoCraft: мир | `tcw-neoforge-1.21.1-0.8.0.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| TenshiLib | `tenshilib-1.21.1-2.3.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| TerraBlender | `TerraBlender-neoforge-1.21.1-4.1.0.8.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Tom's Simple Storage Mod | `toms_storage-1.21-2.4.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create Tracks | `tracks-neoforge-1.21.1-1.0.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Tradeworks | `tradeworks-1.0.7.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Create: Trading Floor | `trading_floor-3.0.16.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Veggies Delight | `VeggiesDelight-1.21.1-1.9.3.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Veil | `veil-neoforge-1.21.1-4.5.2.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| WarNTaxes | `WarNTaxes-NeoForge-5.0.9.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Waystones | `waystones-neoforge-1.21.1-21.1.46.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| William Wythers' Overhauled Overworld | `wwoo-neoforge-2.6.7.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| YetAnotherConfigLib | `yet_another_config_lib_v3-3.8.2+1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| YUNG's API | `YungsApi-1.21.1-NeoForge-5.1.9.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| YUNG's Cave Biomes | `YungsCaveBiomes-1.21.1-NeoForge-3.1.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| YUNG's Extras | `YungsExtras-1.21.1-NeoForge-5.1.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Zeta | `Zeta-1.1-40.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |

## Новые моды по анкете Политехники (26.12)

| Мод | Файл | Где нужен | Риск на ARM | Что делать |
|---|---|---|---|---|
| Chunky | `Chunky-NeoForge-1.4.23.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Simple Voice Chat | `voicechat-neoforge-1.21.1-2.6.28.jar` | сервер и клиент | нативки opus, rnnoise, lame, speex есть для linux-aarch64; если не загрузятся, у мода есть запасной Opus на Java (Concentus) | ставить на сервер, открыть UDP 24454 |
| Create: Steam 'n' Rails | `Steam_Rails-1.8.0+neoforge-mc1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер, только с cld_compat 1.0.3 |
| Create Big Cannons | `createbigcannons-5.11.7+mc.1.21.1.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |
| Ritchie's Projectile Library | `ritchiesprojectilelib-2.1.2+mc.1.21.1-neoforge.jar` | сервер и клиент | нет (чистая Java) | ставить на сервер |

Серверный тест на x86 (`qa/server.sh`, 119 модов сборки без стека MineColonies плюс эти пять и cld_compat 1.0.3): сервер запускается за 19 с, новых ошибок нет. В эмуляции arm64 не гонялся: моды на чистой Java, кроме нативок голосового чата.

## Как проверялось (повторить)

- jar: Modrinth по SHA-1 (`POST api.modrinth.com/v2/version_files`), наши из релизов, остальные (MineColonies-библиотеки, War n Taxes, Farmers Structures, Create Propulsion, Configured, KeyBind Bundles) с Мака.
- Нативки: обход всех jar и вложенных jar на `.so/.dll/.dylib`, `loadLibrary`, упакованные архивы (Sable прячет нативки в lz4).
- arm64 в облаке: `apt install qemu-user-static`, регистрация binfmt вручную (`/proc/sys/fs/binfmt_misc/register`, флаг F), rootfs `ubuntu-base-24.04.3-base-arm64.tar.gz` с cdimage.ubuntu.com, внутри `apt install openjdk-21-jre-headless` (нужны `APT::Sandbox::User "root"`, CA прокси и смонтированный /proc). Сервер ставится установщиком NeoForge на x86 и копируется в chroot, мир заранее создан на x86. Эмуляция примерно в 15-20 раз медленнее: загрузка модов около 20 минут.
