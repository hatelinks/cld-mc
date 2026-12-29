package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Random;

// Совет при короле-игроке (ответы 121, 123): войну объявляет голосование совета, мир идёт переговорами.
public final class Council {
    private Council() {}

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (!Cfg.COUNCIL.get() || role == null || !Crown.king(k, p.getUUID())) return;
        if (!Residents.RULER.equals(role) && !role.startsWith(Residents.ADVISOR)) return;
        if (!topic.startsWith("council")) {
            out.add("council");
            return;
        }
        War w = Sim.warOf(realm, k.id);
        if (w != null) {
            out.add(topic.equals("council_peace") && demand(k, w) > 0 ? "council_peace_pay" : "council_peace");
            return;
        }
        // имя державы едет в теме после двоеточия
        for (Kingdom o : realm.kingdoms) if (o.id != k.id && !o.gone && Sim.warOf(realm, o.id) == null) out.add("council_war_" + o.id + ":" + o.name);
    }

    // перевес с нашей стороны
    private static int score(Kingdom k, War w) { return w.a == k.id ? w.score : -w.score; }

    // сколько враг просит за мир, когда мы проигрываем
    private static int demand(Kingdom k, War w) {
        int s = score(k, w);
        return s <= -3 ? 100 + Math.abs(s) * 15 : 0;
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        long day = level.getDayTime() / 24000L;
        War w = Sim.warOf(realm, k.id);
        if (topic.equals("council")) {
            if (w != null) {
                Kingdom foe = realm.kingdom(w.a == k.id ? w.b : w.a);
                return tr("council.at_war", foe == null ? "?" : foe.name, score(k, w), Math.max(0, w.end - day));
            }
            MutableComponent text = tr("council.peace_time", k.treasury);
            for (Kingdom o : realm.kingdoms) if (o.id != k.id) text.append(" ").append(tr("council.rel", o.name, Sim.rel(k, o)));
            return text;
        }
        if (topic.startsWith("council_war_")) {
            if (w != null) return tr("council.busy");
            int cut = topic.indexOf(':');
            Kingdom foe;
            try {
                foe = realm.kingdom(Integer.parseInt(topic.substring(12, cut < 0 ? topic.length() : cut)));
            } catch (NumberFormatException e) {
                return null;
            }
            if (foe == null || foe.id == k.id || Sim.warOf(realm, foe.id) != null) return tr("council.busy");
            if (Pacts.peace(realm, k.id, foe.id)) return tr("pact.bound", foe.name);
            if (k.treasury < 120) return tr("council.no_money", k.treasury);
            // совет из пяти голосов: чем хуже отношения, тем больше за войну, раз в день по каждой державе
            Random rnd = new Random(k.seed * 31 + foe.id * 7 + day);
            int rel = Sim.rel(k, foe), yes = 0;
            for (int i = 0; i < 5; i++) if (rnd.nextInt(100) < 50 - rel) yes++;
            if (yes < 3) return tr("council.vote_no", yes, 5 - yes, foe.name);
            Sim.declare(level.getServer(), realm, day, k, foe);
            Sim.info(p);
            return tr("council.vote_yes", yes, 5 - yes, foe.name);
        }
        if (topic.equals("council_peace") || topic.equals("council_peace_pay")) {
            if (w == null) return tr("council.no_war");
            Kingdom foe = realm.kingdom(w.a == k.id ? w.b : w.a);
            if (foe == null) return tr("council.no_war");
            int s = score(k, w), ask = demand(k, w);
            if (ask > 0) {
                // проигрываем: мир только за дань
                if (topic.equals("council_peace")) return tr("council.peace_demand", foe.name, ask, k.treasury);
                if (k.treasury < ask) return tr("council.no_money", k.treasury);
                k.treasury -= ask;
                foe.treasury += ask;
                Sim.endWar(level.getServer(), realm, w, "peace_tribute", foe.name, k.name, ask);
                Sim.info(p);
                return tr("council.peace_paid", foe.name, ask);
            }
            if (s >= 6) {
                // побеждаем: враг платит сам
                int tribute = Math.max(0, Math.min(foe.treasury, 100 + s * 15));
                foe.treasury -= tribute;
                k.treasury += tribute;
                Sim.endWar(level.getServer(), realm, w, "peace_tribute", k.name, foe.name, tribute);
                Sim.info(p);
                return tr("council.peace_won", foe.name, tribute);
            }
            Sim.endWar(level.getServer(), realm, w, "peace_white", k.name, foe.name);
            Sim.info(p);
            return tr("council.peace_white", foe.name);
        }
        return null;
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
