#!/bin/sh
# Собирает ресурспак cld_textures32 из jar модов сборки и Faithful 32x.
# MODS папка с jar модов, FAITHFUL zip Faithful 32x 1.21.1, LIBS папка libs NeoForge (нужен client-*-extra.jar с ванильными текстурами).
set -e
cd "$(dirname "$0")"
VERSION=${VERSION:-0.1.0}
LIBS=${LIBS:-../../libs}
MODS=${MODS:?укажите MODS=папка с jar модов}
FAITHFUL=${FAITHFUL:?укажите FAITHFUL=путь к Faithful 32x - 1.21.1.zip}
mkdir -p dist
python3 -I make_pack.py --version "$VERSION" --vanilla "$(ls "$LIBS"/client-1.21.1-*-extra.jar | head -1)" \
  --faithful "$FAITHFUL" --out "dist/cld_textures32-$VERSION.zip" "$MODS"/*.jar > dist/stats.json
echo "dist/cld_textures32-$VERSION.zip"
