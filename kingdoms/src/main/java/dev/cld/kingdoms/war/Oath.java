package dev.cld.kingdoms.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Присяга своей колонией (ответы 88, 120): колония игрока становится вассалом державы.
// Держава ставит в колонии гарнизон и платит за задания больше, колония каждый день платит подать.
public final class Oath {
    private Oath() {}

    // гарнизон в колонии игрока, пока он там: в мир не пишется
    private static final Map<UUID, List<Soldier>> GARRISON = new HashMap<>();

    public static void clear() { GARRISON.clear(); }

    // держава, которой присягнул игрок, или -1
    public static int lord(Realm realm, UUID p) { return realm.flags.getOrDefault(p + "|oath", 0) - 1; }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, Kingdom k, String role, String topic) {
        if (!Cfg.OATHS.get() || role == null || site.type != SiteType.CAPITAL) return;
        if (!Residents.RULER.equals(role) && !role.startsWith(Residents.ADVISOR)) return;
        // король своей же державе не присягает
        if (p.getUUID().equals(k.player)) return;
        int lord = lord(realm, p.getUUID());
        if (lord == k.id) {
            if (realm.flags.getOrDefault(p.getUUID() + "|oathdue", 0) > 0) out.add("oath_pay");
            out.add("oath_break");
        } else if (lord < 0) {
            boolean can = realm.rank(p.getUUID(), k.id)[0] >= 2 && IColonyManager.getInstance().getIColonyByOwner(p.serverLevel(), p) != null;
            out.add(topic.equals("oath") && can ? "oath_yes" : "oath");
        }
    }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        UUID id = p.getUUID();
        switch (topic) {
            case "oath", "oath_yes" -> {
                if (lord(realm, id) >= 0) return tr("oath.have");
                IColony own = IColonyManager.getInstance().getIColonyByOwner(level, p);
                if (own == null) return tr("oath.no_colony");
                if (realm.rank(id, k.id)[0] < 2) return tr("oath.low", Component.translatable("cld_kingdoms.rank.2"));
                if (topic.equals("oath")) return tr("oath.offer", k.name, Cfg.OATH_TAX.get(), Cfg.OATH_GUARDS.get());
                realm.flags.put(id + "|oath", k.id + 1);
                realm.addRep(id, site.id, 50);
                realm.setDirty();
                Sim.say(level.getServer(), realm, "oath", own.getName(), k.name);
                Quests.sync(p);
                return tr("oath.done", k.name);
            }
            case "oath_pay" -> {
                int due = realm.flags.getOrDefault(id + "|oathdue", 0);
                if (due <= 0) return tr("oath.paid_up");
                if (Law.emeralds(p) < due) return tr("oath.poor", due);
                Law.take(p, due);
                k.treasury += due;
                realm.flags.remove(id + "|oathdue");
                realm.setDirty();
                return tr("oath.paid", due);
            }
            case "oath_break" -> {
                realm.flags.remove(id + "|oath");
                int due = realm.flags.getOrDefault(id + "|oathdue", 0);
                realm.flags.remove(id + "|oathdue");
                // недоплаченная подать остаётся долгом, клятвопреступника помнят
                if (due > 0) realm.setDebt(id, k.id, realm.debt(id, k.id) + due);
                realm.addRep(id, site.id, -150);
                realm.addHonor(id, -5);
                realm.setDirty();
                dismiss(id);
                Quests.sync(p);
                return tr("oath.broken", k.name);
            }
            default -> {
                return null;
            }
        }
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }

    // раз в день: подать копится, неуплата за неделю становится долгом
    public static void day(MinecraftServer server, Realm realm) {
        for (String key : new ArrayList<>(realm.flags.keySet())) {
            if (!key.endsWith("|oath")) continue;
            UUID id;
            try {
                id = UUID.fromString(key.substring(0, key.length() - 5));
            } catch (IllegalArgumentException e) {
                continue;
            }
            Kingdom k = realm.kingdom(realm.flags.get(key) - 1);
            if (k == null) continue;
            int tax = Cfg.OATH_TAX.get();
            int due = realm.flags.merge(id + "|oathdue", tax, Integer::sum);
            if (k.capital >= 0) realm.addRep(id, k.capital, 1);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (due > tax * 7) {
                realm.flags.remove(id + "|oathdue");
                realm.setDebt(id, k.id, realm.debt(id, k.id) + due);
                if (p != null) {
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.oath.overdue", k.name, due).withStyle(ChatFormatting.RED));
                    Law.sync(p, realm, k.id);
                }
            } else if (p != null && due >= tax * 3) {
                p.sendSystemMessage(Component.translatable("cld_kingdoms.oath.due", k.name, due).withStyle(ChatFormatting.GOLD));
            }
        }
    }

    private static void dismiss(UUID id) {
        List<Soldier> l = GARRISON.remove(id);
        if (l != null) for (Soldier s : l) if (s.isAlive()) s.discard();
    }

    // зовётся раз в секунду: гарнизон у ратуши колонии, пока хозяин рядом
    public static void tick(MinecraftServer server, Realm realm) {
        if (server.getTickCount() % 100 != 7) return;
        ServerLevel level = server.overworld();
        for (var it = GARRISON.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            e.getValue().removeIf(s -> s.isRemoved() || !s.isAlive());
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            boolean keep = p != null && lord(realm, e.getKey()) >= 0 && !e.getValue().isEmpty() && p.distanceToSqr(e.getValue().get(0)) < 160 * 160;
            if (!keep) {
                for (Soldier s : e.getValue()) s.discard();
                it.remove();
            }
        }
        if (!Cfg.OATHS.get()) return;
        for (ServerPlayer p : level.players()) {
            if (GARRISON.containsKey(p.getUUID())) continue;
            Kingdom k = realm.kingdom(lord(realm, p.getUUID()));
            if (k == null) continue;
            IColony own = IColonyManager.getInstance().getIColonyByOwner(level, p);
            if (own == null || own.getCenter().distSqr(p.blockPosition()) > 64 * 64) continue;
            // в день гарнизон гибнет один раз: новый придёт завтра
            int today = (int) (level.getDayTime() / 24000L) + 1;
            if (realm.flags.getOrDefault(p.getUUID() + "|oathlost", 0) == today) continue;
            List<Soldier> l = new ArrayList<>();
            for (int i = 0; i < Cfg.OATH_GUARDS.get(); i++) {
                BlockPos pos = Squad.free(level, own.getCenter());
                Soldier s = Squad.spawn(level, pos, k, null, 2);
                if (s == null) continue;
                s.duty = Soldier.WATCH;
                s.ref = 0xFFFF;
                s.road = -1;
                s.setCustomName(Component.translatable("cld_kingdoms.oath.guard", k.name));
                s.setOrder(Soldier.GUARD);
                l.add(s);
            }
            if (!l.isEmpty()) GARRISON.put(p.getUUID(), l);
        }
    }
}
