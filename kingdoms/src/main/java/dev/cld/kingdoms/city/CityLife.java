package dev.cld.kingdoms.city;

import com.minecolonies.api.colony.ColonyState;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.core.colony.buildings.AbstractBuilding;
import com.minecolonies.core.colony.workorders.WorkOrderBuilding;
import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Жизнь готового поселения, пока рядом игрок: смены, снабжение, рост, ворота. Без игрока колония спит и ничего не стоит.
public final class CityLife {
    private CityLife() {}

    private static int timer;
    private static final Map<Integer, Boolean> gateClosed = new HashMap<>();
    // пора ли воротам поселения быть закрытыми (ночь или набег)
    private static final Map<Integer, Boolean> shut = new HashMap<>();
    public static int lastSupplied;

    public static void clear() {
        gateClosed.clear();
        shut.clear();
        WICKETS.clear();
        timer = 0;
    }

    public static void tick(ServerLevel level, Realm realm) {
        if (!realm.planned || realm.sites.isEmpty()) return;
        timer++;
        if (timer % 100 == 50) gates(level, realm);
        if (timer % 20 == 3 && !WICKETS.isEmpty()) wickets(level);
        if (timer % 200 != 0) return;
        long day = level.getDayTime() / 24000L;
        for (Site site : realm.sites) {
            if (site.colonyId < 0 || !site.populated) continue;
            IColony colony = Colonies.byId(level, site.colonyId);
            if (colony == null || colony.getState() != ColonyState.ACTIVE) continue;
            if (!Colonies.isNpcOwner(colony, site)) continue;
            try {
                IBuilding hall = colony.getServerBuildingManager().getTownHall();
                BlockPos at = hall != null ? hall.getPosition() : site.center();
                Residents.refill(realm, site, colony);
                Watches.update(site, colony, day, at);
                upkeep(colony);
                if (Cfg.GROWTH.get()) grow(level, realm, site, colony, day);
            } catch (Throwable e) {
                KingdomsMod.LOG.warn("Жизнь поселения {}: {}", site.name, e.toString());
            }
        }
    }

