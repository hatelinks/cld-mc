package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityLife;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

// Двор короля (ответы 83, 84): советники говорят, что в державе плохо, дают поручения и по приказу улучшают поселение из казны.
public final class Court {
    private Court() {}

    private static String key(UUID p, Kingdom k) { return p + "|court" + k.id; }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (!Cfg.COURT.get() || role == null || !role.startsWith(Residents.ADVISOR) || !Crown.king(k, p.getUUID())) return;
        if (!topic.startsWith("court")) {
            out.add("court");
            return;
        }
        if (task(realm, p.getUUID(), k) == null) out.add("court_task");
        if (realm.flags.getOrDefault("famine" + k.id, 0) > 0) out.add("court_grain");
        out.add("court_build");
    }

    // поручение двора, которое король ещё не закрыл
    private static Quest task(Realm realm, UUID p, Kingdom k) {
        int id = realm.flags.getOrDefault(key(p, k), 0) - 1;
        if (id < 0) return null;
        for (Quest q : Quests.of(realm, p)) if (q.id == id) return q;
        return null;
    }

    // самое беспокойное поселение державы
    private static Site worst(Realm realm, Kingdom k) {
        Site worst = null;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
            if (worst == null || s.unrest > worst.unrest) worst = s;
        }
        return worst;
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        switch (topic) {
            case "court" -> {
                // совет по делу: что сейчас хуже всего
                Site w = worst(realm, k);
                War war = Sim.warOf(realm, k.id);
                MutableComponent text;
                if (realm.flags.getOrDefault("famine" + k.id, 0) > 0) text = tr("court.advice.famine", Cfg.GRAIN_COST.get());
                else if (w != null && w.unrest >= 50) text = tr("court.advice.unrest", w.name, w.unrest, k.tax);
                else if (war != null) text = tr("court.advice.war", k.treasury);
                else if (k.treasury < 100) text = tr("court.advice.poor", k.treasury);
                else if (k.tax > 15) text = tr("court.advice.tax", k.tax);
                else text = tr("court.advice.calm", k.treasury);
                Quest q = task(realm, p.getUUID(), k);
                if (q != null) text.append(" ").append(tr("court.task_open")).append(" ").append(Quests.describe(realm, q));
                return text;
            }
            case "court_task" -> {
                if (task(realm, p.getUUID(), k) != null) return tr("court.task_have");
                Site w = worst(realm, k);
                if (w == null) return tr("court.advice.calm", k.treasury);
                Quest q = Quests.debugLair(level, realm, p, w);
                realm.flags.put(key(p.getUUID(), k), q.id + 1);
                realm.setDirty();
                return tr("court.task", w.name).append(" ").append(Quests.describe(realm, q));
            }
            case "court_grain" -> {
                if (realm.flags.getOrDefault("famine" + k.id, 0) == 0) return tr("court.grain_none");
                int cost = Cfg.GRAIN_COST.get();
                if (k.treasury < cost) return tr("court.build_poor", cost, k.treasury);
                k.treasury -= cost;
                realm.flags.remove("famine" + k.id);
                for (Site s : realm.sites) if (s.kingdom == k.id) s.unrest = Math.max(0, s.unrest - 8);
                realm.setDirty();
                Sim.say(level.getServer(), realm, "famine_end", k.name);
                Sim.info(p);
                return tr("court.grain_done", cost);
            }
            case "court_build" -> {
                int cost = Cfg.COURT_BUILD.get();
                if (k.treasury < cost) return tr("court.build_poor", cost, k.treasury);
                if (site.state != Site.BUILT || !CityLife.upgradeNow(level, realm, site)) return tr("court.build_none", site.name);
                k.treasury -= cost;
                site.unrest = Math.max(0, site.unrest - 5);
                realm.setDirty();
                Sim.info(p);
                return tr("court.build_done", site.name, cost, k.treasury);
            }
            default -> {
                return null;
            }
        }
    }

    // король сам сделал дело двора: в том поселении спокойнее, казне прибыток
    public static void onDone(Realm realm, ServerPlayer p, Quest q) {
        for (Kingdom k : realm.kingdoms) {
            if (realm.flags.getOrDefault(key(p.getUUID(), k), 0) - 1 != q.id) continue;
            realm.flags.remove(key(p.getUUID(), k));
            Site s = realm.site(q.site);
            if (s != null) s.unrest = Math.max(0, s.unrest - 25);
            k.treasury += 30;
            realm.setDirty();
            p.sendSystemMessage(Component.translatable("cld_kingdoms.court.done", s == null ? "?" : s.name).withStyle(net.minecraft.ChatFormatting.GOLD));
        }
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
