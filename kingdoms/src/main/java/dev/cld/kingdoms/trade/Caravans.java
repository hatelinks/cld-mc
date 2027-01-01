package dev.cld.kingdoms.trade;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.quest.Quest;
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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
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
    private static final String ESCORT = "cld_escort";

    // лошадь с повозкой и части повозки: их каждый тик поворачиваем за лошадью
    private static final Map<Horse, List<Display>> CARTS = new HashMap<>();

    public static void clear() {
        NEXT.clear();
        CARTS.clear();
    }

    // зовётся каждый тик: повозка смотрит туда же, куда лошадь
    public static void turn() {
        if (CARTS.isEmpty()) return;
        Iterator<Map.Entry<Horse, List<Display>>> it = CARTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Horse, List<Display>> e = it.next();
            Horse h = e.getKey();
            if (!h.isAlive() || h.isRemoved()) {
                // лошади нет: повозка без неё в воздухе не висит
                for (Display d : e.getValue()) d.discard();
                it.remove();
                continue;
            }
            float yaw = h.yBodyRot;
            for (Display d : e.getValue()) {
                if (d.getVehicle() != h) d.startRiding(h, true);
                d.setYRot(yaw);
            }
        }
    }

    // караваны без хозяина (перезапуск сервера, хозяин погиб) убираем вместе с повозкой
    private static void sweep(ServerLevel level, ServerPlayer p) {
        for (Entity e : level.getEntities((Entity) null, p.getBoundingBox().inflate(128), o -> o.getPersistentData().contains(TAG))) {
            Entity m = level.getEntity(e.getPersistentData().getInt(TAG));
            if (m instanceof Soldier s && s.isAlive() && s.duty == Soldier.CARAVAN) continue;
            if (e instanceof Soldier) continue;
            e.discard();
        }
    }

    // часть повозки: брусок из блока, середина низа в точке x y z от ног лошади, deg это поворот вокруг оси колеса
    private static void part(ServerLevel level, Horse horse, List<Display> out, double lift, BlockState state, double x, double y, double z, double sx, double sy, double sz, float deg) {
        Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(level);
        if (d == null) return;
        org.joml.Quaternionf q = new org.joml.Quaternionf().rotationX((float) Math.toRadians(deg));
        // блок рисуется от угла, поэтому сдвигаем на половину размера с учётом поворота
        org.joml.Vector3f half = q.transform(new org.joml.Vector3f((float) sx / 2, (float) sy / 2, (float) sz / 2));
        CompoundTag tag = d.saveWithoutId(new CompoundTag());
        CompoundTag tr = new CompoundTag();
        tr.put("translation", floats((float) x - half.x, (float) (y + sy / 2 - lift) - half.y, (float) z - half.z));
        tr.put("scale", floats((float) sx, (float) sy, (float) sz));
        tr.put("left_rotation", floats(q.x, q.y, q.z, q.w));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        tag.put("block_state", NbtUtils.writeBlockState(state));
        tag.putInt("teleport_duration", 3);
        tag.putFloat("view_range", 1.5f);
        d.load(tag);
        d.moveTo(horse.getX(), horse.getY(), horse.getZ(), horse.yBodyRot, 0);
        d.getPersistentData().putInt(TAG, horse.getPersistentData().getInt(TAG));
        level.addFreshEntity(d);
        d.startRiding(horse, true);
        out.add(d);
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    // двухколёсная повозка за лошадью: настил, борта, оглобли, колёса и груз
    private static void cart(ServerLevel level, Horse horse) {
        List<Display> parts = new ArrayList<>();
        double lift = horse.getPassengerRidingPosition(horse).y - horse.getY();
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), dark = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState bar = Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState(), rim = Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState();
        double cz = -3.1;
        part(level, horse, parts, lift, plank, 0, 0.55, cz, 1.5, 0.14, 2.4, 0);
        for (int side = -1; side <= 1; side += 2) {
            part(level, horse, parts, lift, dark, side * 0.72, 0.69, cz, 0.08, 0.42, 2.4, 0);
            part(level, horse, parts, lift, bar, side * 0.56, 0.72, -0.85, 0.08, 0.08, 2.1, 0);
            // колесо из двух брусков крест-накрест: издали читается как круг
            part(level, horse, parts, lift, rim, side * 0.86, 0.06, cz, 0.12, 0.9, 0.9, 0);
            part(level, horse, parts, lift, rim, side * 0.87, 0.06, cz, 0.1, 0.9, 0.9, 45);
        }
        part(level, horse, parts, lift, dark, 0, 0.69, cz + 1.16, 1.36, 0.42, 0.08, 0);
        part(level, horse, parts, lift, dark, 0, 0.69, cz - 1.16, 1.36, 0.42, 0.08, 0);
        part(level, horse, parts, lift, bar, 0, 0.5, cz, 1.6, 0.1, 0.1, 0);
        part(level, horse, parts, lift, Blocks.BARREL.defaultBlockState(), -0.3, 0.69, cz + 0.6, 0.66, 0.66, 0.66, 0);
        part(level, horse, parts, lift, Blocks.HAY_BLOCK.defaultBlockState(), 0.32, 0.69, cz - 0.1, 0.62, 0.62, 0.62, 0);
        part(level, horse, parts, lift, Blocks.WHITE_WOOL.defaultBlockState(), -0.28, 0.69, cz - 0.6, 0.5, 0.4, 0.6, 0);
        part(level, horse, parts, lift, Blocks.BARREL.defaultBlockState(), 0.3, 0.69, cz - 0.82, 0.5, 0.5, 0.5, 0);
        CARTS.put(horse, parts);
    }

    // зовётся раз в секунду
    public static void tick(MinecraftServer server, Realm realm) {
        if (server.getTickCount() % 200 != 47) return;
        ServerLevel level = server.overworld();
        for (ServerPlayer p : level.players()) sweep(level, p);
        if (Cfg.QUEST_ESCORT.get()) escorts(level, realm);
        if (!Cfg.CARAVANS.get()) return;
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
    public static boolean spawn(ServerLevel level, Realm realm, ServerPlayer p) { return spawn(level, realm, p, null); }

    // есть ли дорога державы, которая идёт от одного поселения к другому
    public static boolean linked(Realm realm, Site a, Site b) {
        for (int[] poly : realm.roads) {
            boolean na = false, nb = false;
            for (int i = 0; i + 1 < poly.length; i += 2) {
                if (a.dist(poly[i], poly[i + 1]) < a.radius + 160) na = true;
                if (b.dist(poly[i], poly[i + 1]) < b.radius + 160) nb = true;
            }
            if (na && nb) return true;
        }
        return false;
    }

    private static Soldier escortOf(ServerLevel level, ServerPlayer p, int quest) {
        for (Soldier s : level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(128), s -> s.duty == Soldier.CARAVAN)) {
            if (s.getPersistentData().contains(ESCORT) && s.getPersistentData().getInt(ESCORT) == quest) return s;
        }
        return null;
    }

    // караваны по заданиям сопровождения (ответ 21): выходят на дорогу рядом с игроком и идут к цели
    private static void escorts(ServerLevel level, Realm realm) {
        for (Quest q : realm.quests) {
            if (q.kind != Quest.LETTER || !q.item.equals("escort") || q.have > 0) continue;
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
            if (p == null || p.serverLevel() != level || p.isSpectator()) continue;
            Site from = realm.site(q.site), to = realm.site(q.target);
            if (from == null || to == null) continue;
            Soldier m = escortOf(level, p, q.id);
            if (m == null) {
                // в первый раз караван ждёт у своего города, а не у цели
                if (!q.spawned && from.dist(p.getX(), p.getZ()) > to.dist(p.getX(), p.getZ())) continue;
                if (spawn(level, realm, p, q) && !q.spawned) {
                    q.spawned = true;
                    realm.setDirty();
                    p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.escort_go", to.name).withStyle(ChatFormatting.GOLD));
                }
            } else if (q.tx == 0 && from.dist(m.getX(), m.getZ()) > from.radius + 120 && RND.nextInt(100) < Cfg.ESCORT_AMBUSH.get()) {
                // на полпути засада: один раз за дорогу
                q.tx = 1;
                realm.setDirty();
                dev.cld.kingdoms.quest.Bandits.debug(level, p);
            }
        }
    }

    public static boolean spawn(ServerLevel level, Realm realm, ServerPlayer p, Quest q) {
        Site aim = q == null ? null : realm.site(q.target);
        int[] seg = aim == null ? Roads.segNear(p.getBlockX(), p.getBlockZ(), 48) : Roads.segToward(realm, p.getBlockX(), p.getBlockZ(), 48, aim);
        if (seg == null || seg[4] >= realm.roads.size()) return false;
        if (q == null && !level.getEntitiesOfClass(Soldier.class, p.getBoundingBox().inflate(128), s -> s.duty == Soldier.CARAVAN).isEmpty()) return false;
        int[] poly = realm.roads.get(seg[4]);
        Kingdom k = realm.kingdom(realm.roadKingdom.get(seg[4]));
        if (k == null) return false;
        // откуда караван: поселение державы у конца дороги
        int dir = RND.nextBoolean() ? 1 : -1;
        Site goal = q == null ? null : realm.site(q.target);
        if (goal != null) {
            // караван по заданию идёт в ту сторону дороги, чей конец ближе к цели
            int last = poly.length / 2 - 1;
            dir = goal.dist(poly[last * 2], poly[last * 2 + 1]) < goal.dist(poly[0], poly[1]) ? 1 : -1;
        }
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
        if (q != null && realm.site(q.site) != null) origin = realm.site(q.site);
        if (origin == null) return false;
        // точка на отрезке в 30-40 блоках от игрока, со стороны начала пути
        double dx = seg[2] - seg[0], dz = seg[3] - seg[1];
        double len = Math.max(1, Math.hypot(dx, dz));
        double t = ((p.getX() - seg[0]) * dx + (p.getZ() - seg[1]) * dz) / (len * len);
        t = Math.max(0, Math.min(1, t - dir * 34 / len));
        int x = (int) Math.round(seg[0] + dx * t), z = (int) Math.round(seg[1] + dz * t);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, x >> 4, z >> 4) || realm.at(x, z) != null) return false;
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
        if (q != null && goal != null) {
            master.getPersistentData().putInt(ESCORT, q.id);
            master.setCustomName(Component.translatable("cld_kingdoms.caravan.escort", goal.name));
        }
        // вместо одной ламы лошадь с повозкой
        boolean carted = false;
        Horse horse = Cfg.CARAVAN_CART.get() ? EntityType.HORSE.create(level) : null;
        if (horse != null) {
            horse.moveTo(x + 0.5, y, z + 0.5, p.getYRot(), 0);
            horse.setTamed(true);
            horse.setPersistenceRequired();
            horse.getPersistentData().putInt(TAG, master.getId());
            level.addFreshEntity(horse);
            horse.setLeashedTo(master, true);
            cart(level, horse);
            carted = true;
        }
        for (int i = carted ? 1 : 0; i < 2; i++) {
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
        int escort = s.getPersistentData().contains(ESCORT) ? s.getPersistentData().getInt(ESCORT) : -1;
        if (escort >= 0) {
            for (Quest q : realm.quests) {
                if (q.id != escort || q.have > 0) continue;
                Site goal = realm.site(q.target);
                if (goal == null) continue;
                // караван у земли цели или в конце дороги к ней: дело сделано, если игрок рядом
                boolean end = s.road >= 0 && s.road < realm.roads.size() && (s.vert < 0 || s.vert * 2 + 1 >= realm.roads.get(s.road).length);
                double gd = goal.dist(s.getX(), s.getZ());
                if (gd > goal.land() + 24 && !(end && gd < goal.radius + 200)) continue;
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(q.player);
                if (p == null || p.distanceToSqr(s) > 48 * 48) continue;
                q.have = 1;
                realm.setDirty();
                p.sendSystemMessage(Component.translatable("cld_kingdoms.quest.escort_done", goal.name).withStyle(ChatFormatting.GREEN));
                dev.cld.kingdoms.quest.Quests.sync(p);
                leave(level, s);
                return;
            }
        }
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
        if (here != null && s.tickCount > 200 && escort < 0) {
            leave(level, s);
            return;
        }
        double step = Math.min(14, d);
        int px = (int) Math.floor(s.getX() + dx / d * step), pz = (int) Math.floor(s.getZ() + dz / d * step);
        if (!dev.cld.kingdoms.world.Chunks.ready(level, px >> 4, pz >> 4)) return;
        // караван встал (дерево на пути, яма): через 6 секунд переносим его к следующей точке дороги
        var data = s.getPersistentData();
        long cell = BlockPos.asLong(s.getBlockX() >> 1, 0, s.getBlockZ() >> 1);
        int stuck = data.getLong("cld_kpos") == cell ? data.getInt("cld_kstuck") + 1 : 0;
        data.putLong("cld_kpos", cell);
        data.putInt("cld_kstuck", stuck);
        if (stuck >= 6) {
            int gx = (int) Math.floor(tx), gz = (int) Math.floor(tz);
            if (!dev.cld.kingdoms.world.Chunks.ready(level, gx >> 4, gz >> 4)) return;
            data.putInt("cld_kstuck", 0);
            int id = data.getInt(TAG);
            int gy = ground(level, gx, gz);
            for (Entity e : level.getEntities(s, s.getBoundingBox().inflate(32), o -> !(o instanceof Display) && o.getPersistentData().contains(TAG) && o.getPersistentData().getInt(TAG) == id)) e.teleportTo(gx + 0.5, gy, gz + 0.5);
            s.teleportTo(gx + 0.5, gy, gz + 0.5);
            return;
        }
        s.getNavigation().moveTo(px + 0.5, ground(level, px, pz), pz + 0.5, 0.75);
    }

    // земля в столбце: верх без листвы и без стволов деревьев
    private static int ground(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, y - 1, z);
        while (m.getY() > level.getMinBuildHeight() && level.getBlockState(m).is(net.minecraft.tags.BlockTags.LOGS)) m.move(0, -1, 0);
        return m.getY() + 1;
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
        Realm realm = Realm.get(level.getServer());
        int escort = master.getPersistentData().contains(ESCORT) ? master.getPersistentData().getInt(ESCORT) : -1;
        if (escort >= 0) {
            // караванщик погиб в дороге: задание сорвано
            for (java.util.Iterator<Quest> it = realm.quests.iterator(); it.hasNext();) {
                Quest q = it.next();
                if (q.id != escort) continue;
                it.remove();
                realm.addRep(q.player, q.site, -Cfg.ESCORT_FAIL_REP.get());
                realm.setDirty();
                ServerPlayer owner = level.getServer().getPlayerList().getPlayer(q.player);
                if (owner != null) {
                    owner.sendSystemMessage(Component.translatable("cld_kingdoms.quest.escort_lost", Cfg.ESCORT_FAIL_REP.get()).withStyle(ChatFormatting.RED));
                    dev.cld.kingdoms.quest.Quests.sync(owner);
                }
                break;
            }
        }
        dev.cld.kingdoms.war.Tension.caravanKilled(realm, realm.site(master.ref), master.getX(), master.getZ());
        if (!(killer instanceof ServerPlayer p)) return;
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
