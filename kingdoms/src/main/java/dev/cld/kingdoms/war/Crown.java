package dev.cld.kingdoms.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

// Корона путём службы (ответы 30, 37, 40, 41, 43, 76, 80, 85): совет голосует, прежний правитель уходит миром,
// король ставит налог и законы, может отречься, а бунт в столице лишает короны.
public final class Crown {
    private Crown() {}

    // законы короля: призыв, вольная торговля, праздники веры
    public static final int DRAFT = 1, TRADE = 2, FAITH = 4;
    // указы (ответ 69): комендантский час, запрет оружия горожанам, твёрдые цены
    public static final int CURFEW = 8, ARMS = 16, PRICES = 32;

    public static boolean law(Realm realm, Site site, int bit) {
        Kingdom k = site == null ? null : realm.kingdom(site.kingdom);
        return k != null && k.player != null && (k.laws & bit) != 0;
    }

    // указы короля отдельной темой: в общем списке законов им тесно
    public static MutableComponent edicts(Realm realm, ServerPlayer p, Kingdom k, String topic, List<String> topics) {
        if (!king(k, p.getUUID())) return Component.translatable("cld_kingdoms.crown.not_king");
        switch (topic) {
            case "king_law_curfew" -> k.laws ^= CURFEW;
            case "king_law_arms" -> k.laws ^= ARMS;
            case "king_law_prices" -> k.laws ^= PRICES;
            default -> { }
        }
        realm.setDirty();
        Sim.info(p);
        topics.add("king_law_curfew");
        topics.add("king_law_arms");
        topics.add("king_law_prices");
        topics.add("king");
        return Component.translatable("cld_kingdoms.crown.edicts",
                Component.translatable((k.laws & CURFEW) != 0 ? "cld_kingdoms.law.on" : "cld_kingdoms.law.off"),
                Component.translatable((k.laws & ARMS) != 0 ? "cld_kingdoms.law.on" : "cld_kingdoms.law.off"),
                Component.translatable((k.laws & PRICES) != 0 ? "cld_kingdoms.law.on" : "cld_kingdoms.law.off"));
    }

    public static boolean king(Kingdom k, UUID p) { return p.equals(k.player); }

    private static int crowns(Realm realm, UUID p) {
        int n = 0;
        for (Kingdom k : realm.kingdoms) if (p.equals(k.player)) n++;
        return n;
    }

    // голоса совета: за что каждый из семи голосов
    private static boolean[] votes(Realm realm, ServerPlayer p, Kingdom k) {
        UUID id = p.getUUID();
        Site cap = realm.site(k.capital);
        int capRep = cap == null ? 0 : realm.rep(id, cap.id);
        int crowns = crowns(realm, id);
        boolean gave = realm.flags.getOrDefault(id + "|crown_" + k.nation.key, 0) != 0;
        boolean kept = realm.flags.getOrDefault(id + "|claim_" + k.nation.key, 0) != 0;
        return new boolean[]{
                realm.kingdomRep(id, k.id) >= Quests.RANK_REP[7] + 300 * crowns,
                realm.honor(id) >= 20 + 15 * crowns,
                capRep >= Quests.LEVELS[4],
                realm.rank(id, k.id)[1] >= Quests.RANK_DONE[7] + 10 * crowns,
                gave,
                gave && !kept,
                realm.debt(id, k.id) == 0 && !kept,
        };
    }

