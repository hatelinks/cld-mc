package dev.cld.kingdoms.law;

import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.net.Net;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Арест и тюрьма по анкете механик (ответы 13-16): стража сначала требует сдаться,
// вещи узника лежат в бочках стражи, краденое забирают, у камеры ходит тюремщик, побег удваивает розыск
public final class Arrest {
    private Arrest() {}

    private static final String STOLEN = "cld_stolen";

    // требование сдаться: держава, поселение с камерой или -1, стражник, срок ответа
    private record Demand(int kingdom, int site, int guard, long deadline) {}

    private static final Map<UUID, Demand> DEMANDS = new HashMap<>();
    private static final Map<Integer, Soldier> JAILERS = new HashMap<>();
    private static final Map<Integer, Long> JAILER_END = new HashMap<>();
    private static final Map<UUID, Long> RUN_HUNT = new HashMap<>();
    private static final Map<UUID, Map<Item, Integer>> SNAP = new HashMap<>();

    public static void clear() {
        DEMANDS.clear();
        JAILERS.clear();
        JAILER_END.clear();
        RUN_HUNT.clear();
        SNAP.clear();
    }

    private static String fightKey(UUID p, int kingdom) { return p + "|lawfight" + kingdom; }

    private static String runKey(UUID p, int kingdom) { return p + "|lawrun" + kingdom; }

    private static String extraKey(UUID p, int kingdom) { return p + "|lawextra" + kingdom; }

    // стража бьёт только того, кто отказался сдаться или сбежал
    public static boolean fighting(Realm realm, UUID p, int kingdom) {
        if (realm.debt(p, kingdom) < Cfg.WANTED_DEBT.get()) return false;
        return !Cfg.ARREST.get() || realm.flags.containsKey(fightKey(p, kingdom));
    }

    // долг ниже порога розыска: старый отказ забыт
    static void calm(Realm realm, UUID p, int kingdom) {
        if (realm.debt(p, kingdom) >= Cfg.WANTED_DEBT.get()) return;
        if (realm.flags.remove(fightKey(p, kingdom)) != null) realm.setDirty();
        if (realm.debt(p, kingdom) <= 0) {
            realm.flags.remove(runKey(p, kingdom));
            realm.flags.remove(extraKey(p, kingdom));
        }
    }

    private static boolean serves(LivingEntity e, int kingdom) {
        if (e instanceof Soldier s) return s.kingdom() == kingdom && s.owner() == null;
        if (e instanceof AbstractEntityCitizen c) {
            Site site = Law.siteOf(c);
            return site != null && site.kingdom == kingdom;
        }
        return false;
    }

