#!/bin/sh
# После прогона cld_autotest (или после сбоя игры): копирует последнюю папку прогона туда, откуда её читает Claude
# (по умолчанию ~/Claude/handoff/autotest), кладёт рядом logs/latest.log и новые краш-репорты
# и разбирает логи (logs.md, logs.json, logs.html в папке прогона).
# autotest/tools/collect_run.sh "<папка игры с cld_autotest>" [куда]
set -e
HERE=$(cd "$(dirname "$0")" && pwd)
GAME=${1:?"папка игры, например ~/Claude/original-mc-pack/tc — копия/minecraft"}
DEST=${2:-$HOME/Claude/handoff/autotest}
RUN=$(ls -td "$GAME"/cld_autotest/run-* 2>/dev/null | head -1)
mkdir -p "$DEST"
if [ -n "$RUN" ]; then
  OUT="$DEST/$(basename "$RUN")"
  cp -R "$RUN" "$DEST/"
else
  # игра упала раньше, чем мод начал прогон: разбираем только логи
  OUT="$DEST/nostart-$(date +%Y%m%d-%H%M%S)"
  mkdir -p "$OUT"
fi
[ -f "$GAME/logs/latest.log" ] && cp "$GAME/logs/latest.log" "$OUT/latest.log"
if [ -d "$GAME/crash-reports" ]; then
  for f in $(ls -t "$GAME/crash-reports" | head -3); do
    [ -n "$RUN" ] && [ "$GAME/crash-reports/$f" -ot "$RUN" ] && continue
    mkdir -p "$OUT/crash-reports" && cp "$GAME/crash-reports/$f" "$OUT/crash-reports/"
  done
fi
python3 -I "$HERE/logscan.py" "$GAME" "$OUT"
echo "$OUT"
