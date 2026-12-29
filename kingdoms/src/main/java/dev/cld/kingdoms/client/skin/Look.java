package dev.cld.kingdoms.client.skin;

import java.util.Random;

// Описание вида одного жителя: кожа, волосы, одежда, приметы. Собирается по народу, полу, профессии, рангу поселения и номеру лица.
public final class Look {
    public static final int NORTH = 0, MID = 1, DESERT = 2;
    public boolean female, old, child, soot, scar, neck = true, mail, patches, strap, pants, cross;
    public int skin, hair, eye, lips, shadow, hairstyle, beard;
    public int cloth, sleeve = 8, trim, belt = Painter.LEATHER, legs, boots = Painter.DARK, cuff, hem, stripes, apron, fur, cloak, tabA, tabB;
    public String hat, hat2;
    public int hatC, hatC2, hat2C, hat2C2;
    // цвета деталей модели профессии: шляпа, сумки и ремни, инструмент
    public int hatPart, bagPart = Painter.LEATHER;

    private static final String FIELD = " farmer planter florist forester fisherman chickenfarmer cowfarmer pigfarmer sheepfarmer rabbitherder beekeeper composter ";
    private static final String CRAFT = " blacksmith smelter miner builder carpenter crafter mechanist glassblower concretemixer fletcher dyer netherworker ";
    private static final String FOOD = " baker cook ";
    private static final String WISE = " teacher student enchanter alchemist healer druid archeologist undertaker ";
    private static final String GUARD = " knight archer ";
    private static final String RICH = " noble aristocrat ";

    private static boolean in(String set, String job) { return set.contains(" " + job + " "); }

    private static int pick(Random r, int... c) { return c[r.nextInt(c.length)]; }