    static void tick(ServerLevel level, Realm realm) {
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            Demand d = DEMANDS.get(p.getUUID());
            if (d != null) {
                var g = level.getEntity(d.guard);
                if (realm.debt(p.getUUID(), d.kingdom) < Cfg.WANTED_DEBT.get() || realm.jailed.containsKey(p.getUUID())) DEMANDS.remove(p.getUUID());
                else if (g == null || !g.isAlive() || g.distanceToSqr(p) > 24 * 24 || now > d.deadline) resist(realm, p, d.kingdom, "law.resist_ran");
                continue;
            }
            if (!Cfg.ARREST.get() || p.isCreative() || p.isSpectator() || !p.isAlive() || realm.jailed.containsKey(p.getUUID())) continue;
            Map<Integer, Integer> debts = realm.debts.get(p.getUUID());
            if (debts == null) continue;
            for (var e : debts.entrySet()) {
                int kingdom = e.getKey();
                if (e.getValue() < Cfg.WANTED_DEBT.get() || fighting(realm, p.getUUID(), kingdom)) continue;
                List<LivingEntity> guards = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(10, 5, 10),
                        g -> g.isAlive() && Law.guard(g) && serves(g, kingdom) && g.hasLineOfSight(p));
                if (guards.isEmpty()) continue;
                demand(level, realm, p, kingdom, guards.get(0));
                break;
            }
        }
        jailers(level, realm, now);
        if (now % 200 == 0) cool(level, realm, now);
    }

    private static void demand(ServerLevel level, Realm realm, ServerPlayer p, int kingdom, LivingEntity guard) {
        Kingdom k = realm.kingdom(kingdom);
        if (k == null) return;
        // камера есть только в построенном поселении державы
        Site cell = null;
        double best = Double.MAX_VALUE;
        for (Site s : realm.sites) {
            if (s.kingdom != kingdom || s.colonyId < 0) continue;
            double dist = s.dist(p.getX(), p.getZ());
            if (dist < best) {
                best = dist;
                cell = s;
            }
        }
        if (cell != null && (best > 600 || !Cfg.JAIL.get())) cell = null;
        DEMANDS.put(p.getUUID(), new Demand(kingdom, cell == null ? -1 : cell.id, guard.getId(), level.getGameTime() + Cfg.ARREST_SECONDS.get() * 20L));
        if (guard instanceof Mob m) {
            m.getNavigation().stop();
            m.getLookControl().setLookAt(p);
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Cfg.ARREST_SECONDS.get() * 20, 10, false, false, false));
        }
        int debt = realm.debt(p.getUUID(), kingdom);
        p.sendSystemMessage(Law.tr("law.demand_chat", k.name, Cfg.ARREST_SECONDS.get()).withStyle(ChatFormatting.RED));
        open(p, guard.getId(), guard.getName(), Law.tr("law.demand", debt, k.name, Cfg.ARREST_SECONDS.get()), debt, cell != null, true);
    }

    private static void open(ServerPlayer p, int guard, Component name, Component text, int debt, boolean cell, boolean pay) {
        List<String> topics = new ArrayList<>();
        if (pay) topics.add("arrest_pay");
        if (cell) topics.add("arrest_cell");
        topics.add("arrest_fight");
        Net.send(p, new Net.TalkOpen(guard, name, Component.empty(), text, debt, topics));
    }

    // ответ игрока в окне стражника
    public static void answer(ServerPlayer p, String topic) {
        Demand d = DEMANDS.get(p.getUUID());
        if (d == null) {
            p.closeContainer();
            return;
        }
        ServerLevel level = p.serverLevel();
        Realm realm = Realm.get(level);
        switch (topic) {
            case "arrest_pay" -> {
                int left = Law.emeralds(p) > 0 ? Law.pay(p, realm, d.kingdom) : realm.debt(p.getUUID(), d.kingdom);
                if (left <= 0 || left < Cfg.WANTED_DEBT.get()) {
                    DEMANDS.remove(p.getUUID());
                    p.closeContainer();
                    return;
                }
                var g = level.getEntity(d.guard);
                open(p, d.guard, g == null ? Component.empty() : g.getName(), Law.tr("law.demand_poor", left), left, d.site >= 0, false);
            }
            case "arrest_cell" -> {
                Site site = realm.site(d.site);
                DEMANDS.remove(p.getUUID());
                p.closeContainer();
                if (site == null) return;
                p.sendSystemMessage(Law.tr("law.surrender").withStyle(ChatFormatting.GOLD));
                Law.jail(level, realm, p, site);
            }
            default -> {
                p.closeContainer();
                resist(realm, p, d.kingdom, "law.resist");
            }
        }
    }

    private static void resist(Realm realm, ServerPlayer p, int kingdom, String key) {
        DEMANDS.remove(p.getUUID());
        realm.flags.put(fightKey(p.getUUID(), kingdom), 1);
        realm.setDirty();
        Law.sync(p, realm, kingdom);
        p.sendSystemMessage(Law.tr(key).withStyle(ChatFormatting.RED));
    }

    // краденое: что прибавилось в инвентаре, пока был открыт чужой сундук
    static void snapshot(ServerPlayer p) {
        SNAP.put(p.getUUID(), counts(p));
    }

    private static Map<Item, Integer> counts(ServerPlayer p) {
        Map<Item, Integer> m = new HashMap<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && !stolen(s)) m.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        return m;
    }

    public static boolean stolen(ItemStack s) {
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.contains(STOLEN);
    }

    static void markStolen(ServerPlayer p, int kingdom, boolean taken) {
        Map<Item, Integer> before = SNAP.remove(p.getUUID());
        if (before == null || !taken || !Cfg.STOLEN_MARK.get()) return;
        var inv = p.getInventory();
        for (var e : counts(p).entrySet()) {
            int more = e.getValue() - before.getOrDefault(e.getKey(), 0);
            for (int i = 0; i < inv.getContainerSize() && more > 0; i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty() || s.getItem() != e.getKey() || stolen(s)) continue;
                int n = Math.min(more, s.getCount());
                more -= n;
                if (n == s.getCount()) {
                    tag(s, kingdom);
                    continue;
                }
                s.shrink(n);
                ItemStack part = s.copyWithCount(n);
                tag(part, kingdom);
                if (!inv.add(part)) p.drop(part, false);
            }
        }
    }

    private static void tag(ItemStack s, int kingdom) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(STOLEN, kingdom));
        s.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("cld_kingdoms.law.stolen_tag").withStyle(ChatFormatting.DARK_RED))));
    }

    private static BlockPos[] stash(BlockPos c) { return new BlockPos[]{c.offset(3, 1, 0), c.offset(3, 1, 1)}; }

    // вещи узника уходят в бочки стражи у камеры, краденое забирают совсем, отмычку не находят
    static void takeThings(ServerLevel level, ServerPlayer p, BlockPos c) {
        if (!Cfg.JAIL_STASH.get()) return;
        List<Container> boxes = new ArrayList<>();
        for (BlockPos b : stash(c)) {
            if (!level.getBlockState(b).is(Blocks.BARREL)) level.setBlock(b, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(b) instanceof Container box) boxes.add(box);
        }
        var inv = p.getInventory();
        Item pick = Law.lockpick();
        int gone = 0, kept = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || s.is(pick)) continue;
            if (stolen(s)) {
                gone += s.getCount();
                inv.setItem(i, ItemStack.EMPTY);
                continue;
            }
            ItemStack rest = s;
            for (Container box : boxes) {
                if (rest.isEmpty()) break;
                rest = HopperBlockEntity.addItem(null, box, rest, null);
            }
            inv.setItem(i, rest);
            kept++;
        }
        if (kept > 0) p.sendSystemMessage(Law.tr("law.stash").withStyle(ChatFormatting.GRAY));
        if (gone > 0) p.sendSystemMessage(Law.tr("law.confiscated", gone).withStyle(ChatFormatting.GOLD));
    }

    // вернуть вещи из бочек: все при выходе или только изумруды для выкупа
    static void giveBack(ServerLevel level, ServerPlayer p, BlockPos c, boolean emeraldsOnly) {
        if (!Cfg.JAIL_STASH.get()) return;
        for (BlockPos b : stash(c)) {
            if (!(level.getBlockEntity(b) instanceof Container box)) continue;
            boolean empty = true;
            for (int i = 0; i < box.getContainerSize(); i++) {
                ItemStack s = box.getItem(i);
                if (s.isEmpty()) continue;
                if (emeraldsOnly && !s.is(Items.EMERALD)) {
                    empty = false;
                    continue;
                }
                box.setItem(i, ItemStack.EMPTY);
                if (!p.getInventory().add(s)) p.drop(s, false);
            }
            if (empty && !emeraldsOnly) level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    // клик по бочке стражи: хозяин сразу получает свои вещи. Права колонии тут не спрашиваем:
    // беглец для неё враг, и MineColonies бочку ему не откроет
    public static void onStash(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !Cfg.JAIL_STASH.get()) return;
        ServerLevel level = p.serverLevel();
        if (!level.getBlockState(e.getPos()).is(Blocks.BARREL)) return;
        Realm realm = Realm.get(level);
        Site site = realm.at(e.getPos().getX(), e.getPos().getZ());
        if (site == null || site.cellY == Site.NO_CELL || realm.jailed.containsKey(p.getUUID())) return;
        BlockPos c = Law.cell(level, realm, site);
        boolean ours = false;
        for (BlockPos b : stash(c)) ours |= b.equals(e.getPos());
        if (!ours) return;
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        giveBack(level, p, c, false);
        p.sendSystemMessage(Law.tr("law.stash_back").withStyle(ChatFormatting.GREEN));
    }

    // тюремщик ходит от двери камеры к площади и обратно, пока в камере кто-то сидит
    private static void jailers(ServerLevel level, Realm realm, long now) {
        if (!Cfg.JAILER.get()) return;
        for (var e : realm.jailed.entrySet()) {
            int id = (int) e.getValue()[0];
            Site site = realm.site(id);
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            if (site == null || p == null || site.cellY == Site.NO_CELL || p.level() != level) continue;
            Soldier have = JAILERS.get(id);
            if (have != null && have.isAlive()) continue;
            Kingdom k = realm.kingdomOf(site);
            BlockPos c = Law.cell(level, realm, site);
            Soldier s = Squad.spawn(level, c.offset(0, 1, 4), k, null, 2);
            if (s == null) continue;
            s.duty = Soldier.JAILER;
            s.road = id;
            s.setCustomName(Law.tr("law.jailer"));
            JAILERS.put(id, s);
            JAILER_END.remove(id);
            p.sendSystemMessage(Law.tr("law.jailer_hint").withStyle(ChatFormatting.GRAY));
        }
        for (var e : new HashMap<>(JAILERS).entrySet()) {
            Soldier s = e.getValue();
            int id = e.getKey();
            boolean busy = false;
            for (long[] cell : realm.jailed.values()) busy |= (int) cell[0] == id;
            if (busy && s.isAlive()) continue;
            Long end = JAILER_END.get(id);
            if (s.isAlive() && end != null && now < end) continue;
            if (s.isAlive()) s.discard();
            JAILERS.remove(id);
            JAILER_END.remove(id);
        }
    }

    public static void jailerStep(ServerLevel level, Soldier s) {
        if (s.getTarget() != null) return;
        Realm realm = Realm.get(level.getServer());
        Site site = realm.site(s.road);
        if (site == null || site.cellY == Site.NO_CELL) return;
        BlockPos c = Law.cell(level, realm, site);
        boolean atDoor = (level.getGameTime() / (Cfg.JAILER_ROUND.get() * 20L)) % 2 == 0;
        int x = atDoor ? c.getX() : c.getX() - 10, z = atDoor ? c.getZ() + 4 : c.getZ() - 2;
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4)) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        s.getNavigation().moveTo(x + 0.5, y, z + 0.5, 0.8);
    }

    // тюремщик рядом с дверью видит возню с замком
    static boolean jailerNear(int site, BlockPos door) {
        Soldier s = JAILERS.get(site);
        return s != null && s.isAlive() && s.distanceToSqr(door.getX() + 0.5, door.getY(), door.getZ() + 0.5) < 49;
    }

    // побег: розыск удвоен, стража бьёт без разговоров, охотники идут по следу
    static void escaped(ServerLevel level, Realm realm, ServerPlayer p, Site site) {
        UUID id = p.getUUID();
        int debt = realm.debt(id, site.kingdom);
        realm.setDebt(id, site.kingdom, debt * 2);
        realm.flags.merge(extraKey(id, site.kingdom), debt, Integer::sum);
        realm.flags.put(runKey(id, site.kingdom), (int) (level.getDayTime() / 24000L));
        realm.flags.put(fightKey(id, site.kingdom), 1);
        realm.setDirty();
        JAILER_END.put(site.id, level.getGameTime() + 1200L);
        RUN_HUNT.put(id, level.getGameTime() + 2400L);
        Law.sync(p, realm, site.kingdom);
        p.sendSystemMessage(Law.tr("law.escaped", debt * 2, Cfg.ESCAPE_DAYS.get()).withStyle(ChatFormatting.RED));
        KingdomsMod.LOG.info("{} сбежал из камеры города {}, долг {}", p.getGameProfile().getName(), site.name, debt * 2);
    }

    // через пару дней о побеге забывают: надбавка снята, охотники отстали
    private static void cool(ServerLevel level, Realm realm, long now) {
        int day = (int) (level.getDayTime() / 24000L);
        for (ServerPlayer p : level.players()) {
            UUID id = p.getUUID();
            boolean running = false;
            for (Kingdom k : realm.kingdoms) {
                Integer since = realm.flags.get(runKey(id, k.id));
                if (since == null) continue;
                if (day - since < Cfg.ESCAPE_DAYS.get() && realm.debt(id, k.id) > 0) {
                    running = true;
                    continue;
                }
                Integer extra = realm.flags.remove(extraKey(id, k.id));
                realm.flags.remove(runKey(id, k.id));
                int debt = realm.debt(id, k.id);
                if (extra != null && debt > 0) {
                    realm.setDebt(id, k.id, Math.max(1, debt - extra));
                    p.sendSystemMessage(Law.tr("law.cooled", k.name, realm.debt(id, k.id)).withStyle(ChatFormatting.GREEN));
                }
                realm.setDirty();
                Law.sync(p, realm, k.id);
            }
            if (!running) {
                RUN_HUNT.remove(id);
                continue;
            }
            Long next = RUN_HUNT.get(id);
            if (next == null) RUN_HUNT.put(id, now + 2400L);
            else if (now >= next && !p.isCreative() && !p.isSpectator() && !realm.jailed.containsKey(id) && realm.at(p.getX(), p.getZ()) == null) {
                RUN_HUNT.put(id, now + 12000L);
                Law.huntNow(p);
            }
        }
    }
}
