package dev.cld.kingdoms.war;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityPlan;
import dev.cld.kingdoms.city.Landmark;
import dev.cld.kingdoms.city.Stamp;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

// Сокровищница столицы (ответ 61 анкеты механик): казна державы видна золотом на постаментах и изумрудами в сундуках.
// Здание по проекту скилла (build.py treasury). Чем богаче казна, тем больше золота. Унесённое убавляет казну и считается кражей.
public final class Treasury {
    private static final String KIND = "treasury", TAG = "cld_kvault";

    private Treasury() {}

    // участок сокровищницы, если она уже построена
    public static CityPlan.Lot lot(Site site) {
        if (site == null || site.type != SiteType.CAPITAL) return null;
        CityPlan plan = CityBuilder.planIfReady(site.id);
        if (plan == null) return null;
        for (int i = 0; i < plan.lots.size() && i < site.lot; i++) {
            CityPlan.Lot l = plan.lots.get(i);
            if (Landmark.is(l) && l.bp.hut().endsWith(KIND)) return l;
        }
        return null;
    }

    public static boolean inside(Site site, BlockPos pos) {
        CityPlan.Lot l = lot(site);
        return l != null && l.hit(pos.getX() - site.x, pos.getZ() - site.z, 0);
    }

    // точка шаблона в мире с учётом поворота участка
    private static BlockPos at(Site site, CityPlan.Lot l, int lx, int y, int lz) {
        int wx0 = site.x + l.x0, wz0 = site.z + l.z0;
        return switch (l.rot & 3) {
            case 1 -> new BlockPos(wx0 + l.w - 1 - lz, y, wz0 + lx);
            case 2 -> new BlockPos(wx0 + l.w - 1 - lx, y, wz0 + l.d - 1 - lz);
            case 3 -> new BlockPos(wx0 + lz, y, wz0 + l.d - 1 - lx);
            default -> new BlockPos(wx0 + lx, y, wz0 + lz);
        };
    }

    // раз в секунду, работа раз в 10 секунд
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.TREASURY.get() || server.getTickCount() % 200 != 27) return;
        ServerLevel level = server.overworld();
        for (Site site : realm.sites) {
            CityPlan.Lot l = lot(site);
            Kingdom k = realm.kingdom(site.kingdom);
            if (l == null || k == null) continue;
            int cx = site.x + l.cx(), cz = site.z + l.cz();
            boolean loaded = true;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!dev.cld.kingdoms.world.Chunks.ready(level, (cx >> 4) + dx, (cz >> 4) + dz)) loaded = false;
            if (!loaded) continue;
            show(level, realm, site, k, l);
        }
    }

    private static void show(ServerLevel level, Realm realm, Site site, Kingdom k, CityPlan.Lot l) {
        int wx0 = site.x + l.x0, wz0 = site.z + l.z0;
        BlockPos d0 = at(site, l, 5, 0, 1);
        int gy = Stamp.ground(level, d0.getX(), d0.getZ());
        BlockPos door = d0.atY(gy + 1);
        List<BlockPos> low = new ArrayList<>(), high = new ArrayList<>();
        List<Container> boxes = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = wx0; x < wx0 + l.w; x++) for (int z = wz0; z < wz0 + l.d; z++) for (int y = gy - 1; y <= gy + 6; y++) {
            BlockState s = level.getBlockState(m.set(x, y, z));
            if (s.is(Blocks.CHISELED_POLISHED_BLACKSTONE)) {
                low.add(new BlockPos(x, y + 1, z));
                high.add(new BlockPos(x, y + 2, z));
            } else if ((s.is(Blocks.CHEST) || s.is(Blocks.BARREL)) && level.getBlockEntity(m) instanceof Container c) boxes.add(c);
        }
        // золото на постаментах: сначала нижний ряд, потом верхний
        List<BlockPos> slots = new ArrayList<>(low);
        slots.addAll(high);
        int want = Math.max(0, Math.min(slots.size(), k.treasury / Math.max(1, Cfg.TREASURY_PILE.get())));
        for (int i = 0; i < slots.size(); i++) {
            BlockPos p = slots.get(i);
            BlockState s = level.getBlockState(p);
            if (i < want && s.isAir()) level.setBlock(p, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            else if (i >= want && s.is(Blocks.GOLD_BLOCK)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        // изумруды в сундуках пополняются раз в день, не больше четверти казны
        String dk = "vault|" + site.id;
        if (realm.flags.getOrDefault(dk, -1) != (int) realm.simDay && !boxes.isEmpty()) {
            realm.flags.put(dk, (int) realm.simDay);
            realm.setDirty();
            int have = 0;
            for (Container c : boxes) for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(Items.EMERALD)) have += c.getItem(i).getCount();
            int add = Math.min(256, Math.max(0, k.treasury) / 4) - have;
            if (add > 0) dev.cld.kingdoms.KingdomsMod.LOG.info("Сокровищница {}: казна {}, в сундуках {}, добавлено {}", site.name, k.treasury, have, add);
            for (int n = 0; add > 0 && n < boxes.size() * 27; n++) {
                Container c = boxes.get(n % boxes.size());
                int slot = n / boxes.size();
                if (slot >= c.getContainerSize() || !c.getItem(slot).isEmpty()) continue;
                int put = Math.min(add, 16 + (n * 7) % 17);
                c.setItem(slot, new ItemStack(Items.EMERALD, put));
                c.setChanged();
                add -= put;
            }
        }
        // двое часовых у двери
        int have = level.getEntitiesOfClass(Soldier.class, new AABB(door).inflate(24, 12, 24), s -> s.getPersistentData().getInt(TAG) == site.id + 1).size();
        for (int i = have; i < 2; i++) {
            BlockPos post = Squad.free(level, at(site, l, i == 0 ? 3 : 7, gy + 1, 1));
            Soldier s = Squad.spawn(level, post, k, null, 3);
            if (s == null) continue;
            s.setKind(Soldier.SPEAR);
            s.setCustomName(Component.translatable("cld_kingdoms.vault.guard"));
            s.getPersistentData().putInt(TAG, site.id + 1);
            s.setOrder(Soldier.GUARD);
            s.setPersistenceRequired();
        }
    }

    // из сундуков сокровищницы унесли столько предметов
    public static void robbed(Realm realm, Site site, int stolen) {
        Kingdom k = realm.kingdom(site.kingdom);
        if (k == null) return;
        k.treasury = Math.max(0, k.treasury - stolen);
        realm.setDirty();
    }

    // золотой блок с постамента: true, если это была кража из казны
    public static boolean onBreak(ServerPlayer p, Realm realm, BlockPos pos, BlockState state) {
        if (!Cfg.TREASURY.get() || !state.is(Blocks.GOLD_BLOCK) || p.isCreative()) return false;
        Site site = realm.at(pos.getX(), pos.getZ());
        if (site == null || !inside(site, pos)) return false;
        Kingdom k = realm.kingdom(site.kingdom);
        if (k == null) return false;
        k.treasury = Math.max(0, k.treasury - Cfg.TREASURY_PILE.get());
        realm.setDirty();
        Law.fine(p, realm, site, Math.min(Cfg.FINE_THEFT.get() * 9, Cfg.FINE_THEFT_MAX.get()), "theft");
        return true;
    }
}
