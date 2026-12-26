# Сервер сборки на Oracle Cloud (Always Free, ARM)

Пошаговая установка выделенного сервера TelipailoCraft и relay «Игры по сети» (cld_tunnel) на одну бесплатную машину Oracle. Какие моды идут на сервер и почему, см. `docs/server_arm.md`.

Скрипты лежат в `server/`:

| Файл | Где запускать | Что делает |
|---|---|---|
| `server/make_server_pack.sh` | на Маке | Собирает `cld-server-pack.tar.gz` из папки `minecraft` экземпляра: моды без клиентских (`server/client_only.txt`), `config`, `defaultconfigs`, `moonlight-global-datapacks`; выключает фоновый профайлер Spark. |
| `server/install_server.sh` | на сервере, от root | Ставит Java 21 и NeoForge 21.1.248 в `/opt/cld_server`, кладёт моды и конфиги, пишет `server.properties` (мир TelipailoCraft), службу systemd `cld-mc` с автозапуском, команду `mc-cmd`, ежедневную копию мира и открывает порт. Повторный запуск с новым архивом обновляет моды и конфиги, мир не трогает. |
| `server/backup.sh` | на сервере, сам по cron | Копия мира в `/opt/cld_backups` каждый день в 5:30, хранятся 7 последних. |
| `tunnel/deploy/install_relay.sh` | на сервере, от root | Relay cld_tunnel (уже был, см. `docs/cld_tunnel.md`). |

## Что даёт Always Free сейчас

По странице Oracle «Always Free Resources» (проверено 20.12.2026): Ampere A1 бесплатно до 2 ядер (OCPU) и 12 ГБ памяти на всю учётную запись, диск 200 ГБ на всё вместе. Раньше было 4 ядра и 24 ГБ, теперь вдвое меньше. Этого хватает на сервер для нескольких друзей: Java 8 ГБ, остальное системе и relay. Генерация нового мира на 2 ядрах медленная, первое время новые места будут прогружаться с задержкой.

Oracle забирает простаивающие бесплатные машины, если 7 дней подряд и процессор, и сеть, и память заняты меньше чем на 20%. Сервер Minecraft держит в памяти больше 20%, поэтому под это правило не попадает, пока запущен.

## 1. Машина в Oracle Cloud

1. Зарегистрироваться на cloud.oracle.com (Free Tier, нужна банковская карта для проверки, деньги не списываются). Домашний регион выбрать ближний (например Frankfurt или Zurich): поменять его потом нельзя.
2. Compute, Instances, Create instance.
   - Image: Canonical Ubuntu 24.04 (обычный, не Minimal).
   - Shape: Ampere, `VM.Standard.A1.Flex`, 2 OCPU, 12 ГБ.
   - Networking: создать новую VCN с публичной подсетью, галочка «Assign a public IPv4 address».
   - SSH keys: «Generate a key pair for me», скачать приватный ключ (файл `.key`).
   - Boot volume: 100 ГБ (бесплатно до 200 ГБ на всё).
3. Если пишет «Out of capacity», повторить позже или выбрать другой Availability Domain. Это частая проблема бесплатных A1.
4. Порты. Instance, ссылка на Subnet, Security List, Add Ingress Rules, Source CIDR `0.0.0.0/0`, протокол TCP:
   - `25565` сервер Minecraft;
   - `25580` и `25601-25650` relay «Игры по сети» (если нужен);
   - `24454` протокол **UDP** для Simple Voice Chat (отдельное правило, в нём выбрать UDP).
   Файрвол внутри самой машины скрипты открывают сами.
5. Записать Public IP машины.

Вход с Мака (ключ один раз сделать приватным):

```sh
chmod 600 ~/Downloads/ssh-key-*.key
ssh -i ~/Downloads/ssh-key-*.key ubuntu@<IP>
```

## 2. Архив серверного набора (на Маке)

Скрипты есть в репозитории (`server/`) и в архиве `cld-server-scripts.zip` в папке проекта (`server-arm/`): там `server/`, эта инструкция и relay. Распаковать и запустить, указав папку `minecraft` экземпляра Prism, где стоят все моды сборки. Путь проще всего перетащить в Терминал мышкой:

```sh
sh server/make_server_pack.sh "<папка экземпляра>/minecraft"
```

