#!/bin/bash
# Ставит наши моды, датапаки, ресурспак и квесты в тестовую копию сборки на Маке ("tc — копия").
# Запускать на Маке или в device_bash, где папка ~/Claude смонтирована как $HOME/mnt/Claude.
# Использование: tools/mac_install.sh [--pack папка] [--force] файл...
#   *.jar                  в mods, старый jar того же мода уходит в backup-<дата>/mods
#   cld_resources.zip, cld_textures32-*.zip  в resourcepacks
#   ftbquests_config.zip   квесты в config/ftbquests/quests (data.snbt остаётся старый)
#   другой *.zip           датапак в moonlight-global-datapacks
# Пока игра идёт (latest.log менялся меньше 2 минут назад), ничего не ставит: код выхода 3.
# cld_kingdoms ставит только его тред, остальные наши моды так же.
set -e

PACK=""
FORCE=0
FILES=()
while [ $# -gt 0 ]; do
  case "$1" in
    --pack) PACK="$2"; shift 2 ;;
    --force) FORCE=1; shift ;;
    *) FILES+=("$1"); shift ;;
  esac
done
[ ${#FILES[@]} -gt 0 ] || { sed -n '2,10p' "$0"; exit 1; }

if [ -z "$PACK" ]; then
  for base in "$HOME/Claude" "$HOME/mnt/Claude"; do
    for d in "$base"/original-mc-pack/tc*копия; do
      [ -d "$d/minecraft" ] && PACK="$d"
    done
  done
fi
case "$PACK" in *"*"*) echo "в пути копии осталась звёздочка: $PACK"; exit 1 ;; esac
[ -d "$PACK/minecraft/mods" ] || { echo "не нашёл копию сборки, укажи --pack"; exit 1; }
PACK=$(cd "$PACK" && pwd)
MC="$PACK/minecraft"

# игра идёт, если лог свежий (в device_bash процессов Мака не видно)
LOG="$MC/logs/latest.log"
if [ $FORCE = 0 ] && [ -f "$LOG" ]; then
  now=$(date +%s)
  mt=$(stat -c %Y "$LOG" 2>/dev/null || stat -f %m "$LOG")
  if [ $((now - mt)) -lt 120 ] && ! tail -5 "$LOG" | grep -q "Stopping!"; then
    echo "игра запущена (latest.log менялся $((now - mt)) с назад), подожди закрытия"
    exit 3
  fi
fi

BK="$PACK/backup-$(date +%Y-%m-%d)"
mkdir -p "$BK"

for f in "${FILES[@]}"; do
  [ -f "$f" ] || { echo "нет файла $f"; exit 1; }
  name=$(basename "$f")
  case "$name" in
    *.jar)
      unzip -tq "$f" >/dev/null || { echo "битый jar $f"; exit 1; }
      # имя мода до версии: tcw-neoforge-1.21.1-0.11.7.jar и cld_earlywindow-1.21.1-1.0.1.jar
      mod=$(echo "$name" | sed -E 's/-(neoforge-)?1\.21\.1-.*//')
      for old in "$MC/mods/$mod"-*.jar; do
        [ -f "$old" ] || continue
        o=$(basename "$old")
        [ "$(echo "$o" | sed -E 's/-(neoforge-)?1\.21\.1-.*//')" = "$mod" ] || continue
        [ "$o" = "$name" ] && cmp -s "$old" "$f" && continue
        mkdir -p "$BK/mods"; mv "$old" "$BK/mods/"
        echo "снят $o"
      done
      cp "$f" "$MC/mods/"; echo "поставлен $name" ;;
    ftbquests_config.zip)
      tmp=$(mktemp -d)
      unzip -q "$f" -d "$tmp"
      Q="$MC/config/ftbquests/quests"
      if [ -d "$Q" ]; then
        mkdir -p "$BK/quests"; cp -R "$Q/." "$BK/quests/"
        [ -f "$Q/data.snbt" ] && cp "$Q/data.snbt" "$tmp/config/ftbquests/quests/"
        rm -rf "$Q"
      fi
      mkdir -p "$(dirname "$Q")"; mv "$tmp/config/ftbquests/quests" "$Q"; rm -rf "$tmp"
      echo "квесты заменены, старые в $BK/quests" ;;
    *.zip)
      case "$name" in
        cld_resources.zip|cld_textures32-*.zip) dst="$MC/resourcepacks" ;;
        *) dst="$MC/moonlight-global-datapacks" ;;
      esac
      if [ -f "$dst/$name" ] && ! cmp -s "$dst/$name" "$f"; then
        mkdir -p "$BK/$(basename "$dst")"; mv "$dst/$name" "$BK/$(basename "$dst")/"
      fi
      cp "$f" "$dst/"; echo "поставлен $name в $(basename "$dst")" ;;
    *) echo "не знаю, куда ставить $name"; exit 1 ;;
  esac
done
rmdir "$BK" 2>/dev/null || echo "старые файлы в $BK"
