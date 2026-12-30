package dev.cld.kingdoms.talk;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;

import java.util.ArrayList;
import java.util.List;

// Тексты мира: титулы и рассказы жителей. История своя, придумана для мира TelipailoCraft.
// Главный вопрос, на который отвечают жители: почему королевств так мало, по два-три у каждого народа.
public final class Lore {
    private Lore() {}

    private static boolean namesEn() {
        try {
            return Cfg.NAMES_LANG.get() == Cfg.Lang.EN;
        } catch (Throwable e) {
            return false;
        }
    }

    // титул перед именем жителя, на языке названий из настроек
    public static String title(Nation n, SiteType type, String role, boolean female) {
        boolean en = namesEn();
        if (role.equals("ruler")) {
            if (type == SiteType.VILLAGE) return en ? "Elder" : "Староста";
            if (type == SiteType.CASTLE) return en ? (female ? "Lady" : "Lord") : (female ? "Леди" : "Лорд");
            if (type == SiteType.CITY) {
                return switch (n) {
                    case NORTH -> en ? "Thane" : "Тан";
                    case DESERT -> en ? "Emir" : "Эмир";
                    default -> en ? (female ? "Countess" : "Count") : (female ? "Графиня" : "Граф");
                };
            }
            return switch (n) {
                case NORTH -> en ? "Jarl" : "Ярл";
                case DESERT -> en ? (female ? "Sultana" : "Sultan") : (female ? "Султанша" : "Султан");
                default -> en ? (female ? "Queen" : "King") : (female ? "Королева" : "Король");
            };
        }
        if (role.startsWith("advisor")) return en ? "Advisor" : (female ? "Советница" : "Советник");
        if (role.equals("captain")) return en ? "Captain" : "Капитан";
        if (role.equals("innkeeper")) return en ? "Innkeeper" : (female ? "Трактирщица" : "Трактирщик");
        if (role.equals("jester")) return en ? "Jester" : (female ? "Шутиха" : "Шут");
        if (role.equals("bard")) return n == Nation.NORTH ? (en ? "Skald" : "Скальд") : (en ? "Bard" : "Бард");
        if (role.equals("priest")) return en ? (female ? "Priestess" : "Priest") : (female ? "Жрица" : "Жрец");
        if (role.equals("guild_craft")) return en ? "Guildmaster" : "Мастер";
        if (role.equals("guild_trade")) return en ? "Steward" : "Староста гильдии";
        if (role.equals("heir")) return en ? "Heir" : (female ? "Наследница" : "Наследник");
        if (role.equals("spouse")) return en ? "Consort" : (female ? "Супруга" : "Супруг");
        return "";
    }

    public static List<String> allTitles() {
        return List.of("Староста гильдии", "Староста", "Elder", "Леди", "Лорд", "Lady", "Lord", "Тан", "Thane", "Эмир", "Emir", "Графиня", "Граф", "Countess", "Count",
                "Ярл", "Jarl", "Султанша", "Султан", "Sultana", "Sultan", "Королева", "Король", "Queen", "King", "Советница", "Советник", "Advisor",
                "Капитан", "Captain", "Жрица", "Жрец", "Priestess", "Priest", "Мастер", "Guildmaster", "Steward", "Наследница", "Наследник", "Heir", "Супруга", "Супруг", "Consort", "Шутиха", "Шут", "Jester", "Скальд", "Skald", "Бард", "Bard", "Трактирщица", "Трактирщик", "Innkeeper");
    }

    public static String nationName(Nation n, boolean en) {
        return switch (n) {
            case NORTH -> en ? "the Northfolk" : "северяне";
            case DESERT -> en ? "the Sandfolk" : "народ песков";
            default -> en ? "the Midlanders" : "срединный народ";
        };
    }

    public static String typeName(SiteType t, boolean en) {
        return switch (t) {
            case CAPITAL -> en ? "capital" : "столица";
            case CITY -> en ? "city" : "город";
            case CASTLE -> en ? "castle" : "замок";
            case VILLAGE -> en ? "village" : "деревня";
            default -> en ? "ruins" : "руины";
        };
    }

