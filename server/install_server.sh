#!/bin/sh
# Установка или обновление сервера сборки на VPS (Ubuntu 22.04/24.04, ARM или x86, запускать от root).
# Запуск: sh install_server.sh cld-server-pack.tar.gz
# Настройки через переменные окружения (нужны только при первой установке):
#   MEM=8G            память Java (Always Free A1 сейчас 2 ядра и 12 ГБ, 4 ГБ оставляем системе и relay)
#   ONLINE=true       false, если игроки заходят без лицензии
#   SEED=             сид мира, пусто: случайный
#   LEVEL=tcw:telipailo   тип мира, для островов tcw:islands
#   PORT=25565        порт сервера
# Повторный запуск с новым архивом обновляет моды и конфиги, мир и server.properties не трогает.
set -eu
PACK=${1:-}
HERE=$(cd "$(dirname "$0")" && pwd)
NEO=21.1.248
DIR=/opt/cld_server
MEM=${MEM:-8G}
ONLINE=${ONLINE:-true}
SEED=${SEED:-}
LEVEL=${LEVEL:-tcw:telipailo}
PORT=${PORT:-25565}
[ -f "$PACK" ] || { echo "нужен путь к cld-server-pack.tar.gz (его собирает make_server_pack.sh)"; exit 1; }
# при обновлении порт берём из уже существующего server.properties
if [ -f "$DIR/server.properties" ]; then
  PORT=$(sed -n 's/^server-port=//p' "$DIR/server.properties" | tr -d '\r')
  PORT=${PORT:-25565}
fi
[ "$(id -u)" = 0 ] || { echo "запускать от root: sudo sh $0 $PACK"; exit 1; }

if ! command -v java >/dev/null 2>&1 || ! java -version 2>&1 | grep -q '"2[1-9]'; then
  apt-get update && apt-get install -y openjdk-21-jre-headless
fi
command -v curl >/dev/null 2>&1 || apt-get install -y curl
id mc >/dev/null 2>&1 || useradd --system --home "$DIR" --shell /usr/sbin/nologin mc
mkdir -p "$DIR"

if systemctl is-active --quiet cld-mc 2>/dev/null; then
  echo "останавливаю сервер для обновления"
  systemctl stop cld-mc
fi

# сам NeoForge, ставится один раз
if [ ! -f "$DIR/libraries/net/neoforged/neoforge/$NEO/unix_args.txt" ]; then
  curl -fsSL -o /tmp/neoforge-installer.jar "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
  (cd "$DIR" && java -jar /tmp/neoforge-installer.jar --installServer . > install-neoforge.log 2>&1) || {
    echo "установщик NeoForge упал, см. $DIR/install-neoforge.log"; exit 1; }
  rm -f /tmp/neoforge-installer.jar "$DIR/run.bat"
fi

# моды заменяем целиком, конфиги и датапаки поверх
TMP=$(mktemp -d)
tar xzf "$PACK" -C "$TMP"
[ -d "$TMP/pack/mods" ] || { echo "в архиве нет pack/mods"; exit 1; }
if [ -d "$DIR/mods" ]; then
  rm -rf "$DIR/mods.old" && mv "$DIR/mods" "$DIR/mods.old"
fi
mv "$TMP/pack/mods" "$DIR/mods"
# служебные файлы Мака ._*.jar NeoForge принял бы за моды
find "$DIR/mods" -name '._*' -delete
for d in config defaultconfigs moonlight-global-datapacks; do
  [ -d "$TMP/pack/$d" ] && mkdir -p "$DIR/$d" && cp -R "$TMP/pack/$d/." "$DIR/$d/"
done
rm -rf "$TMP"

echo "eula=true" > "$DIR/eula.txt"
if [ ! -f "$DIR/server.properties" ]; then
  LEVEL_ESC=$(echo "$LEVEL" | sed 's/:/\\:/')
  cat > "$DIR/server.properties" <<PROPS
motd=TelipailoCraft
server-port=$PORT
online-mode=$ONLINE
level-type=$LEVEL_ESC
level-seed=$SEED
view-distance=8
simulation-distance=6
max-players=10
spawn-protection=0
allow-flight=true
enforce-secure-profile=false
sync-chunk-writes=false
PROPS
fi
# allow-flight нужен для аэростатов и контрапций, иначе сервер кикает за полёт
cat > "$DIR/user_jvm_args.txt" <<JVM
-Xms3G
-Xmx$MEM
-XX:+UseG1GC
-XX:+ParallelRefProcEnabled
-XX:MaxGCPauseMillis=200
-XX:+UnlockExperimentalVMOptions
-XX:+DisableExplicitGC
-XX:G1NewSizePercent=30
-XX:G1MaxNewSizePercent=40
-XX:G1HeapRegionSize=8M
-XX:G1ReservePercent=20
-XX:InitiatingHeapOccupancyPercent=15
JVM
# копия мира раз в сутки в 5:30, хранятся 7 последних
if [ -f "$HERE/backup.sh" ]; then
  cp "$HERE/backup.sh" "$DIR/backup.sh"
  echo '30 5 * * * root sh /opt/cld_server/backup.sh >> /var/log/cld-backup.log 2>&1' > /etc/cron.d/cld-backup
