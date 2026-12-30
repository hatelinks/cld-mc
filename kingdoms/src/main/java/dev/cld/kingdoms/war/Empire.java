package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

// Империя и королевская стройка (ответы 74 и 71 анкеты механик).
// Король-игрок собирает державы своего народа войной или присягой, провозглашает империю, потом так же весь мир.
// Стройка: король из казны велит поселению вырасти на ступень.
public final class Empire {
    private Empire() {}

    public static final int OATH = 300, TRIBUTE = 5, GROW = 200;

    private static String fkey(Kingdom o) { return "fealty|" + o.id; }

    // ступень: 0 королевство, 1 империя народа, 2 империя всего мира
    public static int stage(Realm realm, Kingdom k) { return realm.flags.getOrDefault("empire|" + k.id, 0); }

    static boolean sworn(Realm realm, Kingdom o, Kingdom to) { return realm.flags.getOrDefault(fkey(o), 0) == to.id + 1; }

    // присягнувшая держава и её сюзерен не воюют
    static boolean bound(Realm realm, int a, int b) {
        return realm.flags.getOrDefault("fealty|" + a, 0) == b + 1 || realm.flags.getOrDefault("fealty|" + b, 0) == a + 1;
    }

    // держава игрока-короля; если он король и здесь, то здешняя
    private static Kingdom mine(Realm realm, ServerPlayer p, Kingdom here) {
        if (here != null && !here.gone && Crown.king(here, p.getUUID())) return here;
        for (Kingdom k : realm.kingdoms) if (!k.gone && Crown.king(k, p.getUUID())) return k;
        return null;
    }

    private static boolean landless(Realm realm, Kingdom o) {
        for (Site s : realm.sites) if (s.kingdom == o.id && s.type != SiteType.RUIN) return false;
        return true;
    }

    // сколько держав собрано и сколько всего: {свой народ собрано, всего, мир собрано, всего}
    static int[] count(Realm realm, Kingdom k) {
        int[] n = new int[4];
        for (Kingdom o : realm.kingdoms) {
            if (o.gone || o.id == k.id || landless(realm, o)) continue;
            boolean in = sworn(realm, o, k);
            if (o.nation == k.nation) {
                n[1]++;
                if (in) n[0]++;
            }
            n[3]++;
            if (in) n[2]++;
        }
        return n;
    }

    static int income(Realm realm, Kingdom k, int income) { return income * stage(realm, k) / 10; }

    // для проверки: держава присягает без условий
    public static String force(Realm realm, ServerPlayer p, Kingdom o) {
        Kingdom me = null;
        // в проверках бот бывает королём нескольких держав: берём державу того же народа
        if (o != null) for (Kingdom k : realm.kingdoms) if (!k.gone && k.id != o.id && Crown.king(k, p.getUUID()) && (me == null || k.nation == o.nation)) me = k;
        if (me == null) return "not a king or own realm";
        realm.flags.put(fkey(o), me.id + 1);
        realm.setDirty();
        int[] n = count(realm, me);
        return o.name + " sworn to " + me.name + ", nation " + n[0] + "/" + n[1] + ", world " + n[2] + "/" + n[3];
    }

    static void clear(Realm realm, Kingdom k) {
        realm.flags.remove("empire|" + k.id);
        for (Kingdom o : realm.kingdoms) if (sworn(realm, o, k)) realm.flags.remove(fkey(o));
    }

    // раз в день: дань присягнувших, обиженный вассал уходит
    static void day(MinecraftServer server, Realm realm, Kingdom k, long day) {
        if (k.player == null) return;
        for (Kingdom o : realm.kingdoms) {
            if (o.gone || !sworn(realm, o, k)) continue;
            if (Sim.rel(o, k) < 0) {
                realm.flags.remove(fkey(o));
                Sim.news(server, realm, day, "fealty_end", o.name, k.name);
                continue;
            }
            int pay = Math.min(TRIBUTE, Math.max(0, o.treasury));
            o.treasury -= pay;
            k.treasury += pay;
        }
        // империя держится, пока державы при ней
        int st = stage(realm, k);
        int[] n = count(realm, k);
        if (st >= 2 && n[2] < n[3]) realm.flags.put("empire|" + k.id, st = 1);
        if (st >= 1 && n[0] < n[1]) {
            realm.flags.remove("empire|" + k.id);
            Sim.news(server, realm, day, "empire_end", k.name);
        }
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (role == null) return;
        Kingdom me = mine(realm, p, k);
        if (me == null) return;
        if (Residents.RULER.equals(role) && site.id == k.capital && k.id != me.id && k.player == null && !sworn(realm, k, me)) out.add("fealty");
        if (k.id != me.id) return;
        if (role.startsWith(Residents.ADVISOR) && site.id == k.capital) {
            out.add("empire");
            if (topic.startsWith("empire")) {
                int[] n = count(realm, k);
                int st = stage(realm, k);
                if ((st == 0 && n[1] > 0 && n[0] == n[1]) || (st == 1 && n[2] == n[3] && n[3] > n[1])) out.add("empire_go");
            }
        }
        // руины своей державы король велит отстроить у советника в столице
        if (role.startsWith(Residents.ADVISOR) && site.id == k.capital && ruinOf(realm, k) != null) out.add("king_ruin");
        // стройку король заказывает у правителя или старосты самого поселения
        if (Residents.RULER.equals(role) && site.id != k.capital && site.type != SiteType.RUIN) out.add("king_grow");
    }