    // приветствие по должности
    public static String greet(Nation n, SiteType type, String role, String job, boolean en) {
        if (role != null && role.equals("ruler")) {
            if (type == SiteType.VILLAGE) return en ? "Welcome, traveler. I am the elder here. We are few, so every pair of hands is noticed."
                    : "Здравствуй, путник. Я здесь староста. Нас немного, так что каждого нового человека видно сразу.";
            return en ? "You stand before the one who answers for these walls. Speak plainly, stranger, I have little time and many worries."
                    : "Ты стоишь перед тем, кто отвечает за эти стены. Говори прямо, чужак: времени у меня мало, а забот много.";
        }
        if (role != null && role.startsWith("advisor")) return en ? "I keep the chronicles and the ruler's ear. Ask, if you came for knowledge."
                : "Я веду летописи и даю советы правителю. Спрашивай, если пришёл за знанием.";
        if (role != null && role.equals("captain")) return en ? "Captain of the guard. Keep your hands off other people's chests and your fists to yourself, and we will get along."
                : "Капитан стражи. Не лезь в чужие сундуки и не распускай кулаки, тогда поладим.";
        if (role != null && role.startsWith("guild")) return en ? "The guild speaks through me. Trade is thin these days, but we hold on."
                : "Гильдия говорит моим голосом. Торговля нынче тонкая, но мы держимся.";
        if (job == null) return en ? "Good day. I do not see many new faces here." : "Добрый день. Новые лица у нас редкость.";
        return en ? "Good day. I have work to do, but a word or two will not hurt." : "Добрый день. Работа ждёт, но парой слов перекинуться можно.";
    }

    public static String place(Realm realm, Site site, boolean en) {
        Kingdom k = realm.kingdomOf(site);
        Site cap = realm.site(k.capital);
        StringBuilder sb = new StringBuilder();
        if (en) {
            sb.append("This is ").append(site.name).append(", a ").append(typeName(site.type, true)).append(" of the ").append(k.name).append(". ");
            if (cap != null && cap != site) sb.append("Our capital is ").append(cap.name).append(". ");
            Site parent = realm.site(site.parent);
            if (parent != null) sb.append("We answer to ").append(parent.name).append(" and send our taxes there. ");
            sb.append("We are ").append(nationName(k.nation, true)).append(". ");
        } else {
            sb.append("Это ").append(site.name).append(", ").append(typeName(site.type, false)).append(". Земля принадлежит державе: ").append(k.name).append(". ");
            if (cap != null && cap != site) sb.append("Столица у нас ").append(cap.name).append(". ");
            Site parent = realm.site(site.parent);
            if (parent != null) sb.append("Мы под рукой города ").append(parent.name).append(", туда идут наши подати. ");
            sb.append("Мы ").append(nationName(k.nation, false)).append(". ");
        }
        sb.append(culture(k.nation, en));
        sb.append(dev.cld.kingdoms.war.Dynasty.line(realm, k, en));
        return sb.toString();
    }

    private static String culture(Nation n, boolean en) {
        return switch (n) {
            case NORTH -> en ? "We build from dark stone and spruce, and we do not complain about the cold."
                    : "Строим из тёмного камня и ели, а на холод у нас жаловаться не принято.";
            case DESERT -> en ? "We build from sandstone and count water before gold."
                    : "Строим из песчаника, а воду считаем раньше золота.";
            default -> en ? "We build from stone and oak, plough the fields and keep the roads."
                    : "Строим из камня и дуба, пашем поля и бережём дороги.";
        };
    }

