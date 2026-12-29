package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Случайные войны (анкета 10_voiny): шанс раз в неделю складывается из обстоятельств пары держав.
// Сначала пограничный конфликт на день-два, война только если его не уладили.
public final class Tension {
    private static final Random RND = new Random();
    // причины случайной войны, номера идут после причин обычной
    public static final int GRAIN = 10, HONOR = 11, LAND = 12, ENVY = 13, WEAK = 14, PRIDE = 15;
    // год из 96 дней, последняя четверть зима
    public static final int YEAR = 96;

    public record Part(String key, int pct) {}

    private Tension() {}

    private static String key(String what, int a, int b) { return what + "|" + Math.min(a, b) + "|" + Math.max(a, b); }

    public static boolean winter(long day) { return Math.floorMod(day, YEAR) >= YEAR * 3 / 4; }

    // нрав правителя: 0 воинственный, 1 мирный, остальное обычный; меняется с поколением
    public static int temper(Kingdom k) { return (int) Math.floorMod((k.seed ^ 0x7E3A) + k.gen * 7L, 5L); }

    // очки происшествий между державами: стычки, убитые купцы, подстрекательство
    public static int incidents(Realm realm, int a, int b) { return realm.flags.getOrDefault(key("inc", a, b), 0); }

    public static void incident(Realm realm, int a, int b, int points) {
        if (a == b || a < 0 || b < 0) return;
        int v = Math.max(0, Math.min(40, incidents(realm, a, b) + points));
        if (v == 0) realm.flags.remove(key("inc", a, b));
        else realm.flags.put(key("inc", a, b), v);
        realm.setDirty();
    }

    // расстояние между ближайшими поселениями двух держав
    private static double gap(Realm realm, Kingdom a, Kingdom b) {
        double best = Double.MAX_VALUE;
        for (Site s : realm.sites) {
            if (s.kingdom != a.id || s.type == SiteType.RUIN) continue;
            for (Site o : realm.sites) if (o.kingdom == b.id && o.type != SiteType.RUIN) best = Math.min(best, s.dist(o.x, o.z));
        }
        return best;
    }

    private static boolean foes(Realm realm, Kingdom a, Kingdom c) { return Sim.atWar(realm, a.id, c.id) || Sim.rel(a, c) < -50; }

    // обстоятельства, из которых складывается шанс, что a пойдёт на b
    public static List<Part> parts(Realm realm, Kingdom a, Kingdom b, long day) {
        List<Part> out = new ArrayList<>();
        double gap = gap(realm, a, b);
        if (gap > Cfg.WAR_BORDER.get()) return out;
        out.add(new Part("base", 2));
        out.add(new Part("border", 4));
        if (a.nation != b.nation) out.add(new Part("nation", 2));
        int sa = Sim.strength(realm, a), sb = Sim.strength(realm, b);
        if (sa * 2 >= sb * 3) out.add(new Part("strong", 3));
        if (realm.flags.getOrDefault("famine" + a.id, 0) > 0) out.add(new Part("famine", 3));
        if (b.treasury > 900) out.add(new Part("rich", 2));
        int temper = temper(a);
        if (temper == 0) out.add(new Part("warlike", 5));
        if (temper == 1) out.add(new Part("peaceful", -4));
        if (b.gen > 0 && day - b.crowned >= 0 && day - b.crowned < 20) out.add(new Part("heir", 3));
        int grudge = realm.flags.getOrDefault(key("grudge", a.id, b.id), 0);
        if (grudge > 0) out.add(new Part("grudge", 2 * grudge));
        if (gap < Cfg.WAR_BORDER.get() * 0.4) out.add(new Part("land", gap < Cfg.WAR_BORDER.get() * 0.25 ? 3 : 2));
        int inc = incidents(realm, a.id, b.id);
        if (inc > 0) out.add(new Part("incident", (inc + 1) / 2));
        if (Pacts.has(realm, a.id, b.id, Pacts.TRADE)) out.add(new Part("trade", -3));
        if (realm.flags.getOrDefault(key("wed_broken", a.id, b.id), 0) > day) out.add(new Part("divorce", 4));
        for (Kingdom c : realm.kingdoms) {
            if (c == a || c == b || c.gone || !foes(realm, a, c) || !foes(realm, b, c)) continue;
            out.add(new Part("common_foe", -3));
            break;
        }
        if (winter(day)) out.add(new Part("winter", -3));
        if (realm.flags.getOrDefault("tired|" + a.id, 0) > day || realm.flags.getOrDefault("tired|" + b.id, 0) > day) out.add(new Part("tired", -5));
        return out;
    }

