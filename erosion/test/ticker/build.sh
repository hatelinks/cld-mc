#!/bin/sh
# Служебный тикер для проверки cld_erosion на сервере без игрока, в игру не ставить.
set -e
cd "$(dirname "$0")"
LIBS=${LIBS:-../../../../libs}
CP=$(ls "$LIBS"/neoforge-*-client.jar; ls "$LIBS"/client-*-srg.jar; ls "$LIBS"/*.jar | grep -v -e '-client.jar$' -e '-srg.jar$')
CP=$(echo "$CP" | tr '\n' ':')
rm -rf build && mkdir -p build/classes dist
javac -proc:none --release 21 -encoding UTF-8 -nowarn -cp "$CP" -d build/classes $(find src/main/java -name '*.java')
cp -r src/main/resources/. build/classes/
(cd build/classes && zip -qr -X ../../dist/cld_erosiontest-1.0.0.jar .)
