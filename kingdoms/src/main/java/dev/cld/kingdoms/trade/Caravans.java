package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.law.Law;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Roads;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Караваны на дорогах держав (ответы 108, 109): караванщик с ламами и охраной идёт по дороге рядом с игроком.
// Вдали от игроков караванов в мире нет. У караванщика можно купить товар, а можно ограбить: падает честь и отношение.
public final class Caravans {
    private Caravans() {}

    private static final String TAG = "cld_kcar";
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Random RND = new Random();

    public static void clear() { NEXT.clear(); }

    // зовётся раз в секунду
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.CARAVANS.get() || server.getTickCount() % 200 != 47) return;
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        if (level.isNight()) return;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            Long next = NEXT.get(p.getUUID());
            if (next != null && now < next) continue;
            if (RND.nextInt(100) >= Cfg.CARAVAN_CHANCE.get()) continue;
            if (spawn(level, realm, p)) NEXT.put(p.getUUID(), now + Cfg.CARAVAN_PAUSE.get() * 1200L);
        }
    }

    // для проверок и для tick: караван на ближайшей дороге
    public static boolean spawn(ServerLevel level, Realm realm, ServerPlayer p) {
        int[] seg = Roads.segNear(p.getBlockX(), p.getBlockZ(), 48);
        if (seg == null || seg[4] >= realm.roads.size()) return false;
        if (!level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(128), s -> s.duty == Soldier.CARAVAN).isEmpty()) return false;
        int[] poly = realm.roads.get(seg[4]);
        Kingdom k = realm.kingdom(realm.roadKingdom.get(seg[4]));
        if (k == null) return false;
        // откуда караван: поселение державы у конца дороги
        int dir = RND.nextBoolean() ? 1 : -1;
        int from = dir > 0 ? 0 : poly.length / 2 - 1;
        Site origin = null;
        double od = Double.MAX_VALUE;
        for (Site s : realm.sites) {
            if (s.kingdom != k.id || s.type == SiteType.RUIN) continue;
            double d = s.dist(poly[from * 2], poly[from * 2 + 1]);
            if (d < od) {
                od = d;
                origin = s;
            }
        }
        if (origin == null) return false;
        // точка на отрезке в 30-40 блоках от игрока, со стороны начала пути
        double dx = seg[2] - seg[0], dz = seg[3] - seg[1];
        double len = Math.max(1, Math.hypot(dx, dz));
        double t = ((p.getX() - seg[0]) * dx + (p.getZ() - seg[1]) * dz) / (len * len);
        t = Math.max(0, Math.min(1, t - dir * 34 / len));
        int x = (int) Math.round(seg[0] + dx * t), z = (int) Math.round(seg[1] + dz * t);
        if (!level.hasChunk(x >> 4, z >> 4) || realm.at(x, z) != null) return false;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.getFluidState(pos.below()).isEmpty() || Math.abs(y - p.getBlockY()) > 24) return false;
        // следующая точка пути: конец этого отрезка в сторону движения
        int vert = -1;
        for (int i = 0; i + 3 < poly.length; i += 2) {
            if (poly[i] == seg[0] && poly[i + 1] == seg[1] && poly[i + 2] == seg[2] && poly[i + 3] == seg[3]) vert = dir > 0 ? i / 2 + 1 : i / 2;
        }
        if (vert < 0) return false;
        Soldier master = Squad.spawn(level, pos, k, null, 2);
        if (master == null) return false;
        master.duty = Soldier.CARAVAN;
        master.ref = origin.id;
        master.road = seg[4];
        master.vert = vert;
        master.dir = dir;
        master.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        master.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        master.setCustomName(Component.translatable("cld_kingdoms.caravan.master", origin.name));
        master.getPersistentData().putInt(TAG, master.getId());
        for (int i = 0; i < 2; i++) {
            Llama llama = EntityType.LLAMA.create(level);
            if (llama == null) continue;
            llama.moveTo(x + 0.5 + RND.nextInt(3) - 1, y, z + 0.5 + RND.nextInt(3) - 1, 0, 0);
            llama.setTamed(true);
            llama.setPersistenceRequired();
            llama.setItemSlot(EquipmentSlot.BODY, new ItemStack(i == 0 ? Items.RED_CARPET : Items.YELLOW_CARPET));
            llama.getPersistentData().putInt(TAG, master.getId());
            level.addFreshEntity(llama);
            llama.setLeashedTo(master, true);
        }
        for (int i = 0; i < Cfg.CARAVAN_GUARDS.get(); i++) {
            Soldier g = Squad.spawn(level, pos.offset(RND.nextInt(5) - 2, 0, RND.nextInt(5) - 2), k, null, 2);
            if (g == null) continue;
            g.duty = Soldier.CARAVAN_GUARD;
            g.ref = master.getId();
            g.setCustomName(Component.translatable("cld_kingdoms.caravan.guard"));
            g.getPersistentData().putInt(TAG, master.getId());
        }
        return true;
    }

    // шаг караванщика и охраны
    public static void step(ServerLevel level, Soldier s) {
        if (s.getTarget() != null) return;
        if (s.duty == Soldier.CARAVAN_GUARD) {
            Entity m = level.getEntity(s.ref);
            // после перезахода номер сущности другой: охрана без каравана уходит
            if (!(m instanceof Soldier master) || !master.isAlive() || master.duty != Soldier.CARAVAN) {
                if (s.tickCount > 100) s.discard();
                return;
            }
            if (s.distanceToSqr(m) > 25) s.getNavigation().moveTo(m, 1.0);
            return;
        }
        Realm realm = Realm.get(level.getServer());
        if (s.road < 0 || s.road >= realm.roads.size() || level.getNearestPlayer(s, 96) == null) {
            leave(level, s);
            return;
        }
        int[] poly = realm.roads.get(s.road);
        if (s.vert < 0 || s.vert * 2 + 1 >= poly.length) {
            leave(level, s);
            return;
        }
        double tx = poly[s.vert * 2] + 0.5, tz = poly[s.vert * 2 + 1] + 0.5;
        double dx = tx - s.getX(), dz = tz - s.getZ();
        double d = Math.hypot(dx, dz);
        // в поселение караван не заходит: у его земли путь кончается
        Site here = realm.at(s.getX(), s.getZ());
        if (d < 6) {
            s.vert += s.dir;
            return;
        }
        if (here != null && s.tickCount > 200) {
            leave(level, s);
            return;
        }
        double step = Math.min(14, d);
        int px = (int) Math.floor(s.getX() + dx / d * step), pz = (int) Math.floor(s.getZ() + dz / d * step);
        if (!level.hasChunk(px >> 4, pz >> 4)) return;
        int py = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
        s.getNavigation().moveTo(px + 0.5, py, pz + 0.5, 0.75);
    }

    // караван ушёл: вместе с ламами и охраной
    private static void leave(ServerLevel level, Soldier master) {
        int id = master.getPersistentData().getInt(TAG);
        for (Entity e : level.getEntities(master, master.getBoundingBox().inflate(48), o -> o.getPersistentData().contains(TAG) && o.getPersistentData().getInt(TAG) == id)) e.discard();
        master.discard();
    }

    public static void trade(ServerPlayer p, Soldier master) {
        Realm realm = Realm.get(p.server);
        Site site = realm.site(master.ref);
        if (site == null) return;
        Market.open(p, realm, site, realm.kingdomOf(site), true);
    }

    // на караван напали: охрана идёт на обидчика
    public static void alarm(Soldier hit, ServerPlayer p) {
        if (!(hit.level() instanceof ServerLevel level)) return;
        for (Soldier g : level.getEntitiesOfClass(Soldier.class, hit.getBoundingBox().inflate(24), o -> o.duty == Soldier.CARAVAN_GUARD)) g.setTarget(p);
    }

    public static void onDeath(ServerLevel level, Soldier master, Entity killer) {
        if (!(killer instanceof ServerPlayer p)) return;
        Realm realm = Realm.get(level.getServer());
        Site site = realm.site(master.ref);
        if (site == null) return;
        Kingdom k = realm.kingdomOf(site);
        // добыча: выручка и товар
        master.spawnAtLocation(new ItemStack(Items.EMERALD, 6 + RND.nextInt(9)));
        for (int i = 0; i < 3; i++) master.spawnAtLocation(new ItemStack(Market.sample(site, k.nation, RND), 8 + RND.nextInt(9)));
        realm.addHonor(p.getUUID(), -Cfg.CARAVAN_HONOR.get());
        for (Site s : realm.sites) if (s.kingdom == k.id && s.type != SiteType.RUIN) realm.addRep(p.getUUID(), s.id, -Cfg.CARAVAN_REP.get());
        realm.setDirty();
        p.sendSystemMessage(Component.translatable("cld_kingdoms.caravan.robbed", k.name, Cfg.CARAVAN_HONOR.get(), Cfg.CARAVAN_REP.get()).withStyle(ChatFormatting.RED));
        Law.fine(p, realm, site, Cfg.CARAVAN_FINE.get(), "robbery");
        dev.cld.kingdoms.quest.Quests.sync(p);
    }
}
