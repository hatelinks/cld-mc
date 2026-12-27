# Библиотека построек сборки

10000 готовых зданий Minecraft 1.21.1 (ваниль) с экстерьером и обставленным интерьером: 17 типов x 25 стилей (включая 10 гибридов) x размеры x крыши x варианты. Нужна скиллу `minecraft-master-builder`, чтобы предлагать игроку готовые постройки и гибриды.

- `catalog.jsonl` каталог (номер, тип, стиль, габарит, этажи, крыша, варианты, название по-русски).
- `previews/<тип>.png` листы превью: 8 стилей на тип.
- `gen.py` обёртка над генератором `skills/minecraft-master-builder/scripts/library.py`.
- `previews.py` пересобирает листы превью.

```sh
python3 library/gen.py find таверна пустын               # поиск
python3 library/gen.py build L02116 /tmp/out             # .nbt, .mcfunction, датапак, .blueprint, материалы, слои, превью
python3 library/gen.py hybrid L02116 L02328 /tmp/out     # гибрид двух построек
python3 library/gen.py catalog                           # пересобрать каталог (тот же результат)
```

Файлы построек не хранятся: каждая собирается по номеру за доли секунды, так репозиторий не растёт на сотни мегабайт. Подробности и что проверено: `skills/minecraft-master-builder/references/library.md`.
