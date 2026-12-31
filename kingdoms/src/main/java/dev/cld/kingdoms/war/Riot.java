package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.city.Stamp;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

// Бунт на улицах (ответ 65 анкеты механик): при большом недовольстве от голода и налогов жители выходят на площадь.
// Толпа бьётся со стражей, игрока не трогает. Бунт можно унять хлебом или изумрудами у зачинщика либо разогнать силой.
public final class Riot {
    private static final String TAG = "cld_kriot", LEAD = "cld_kriot_lead";
    private static final Item[] HANDS = {Items.TORCH, Items.WOODEN_HOE, Items.STICK, Items.WOODEN_SHOVEL, Items.WOODEN_AXE};

    private Riot() {}

    private static String key(int site) { return "riot|" + site; }

    public static boolean active(Realm realm, int site) { return realm.flags.getOrDefault(key(site), 0) == 1; }

    // раз в секунду, работа раз в 5 секунд
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.RIOTS.get() || server.getTickCount() % 100 != 87) return;
        ServerLevel level = server.overworld();
        for (Site t : realm.sites) {
            if (t.state != Site.BUILT || t.type == SiteType.RUIN || t.colonyId < 0) continue;
            boolean on = active(realm, t.id);
            if (!on && t.unrest >= Cfg.RIOT_AT.get() + (Crown.law(realm, t, Crown.CURFEW) ? 15 : 0)) {
                realm.flags.put(key(t.id), 1);
                realm.flags.remove(key(t.id) + "|dead");
                realm.setDirty();
                on = true;
                KingdomsMod.LOG.info("Бунт в {}: недовольство {}", t.name, t.unrest);
                say(level, t, Component.translatable("cld_kingdoms.riot.start", t.name).withStyle(ChatFormatting.RED), 80);
            }
            if (!on) continue;
            if (t.unrest < Cfg.RIOT_END.get()) {
                end(level, realm, t, "cld_kingdoms.riot.calm");
                continue;
            }
            boolean near = false;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && t.dist(p.getX(), p.getZ()) < t.land() + 60) near = true;
            if (!near || !dev.cld.kingdoms.world.Chunks.ready(level, t.x >> 4, t.z >> 4)) continue;
            crowd(level, realm, t);
            // раз в минуту толпа кричит о своём
            if (server.getTickCount() % 1200 < 100) {
                Kingdom k = realm.kingdom(t.kingdom);
                String cry = realm.flags.getOrDefault("famine" + t.kingdom, 0) > 0 ? "bread" : k != null && k.tax > 15 ? "tax" : "ruler";
                say(level, t, Component.translatable("cld_kingdoms.riot.cry." + cry).withStyle(ChatFormatting.GOLD), 20);
            }
        }
    }

    private static void say(ServerLevel level, Site t, Component msg, int beyond) {
        for (ServerPlayer p : level.players()) if (t.dist(p.getX(), p.getZ()) < t.land() + beyond) p.sendSystemMessage(msg);
    }

    private static AABB box(Site t) { return new AABB(t.x - 160, -64, t.z - 160, t.x + 160, 640, t.z + 160); }

    private static void crowd(ServerLevel level, Realm realm, Site t) {
        Kingdom k = realm.kingdom(t.kingdom);
        if (k == null) return;
        int dead = realm.flags.getOrDefault(key(t.id) + "|dead", 0);
        // запрет оружия: на площадь выходит вдвое меньше людей
        int want = (Crown.law(realm, t, Crown.ARMS) ? Math.max(2, Cfg.RIOT_MEN.get() / 2) : Cfg.RIOT_MEN.get()) - dead;
        var have = level.getEntitiesOfClass(Soldier.class, box(t), s -> s.duty == Soldier.RIOT && s.getPersistentData().getInt(TAG) == t.id + 1);
        boolean lead = false;
        for (Soldier s : have) if (s.getPersistentData().getBoolean(LEAD)) lead = true;
        for (int i = have.size(); i < want; i++) {
            int x = t.x - 6 + (i * 5) % 13, z = t.z - 5 + (i * 7) % 11;
            BlockPos pos = Squad.free(level, new BlockPos(x, Stamp.ground(level, x, z) + 1, z));
            Soldier s = Squad.spawn(level, pos, k, null, 1);
            if (s == null) continue;
            s.duty = Soldier.RIOT;
            s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(HANDS[(i + t.id) % HANDS.length]));
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) s.setItemSlot(slot, ItemStack.EMPTY);
            s.getPersistentData().putInt(TAG, t.id + 1);
            if (!lead) {
                lead = true;
                s.getPersistentData().putBoolean(LEAD, true);
                s.garb = Soldier.G_LEAD;
                s.setCustomName(Component.translatable("cld_kingdoms.riot.leader"));
            } else s.setCustomName(Component.translatable("cld_kingdoms.riot.man"));
            s.setOrder(Soldier.GUARD);
        }
    }

    private static void end(ServerLevel level, Realm realm, Site t, String msg) {
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, box(t), s -> s.duty == Soldier.RIOT && s.getPersistentData().getInt(TAG) == t.id + 1)) s.discard();
        realm.flags.remove(key(t.id));
        realm.flags.remove(key(t.id) + "|dead");
        realm.setDirty();
        KingdomsMod.LOG.info("Бунт в {} кончился: недовольство {}", t.name, t.unrest);
        say(level, t, Component.translatable(msg, t.name).withStyle(ChatFormatting.GREEN), 80);
    }

    public static void onDeath(ServerLevel level, Soldier s, Entity killer) {
        int site = s.getPersistentData().getInt(TAG) - 1;
        Realm realm = Realm.get(level.getServer());
        Site t = realm.site(site);
        if (t == null || !active(realm, site)) return;
        // страже толпу быстро не разогнать: на место павшего выходит другой, недовольство спадает понемногу.
        // Бойцы игрока и он сам разгоняют всерьёз, но любви это не прибавляет
        ServerPlayer by = killer instanceof ServerPlayer p ? p : killer instanceof Soldier o && o.owner() != null ? level.getServer().getPlayerList().getPlayer(o.owner()) : null;
        if (by == null) {
            t.unrest = Math.max(0, t.unrest - 1);
            realm.setDirty();
            return;
        }
        int dead = realm.flags.merge(key(site) + "|dead", 1, Integer::sum);
        t.unrest = Math.max(0, t.unrest - 3);
        realm.addRep(by.getUUID(), t.id, -3);
        realm.setDirty();
        if (dead >= Cfg.RIOT_MEN.get()) {
            t.unrest = Math.min(t.unrest, Cfg.RIOT_END.get() - 5);
            end(level, realm, t, "cld_kingdoms.riot.crushed");
        }
    }

    // разговор с зачинщиком: хлеб или изумруды унимают толпу
    public static boolean talk(ServerPlayer p, Soldier s) {
        if (!s.getPersistentData().getBoolean(LEAD)) return false;
        ServerLevel level = p.serverLevel();
        Realm realm = Realm.get(level.getServer());
        Site t = realm.site(s.getPersistentData().getInt(TAG) - 1);
        if (t == null || !active(realm, t.id)) return false;
        ItemStack hand = p.getMainHandItem();
        int bread = Cfg.RIOT_BREAD.get(), gift = Cfg.RIOT_GIFT.get();
        boolean food = hand.is(Items.BREAD) && hand.getCount() >= bread, coin = hand.is(Items.EMERALD) && hand.getCount() >= gift;
        if (!food && !coin) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.riot.ask", bread, gift).withStyle(ChatFormatting.GOLD));
            return true;
        }
        hand.shrink(food ? bread : gift);
        t.unrest = Math.max(0, t.unrest - 30);
        realm.addRep(p.getUUID(), t.id, 6);
        realm.setDirty();
        if (t.unrest < Cfg.RIOT_END.get()) end(level, realm, t, "cld_kingdoms.riot.fed");
        else p.sendSystemMessage(Component.translatable("cld_kingdoms.riot.more", t.unrest).withStyle(ChatFormatting.GOLD));
        return true;
    }

    // для проверок: недовольство до предела
    public static void debug(Realm realm, Site t) {
        t.unrest = 100;
        realm.setDirty();
    }
}
