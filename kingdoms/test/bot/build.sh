#!/bin/sh
# Служебный бот для проверки cld_kingdoms на сервере без игрока, в игру не ставить.
# Сначала собрать сам мод (kingdoms/build.sh): бот компилируется против его классов.
set -e
cd "$(dirname "$0")"
LIBS=${LIBS:-../../../../libs}
MODS=${MODS:-../../../../libs-mods}
CP=$(ls "$LIBS"/neoforge-*-client.jar; ls "$LIBS"/client-*-srg.jar; ls "$LIBS"/*.jar | grep -v -e '-client.jar$' -e '-srg.jar$'
  ls "$MODS"/minecolonies-*.jar "$MODS"/structurize-*.jar)
CP=$(echo "$CP" | tr '\n' ':')
rm -rf build && mkdir -p build/classes dist
javac -proc:none --release 21 -encoding UTF-8 -nowarn -cp "$CP:../../build/classes" -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/. build/classes/
(cd build/classes && zip -qr -X ../../dist/cld_kingdomstest-1.0.0.jar .)
