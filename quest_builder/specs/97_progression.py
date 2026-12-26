"""Квесты по образцу пака Политехники (анкета владельца 26.12), запускается последним.

- Порядок глав: группа «Основной путь» (эпохи Create и первая колония), остальные группы ветки.
- Связи внутри глав и между главами по рецептам: квест зависит от квестов на свои ингредиенты
  и на машину, которая делает рецепт. Режим flexible, зависимости только линии-подсказки без замков.
- Первый квест ветки связан с ключевым квестом основного пути.
- Награда растёт с глубиной квеста: опыт, изумруды (валюта налогов War 'n Taxes и торговли) и таблицы.
- У каждой главы подзаголовок одной фразой.
- Оформление простое: все квесты одинаковые кружки, без фонов и картинок у первого квеста.
"""
import lex
import gen

BASE = "Основной путь"
# основной путь: глава, порядок
BASE_LINE = [("create_andesite", 1), ("create_fluids", 2), ("create_brass", 3), ("create_trains", 4), ("mc_found", 5)]
INTRO = {"tutorial", "to_know", "vanilla_progress"}

SUB = {
    "tutorial": "С чего начать в TelipailoCraft",
    "to_know": "Особенности сборки и полезные моды без предметов",
    "vanilla_progress": "Обычный Minecraft от первого дерева до дракона Края",
    "create_andesite": "Шаг 1. Первые валы, шестерни, жернова и конвейеры",
    "create_fluids": "Шаг 2. Трубы, насосы, баки и паровой двигатель",
    "create_brass": "Шаг 3. Латунь, механизмы точности, умные блоки и чертежи",
    "create_trains": "Шаг 4. Рельсы, станции, поезда и расписания",
    "mc_found": "Шаг 5. Ратуша, строитель и первые жители колонии",
    "create_logistics": "Посылки, склады и заказы через пульт",
    "create_contraptions": "Подвижные механизмы: подшипники, поршни и шасси",
    "create_misc": "Инструменты, гаджеты и декор Create",
    "cc_copycats": "Блоки любой формы из любого материала",
    "tr_parts": "Вагоны, вокзалы и навигация поездов",
    "create_connected_ch": "Хитрые передачи, муфты и переключатели",
    "create_enchant_ch": "Жидкий опыт и зачарование машинами",
    "ca_electric": "Электричество: генераторы, провода и аккумуляторы",
    "create_inv": "Полезные мелкие аддоны Create",
    "create_uf": "Руда и ресурсы из машин без шахт",
    "sim_physics": "Физические постройки, которые летают и плавают",
    "aero_fleet": "Дирижабли, самолёты и пропеллеры",
    "gizmos": "Двигатели, моторы и пульты для кораблей",
    "submarine": "Подводные лодки и морские суда",
    "off_road": "Колёсный и гусеничный транспорт",
    "fd_kitchen": "Новые культуры, кухня и сытные блюда",
    "food_factory": "Готовка на машинах Create",
    "food_sweets": "Шоколад, кофе, вино и десерты",
    "vd_veggies": "Овощи, салаты и блюда с грядки",
    "sb_backpacks": "Рюкзак с улучшениями, который растёт вместе с вами",
    "ss_storage": "Сундуки и бочки с улучшениями",
    "toms": "Все сундуки в одной сети",
    "sd_drawers": "Склад по видам предметов в ящиках",
    "ec_compass": "Компасы, которые находят постройки и биомы",
    "market": "Торговля с жителями и игроками, изумруды в деле",
    "supp": "Полезные мелочи и уют",
    "act_explore": "Биомы, руины и города этого мира",
    "act_hunt": "Сражения с мобами и налётчиками",
    "act_farm": "Достижения фермера и повара",
    "ma_farm": "Семена, из которых растут ресурсы",
    "ma_altars": "Инфузия, пробуждение и души мобов",
    "ma_gear": "Снаряжение из эссенций всех ступеней",
    "ma_add": "Шестая ступень и особые семена",
    "mc_craft": "Ремёсла и производство колонии",
    "mc_life": "Обучение, здоровье и чудеса колонии",
    "mc_guard": "Стража и оборона колонии",
    "mc_taxes": "Налоги колонии: изумруды за квесты и торговлю",
}

# вход в ветку: первый квест главы связан с квестом основного пути (или другой ветки).
# значение: (глава, предмет) или (глава, None), тогда финал главы
ENTRY = {
    "create_logistics": [("create_brass", "create:brass_casing")],
    "create_contraptions": [("create_andesite", "create:andesite_casing")],
    "create_misc": [("create_andesite", None)],
    "cc_copycats": [("create_andesite", "create:zinc_ingot")],
    "tr_parts": [("create_trains", None)],
    "create_connected_ch": [("create_andesite", None)],
    "create_enchant_ch": [("create_fluids", None)],
    "ca_electric": [("create_brass", None)],
    "create_inv": [("create_brass", None)],
    "create_uf": [("create_brass", None)],
    "sim_physics": [("create_brass", "create:precision_mechanism")],
    "aero_fleet": [("sim_physics", None)],
    "gizmos": [("aero_fleet", None)],
    "submarine": [("create_fluids", None)],
    "off_road": [("create_andesite", None)],
    "food_factory": [("fd_kitchen", None), ("create_andesite", None)],
    "food_sweets": [("create_fluids", None)],
    "vd_veggies": [("fd_kitchen", None)],
    "market": [("mc_found", None)],
    "ma_altars": [("ma_farm", None)],
    "ma_gear": [("ma_farm", None)],
    "ma_add": [("ma_altars", None)],
    "mc_craft": [("mc_found", None)],
    "mc_life": [("mc_found", None)],
    "mc_guard": [("mc_found", None)],
    "mc_taxes": [("mc_found", None)],
}

