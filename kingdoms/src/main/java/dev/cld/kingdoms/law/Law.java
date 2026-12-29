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

    private record Opened(int site, int count, boolean vault) {}

    private static final Map<UUID, Click> CLICKS = new HashMap<>();
    private static final Map<UUID, Opened> OPENED = new HashMap<>();
    private static final Map<UUID, Long> BRAWL = new HashMap<>();
    // кто погиб в розыске и в каком поселении очнётся
    private static final Map<UUID, Integer> TO_CELL = new HashMap<>();
    private static final Map<UUID, int[]> JAIL_SOON = new HashMap<>();
    private static final Map<UUID, Long> HUNT = new HashMap<>();

    // дело игрока перед державой: кто видел его преступления и сколько за них начислено
    private static final class Case {
        final java.util.Set<UUID> seen = new java.util.HashSet<>();
        // начислят после доноса
        int amount;
        int site;
        String reason = "theft";
        // когда свидетель добежит до стражи (время мира), 0 если никто не бежит
        long reportAt;
    }

    private static final Map<UUID, Map<Integer, Case>> CASES = new HashMap<>();

    static boolean guard(net.minecraft.world.entity.LivingEntity e) {
        if (e instanceof dev.cld.kingdoms.squad.Soldier) return true;
        return e instanceof AbstractEntityCitizen c && c.getCitizenData() != null && c.getCitizenData().getJob() != null && c.getCitizenData().getJob().isGuard();
    }

    // свидетели: жители и бойцы рядом, которые не спят и видят игрока. Свои бойцы игрока не доносят.
    // Невидимого не видит никто, в темноте видят на 6 блоков, присевшего за спиной не замечают,
    // закрытое лицо узнаёт только стража вблизи (анкета механик, ответы 5-7)
    private static void witnesses(ServerPlayer p, Case c) {
        if (p.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY)) return;
        double r = Cfg.WITNESS_RADIUS.get();
        if (p.serverLevel().getMaxLocalRawBrightness(p.blockPosition()) < 8) r = Math.min(r, Cfg.WITNESS_DARK.get());
        boolean masked = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), hid = false;
        for (net.minecraft.world.entity.LivingEntity e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(r, r / 2, r))) {
            if (!e.isAlive() || e.isSleeping() || e.distanceToSqr(p) > r * r) continue;
            boolean npc = e instanceof AbstractEntityCitizen ac ? siteOf(ac) != null
                    : e instanceof dev.cld.kingdoms.squad.Soldier so && !p.getUUID().equals(so.owner());
            if (!npc || !e.hasLineOfSight(p)) continue;
            if (p.isCrouching() && e.getLookAngle().dot(p.position().subtract(e.position()).normalize()) < 0) continue;
            if (masked && !(guard(e) && e.distanceToSqr(p) <= 64)) {
                hid = true;
                continue;
            }
            c.seen.add(e.getUUID());
        }
        if (hid) p.sendSystemMessage(tr("law.masked").withStyle(ChatFormatting.GRAY));
    }

    // свидетелей не осталось до доноса: дела нет
    private static void settle(ServerPlayer p, Realm realm, int kingdom) {
        Map<Integer, Case> m = CASES.get(p.getUUID());
        Case c = m == null ? null : m.get(kingdom);
        if (c == null || !c.seen.isEmpty()) return;
        m.remove(kingdom);
        Kingdom k = realm.kingdom(kingdom);
        if (c.amount > 0 && k != null) p.sendSystemMessage(tr("law.no_witness", c.amount, k.name).withStyle(ChatFormatting.GREEN));
    }

    private static String dayKey(UUID p, int kingdom) { return p + "|lawday" + kingdom; }

    // начисление долга: после доноса или сразу, если дело не про свидетелей
    private static void charge(ServerPlayer p, Realm realm, Site site, int amount, String reason) {
        Kingdom k = realm.kingdomOf(site);
        int before = realm.debt(p.getUUID(), k.id);
        int debt = before + amount;
        realm.setDebt(p.getUUID(), k.id, debt);
        // розыск не вечный: срок идёт от последнего дела
        realm.flags.put(dayKey(p.getUUID(), k.id), (int) (p.serverLevel().getDayTime() / 24000L));
        realm.setDirty();
        dev.cld.kingdoms.quest.Quests.onFine(realm, p, site, amount);
        p.sendSystemMessage(tr("law.fined", tr("law.reason." + reason), dev.cld.kingdoms.Words.emeralds(amount), debt, k.name).withStyle(ChatFormatting.GOLD));
        int wanted = Cfg.WANTED_DEBT.get();
        if (debt >= wanted && before < wanted) {
            p.sendSystemMessage(tr("law.wanted", k.name).withStyle(ChatFormatting.RED));
            dev.cld.kingdoms.quest.Quests.onWanted(realm, p, k);
        }
        else if (debt < wanted) p.sendSystemMessage(payHint(tr("law.pay_hint", wanted)));
        sync(p, realm, k.id);
    }

    // сделанное задание державы списывает часть долга (ответ 12)
    public static void workOff(Realm realm, ServerPlayer p, int kingdom) {
        int debt = realm.debt(p.getUUID(), kingdom), off = Math.min(debt, Cfg.WORK_OFF.get());
        if (off <= 0) return;
        realm.setDebt(p.getUUID(), kingdom, debt - off);
        realm.setDirty();
        p.sendSystemMessage(tr("law.worked", off, debt - off).withStyle(ChatFormatting.GREEN));
        sync(p, realm, kingdom);
    }

    // помилование правителя: при высоком отношении державы долг снят. Ответ игроку строкой перевода
    public static String pardon(Realm realm, ServerPlayer p, int kingdom) {
        if (realm.debt(p.getUUID(), kingdom) <= 0) return "no_debt";
        if (realm.kingdomRep(p.getUUID(), kingdom) < Cfg.PARDON_REP.get()) return "pardon_no";
        realm.setDebt(p.getUUID(), kingdom, 0);
        realm.flags.remove(dayKey(p.getUUID(), kingdom));
        realm.setDirty();
        sync(p, realm, kingdom);
        return "pardon_yes";
    }

    // присев с изумрудом в руке свидетеля подкупают, с оружием запугивают (ответы 3 и 4)
    private static void onTalk(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isCrouching() || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !on(p.level())) return;
        Map<Integer, Case> m = CASES.get(p.getUUID());
        if (m == null) return;
        UUID who = e.getTarget().getUUID();
        ItemStack held = p.getMainHandItem();
        boolean coin = held.is(Items.EMERALD), blade = held.getItem() instanceof net.minecraft.world.item.SwordItem || held.getItem() instanceof net.minecraft.world.item.AxeItem;
        if (!coin && !blade) return;
        Realm realm = Realm.get(p.serverLevel());
        for (var en : new HashMap<>(m).entrySet()) {
            Case c = en.getValue();
            if (!c.seen.contains(who)) continue;
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            if (coin) {
                int price = Math.max(Cfg.BRIBE_MIN.get(), c.amount / 2);
                if (emeralds(p) < price) {
                    p.sendSystemMessage(tr("law.bribe_poor", price).withStyle(ChatFormatting.GRAY));
                    return;
                }
                take(p, price);
                p.sendSystemMessage(tr("law.bribed", price).withStyle(ChatFormatting.GREEN));
            } else {
                if (realm.honor(p.getUUID()) >= 0 && realm.rank(p.getUUID(), en.getKey())[0] < Cfg.SCARE_RANK.get()) {
                    p.sendSystemMessage(tr("law.scare_no").withStyle(ChatFormatting.GRAY));
                    return;
                }
                realm.addRep(p.getUUID(), c.site, -Cfg.SCARE_REP.get());
                realm.setDirty();
                p.sendSystemMessage(tr("law.scared", Cfg.SCARE_REP.get()).withStyle(ChatFormatting.YELLOW));
            }
            c.seen.remove(who);
            settle(p, realm, en.getKey());
            return;
        }
    }

    // охотники за головами приходят за большим долгом вдали от стен (ответ 11)
    private static void hunters(ServerLevel level, ServerPlayer p) {
        double a = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 3; i++) {
            int x = p.getBlockX() + (int) Math.round(Math.cos(a) * 20) + level.random.nextInt(7) - 3;
            int z = p.getBlockZ() + (int) Math.round(Math.sin(a) * 20) + level.random.nextInt(7) - 3;
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getFluidState(pos.below()).isEmpty() || Math.abs(y - p.getBlockY()) > 12) continue;
            net.minecraft.world.entity.Mob mob = (i == 0 ? net.minecraft.world.entity.EntityType.VINDICATOR : net.minecraft.world.entity.EntityType.PILLAGER).create(level);
            if (mob == null) continue;
            mob.moveTo(x + 0.5, y, z + 0.5, 0, 0);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.EVENT, null);
            if (mob instanceof net.minecraft.world.entity.raid.Raider r) r.setCanJoinRaid(false);
            mob.setCustomName(tr("law.hunter"));
            mob.setTarget(p);
            level.addFreshEntity(mob);
        }
        p.sendSystemMessage(tr("law.hunters").withStyle(ChatFormatting.RED));
    }

    // для проверок
    public static void huntNow(ServerPlayer p) { hunters(p.serverLevel(), p); }

    // раз в секунду: доносы, срок розыска, охотники
    private static void cases(ServerLevel level, Realm realm) {
        long now = level.getGameTime();
        // свидетель, который в мире мёртв, выбывает, даже если событие смерти до нас не дошло
        java.util.Set<UUID> gone = new java.util.HashSet<>();
        for (Map<Integer, Case> m : CASES.values()) {
            for (Case c : m.values()) {
                for (UUID id : c.seen) {
                    if (level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity le && le.isDeadOrDying()) gone.add(id);
                }
            }
        }
        for (UUID id : gone) witnessDied(level, id);
        for (var e : new HashMap<>(CASES).entrySet()) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            for (var en : new HashMap<>(e.getValue()).entrySet()) {
                Case c = en.getValue();
                if (c.reportAt == 0 || now < c.reportAt || c.seen.isEmpty()) continue;
                e.getValue().remove(en.getKey());
                Site site = realm.site(c.site);
                if (site == null) continue;
                p.sendSystemMessage(tr("law.reported", site.name).withStyle(ChatFormatting.RED));
                charge(p, realm, site, c.amount, c.reason);
            }
        }
        if (now % 200 != 0) return;
        int day = (int) (level.getDayTime() / 24000L);
        for (ServerPlayer p : level.players()) {
            Map<Integer, Integer> debts = realm.debts.get(p.getUUID());
            if (debts == null || realm.jailed.containsKey(p.getUUID())) continue;
            int max = 0;
            for (var d : new HashMap<>(debts).entrySet()) {
                String key = dayKey(p.getUUID(), d.getKey());
                Integer since = realm.flags.get(key);
                if (d.getValue() <= 0) {
                    if (since != null) realm.flags.remove(key);
                    continue;
                }
                if (since == null) {
                    realm.flags.put(key, day);
                    continue;
                }
                Kingdom k = realm.kingdom(d.getKey());
                if (day - since >= Cfg.WANTED_DAYS.get() && k != null) {
                    realm.setDebt(p.getUUID(), d.getKey(), 0);
                    realm.flags.remove(key);
                    realm.setDirty();
                    p.sendSystemMessage(tr("law.expired", k.name, Cfg.WANTED_DAYS.get()).withStyle(ChatFormatting.GREEN));
                    sync(p, realm, d.getKey());
                    continue;
                }
                max = Math.max(max, d.getValue());
            }
            if (max < Cfg.BOUNTY_DEBT.get() || p.isCreative() || p.isSpectator() || realm.at(p.getX(), p.getZ()) != null) continue;
            Long next = HUNT.get(p.getUUID());
            if (next != null && now < next) continue;
            HUNT.put(p.getUUID(), now + 24000L);
            // первый раз даём день форы
            if (next != null) hunters(level, p);
        }
    }

    // сколько живых свидетелей помнит дела игрока в этой державе
    public static int witnessCount(UUID player, int kingdom) {
        Map<Integer, Case> m = CASES.get(player);
        Case c = m == null ? null : m.get(kingdom);
        return c == null ? 0 : c.seen.size();
    }

    // дела, о которых ещё не донесли: держава, сумма, секунд до доноса, свидетелей
    public static java.util.List<int[]> pending(ServerLevel level, UUID player) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        Map<Integer, Case> m = CASES.get(player);
        if (m == null) return out;
        for (var e : m.entrySet()) out.add(new int[]{e.getKey(), e.getValue().amount, (int) Math.max(0, (e.getValue().reportAt - level.getGameTime()) / 20L), e.getValue().seen.size()});
        return out;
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
        Arrest.clear();
        JAIL_SOON.clear();
        HUNT.clear();
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Law::onClick);
        NeoForge.EVENT_BUS.addListener(Law::onOpen);
        NeoForge.EVENT_BUS.addListener(Law::onClose);
        NeoForge.EVENT_BUS.addListener(Law::onDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Arrest::onStash);
        // MineColonies гасит клики чужака в колонии: слушаем раньше и отменённое тоже
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, dev.cld.kingdoms.squad.Watch::onInteract);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, dev.cld.kingdoms.city.CityLife::onBars);
        NeoForge.EVENT_BUS.addListener(Law::onAttack);
        // MineColonies может отменить смерть жителя или оживить его с тем же UUID: слушаем и отменённое событие
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Law::onDeath);
        NeoForge.EVENT_BUS.addListener(Law::onRespawn);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Law::onTalk);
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

    static MutableComponent tr(String key, Object... args) { return Component.translatable("cld_kingdoms." + key, args); }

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
            if (k != null && realm.site(k.capital) != null) {
                OPENED.put(p.getUUID(), new Opened(k.capital, count(e.getContainer()), false));
                Arrest.snapshot(p);
            }
            return;
        }
        IColony colony = Colonies.byId(level, site.colonyId);
        // сундуки сокровищницы столицы принадлежат казне
        boolean vault = dev.cld.kingdoms.war.Treasury.inside(site, c.pos);
        if (colony == null || !vault && !cityContainer(colony, c.pos)) return;
        // у своего дома сундуки свои
        if (dev.cld.kingdoms.trade.Estate.atHome(Realm.get(level), p.getUUID(), site, c.pos)) return;
        OPENED.put(p.getUUID(), new Opened(site.id, count(e.getContainer()), vault));
        Arrest.snapshot(p);
    }

    private static void onClose(PlayerContainerEvent.Close e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Opened o = OPENED.remove(p.getUUID());
        if (o == null || !on(p.level())) return;
        // сколько предметов в сундуке стало меньше: положил и забрал своё не считается
        int stolen = o.count - count(e.getContainer());
        Realm realm = Realm.get(p.serverLevel());
        Site site = realm.site(o.site);
        Arrest.markStolen(p, site == null ? -1 : site.kingdom, stolen > 0 && site != null);
        if (stolen <= 0 || site == null) return;
        if (o.vault) dev.cld.kingdoms.war.Treasury.robbed(realm, site, stolen);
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
        if (!CASES.isEmpty() && e.getEntity().level() instanceof ServerLevel sl && e.getEntity().getHealth() <= 0) witnessDied(sl, e.getEntity().getUUID());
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

    static Site siteOf(AbstractEntityCitizen c) {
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
        Realm realm = Realm.get(p.server.overworld());
        if (realm.jailed.containsKey(p.getUUID())) {
            e.setCanceled(true);
            return;
        }
        if (on(p.level()) && dev.cld.kingdoms.war.Treasury.onBreak(p, realm, e.getPos(), e.getState())) return;
        // взлом дверей города тоже преступление (ответ 8)
        if (!(e.getState().getBlock() instanceof DoorBlock) || !on(p.level()) || p.isCreative()) return;
        Site site = cityAt(p.serverLevel(), e.getPos().getX(), e.getPos().getZ());
        if (site == null || site.state != Site.BUILT || dev.cld.kingdoms.trade.Estate.atHome(realm, p.getUUID(), site, e.getPos())) return;
        fine(p, realm, site, Cfg.FINE_DOOR.get(), "door");
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (Realm.get(p.server.overworld()).jailed.containsKey(p.getUUID())) e.setCanceled(true);
    }

    // преступление: если есть свидетели, один из них бежит к страже, долг начислят после доноса.
    // До доноса свидетелей можно убить, подкупить или запугать. Заговор и грабёж каравана начисляются сразу
    public static void fine(ServerPlayer p, Realm realm, Site site, int amount, String reason) {
        if (amount <= 0) return;
        boolean seenOnly = reason.equals("theft") || reason.equals("brawl") || reason.equals("kill") || reason.equals("door");
        if (!Cfg.WITNESSES.get() || !seenOnly) {
            charge(p, realm, site, amount, reason);
            return;
        }
        Kingdom k = realm.kingdomOf(site);
        Map<Integer, Case> m = CASES.computeIfAbsent(p.getUUID(), u -> new HashMap<>());
        Case kase = m.computeIfAbsent(k.id, i -> new Case());
        witnesses(p, kase);
        if (kase.seen.isEmpty()) {
            m.remove(k.id);
            p.sendSystemMessage(tr("law.unseen", tr("law.reason." + reason)).withStyle(ChatFormatting.GRAY));
            return;
        }
        kase.amount += amount;
        kase.site = site.id;
        kase.reason = reason;
        if (kase.reportAt == 0) {
            // до стражи бежать от места до центра поселения
            double far = site.dist(p.getX(), p.getZ());
            long sec = Math.max(Cfg.REPORT_MIN.get(), Math.min(Cfg.REPORT_MAX.get(), (long) (far / 3)));
            kase.reportAt = p.serverLevel().getGameTime() + sec * 20L;
        }
        long left = Math.max(1, (kase.reportAt - p.serverLevel().getGameTime()) / 20L);
        p.sendSystemMessage(tr("law.witnesses", tr("law.reason." + reason), kase.seen.size(), left).withStyle(ChatFormatting.GOLD));
    }

    private static MutableComponent payHint(MutableComponent text) {
        return text.append(" ").append(tr("law.pay_button").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/kingdoms pay"))));
    }

    // разыскиваемый получает враждебный ранг во всех колониях королевства: стража нападает сама
    public static void sync(ServerPlayer p, Realm realm, int kingdom) {
        ServerLevel level = p.server.overworld();
        Arrest.calm(realm, p.getUUID(), kingdom);
        // врагом колоний игрок становится, когда отказался сдаться или сбежал
        boolean wanted = Arrest.fighting(realm, p.getUUID(), kingdom) && !realm.jailed.containsKey(p.getUUID());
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
        // изумруды узника лежат в бочках стражи: на выкуп их отдают
        long[] held = realm.jailed.get(p.getUUID());
        if (held != null && realm.site((int) held[0]) != null && realm.site((int) held[0]).cellY != Site.NO_CELL) Arrest.giveBack(p.server.overworld(), p, cell(p.server.overworld(), realm, realm.site((int) held[0])), true);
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
    static BlockPos cell(ServerLevel level, Realm realm, Site site) {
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

    static void jail(ServerLevel level, Realm realm, ServerPlayer p, Site site) {
        int debt = realm.debt(p.getUUID(), site.kingdom);
        if (debt <= 0) return;
        BlockPos c = cell(level, realm, site);
        build(level, realm, site, c);
        Arrest.takeThings(level, p, c);
        long ticks = Math.min((long) debt * Cfg.JAIL_SECONDS_PER_EMERALD.get(), Cfg.JAIL_MAX_SECONDS.get()) * 20L;
        realm.jailed.put(p.getUUID(), new long[]{site.id, ticks});
        realm.setDirty();
        sync(p, realm, site.kingdom);
        p.teleportTo(level, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 0f, 0f);
        KingdomsMod.LOG.info("{} в камере города {} на {} c, долг {}, стоит {}", p.getGameProfile().getName(), site.name, ticks / 20, debt, p.blockPosition().toShortString());
        p.sendSystemMessage(payHint(tr("law.jailed", site.name, ticks / 20, debt)).withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(tr("law.jail_pick", new ItemStack(lockpick()).getHoverName()));
    }

    static net.minecraft.world.item.Item lockpick() {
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
        if (Cfg.JAILER.get() && Arrest.jailerNear(site.id, door)) {
            cell[1] += Cfg.JAIL_CAUGHT.get() * 20L;
            realm.setDirty();
            level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 0.8f);
            p.sendSystemMessage(tr("law.pick_caught", Cfg.JAIL_CAUGHT.get()).withStyle(ChatFormatting.GOLD));
            return true;
        }
        if (level.random.nextDouble() >= Cfg.LOCKPICK_CHANCE.get()) {
            level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8f, 1.2f);
            p.displayClientMessage(tr("law.pick_fail"), true);
            return true;
        }
        openDoor(level, door);
        realm.jailed.remove(p.getUUID());
        realm.setDirty();
        p.sendSystemMessage(tr("law.pick_ok").withStyle(ChatFormatting.YELLOW));
        Arrest.escaped(level, realm, p, site);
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
            Arrest.giveBack(level, p, c, false);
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
        if (level.getGameTime() % 20 == 0) {
            cases(level, realm);
            Arrest.tick(level, realm);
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
                p.sendSystemMessage(tr("law.pick_ok").withStyle(ChatFormatting.YELLOW));
                Arrest.escaped(level, realm, p, site);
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
