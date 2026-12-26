package dev.cld.kingdoms.world;

import dev.cld.kingdoms.Cfg;

import java.util.Random;

// Генератор названий и имён. Слоги заданы парами: русское написание и латиница, выбор языка в настройках.
public final class Names {
    private Names() {}

    private static final String[][] NORTH_A = {{"Хольм", "Holm"}, {"Скар", "Skar"}, {"Вальд", "Vald"}, {"Фрост", "Frost"}, {"Ульф", "Ulf"}, {"Гримм", "Grimm"}, {"Торн", "Thorn"}, {"Бьёрн", "Bjorn"}, {"Игг", "Ygg"}, {"Снё", "Sno"}, {"Рагн", "Ragn"}, {"Хвит", "Hvit"}};
    private static final String[][] NORTH_B = {{"гард", "gard"}, {"хейм", "heim"}, {"вик", "vik"}, {"фьорд", "fjord"}, {"борг", "borg"}, {"стад", "stad"}, {"дал", "dal"}, {"несс", "ness"}, {"фелл", "fell"}};
    private static final String[][] MID_A = {{"Альд", "Ald"}, {"Бранд", "Brand"}, {"Вест", "West"}, {"Грен", "Gren"}, {"Дуб", "Oak"}, {"Кар", "Car"}, {"Лин", "Lin"}, {"Мар", "Mar"}, {"Нор", "Nor"}, {"Рейн", "Rhein"}, {"Тель", "Tel"}, {"Эль", "El"}, {"Верд", "Verd"}, {"Хай", "High"}};
    private static final String[][] MID_B = {{"бург", "burg"}, {"форд", "ford"}, {"мир", "mir"}, {"дол", "dale"}, {"вуд", "wood"}, {"стон", "stone"}, {"брук", "brook"}, {"филд", "field"}, {"гейт", "gate"}, {"холл", "hall"}, {"мут", "mouth"}};
    private static final String[][] DES_A = {{"Аз", "Az"}, {"Кеш", "Kesh"}, {"Сах", "Sah"}, {"Тар", "Tar"}, {"Зур", "Zur"}, {"Наб", "Nab"}, {"Хар", "Har"}, {"Мир", "Mir"}, {"Раш", "Rash"}, {"Джер", "Jer"}, {"Оф", "Oph"}, {"Сал", "Sal"}};
    private static final String[][] DES_B = {{"ар", "ar"}, {"им", "im"}, {"ун", "un"}, {"ида", "ida"}, {"абад", "abad"}, {"хан", "khan"}, {"ра", "ra"}, {"ем", "em"}, {"ир", "ir"}, {"ум", "um"}};

    private static final String[][] NORTH_M = {{"Эйрик", "Eirik"}, {"Харальд", "Harald"}, {"Сигурд", "Sigurd"}, {"Торвальд", "Thorvald"}, {"Ивар", "Ivar"}, {"Лейф", "Leif"}, {"Гуннар", "Gunnar"}, {"Олаф", "Olaf"}, {"Кнуд", "Knud"}, {"Хальвдан", "Halfdan"}};
    private static final String[][] NORTH_F = {{"Астрид", "Astrid"}, {"Фрейя", "Freya"}, {"Ингрид", "Ingrid"}, {"Сигрид", "Sigrid"}, {"Хельга", "Helga"}, {"Рагнхильд", "Ragnhild"}, {"Тора", "Thora"}, {"Гудрун", "Gudrun"}};
    private static final String[][] MID_M = {{"Альрик", "Alric"}, {"Бертран", "Bertrand"}, {"Годфрид", "Godfrey"}, {"Эдмунд", "Edmund"}, {"Роланд", "Roland"}, {"Вильгельм", "Wilhelm"}, {"Генрих", "Heinrich"}, {"Освальд", "Oswald"}, {"Теобальд", "Theobald"}, {"Конрад", "Conrad"}};
    private static final String[][] MID_F = {{"Аделина", "Adeline"}, {"Беатрис", "Beatrice"}, {"Матильда", "Matilda"}, {"Изольда", "Isolde"}, {"Элеонора", "Eleanor"}, {"Гвендолин", "Gwendolyn"}, {"Розалинда", "Rosalind"}, {"Хильдегарда", "Hildegard"}};
    private static final String[][] DES_M = {{"Азим", "Azim"}, {"Джафар", "Jafar"}, {"Карим", "Karim"}, {"Рашид", "Rashid"}, {"Салим", "Salim"}, {"Тарик", "Tariq"}, {"Юсуф", "Yusuf"}, {"Харун", "Harun"}, {"Назир", "Nazir"}, {"Омар", "Omar"}};
    private static final String[][] DES_F = {{"Амира", "Amira"}, {"Лейла", "Leila"}, {"Зара", "Zara"}, {"Самира", "Samira"}, {"Ясмин", "Yasmin"}, {"Надира", "Nadira"}, {"Фарида", "Farida"}, {"Шахира", "Shahira"}};

