# cld_perf: Ускорения клиента сборки

Карта кода. Читать вместо разбора исходников; кто меняет мод, обновляет эту страницу в своём PR.

- modId `cld_perf`, папка `perf/`, версия **0.2.0** (`VERSION` в `perf/build.sh`). Только клиент (`dist = CLIENT`).
- Место для мелких клиентских правок, каждая только против тормоза, видного в замере (Spark, JFR, cld_autotest). Правки: ровный ограничитель кадров (0.1.0), меньше пузырей колонн и частиц биомов WWOO (0.2.0).
- Пререлизы: `releases/cld_perf-0.1.0/`, `releases/cld_perf-0.2.0/`.

## Сборка
```sh
LIBS=/mnt/project-files/libs perf/build.sh   # perf/dist/cld_perf-neoforge-1.21.1-0.2.0.jar
```

## Файлы
| Файл | За что отвечает |
|---|---|
| `PerfMod` | Пустой класс мода. |
| `mixin/BubbleColumnBlockMixin` | `@Redirect` всех `addAlwaysVisibleParticle` в `BubbleColumnBlock.animateTick`: частица пускается с шансом 0.15 в 12 блоках от камеры и 0.02 дальше, при настройке Частицы Уменьшенные x0.75, Минимум x0.5. Подъём, затягивание, звук и воздух колонны не трогает, пузыри игрока (`BUBBLE`) тоже. |
| `mixin/BubbleParticleGroupMixin`, `BubbleGroup` | Добавляет `getParticleGroup` в `BubbleColumnUpParticle` и `WaterCurrentDownParticle`: общий `ParticleGroup(1500)`, как у спорового цветка. `ParticleEngine.add` не добавляет сверх предела. |
| `mixin/AmbientParticleSettingsMixin` | `AmbientParticleSettings.canSpawn` вне Незера с частотой не выше 0.02. Касается только биомов модов: WWOO frozen_peaks белый пепел 0.2, windswept_hills пепел и mushroom_fields споры по 0.118. |
| `mixin/RenderSystemMixin` | Заменяет `RenderSystem.limitDisplayFPS` (HEAD, cancel). Следующий кадр отсчитывается от расписания, а не от момента пробуждения: на Mac `glfwWaitEventsTimeout` просыпается поздно, при лимите 90 выходило 79 кадров. Если сильно отстали или лимит сменился, расписание начинается заново. |

## Настройки
Свойства JVM: `-Dcld_perf.vanillaBubbles=true` (пузыри как в ванили, без предела), `-Dcld_perf.vanillaBiomeParticles=true` (частоты частиц биомов как есть).

## Грабли
- Сравнивать FPS в замерах только без лимита или с cld_perf: ванильный лимит на Mac сам срезает 12-15% кадров.
- Новые правки добавлять сюда же отдельными миксинами, с замером до и после в `pack/OPTIMIZATION.md`.
- Пузыри (26.12): колонны пускают частицы через `addAlwaysVisibleParticle`, мимо настройки Частицы, поэтому у владельца на Минимуме их было полно. Источник в тёплом океане: фичи WWOO `thermal_vents_floor` (дно из dripstone_block), `thermal_vents_soul` (песок душ) и `thermal_vents_mounds` (столбы dripstone, те самые скалы). Вокруг точки 13054, -5785 в 7x7 чанках 60 тысяч блоков колонн над 1028 песка душ. Расчёт по region-файлу (выборка `ClientLevel.animateTick`, 667 точек в радиусе 16 и 667 в радиусе 32, жизнь пузыря 40-200 тиков): 103 попадания в колонну за тик, около 16.5 тысяч живых пузырей, то есть упор в предел движка 16384. С 0.2.0 около 1400 (Все), 1000 (Уменьшенные), 660 (Минимум). Проверить в игре: строка P в F3.
- Atmospherics пускает пыль, ветер и туман через обычный `addParticle`, настройку Частицы слушает. В 1.21.1 падающих листьев нет, снег и дождь не частицы (брызги дождя слушают настройку).