    // руины державы, ближние к столице
    public static Site ruinOf(Realm realm, Kingdom k) {
        Site cap = realm.site(k.capital), best = null;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type != SiteType.RUIN) continue;
            if (best == null || (cap != null && s.dist(cap.x, cap.z) < best.dist(cap.x, cap.z))) best = s;
        }
        return best;
    }

    public static MutableComponent talk(String topic, MinecraftServer server, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        Kingdom me = mine(realm, p, k);
        if (me == null) return tr("court.not_king");
        long day = server.overworld().getDayTime() / 24000L;
        if (topic.equals("fealty")) {
            if (k.id == me.id || k.player != null) return tr("empire.no");
            if (k.nation != me.nation && stage(realm, me) < 1) return tr("empire.alien");
            if (!Pacts.peace(realm, k.id, me.id)) return tr("empire.no_pact");
            if (Sim.rel(k, me) < 50) return tr("empire.cold", Sim.rel(k, me));
            if (Sim.strength(realm, me) <= Sim.strength(realm, k)) return tr("empire.weak");
            if (me.treasury < OATH) return tr("court.build_poor", OATH, me.treasury);
            me.treasury -= OATH;
            k.treasury += OATH;
            realm.flags.put(fkey(k), me.id + 1);
            realm.setDirty();
            Sim.news(server, realm, day, "fealty", k.name, me.name);
            Sim.info(p);
            return tr("empire.sworn", k.name);
        }
        if (topic.equals("king_ruin")) {
            if (k.id != me.id) return tr("empire.no");
            Site ruin = ruinOf(realm, me);
            if (ruin == null) return tr("empire.ruin_none");
            int cost = Cfg.RUIN_COST.get();
            if (me.treasury < cost) return tr("court.build_poor", cost, me.treasury);
            if (!CityBuilder.rebuild(realm, ruin).isEmpty()) return tr("empire.grow_no", ruin.name);
            me.treasury -= cost;
            realm.setDirty();
            Sim.news(server, realm, day, "king_ruin", ruin.name, me.name);
            Sim.info(p);
            dev.cld.kingdoms.story.Story.deed(p, "rebuild");
            return tr("empire.ruin", ruin.name, cost);
        }
        if (topic.equals("king_grow")) {
            if (k.id != me.id) return tr("empire.no");
            int cost = GROW * (site.grow + 1);
            if (me.treasury < cost) return tr("court.build_poor", cost, me.treasury);
            String err = CityBuilder.grow(realm, site);
            if (!err.isEmpty()) return tr("empire.grow_no", site.name);
            me.treasury -= cost;
            site.unrest = Math.max(0, site.unrest - 10);
            realm.setDirty();
            Sim.news(server, realm, day, "king_grow", site.name, me.name);
            Sim.info(p);
            return tr("empire.grow", site.name, cost);
        }
        int[] n = count(realm, me);
        int st = stage(realm, me);
        if (topic.equals("empire_go")) {
            boolean one = st == 0 && n[1] > 0 && n[0] == n[1], two = st == 1 && n[2] == n[3] && n[3] > n[1];
            if (!one && !two) return tr("empire.early");
            realm.flags.put("empire|" + me.id, st + 1);
            for (Site s : realm.sites) if (s.kingdom == me.id) s.unrest = Math.max(0, s.unrest - 10);
            realm.addHonor(p.getUUID(), 5 * (st + 1));
            Guard.shift(realm, me, 10);
            realm.setDirty();
            Sim.news(server, realm, day, one ? "empire" : "empire_world", me.name, p.getGameProfile().getName());
            return tr(one ? "empire.done" : "empire.done_world", me.name);
        }
        return tr("empire.state." + st, n[0], n[1], n[2], n[3], OATH, TRIBUTE);
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