# таблицы случайных наград: по главе, иначе по группе главы (до переноса в основной путь)
TABLE = {"create_andesite": "create_early", "vanilla_progress": "ingots", "tutorial": None, "to_know": None}
KEY_TABLE = {"act_explore": "explore", "act_hunt": "explore", "ec_compass": "explore", "ss_storage": "storage",
             "sd_drawers": "storage", "toms": "storage", "sb_backpacks": "explore", "market": "colony",
             "atlas_vanilla": "explore", "atlas_idas": "explore", "atlas_rs_homes": "explore", "atlas_rs_deep": "explore", "atlas_misc": "explore"}
GROUP_TABLE = {"Эра механизмов": "create_mid", "Небо и техника": "sky", "Хозяйство и путешествия": "food",
               "Мистическое земледелие": "mystic", "Жизнь колонии": "colony"}

# уровни глубины: опыт, изумруды, случайная награда раз в N квестов (0 никогда)
TIERS = [(15, 1, 4), (25, 1, 2), (40, 2, 1), (60, 3, 1)]
TIER_DEPTH = [4, 12, 22]  # границы уровней по глубине квеста в книге (длина цепочки связей до него)
EMERALD = "minecraft:emerald"

# машина, которая делает рецепт данного типа
MACHINE_OF = {t: m for m, ts in gen.MACHINES.items() for t in ts}

TAX_NOTE = ("&6Изумруды:&r это валюта колонии. Налог War 'n Taxes выдаётся изумрудами, их же дают квесты книги "
            "(чем глубже квест, тем больше), а тратятся они на торговлю с жителями, рынок и лавки.")


def items_of(q):
    out = []
    for t in q["tasks"]:
        if t["type"] == "item":
            out.append(t["id"])
        elif t["type"] == "any":
            out += t["ids"]
    return out