    // nation: 0 север, 1 срединные земли, 2 пустыня; rank: 0 деревня, 1 замок, 2 город, 3 столица; cold: поселение в снегах
    // faceSeed общий у жителя на всю жизнь: лицо, кожа и волосы не меняются со сменой профессии (ответ 32)
    public static Look of(int nation, String job, boolean female, int rank, boolean cold, long faceSeed, int crestA, int crestB) {
        Look k = new Look();
        Random f = new Random(faceSeed * 0x9E3779B97F4A7C15L + 11);
        k.female = female;
        k.child = job.equals("child");
        k.skin = pick(f, Painter.SKIN[nation]);
        k.hair = pick(f, Painter.HAIR[nation]);
        k.old = !k.child && f.nextInt(7) == 0;
        if (k.old) k.hair = Painter.GREY;
        k.eye = nation == DESERT ? pick(f, 0x3C281A, 0x281E18) : pick(f, 0x466EAA, 0x5A8C5A, 0x604028);
        if (female) {
            k.hairstyle = nation == NORTH ? pick(f, 4, 4, 2, 5) : nation == MID ? pick(f, 3, 2, 5, 2) : pick(f, 2, 5, 2);
            k.lips = pick(f, 0, 0xBE4650, 0xAA3C3C, 0xC86464);
            k.shadow = pick(f, 0, 0, Painter.mix(k.skin, 0x5A3C78, 0.5), Painter.mix(k.skin, 0x285A6E, 0.5));
        } else {
            k.hairstyle = k.old && f.nextInt(3) == 0 ? 6 : pick(f, 0, 0, 1, nation == NORTH ? 2 : 0);
            k.beard = k.child ? 0 : nation == NORTH ? pick(f, 3, 3, 4, 1, 2) : nation == MID ? pick(f, 0, 1, 2, 3, 0) : pick(f, 3, 2, 1, 3, 0);
        }
        // одежда зависит от профессии, а не от лица
        Random c = new Random(job.hashCode() * 31L + nation * 7 + (female ? 3 : 0) + faceSeed % 5);
        boolean hot = nation == DESERT;
        boolean rich = rank >= 3, poor = rank == 0;
        int[] earth = hot ? new int[]{0xE2D4B4, 0xD8C8A0, 0xC8B48C, 0xAA8254} : nation == NORTH ? new int[]{0x78684E, 0x5E6E78, 0x6E5A46, 0x607050} : new int[]{0x967850, 0x7A6E5A, 0x6E7E56, 0x8A6A4A};
        int[] bright = hot ? new int[]{0x3C828C, 0xB4503C, 0xE8B450, 0x6E3C78} : nation == NORTH ? new int[]{0x46649A, 0x7A2A2E, 0x3E6A56, 0x8A6A2E} : new int[]{0x466E3E, 0x963030, 0x34549A, 0x8A5A9A};
        k.cloth = poor ? pick(c, earth) : c.nextInt(3) == 0 ? pick(c, bright) : pick(c, earth);
        k.legs = hot ? pick(c, 0xC8BA96, 0xDCCEAA, 0x8C6E4C) : pick(c, 0x564A3E, 0x4A4440, 0x5A4E36);
        k.boots = hot ? 0x966E46 : Painter.DARK;
        if (hot) {
            k.sleeve = pick(c, 3, 5, 8);
            k.belt = pick(c, 0xAA3C28, 0xDCAA3C, 0x3C6E78);
        }
        if (female) {
            k.legs = Painter.shade(k.cloth, 0.8);
            k.hem = rich ? Painter.GOLD : 0;
        }
        k.patches = poor && c.nextInt(2) == 0;
        if (rich && c.nextInt(2) == 0) k.trim = Painter.GOLD;
        k.hatPart = hot ? 0xE8E2D0 : 0x6A5236;
        if (in(FIELD, job)) {
            k.hatPart = 0xD8C078;
            if (!hot && !cold && c.nextInt(2) == 0) hat(k, "straw", 0xD8C078, 0);
            if (job.equals("fisherman")) k.stripes = hot || !rich ? 0 : 0xE6E6E0;
            k.sleeve = Math.min(k.sleeve, 5);
        } else if (in(CRAFT, job)) {
            k.apron = job.equals("dyer") ? 0x7A4A8A : job.equals("glassblower") || job.equals("concretemixer") ? 0x8A8A86 : 0x60402A;
            k.soot = job.equals("blacksmith") || job.equals("smelter") || job.equals("miner") || job.equals("netherworker");
            k.sleeve = 4;
            k.cloth = Painter.shade(k.cloth, 0.85);
        } else if (in(FOOD, job)) {
            k.apron = 0xF0EEE6;
            k.cloth = hot ? 0xE6DCC8 : 0xD6CEBE;
            k.hatPart = 0xF0EEE6;
            k.sleeve = 4;
        } else if (in(WISE, job)) {
            k.neck = false;
            k.cloth = job.equals("healer") ? 0xE4DED0 : job.equals("undertaker") ? 0x2E2A2E : job.equals("druid") ? 0x4E6A46 : job.equals("enchanter") ? 0x4A3470 : job.equals("alchemist") ? 0x6A4A7A : pick(c, 0x5A4A3E, 0x3E4A6A, 0x6A3E3E);
            k.legs = Painter.shade(k.cloth, 0.85);
            k.belt = job.equals("healer") ? 0xAA3030 : Painter.LEATHER;
            k.sleeve = 9;
            k.hatPart = Painter.shade(k.cloth, 0.8);
            if (rich) k.trim = Painter.GOLD;
        } else if (in(GUARD, job)) {
            k.mail = job.equals("knight");
            if (!k.mail) k.cloth = 0x5A4632;
            k.tabA = crestA;
            k.tabB = crestB;
            k.cross = nation == NORTH;
            k.scar = f.nextInt(3) == 0;
            k.legs = hot ? 0xDCCEAA : 0x4A4440;
            k.hem = 0;
            k.pants = true;
            k.patches = false;
            k.hatPart = Painter.IRON;
            if (hot) hat(k, "turban", 0xECE2BE, crestA);
            else if (k.mail) hat(k, "helmet", Painter.IRON, 0);
            else hat(k, "hood", Painter.shade(crestA, 0.7), 0);
        } else if (in(RICH, job)) {
            k.cloth = pick(c, crestA, crestB, 0x6E285A, 0x283C78);
            k.trim = Painter.GOLD;
            k.belt = Painter.GOLD;
            k.legs = female ? Painter.shade(k.cloth, 0.8) : 0x2E2A36;
            k.hem = Painter.GOLD;
            k.patches = false;
            k.cloak = rank >= 2 ? Painter.shade(crestA, 0.8) : 0;
            hat(k, "circlet", Painter.GOLD, crestB);
        } else if (job.equals("courier") || job.equals("settler")) {
            k.strap = true;
        }
        // одежда по месту: в снегах мех и шапки, в жаре платки и тюрбаны
        if (cold && !hot) {
            k.fur = Painter.FUR;
            k.cuff = Painter.FUR;
            k.sleeve = Math.max(k.sleeve, 8);
            if (k.hat == null && c.nextInt(3) > 0) hat(k, female ? "hood" : "fur_hat", female ? Painter.shade(k.cloth, 0.7) : Painter.FUR, 0);
        } else if (nation == NORTH && k.hat == null && !female && c.nextInt(4) == 0) {
            hat(k, "fur_hat", Painter.FUR, 0);
        }
        if (hot && k.hat == null) {
            if (female) hat(k, "scarf", pick(c, 0xE8B450, 0xC85A32, 0x3C828C, 0xECE6D6), pick(c, 0xC85A32, 0x8A2E46));
            else if (c.nextInt(4) > 0) hat(k, c.nextInt(3) == 0 ? "keffiyeh" : "turban", pick(c, 0xECE6D6, 0xE6DCC4, 0xB4503C, 0x3C6E78), pick(c, 0xAA3C28, 0x96321E));
        }
        if (nation == MID && female && k.hat == null && !rich && c.nextInt(2) == 0) hat(k, "coif", Painter.LINEN, 0);
        return k;
    }

