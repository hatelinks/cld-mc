package dev.cld.kingdoms.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.quest.Quest;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Realms;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Несколько игроков: чья держава, свита короля, общий путь, драки и рейды только в войну (ответы 89, 93, 104, 124, 134, 135).
public final class Players {
    private Players() {}

    // держава игрока: где он король, кому присягнул, в чьей он свите, иначе где ранг выше гостя
    public static int home(Realm realm, UUID p) {
        for (Kingdom k : realm.kingdoms) if (p.equals(k.player)) return k.id;
        int oath = Oath.lord(realm, p);
        if (oath >= 0) return oath;
        int ret = realm.flags.getOrDefault(p + "|retinue", 0) - 1;
        if (ret >= 0) return ret;
        int best = -1, rank = 1;
        var m = realm.ranks.get(p);
        if (m != null) for (var e : m.entrySet()) if (e.getValue()[0] > rank) {
            rank = e.getValue()[0];
            best = e.getKey();
        }
        return best;
    }

    // драка игроков (ответ 104): у обоих есть держава, а войны между ними нет, значит удар не проходит
    public static void onDamage(LivingIncomingDamageEvent e) {
        if (!Cfg.PVP_WAR.get() || !(e.getEntity() instanceof ServerPlayer hit) || !(e.getSource().getEntity() instanceof ServerPlayer by) || hit == by) return;
        Realm realm = Realm.get(hit.server);
        int a = home(realm, hit.getUUID()), b = home(realm, by.getUUID());
        if (a < 0 || b < 0) return;
        if (a != b && Sim.atWar(realm, a, b)) return;
        e.setCanceled(true);
        by.displayClientMessage(Component.translatable(a == b ? "cld_kingdoms.pvp.same" : "cld_kingdoms.pvp.peace").withStyle(ChatFormatting.GRAY), true);
    }

    // можно ли идти рейдом War n Taxes на эту колонию (ответ 124). null значит можно, иначе причина
    public static Component raidRefusal(ServerPlayer raider, IColony target) {
        if (!Cfg.RAID_WAR.get() || target == null) return null;
        Realm realm = Realm.get(raider.server);
        int mine = home(realm, raider.getUUID());
        if (Realms.isNpcColony(target.getID())) {
            Site s = realm.byColony(target.getID());
            if (s == null) return null;
            if (mine >= 0 && mine != s.kingdom && Sim.atWar(realm, mine, s.kingdom)) return null;
            return Component.translatable("cld_kingdoms.raid.no_war", s.name);
        }
        UUID owner = target.getPermissions().getOwner();
        int theirs = owner == null ? -1 : home(realm, owner);
        // новичок: без державы и с маленькой колонией
        if (theirs < 0 && target.getCitizenManager().getCitizens().size() < Cfg.RAID_NEWBIE.get()) return Component.translatable("cld_kingdoms.raid.newbie", Cfg.RAID_NEWBIE.get());
        if (mine >= 0 && theirs >= 0 && (mine == theirs || !Sim.atWar(realm, mine, theirs))) return Component.translatable("cld_kingdoms.raid.no_war_player");
        return null;
    }

    // свита (ответ 134): король берёт игрока ко двору, тот сразу рыцарь его державы
    public static Component retinue(ServerPlayer king, ServerPlayer who) {
        Realm realm = Realm.get(king.server);
        Kingdom k = null;
        for (Kingdom x : realm.kingdoms) if (king.getUUID().equals(x.player)) k = x;
        if (k == null) return Component.translatable("cld_kingdoms.retinue.not_king");
        if (who == king) return Component.translatable("cld_kingdoms.retinue.self");
        String key = who.getUUID() + "|retinue";
        if (realm.flags.getOrDefault(key, 0) - 1 == k.id) {
            realm.flags.remove(key);
            realm.setDirty();
            who.sendSystemMessage(Component.translatable("cld_kingdoms.retinue.out", k.name).withStyle(ChatFormatting.GRAY));
            return Component.translatable("cld_kingdoms.retinue.removed", who.getGameProfile().getName());
        }
        realm.flags.put(key, k.id + 1);
        int[] r = realm.rank(who.getUUID(), k.id);
        if (r[0] < 6) {
            r[0] = 6;
            r[1] = Math.max(r[1], Quests.RANK_DONE[6]);
        }
        realm.setDirty();
        Quests.sync(who);
        who.sendSystemMessage(Component.translatable("cld_kingdoms.retinue.in", king.getGameProfile().getName(), k.name).withStyle(ChatFormatting.GOLD));
        return Component.translatable("cld_kingdoms.retinue.added", who.getGameProfile().getName(), k.name);
    }

    // общий путь (ответ 135): двое назвали друг друга побратимами, дела одного идут в счёт рангов и второму
    public static Component band(ServerPlayer a, ServerPlayer b) {
        if (a == b) return Component.translatable("cld_kingdoms.band.self");
        Realm realm = Realm.get(a.server);
        String mine = a.getUUID() + "|band|" + b.getUUID(), theirs = b.getUUID() + "|band|" + a.getUUID();
        if (realm.flags.containsKey(mine)) {
            realm.flags.remove(mine);
            realm.flags.remove(theirs);
            realm.setDirty();
            b.sendSystemMessage(Component.translatable("cld_kingdoms.band.left", a.getGameProfile().getName()).withStyle(ChatFormatting.GRAY));
            return Component.translatable("cld_kingdoms.band.off", b.getGameProfile().getName());
        }
        realm.flags.put(mine, 1);
        realm.setDirty();
        if (realm.flags.containsKey(theirs)) {
            b.sendSystemMessage(Component.translatable("cld_kingdoms.band.on", a.getGameProfile().getName()).withStyle(ChatFormatting.GOLD));
            return Component.translatable("cld_kingdoms.band.on", b.getGameProfile().getName());
        }
        b.sendSystemMessage(Component.translatable("cld_kingdoms.band.ask", a.getGameProfile().getName(), a.getGameProfile().getName()).withStyle(ChatFormatting.GOLD));
        return Component.translatable("cld_kingdoms.band.wait", b.getGameProfile().getName());
    }

