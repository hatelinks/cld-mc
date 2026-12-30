package dev.cld.kingdoms.client.skin;

import java.util.Random;

// Описание вида одного жителя: кожа, волосы, одежда, приметы. Собирается по народу, полу, профессии, рангу поселения и номеру лица.
public final class Look {
    public static final int NORTH = 0, MID = 1, DESERT = 2;
    public boolean female, old, child, soot, scar, neck = true, mail, patches, strap, pants, cross, bandage;
    public int hair0;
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
        k.hair0 = k.hair;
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

    public static final int RULER = 1, CAPTAIN = 2, ELDER = 3, TRADE = 4, ADVISOR = 5, PRIEST = 6, SPOUSE = 7, HEIR = 8, JESTER = 9, BARD = 10, BEGGAR = 11;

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
                if (role == HEIR) {
                    // наследник лицом в правителя, но молод: свои волосы, без бороды
                    k.old = false;
                    k.hair = k.hair0;
                    k.beard = 0;
                }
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
            case BEGGAR -> {
                // нищий в выцветшем и латаном, без плаща и пояса
                k.cloth = pick(r, 0x6A5A48, 0x5A5A52, 0x70604A);
                k.legs = Painter.shade(k.cloth, 0.75);
                k.cloak = 0;
                k.trim = 0;
                k.belt = 0;
                k.apron = 0;
                k.patches = true;
                hat(k, "hood", Painter.shade(k.cloth, 0.85), 0);
            }
            case JESTER -> {
                // шут в пёстром: верх и низ разных цветов, колпак в третий
                k.cloth = pick(r, 0xB02A2A, 0x2A7A3A, 0x8A2A9A);
                k.legs = pick(r, 0xD8B020, 0x2A5AA8, 0xC86A1E);
                k.trim = Painter.GOLD;
                k.belt = k.legs;
                k.hem = k.legs;
                k.cloak = 0;
                k.apron = 0;
                k.patches = false;
                hat(k, "hood", k.legs, k.cloth);
            }
            case BARD -> {
                k.cloth = pick(r, 0x1E6A6E, 0x5A3A8A, 0x7A3A2A);
                k.legs = Painter.shade(k.cloth, 0.7);
                k.cloak = Painter.shade(crestA, 0.8);
                k.trim = Painter.GOLD;
                k.strap = true;
                k.apron = 0;
                k.patches = false;
                if (nation == DESERT) hat(k, "turban", 0xE8DCC0, crestA);
                else hat(k, "fur_hat", k.cloth, 0);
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

    // Траур и праздник (ответ 29): двор в тёмном после смерти правителя, в дни турнира и коронации все наряднее.
    public static void mood(Look k, int mood, boolean court, int crestA, int crestB) {
        if (mood == 1 && court) {
            k.cloth = 0x26242A;
            k.legs = 0x1E1C22;
            k.hem = 0;
            k.trim = 0;
            k.belt = 0x3A3A40;
            k.fur = 0;
            k.stripes = 0;
            k.tabA = 0;
            if (k.cloak != 0) k.cloak = 0x1A1A1E;
        } else if (mood == 2) {
            k.patches = false;
            k.soot = false;
            if (court) {
                k.trim = Painter.GOLD;
                k.hem = Painter.GOLD;
                k.belt = Painter.GOLD;
                if (k.cloak == 0) k.cloak = crestA;
            } else {
                // горожане повязывают пояс и оторочку в цветах державы
                k.belt = crestA;
                if (k.trim == 0) k.trim = crestB == 0xE9ECEC ? crestA : crestB;
            }
        }
    }

    public static final int G_CHIEF = 1, G_SAPPER = 2, G_GUNNER = 3, G_RUNNER = 4, G_KNIGHT = 5, G_REBEL = 6, G_LEAD = 10;
    public static final int D_CARAVAN = 1, D_ARENA = 3, D_SAILOR = 6, D_JAILER = 8, D_SIEGE = 9, D_RIOT = 10, D_ENVOY = 11, D_BANDIT = 12, D_HUNTER = 13;
    public static final int K_SPEAR = 2, K_HEALER = 3, K_RIDER = 4;

    // Вид наших воинов поверх одежды рода войск (ответы 21-26, 28 анкеты скинов). Номера служб и видов те же, что в Soldier.
    public static void soldier(Look k, int nation, int duty, int kind, int garb, boolean merc, boolean wounded, int crestA, int crestB, long seed) {
        Random r = new Random(seed * 31 + garb * 7 + duty);
        boolean hot = nation == DESERT;
        if (kind == K_SPEAR && !hot) hat(k, "coif", Painter.IRON, 0);
        if (kind == K_RIDER) k.cloak = crestA;
        if (kind == K_HEALER) k.strap = true;
        if (merc) {
            // наёмник без цветов: кожа, ремни, тёмный капюшон
            k.tabA = 0;
            k.mail = false;
            k.cloth = pick(r, 0x5A4632, 0x4A4038, 0x66503A);
            k.strap = true;
            k.scar = true;
            if (!hot) hat(k, "hood", 0x3A3430, 0);
        }
        switch (duty) {
            case D_CARAVAN -> {
                k.cloak = hot ? 0xC8B48C : 0x6A5A46;
                if (!hot) hat(k, "hood", 0x6A5A46, 0);
            }
            case D_SAILOR -> {
                k.stripes = 0xE6E6E0;
                k.cloth = 0x2E4A7A;
                k.sleeve = 4;
                k.hat = null;
                if (hot) hat(k, "turban", 0xB4503C, 0);
            }
            case D_ENVOY -> {
                if (garb == G_RUNNER) {
                    // гонец: дорожная куртка в цвет державы и сумка через плечо
                    k.cloth = Painter.shade(crestA, 0.85);
                    k.trim = 0;
                    k.cloak = 0;
                    k.strap = true;
                    k.hem = 0;
                    hat(k, hot ? "keffiyeh" : "hood", Painter.shade(crestB, 0.8), 0);
                } else k.cloak = crestA;
            }
            case D_ARENA -> {
                if (garb == G_KNIGHT) {
                    // рыцарь турнира в цветах своего дома, не державы
                    int[] house = {0xA12722, 0x35399D, 0xF8C627, 0x546D1B, 0xE9ECEC, 0x792AAC, 0x141519, 0xF07613};
                    int a = pick(r, house), b = pick(r, house);
                    if (b == a) b = Painter.GOLD;
                    k.mail = true;
                    k.tabA = a;
                    k.tabB = b;
                    k.cross = r.nextBoolean();
                    k.cloak = a;
                    hat(k, "helmet", Painter.IRON, b);
                } else {
                    // боец арены: кожаная сбруя, голые руки, шрамы
                    k.mail = false;
                    k.tabA = 0;
                    k.cloth = pick(r, 0x6A4A30, 0x54382A, 0x7A5A3A);
                    k.sleeve = 1;
                    k.strap = true;
                    k.belt = Painter.GOLD;
                    k.scar = true;
                    k.hat = null;
                }
            }
            case D_JAILER -> {
                k.mail = false;
                k.cloth = 0x3A3636;
                k.belt = Painter.GOLD;
                hat(k, hot ? "turban" : "hood", 0x2A2828, 0);
            }
            case D_RIOT -> {
                // нищие и голодные: лохмотья
                k.patches = true;
                k.cloth = Painter.shade(k.cloth, 0.75);
                k.trim = 0;
                if (garb == G_LEAD) {
                    k.strap = true;
                    hat(k, hot ? "keffiyeh" : "hood", 0x7A2A2E, 0);
                }
            }
            case D_BANDIT, D_HUNTER -> {
                // разбойник: рваное и тёмное, лицо закрыто; у каждого народа своё
                k.mail = false;
                k.tabA = 0;
                k.cloak = 0;
                k.trim = 0;
                k.scar = r.nextInt(2) == 0;
                k.cloth = hot ? pick(r, 0x8A6A4A, 0x6E5A46, 0x9A7A56) : nation == NORTH ? pick(r, 0x4A4038, 0x3E4A46, 0x5A4632) : pick(r, 0x4E4A36, 0x5A4632, 0x3E3A34);
                k.legs = hot ? 0x8C6E4C : 0x3E3A36;
                k.patches = duty == D_BANDIT;
                k.strap = true;
                int rag = hot ? pick(r, 0x96321E, 0x3A3430, 0x6E5A46) : pick(r, 0x3A3430, 0x4A2A2A, 0x2E3A2E);
                if (duty == D_HUNTER) {
                    // охотник за головами одет справнее: кожа, плащ, широкая шляпа
                    k.cloth = 0x4A3A2E;
                    k.cloak = 0x2E2A2A;
                    k.belt = Painter.GOLD;
                    hat(k, hot ? "keffiyeh" : nation == NORTH ? "fur_hat" : "hood", hot ? 0x3A3430 : nation == NORTH ? 0x4A3A2E : 0x2E2A2A, 0);
                } else if (garb == G_CHIEF) {
                    // атаман заметнее: меховой ворот или красный тюрбан, золотой пояс, шрам
                    k.scar = true;
                    k.belt = Painter.GOLD;
                    k.cloak = hot ? 0x7A2A2E : 0x3A2A2A;
                    k.fur = hot ? 0 : Painter.FUR;
                    hat(k, hot ? "turban" : nation == NORTH ? "fur_hat" : "hood", hot ? 0x96321E : nation == NORTH ? 0x2E2A2A : 0x7A2A2E, Painter.GOLD);
                } else {
                    hat(k, hot ? "keffiyeh" : "hood", rag, 0);
                    if (r.nextInt(3) > 0) {
                        k.hat2 = "mask";
                        k.hat2C = rag;
                    }
                }
            }
            case D_SIEGE -> {
                if (garb == G_CHIEF) {
                    k.cloak = crestA;
                    k.trim = Painter.GOLD;
                    k.scar = true;
                    if (!hot) hat(k, "helmet", Painter.IRON, crestA);
                } else if (garb == G_SAPPER) {
                    // сапёр: кожаный фартук и подшлемник, в копоти
                    k.mail = false;
                    k.cloth = 0x4A4038;
                    k.apron = 0x60402A;
                    k.soot = true;
                    hat(k, "coif", 0x5A4632, 0);
                } else if (garb == G_GUNNER) {
                    k.apron = 0x3A3A3E;
                    k.soot = true;
                    k.sleeve = 4;
                    if (!hot) hat(k, "helmet", Painter.shade(Painter.IRON, 0.8), 0);
                }
            }
            default -> { }
        }
        if (garb >= G_REBEL && garb < G_REBEL + 4) {
            switch (garb - G_REBEL) {
                case 0 -> {
                    // лига купцов: богатое платье, золото, меховая шапка
                    k.mail = false;
                    k.tabA = 0;
                    k.cloth = pick(r, 0x8A6A2E, 0x6E285A, 0x34549A);
                    k.trim = Painter.GOLD;
                    k.belt = Painter.GOLD;
                    k.cloak = crestA;
                    hat(k, hot ? "turban" : "fur_hat", hot ? crestA : 0x6A4A2A, Painter.GOLD);
                }
                case 1 -> {
                    // братство: чёрные капюшоны и закрытые лица
                    k.tabA = 0x1E1E22;
                    k.tabB = 0x3A3A40;
                    k.cross = false;
                    k.cloak = 0x1E1E22;
                    hat(k, "hood", 0x1E1E22, 0);
                    k.hat2 = "mask";
                    k.hat2C = 0x1E1E22;
                }
                case 2 -> {
                    // владетель: рыцари в его цветах с плащами
                    k.mail = true;
                    k.tabA = crestA;
                    k.tabB = Painter.GOLD;
                    k.cross = true;
                    k.cloak = crestA;
                    k.trim = Painter.GOLD;
                    if (!hot) hat(k, "helmet", Painter.IRON, crestA);
                }
                default -> {
                    // община: крестьяне с повязками своего цвета
                    k.mail = false;
                    k.tabA = 0;
                    k.cloth = hot ? 0xD8C8A0 : pick(r, 0x7A6E5A, 0x6E7E56, 0x8A6A4A);
                    k.patches = true;
                    k.belt = crestA;
                    hat(k, hot ? "keffiyeh" : r.nextBoolean() ? "straw" : "hood", hot ? 0xE6DCC4 : r.nextBoolean() ? 0xD8C078 : Painter.shade(crestA, 0.7), crestA);
                }
            }
        }
        k.bandage = wounded;
    }

    private static void hat(Look k, String kind, int c, int c2) {
        k.hat = kind;
        k.hatC = c;
        k.hatC2 = c2;
    }
}
