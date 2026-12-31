package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Monument;
import dev.cld.kingdoms.world.Names;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

// Жизнь памятников по анкете механик (ответы 143-146): стражу можно подкупить или усыпить,
// смотритель с именем рассказывает о памятнике и даёт задание, за него один особый предмет с эффектом,
// в руинах памятников нечисть и клад под завалом.
public final class Wonders {
    private Wonders() {}

    private static final String BLIND = "cld_blind", SLEEP = "cld_sleep", TAG = "cld_wonder", MOB = "cld_kruin";

    // предмет и эффект каждого памятника, порядок как в Monument.KINDS
    private static final Item[] ITEM = {Items.AMETHYST_SHARD, Items.TRIPWIRE_HOOK, Items.IRON_SWORD, Items.BRICK, Items.PRISMARINE_SHARD, Items.STICK};

    private static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect(int i) {
        return switch (i) {
            case 0 -> MobEffects.REGENERATION;
            case 1 -> MobEffects.DAMAGE_RESISTANCE;
            case 2 -> MobEffects.DAMAGE_BOOST;
            case 3 -> MobEffects.FIRE_RESISTANCE;
            case 4 -> MobEffects.LUCK;
            default -> MobEffects.MOVEMENT_SPEED;
        };
    }

    private static int index(String kind) {
        for (int i = 0; i < Monument.KINDS.length; i++) if (Monument.KINDS[i].key().equals(kind)) return i;
        return -1;
    }

    public static boolean blind(Entity e) {
        return e.getPersistentData().getLong(BLIND) > e.level().getGameTime();
    }

    private static net.minecraft.network.chat.MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms.wonder." + key, args); }

    public static ItemStack relic(String kind) {
        int i = index(kind);
        if (i < 0) return ItemStack.EMPTY;
        ItemStack st = new ItemStack(ITEM[i]);
        CompoundTag t = new CompoundTag();
        t.putString(TAG, kind);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        st.set(DataComponents.ITEM_NAME, tr("item." + kind));
        st.set(DataComponents.LORE, new ItemLore(List.of(tr("item_lore." + kind).withStyle(ChatFormatting.GRAY), tr("item_use").withStyle(ChatFormatting.DARK_GRAY))));
        st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        st.set(DataComponents.RARITY, Rarity.EPIC);
        st.set(DataComponents.MAX_STACK_SIZE, 1);
        return st;
    }

    public static String keeperName(Kingdom k, Monument m) {
        return Names.person(k.nation, k.seed * 131 + m.id * 7919L + 5, false);
    }

    private static String flag(ServerPlayer p, Monument m) { return p.getUUID() + "|mkeep|" + m.id; }

    private static ItemStack ask(Kingdom k) { return new ItemStack(k.nation.brick, Cfg.WONDER_ASK.get()); }