def run(b):
    old_group = {k: c["group"] for k, c in b.ch.items()}

    # ---------- порядок глав и подзаголовки ----------
    for key, order in BASE_LINE:
        if key in b.ch:
            b.ch[key]["group"] = BASE
            b.ch[key]["order"] = order
    for key, c in b.ch.items():
        if key in SUB:
            c["subtitle"] = SUB[key]

    # главы в порядке книги, как их сортирует build.py
    gorder = ["", BASE, "Эра механизмов", "Небо и техника", "Хозяйство и путешествия", "Мистическое земледелие", "Жизнь колонии"]
    chs = sorted(b.ch.values(), key=lambda c: (gorder.index(c["group"]) if c["group"] in gorder else 99, c.get("order", 0), c["key"]))
    corder = {c["key"]: n for n, c in enumerate(chs)}
    base_keys = {k for k, _ in BASE_LINE}

    # ---------- кто даёт предмет ----------
    prov = {}  # предмет -> [(глава, ref)]
    for c in chs:
        for q in c["quests"]:
            if q.get("optional"):
                continue
            for i in items_of(q):
                prov.setdefault(i, []).append((c["key"], b.ref(c, q)))

    deps = {r: list(ds) for r, ds in b.deps.items()}

    def reach(a, z):
        # есть ли путь a -> ... -> z по зависимостям (a зависит от z)
        st, seen = [a], set()
        while st:
            n = st.pop()
            if n == z:
                return True
            if n in seen:
                continue
            seen.add(n)
            st += deps.get(n, [])
        return False

    def pick(ck, group, i, own):
        # квест на предмет i: из этой главы, иначе из основного пути или своей группы (раньше по книге)
        cands = [(k, r) for k, r in prov.get(i, []) if r != own]
        same = [r for k, r in cands if k == ck]
        if same:
            return same[0]
        if i.startswith("minecraft:"):
            return None
        ok = [(corder[k], r) for k, r in cands if k in base_keys or old_group.get(k) == group]
        ok = [t for t in ok if t[0] < corder[ck]]
        return min(ok)[1] if ok else None

    added = 0
    for c in chs:
        ck = c["key"]
        if ck in INTRO:
            continue
        for q in c["quests"]:
            if q.get("optional") or q.get("finale") or not q["tasks"] or q["tasks"][0]["type"] not in ("item", "any"):
                continue
            own = b.ref(c, q)
            mine = set(items_of(q))
            want = []
            for i in items_of(q)[:1] + [t["id"] for t in q["tasks"][1:] if t["type"] == "item"]:
                ing = set(lex.ingredients(i))
                r = lex.best_recipe(i)
                if r and r["type"] in MACHINE_OF:
                    ing.add(MACHINE_OF[r["type"]])
                for x in sorted(ing - mine):
                    p = pick(ck, old_group.get(ck), x, own)
                    if p and p not in want:
                        want.append(p)
            for p in want:
                if p in deps[own] or reach(p, own):
                    continue
                deps[own].append(p)
                added += 1

    # ---------- входы в ветки ----------
    def finale_of(k):
        c = b.ch[k]
        for q in c["quests"]:
            if q.get("finale"):
                return b.ref(c, q)
        return b.ref(c, c["quests"][-1])

    for k, srcs in ENTRY.items():
        if k not in b.ch:
            continue
        c = b.ch[k]
        root = b.ref(c, c["quests"][0])
        for sk, item in srcs:
            if sk not in b.ch:
                continue
            src = None
            if item:
                src = next((r for kk, r in prov.get(item, []) if kk == sk), None)
            src = src or finale_of(sk)
            if src not in deps[root] and not reach(src, root):
                deps[root].append(src)
                added += 1

    # ---------- транзитивное сокращение ----------
    # связь внутри главы убираем, только если её повторяет путь внутри той же главы,
    # иначе квест оторвался бы от своей главы; связь с другой главой убираем, если её повторяет любой путь
    chap = {r: k for r, (k, _) in b.ref2q.items()}
    memo = {}

    def ancestors(r, inner, stack=()):
        key = (r, inner)
        if key in memo:
            return memo[key]
        s = set()
        for d in deps.get(r, []):
            if d in stack or (inner and chap.get(d) != chap.get(r)):
                continue
            s.add(d)
            s |= ancestors(d, inner, stack + (r,))
        memo[key] = s
        return s

    removed = 0
    for c in chs:
        for q in c["quests"]:
            r = b.ref(c, q)
            ds = list(dict.fromkeys(deps.get(r, [])))
            keep = []
            for d in ds:
                if chap.get(d) == c["key"]:
                    extra = any(d in ancestors(o, True) for o in ds if o != d and chap.get(o) == c["key"])
                else:
                    extra = any(d in ancestors(o, False) for o in ds if o != d)
                if not extra:
                    keep.append(d)
            removed += len(ds) - len(keep)
            q["deps"] = keep
    b.reindex()

    # ---------- глубина и награды ----------
    depth = {}

    def dep(r, stack=()):
        if r in depth:
            return depth[r]
        ps = [p for p in b.deps.get(r, []) if p in b.ref2q and p not in stack]
        depth[r] = 0 if not ps else 1 + max(dep(p, stack + (r,)) for p in ps)
        return depth[r]

    def tier(d):
        return sum(1 for t in TIER_DEPTH if d > t)

    for c in chs:
        key = c["key"]
        table = TABLE.get(key, KEY_TABLE.get(key, GROUP_TABLE.get(old_group.get(key))))
        first = c["quests"][0] if c["quests"] else None
        cnt = 0
        maxt = 0
        for q in c["quests"]:
            t = tier(dep(b.ref(c, q)))
            maxt = max(maxt, t)
            xp, em, every = TIERS[t]
            # старые случайные награды заменяем новыми по уровню
            q["rewards"] = [x for x in q["rewards"] if x["type"] != "random"]
            if q.get("finale"):
                continue
            if q is first and q["tasks"][0]["type"] == "check":
                continue
            for x in q["rewards"]:
                if x["type"] == "xp" and x["amount"] < xp:
                    x["amount"] = xp
            if q.get("optional"):
                continue
            q["rewards"].append({"type": "item", "id": EMERALD, "count": em})
            cnt += 1
            if table and every and cnt % every == 0:
                q["rewards"].append({"type": "random", "table": table})
        for q in c["quests"]:
            if q.get("finale"):
                xp = next((x for x in q["rewards"] if x["type"] == "xp"), None)
                if xp:
                    xp["amount"] = max(xp["amount"], 150 + 50 * maxt)
                q["rewards"].append({"type": "item", "id": EMERALD, "count": 4 + 4 * maxt})

    # объяснение валюты в главах налогов и рынка
    for k in ("mc_taxes", "market"):
        if k in b.ch and b.ch[k]["quests"]:
            d = b.ch[k]["quests"][0].setdefault("desc", [])
            if TAX_NOTE not in d:
                d.append(TAX_NOTE)

    # ---------- простое оформление ----------
    for c in b.ch.values():
        c.pop("deco", None)
        c["no_bg"] = True
        for q in c["quests"]:
            q.pop("shape", None)
            q.pop("size", None)

    hist = {}
    for r in depth:
        hist[tier(depth[r])] = hist.get(tier(depth[r]), 0) + 1
    print(f"  связей добавлено {added}, лишних убрано {removed}, квестов по уровням {dict(sorted(hist.items()))}")