    private static final String[][] NORTH_S = {{"Железнобокий", "Ironside"}, {"Белый", "the White"}, {"Морозный", "the Frostborn"}, {"Волчий", "Wolfsbane"}, {"Суровый", "the Stern"}, {"Мореход", "the Seafarer"}};
    private static final String[][] MID_S = {{"Справедливый", "the Just"}, {"Смелый", "the Bold"}, {"Тихий", "the Quiet"}, {"Мудрый", "the Wise"}, {"Рыжий", "the Red"}, {"Строитель", "the Builder"}};
    private static final String[][] DES_S = {{"Щедрый", "the Generous"}, {"Солнцеликий", "Sunface"}, {"Странник", "the Wanderer"}, {"Зоркий", "the Keen"}, {"Золотой", "the Golden"}, {"Колодезник", "the Wellkeeper"}};

    private static int lang() {
        try {
            return Cfg.NAMES_LANG.get() == Cfg.Lang.EN ? 1 : 0;
        } catch (Throwable e) {
            return 0;
        }
    }

    private static String pick(String[][] a, Random r) { return a[r.nextInt(a.length)][lang()]; }

    public static String place(Nation n, long seed) {
        Random r = new Random(seed * 0x9E3779B97F4A7C15L + 11);
        String[][] a = n == Nation.NORTH ? NORTH_A : n == Nation.DESERT ? DES_A : MID_A;
        String[][] b = n == Nation.NORTH ? NORTH_B : n == Nation.DESERT ? DES_B : MID_B;
        return pick(a, r) + pick(b, r);
    }

    public static String person(Nation n, long seed, boolean female) {
        Random r = new Random(seed * 0xD1B54A32D192ED03L + 7);
        String[][] a = n == Nation.NORTH ? (female ? NORTH_F : NORTH_M) : n == Nation.DESERT ? (female ? DES_F : DES_M) : (female ? MID_F : MID_M);
        return pick(a, r);
    }

    // прозвище правителя, у женщин без прозвища: формы рода в таблице нет
    public static String ruler(Nation n, long seed) {
        Random r = new Random(seed * 0xD1B54A32D192ED03L + 7);
        String[][] a = n == Nation.NORTH ? NORTH_M : n == Nation.DESERT ? DES_M : MID_M;
        String[][] s = n == Nation.NORTH ? NORTH_S : n == Nation.DESERT ? DES_S : MID_S;
        return pick(a, r) + " " + pick(s, r);
    }

    public static String kingdom(Nation n, long seed) {
        Random r = new Random(seed * 0x9E3779B97F4A7C15L + 3);
        String[][] a = n == Nation.NORTH ? NORTH_A : n == Nation.DESERT ? DES_A : MID_A;
        String[][] b = n == Nation.NORTH ? NORTH_B : n == Nation.DESERT ? DES_B : MID_B;
        String core = pick(a, r) + pick(b, r);
        if (lang() == 1) return (n == Nation.NORTH ? "Jarldom of " : n == Nation.DESERT ? "Sultanate of " : "Kingdom of ") + core;
        return (n == Nation.NORTH ? "Ярлство " : n == Nation.DESERT ? "Султанат " : "Королевство ") + core;
    }
}
