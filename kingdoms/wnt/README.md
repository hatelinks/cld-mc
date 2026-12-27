# War 'n Taxes внутри cld_kingdoms

Это форк мода **War 'N Taxes** (MineColonies Addon), автор **mchivelli (Machiavelli)**.
Исходники: https://github.com/mchivelli/War-N-Taxes-Mod-Minecolonies-Addon, ветка `neoforge-1.21.1`,
коммит `bfa215318b96bd3276001227bbca3375c115066a` (29.08.2026), версия 5.0.9. Лицензия MIT (так указано в `neoforge.mods.toml` автора), текст в `LICENSE`.

Что взято: `src/main` целиком (код и ресурсы) и `CHANGELOG.md`. Тесты, Gradle и справочные папки автора не брали.
Что изменено: файл `neoforge.mods.toml` общий с cld_kingdoms (`../src/main/resources/META-INF/`), modId `minecolonytax` и версия 5.0.9 сохранены,
чтобы настройки и данные старых миров остались. Все наши правки кода автора перечислять здесь.

Правки кода:
- `abandon/ColonyAbandonmentManager.java`: колонии городов NPC (`Realms.isNpcColony`) не считаются брошенными, их нельзя забросить и захватить как ничьи.
- `permissions/PermissionsHealthCheck.java`: в колониях городов NPC права рангов не чистятся (иначе снимались права, которые выдаёт cld_kingdoms).
- `raid/RaidManager.java`: перед рейдом спрашивает `dev.cld.kingdoms.war.Players.raidRefusal` (рейд только в войну держав, колония новичка защищена).
