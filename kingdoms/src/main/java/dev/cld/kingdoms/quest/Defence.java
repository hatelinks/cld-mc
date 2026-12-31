package dev.cld.kingdoms.quest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.managers.interfaces.IRaiderManager;
import com.minecolonies.api.entity.mobs.AbstractEntityMinecoloniesRaider;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Оборона поселения при рейде MineColonies (ответ 155): кто бил налётчиков, тому награда и отношение, когда рейд отбит.
public final class Defence {
    private Defence() {}

    // поселение под рейдом и счёт убитых по игрокам
    private static final Map<Integer, Map<UUID, Integer>> RAIDS = new HashMap<>();

    public static void clear() { RAIDS.clear(); }

    private static IColony colony(ServerLevel level, Site s) {
        return s.colonyId < 0 ? null : IColonyManager.getInstance().getColonyByWorld(s.colonyId, level);
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.RAID_HELP.get() || server.getTickCount() % 100 != 27) return;
        ServerLevel level = server.overworld();
        for (Site s : realm.sites) {
            if (s.state != Site.BUILT || s.type == SiteType.RUIN) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (s.dist(p.getX(), p.getZ()) < s.land() + 160) near = true;
            boolean was = RAIDS.containsKey(s.id);
            if (!near && !was) continue;
            IColony c = colony(level, s);
            boolean raided = c != null && c.getRaiderManager().isRaided();
            if (raided && !was) {
                RAIDS.put(s.id, new HashMap<>());
                for (ServerPlayer p : level.players()) {
                    if (s.dist(p.getX(), p.getZ()) < s.land() + 300) p.sendSystemMessage(Component.translatable("cld_kingdoms.raid.start", s.name).withStyle(ChatFormatting.RED));
                }
            } else if (!raided && was) {
                finish(server, realm, s, RAIDS.remove(s.id));
            }
        }
    }

    private static void finish(MinecraftServer server, Realm realm, Site s, Map<UUID, Integer> kills) {
        for (var e : kills.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            int n = e.getValue();
            realm.addRep(e.getKey(), s.id, Math.min(40, 5 + n * 2));
            realm.addHonor(e.getKey(), 2);
            if (p == null) continue;
            int pay = n * Cfg.RAID_REWARD.get();
            if (pay > 0) {
                ItemStack st = new ItemStack(Items.EMERALD, Math.min(64, pay));
                if (!p.getInventory().add(st)) p.drop(st, false);
            }
            p.sendSystemMessage(Component.translatable("cld_kingdoms.raid.thanks", s.name, n, pay).withStyle(ChatFormatting.GREEN));
            Quests.sync(p);
        }
        if (!kills.isEmpty()) s.unrest = Math.max(0, s.unrest - 10);
        realm.setDirty();
    }

    // налётчик пал от руки игрока или его дружинника
    public static void onDeath(LivingDeathEvent e) {
        if (RAIDS.isEmpty() || !(e.getEntity() instanceof AbstractEntityMinecoloniesRaider r) || !(r.level() instanceof ServerLevel level)) return;
        UUID who = null;
        if (e.getSource().getEntity() instanceof ServerPlayer p) who = p.getUUID();
        else if (e.getSource().getEntity() instanceof Soldier s) who = s.owner();
        if (who == null) return;
        Realm realm = Realm.get(level.getServer());
        for (var en : RAIDS.entrySet()) {
            Site s = realm.site(en.getKey());
            if (s == null || s.dist(r.getX(), r.getZ()) > s.land() + 160) continue;
            en.getValue().merge(who, 1, Integer::sum);
            return;
        }
    }

    // для проверок: рейд на поселение прямо сейчас
    public static String debug(ServerLevel level, Site s) {
        IColony c = colony(level, s);
        if (c == null) return "no colony";
        IRaiderManager.RaidSettings d = IRaiderManager.RaidSettings.defaultRaidSettings();
        var res = c.getRaiderManager().raiderEvent(new IRaiderManager.RaidSettings(true, d.raidType(), false, d.raiderAmount(), d.location()));
        if (!String.valueOf(res).equals("NO_SPAWN_POINT")) return String.valueOf(res);
        // MineColonies не нашёл места сам: ставим налётчиков у края земли поселения
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            int x = s.x + (int) (Math.cos(a) * (s.estLand() + 12)), z = s.z + (int) (Math.sin(a) * (s.estLand() + 12));
            if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
            net.minecraft.core.BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new net.minecraft.core.BlockPos(x, 0, z));
            if (!level.getFluidState(at.below()).isEmpty()) continue;
            res = c.getRaiderManager().raiderEvent(new IRaiderManager.RaidSettings(true, d.raidType(), false, d.raiderAmount(), at));
            return res + " at " + at.getX() + " " + at.getZ();
        }
        return String.valueOf(res);
    }
}
