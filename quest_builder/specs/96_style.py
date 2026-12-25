"""Оформление в стиле aoa, запускается последним: группа «Небо и техника», эпохи Create, цвета глав,
приветствия «Добро пожаловать» и награды на выбор в финалах. С 26.12 оформление упрощено (владелец):
без фонов, картинок у первого квеста и особых форм, все квесты одинаковые кружки."""
import re

SKY = ["sim_physics", "aero_fleet", "gizmos", "submarine", "off_road"]

# эпохи Create: ключ, новое название, порядок, цвет (старое название уходит в подзаголовок)
ERAS = [("create_andesite", "Эпоха андезита", 1, "&7"), ("create_fluids", "Эпоха меди", 1.5, "&c"),
        ("create_brass", "Эпоха латуни", 2, "&e"), ("create_trains", "Эпоха поездов", 2.5, "&3")]

GROUP_COLOR = {"Эра механизмов": "&6", "Небо и техника": "&b", "Хозяйство и путешествия": "&2",
               "Мистическое земледелие": "&d", "Жизнь колонии": "&a", "": "&f"}
CH_COLOR = {"vanilla_progress": "&f", "create_logistics": "&6", "create_contraptions": "&3", "ca_electric": "&e",
            "create_enchant_ch": "&a", "fd_kitchen": "&6", "food_factory": "&6", "food_sweets": "&d", "market": "&e",
            "aero_fleet": "&b", "sim_physics": "&3", "gizmos": "&c", "submarine": "&9", "off_road": "&7"}

# приветствия для глав, где первый квест сразу предметный
WELCOME = {
    "create_brass": ["Латунь открывает точную механику: механизмы точности, механическую руку, чертежи и умные блоки.",
                     "Для латуни нужен смешиватель с подогревом от горелки всполоха."],
    "create_fluids": ["Медь это трубы, насосы, баки и пар. Здесь вы научитесь перекачивать жидкости и запускать паровой двигатель.",
                      "Медный корпус собирает трубы в аккуратные узлы."],
    "create_trains": ["Поезда Create ходят сами по расписанию между станциями. Нужны рельсы, тележки, железнодорожный корпус и станция.",
                      "Ponder на рельсах покажет, как строить повороты и сигналы."],
    "create_logistics": ["Логистика Create: склады, посылки, лягушки-отправщики и заказы через пульт.",
                         "Машины сами доставят нужное туда, где оно требуется."],
    "create_connected_ch": ["Create: Connected добавляет хитрые узлы передачи: муфты, переключатели, инверторы и связанные рычаги."],
    "create_enchant_ch": ["Create Enchantment Industry превращает опыт в жидкость: её можно качать, хранить и тратить на зачарование машинами."],
    "ec_compass": ["Компасы ищут биомы и постройки, обелиски помогают вернуться домой. Удобно перед дальним походом."],
    "ma_altars": ["Алтари Mystical Agriculture: инфузия делает семена и снаряжение, пробуждение усиливает их, души мобов открывают новые семена."],
    "ma_gear": ["Снаряжение из эссенций: от инфериума до супремия. Каждая ступень прочнее и даёт новые свойства."],
    "sb_backpacks": ["Рюкзаки Sophisticated Backpacks носят много вещей, а улучшения сами подбирают, сортируют и пополняют предметы.",
                     "&bB&r открывает рюкзак, который надет."],
    "ss_storage": ["Sophisticated Storage: сундуки и бочки с улучшениями. Их можно увеличивать, не выкладывая вещи."],
}

CHOICE = {"Эра механизмов": "choice_tech", "Небо и техника": "choice_tech", "Хозяйство и путешествия": "choice_home",
          "Мистическое земледелие": "choice_mystic", "Жизнь колонии": "choice_colony", "": "choice_home"}

KEYS_RE = re.compile(r"(?<![&\w])(ПКМ|ЛКМ|Shift|Ctrl|Alt|Tab|Esc)(?!\w)")


def run(b):
    for k in SKY:
        if k in b.ch:
            b.ch[k]["group"] = "Небо и техника"

    for key, title, order, color in ERAS:
        if key not in b.ch:
            continue
        c = b.ch[key]
        if c["title"] != title:
            c["subtitle"] = c["title"] + ". " + c.get("subtitle", "")
            c["title"] = title
        c["order"] = order
        c["color"] = color

    for key, c in b.ch.items():
        c.setdefault("color", CH_COLOR.get(key, GROUP_COLOR.get(c["group"], "")))

    # приветствия
    for key, lines in WELCOME.items():
        if key not in b.ch:
            continue
        c = b.ch[key]
        root = c["quests"][0]
        if root["tasks"][0]["type"] == "check":
            continue
        refs = {b.ref(c, q) for q in c["quests"]}
        outside = [d for d in root.get("deps", []) if b.norm(key, d) not in refs]
        w = {"k": "welcome", "title": "Добро пожаловать: " + re.sub(r"&.", "", c["title"]), "sub": c.get("subtitle", ""),
             "x": 0, "y": 0, "desc": lines, "icon": c.get("icon"), "optional": False,
             "tasks": [{"type": "check", "title": "Прочитать вступление"}], "rewards": [{"type": "xp", "amount": 10}],
             "deps": outside}
        c["quests"].insert(0, w)
        b.reindex()
        wr = f"{key}/welcome"
        for q in c["quests"][1:]:
            inner = [d for d in q.get("deps", []) if b.norm(key, d) in refs]
            if not inner:
                q["deps"] = [d for d in q.get("deps", []) if d not in outside] + [wr]
        b.reindex()

    # предметы, у которых в самом моде сломана модель (в игре розово-чёрная иконка): иконка квеста другая
    broken = {"create_things_and_misc:blaze_ballon": "minecraft:fire_charge"}
    for c in b.ch.values():
        for q in c["quests"]:
            t = q["tasks"][0] if q["tasks"] else {}
            if t.get("id") in broken and not q.get("icon"):
                q["icon"] = broken[t["id"]]

    # цвета в текстах, финалы с наградой на выбор (формы квестов и случайные награды теперь в 97_progression)
    for key, c in b.ch.items():
        for q in c["quests"]:
            if q.get("finale"):
                if not q["title"].startswith("&"):
                    q["title"] = "&6&l" + q["title"]
                if not any(x["type"] == "choice" for x in q["rewards"]):
                    q["rewards"].append({"type": "choice", "table": CHOICE.get(c["group"], "choice_home")})
            q["desc"] = [KEYS_RE.sub(r"&b\1&r", d) if not d.startswith("{image:") else d for d in q.get("desc", [])]
