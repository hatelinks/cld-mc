package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

// Вторая дорога к трону (ответы 30, 39, 40): сторонники среди жителей и стражи, потом восстание и бой за дворец.
// Победа даёт корону без совета, прежний правитель уходит в изгнание, держава долго помнит обиду.
public final class Coup {
    private Coup() {}

    private static String key(UUID p, Kingdom k) { return p + "|plot" + k.id; }

    public static int supporters(Realm realm, UUID p, Kingdom k) { return realm.flags.getOrDefault(key(p, k), 0); }

    // темы заговора у этого жителя
    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, int citizen, String topic) {
        if (!Cfg.COUPS.get() || k.player != null || realm.rank(p.getUUID(), k.id)[0] < Cfg.COUP_RANK.get()) return;
        boolean asked = realm.flags.containsKey(p.getUUID() + "|plotc" + site.id + "_" + citizen);
        if (!asked && !Residents.RULER.equals(role)) out.add("plot");
        if (Residents.CAPTAIN.equals(role) && site.type == SiteType.CAPITAL && supporters(realm, p.getUUID(), k) > 0) out.add(topic.equals("coup") ? "coup_yes" : "coup");
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, int citizen) {
        UUID id = p.getUUID();
        int need = Cfg.COUP_SUPPORT.get();
        switch (topic) {
            case "plot" -> {
                String mark = id + "|plotc" + site.id + "_" + citizen;
                if (realm.flags.containsKey(mark)) return tr("plot.asked");
                if (Quests.level(realm.rep(id, site.id)) < 2) return tr("plot.stranger");
                realm.flags.put(mark, 1);
                realm.setDirty();
                // тот, кого игрок не выручал, может донести
                boolean friend = Quests.known(realm, id, site, citizen) > 0;
                if (!friend && level.random.nextInt(100) < Cfg.COUP_BETRAY.get()) {
                    realm.flags.merge(key(id, k), 0, (a, b) -> Math.max(0, a - 2));
                    Law.fine(p, realm, site, Cfg.COUP_FINE.get(), "treason");
                    return tr("plot.betray");
                }
                // должностные лица и стража ведут за собой людей
                int gain = role != null ? 3 : friend ? 2 : 1;
                int now = realm.flags.merge(key(id, k), gain, Integer::sum);
                return tr(now >= need ? "plot.ready" : "plot.joined", now, need);
            }
            case "coup" -> {
                int have = supporters(realm, id, k);
                if (have < need) return tr("coup.few", have, need);
                return tr("coup.offer", k.name);
            }
            case "coup_yes" -> {
                int have = supporters(realm, id, k);
                if (have < need) return tr("coup.few", have, need);
                if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return win(level, realm, p, k);
                for (Quest q : Quests.of(realm, id)) if (q.kind == Quest.COUP) return tr("coup.going");
                Quest q = new Quest();
                q.player = id;
                q.site = site.id;
                q.giver = site.name;
                q.giverId = -1;
                q.day = level.getDayTime() / 24000L;
                q.kind = Quest.COUP;
                q.foe = k.id;
                q.need = Cfg.COUP_GUARD.get();
                q.tx = site.x;
                q.tz = site.z;
                Quests.add(realm, p, q);
                // сторонники выходят рядом с игроком и бьются за него, после боя расходятся
                int men = Math.min(10, Math.max(4, have / 2));
                for (int i = 0; i < men; i++) {
                    Soldier s = Squad.spawn(level, Squad.free(level, p.blockPosition()), k, id, 3);
                    if (s == null) continue;
                    s.rebel = true;
                    s.setCustomName(Component.translatable("cld_kingdoms.coup.rebel"));
                }
                return tr("coup.start", men);
            }
            default -> {
                return null;
            }
        }
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }

    // последний защитник дворца пал
    static void onGuardDown(ServerLevel level, Realm realm, Quest q) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
        Kingdom k = realm.kingdom(q.foe);
        realm.quests.remove(q);
        if (p == null || k == null) return;
        p.sendSystemMessage(win(level, realm, p, k).withStyle(ChatFormatting.GOLD));
    }

    private static MutableComponent win(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k) {
        UUID id = p.getUUID();
        k.player = id;
        realm.flags.remove(key(id, k));
        // новый король сам себе не должен: штрафы за заговор и розыск в этой державе сняты
        if (realm.debt(id, k.id) > 0) {
            realm.setDebt(id, k.id, 0);
            Law.sync(p, realm, k.id);
        }
        // трон взят силой: честь падает, поселения недовольны, прежний правитель бежит (ответ 40)
        realm.addHonor(id, -Cfg.COUP_HONOR.get());
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
            s.unrest = Math.min(90, s.unrest + Cfg.COUP_UNREST.get());
            if (s.id == k.capital) s.reign++;
        }
        realm.setDirty();
        // на месте изгнанного правителя в столице сидит наместник с новым именем
        Site cap = realm.site(k.capital);
        if (cap != null && cap.colonyId >= 0) {
            try {
                var colony = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(cap.colonyId, level);
                if (colony != null) Residents.rename(realm, cap, colony);
            } catch (Throwable t) {
                dev.cld.kingdoms.KingdomsMod.LOG.warn("coup rename failed", t);
            }
        }
        Crown.officer(level, realm, p, k, true);
        Sim.say(level.getServer(), realm, "coup", p.getGameProfile().getName(), k.name);
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(96), o -> o.rebel)) s.discard();
        Quests.sync(p);
        Sim.info(p);
        return Component.translatable("cld_kingdoms.coup.won", k.name);
    }

    // игрок пал в бою за дворец: заговор раскрыт
    public static void onPlayerDeath(ServerPlayer p, Realm realm) {
        Quest coup = null;
        for (Quest q : Quests.of(realm, p.getUUID())) if (q.kind == Quest.COUP) coup = q;
        if (coup == null) return;
        Kingdom k = realm.kingdom(coup.foe);
        Site site = realm.site(coup.site);
        realm.quests.remove(coup);
        if (k != null) realm.flags.remove(key(p.getUUID(), k));
        realm.setDirty();
        for (Soldier s : p.serverLevel().getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(128), o -> o.rebel)) s.discard();
        if (site != null) {
            Law.fine(p, realm, site, Cfg.COUP_FINE.get() * 3, "treason");
            Law.toCell(p.getUUID(), site.id);
        }
        p.sendSystemMessage(Component.translatable("cld_kingdoms.coup.lost").withStyle(ChatFormatting.RED));
        Quests.sync(p);
    }
}
