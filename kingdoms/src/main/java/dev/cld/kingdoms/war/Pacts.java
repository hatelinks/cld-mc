package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Договоры держав (ответ 59 анкеты механик): союз, торговый договор и брак династий.
// Король-игрок шлёт посла через своего советника, державы NPC заключают договоры между собой сами.
// Союз и брак запрещают войну между сторонами и дают подмогу в чужой войне, торговля прибавляет казне каждый день.
public final class Pacts {
    public static final String ALLY = "ally", TRADE = "trade", WED = "wed";
    private static final String[] KINDS = {ALLY, TRADE, WED};
    private static final Random RND = new Random();

    private Pacts() {}

    private static String key(int a, int b, String kind) { return "pact|" + Math.min(a, b) + "|" + Math.max(a, b) + "|" + kind; }

    public static boolean has(Realm realm, int a, int b, String kind) { return realm.flags.containsKey(key(a, b, kind)); }

    // союз или брак: воевать друг с другом нельзя
    public static boolean peace(Realm realm, int a, int b) { return Empire.bound(realm, a, b) || (Cfg.PACTS.get() && (has(realm, a, b, ALLY) || has(realm, a, b, WED))); }

    private static int need(String kind) { return kind.equals(ALLY) ? 30 : kind.equals(WED) ? 40 : 0; }

    private static int cost(String kind) { return kind.equals(ALLY) ? Cfg.PACT_ALLY.get() : kind.equals(WED) ? Cfg.PACT_WED.get() : Cfg.PACT_TRADE.get(); }

    private static int days(String kind) { return kind.equals(TRADE) ? 30 : 40; }

    private static void sign(MinecraftServer server, Realm realm, long day, Kingdom a, Kingdom b, String kind) {
        // брак держится, пока живы оба правителя: его снимает смена правителя
        realm.flags.put(key(a.id, b.id, kind), kind.equals(WED) ? Integer.MAX_VALUE : (int) day + days(kind));
        Sim.shiftRel(a, b, kind.equals(TRADE) ? 3 : 8);
        realm.setDirty();
        Sim.news(server, realm, day, "pact_" + kind, a.name, b.name);
    }

    // подмога союзников державе a в войне против b
    public static int support(Realm realm, Kingdom a, Kingdom b, java.util.function.ToIntFunction<Kingdom> strength) {
        if (!Cfg.PACTS.get()) return 0;
        int s = 0;
        for (Kingdom o : realm.kingdoms) {
            if (o.id == a.id || o.id == b.id || o.gone || !peace(realm, a.id, o.id) || peace(realm, b.id, o.id) || Tension.refused(realm, o.id, a.id, realm.simDay)) continue;
            s += strength.applyAsInt(o) / 3;
        }
        return s;
    }

    // доход казны от торговых договоров за день
    public static int income(Realm realm, Kingdom k) {
        if (!Cfg.PACTS.get()) return 0;
        int n = 0;
        for (Kingdom o : realm.kingdoms) if (o.id != k.id && !o.gone && has(realm, k.id, o.id, TRADE)) n++;
        return n * Cfg.PACT_INCOME.get();
    }

    // раз в игровой день: сроки, держава распалась, договоры между державами NPC
    static void day(MinecraftServer server, Realm realm, long day) {
        if (!Cfg.PACTS.get()) return;
        for (String key : new ArrayList<>(realm.flags.keySet())) {
            if (!key.startsWith("pact|")) continue;
            String[] p = key.split("\\|");
            Kingdom a = realm.kingdom(Integer.parseInt(p[1])), b = realm.kingdom(Integer.parseInt(p[2]));
            boolean dead = a == null || b == null || a.gone || b.gone;
            if (!dead && realm.flags.get(key) > day) continue;
            realm.flags.remove(key);
            if (!dead) Sim.news(server, realm, day, "pact_end_" + p[3], a.name, b.name);
        }
        for (Kingdom a : realm.kingdoms) {
            for (Kingdom b : realm.kingdoms) {
                if (b.id <= a.id || a.gone || b.gone || a.player != null || b.player != null || Sim.atWar(realm, a.id, b.id)) continue;
                int rel = Sim.rel(a, b);
                // у державы NPC не больше одного союза и одного брака разом, иначе весь мир быстро дружит и войны кончаются
                if (rel >= 45 && count(realm, a, ALLY) + count(realm, b, ALLY) == 0 && RND.nextInt(100) < 3) sign(server, realm, day, a, b, ALLY);
                else if (rel >= 15 && !has(realm, a.id, b.id, TRADE) && count(realm, a, TRADE) < 2 && count(realm, b, TRADE) < 2 && RND.nextInt(100) < 4) sign(server, realm, day, a, b, TRADE);
                else if (rel >= 60 && count(realm, a, WED) + count(realm, b, WED) == 0 && a.nation == b.nation && Cfg.DYNASTY.get() && RND.nextInt(100) < 1) sign(server, realm, day, a, b, WED);
            }
        }
    }