    // разговор со смотрителем и стражем
    public static boolean talk(ServerPlayer p, Soldier s) {
        Realm realm = Realm.get(p.serverLevel());
        Monument m = null;
        for (Monument o : realm.monuments) if (o.id == s.road) m = o;
        Kingdom k = m == null ? null : realm.kingdom(m.kingdom);
        if (k == null || !Cfg.WONDERS.get()) return false;
        ItemStack hand = p.getMainHandItem();
        if (s.ref != 0) {
            // страж: за изумруды отворачивается на сутки и кражи не видит
            if (s.getPersistentData().getLong(SLEEP) > 0) return true;
            int bribe = Cfg.WONDER_BRIBE.get();
            if (blind(s)) {
                p.sendSystemMessage(tr("guard_paid").withStyle(ChatFormatting.GRAY));
            } else if (hand.is(Items.EMERALD) && hand.getCount() >= bribe) {
                hand.shrink(bribe);
                s.getPersistentData().putLong(BLIND, p.level().getGameTime() + 24000L);
                dev.cld.kingdoms.story.Story.deed(p, "bribe");
                p.sendSystemMessage(tr("guard_bribed").withStyle(ChatFormatting.GREEN));
            } else {
                p.sendSystemMessage(tr("guard_hi", bribe).withStyle(ChatFormatting.YELLOW));
            }
            return true;
        }
        String name = keeperName(k, m);
        int stage = realm.flags.getOrDefault(flag(p, m), 0);
        ItemStack ask = ask(k);
        if (stage == 0) {
            p.sendSystemMessage(tr("keeper_say", name, tr("lore." + m.kind + ".0")).withStyle(ChatFormatting.YELLOW));
            p.sendSystemMessage(tr("keeper_say", name, tr("lore." + m.kind + ".1")).withStyle(ChatFormatting.YELLOW));
            p.sendSystemMessage(tr("keeper_task", name, ask.getCount(), ask.getHoverName()).withStyle(ChatFormatting.GOLD));
            realm.flags.put(flag(p, m), 1);
            realm.setDirty();
            return true;
        }
        if (stage == 1) {
            if (p.getInventory().countItem(ask.getItem()) < ask.getCount()) {
                p.sendSystemMessage(tr("keeper_wait", name, ask.getCount(), ask.getHoverName()).withStyle(ChatFormatting.YELLOW));
                return true;
            }
            int left = ask.getCount();
            for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
                ItemStack it = p.getInventory().getItem(i);
                if (!it.is(ask.getItem())) continue;
                int take = Math.min(left, it.getCount());
                it.shrink(take);
                left -= take;
            }
            ItemStack gift = relic(m.kind);
            if (!p.getInventory().add(gift)) p.drop(gift, false);
            dev.cld.kingdoms.story.Story.deed(p, "relic");
            realm.flags.put(flag(p, m), 2);
            realm.addHonor(p.getUUID(), 3);
            realm.setDirty();
            p.sendSystemMessage(tr("keeper_done", name, tr("item." + m.kind)).withStyle(ChatFormatting.GREEN));
            return true;
        }
        p.sendSystemMessage(tr("keeper_say", name, tr("lore." + m.kind + "." + p.getRandom().nextInt(2))).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    // раз в секунду: сон стражи и руины
    public static void second(ServerLevel level, Realm realm, java.util.Collection<Soldier> posts) {
        if (!Cfg.WONDERS.get()) return;
        long now = level.getGameTime();
        for (Soldier s : posts) {
            if (s.ref == 0 || !s.isAlive()) continue;
            CompoundTag d = s.getPersistentData();
            long until = d.getLong(SLEEP);
            if (until == 0) {
                // сонное зелье: слабость или медлительность, брошенные в стража, валят его на две минуты
                if (!s.hasEffect(MobEffects.WEAKNESS) && !s.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) continue;
                s.removeEffect(MobEffects.WEAKNESS);
                s.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                d.putLong(SLEEP, now + Cfg.WONDER_SLEEP.get() * 20L);
                d.putLong(BLIND, Math.max(d.getLong(BLIND), now + Cfg.WONDER_SLEEP.get() * 20L));
                d.putFloat("cld_sleep_hp", s.getHealth());
                s.setTarget(null);
                s.setNoAi(true);
                s.setPose(Pose.SLEEPING);
            } else if (now >= until || s.getHealth() < d.getFloat("cld_sleep_hp") - 0.01f) {
                // удар будит, и подкуп после него уже не в счёт
                if (now < until) d.remove(BLIND);
                d.remove(SLEEP);
                s.setNoAi(false);
                s.setPose(Pose.STANDING);
            }
        }
        for (Monument m : realm.monuments) {
            if (!m.ruin || m.cave || m.state != Monument.BUILT) continue;
            Monument.Kind k = m.kind();
            if (k == null) continue;
            ServerPlayer near = null;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && m.inside(p.getX(), p.getZ(), 24)) near = p;
            if (near == null) continue;
            treasure(level, realm, m, near);
            haunt(level, realm, m, k, near, now);
        }
    }