    public static int chance(List<Part> parts) {
        int sum = 0;
        for (Part p : parts) sum += p.pct;
        return Math.max(0, Math.min(60, sum * Cfg.WAR_RANDOM.get() / 100));
    }

    // шкала напряжения пары для журнала, 0-100
    public static int level(Realm realm, Kingdom a, Kingdom b, long day) {
        if (Sim.atWar(realm, a.id, b.id)) return 100;
        if (realm.flags.containsKey(key("clash", a.id, b.id))) return 90;
        if (Pacts.peace(realm, a.id, b.id)) return 0;
        int c = Math.max(chance(parts(realm, a, b, day)), chance(parts(realm, b, a, day)));
        return Math.min(85, c * 4);
    }

    // самое весомое обстоятельство решает, из-за чего война
    private static int cause(List<Part> parts) {
        Part top = null;
        for (Part p : parts) {
            if (p.key.equals("base") || p.key.equals("border") || p.pct <= 0) continue;
            if (top == null || p.pct > top.pct || (p.pct == top.pct && RND.nextBoolean())) top = p;
        }
        if (top == null) return LAND;
        return switch (top.key) {
            case "famine" -> GRAIN;
            case "rich" -> ENVY;
            case "strong", "heir" -> WEAK;
            case "warlike" -> PRIDE;
            case "grudge", "incident", "divorce", "nation" -> HONOR;
            default -> LAND;
        };
    }

    static void day(MinecraftServer server, Realm realm, long day) {
        if (Cfg.WAR_RANDOM.get() <= 0) return;
        for (Kingdom a : realm.kingdoms) {
            for (Kingdom b : realm.kingdoms) {
                if (b.id <= a.id || a.gone || b.gone) continue;
                String ck = key("clash", a.id, b.id);
                int inc = incidents(realm, a.id, b.id);
                // происшествия забываются по очку в день
                if (inc > 0) incident(realm, a.id, b.id, -1);
                if (Sim.atWar(realm, a.id, b.id)) continue;
                Integer due = realm.flags.get(ck);
                if (due != null) {
                    if (day >= due) resolve(server, realm, day, a, b);
                    continue;
                }
                boolean free = Sim.warOf(realm, a.id) == null && Sim.warOf(realm, b.id) == null && !Pacts.peace(realm, a.id, b.id)
                        && realm.flags.getOrDefault(key("calm", a.id, b.id), 0) <= day;
                if (!free) continue;
                List<Part> ab = parts(realm, a, b, day), ba = parts(realm, b, a, day);
                if (ab.isEmpty()) continue;
                // стычки дозоров на границе (ответ 16)
                if (RND.nextInt(100) < 3) incident(realm, a.id, b.id, 6);
                if (Math.floorMod(day + a.id * 3L + b.id * 5L, 7L) != 0) continue;
                boolean first = chance(ab) >= chance(ba);
                Kingdom who = first ? a : b, whom = first ? b : a;
                // держава игрока сама случайных войн не начинает, но напасть на неё могут (ответ 29)
                if (who.player != null) {
                    who = first ? b : a;
                    whom = first ? a : b;
                    if (who.player != null) continue;
                }
                List<Part> parts = who == a ? ab : ba;
                int chance = chance(parts);
                if (RND.nextInt(100) >= chance) continue;
                start(server, realm, day, who, whom, cause(parts));
            }
        }
    }