    private static int count(Realm realm, Kingdom k, String kind) {
        int n = 0;
        for (Kingdom o : realm.kingdoms) if (o.id != k.id && has(realm, k.id, o.id, kind)) n++;
        return n;
    }

    // правитель сменился: браки его дома кончились
    static void onSuccession(MinecraftServer server, Realm realm, Kingdom k, long day) {
        for (Kingdom o : realm.kingdoms) {
            if (o.id == k.id || realm.flags.remove(key(k.id, o.id, WED)) == null) continue;
            Tension.onDivorce(realm, k.id, o.id, day);
            Sim.news(server, realm, day, "pact_end_wed", k.name, o.name);
        }
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (!Cfg.PACTS.get() || role == null || !role.startsWith(Residents.ADVISOR) || !Crown.king(k, p.getUUID())) return;
        if (!topic.startsWith("pact")) {
            out.add("pact");
            return;
        }
        if (topic.equals("pact")) {
            for (Kingdom o : realm.kingdoms) if (o.id != k.id && !o.gone) out.add("pact_with_" + o.id + ":" + o.name);
            return;
        }
        Kingdom o = other(realm, topic);
        if (o == null || o.id == k.id) return;
        for (String kind : KINDS) if (!has(realm, k.id, o.id, kind)) out.add("pact_" + kind + "_" + o.id + ":" + o.name);
        out.add("pact");
    }

    private static Kingdom other(Realm realm, String topic) {
        int cut = topic.indexOf(':'), from = topic.lastIndexOf('_', cut < 0 ? topic.length() : cut);
        try {
            return realm.kingdom(Integer.parseInt(topic.substring(from + 1, cut < 0 ? topic.length() : cut)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (!Crown.king(k, p.getUUID())) return tr("court.not_king");
        long day = level.getDayTime() / 24000L;
        if (topic.equals("pact")) {
            MutableComponent text = tr("pact.intro");
            for (Kingdom o : realm.kingdoms) {
                if (o.id == k.id || o.gone) continue;
                for (String kind : KINDS) if (has(realm, k.id, o.id, kind)) text.append(" ").append(tr("pact.have_" + kind, o.name));
            }
            return text;
        }
        Kingdom o = other(realm, topic);
        if (o == null || o.id == k.id || o.gone) return null;
        if (topic.startsWith("pact_with_")) return tr("pact.with", o.name, Sim.rel(k, o), need(TRADE), cost(TRADE), need(ALLY), cost(ALLY), need(WED), cost(WED));
        String kind = topic.startsWith("pact_ally_") ? ALLY : topic.startsWith("pact_trade_") ? TRADE : topic.startsWith("pact_wed_") ? WED : null;
        if (kind == null) return null;
        if (has(realm, k.id, o.id, kind)) return tr("pact.already", o.name);
        if (Sim.atWar(realm, k.id, o.id)) return tr("pact.at_war", o.name);
        if (Sim.rel(k, o) < need(kind)) return tr("pact.cold", o.name, Sim.rel(k, o), need(kind));
        if (k.treasury < cost(kind)) return tr("court.build_poor", cost(kind), k.treasury);
        if (kind.equals(WED) && o.player != null) return tr("pact.cold", o.name, Sim.rel(k, o), need(kind));
        k.treasury -= cost(kind);
        sign(level.getServer(), realm, day, k, o, kind);
        Sim.info(p);
        return tr("pact.done_" + kind, o.name, cost(kind));
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
