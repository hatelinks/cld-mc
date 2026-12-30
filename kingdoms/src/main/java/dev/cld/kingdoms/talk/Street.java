package dev.cld.kingdoms.talk;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import dev.cld.kingdoms.city.Colonies;
import dev.cld.kingdoms.city.Monuments;
import dev.cld.kingdoms.city.Residents;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.quest.Guilds;
import dev.cld.kingdoms.war.Crown;
import dev.cld.kingdoms.war.Sim;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Monument;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

import java.util.EnumSet;
import java.util.List;
import java.util.Random;

// Жизнь улицы (ответы 119, 121, 127, 128 анкеты механик): жители помнят добро и обиды и встречают по одёжке,
// нищий у храма знает слухи, карманник на рынке срезает кошель.
public final class Street {
    private Street() {}

    public static final int MEMORY_DAYS = 10;

    // добро и обиды пишет Realm.addRep: день последнего заметного дела в поселении
    public static void remember(Realm realm, java.util.UUID player, int site, int delta) {
        if (delta >= 3) realm.flags.put("mem|" + player + "|" + site + "|g", (int) realm.simDay);
        if (delta <= -3) realm.flags.put("mem|" + player + "|" + site + "|b", (int) realm.simDay);
    }

    private static boolean recent(Realm realm, ServerPlayer p, Site site, String kind) {
        Integer day = realm.flags.get("mem|" + p.getUUID() + "|" + site.id + "|" + kind);
        return day != null && realm.simDay - day <= MEMORY_DAYS;
    }

    private static boolean armed(ServerPlayer p) {
        Item i = p.getMainHandItem().getItem();
        return i instanceof SwordItem || i instanceof TridentItem || i instanceof BowItem || i instanceof CrossbowItem || i instanceof MaceItem;
    }

    // служит ли игрок державе, с которой эта воюет
    private static boolean foe(Realm realm, ServerPlayer p, Kingdom k) {
        for (Kingdom o : realm.kingdoms) {
            if (o.gone || o.id == k.id || !Sim.atWar(realm, o.id, k.id)) continue;
            if (Crown.king(o, p.getUUID()) || realm.rank(p.getUUID(), o.id)[0] >= 2) return true;
        }
        return false;
    }

    // строка к приветствию: сначала вид гостя, потом память о нём
    public static MutableComponent greet(Realm realm, ServerPlayer p, Site site, Kingdom k, ICitizenData data, String role) {
        boolean plain = role == null;
        int v = (int) Math.floorMod(data.getId() * 31L + realm.simDay, 3L);
        if (Crown.king(k, p.getUUID())) return plain ? tr("greet.king." + v) : null;
        if (foe(realm, p, k)) return tr("greet.foe." + v);
        if (realm.debt(p.getUUID(), k.id) > 0 && plain) return tr("greet.wanted." + v);
        if (plain && armed(p)) return tr(Crown.law(realm, site, Crown.ARMS) ? "greet.arms_law" : "greet.arms." + v);
        if (!plain) return null;
        if (dev.cld.kingdoms.city.Decay.on(realm, site) && v == 0) return tr("greet.decay");
        boolean bad = recent(realm, p, site, "b"), good = recent(realm, p, site, "g");
        if (bad && !good) return tr("greet.bad." + v);
        if (good && !bad) return tr("greet.good." + v);
        if (good) return tr("greet.mixed");
        return null;
    }

    private static MutableComponent where(Site site, int x, int z) {
        double a = Math.toDegrees(Math.atan2(x - site.x, -(z - site.z)));
        int dir = (int) Math.floorMod(Math.round(a / 45.0), 8L);
        int far = (int) (Math.round(site.dist(x, z) / 100.0) * 100);
        return tr("rumor.where", Component.translatable("cld_kingdoms.talk.rumor.dir." + dir), Math.max(100, far));
    }

    // слух о памятнике, которого игрок ещё не нашёл
    public static MutableComponent rumor(Realm realm, ServerPlayer p, Site site) {
        Monument m = Monuments.unfound(realm, EnumSet.allOf(dev.cld.kingdoms.world.Nation.class), p.getUUID(), site.x, site.z);
        if (m == null || m.found.contains(p.getUUID()) || site.dist(m.x, m.z) > 6000) return null;
        return tr("rumor.old", where(site, m.x, m.z));
    }

