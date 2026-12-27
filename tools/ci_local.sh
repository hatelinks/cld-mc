#!/bin/bash
# Те же шаги, что workflow prerelease.yml, но без GitHub Actions (за Actions владелец не платит).
# Без ключей только проверяет: какие пререлизы были бы созданы и что jar в порядке.
# С --publish создаёт пререлизы через gh (запускать там, где gh может создавать релизы, например на Маке).
# Использование: tools/ci_local.sh [--publish]
set -e
cd "$(dirname "$0")/.."
PUBLISH=0
[ "$1" = "--publish" ] && PUBLISH=1
REPO=hatelinks/cld-mc
SHA=$(git rev-parse HEAD)
shopt -s nullglob
fail=0
todo=0
tmp=$(mktemp -d)
for dir in releases/*/; do
  tag=$(basename "$dir")
  # уже опубликованные теги пропускаются, как в workflow
  if gh api "repos/$REPO/releases/tags/$tag" >/dev/null 2>&1; then continue; fi
  files=("$dir"*.jar "$dir"*.zip)
  [ ${#files[@]} -gt 0 ] || continue
  todo=$((todo + 1))
  ver=${tag##*-}
  echo "== $tag"
  [ -f "$dir"NOTES.md ] || echo "  нет NOTES.md, будет «Тестовая сборка $tag.»"
  for f in "$dir"*.jar; do
    # версия в имени jar и в mods.toml совпадает с тегом
    case "$(basename "$f")" in *"-$ver.jar") ;; *) echo "  ОШИБКА: имя $(basename "$f") не с версией $ver"; fail=1 ;; esac
    tv=$(unzip -p "$f" META-INF/neoforge.mods.toml 2>/dev/null | sed -n 's/^version *= *"\(.*\)"/\1/p' | head -1)
    # сервис FML (cld_earlywindow) без mods.toml: версия в манифесте
    [ -n "$tv" ] || tv=$(unzip -p "$f" META-INF/MANIFEST.MF 2>/dev/null | tr -d '\r' | sed -n 's/^Implementation-Version: *//p' | head -1)
    [ "$tv" = "$ver" ] || { echo "  ОШИБКА: в mods.toml версия '$tv', а в теге $ver"; fail=1; }
    unzip -tq "$f" >/dev/null || { echo "  ОШИБКА: jar битый"; fail=1; }
    # личные данные внутри jar
    if unzip -p "$f" 2>/dev/null | grep -a -q '/Users/'; then echo "  ОШИБКА: в jar есть личный путь"; fail=1; fi
    # для общей проверки берём только новую версию каждого мода
    mod=${tag%-*}
    old=$(cat "$tmp/$mod.ver" 2>/dev/null || true)
    if [ -z "$old" ] || [ "$(printf '%s\n%s\n' "$old" "$ver" | sort -V | tail -1)" = "$ver" ]; then
      echo "$ver" > "$tmp/$mod.ver"; echo "$f" > "$tmp/$mod.jar"
    fi
    echo "  ok $(basename "$f") $(wc -c < "$f") байт"
  done
  if [ $PUBLISH = 1 ] && [ $fail = 0 ]; then
    notes="$dir"NOTES.md
    [ -f "$notes" ] || echo "Тестовая сборка $tag." > "$notes"
    gh release create "$tag" "${files[@]}" -R "$REPO" --prerelease --title "$tag" --notes-file "$notes" --target "$SHA"
  fi
done
# статическая проверка наших новых jar вместе (зависимости, миксины)
set=$(mktemp -d)
for j in "$tmp"/*.jar; do cp "$(cat "$j")" "$set/"; done
# чужие обязательные моды для проверки зависимостей: DEPS="путь/a.jar путь/b.jar"
for d in $DEPS; do [ -f "$d" ] && ls "$set"/*.jar >/dev/null 2>&1 && cp "$d" "$set/"; done
if ls "$set"/*.jar >/dev/null 2>&1; then
  python3 -I qa/check_mods.py "$set" || fail=1
fi
rm -rf "$set"
rm -rf "$tmp"
echo "пререлизов к выпуску: $todo"
[ $fail = 0 ] && echo "ПРОВЕРКА ПРОЙДЕНА" || { echo "ПРОВЕРКА НЕ ПРОЙДЕНА"; exit 1; }