    // разговор с правителем столицы о короне
    public static MutableComponent ask(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, Site site, List<String> topics, boolean confirm) {
        UUID id = p.getUUID();
        if (king(k, id)) return Component.translatable("cld_kingdoms.crown.already");
        if (k.player != null) return Component.translatable("cld_kingdoms.crown.taken");
        if (realm.rank(id, k.id)[0] < 7) return Component.translatable("cld_kingdoms.crown.low", Component.translatable("cld_kingdoms.rank.7"));
        boolean[] v = votes(realm, p, k);
        int yes = 0;
        MutableComponent list = Component.empty();
        for (int i = 0; i < v.length; i++) {
            if (v[i]) yes++;
            list.append(" ").append(Component.translatable("cld_kingdoms.crown.vote." + i + (v[i] ? ".yes" : ".no")));
        }
        int need = 4 + crowns(realm, id);
        if (yes < need) return Component.translatable("cld_kingdoms.crown.fail", yes, v.length, need).append(list);
        if (!confirm) {
            topics.add("crown_yes");
            return Component.translatable("cld_kingdoms.crown.offer", yes, v.length, k.name).append(list);
        }
        k.player = id;
        dev.cld.kingdoms.story.Story.deed(p, "crown");
        realm.setDirty();
        realm.addHonor(id, 10);
        officer(level, realm, p, k, true);
        Component line = Component.translatable("cld_kingdoms.crown.news", p.getGameProfile().getName(), k.name).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) o.sendSystemMessage(line);
        Quests.sync(p);
        Sim.info(p);
        return Component.translatable("cld_kingdoms.crown.done", k.name);
    }

    // король распоряжается столицей как своей колонией: получает в ней права офицера (ответы 76, 84)
    static void officer(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, boolean on) {
        Site cap = realm.site(k.capital);
        if (cap == null || cap.colonyId < 0) return;
        try {
            IColony colony = IColonyManager.getInstance().getColonyByWorld(cap.colonyId, level);
            if (colony == null) return;
            var perms = colony.getPermissions();
            if (on) perms.addPlayer(p.getUUID(), p.getGameProfile().getName(), perms.getRankOfficer());
            else perms.removePlayer(p.getUUID());
        } catch (Throwable t) {
            dev.cld.kingdoms.KingdomsMod.LOG.warn("crown officer rights failed", t);
        }
    }

    // дела короля: налог и законы (ответы 80, 119)
    public static MutableComponent rule(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, String topic, List<String> topics) {
        if (!king(k, p.getUUID())) return Component.translatable("cld_kingdoms.crown.not_king");
        switch (topic) {
            case "king_tax_up" -> k.tax = Math.min(30, k.tax + 2);
            case "king_tax_down" -> k.tax = Math.max(0, k.tax - 2);
            case "king_law_draft" -> k.laws ^= DRAFT;
            case "king_law_trade" -> k.laws ^= TRADE;
            case "king_law_faith" -> k.laws ^= FAITH;
            case "king_abdicate" -> {
                Offices.clear(realm, k);
                // трон занимает наследник дома: имя в вести
                Site capital = realm.site(k.capital);
                String heir = capital == null ? "" : Dynasty.ruler(k, capital, capital.reign);
                k.player = null;
                k.laws = 0;
                officer(level, realm, p, k, false);
                realm.setDirty();
                Quests.sync(p);
                Sim.info(p);
                return Component.translatable("cld_kingdoms.crown.abdicated", k.name).append(" ").append(Component.translatable("cld_kingdoms.crown.heir", heir, Dynasty.house(k)));
            }
            default -> { }
        }
        realm.setDirty();
        Sim.info(p);
        topics.add("king_tax_up");
        topics.add("king_tax_down");
        topics.add("king_law_draft");
        topics.add("king_law_trade");
        topics.add("king_law_faith");
        topics.add("king_edict");
        topics.add("king_abdicate");
        // корону можно отдать игроку, который стоит рядом и дослужился в державе до рыцаря (ответ 73)
        for (ServerPlayer o : level.players()) {
            if (o != p && o.distanceToSqr(p) < 256 && realm.rank(o.getUUID(), k.id)[0] >= 6 && k.player != null) topics.add("king_pass_to:" + o.getGameProfile().getName());
        }
        return Component.translatable("cld_kingdoms.crown.rule", k.treasury, k.tax,
                Component.translatable((k.laws & DRAFT) != 0 ? "cld_kingdoms.law.on" : "cld_kingdoms.law.off"),
                Component.translatable((k.laws & TRADE) != 0 ? "cld_kingdoms.law.on" : "cld_kingdoms.law.off"),
                Component.translatable((k.laws & FAITH) != 0 ? "cld_kingdoms.law.on" : "cld_kingdoms.law.off"));
    }

    // король отдаёт корону другому игроку: казна, законы и двор переходят как есть
    public static MutableComponent pass(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, String name) {
        if (!king(k, p.getUUID())) return Component.translatable("cld_kingdoms.crown.not_king");
        ServerPlayer o = level.getServer().getPlayerList().getPlayerByName(name);
        if (o == null || o == p || o.distanceToSqr(p) > 256 || realm.rank(o.getUUID(), k.id)[0] < 6) return Component.translatable("cld_kingdoms.crown.pass_no", name);
        officer(level, realm, p, k, false);
        k.player = o.getUUID();
        officer(level, realm, o, k, true);
        realm.setDirty();
        realm.addHonor(p.getUUID(), 5);
        Component line = Component.translatable("cld_kingdoms.crown.pass_news", p.getGameProfile().getName(), k.name, name).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer q : level.getServer().getPlayerList().getPlayers()) q.sendSystemMessage(line);
        Quests.sync(p);
        Quests.sync(o);
        Sim.info(p);
        Sim.info(o);
        return Component.translatable("cld_kingdoms.crown.pass_done", k.name, name);
    }

    // бунт в столице лишает короны (ответ 42)
    static void onRiot(net.minecraft.server.MinecraftServer server, Realm realm, Kingdom k, Site s) {
        if (k.player == null || s.id != k.capital) return;
        UUID was = k.player;
        Offices.clear(realm, k);
        k.player = null;
        k.laws = 0;
        k.tax = 10;
        realm.setDirty();
        ServerPlayer p = server.getPlayerList().getPlayer(was);
        if (p != null) {
            officer(server.overworld(), realm, p, k, false);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.crown.lost", k.name).withStyle(ChatFormatting.RED));
            Quests.sync(p);
        }
    }

    public static int extraSquad(Realm realm, UUID p) {
        int n = 0;
        for (Kingdom k : realm.kingdoms) {
            if (!p.equals(k.player)) continue;
            if ((k.laws & DRAFT) != 0) n = Math.max(n, Cfg.SQUAD_DRAFT.get());
            // толковый маршал приводит в дружину ещё людей
            n += Math.max(0, Offices.skill(realm, k, Offices.MARSHAL) - 1);
        }
        return n;
    }
}