    public static void topics(List<String> out, Realm realm, ServerPlayer p, Site site, String role) {
        if (Residents.BEGGAR.equals(role)) out.add("alms");
        if (Residents.THIEF.equals(role) && realm.flags.getOrDefault(lootKey(p, site), 0) > 0) {
            out.add("thief_back");
            out.add("thief_deal");
        }
    }

    private static String lootKey(ServerPlayer p, Site site) { return "pickn|" + p.getUUID() + "|" + site.id; }

    public static MutableComponent talk(String topic, ServerLevel level, Realm realm, ServerPlayer p, Site site, Kingdom k) {
        if (topic.equals("alms")) {
            if (Law.emeralds(p) < 1) return tr("alms.poor");
            Law.take(p, 1);
            String key = "alms|" + p.getUUID() + "|" + site.id;
            boolean first = realm.flags.getOrDefault(key, -1) != (int) realm.simDay;
            realm.flags.put(key, (int) realm.simDay);
            if (first) realm.addRep(p.getUUID(), site.id, 1);
            realm.setDirty();
            // нищий сидит у всех на виду и всё слышит
            if (Crown.king(k, p.getUUID()) && dev.cld.kingdoms.war.Plot.active(realm, k)) return tr("alms.plot");
            MutableComponent r = first ? rumor(realm, p, site) : null;
            if (r != null) return tr("alms.thanks").append(" ").append(r);
            if (site.unrest >= 50) return tr("alms.unrest");
            return tr("alms." + new Random(realm.simDay * 13 + p.tickCount / 100).nextInt(3));
        }
        int loot = realm.flags.getOrDefault(lootKey(p, site), 0);
        if (loot <= 0) return tr("thief.none");
        realm.flags.remove(lootKey(p, site));
        if (topic.equals("thief_back")) {
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, loot));
            realm.addRep(p.getUUID(), site.id, 3);
            realm.addHonor(p.getUUID(), 1);
            // вора уводит стража, на его место со временем встанет другой
            site.roles.remove(Residents.THIEF);
            realm.flags.put("thiefgone|" + site.id, (int) realm.simDay + 5);
            realm.setDirty();
            return tr("thief.back", loot);
        }
        int half = loot / 2;
        if (half > 0) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, half));
        realm.setDirty();
        MutableComponent r = rumor(realm, p, site);
        MutableComponent camp = dev.cld.kingdoms.quest.Camps.rumor(realm, site);
        MutableComponent out = tr("thief.deal", half);
        if (r != null) out.append(" ").append(r);
        else if (camp != null) out.append(" ").append(camp);
        else out.append(" ").append(tr("thief.nothing"));
        return out;
    }

    // раз в 5 секунд: карманник рядом с зевакой срезает кошель, не чаще раза в день на игрока
    public static void tick(MinecraftServer server, Realm realm) {
        if (server.getTickCount() % 100 != 47) return;
        ServerLevel level = server.overworld();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != level || p.isCreative() || p.isSpectator()) continue;
            Site site = realm.at(p.getX(), p.getZ());
            if (site == null || site.state != Site.BUILT || site.colonyId < 0) continue;
            Integer id = site.roles.get(Residents.THIEF);
            if (id == null) continue;
            Kingdom k = realm.kingdomOf(site);
            if (k == null || Crown.king(k, p.getUUID()) || Guilds.member(realm, Guilds.THIEVES, p.getUUID())) continue;
            String day = "pick|" + p.getUUID();
            if (realm.flags.getOrDefault(day, -1) == (int) realm.simDay) continue;
            int have = Law.emeralds(p);
            if (have < 5) continue;
            IColony colony = Colonies.byId(level, site.colonyId);
            ICitizenData c = colony == null ? null : colony.getCitizenManager().getCivilian(id);
            if (c == null || c.getEntity().isEmpty() || c.getEntity().get().distanceToSqr(p) > 9) continue;
            if (level.random.nextInt(4) != 0) continue;
            int n = Math.min(8, have / 5 + 1);
            Law.take(p, n);
            realm.flags.put(day, (int) realm.simDay);
            realm.flags.merge(lootKey(p, site), n, Integer::sum);
            realm.setDirty();
            p.sendSystemMessage(tr("thief.cut", n).withStyle(ChatFormatting.YELLOW));
        }
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.talk." + key, args); }
}
