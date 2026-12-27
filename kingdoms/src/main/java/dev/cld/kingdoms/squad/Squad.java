package dev.cld.kingdoms.squad;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.quest.Quests;
import dev.cld.kingdoms.war.Sim;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

// Дружина игрока: сколько бойцов даёт ранг, набор у капитана стражи, приказы из меню.
public final class Squad {
    private Squad() {}

    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, KingdomsMod.NS);
    public static final DeferredHolder<EntityType<?>, EntityType<Soldier>> SOLDIER = TYPES.register("soldier",
            () -> EntityType.Builder.<Soldier>of(Soldier::new, MobCategory.MISC).sized(0.6f, 1.8f).clientTrackingRange(10).build("soldier"));

    // цвет накидки по народу: север, срединные земли, пустыня
    private static final int[] COLORS = {0x3AB3DA, 0xB02E26, 0xF9801D};

    public static void init(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(SOLDIER.get(), Soldier.attrs().build()));
    }

    private static String key(UUID p) { return p + "|squad"; }

    public static int count(Realm realm, UUID p) { return realm.flags.getOrDefault(key(p), 0); }

    // размер отряда по лучшему рангу (ответ 95): рыцарь 5, советник 10, король 20
    public static int limit(Realm realm, UUID p) {
        if (!Cfg.SQUADS.get()) return 0;
        int best = 0;
        var m = realm.ranks.get(p);
        if (m != null) for (int[] r : m.values()) best = Math.max(best, r[0]);
        if (dev.cld.kingdoms.war.Players.sovereign(realm, p)) return Cfg.SQUAD_KING.get();
        for (Kingdom k : realm.kingdoms) if (p.equals(k.player)) return Cfg.SQUAD_KING.get() + dev.cld.kingdoms.war.Crown.extraSquad(realm, p);
        return best >= 7 ? Cfg.SQUAD_COUNCIL.get() : best >= 6 ? Cfg.SQUAD_KNIGHT.get() : 0;
    }

    public static Soldier spawn(ServerLevel level, BlockPos pos, Kingdom k, UUID owner, int lvl) {
        Soldier s = SOLDIER.get().create(level);
        if (s == null) return null;
        s.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        Nation n = k == null ? Nation.MIDLAND : k.nation;
        s.setKingdom(k == null ? -1 : k.id, n.ordinal());
        s.setOwner(owner);
        // чужие воины по сложности игры (ответ 178): на лёгкой слабее, на сложной сильнее
        if (owner == null && Cfg.HARDER.get()) {
            net.minecraft.world.Difficulty d = level.getDifficulty();
            lvl += d == net.minecraft.world.Difficulty.HARD ? 1 : d == net.minecraft.world.Difficulty.EASY ? -1 : 0;
        }
        s.setSoldierLevel(lvl);
        ItemStack coat = new ItemStack(Items.LEATHER_CHESTPLATE);
        coat.set(DataComponents.DYED_COLOR, new DyedItemColor(COLORS[n.ordinal()], false));
        s.setItemSlot(EquipmentSlot.CHEST, coat);
        s.setItemSlot(EquipmentSlot.HEAD, new ItemStack(lvl >= 3 ? Items.IRON_HELMET : Items.CHAINMAIL_HELMET));
        s.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
        s.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(n == Nation.NORTH ? Items.IRON_AXE : Items.IRON_SWORD));
        for (EquipmentSlot slot : EquipmentSlot.values()) s.setDropChance(slot, 0);
        if (owner != null) s.name();
        else s.setCustomName(Soldier.title(k));
        level.addFreshEntity(s);
        return s;
    }

    // свободная клетка рядом: пол под ногами и два блока воздуха, иначе боец задохнётся в стене
    public static BlockPos free(ServerLevel level, BlockPos around) {
        for (int n = 0; n < 24; n++) {
            BlockPos pos = around.offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4);
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos at = pos.above(dy);
                if (level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
                        && level.getFluidState(at).isEmpty() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) return at;
            }
        }
        return around;
    }

    private static String mercKey(UUID p) { return p + "|mercs"; }

    // наёмники (ответ 129): за изумруды и без ранга, идут в ту же дружину
    public static MutableComponent mercenary(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k, boolean pay) {
        int have = realm.flags.getOrDefault(mercKey(p.getUUID()), 0), max = Cfg.MERC_MAX.get(), price = Cfg.MERC_PRICE.get();
        if (have >= max) return Component.translatable("cld_kingdoms.talk.merc.full", have);
        if (!pay) return Component.translatable("cld_kingdoms.talk.merc.offer", price, max - have);
        if (!p.isCreative()) {
            if (dev.cld.kingdoms.law.Law.emeralds(p) < price) return Component.translatable("cld_kingdoms.talk.merc.poor", price);
            dev.cld.kingdoms.law.Law.take(p, price);
        }
        Soldier s = spawn(level, free(level, p.blockPosition()), k, p.getUUID(), 2);
        if (s != null) {
            s.merc = true;
            s.setCustomName(Component.translatable("cld_kingdoms.squad.merc"));
        }
        realm.flags.put(mercKey(p.getUUID()), have + 1);
        realm.flags.merge(key(p.getUUID()), 1, Integer::sum);
        realm.setDirty();
        Sim.info(p);
        return Component.translatable("cld_kingdoms.talk.merc.done", have + 1, max);
    }

    // капитан стражи даёт людей по рангу, жалованье им платит держава (ответ 127)
    public static MutableComponent hire(ServerLevel level, Realm realm, ServerPlayer p, Kingdom k) {
        int limit = limit(realm, p.getUUID()), have = count(realm, p.getUUID());
        if (limit == 0) return Component.translatable("cld_kingdoms.talk.squad.low", Component.translatable("cld_kingdoms.rank.6"));
        if (have >= limit) return Component.translatable("cld_kingdoms.talk.squad.full", have, limit);
        int n = limit - have;
        for (int i = 0; i < n; i++) {
            BlockPos pos = free(level, p.blockPosition());
            Soldier s = spawn(level, pos, k, p.getUUID(), 1);
            // первый в дружине несёт знамя игрока (ответ 151)
            ItemStack crest = have == 0 && i == 0 ? dev.cld.kingdoms.trade.Estate.crest(p) : ItemStack.EMPTY;
            if (s != null && !crest.isEmpty()) s.setItemSlot(EquipmentSlot.HEAD, crest);
        }
        realm.flags.put(key(p.getUUID()), limit);
        realm.setDirty();
        Sim.info(p);
        return Component.translatable("cld_kingdoms.talk.squad.given", n, limit);
    }

    static void lost(ServerLevel level, UUID owner, Soldier s) {
        Realm realm = Realm.get(level.getServer());
        realm.flags.put(key(owner), Math.max(0, count(realm, owner) - 1));
        if (s.merc) realm.flags.put(mercKey(owner), Math.max(0, realm.flags.getOrDefault(mercKey(owner), 0) - 1));
        realm.setDirty();
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(owner);
        if (p != null) {
            p.sendSystemMessage(Component.translatable("cld_kingdoms.squad.lost", count(realm, owner)).withStyle(ChatFormatting.GRAY));
            Sim.info(p);
        }
    }

    // приказ из меню: 0 за мной, 1 стоять, 2 охранять место, 3 распустить
    public static void order(ServerPlayer p, int order) {
        ServerLevel level = p.serverLevel();
        Realm realm = Realm.get(level);
        int n = 0;
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(64))) {
            if (!s.ownedBy(p)) continue;
            n++;
            if (order == 3) s.discard();
            else s.setOrder((byte) order);
        }
        if (order == 3) {
            // распущены все, и те, кто остался далеко: место в отряде свободно
            realm.flags.put(key(p.getUUID()), 0);
            realm.flags.remove(mercKey(p.getUUID()));
            realm.setDirty();
        }
        p.displayClientMessage(Component.translatable("cld_kingdoms.squad.order." + order, n), true);
        Sim.info(p);
        Quests.sync(p);
    }
}