    public static final int RULER = 1, CAPTAIN = 2, ELDER = 3, TRADE = 4, ADVISOR = 5, PRIEST = 6, SPOUSE = 7, HEIR = 8;

    // профессия, под которую одевается должность
    public static String roleJob(int role, String job) {
        return switch (role) {
            case RULER, SPOUSE, HEIR, ADVISOR -> "noble";
            case CAPTAIN -> "knight";
            case PRIEST -> "druid";
            default -> job;
        };
    }

    // должность поверх обычной одежды: корона, плащ в цвет герба, знаки чина (ответы 14, 15, 19, 20)
    public static void role(Look k, int role, int nation, boolean cold, int crestA, int crestB, long seed) {
        Random r = new Random(seed * 31 + role);
        switch (role) {
            case RULER -> {
                k.cloth = pick(r, Painter.shade(crestA, 0.9), 0x6E285A, 0x7A1E1E, Painter.shade(crestB, 0.8));
                k.cloak = crestA;
                k.trim = Painter.GOLD;
                k.belt = Painter.GOLD;
                k.hem = Painter.GOLD;
                k.fur = nation == DESERT ? 0 : 0xECE8E0;
                hat(k, "crown", Painter.GOLD, crestB);
            }
            case SPOUSE, HEIR -> {
                k.cloth = role == HEIR ? Painter.shade(crestA, 0.85) : crestA;
                k.cloak = 0;
                k.trim = Painter.GOLD;
                hat(k, "circlet", Painter.GOLD, crestB);
            }
            case ADVISOR -> {
                k.cloth = pick(r, 0x2E2A36, 0x3A2E2A, 0x2A3640);
                k.legs = Painter.shade(k.cloth, 0.85);
                k.cloak = Painter.shade(crestB, 0.6);
                k.trim = Painter.GOLD;
                k.belt = Painter.GOLD;
                k.sleeve = 9;
                if (nation == DESERT) hat(k, "turban", 0xECE6D6, Painter.GOLD);
                else hat(k, "coif", 0x2A2A30, 0);
            }
            case CAPTAIN -> {
                k.cloak = crestA;
                k.trim = Painter.GOLD;
                k.scar = true;
                if (nation == DESERT) hat(k, "turban", crestA, Painter.GOLD);
                else hat(k, "helmet", Painter.IRON, crestA);
            }
            case PRIEST -> {
                k.cloth = nation == NORTH ? 0x3A4A5A : nation == DESERT ? 0xE8DCC0 : 0xE8E4D8;
                k.legs = Painter.shade(k.cloth, 0.85);
                k.trim = Painter.GOLD;
                k.belt = crestA;
                k.sleeve = 9;
                k.apron = 0;
                k.fur = cold ? Painter.FUR : 0;
                hat(k, nation == DESERT ? "keffiyeh" : "hood", k.cloth, crestA);
            }
            case ELDER -> {
                k.trim = Painter.GOLD;
                k.belt = Painter.GOLD;
                k.patches = false;
            }
            case TRADE -> {
                k.cloth = pick(r, 0x34549A, 0x963030, 0x466E3E, 0x8A5A9A);
                k.trim = Painter.GOLD;
                k.belt = Painter.GOLD;
                k.strap = true;
                k.patches = false;
                k.apron = 0;
                if (nation == DESERT) hat(k, "turban", 0xE8B450, 0xAA3C28);
                else hat(k, "fur_hat", nation == NORTH ? Painter.FUR : 0x6E285A, 0);
            }
            default -> { }
        }
    }

    private static void hat(Look k, String kind, int c, int c2) {
        k.hat = kind;
        k.hatC = c;
        k.hatC2 = c2;
    }
}
