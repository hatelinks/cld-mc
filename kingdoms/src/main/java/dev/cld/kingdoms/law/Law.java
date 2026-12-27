package dev.cld.kingdoms.law;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityPlan;
import dev.cld.kingdoms.city.Colonies;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Realms;
import dev.cld.kingdoms.world.Site;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Закон городов NPC: штраф за кражу из сундуков города и за драку с жителями, розыск, камера.
// Ломать и ставить блоки можно свободно, это решение владельца.
public final class Law {
    private Law() {}

    private record Click(BlockPos pos, long tick) {}

    private record Opened(int site, int count) {}

    private static final Map<UUID, Click> CLICKS = new HashMap<>();
    private static final Map<UUID, Opened> OPENED = new HashMap<>();
    private static final Map<UUID, Long> BRAWL = new HashMap<>();
    // кто погиб в розыске и в каком поселении очнётся
    private static final Map<UUID, Integer> TO_CELL = new HashMap<>();
    private static final Map<UUID, int[]> JAIL_SOON = new HashMap<>();

    // дело игрока перед державой: кто видел его преступления и сколько за них начислено
    private static final class Case {
        final java.util.Set<UUID> seen = new java.util.HashSet<>();
        int amount;
    }

    private static final Map<UUID, Map<Integer, Case>> CASES = new HashMap<>();

