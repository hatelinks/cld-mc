#!/bin/sh
# Королевства (cld_kingdoms): сборка без Gradle, javac против libs NeoForge 21.1.248 и jar модов из MODS.
# В jar два мода: cld_kingdoms (наш код, src/) и minecolonytax (форк War 'n Taxes, wnt/).
set -e
cd "$(dirname "$0")"
LIBS=${LIBS:-../../libs}
MODS=${MODS:-../../libs-mods}
VERSION=${VERSION:-0.16.4}
# neoforge-client первым: в нём пропатченные классы игры (ls сортирует по алфавиту, поэтому отдельными вызовами)
CP=$(ls "$LIBS"/neoforge-*-client.jar; ls "$LIBS"/client-*-srg.jar; ls "$LIBS"/*.jar | grep -v -e '-client.jar$' -e '-srg.jar$'
  ls "$MODS"/minecolonies-*.jar "$MODS"/structurize-*.jar "$MODS"/blockui-*.jar "$MODS"/domum-ornamentum-*.jar "$MODS"/multipiston-*.jar
  ls "$MODS"/tcw-neoforge-*.jar | tail -1
  ls "$MODS"/journeymap-api-neoforge-*.jar | tail -1
  ls "$MODS"/ftb-*.jar "$MODS"/architectury-*.jar "$MODS"/corpse-*.jar)
CP=$(echo "$CP" | tr '\n' ':')
rm -rf build && mkdir -p build/classes build/stubs dist
# аннотации JetBrains нужны только компилятору (их зовёт код War 'n Taxes), в jar не идут
javac --release 21 -d build/stubs $(find stubs -name '*.java')
javac -proc:none --release 21 -encoding UTF-8 -nowarn -cp "$CP:build/stubs" -d build/classes \
  $(find src/main/java wnt/src/main/java -name '*.java')
cp -r wnt/src/main/resources/. build/classes/
cp -r src/main/resources/. build/classes/
cp wnt/LICENSE build/classes/LICENSE_WarNTaxes
sed -i.bak "s/\${version}/$VERSION/" build/classes/META-INF/neoforge.mods.toml && rm build/classes/META-INF/neoforge.mods.toml.bak
(cd build/classes && zip -qr -X ../../dist/cld_kingdoms-neoforge-1.21.1-$VERSION.jar .)
ls -la dist
