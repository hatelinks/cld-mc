package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.server.MinecraftServer;

// Рост и упадок (ответы 105 и 106 анкеты механик): богатая держава раз в две недели расширяет одно поселение,
// у бедной через пять дней пустой казны улицы зарастают (city/Decay), пока казна не наполнится.
public final class Prosper {
    private Prosper() {}

    public static final int POOR = 40, RICH = 150, POOR_DAYS = 5, GROW_FROM = 500, GROW_COST = 150, GROW_EVERY = 15;

    static void day(MinecraftServer server, Realm realm, Kingdom k, long day) {
        String key = "poor|" + k.id;
        int poor = realm.flags.getOrDefault(key, 0);
        if (k.treasury < POOR) {
            poor++;
            realm.flags.put(key, poor);
            if (poor == POOR_DAYS) set(server, realm, k, day, true);
        } else if (k.treasury >= RICH && poor > 0) {
            realm.flags.remove(key);
            if (poor >= POOR_DAYS) set(server, realm, k, day, false);
            poor = 0;
        }
        if (poor > 0 || !Cfg.GROW.get() || k.treasury < GROW_FROM || Sim.warOf(realm, k.id) != null) return;
        String last = "grewk|" + k.id;
        if (!realm.flags.containsKey(last)) {
            // первый рост не в первый же день мира
            realm.flags.put(last, (int) day);
            return;
        }
        if (day - realm.flags.get(last) < GROW_EVERY) return;
        // богатая держава без короля-игрока сначала поднимает свои руины
        Site ruin = k.player == null && k.treasury >= Cfg.RUIN_COST.get() * 2 ? Empire.ruinOf(realm, k) : null;
        if (ruin != null && Cfg.RUIN_REBUILD.get() && CityBuilder.rebuild(realm, ruin).isEmpty()) {
            k.treasury -= Cfg.RUIN_COST.get();
            realm.flags.put(last, (int) day);
            realm.setDirty();
            Sim.news(server, realm, day, "ruin_town", ruin.name, k.name);
            return;
        }
        Site best = null;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.id == k.capital || s.type == SiteType.CAPITAL || s.type == SiteType.RUIN) continue;
            if (s.state != Site.BUILT || s.unrest >= 30 || s.grow >= Cfg.GROW_MAX.get()) continue;
            if (best == null || s.grow < best.grow) best = s;
        }
        if (best == null || !CityBuilder.grow(realm, best).isEmpty()) return;
        k.treasury -= GROW_COST;
        realm.flags.put(last, (int) day);
        realm.setDirty();
        Sim.news(server, realm, day, "grow_town", best.name, k.name);
    }

    // упадок или конец упадка во всех поселениях державы
    public static void set(MinecraftServer server, Realm realm, Kingdom k, long day, boolean on) {
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
            if (on) realm.flags.put("decay|" + s.id, 1);
            else realm.flags.remove("decay|" + s.id);
        }
        if (on) realm.flags.put("poor|" + k.id, Math.max(POOR_DAYS, realm.flags.getOrDefault("poor|" + k.id, 0)));
        else realm.flags.remove("poor|" + k.id);
        realm.setDirty();
        Sim.news(server, realm, day, on ? "decay" : "decay_end", k.name);
    }
}