Скрипт напишет, сколько модов взял (сейчас 113) и сколько клиентских пропустил (21), и создаст `cld-server-pack.tar.gz` (около 330 МБ). Копировать на сервер вместе со скриптами:

```sh
scp -i ~/Downloads/ssh-key-*.key cld-server-pack.tar.gz server/install_server.sh server/backup.sh ubuntu@<IP>:~
```

## 3. Установка сервера

На сервере:

```sh
sudo sh install_server.sh cld-server-pack.tar.gz
```

Настройки при первой установке задаются переменными перед командой, например `sudo MEM=8G ONLINE=false SEED=12345 sh install_server.sh cld-server-pack.tar.gz`:

| Переменная | По умолчанию | Что это |
|---|---|---|
| `MEM` | `8G` | память Java |
| `ONLINE` | `true` | проверка лицензии; `false`, если кто-то заходит без лицензии |
| `SEED` | пусто | сид мира |
| `LEVEL` | `tcw:telipailo` | тип мира; острова `tcw:islands` |
| `PORT` | `25565` | порт сервера |

Первый запуск создаёт мир, это 2-4 минуты. Смотреть:

```sh
journalctl -u cld-mc -f          # лог, выход Ctrl+C
mc-cmd list                      # команда в консоль сервера
mc-cmd op <ник>                  # выдать права админа
sudo systemctl stop cld-mc       # остановить (сохраняет мир)
sudo systemctl start cld-mc      # запустить
sudo systemctl restart cld-mc    # перезапустить
```

Сервер сам стартует после перезагрузки машины и сам поднимается, если упал.

Заходить в игре: Сетевая игра, Добавить сервер, адрес `<IP>` (порт 25565 можно не писать). У игроков должна стоять та же сборка (клиентские моды можно оставить, сервер их не требует).

Параметры мира и сервера потом правятся в `/opt/cld_server/server.properties` (`sudo nano ...`, затем `sudo systemctl restart cld-mc`). Тип мира и сид действуют только для нового мира: чтобы пересоздать, остановить сервер и убрать папку `/opt/cld_server/world`.

## 4. Relay «Игры по сети» на той же машине

Нужен, чтобы друзья заходили в одиночные миры (кнопка «Открыть для сети»). Серверу Minecraft он не нужен. Relay лежит в `cld-server-scripts.zip` (папка `cld_tunnel-relay-0.1.1`) и в пререлизе `cld_tunnel_relay-0.1.1` на GitHub. Репозиторий закрытый, поэтому скачивать на Мак и копировать на сервер:

```sh
scp -i ~/Downloads/ssh-key-*.key cld_tunnel-relay-0.1.1/* ubuntu@<IP>:~
```

На сервере:

```sh
sudo sh install_relay.sh cld_tunnel-relay-0.1.1.jar "" <IP>
```

Без домена relay не занимает порт 25565, поэтому с сервером Minecraft не конфликтует: моды подключаются на 25580, миры получают порты 25601-25650. Скрипт выведет ключ: его и адрес `<IP>:25580` вписать в настройки мода (TC Моды, «Игра по сети»).

## 5. Обновление модов

На Маке заново собрать архив (шаг 2), скопировать на сервер и снова запустить `sudo sh install_server.sh cld-server-pack.tar.gz`. Скрипт остановит сервер, заменит моды (старые остаются в `/opt/cld_server/mods.old`), обновит конфиги и запустит сервер. Мир, `server.properties`, список админов и белый список остаются.

## Копии мира

Каждый день в 5:30 по времени сервера (UTC) в `/opt/cld_backups/world-ДАТА.tar.gz`, хранятся 7 последних. Сделать сейчас: `sudo sh /opt/cld_server/backup.sh`. Скачать на Мак: `scp -i <ключ> ubuntu@<IP>:/opt/cld_backups/world-*.tar.gz .`

## Что проверено

20.12 в облаке: `make_server_pack.sh` на полном наборе копии (113 модов в архиве, 21 клиентский пропущен), `install_server.sh` с установкой NeoForge, обновлением поверх (мир сохранился) и запуском сервера тем же способом, что в службе (команды через FIFO): сервер с миром tcw готов за 17 с на x86. Тот же набор модов на Linux arm64 проверен в эмуляции (`docs/server_arm.md`). На настоящей машине Oracle скрипты ещё не запускались: systemd, iptables и Security List проверятся при первой установке.
