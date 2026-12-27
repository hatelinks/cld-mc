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
# отчёт об остановке (stop.md пишет cld_autotest 0.6.0 при сбое, зависании или закрытии игры) и файл шага для продолжения
[ -f "$GAME/cld_autotest/last_stop.md" ] && { [ -z "$RUN" ] || [ "$GAME/cld_autotest/last_stop.md" -nt "$RUN" ]; } && cp "$GAME/cld_autotest/last_stop.md" "$OUT/last_stop.md"
[ -d "$GAME/cld_autotest/resume" ] && mkdir -p "$OUT/resume" && cp "$GAME"/cld_autotest/resume/*.properties "$OUT/resume/" 2>/dev/null || true
# сбой JVM в нативном коде (драйвер OpenGL и т.п.): hs_err в папке игры и отчёт macOS со стеками всех потоков,
# в том числе главного (что делало окно в момент сбоя); в latest.log такого сбоя не видно
for f in $(ls -t "$GAME" 2>/dev/null | grep '^hs_err_pid' | head -3); do
  [ -n "$RUN" ] && [ "$GAME/$f" -ot "$RUN" ] && continue
  cp "$GAME/$f" "$OUT/"
done
DIAG="$HOME/Library/Logs/DiagnosticReports"
if [ -d "$DIAG" ]; then
  for f in $(ls -t "$DIAG" 2>/dev/null | grep '^java-.*\.ips$' | head -3); do
    [ -n "$RUN" ] && [ "$DIAG/$f" -ot "$RUN" ] && continue
    cp "$DIAG/$f" "$OUT/"
  done
fi
python3 -I "$HERE/logscan.py" "$GAME" "$OUT"
echo "$OUT"