    // клад под завалом: сундук на два блока ниже пола у середины руин, сверху куча камней
    private static void treasure(ServerLevel level, Realm realm, Monument m, ServerPlayer p) {
        String key = "mtreasure|" + m.id;
        if (realm.flags.containsKey(key)) return;
        int bx = 0, bz = 0, by = Integer.MAX_VALUE;
        for (int dx = -6; dx <= 6; dx += 2) {
            for (int dz = -6; dz <= 6; dz += 2) {
                if (!dev.cld.kingdoms.world.Chunks.ready(level, (m.x + dx) >> 4, (m.z + dz) >> 4)) return;
                int y = Stamp.ground(level, m.x + dx, m.z + dz);
                if (y < by) {
                    by = y;
                    bx = m.x + dx;
                    bz = m.z + dz;
                }
            }
        }
        BlockPos chest = new BlockPos(bx, by - 2, bz);
        if (!level.getFluidState(chest.above(2)).isEmpty()) {
            realm.flags.put(key, 2);
            return;
        }
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2);
        if (level.getBlockEntity(chest) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c) {
            c.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON, m.id * 7919L + 31);
        }
        level.setBlock(chest.above(), Blocks.COBBLESTONE.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int top = Stamp.ground(level, bx + dx, bz + dz);
                if (top > by + 1) continue;
                int h = dx == 0 && dz == 0 ? 2 : Math.floorMod(dx * 5 + dz * 3 + m.id, 3) == 0 ? 0 : 1;
                for (int i = 1; i <= h; i++) {
                    BlockState st = (dx + dz + i) % 2 == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
                    level.setBlock(new BlockPos(bx + dx, top + i, bz + dz), st, 2);
                }
            }
        }
        realm.flags.put(key, 1);
        realm.flags.put(key + "|x", bx);
        realm.flags.put(key + "|y", by - 2);
        realm.flags.put(key + "|z", bz);
        realm.setDirty();
        p.sendSystemMessage(tr("ruin_hint").withStyle(ChatFormatting.GRAY));
    }

    // нечисть в руинах: понемногу, пока игрок внутри, не больше предела за сутки
    private static void haunt(ServerLevel level, Realm realm, Monument m, Monument.Kind k, ServerPlayer p, long now) {
        if (p.isCreative() || now / 20 % 8 != 0) return;
        int max = Cfg.WONDER_MOBS.get();
        if (max <= 0 || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        String key = "mhaunt|" + m.id, dkey = key + "|d";
        int day = (int) (level.getDayTime() / 24000L);
        if (realm.flags.getOrDefault(dkey, -1) != day) {
            realm.flags.put(dkey, day);
            realm.flags.put(key, 0);
        }
        int done = realm.flags.getOrDefault(key, 0);
        if (done >= max * 2) return;
        var box = new net.minecraft.world.phys.AABB(m.x0(), m.y - 20, m.z0(), m.x0() + k.w(), m.y + 60, m.z0() + k.d());
        // считаем и тех, кто ушёл за игроком за ограду
        int alive = level.getEntitiesOfClass(Mob.class, box.inflate(32, 0, 32), e -> e.getTags().contains(MOB)).size();
        if (alive >= max) return;
        var rnd = p.getRandom();
        for (int t = 0; t < 8; t++) {
            int x = m.x0() + 2 + rnd.nextInt(Math.max(1, k.w() - 4)), z = m.z0() + 2 + rnd.nextInt(Math.max(1, k.d() - 4));
            if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) continue;
            int y = Stamp.ground(level, x, z) + 1;
            BlockPos at = new BlockPos(x, y, z);
            if (p.distanceToSqr(x + 0.5, y, z + 0.5) < 100 || !level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir() || !level.getFluidState(at.below()).isEmpty()) continue;
            Nation n = k.nation();
            boolean bones = rnd.nextInt(3) == 0;
            EntityType<? extends Mob> type = n == Nation.DESERT ? (bones ? EntityType.SKELETON : EntityType.HUSK) : n == Nation.NORTH ? (bones ? EntityType.STRAY : EntityType.ZOMBIE) : (bones ? EntityType.SKELETON : EntityType.ZOMBIE);
            Mob mob = type.create(level);
            if (mob == null) return;
            mob.moveTo(x + 0.5, y, z + 0.5, rnd.nextFloat() * 360f, 0f);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            // шлем, чтобы не сгорали днём
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            mob.setDropChance(EquipmentSlot.HEAD, 0f);
            mob.addTag(MOB);
            level.addFreshEntity(mob);
            realm.flags.put(key, done + 1);
            realm.setDirty();
            return;
        }
    }

    // раз в пять секунд: особые предметы памятников дают эффект, пока лежат у игрока
    public static void relics(ServerLevel level) {
        if (!Cfg.WONDERS.get()) return;
        for (ServerPlayer p : level.players()) {
            int seen = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack it = p.getInventory().getItem(i);
                if (it.isEmpty() || !it.has(DataComponents.CUSTOM_DATA)) continue;
                CustomData d = it.get(DataComponents.CUSTOM_DATA);
                if (d == null || !d.contains(TAG)) continue;
                int k = index(d.copyTag().getString(TAG));
                if (k < 0 || (seen & 1 << k) != 0) continue;
                seen |= 1 << k;
                p.addEffect(new MobEffectInstance(effect(k), 260, 0, true, false, true));
            }
        }
    }

    // для проверок: что с памятником и игроком
    public static String report(ServerLevel level, Realm realm, ServerPlayer p) {
        Monument best = null;
        for (Monument m : realm.monuments) if (m.state == Monument.BUILT && !m.cave && (best == null || m.dist(p.getX(), p.getZ()) < best.dist(p.getX(), p.getZ()))) best = m;
        if (best == null) return "wonder: none built";
        String key = "mtreasure|" + best.id;
        Kingdom k = realm.kingdom(best.kingdom);
        return "wonder: " + best.kind + (best.ruin ? " ruin" : "") + " id " + best.id + " at " + best.x + " " + best.z + ", keeper stage " + realm.flags.getOrDefault(flag(p, best), 0)
                + (k == null ? "" : ", keeper " + keeperName(k, best) + ", ask " + ask(k).getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ask(k).getItem()))
                + ", treasure " + realm.flags.getOrDefault(key, 0) + " at " + realm.flags.getOrDefault(key + "|x", 0) + " " + realm.flags.getOrDefault(key + "|y", 0) + " " + realm.flags.getOrDefault(key + "|z", 0)
                + ", haunt " + realm.flags.getOrDefault("mhaunt|" + best.id, 0);
    }
}