    // пограничный конфликт: гонцы, сбор войска, купцы уезжают (ответы 6 и 33)
    public static void start(MinecraftServer server, Realm realm, long day, Kingdom who, Kingdom whom, int cause) {
        realm.flags.put(key("clash", who.id, whom.id), (int) day + 1 + RND.nextInt(2));
        realm.flags.put(key("clash_c", who.id, whom.id), cause);
        realm.flags.put(key("clash_w", who.id, whom.id), who.id);
        realm.setDirty();
        Sim.news(server, realm, day, "clash", who.name, whom.name, Component.translatable("cld_kingdoms.war.cause." + cause));
        bell(server);
        KingdomsMod.LOG.info("Пограничный конфликт: {} против {}, причина {}", who.name, whom.name, cause);
    }

    public static boolean clash(Realm realm, int a, int b) { return realm.flags.containsKey(key("clash", a, b)); }

    // уладить конфликт без войны: сами державы или посредник
    public static void settle(MinecraftServer server, Realm realm, long day, Kingdom a, Kingdom b) {
        realm.flags.remove(key("clash", a.id, b.id));
        realm.flags.remove(key("clash_c", a.id, b.id));
        realm.flags.remove(key("clash_w", a.id, b.id));
        realm.flags.put(key("calm", a.id, b.id), (int) day + 10);
        incident(realm, a.id, b.id, -10);
        realm.setDirty();
        Sim.news(server, realm, day, "clash_settled", a.name, b.name);
    }

    private static void resolve(MinecraftServer server, Realm realm, long day, Kingdom a, Kingdom b) {
        int cause = realm.flags.getOrDefault(key("clash_c", a.id, b.id), LAND);
        Kingdom who = realm.flags.getOrDefault(key("clash_w", a.id, b.id), a.id) == a.id ? a : b, whom = who == a ? b : a;
        boolean busy = Sim.warOf(realm, a.id) != null || Sim.warOf(realm, b.id) != null || Pacts.peace(realm, a.id, b.id);
        // чем больше происшествий, тем труднее уладить
        if (busy || RND.nextInt(100) < Math.max(15, 45 - incidents(realm, a.id, b.id))) {
            settle(server, realm, day, a, b);
            return;
        }
        realm.flags.remove(key("clash", a.id, b.id));
        realm.flags.remove(key("clash_c", a.id, b.id));
        realm.flags.remove(key("clash_w", a.id, b.id));
        // цель по причине (ответ 31): земля и слабость за поселение, остальное за дань
        boolean capture = cause == LAND || cause == WEAK || (cause == PRIDE && RND.nextBoolean());
        Sim.declare(server, realm, day, who, whom, cause, capture ? War.CAPTURE : War.TRIBUTE, 3 + RND.nextInt(5));
        bell(server);
    }

    // война кончилась: перерыв, усталость и память об обиде (ответы 4, 14, 23)
    static void onPeace(Realm realm, War w, long day) {
        realm.flags.put(key("calm", w.a, w.b), (int) day + 10);
        realm.flags.put("tired|" + w.a, (int) day + 30);
        realm.flags.put("tired|" + w.b, (int) day + 30);
        realm.flags.put(key("grudge", w.a, w.b), Math.min(3, realm.flags.getOrDefault(key("grudge", w.a, w.b), 0) + 1));
        realm.flags.remove(key("inc", w.a, w.b));
        realm.setDirty();
    }

    // разрыв брака домов ещё долго помнят (ответ 20)
    static void onDivorce(Realm realm, int a, int b, long day) { realm.flags.put(key("wed_broken", a, b), (int) day + 40); }

    // союзники решают, идти ли на чужую войну (ответ 34)
    static void allies(MinecraftServer server, Realm realm, long day, War w) {
        if (!Cfg.PACTS.get()) return;
        for (int side = 0; side < 2; side++) {
            int mine = side == 0 ? w.a : w.b, foe = side == 0 ? w.b : w.a;
            Kingdom k = realm.kingdom(mine);
            for (Kingdom o : realm.kingdoms) {
                if (k == null || o.id == mine || o.id == foe || o.gone || !Pacts.peace(realm, mine, o.id) || Pacts.peace(realm, foe, o.id)) continue;
                boolean refuse = RND.nextInt(4) == 0;
                if (refuse) realm.flags.put("ally_no|" + o.id + "|" + mine, (int) w.end + 1);
                Sim.news(server, realm, day, refuse ? "ally_refuse" : "ally_join", o.name, k.name);
            }
        }
    }