    // почему королевств так мало: у каждого народа свой рассказ, у каждой должности свой взгляд
    public static String whyFew(Realm realm, Site site, String role, boolean child, boolean en) {
        Kingdom k = realm.kingdomOf(site);
        List<String> same = new ArrayList<>();
        int all = realm.kingdoms.size();
        for (Kingdom o : realm.kingdoms) if (o.nation == k.nation) same.add(o.name);
        String list = String.join(en ? ", " : ", ", same);
        StringBuilder sb = new StringBuilder();
        if (child) {
            return en ? "Grandma says there used to be a city behind every hill. Then the mountains got angry and people hid behind the tallest walls. That is why we live here and beyond the fields there is nobody."
                    : "Бабушка говорит, раньше за каждым холмом стоял город. А потом горы рассердились, и люди спрятались за самые высокие стены. Поэтому мы живём тут, а за полями никого нет.";
        }
        // общая завязка
        if (en) {
            sb.append("Once this whole land answered to one High Crown, and the old maps show a city in every valley. Then came the Sundering. ");
        } else {
            sb.append("Когда-то вся эта земля жила под одной Высокой Короной, и на старых картах город стоит в каждой долине. Потом случился Раскол. ");
        }
        sb.append(switch (k.nation) {
            case NORTH -> en ? "For us it came as ice: the glaciers crawled down from the peaks into the valleys and buried the roads in one long winter. The jarls led the living to the few hearths the ice could not reach. "
                    : "К нам он пришёл льдом: ледники сползли с вершин в долины и за одну долгую зиму похоронили дороги. Ярлы увели живых к тем немногим очагам, до которых лёд не дотянулся. ";
            case DESERT -> en ? "For us it came as thirst: the ground opened, and wells that fed a hundred towns drained into the sinkholes overnight. Where water stayed, a crown stayed. Everything else is sand and broken walls. "
                    : "К нам он пришёл жаждой: земля разошлась, и колодцы, кормившие сотню городов, за ночь ушли в провалы. Где осталась вода, там осталась и корона. Всё прочее теперь песок и битые стены. ";
            default -> en ? "For us it came as war: when the mountains shifted and rivers left their beds, the heirs of the High Crown fought over what fields remained until there was nobody left to rule. Only the towns with walls and granaries lived through it. "
                    : "К нам он пришёл войной: когда горы сдвинулись и реки ушли из русел, наследники Высокой Короны дрались за уцелевшие поля, пока править стало некем. Пережили это только города со стенами и амбарами. ";
        });
        if (en) {
            sb.append("Of our people ").append(same.size()).append(same.size() == 1 ? " realm stands today: " : " realms stand today: ").append(list)
                    .append(". In the whole known world there are ").append(all).append(". ");
        } else {
            sb.append("Из наших держав сегодня стоит ").append(same.size()).append(": ").append(list)
                    .append(". Во всём известном мире их ").append(all).append(". ");
        }
        // взгляд по должности
        if (role != null && role.equals("ruler")) {
            sb.append(en ? "People ask why I do not claim the empty lands. Land is not what a crown lacks. It lacks people. I can hold what my guard can reach in a day, and not a step more."
                    : "Меня спрашивают, почему я не беру пустые земли. Короне не хватает не земли. Ей не хватает людей. Я держу то, до чего моя стража дойдёт за день, и ни шагу больше.");
        } else if (role != null && role.startsWith("advisor")) {
            sb.append(en ? "The chronicles name forty cities. I have walked to the places where nine of them stood: moss, foundations, sometimes a gate with no wall. Nobody forbade new kingdoms. There is simply nobody left to found them. Unless you count people like you, who drive a stake into free land and call it a colony."
                    : "Летописи называют сорок городов. Я сам дошёл до мест, где стояли девять из них: мох, фундаменты, кое-где ворота без стены. Новых королевств никто не запрещал. Их просто некому основать. Разве что таким, как ты: вбил кол в ничью землю и назвал колонией.");
        } else if (role != null && role.equals("captain")) {
            sb.append(en ? "And between the realms nobody keeps order. Dens, bandits on the old roads, things that crawl out at night. A new town out there lasts as long as its wall. That is all the arithmetic."
                    : "А между державами порядок никто не держит. Логова, бандиты на старых дорогах, ночная нечисть. Новый город там живёт ровно столько, сколько стоит его стена. Вот и вся арифметика.");
        } else if (role != null && role.startsWith("guild")) {
            sb.append(en ? "For a guild it is simple: no roads, no trade, and no trade, no town. A caravan to the neighbors is a journey people write wills before. So everyone sits by their own walls."
                    : "Для гильдии всё просто: нет дорог, нет торговли, а нет торговли, нет и города. Караван к соседям это путь, перед которым пишут завещание. Вот все и сидят у своих стен.");
        } else {
            sb.append(en ? "My grandfather still remembered the road to the neighbors' fair. Now the forest has eaten it. They say free land out there belongs to whoever is brave enough to settle it."
                    : "Мой дед ещё помнил дорогу на ярмарку к соседям. Теперь её съел лес. Говорят, ничья земля там достаётся тому, кому хватит смелости на ней осесть.");
        }
        return sb.toString();
    }

    public static String ruins(boolean en) {
        return en ? "If you find walls without people, that is one of the fallen cities. We do not go there. They say someone stubborn could raise such a place again."
                : "Если найдёшь стены без людей, это один из павших городов. Мы туда не ходим. Говорят, упрямый человек мог бы поднять такое место заново.";
    }

    public static String moveIn(boolean en) {
        return en ? "Leave my home for a colony of a stranger? I do not know you. Earn the trust of this town first, then ask again."
                : "Бросить дом ради колонии чужака? Я тебя не знаю. Заслужи сперва доверие города, тогда и спрашивай.";
    }

    public static String law(boolean en) {
        return en ? "Our law is short. Build and dig where you like, nobody will say a word. But take from a chest that is not yours or raise a hand against a citizen, and you pay a fine. Do not pay, and the guard comes for you. Die owing, and you wake up in a cell."
                : "Закон у нас короткий. Строй и копай где хочешь, слова никто не скажет. Но возьмёшь из чужого сундука или поднимешь руку на жителя, заплатишь штраф. Не заплатишь, за тобой придёт стража. Погибнешь с долгом, очнёшься в камере.";
    }
}