    // свидетели: жители и бойцы рядом, которые не спят и видят игрока. Свои бойцы игрока не доносят
    private static void witnesses(ServerPlayer p, Case c) {
        double r = Cfg.WITNESS_RADIUS.get();
        for (net.minecraft.world.entity.LivingEntity e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(r, r / 2, r))) {
            if (!e.isAlive() || e.isSleeping() || e.distanceToSqr(p) > r * r) continue;
            boolean npc = e instanceof AbstractEntityCitizen ac ? siteOf(ac) != null
                    : e instanceof dev.cld.kingdoms.squad.Soldier so && !p.getUUID().equals(so.owner());
            if (npc && e.hasLineOfSight(p)) c.seen.add(e.getUUID());
        }
    }

    // свидетелей не осталось: начисленное по делу списывается, розыск уходит
    private static void settle(ServerPlayer p, Realm realm, int kingdom) {
        Map<Integer, Case> m = CASES.get(p.getUUID());
        Case c = m == null ? null : m.get(kingdom);
        if (c == null || !c.seen.isEmpty()) return;
        m.remove(kingdom);
        Kingdom k = realm.kingdom(kingdom);
        int debt = realm.debt(p.getUUID(), kingdom);
        int off = Math.min(debt, c.amount);
        if (off <= 0 || k == null) return;
        realm.setDebt(p.getUUID(), kingdom, debt - off);
        realm.setDirty();
        p.sendSystemMessage(tr("law.no_witness", off, k.name).withStyle(ChatFormatting.GREEN));
        sync(p, realm, kingdom);
        dev.cld.kingdoms.quest.Quests.sync(p);
    }

    // сколько живых свидетелей помнит дела игрока в этой державе
    public static int witnessCount(UUID player, int kingdom) {
        Map<Integer, Case> m = CASES.get(player);
        Case c = m == null ? null : m.get(kingdom);
        return c == null ? 0 : c.seen.size();
    }

    // для проверок: кто из свидетелей где стоит
    public static java.util.List<String> witnessList(ServerLevel level, UUID player, int kingdom) {
        java.util.List<String> out = new java.util.ArrayList<>();
        Map<Integer, Case> m = CASES.get(player);
        Case c = m == null ? null : m.get(kingdom);
        if (c == null) return out;
        for (UUID id : c.seen) {
            net.minecraft.world.entity.Entity e = level.getEntity(id);
            out.add(e == null ? id + " (не в мире)" : id + " " + e.getName().getString() + " " + e.blockPosition().toShortString());
        }
        return out;
    }

    // свидетель погиб: вычёркиваем его из всех дел
    private static void witnessDied(ServerLevel level, UUID dead) {
        if (CASES.isEmpty()) return;
        Realm realm = Realm.get(level);
        for (var e : new HashMap<>(CASES).entrySet()) {
            boolean hit = false;
            for (Case c : e.getValue().values()) hit |= c.seen.remove(dead);
            if (!hit) continue;
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            for (int kingdom : new java.util.ArrayList<>(e.getValue().keySet())) settle(p, realm, kingdom);
        }
    }

    public static void clear() {
        CASES.clear();
        CLICKS.clear();
        OPENED.clear();
        BRAWL.clear();
        TO_CELL.clear();
        JAIL_SOON.clear();
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Law::onClick);
        NeoForge.EVENT_BUS.addListener(Law::onOpen);
        NeoForge.EVENT_BUS.addListener(Law::onClose);
        NeoForge.EVENT_BUS.addListener(Law::onDamage);
        NeoForge.EVENT_BUS.addListener(Law::onAttack);
        NeoForge.EVENT_BUS.addListener(Law::onDeath);
        NeoForge.EVENT_BUS.addListener(Law::onRespawn);
        // свидетель может погибнуть и без события смерти (команда, чужой мод): ловим и уход из мира убитым. Ушедший со смены не считается
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
            if (CASES.isEmpty() || !(e.getLevel() instanceof ServerLevel sl)) return;
            var why = e.getEntity().getRemovalReason();
            if (why == net.minecraft.world.entity.Entity.RemovalReason.KILLED) witnessDied(sl, e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener(Law::onBreak);
        NeoForge.EVENT_BUS.addListener(Law::onPlace);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) dev.cld.kingdoms.net.Net.sync(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            UUID id = e.getEntity().getUUID();
            CLICKS.remove(id);
            OPENED.remove(id);
            BRAWL.remove(id);
        });
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms." + key, args); }

    private static boolean on(Level level) {
        return !level.isClientSide && level.dimension() == Level.OVERWORLD && Cfg.SPEC.isLoaded() && Cfg.CRIME.get();
    }

    // поселение с живой колонией в этой точке
    private static Site cityAt(ServerLevel level, double x, double z) {
        Site s = Realm.get(level).at(x, z);
        return s != null && s.colonyId >= 0 ? s : null;
    }

    private static void onClick(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !on(e.getLevel())) return;
        ServerLevel level = p.serverLevel();
        Realm realm = Realm.get(level);
        long[] cell = realm.jailed.get(p.getUUID());
        if (cell != null && level.getBlockState(e.getPos()).is(Blocks.IRON_DOOR)) {
            if (pick(level, realm, p, e.getPos(), e.getItemStack(), cell)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        CLICKS.put(p.getUUID(), new Click(e.getPos().immutable(), level.getGameTime()));
    }

    // сундук, стойка или блок постройки принадлежит городу, если записан за постройкой колонии
    private static boolean cityContainer(IColony colony, BlockPos pos) {
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            if (b.getPosition().equals(pos) || b.getContainers().contains(pos)) return true;
        }
        return false;
    }

    private static int count(AbstractContainerMenu menu) {
        int n = 0;
        for (Slot s : menu.slots) {
            if (s.container instanceof Inventory) continue;
            n += s.getItem().getCount();
        }
        return n;
    }

    private static void onOpen(PlayerContainerEvent.Open e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !on(p.level())) return;
        ServerLevel level = p.serverLevel();
        Click c = CLICKS.get(p.getUUID());
        if (c == null || level.getGameTime() - c.tick > 2) return;
        Site site = cityAt(level, c.pos.getX(), c.pos.getZ());
        if (site == null) {
            // сундуки целого памятника под охраной его державы, у руин хозяина нет
            Realm realm = Realm.get(level);
            dev.cld.kingdoms.world.Monument m = realm.monumentAt(c.pos.getX(), c.pos.getZ(), 0);
            if (m == null || m.ruin || m.cave || m.state != dev.cld.kingdoms.world.Monument.BUILT) return;
            Kingdom k = realm.kingdom(m.kingdom);
            if (k != null && realm.site(k.capital) != null) OPENED.put(p.getUUID(), new Opened(k.capital, count(e.getContainer())));
            return;
        }
        IColony colony = Colonies.byId(level, site.colonyId);
        if (colony == null || !cityContainer(colony, c.pos)) return;
        // у своего дома сундуки свои
        if (dev.cld.kingdoms.trade.Estate.atHome(Realm.get(level), p.getUUID(), site, c.pos)) return;
        OPENED.put(p.getUUID(), new Opened(site.id, count(e.getContainer())));
    }

    private static void onClose(PlayerContainerEvent.Close e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Opened o = OPENED.remove(p.getUUID());
        if (o == null || !on(p.level())) return;
        // сколько предметов в сундуке стало меньше: положил и забрал своё не считается
        int stolen = o.count - count(e.getContainer());
        if (stolen <= 0) return;
        Realm realm = Realm.get(p.serverLevel());
        Site site = realm.site(o.site);
        if (site == null) return;
        int fine = Math.min(Cfg.FINE_THEFT.get() * stolen, Cfg.FINE_THEFT_MAX.get());
        fine(p, realm, site, fine, "theft");
    }

    // удар рукой или оружием считается дракой, даже если житель не получил урона
    private static void onAttack(net.neoforged.neoforge.event.entity.player.AttackEntityEvent e) {
        if (!(e.getTarget() instanceof AbstractEntityCitizen c) || !on(c.level())) return;
        if (e.getEntity() instanceof ServerPlayer p) brawl(p, c);
    }

    // стрела, зелье и прочий урон издалека
    private static void onDamage(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof AbstractEntityCitizen c) || !on(c.level())) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || e.getNewDamage() <= 0) return;
        brawl(p, c);
    }

    private static void brawl(ServerPlayer p, AbstractEntityCitizen c) {
        Site site = siteOf(c);
        if (site == null) return;
        long now = c.level().getGameTime();
        Long last = BRAWL.get(p.getUUID());
        if (last != null && now - last < 60) return;
        BRAWL.put(p.getUUID(), now);
        Realm realm = Realm.get(p.serverLevel());
        // кто уже в розыске, отбивается от стражи без нового штрафа
        boolean guard = c.getCitizenData() != null && c.getCitizenData().getJob() != null && c.getCitizenData().getJob().isGuard();
        if (guard && realm.debt(p.getUUID(), site.kingdom) >= Cfg.WANTED_DEBT.get()) return;
        fine(p, realm, site, Cfg.FINE_BRAWL.get(), "brawl");
    }

    private static Site siteOf(AbstractEntityCitizen c) {
        IColony colony = c.getCitizenColonyHandler().getColony();
        if (colony == null || !Realms.isNpcColony(colony.getID())) return null;
        return Realm.get((ServerLevel) c.level()).byColony(colony.getID());
    }

    private static void onDeath(LivingDeathEvent e) {
        if (e.getEntity().level().isClientSide) return;
        if (e.getEntity() instanceof AbstractEntityCitizen c && on(c.level())) {
            // сначала штраф за убийство (его видят оставшиеся), потом погибший выбывает из свидетелей
            if (e.getSource().getEntity() instanceof ServerPlayer p) {
                Site site = siteOf(c);
                if (site != null) fine(p, Realm.get(p.serverLevel()), site, Cfg.FINE_KILL.get(), "kill");
            }
            witnessDied((ServerLevel) c.level(), c.getUUID());
            return;
        }
        if (e.getEntity() instanceof dev.cld.kingdoms.squad.Soldier so && so.level() instanceof ServerLevel sl) witnessDied(sl, so.getUUID());
        if (e.getEntity() instanceof ServerPlayer p && on(p.level()) && Cfg.JAIL.get()) {
            ServerLevel level = p.serverLevel();
            Realm realm = Realm.get(level);
            Site site = cityAt(level, p.getX(), p.getZ());
            if (site == null || site.state != Site.BUILT) return;
            if (realm.debt(p.getUUID(), site.kingdom) >= Cfg.WANTED_DEBT.get()) TO_CELL.put(p.getUUID(), site.id);
        }
    }

    // плен: после гибели игрок очнётся в камере этого поселения
    public static void toCell(UUID player, int site) { TO_CELL.put(player, site); }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isEndConquered()) return;
        Integer id = TO_CELL.remove(p.getUUID());
        if (id == null) return;
        // сразу после возрождения игра ещё ставит игрока на точку спавна, поэтому в камеру через пару тиков
        JAIL_SOON.put(p.getUUID(), new int[]{id, 3});
    }

    // в камере блоки не ломают и не ставят, иначе стена не держит
    private static void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayer p)) return;
        if (Realm.get(p.server.overworld()).jailed.containsKey(p.getUUID())) e.setCanceled(true);
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (Realm.get(p.server.overworld()).jailed.containsKey(p.getUUID())) e.setCanceled(true);
    }

    // штраф копится долгом перед королевством: платить можно позже
    public static void fine(ServerPlayer p, Realm realm, Site site, int amount, String reason) {
        if (amount <= 0) return;
        Kingdom k = realm.kingdomOf(site);
        int before = realm.debt(p.getUUID(), k.id);
        int debt = before + amount;
        realm.setDebt(p.getUUID(), k.id, debt);
        Case kase = null;
        if (Cfg.WITNESSES.get()) {
            kase = CASES.computeIfAbsent(p.getUUID(), u -> new HashMap<>()).computeIfAbsent(k.id, i -> new Case());
            kase.amount += amount;
            witnesses(p, kase);
        }
        dev.cld.kingdoms.quest.Quests.onFine(realm, p, site, amount);
        p.sendSystemMessage(tr("law.fined", tr("law.reason." + reason), amount, debt, k.name).withStyle(ChatFormatting.GOLD));
        int wanted = Cfg.WANTED_DEBT.get();
        if (debt >= wanted && before < wanted) {
            p.sendSystemMessage(tr("law.wanted", k.name).withStyle(ChatFormatting.RED));
            dev.cld.kingdoms.quest.Quests.onWanted(realm, p, k);
        }
        else if (debt < wanted) p.sendSystemMessage(payHint(tr("law.pay_hint", wanted)));
        sync(p, realm, k.id);
        if (kase != null) {
            if (!kase.seen.isEmpty()) p.sendSystemMessage(tr("law.witnesses", kase.seen.size()).withStyle(ChatFormatting.GRAY));
            settle(p, realm, k.id);
        }
    }

    private static MutableComponent payHint(MutableComponent text) {
        return text.append(" ").append(tr("law.pay_button").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/kingdoms pay"))));
    }

    // разыскиваемый получает враждебный ранг во всех колониях королевства: стража нападает сама
    public static void sync(ServerPlayer p, Realm realm, int kingdom) {
        ServerLevel level = p.server.overworld();
        boolean wanted = realm.debt(p.getUUID(), kingdom) >= Cfg.WANTED_DEBT.get() && !realm.jailed.containsKey(p.getUUID());
        for (Site s : realm.sites) {
            if (s.kingdom != kingdom || s.colonyId < 0) continue;
            IColony colony = Colonies.byId(level, s.colonyId);
            if (colony == null) continue;
            IPermissions perms = colony.getPermissions();
            boolean hostile = perms.getRank(p.getUUID()).isHostile();
            if (wanted && !hostile) perms.addPlayer(p.getUUID(), p.getGameProfile().getName(), perms.getRankHostile());
            else if (!wanted && hostile) perms.removePlayer(p.getUUID());
        }
    }

    public static int emeralds(ServerPlayer p) {
        return p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), 0, p.inventoryMenu.getCraftSlots());
    }

    public static void take(ServerPlayer p, int n) {
        if (n <= 0) return;
        p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), n, p.inventoryMenu.getCraftSlots());
        p.inventoryMenu.broadcastChanges();
    }

    // кому платить: королевству камеры, потом тому, где стоит игрок, потом самому большому долгу
    public static int debtor(ServerPlayer p, Realm realm) {
        long[] cell = realm.jailed.get(p.getUUID());
        Site here = cell != null ? realm.site((int) cell[0]) : realm.at(p.getX(), p.getZ());
        if (here != null && realm.debt(p.getUUID(), here.kingdom) > 0) return here.kingdom;
        int best = -1, max = 0;
        Map<Integer, Integer> map = realm.debts.get(p.getUUID());
        if (map != null) {
            for (Map.Entry<Integer, Integer> e : map.entrySet()) {
                if (e.getValue() > max) {
                    max = e.getValue();
                    best = e.getKey();
                }
            }
        }
        return best;
    }

    // остаток долга после оплаты, -1 если долга нет
    public static int pay(ServerPlayer p, Realm realm, int kingdom) {
        int debt = kingdom < 0 ? 0 : realm.debt(p.getUUID(), kingdom);
        if (debt <= 0) return -1;
        int paid = Math.min(emeralds(p), debt);
        if (paid > 0) take(p, paid);
        int left = debt - paid;
        realm.setDebt(p.getUUID(), kingdom, left);
        Kingdom k = realm.kingdom(kingdom);
        if (left == 0) {
            p.sendSystemMessage(tr("law.paid", paid, k.name).withStyle(ChatFormatting.GREEN));
            long[] cell = realm.jailed.get(p.getUUID());
            if (cell != null) {
                Site site = realm.site((int) cell[0]);
                if (site != null && site.kingdom == kingdom) release(p.server.overworld(), realm, p, site, false);
            }
        } else {
            p.sendSystemMessage(tr("law.paid_part", paid, left, k.name).withStyle(ChatFormatting.GOLD));
        }
        sync(p, realm, kingdom);
        return left;
    }

    // камера стоит в углу площади, высота запоминается при первой посадке
    private static BlockPos cell(ServerLevel level, Realm realm, Site site) {
        CityPlan plan = CityBuilder.plan(level, realm, site);
        int off = (plan != null ? plan.plaza : 6) - 1;
        int x = site.x + off, z = site.z + off;
        level.getChunk(x >> 4, z >> 4);
        if (site.cellY == Site.NO_CELL) {
            site.cellY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            realm.setDirty();
        }
        return new BlockPos(x, site.cellY, z);
    }

    private static void build(ServerLevel level, Realm realm, Site site, BlockPos c) {
        var n = realm.kingdomOf(site).nation;
        BlockState wall = n.brick.defaultBlockState(), floor = n.base.defaultBlockState(), roof = n.cap.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState(), bars = Blocks.IRON_BARS.defaultBlockState();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                level.setBlock(c.offset(dx, 0, dz), floor, Block.UPDATE_CLIENTS);
                for (int dy = 1; dy <= 3; dy++) level.setBlock(c.offset(dx, dy, dz), edge ? wall : air, Block.UPDATE_CLIENTS);
                level.setBlock(c.offset(dx, 4, dz), roof, Block.UPDATE_CLIENTS);
            }
        }
        level.setBlock(c.offset(-2, 2, 0), bars, Block.UPDATE_ALL);
        level.setBlock(c.offset(2, 2, 0), bars, Block.UPDATE_ALL);
        level.setBlock(c.offset(0, 2, -2), bars, Block.UPDATE_ALL);
        level.setBlock(c.offset(0, 3, 0), Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), Block.UPDATE_CLIENTS);
        BlockPos door = c.offset(0, 1, 2);
        BlockState d = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        level.setBlock(door, d.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
        level.setBlock(door.above(), d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
    }

    private static void jail(ServerLevel level, Realm realm, ServerPlayer p, Site site) {
        int debt = realm.debt(p.getUUID(), site.kingdom);
        if (debt <= 0) return;
        BlockPos c = cell(level, realm, site);
        build(level, realm, site, c);
        long ticks = Math.min((long) debt * Cfg.JAIL_SECONDS_PER_EMERALD.get(), Cfg.JAIL_MAX_SECONDS.get()) * 20L;
        realm.jailed.put(p.getUUID(), new long[]{site.id, ticks});
        realm.setDirty();
        sync(p, realm, site.kingdom);
        p.teleportTo(level, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 0f, 0f);
        KingdomsMod.LOG.info("{} в камере города {} на {} c, долг {}, стоит {}", p.getGameProfile().getName(), site.name, ticks / 20, debt, p.blockPosition().toShortString());
        p.sendSystemMessage(payHint(tr("law.jailed", site.name, ticks / 20, debt)).withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(tr("law.jail_pick", new ItemStack(lockpick()).getHoverName()));
    }

    private static net.minecraft.world.item.Item lockpick() {
        ResourceLocation id = ResourceLocation.tryParse(Cfg.LOCKPICK.get());
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item == Items.AIR ? Items.TRIPWIRE_HOOK : item;
    }

    // отмычка: попытка тратит предмет, удача открывает дверь. Сбежавший остаётся должен и в розыске
    private static boolean pick(ServerLevel level, Realm realm, ServerPlayer p, BlockPos pos, ItemStack held, long[] cell) {
        Site site = realm.site((int) cell[0]);
        if (site == null || site.cellY == Site.NO_CELL) return false;
        BlockPos c = cell(level, realm, site);
        BlockPos door = c.offset(0, 1, 2);
        if (!pos.equals(door) && !pos.equals(door.above())) return false;
        if (!held.is(lockpick())) {
            p.displayClientMessage(tr("law.pick_need", new ItemStack(lockpick()).getHoverName()), true);
            return true;
        }
        held.shrink(1);
        if (level.random.nextDouble() >= Cfg.LOCKPICK_CHANCE.get()) {
            level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 1.2f);
            p.displayClientMessage(tr("law.pick_fail"), true);
            return true;
        }
        openDoor(level, door);
        realm.jailed.remove(p.getUUID());
        realm.setDirty();
        sync(p, realm, site.kingdom);
        p.sendSystemMessage(tr("law.pick_ok").withStyle(ChatFormatting.YELLOW));
        return true;
    }

    private static void openDoor(ServerLevel level, BlockPos door) {
        for (BlockPos q : new BlockPos[]{door, door.above()}) {
            BlockState st = level.getBlockState(q);
            if (st.is(Blocks.IRON_DOOR)) level.setBlock(q, st.setValue(DoorBlock.OPEN, true), Block.UPDATE_ALL);
        }
        level.playSound(null, door, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1f, 1f);
    }

    // срок вышел или долг уплачен: дверь открыта, игрок на площади
    private static void release(ServerLevel level, Realm realm, ServerPlayer p, Site site, boolean served) {
        realm.jailed.remove(p.getUUID());
        if (served) realm.setDebt(p.getUUID(), site.kingdom, 0);
        realm.setDirty();
        if (site.cellY != Site.NO_CELL && p.level() == level) {
            BlockPos c = cell(level, realm, site);
            openDoor(level, c.offset(0, 1, 2));
            p.teleportTo(level, c.getX() + 0.5, c.getY() + 1, c.getZ() + 3.5, 0f, 0f);
        }
        sync(p, realm, site.kingdom);
        if (served) p.sendSystemMessage(tr("law.served", site.name).withStyle(ChatFormatting.GREEN));
    }

    public static void tick(ServerLevel level, Realm realm) {
        if (!JAIL_SOON.isEmpty()) {
            for (var e : new HashMap<>(JAIL_SOON).entrySet()) {
                if (--e.getValue()[1] > 0) continue;
                JAIL_SOON.remove(e.getKey());
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
                Site site = realm.site(e.getValue()[0]);
                if (p == null || site == null || !p.isAlive()) continue;
                try {
                    jail(level, realm, p, site);
                } catch (Throwable ex) {
                    KingdomsMod.LOG.warn("Камера в {}: {}", site.name, ex.toString());
                }
            }
        }
        if (realm.jailed.isEmpty() || level.getGameTime() % 20 != 0) return;
        for (var e : new HashMap<>(realm.jailed).entrySet()) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            // срок идёт только пока игрок в игре
            if (p == null) continue;
            Site site = realm.site((int) e.getValue()[0]);
            if (site == null || site.cellY == Site.NO_CELL) {
                realm.jailed.remove(e.getKey());
                continue;
            }
            BlockPos c = new BlockPos(site.x + cellOffset(level, realm, site), site.cellY, site.z + cellOffset(level, realm, site));
            boolean inside = p.level() == level && Math.abs(p.getX() - c.getX() - 0.5) < 2.2 && Math.abs(p.getZ() - c.getZ() - 0.5) < 2.2 && Math.abs(p.getY() - c.getY() - 1) < 4;
            if (!inside) {
                // выбрался сам (жемчуг, чужая помощь): считается побегом
                realm.jailed.remove(e.getKey());
                realm.setDirty();
                sync(p, realm, site.kingdom);
                p.sendSystemMessage(tr("law.pick_ok").withStyle(ChatFormatting.YELLOW));
                continue;
            }
            long left = e.getValue()[1] - 20;
            if (left <= 0) {
                release(level, realm, p, site, true);
                continue;
            }
            e.getValue()[1] = left;
            realm.jailed.put(e.getKey(), e.getValue());
            realm.setDirty();
            p.displayClientMessage(tr("law.jail_left", left / 20, realm.debt(p.getUUID(), site.kingdom)), true);
        }
    }

    private static int cellOffset(ServerLevel level, Realm realm, Site site) {
        CityPlan plan = CityBuilder.plan(level, realm, site);
        return (plan != null ? plan.plaza : 6) - 1;
    }
}
