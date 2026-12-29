package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;

// Ежедневный приём (ответ 67 анкеты механик): советник зачитывает королю-игроку прошения, решение меняет державу.
// В день audience_per_day прошений. У каждого дела два решения: казна, недовольство, отношения с соседом, честь.
public final class Audience {
    // по делу: {казна, недовольство всей державы, недовольство одного поселения, отношения с соседом, честь} для «да» и для «нет»
    private static final int[][][] CASES = {
            {{-40, 0, -10, 0, 1}, {0, 0, 6, 0, 0}},
            {{80, 4, 0, 0, -1}, {0, -1, 0, 0, 1}},
            {{-20, 0, -6, 0, 1}, {0, 0, 5, 0, -1}},
            {{20, 0, 0, 8, 0}, {0, 0, 0, -8, 0}},
            {{-50, -8, 0, 0, 0}, {0, 2, 0, 0, 0}},
            {{0, -2, 0, 0, 2}, {0, 3, 0, 0, -1}},
            {{-60, 0, -12, 0, 1}, {0, 0, 4, 0, 0}},
            {{50, 5, 0, 0, 0}, {-10, -3, 0, 0, 0}},
            {{-30, 0, 0, 10, 0}, {0, 0, 0, -5, 0}},
            {{30, 0, 8, 0, -2}, {0, 0, -4, 0, 1}}};

    private Audience() {}

    private static String key(Kingdom k, String what) { return "aud|" + k.id + "|" + what; }

    private static int left(Realm realm, Kingdom k) {
        if (realm.flags.getOrDefault(key(k, "day"), -1) != (int) realm.simDay) return Cfg.AUDIENCE.get();
        return Math.max(0, Cfg.AUDIENCE.get() - realm.flags.getOrDefault(key(k, "n"), 0));
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (Cfg.AUDIENCE.get() <= 0 || role == null || !role.startsWith(Residents.ADVISOR) || !Crown.king(k, p.getUUID())) return;
        if (!topic.startsWith("audience")) {
            out.add("audience");
            return;
        }
        if (realm.flags.containsKey(key(k, "case"))) {
            out.add("audience_yes");
            out.add("audience_no");
        } else if (left(realm, k) > 0) {
            out.add("audience");
        }
    }

    // поселение, о котором прошение: самое беспокойное, и сосед, от которого посол
    private static Site about(Realm realm, Kingdom k, Random rnd) {
        Site pick = null;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
            if (pick == null || s.unrest + rnd.nextInt(20) > pick.unrest + 10) pick = s;
        }
        return pick;
    }

    private static Kingdom neighbor(Realm realm, Kingdom k, Random rnd) {
        Kingdom pick = null;
        int n = 0;
        for (Kingdom o : realm.kingdoms) if (o.id != k.id && !o.gone && rnd.nextInt(++n) == 0) pick = o;
        return pick;
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        boolean open = realm.flags.containsKey(key(k, "case"));
        if (topic.equals("audience")) {
            if (!open) {
                if (left(realm, k) <= 0) return tr("audience.none");
                Random rnd = new Random(k.seed + realm.simDay * 131L + left(realm, k));
                Site s = about(realm, k, rnd);
                Kingdom o = neighbor(realm, k, rnd);
                realm.flags.put(key(k, "case"), rnd.nextInt(CASES.length));
                realm.flags.put(key(k, "site"), s == null ? -1 : s.id);
                realm.flags.put(key(k, "foe"), o == null ? -1 : o.id);
                realm.setDirty();
            }
            Site s = realm.site(realm.flags.getOrDefault(key(k, "site"), -1));
            Kingdom o = realm.kingdom(realm.flags.getOrDefault(key(k, "foe"), -1));
            return tr("audience.case." + realm.flags.get(key(k, "case")), s == null ? "?" : s.name, o == null ? "?" : o.name);
        }
        if (!open) return tr("audience.none");
        boolean yes = topic.equals("audience_yes");
        int c = realm.flags.remove(key(k, "case"));
        int[] e = CASES[Math.floorMod(c, CASES.length)][yes ? 0 : 1];
        Site s = realm.site(realm.flags.getOrDefault(key(k, "site"), -1));
        Kingdom o = realm.kingdom(realm.flags.getOrDefault(key(k, "foe"), -1));
        // на траты нужна казна: пустая казна решает за короля
        if (e[0] < 0 && k.treasury < -e[0]) {
            realm.flags.put(key(k, "case"), c);
            return tr("court.build_poor", -e[0], k.treasury);
        }
        k.treasury += e[0];
        if (e[1] != 0) for (Site t : realm.sites) if (t.kingdom == k.id) t.unrest = Math.max(0, Math.min(100, t.unrest + e[1]));
        if (e[2] != 0 && s != null) s.unrest = Math.max(0, Math.min(100, s.unrest + e[2]));
        if (e[3] != 0 && o != null) Sim.shiftRel(k, o, e[3]);
        if (e[4] != 0) realm.addHonor(p.getUUID(), e[4]);
        if (realm.flags.getOrDefault(key(k, "day"), -1) != (int) realm.simDay) {
            realm.flags.put(key(k, "day"), (int) realm.simDay);
            realm.flags.put(key(k, "n"), 0);
        }
        realm.flags.merge(key(k, "n"), 1, Integer::sum);
        realm.setDirty();
        Sim.info(p);
        MutableComponent text = tr("audience.done." + c + (yes ? ".yes" : ".no"), s == null ? "?" : s.name, o == null ? "?" : o.name);
        text.append(" ").append(tr("audience.effect", e[0], e[1] + e[2], e[3], e[4]));
        text.append(" ").append(tr(left(realm, k) > 0 ? "audience.more" : "audience.end"));
        return text;
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