    static boolean refused(Realm realm, int ally, int side, long day) { return realm.flags.getOrDefault("ally_no|" + ally + "|" + side, 0) > day; }

    // колокол всем, кто в игре (ответ 35)
    private static void bell(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) p.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 1.0f, 0.8f);
    }

    // слух о соседях для разговора о вестях: причина верная три раза из четырёх (ответы 5 и 30)
    public static MutableComponent rumor(Realm realm, Site site, long day) {
        Kingdom k = realm.kingdom(site.kingdom);
        if (k == null || Cfg.WAR_RANDOM.get() <= 0) return null;
        Kingdom worst = null;
        int top = 0;
        for (Kingdom o : realm.kingdoms) {
            if (o == k || o.gone) continue;
            int lv = level(realm, k, o, day);
            if (lv > top) {
                top = lv;
                worst = o;
            }
        }
        if (worst == null || top < 25) return null;
        List<Part> parts = parts(realm, k, worst, day);
        List<Part> other = parts(realm, worst, k, day);
        if (chance(other) > chance(parts)) parts = other;
        List<Part> up = new ArrayList<>();
        for (Part p : parts) if (p.pct > 0 && !p.key.equals("base")) up.add(p);
        if (up.isEmpty()) return null;
        Part best = up.get(0);
        for (Part p : up) if (p.pct > best.pct) best = p;
        Random r = new Random(day / 3 * 31 + site.id);
        String[] all = {"border", "nation", "strong", "famine", "rich", "warlike", "heir", "grudge", "land", "incident"};
        String why = r.nextInt(4) == 0 ? all[r.nextInt(all.length)] : best.key;
        return Component.translatable(top >= 60 ? "cld_kingdoms.tension.rumor_high" : "cld_kingdoms.tension.rumor", worst.name, Component.translatable("cld_kingdoms.tension.part." + why));
    }

    // самый неспокойный сосед державы
    private static Kingdom tensest(Realm realm, Kingdom k, long day) {
        Kingdom worst = null;
        int top = -1;
        for (Kingdom o : realm.kingdoms) {
            if (o == k || o.gone || Sim.atWar(realm, k.id, o.id) || parts(realm, k, o, day).isEmpty()) continue;
            int lv = level(realm, k, o, day);
            if (lv > top) {
                top = lv;
                worst = o;
            }
        }
        return worst;
    }

    // роль игрока (ответы 24-28): посредник у советника и капитана, наём у капитана воюющей державы, подмётное письмо у ночного скупщика
    public static void topics(List<String> out, net.minecraft.server.level.ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, com.minecolonies.api.colony.ICitizenData data, String topic) {
        if (Cfg.WAR_RANDOM.get() <= 0 || k == null || k.gone) return;
        long day = realm.simDay;
        boolean high = role != null && (role.startsWith(dev.cld.kingdoms.city.Residents.ADVISOR) || dev.cld.kingdoms.city.Residents.CAPTAIN.equals(role));
        if (high) for (Kingdom o : realm.kingdoms) if (o != k && !o.gone && clash(realm, k.id, o.id)) out.add("tens_calm_" + o.id + ":" + o.name);
        War w = Sim.warOf(realm, k.id);
        if (dev.cld.kingdoms.city.Residents.CAPTAIN.equals(role) && w != null && !Crown.king(k, p.getUUID()) && !realm.flags.containsKey(hired(w, k, p))) out.add("tens_hire");
        if (data != null && level.isNight() && dev.cld.kingdoms.talk.Favor.fence(site, data, level.getDayTime() / 24000L)) {
            Kingdom o = tensest(realm, k, day);
            if (o != null) out.add("tens_stir_" + o.id + ":" + o.name);
        }
    }

    private static String hired(War w, Kingdom k, ServerPlayer p) { return "hired|" + w.start + "|" + k.id + "|" + p.getUUID().hashCode(); }

    private static Kingdom other(Realm realm, String topic) {
        int cut = topic.indexOf(':'), from = topic.lastIndexOf('_', cut < 0 ? topic.length() : cut);
        try {
            return realm.kingdom(Integer.parseInt(topic.substring(from + 1, cut < 0 ? topic.length() : cut)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static MutableComponent talk(String topic, net.minecraft.server.level.ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        long day = realm.simDay;
        if (topic.equals("tens_hire")) {
            War w = Sim.warOf(realm, k.id);
            if (w == null) return tr("tens.hire_none");
            if (realm.flags.containsKey(hired(w, k, p))) return tr("tens.hire_once");
            Kingdom foe = realm.kingdom(w.a == k.id ? w.b : w.a);
            realm.flags.put(hired(w, k, p), 1);
            Sim.boost(realm, k.id, 6);
            net.minecraft.world.item.ItemStack pay = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, Cfg.WAR_HIRE.get());
            if (!p.getInventory().add(pay)) p.drop(pay, false);
            // враг запомнит, под чьим знаменем шёл наёмник
            if (foe != null) for (Site s : realm.sites) if (s.kingdom == foe.id && s.type != SiteType.RUIN) realm.addRep(p.getUUID(), s.id, -5);
            realm.setDirty();
            return tr("tens.hire_done", Cfg.WAR_HIRE.get(), foe == null ? "?" : foe.name);
        }
        Kingdom o = other(realm, topic);
        if (o == null || o == k || o.gone) return null;
        if (topic.startsWith("tens_calm_")) {
            if (!clash(realm, k.id, o.id)) return tr("tens.calm_none", o.name);
            // кого уважают обе стороны, того слушают даром (ответ 24), остальным нужен дар
            boolean trusted = realm.kingdomRep(p.getUUID(), k.id) >= 30 && realm.kingdomRep(p.getUUID(), o.id) >= 30;
            int cost = Cfg.WAR_CALM.get();
            if (!trusted) {
                if (dev.cld.kingdoms.law.Law.emeralds(p) < cost) return tr("tens.calm_poor", cost, o.name);
                dev.cld.kingdoms.law.Law.take(p, cost);
            }
            settle(level.getServer(), realm, day, k, o);
            realm.addHonor(p.getUUID(), 10);
            return tr(trusted ? "tens.calm_trust" : "tens.calm_done", o.name, cost);
        }
        if (topic.startsWith("tens_stir_")) {
            int cost = Cfg.WAR_STIR.get();
            if (dev.cld.kingdoms.law.Law.emeralds(p) < cost) return tr("tens.stir_poor", cost);
            dev.cld.kingdoms.law.Law.take(p, cost);
            incident(realm, k.id, o.id, 20);
            realm.addHonor(p.getUUID(), -10);
            if (RND.nextInt(100) >= 30) return tr("tens.stir_done", o.name);
            // поймали: обе державы в обиде, за голову награда (ответ 26)
            for (Site s : realm.sites) if ((s.kingdom == k.id || s.kingdom == o.id) && s.type != SiteType.RUIN) realm.addRep(p.getUUID(), s.id, -15);
            dev.cld.kingdoms.law.Law.fine(p, realm, site, 60, "incite");
            realm.setDirty();
            return tr("tens.stir_caught", o.name);
        }
        return null;
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }

    // караван убит на чужой земле (ответ 17): держава каравана винит хозяев земли
    public static void caravanKilled(Realm realm, Site home, double x, double z) {
        if (Cfg.WAR_RANDOM.get() <= 0 || home == null) return;
        Site near = null;
        for (Site s : realm.sites) {
            if (s.type == SiteType.RUIN || s.kingdom < 0) continue;
            if (near == null || s.dist(x, z) < near.dist(x, z)) near = s;
        }
        if (near == null || near.kingdom == home.kingdom || near.dist(x, z) > 1500) return;
        incident(realm, home.kingdom, near.kingdom, 15);
    }

    // строка шкалы для экрана державы
    public static String bar(int level) {
        int n = Math.round(level / 10f);
        return "|".repeat(n) + ".".repeat(10 - n);
    }
}