    // город NPC кормит своих и сам выдаёт работникам то, что они просят
    private static void upkeep(IColony colony) {
        if (Cfg.FEED.get()) {
            for (ICitizenData c : colony.getCitizenManager().getCitizens()) {
                if (c != null && c.getSaturation() < 12) c.setSaturation(20);
            }
        }
        if (!Cfg.SUPPLY.get()) return;
        int n = 0;
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            if (!(b instanceof AbstractBuilding ab)) continue;
            // запросы самой постройки идут под номером -1, дальше её работники
            List<Integer> ids = new ArrayList<>();
            ids.add(-1);
            for (ICitizenData c : b.getAllAssignedCitizen()) ids.add(c.getId());
            for (int id : ids) {
                for (IRequest<?> req : new ArrayList<>(ab.getOpenRequests(id))) {
                    if (n >= 40) break;
                    try {
                        if (give(colony, b, id, req.getId())) n++;
                    } catch (Throwable ex) {
                        KingdomsMod.LOG.debug("Снабжение: {}", ex.toString());
                    }
                }
            }
        }
        lastSupplied = n;
    }

    private static boolean give(IColony colony, IBuilding b, int citizenId, IToken<?> token) {
        IRequest<?> req = colony.getRequestManager().getRequestForToken(token);
        if (req == null || !(req.getRequest() instanceof IDeliverable d)) return false;
        // запрос уже кто-то выполняет: у него есть дочерние запросы или он в работе у склада
        if (req.hasChildren()) return false;
        List<ItemStack> shown = req.getDisplayStacks();
        if (shown.isEmpty()) return false;
        ItemStack stack = shown.get(0).copy();
        if (stack.isEmpty()) return false;
        stack.setCount(Math.max(1, Math.min(stack.getMaxStackSize(), d.getCount())));
        if (!d.matches(stack)) return false;
        IItemHandler target = null;
        if (citizenId >= 0) {
            ICitizenData c = colony.getCitizenManager().getCivilian(citizenId);
            if (c != null) target = c.getInventory();
        }
        if (target == null) {
            List<IItemHandler> handlers = b.getHandlers();
            if (!handlers.isEmpty()) target = handlers.get(0);
        }
        if (target == null) return false;
        ItemStack left = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(target, stack.copy(), false);
        if (!left.isEmpty() && left.getCount() == stack.getCount()) return false;
        colony.getRequestManager().overruleRequest(token, stack);
        return true;
    }

    // рост: раз в несколько дней одна постройка поднимается на уровень. Пропущенные дни считаются разом.
    private static void grow(ServerLevel level, Realm realm, Site site, IColony colony, long day) {
        if (site.grownDay < 0) site.grownDay = day;
        int every = Cfg.GROWTH_DAYS.get();
        long steps = (day - site.grownDay) / every;
        if (steps <= 0) return;
        site.grownDay += steps * every;
        realm.setDirty();
        CityPlan plan = CityBuilder.plan(level, realm, site);
        Kingdom k = realm.kingdomOf(site);
        Packs.Index idx = Packs.get(k.pack, level.registryAccess());
        if (plan == null || idx == null) return;
        int done = 0;
        for (int i = 0; i < Math.min(steps, 12); i++) {
            // последний шаг отдаём настоящим строителям, пропущенные считаем сразу
            boolean byBuilders = i == steps - 1;
            if (upgradeOne(level, site, colony, plan, idx, k.pack, byBuilders)) done++;
            else break;
        }
        if (done > 0) {
            site.growth += done;
            KingdomsMod.LOG.info("{}: рост, улучшено построек {}", site.name, done);
        }
    }

    // король платит из казны: одна постройка поселения сразу идёт на уровень выше (ответ 84)
    public static boolean upgradeNow(ServerLevel level, Realm realm, Site site) {
        if (site.colonyId < 0) return false;
        IColony colony = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(site.colonyId, level);
        CityPlan plan = CityBuilder.plan(level, realm, site);
        Kingdom k = realm.kingdomOf(site);
        Packs.Index idx = k == null ? null : Packs.get(k.pack, level.registryAccess());
        if (colony == null || plan == null || idx == null) return false;
        if (!upgradeOne(level, site, colony, plan, idx, k.pack, true)) return false;
        site.growth++;
        realm.setDirty();
        return true;
    }

    private static boolean upgradeOne(ServerLevel level, Site site, IColony colony, CityPlan plan, Packs.Index idx, String pack, boolean byBuilders) {
        // пока схема встаёт, трава и цветы под ней не сыплют предметы
        Litter.quiet(level, site, 400);
        for (CityPlan.Lot lot : plan.lots) {
            for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
                BlockPos p = b.getPosition();
                if (!lot.hit(p.getX() - site.x, p.getZ() - site.z, 0)) continue;
                int now = b.getBuildingLevel();
                if (now < 1 || now >= lot.level || now >= b.getMaxBuildingLevel()) continue;
                if (!dev.cld.kingdoms.world.Chunks.at(level, p)) continue;
                Packs.Bp cur = idx.byPath(b.getBlueprintPath());
                if (cur == null) continue;
                Packs.Bp next = idx.sameAt(cur, now + 1);
                if (next == null || next.sx() != cur.sx() || next.sz() != cur.sz()) continue;
                if (byBuilders && hasBuilder(colony)) {
                    for (WorkOrderBuilding o : colony.getWorkManager().getWorkOrdersOfType(WorkOrderBuilding.class)) {
                        if (o.getLocation().equals(b.getID())) return false;
                    }
                    colony.getWorkManager().addWorkOrder(WorkOrderBuilding.create(WorkOrderType.UPGRADE, b), false);
                    return true;
                }
                return Colonies.upgrade(level, b, pack, next);
            }
        }
        return false;
    }

    private static boolean hasBuilder(IColony colony) {
        for (IBuilding b : colony.getServerBuildingManager().getBuildings().values()) {
            if (b.getBuildingType().getRegistryName().getPath().equals("builder") && !b.getAllAssignedCitizen().isEmpty()) return true;
        }
        return false;
    }

    // решётка ворот: ночью и при набеге опущена
    private static void gates(ServerLevel level, Realm realm) {
        long t = level.getDayTime() % 24000L;
        boolean night = t >= 13000 && t < 23000;
        for (Site site : realm.sites) {
            if (site.state != Site.BUILT || site.colonyId < 0) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) {
                if (site.dist(p.getX(), p.getZ()) < CityBuilder.reach(site) + 96) {
                    near = true;
                    break;
                }
            }
            if (!near) continue;
            CityPlan plan = CityBuilder.plan(level, realm, site);
            Stamp stamp = CityBuilder.stamp(site.id);
            if (plan == null || stamp == null || plan.gates.isEmpty()) continue;
            boolean close = night;
            if (!close) {
                // у ворот только те, кого в город не пускают: решётка опущена (ответ 36)
                int unwelcome = 0, welcome = 0;
                for (ServerPlayer p : level.players()) {
                    if (p.isSpectator() || site.dist(p.getX(), p.getZ()) > CityBuilder.reach(site) + 40) continue;
                    if (dev.cld.kingdoms.talk.Favor.banned(realm, p, site)) unwelcome++;
                    else welcome++;
                }
                close = unwelcome > 0 && welcome == 0;
            }
            if (!close) {
                IColony colony = Colonies.byId(level, site.colonyId);
                close = colony != null && colony.getRaiderManager().isRaided();
            }
            // дальние ворота могут быть не загружены: пока не опущены все, повторяем, а калитке хватает знать, что пора закрытия
            shut.put(site.id, close);
            Boolean was = gateClosed.get(site.id);
            if (was != null && was == close) continue;
            boolean all = true;
            for (int[] g : plan.gates) all &= portcullis(level, site, stamp, g, close);
            if (all) gateClosed.put(site.id, close);
        }
    }

    // открытые калитки: середина решётки и когда её закрыть
    private static final Map<BlockPos, long[]> WICKETS = new HashMap<>();

    // стражник поднимает середину решётки на несколько секунд
    public static void wicket(ServerLevel level, Realm realm, Site site, ServerPlayer p, double x, double z) {
        if (!Cfg.WICKET.get() || !Boolean.TRUE.equals(shut.get(site.id))) return;
        CityPlan plan = CityBuilder.plan(level, realm, site);
        Stamp stamp = CityBuilder.stamp(site.id);
        if (plan == null || stamp == null) return;
        int[] best = null;
        double near = 20 * 20;
        for (int[] g : plan.gates) {
            double dx = site.x + g[0] - x, dz = site.z + g[1] - z, d = dx * dx + dz * dz;
            if (d < near) {
                near = d;
                best = g;
            }
        }
        if (best == null) return;
        if (realm.debt(p.getUUID(), site.kingdom) >= Cfg.WANTED_DEBT.get()) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cld_kingdoms.watch.wicket_no").withStyle(net.minecraft.ChatFormatting.RED));
            return;
        }
        if (dev.cld.kingdoms.talk.Favor.banned(realm, p, site)) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cld_kingdoms.watch.wicket_banned").withStyle(net.minecraft.ChatFormatting.RED));
            return;
        }
        IColony colony = Colonies.byId(level, site.colonyId);
        if (colony != null && colony.getRaiderManager().isRaided()) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cld_kingdoms.watch.wicket_raid").withStyle(net.minecraft.ChatFormatting.RED));
            return;
        }
        int gx = site.x + best[0], gz = site.z + best[1];
        int base = stamp.wallBase(gx, gz);
        boolean opened = false;
        // две нижние решётки в середине: земля в проёме бывает выше подошвы стены
        int n = 0;
        for (int y = base; y <= base + 5 && n < 2; y++) {
            BlockPos q = new BlockPos(gx, y, gz);
            if (!level.getBlockState(q).is(Blocks.IRON_BARS)) continue;
            level.setBlock(q, Blocks.AIR.defaultBlockState(), 35);
            WICKETS.put(q, new long[]{site.id, level.getGameTime() + Cfg.WICKET_SECONDS.get() * 20L});
            opened = true;
            n++;
        }
        dev.cld.kingdoms.KingdomsMod.LOG.debug("Калитка {}: ворота {} {} {}, подошва {}, открыто {}", site.name, gx, gz, best[2], base, n);
        if (!opened) return;
        level.playSound(null, new BlockPos(gx, base + 1, gz), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN, net.minecraft.sounds.SoundSource.BLOCKS, 1f, 0.8f);
        p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cld_kingdoms.watch.wicket", Cfg.WICKET_SECONDS.get()));
    }

    private static void wickets(ServerLevel level) {
        long now = level.getGameTime();
        for (var it = WICKETS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (now < e.getValue()[1]) continue;
            it.remove();
            // утром решётку уже подняли
            if (!Boolean.TRUE.equals(shut.get((int) e.getValue()[0])) || !dev.cld.kingdoms.world.Chunks.at(level, e.getKey())) continue;
            BlockState cur = level.getBlockState(e.getKey());
            if (cur.isAir() || cur.canBeReplaced()) level.setBlock(e.getKey(), Blocks.IRON_BARS.defaultBlockState(), 35);
        }
    }

    // изнутри: клик по решётке ворот, если стражник рядом
    public static void onBars(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        ServerLevel level = p.serverLevel();
        if (!level.getBlockState(e.getPos()).is(Blocks.IRON_BARS)) return;
        Realm realm = Realm.get(level);
        // поселение берём по часовому: стена может стоять на самом краю земли
        Site site = realm.site(dev.cld.kingdoms.squad.Watch.sentryNear(level, e.getPos().getX(), e.getPos().getY(), e.getPos().getZ()));
        if (site == null || !Boolean.TRUE.equals(shut.get(site.id))) return;
        wicket(level, realm, site, p, e.getPos().getX(), e.getPos().getZ());
    }

    private static boolean portcullis(ServerLevel level, Site site, Stamp stamp, int[] g, boolean close) {
        int gx = site.x + g[0], gz = site.z + g[1];
        if (!dev.cld.kingdoms.world.Chunks.at(level, new BlockPos(gx, 64, gz))) return false;
        int base = stamp.wallBase(gx, gz);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        for (int a = -2; a <= 2; a++) {
            int x = g[2] == 0 ? gx + a : gx, z = g[2] == 0 ? gz : gz + a;
            for (int y = base + 1; y <= base + 5; y++) {
                p.set(x, y, z);
                BlockState cur = level.getBlockState(p);
                // открытую калитку не закрываем раньше срока
                if (close && WICKETS.containsKey(p.immutable())) continue;
                if (close && (cur.isAir() || cur.canBeReplaced())) level.setBlock(p, bars, 35);
                else if (!close && cur.is(Blocks.IRON_BARS)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 35);
            }
        }
        return true;
    }
}
