#!/bin/sh
# Собирает архив серверного набора из папки minecraft экземпляра сборки (на Маке или где угодно).
# Берёт mods без клиентских модов, config, defaultconfigs и moonlight-global-datapacks.
# Запуск: sh make_server_pack.sh <папка minecraft экземпляра> [архив.tar.gz]
# Пример: sh make_server_pack.sh ~/Library/Application\ Support/PrismLauncher/instances/tc/minecraft
set -eu
SRC=${1:-}
OUT=${2:-$PWD/cld-server-pack.tar.gz}
HERE=$(cd "$(dirname "$0")" && pwd)
[ -d "$SRC/mods" ] || { echo "в $SRC нет папки mods, нужна папка minecraft экземпляра"; exit 1; }
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/pack/mods"
skipped=0; taken=0
for j in "$SRC"/mods/*.jar; do
  [ -f "$j" ] || continue
  b=$(basename "$j")
  client=0
  while IFS= read -r p; do
    case "$p" in ''|'#'*) continue ;; esac
    case "$b" in "$p"*) client=1; break ;; esac
  done < "$HERE/client_only.txt"
  if [ $client = 1 ]; then
    echo "клиентский, пропуск: $b"; skipped=$((skipped+1))
  else
    cp "$j" "$TMP/pack/mods/"; taken=$((taken+1))
  fi
done
for d in config defaultconfigs moonlight-global-datapacks; do
  [ -d "$SRC/$d" ] && cp -R "$SRC/$d" "$TMP/pack/"
done
# фоновый профайлер Spark ронял JVM на arm64, на сервере он выключен
mkdir -p "$TMP/pack/config/spark"
printf '{\n  "_header": "spark configuration file - https://spark.lucko.me/docs/Configuration",\n  "backgroundProfiler": false\n}\n' > "$TMP/pack/config/spark/config.json"
# клиентские мусорные файлы в архив не берём
find "$TMP/pack" -name '.DS_Store' -delete 2>/dev/null || true
rm -rf "$TMP/pack/config/spark/tmp-client"
# COPYFILE_DISABLE: tar на Маке иначе кладёт файлы ._имя.jar, а NeoForge считает их модами
(cd "$TMP" && COPYFILE_DISABLE=1 tar czf "$OUT" pack)
echo
echo "Модов в серверном наборе: $taken, пропущено клиентских: $skipped"
echo "Архив: $OUT ($(du -h "$OUT" | cut -f1))"
