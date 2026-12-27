#!/bin/sh
# Проверка постройки на настоящем сервере NeoForge 21.1.248 без игры:
# датапаки построек ставятся /place template на плоском мире, мир сохраняется, потом блоки сверяются с .nbt.
# SPAN: размер участка forceload от угла постройки (72 по умолчанию, для больших построек 160).
# Запуск: server_test.sh <папка с модами или -> <имя:x:z> ... (датапаки *_datapack.zip берутся из DATAPACKS)
#   DATAPACKS="a_datapack.zip b_datapack.zip" NBTS="a.nbt b.nbt" server_test.sh mods/ a:0:0 b:48:0
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
NEO=21.1.248
WORK=${WORK:-$HOME/qa-server}
MODS=$1; shift
mkdir -p "$WORK/cache"
INST="$WORK/cache/neoforge-$NEO-installer.jar"
SRV="$WORK/cache/server-$NEO"
if [ ! -f "$SRV/run.sh" ]; then
  [ -f "$INST" ] || curl -sSfL -o "$INST" "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
  mkdir -p "$SRV" && (cd "$SRV" && java -jar "$INST" --installServer . >install.log 2>&1)
fi
RUN="$WORK/mmb-run"
rm -rf "$RUN" && cp -r "$SRV" "$RUN" && mkdir -p "$RUN/mods" "$RUN/world/datapacks"
[ "$MODS" != "-" ] && cp "$MODS"/*.jar "$RUN/mods/"
for d in $DATAPACKS; do cp "$d" "$RUN/world/datapacks/"; done
echo "eula=true" > "$RUN/eula.txt"
cat > "$RUN/server.properties" <<P
online-mode=false
level-type=minecraft\:flat
generate-structures=false
spawn-monsters=false
view-distance=4
simulation-distance=4
enable-command-block=${CMDBLOCKS:-false}
P
echo "-Xms1G -Xmx4G" > "$RUN/user_jvm_args.txt"
cd "$RUN"
rm -f in && mkfifo in
(sleep infinity > in &)
./run.sh nogui < in > console.log 2>&1 &
PID=$!
t=0
while ! grep -q 'Done (' console.log 2>/dev/null; do
  kill -0 $PID 2>/dev/null || { echo "СЕРВЕР УПАЛ"; tail -40 console.log; exit 1; }
  [ $t -ge 900 ] && { echo "ТАЙМАУТ"; kill $PID; exit 1; }
  sleep 5; t=$((t+5))
done
send() { echo "$1" > in; sleep "${2:-3}"; }
send "datapack list" 3
for p in "$@"; do
  n=${p%%:*}; r=${p#*:}; x=${r%%:*}; z=${r#*:}
  # forceload не больше 256 чанков за раз, поэтому по участку на постройку
  send "forceload add $((x - 8)) $((z - 8)) $((x + ${SPAN:-72})) $((z + ${SPAN:-72}))" 6
  send "place template mmb:$n $x -60 $z" 5
done
# EXTRA: свои команды через ;, например проверка таблиц добычи: loot spawn 0 -50 0 loot mmb:chests/x
IFS=';'; for c in ${EXTRA:-}; do send "$c" 2; done; unset IFS
send "save-all flush" 15
send "stop" 20
wait $PID || true
pkill -f "sleep infinity" 2>/dev/null || true
grep -E "Placed|Failed|Couldn|Unknown|Error|error|enabled|Dropped|No loot" console.log | head -40
set -- "$@"
python3 -I "$HERE/compare_world.py" "$RUN/world" $NBTS -- "$@"
