#!/bin/bash
# Запуск прогона cld_autotest на Маке: ждёт, пока игра свободна, будит экран и проверяет монитор,
# держит экран бодрствующим (caffeinate -d) до выхода игры, потом собирает итог через collect_run.sh.
# Если при старте FML всё равно не нашёл монитор (окно ошибки "Failed to locate a primary monitor"),
# закрывает эту игру, будит экран и запускает ещё раз (до TRIES раз).
# autotest/tools/mac_run.sh [файл настроек cld_autotest.properties] [экземпляр Prism, по умолчанию cld-test]
# Без файла настроек запускает игру с теми настройками, что уже лежат в config/.
HERE=$(cd "$(dirname "$0")" && pwd)
PROPS=$1
INST=${2:-cld-test}
GAME=${GAME:-$(ls -d "$HOME"/Claude/original-mc-pack/tc*/minecraft 2>/dev/null | head -1)}
PRISM="/Applications/Prism Launcher.app/Contents/MacOS/prismlauncher"
TRIES=${TRIES:-3}
[ -d "$GAME" ] || { echo "нет папки игры: $GAME"; exit 2; }
LOG="$GAME/logs/latest.log"

# только настоящий процесс java: шаблон pgrep совпадает и с чужими shell, в чьей командной строке он написан
# (сторож другой сессии с while pgrep ... держал запуск и путал сэмплер, 31.12)
java_pids() { for p in $(pgrep -f "$1"); do [ "$(basename "$(ps -o comm= -p "$p" 2>/dev/null)")" = java ] && echo "$p"; done; }
game_pid() { java_pids "Prism Launcher.*$INST" | head -1; }
busy() { [ -n "$(java_pids "Prism Launcher")" ] && return 0; [ -f "$LOG" ] || return 1; [ $(( $(date +%s) - $(stat -f %m "$LOG") )) -lt 120 ]; }

# 0: монитор есть и не спит, 1: экрана нет или спит, 2: экран заблокирован (разбудить можно, разблокировать нет)
screen_state() {
  osascript -l JavaScript -e 'ObjC.import("AppKit"); ObjC.import("CoreGraphics");
    var id = $.CGMainDisplayID();
    var d = ObjC.castRefToObject($.CGSessionCopyCurrentDictionary());
    var lock = d.isNil() ? null : d.objectForKey("CGSSessionScreenIsLocked");
    var locked = lock && !lock.isNil() && lock.js;
    ($.NSScreen.screens.count > 0 && $.CGDisplayIsActive(id) && !$.CGDisplayIsAsleep(id)) ? (locked ? "locked" : "ok") : "off"' 2>/dev/null
}

# в логе этого запуска ошибка FML "Failed to find a primary monitor"
nomonitor() { [ -f "$LOG" ] && [ $(stat -f %m "$LOG") -ge $START ] && grep -q "primary monitor" "$LOG"; }

wake_screen() {
  for i in $(seq 1 6); do
    caffeinate -u -t 3
    s=$(screen_state)
    [ "$s" = ok ] && return 0
    echo "экран: $s, жду ($i)"
    sleep 10
  done
  [ "$s" = locked ] && { echo "экран заблокирован, игру не запускаю: разблокируйте Мак"; return 2; }
  echo "монитор не найден, игру не запускаю"; return 1
}

for i in $(seq 1 240); do busy || break; sleep 20; done
busy && { echo "игра занята другим прогоном"; exit 1; }
[ -n "$PROPS" ] && cp "$PROPS" "$GAME/config/cld_autotest.properties"
NICK=$(python3 -I -c 'import json,os;d=json.load(open(os.path.expanduser("~/Library/Application Support/PrismLauncher/accounts.json")));a=[x for x in d["accounts"] if x.get("active")] or d["accounts"];print(a[0]["profile"]["name"])')

for t in $(seq 1 $TRIES); do
  wake_screen || exit 3
  START=$(date +%s)
  # пока игра не стартовала, держим экран сами; потом caffeinate привязан к процессу игры и выйдет вместе с ним
  caffeinate -d -i -t 600 & HOLD=$!
  "$PRISM" --launch "$INST" -o "$NICK" >/dev/null 2>&1 &
  P=
  for i in $(seq 1 60); do P=$(game_pid); [ -n "$P" ] && break; sleep 2; done
  [ -z "$P" ] && { kill $HOLD 2>/dev/null; echo "игра не запустилась"; exit 4; }
  caffeinate -d -i -w "$P" &
  kill $HOLD 2>/dev/null
  echo "игра запущена, pid $P"
  NOMON=
  while kill -0 "$P" 2>/dev/null; do
    # окно ошибки FML ждёт кнопку и само не закроется: такую игру закрываем сами
    if [ $(( $(date +%s) - START )) -lt 180 ] && nomonitor; then NOMON=1; kill "$P"; sleep 5; kill -9 "$P" 2>/dev/null; break; fi
    sleep 5
  done
  echo "игра закрылась через $(( $(date +%s) - START )) с"
  [ -z "$NOMON" ] && nomonitor && NOMON=1
  if [ -n "$NOMON" ]; then
    echo "не было монитора при старте ($t из $TRIES), бужу экран и запускаю снова"
    continue
  fi
  break
done
"$HERE/collect_run.sh" "$GAME"
