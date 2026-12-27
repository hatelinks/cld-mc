# cld_earlywindow: экран загрузки

Карта кода. Читать вместо разбора исходников; кто меняет мод, обновляет эту страницу в своём PR.

- Папка `earlywindow/`, версия **1.1.1** (`VERSION` в `earlywindow/build.sh`). Это не мод, а сервис FML (провайдер раннего окна `cldwindow`): нет `neoforge.mods.toml`, jar кладётся в `mods/`, NeoForge сам переносит его в слой сервисов.
- Тёмный фон, две пиксельные полоски (память и прогресс загрузки), вращающийся уроборос вместо лисы. Логотип Mojang, лог и версия убраны.
- Включается в `config/fml.toml`: `earlyWindowProvider = "cldwindow"`. В `pack/minecraft/config/fml.toml` (ПК) включён. На Android пока стандартный `fmlearlywindow`, пока не проверено там.

## Сборка
```sh
LIBS=/mnt/project-files/libs earlywindow/build.sh   # earlywindow/dist/cld_earlywindow-1.21.1-1.1.1.jar
```
Classpath все jar из LIBS подряд; манифест с `Automatic-Module-Name: cld_earlywindow`, собирается `jar`, а не `zip`.

## Файлы
| Файл | За что отвечает |
|---|---|
| `CldWindow` | Наследник `net.neoforged.fml.earlydisplay.DisplayWindow`. `name()` = `cldwindow`. `start`: тёмная схема `ColourScheme.BLACK` с фоном #121212, затем через 5 мс в планировщике рендера (`renderScheduler`) `swapElements` меняет список элементов на свои: `ouroboros`, `memoryBar`, `progressBars`. `addMojangTexture` пустой. `updateModuleReads` переопределён: родитель вызывает `addReads` от имени своего модуля, для подкласса это запрещено. |
| `DockSpin` | С 1.1.0, только macOS: тот же уроборос крутится в иконке Dock, пока идёт загрузка. `begin()` в `start` (главный поток) ставит первый кадр и свойство `cld.earlywindow.dock` для cld_menu; `frame()` из `ouroboros` 10 раз в секунду рисует PNG 256; в главном потоке ставит сразу, иначе кладёт в очередь, её забирает `pump()` из обёртки `periodicTick` (glfwPollEvents). Выключается `dockIcon=false` в `config/cld_menu.properties`. |
| `DockArt`, `MacDock` | Копии файлов cld_menu (`dev.cld.menu.dock`), менять обе. Картинки без AWT (свой PNG через Deflater), иконка через `objc_msgSend` LWJGL: `NSApplication.setApplicationIconImage`. Ошибка objc выключает иконку и пишет `[cld dock] icon off`. |
| `META-INF/services/net.neoforged.neoforgespi.earlywindow.ImmediateWindowProvider` | Регистрация провайдера. |

Почти всё через отражение (`field`, `method`): поля `DisplayWindow` (`renderScheduler`, `font`, `elements`, `colourScheme`, `loadingOverlay`), методы `SimpleFont`, `PerformanceInfo`, конструктор `RenderElement`.

## Грабли
- Вылет при загрузке на Маке (27.12, 1.1.0): окно развернули двойным кликом по заголовку, пока поток рендера FML рисовал кадр, и драйвер упал в `glBlitFramebuffer` (`SIGSEGV` в `AppleMetalOpenGLRenderer GLDTextureRec::getTextureResource`, hs_err в папке игры, стек главного потока с `_zoomToScreen` в отчёте macOS `java-*.ips`). Код родителя `DisplayWindow`, не наш. С 1.1.1 `lockSize`: в `start` окно не растягивается (`GLFW_RESIZABLE` false), в `setupMinecraftWindow`, когда окно забирает игра, снова растягивается.
- Dock (1.1.0): AppKit можно трогать только из главного потока. До передачи окна игре кадры рисует поток рендера FML, главный поток крутит `periodicTick`; после передачи элементы рисует оверлей NeoForge уже в главном потоке. AWT (`java.awt.Taskbar`) не использовать: с `-XstartOnFirstThread` и GLFW он зависает.
- 1.0.1: поле `globalAlpha` ищется отражением один раз (раньше на каждый элемент каждого кадра).
- Цвета в FML упакованы как ABGR (`EMERALD = 0xFF6ABF3F` это #3fbf6a).
- При любой ошибке в `swapElements` остаётся стандартный экран NeoForge (пишет `[cldwindow] keeping default screen` в stderr). Ошибка в `updateModuleReads` роняет запуск.
- Отражение завязано на внутренности FML 21.1.248: при смене NeoForge проверять первым делом.
- Виртуальный экран 854x480, кадры 20 в секунду (вращение считается по номеру кадра).