    // задание сдано: побратимам в сети идёт счёт дел и половина отношения
    public static void onDone(Realm realm, ServerPlayer p, Quest q, Site home) {
        if (home == null || q.story > 0 || q.trial > 0) return;
        String pre = p.getUUID() + "|band|";
        for (String key : new ArrayList<>(realm.flags.keySet())) {
            if (!key.startsWith(pre)) continue;
            UUID mate;
            try {
                mate = UUID.fromString(key.substring(pre.length()));
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (!realm.flags.containsKey(mate + "|band|" + p.getUUID())) continue;
            ServerPlayer o = p.server.getPlayerList().getPlayer(mate);
            if (o == null) continue;
            realm.rank(mate, home.kingdom)[1]++;
            realm.addRep(mate, home.id, Math.max(1, q.rep / 2));
            o.displayClientMessage(Component.translatable("cld_kingdoms.band.share", p.getGameProfile().getName(), home.name), true);
            Quests.sync(o);
        }
    }

    // своё королевство (ответ 89): большая колония и добрая слава
    public static boolean sovereign(Realm realm, UUID p) { return realm.flags.getOrDefault(p + "|sovereign", 0) > 0; }

    public static Component proclaim(ServerPlayer p) {
        Realm realm = Realm.get(p.server);
        if (sovereign(realm, p.getUUID())) return Component.translatable("cld_kingdoms.proclaim.have");
        IColony own = IColonyManager.getInstance().getIColonyByOwner(p.serverLevel(), p);
        if (own == null) return Component.translatable("cld_kingdoms.proclaim.no_colony");
        int people = own.getCitizenManager().getCitizens().size(), needPeople = Cfg.PROCLAIM_CITIZENS.get(), needHonor = Cfg.PROCLAIM_HONOR.get();
        if (people < needPeople || realm.honor(p.getUUID()) < needHonor) return Component.translatable("cld_kingdoms.proclaim.small", people, needPeople, realm.honor(p.getUUID()), needHonor);
        for (Kingdom k : realm.kingdoms) if (p.getUUID().equals(k.player)) return Component.translatable("cld_kingdoms.proclaim.king");
        // вассал, ставший королём, от присяги свободен
        realm.flags.remove(p.getUUID() + "|oath");
        realm.flags.remove(p.getUUID() + "|oathdue");
        realm.flags.put(p.getUUID() + "|sovereign", 1);
        realm.setDirty();
        Sim.say(p.server, realm, "proclaim", own.getName(), p.getGameProfile().getName());
        Quests.sync(p);
        return Component.translatable("cld_kingdoms.proclaim.done", own.getName());
    }

    // держава идёт на колонию своего врага (ответ 93): только на того, кто у неё в розыске или с кем у неё война
    public static void day(MinecraftServer server, Realm realm) {
        if (!Cfg.COLONY_ATTACKS.get()) return;
        ServerLevel level = server.overworld();
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        for (ServerPlayer p : level.players()) {
            IColony own = IColonyManager.getInstance().getIColonyByOwner(level, p);
            if (own == null || Quests.of(realm, p.getUUID()).stream().anyMatch(q -> q.kind == Quest.SIEGE)) continue;
            int mine = home(realm, p.getUUID());
            List<Kingdom> foes = new ArrayList<>();
            for (Kingdom k : realm.kingdoms) {
                boolean wanted = realm.debt(p.getUUID(), k.id) >= Cfg.WANTED_DEBT.get();
                boolean war = mine >= 0 && mine != k.id && Sim.atWar(realm, mine, k.id);
                if (wanted || war) foes.add(k);
            }
            if (foes.isEmpty() || level.random.nextInt(100) >= Cfg.COLONY_ATTACK_CHANCE.get()) continue;
            siege(level, realm, p, own, foes.get(level.random.nextInt(foes.size())));
        }
    }

    public static void siege(ServerLevel level, Realm realm, ServerPlayer p, IColony own, Kingdom foe) {
        Quest q = new Quest();
        q.player = p.getUUID();
        q.site = foe.capital;
        q.giver = own.getName();
        q.giverId = -1;
        q.day = level.getDayTime() / 24000L;
        q.kind = Quest.SIEGE;
        q.foe = foe.id;
        q.need = Cfg.COLONY_ATTACK_SIZE.get();
        q.tx = own.getCenter().getX() + 24;
        q.tz = own.getCenter().getZ();
        Quests.add(realm, p, q);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.siege.start", foe.name, own.getName()).withStyle(ChatFormatting.RED));
    }

    // отряд у колонии разбит
    static void onSiegeWon(ServerLevel level, Realm realm, Quest q) {
        realm.quests.remove(q);
        realm.addHonor(q.player, 3);
        realm.setDirty();
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
        Kingdom foe = realm.kingdom(q.foe);
        if (p == null) return;
        p.sendSystemMessage(Component.translatable("cld_kingdoms.siege.won", foe == null ? "?" : foe.name).withStyle(ChatFormatting.GREEN));
        Quests.sync(p);
    }
}
