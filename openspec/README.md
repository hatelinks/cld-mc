# OpenSpec (проба на tcw и cld_far)

Здесь записаны правила архитектуры двух самых связанных модов, чтобы треды в разных чатах не ломали их связь.

- `specs/tcw-architecture` слои tcw: чистый `gen`, связь с игрой, миксины, клиент.
- `specs/far-architecture` слои cld_far: `gen`, общий код, клиент, кэш тайлов.
- `specs/tcw-far-contract` что cld_far берёт из tcw, что повторяет у себя и что нужно менять вместе.
- `check_deps.py` проверка этих правил по исходникам. Python без библиотек, OpenSpec для неё не нужен.

## Проверка

```sh
python3 -I openspec/check_deps.py                   # правила слоёв, миксины, версия tcw для cld_far
python3 -I openspec/check_deps.py --base origin/main  # плюс предупреждения по изменениям ветки
```

Ошибки дают код выхода 1. Предупреждения (`--base`) не мешают, а напоминают: поменяли столбы или биомы в tcw без копии в cld_far, выборку тайла без `TileCache.FORMAT`, код без `VERSION` и карты `docs/`.

## Как менять правила

Сам CLI нужен только для предложений изменений и проверки формата спек:

```sh
npm i -g @fission-ai/openspec            # в облаке ставится, registry.npmjs.org открыт
export OPENSPEC_TELEMETRY=0
openspec new change <имя>                # changes/<имя>/: proposal.md, specs/ (дельты), tasks.md
openspec validate --all --strict
openspec archive <имя> -y                # переносит дельты в specs/
```

Навыки для Claude (`openspec init --tools claude`) в репозиторий не положены: это ещё около 170 КБ инструкций по-английски. Для пробы достаточно спек и проверки.
