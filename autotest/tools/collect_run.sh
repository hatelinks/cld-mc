#!/bin/sh
# Копирует последнюю папку прогона cld_autotest туда, откуда её читает Claude (по умолчанию ~/Claude/handoff/autotest).
# autotest/tools/collect_run.sh "<папка игры с cld_autotest>" [куда]
set -e
GAME=${1:?"папка игры, например ~/Claude/original-mc-pack/tc — копия/minecraft"}
DEST=${2:-$HOME/Claude/handoff/autotest}
RUN=$(ls -td "$GAME"/cld_autotest/run-* 2>/dev/null | head -1)
[ -n "$RUN" ] || { echo "нет папок run-* в $GAME/cld_autotest"; exit 1; }
mkdir -p "$DEST"
cp -R "$RUN" "$DEST/"
# лог игры рядом с отчётом, в нём строки AUTOTEST и ошибки модов
[ -f "$GAME/logs/latest.log" ] && cp "$GAME/logs/latest.log" "$DEST/$(basename "$RUN")/latest.log"
echo "$DEST/$(basename "$RUN")"