fi
chown -R mc:mc "$DIR"

# консоль сервера: команды пишутся в /run/cld-mc.stdin, вывод в journalctl
cat > /etc/systemd/system/cld-mc.socket <<UNIT
[Unit]
Description=Консоль сервера cld-mc

[Socket]
ListenFIFO=/run/cld-mc.stdin
SocketUser=mc
SocketMode=0620
RemoveOnStop=true
UNIT
cat > /etc/systemd/system/cld-mc.service <<UNIT
[Unit]
Description=Сервер Minecraft cld-mc (NeoForge $NEO)
After=network-online.target
Wants=network-online.target
Requires=cld-mc.socket

[Service]
User=mc
WorkingDirectory=$DIR
ExecStart=/usr/bin/java @user_jvm_args.txt @libraries/net/neoforged/neoforge/$NEO/unix_args.txt nogui
StandardInput=socket
StandardOutput=journal
StandardError=journal
ExecStop=/bin/sh -c 'echo stop > /run/cld-mc.stdin; while kill -0 \$MAINPID 2>/dev/null; do sleep 1; done'
TimeoutStopSec=180
Restart=on-failure
RestartSec=10
LimitNOFILE=65536

[Install]
WantedBy=multi-user.target
UNIT
cat > /usr/local/bin/mc-cmd <<'CMD'
#!/bin/sh
# команда в консоль сервера: mc-cmd say привет
[ $# -gt 0 ] || { echo "пример: mc-cmd list"; exit 1; }
echo "$*" > /run/cld-mc.stdin && sleep 1 && journalctl -u cld-mc -n 5 --no-pager -o cat
CMD
chmod 755 /usr/local/bin/mc-cmd
systemctl daemon-reload
systemctl enable cld-mc.socket cld-mc.service >/dev/null 2>&1
systemctl start cld-mc

# порт сервера в файрволе
if command -v ufw >/dev/null 2>&1 && ufw status | grep -q active; then
  ufw allow "$PORT"/tcp
fi
# в образах Oracle Cloud стоит REJECT в INPUT, ufw нет
if command -v iptables >/dev/null 2>&1 && iptables -S INPUT 2>/dev/null | grep -q REJECT; then
  iptables -C INPUT -p tcp -m state --state NEW -m tcp --dport "$PORT" -j ACCEPT 2>/dev/null ||
    iptables -I INPUT 1 -p tcp -m state --state NEW -m tcp --dport "$PORT" -j ACCEPT
  command -v netfilter-persistent >/dev/null 2>&1 && netfilter-persistent save >/dev/null 2>&1 || true
fi
# Simple Voice Chat говорит по своему порту UDP 24454 (config/voicechat/voicechat-server.properties)
VOICE=""
if ls "$DIR"/mods/voicechat-*.jar >/dev/null 2>&1; then
  VOICE=24454
  if command -v ufw >/dev/null 2>&1 && ufw status | grep -q active; then
    ufw allow "$VOICE"/udp
  fi
  if command -v iptables >/dev/null 2>&1 && iptables -S INPUT 2>/dev/null | grep -q REJECT; then
    iptables -C INPUT -p udp --dport "$VOICE" -j ACCEPT 2>/dev/null ||
      iptables -I INPUT 1 -p udp --dport "$VOICE" -j ACCEPT
    command -v netfilter-persistent >/dev/null 2>&1 && netfilter-persistent save >/dev/null 2>&1 || true
  fi
fi

echo
echo "Сервер запускается (первый раз 2-4 минуты, мир создаётся при первом старте)."
echo "Лог:       journalctl -u cld-mc -f"
echo "Команда:   mc-cmd list"
echo "Стоп/старт: systemctl stop cld-mc / systemctl start cld-mc"
echo "Адрес для игроков: <публичный IP>:$PORT (порт TCP $PORT открыть ещё в Security List Oracle)"
[ -n "$VOICE" ] && echo "Голосовой чат: порт UDP $VOICE тоже открыть в Security List Oracle" || true
