package dev.cld.kingdoms.quest;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.city.Landmark;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.trade.Inn;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;

// места у дорог держав (ответы 114 и 116 анкеты механик): верстовые столбы, святилища, заставы, трактиры и дворы посада
public final class Wayside {
    public static final int STONE = 0, SHRINE = 1, POST = 2, INN = 3, FARM = 4, MILL = 5, SAW = 6, WMILL = 7, WIND = 8;
    public static final int PLAN = 0, BUILT = 1, BAD = 2;
    private static final String[] KIND = {"milestone", "shrine", "post", "tavern", "farm", "mill", "sawmill", "watermill", "windmill"};
    private static final String TAG = "cld_kway", ROLE = "cld_kway_role", YARD = "cld_kway_yard";

    // точка на дороге: номер, x, z, сторона и направление дороги в сотых, вид, концы дороги
    public record Spot(int id, int x, int z, double px, double pz, int kind, int from, int to) {}

    private static List<Spot> SPOTS;
    private static int seen = -1;

    private Wayside() {}

    public static void clear() {
        SPOTS = null;
        seen = -1;
    }

    private static String key(int id) { return "way|" + id; }

    public static boolean create() { return Cfg.CREATE.get() && net.neoforged.fml.ModList.get().isLoaded("create"); }

    public static int state(Realm realm, int id) { return realm.flags.getOrDefault(key(id), PLAN); }

    public static int[] pos(Realm realm, int id) {
        return new int[]{realm.flags.getOrDefault(key(id) + "|x", 0), realm.flags.getOrDefault(key(id) + "|y", 64), realm.flags.getOrDefault(key(id) + "|z", 0)};
    }

    private static Site nearest(Realm realm, int x, int z) {
        Site best = null;
        for (Site s : realm.sites) if (best == null || s.dist(x, z) < best.dist(x, z)) best = s;
        return best;
    }

    // места считаются по дорогам плана: через каждый шаг пути, не на земле поселений и не у памятников
    public static List<Spot> spots(Realm realm) {
        if (SPOTS != null && seen == realm.roads.size()) return SPOTS;
        List<Spot> out = new ArrayList<>();
        int step = Cfg.WAY_STEP.get();
        // посад (ответ 114): у дорог, выходящих из города или столицы, до трёх дворов сразу за его землёй
        java.util.Map<Integer, Integer> yards = new java.util.HashMap<>();
        for (int r = 0; r < realm.roads.size() && r < 4096; r++) {
            int[] p = realm.roads.get(r);
            if (p.length < 4) continue;
            for (int end = 0; end < 2; end++) {
                Site t = end == 0 ? nearest(realm, p[0], p[1]) : nearest(realm, p[p.length - 2], p[p.length - 1]);
                if (t == null || (t.type != dev.cld.kingdoms.world.SiteType.CITY && t.type != dev.cld.kingdoms.world.SiteType.CAPITAL)) continue;
                int have = yards.getOrDefault(t.id, 0);
                if (have >= 3) continue;
                double[] at = along(p, end == 1, t, t.land() + 110);
                if (at == null) continue;
                int x = (int) Math.round(at[0]), z = (int) Math.round(at[1]);
                boolean ok = realm.monumentAt(x, z, 90) == null;
                for (Site o : realm.sites) if (o.dist(x, z) < o.land() + 80) ok = false;
                for (Spot o : out) if (Math.abs(o.x - x) < 70 && Math.abs(o.z - z) < 70) ok = false;
                if (!ok) continue;
                double side = (t.id + have) % 2 == 0 ? 1 : -1;
                int id = 300000 + t.id * 4 + have, kind = FARM + (t.id + have) % 3;
                // с Create мельницы работают (ответ 117): половина водяные с колесом, половина ветряные с крыльями на подшипнике; уже построенная остаётся какой была
                if (kind == MILL && create()) kind = state(realm, id) == BUILT ? realm.flags.getOrDefault(key(id) + "|k", MILL) : t.id % 2 == 0 ? WMILL : WIND;
                out.add(new Spot(id, x, z, -at[3] * side, at[2] * side, kind, t.id, t.id));
                yards.put(t.id, have + 1);
            }
        }
        for (int r = 0; r < realm.roads.size() && r < 4096; r++) {
            int[] p = realm.roads.get(r);
            if (p.length < 4) continue;
            Site a = nearest(realm, p[0], p[1]), b = nearest(realm, p[p.length - 2], p[p.length - 1]);
            if (a == null || b == null) continue;
            double total = 0;
            for (int i = 0; i + 3 < p.length; i += 2) total += Math.hypot(p[i + 2] - p[i], p[i + 3] - p[i + 1]);
            double next = step / 2.0, walked = 0;
            int k = 0;
            for (int i = 0; i + 3 < p.length && k < 64; i += 2) {
                double dx = p[i + 2] - p[i], dz = p[i + 3] - p[i + 1], len = Math.hypot(dx, dz);
                if (len < 1) continue;
                while (next <= walked + len && k < 64) {
                    double t = (next - walked) / len;
                    int x = (int) Math.round(p[i] + dx * t), z = (int) Math.round(p[i + 1] + dz * t);
                    int n = k++;
                    double at = next;
                    next += step;
                    boolean ok = realm.monumentAt(x, z, 90) == null;
                    for (Site s : realm.sites) if (s.dist(x, z) < s.land() + 80) ok = false;
                    // дороги у городов сходятся: второе место рядом с первым не нужно
                    for (Spot o : out) if (Math.abs(o.x - x) < step / 2 && Math.abs(o.z - z) < step / 2) ok = false;
                    if (!ok) continue;
                    long h = (r * 31L + n) * 2654435761L;
                    int pick = (int) Math.floorMod(h >> 7, 10L);
                    int kind = pick < 2 ? SHRINE : pick < 4 ? POST : pick == 4 && total >= 1400 && at >= 500 && total - at >= 500 ? INN : STONE;
                    double side = (h >> 3 & 1) == 0 ? 1 : -1;
                    out.add(new Spot(r * 64 + n, x, z, -dz / len * side, dx / len * side, kind, a.id, b.id));
                }
                walked += len;
            }
        }
        SPOTS = out;
        seen = realm.roads.size();
        return out;
    }

    // первая точка дороги, считая от её конца, дальше want блоков от середины поселения: x, z и направление
    private static double[] along(int[] p, boolean fromEnd, Site t, double want) {
        int n = p.length / 2;
        for (int i = 0; i + 1 < n; i++) {
            int a = fromEnd ? n - 1 - i : i, b = fromEnd ? n - 2 - i : i + 1;
            double dx = p[b * 2] - p[a * 2], dz = p[b * 2 + 1] - p[a * 2 + 1], len = Math.hypot(dx, dz);
            if (len < 1) continue;
            for (double d = 0; d <= len; d += 8) {
                double x = p[a * 2] + dx * d / len, z = p[a * 2 + 1] + dz * d / len;
                if (t.dist(x, z) >= want) return new double[]{x, z, dx / len, dz / len};
            }
        }
        return null;
    }

    // поворот шаблона входом к дороге: дорога лежит против стороны px, pz
    private static int rot(Spot s) {
        if (Math.abs(s.pz) >= Math.abs(s.px)) return s.pz > 0 ? 0 : 2;
        return s.px > 0 ? 3 : 1;
    }

    // раз в секунду: молитва у святилищ; раз в 5 секунд стройка и люди
    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.WAYSIDE.get() || realm.roads.isEmpty()) return;
        ServerLevel level = server.overworld();
        boolean slow = server.getTickCount() % 100 == 47;
        List<Spot> all = spots(realm);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            if (slow && Cfg.BRIDGES.get()) for (int[] f : dev.cld.kingdoms.world.Roads.ferries(realm)) if (Math.abs(f[1] - p.getX()) < 96 && Math.abs(f[3] - p.getZ()) < 96) ferryman(level, realm, f);
            for (Spot s : all) {
                double dx = p.getX() - s.x, dz = p.getZ() - s.z;
                if (dx * dx + dz * dz > 110 * 110) continue;
                int st = state(realm, s.id);
                if (st == PLAN && slow) st = build(level, realm, s);
                if (st != BUILT) continue;
                int[] c = pos(realm, s.id);
                if (s.kind == SHRINE && p.isShiftKeyDown() && p.distanceToSqr(c[0] + 0.5, c[1] + 1, c[2] + 0.5) < 16) pray(level, realm, s, p);
                if (slow && s.kind >= POST) men(level, realm, s, c);
                if (slow && s.kind == WIND) spin(level, realm, s, c);
            }
        }
    }

    // крылья ветряной мельницы: шаблон ставит паруса блоками, подшипник Create собирает их в крыло; зовём его сборку, пока не закрутится
    private static void spin(ServerLevel level, Realm realm, Spot s, int[] c) {
        int rot = realm.flags.getOrDefault(key(s.id) + "|r", 0);
        BlockPos at = cell(level, c, rot, Landmark.size(KIND[WIND]), 5, 3).above(7);
        if (!dev.cld.kingdoms.world.Chunks.at(level, at)) return;
        var be = level.getBlockEntity(at);
        if (be == null || !be.getClass().getName().endsWith("WindmillBearingBlockEntity")) return;
        try {
            if (!(boolean) be.getClass().getMethod("isRunning").invoke(be)) be.getClass().getMethod("assemble").invoke(be);
        } catch (ReflectiveOperationException | LinkageError e) {
            // другая версия Create: крылья остаются блоками
        }
    }

    private static int build(ServerLevel level, Realm realm, Spot s) {
        Site near = nearest(realm, s.x, s.z);
        Kingdom k = near == null ? null : realm.kingdomOf(near);
        if (k == null) return PLAN;
        int[] size = Landmark.size(KIND[s.kind]);
        int rot = rot(s), w = (rot & 1) == 0 ? size[0] : size[1], d = (rot & 1) == 0 ? size[1] : size[0];
        int off = Math.max(w, d) / 2 + 7;
        int ax = s.x + (int) Math.round(s.px * off), az = s.z + (int) Math.round(s.pz * off);
        int[] at = Camps.place(level, realm, ax, az, KIND[s.kind], k.nation, w, d, null, rot, 40);
        if (at != null && at.length == 0) return PLAN;
        if (at == null) {
            realm.flags.put(key(s.id), BAD);
            realm.setDirty();
            return BAD;
        }
        realm.flags.put(key(s.id), BUILT);
        realm.flags.put(key(s.id) + "|x", at[0]);
        realm.flags.put(key(s.id) + "|y", at[1]);
        realm.flags.put(key(s.id) + "|z", at[2]);
        realm.flags.put(key(s.id) + "|r", rot);
        realm.flags.put(key(s.id) + "|k", s.kind);
        realm.setDirty();
        KingdomsMod.LOG.info("У дороги поставлено: {} {} {} {}, поворот {}", KIND[s.kind], at[0], at[1], at[2], rot);
        if (s.kind == STONE) signs(level, realm, s, at);
        return BUILT;
    }

    // таблички столба: куда ведёт дорога и сколько блоков пути
    public static int signs(ServerLevel level, Realm realm, Spot s, int[] c) {
        Site a = realm.site(s.from), b = realm.site(s.to);
        if (a == null || b == null) return 0;
        int n = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = c[1] + 5; y >= c[1] - 1; y--) for (int x = c[0] - 3; x <= c[0] + 3; x++) for (int z = c[2] - 3; z <= c[2] + 3; z++) {
            if (!(level.getBlockEntity(m.set(x, y, z)) instanceof SignBlockEntity sign)) continue;
            Site t = n == 0 ? a : b;
            int far = (int) Math.round(t.dist(c[0], c[2]) / 10) * 10;
            // название державы на табличку не помещается
            Component c0 = Component.literal(t.name), c1 = Component.translatable("cld_kingdoms.way.far", far);
            sign.updateText(tx -> tx.setMessage(0, Component.translatable("cld_kingdoms.way.to")).setMessage(1, c0).setMessage(2, c1).setMessage(3, Component.empty()), true);
            sign.setWaxed(true);
            level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(), 3);
            n++;
        }
        return n;
    }

    // молитва присев у алтаря: раз в день благословение по обычаю народа
    private static void pray(ServerLevel level, Realm realm, Spot s, ServerPlayer p) {
        String key = p.getUUID() + "|pray|" + s.id;
        int day = (int) (level.getDayTime() / 24000L);
        if (realm.flags.getOrDefault(key, -1) == day) return;
        realm.flags.put(key, day);
        realm.setDirty();
        Nation n = Squad.nationAt(level, s.x, s.z);
        int ticks = Cfg.WAY_BLESS.get() * 20;
        p.addEffect(new MobEffectInstance(n == Nation.NORTH ? MobEffects.DAMAGE_BOOST : n == Nation.DESERT ? MobEffects.MOVEMENT_SPEED : MobEffects.REGENERATION, ticks, 0));
        p.addEffect(new MobEffectInstance(MobEffects.LUCK, ticks, 0));
        p.sendSystemMessage(Component.translatable("cld_kingdoms.way.pray." + (n == Nation.NORTH ? "north" : n == Nation.DESERT ? "desert" : "mid")).withStyle(ChatFormatting.AQUA));
    }

    // клетка шаблона в мире: c середина участка, размер шаблона до поворота
    private static BlockPos cell(ServerLevel level, int[] c, int rot, int[] size, int lx, int lz) {
        int w = (rot & 1) == 0 ? size[0] : size[1], d = (rot & 1) == 0 ? size[1] : size[0];
        int x0 = c[0] - w / 2, z0 = c[2] - d / 2;
        int[] at = switch (rot & 3) {
            case 1 -> new int[]{x0 + w - 1 - lz, z0 + lx};
            case 2 -> new int[]{x0 + w - 1 - lx, z0 + d - 1 - lz};
            case 3 -> new int[]{x0 + lz, z0 + d - 1 - lx};
            default -> new int[]{x0 + lx, z0 + lz};
        };
        return new BlockPos(at[0], c[1] + 1, at[1]);
    }

    private static List<Soldier> all(ServerLevel level, Spot s, int[] c) {
        return level.getEntitiesOfClass(Soldier.class, new AABB(c[0] - 48, c[1] - 20, c[2] - 48, c[0] + 48, c[1] + 30, c[2] + 48), e -> e.duty == Soldier.ROAD && e.getPersistentData().getInt(TAG) == s.id + 1);
    }

    // роли: 1 и 2 стражники заставы, 3 хозяин трактира, 4 хозяин двора в посаде
    private static void men(ServerLevel level, Realm realm, Spot s, int[] c) {
        if (!dev.cld.kingdoms.world.Chunks.ready(level, c[0] >> 4, c[2] >> 4)) return;
        Site near = nearest(realm, s.x, s.z);
        Kingdom k = near == null ? null : realm.kingdomOf(near);
        if (k == null || k.gone) return;
        int rot = realm.flags.getOrDefault(key(s.id) + "|r", 0);
        int[] size = Landmark.size(KIND[s.kind]);
        boolean[] have = new boolean[5];
        for (Soldier e : all(level, s, c)) {
            int role = e.getPersistentData().getInt(ROLE);
            if (role >= 1 && role <= 4) have[role] = true;
        }
        int first = s.kind == POST ? 1 : s.kind == INN ? 3 : 4, last = s.kind == POST ? 2 : first;
        for (int role = first; role <= last; role++) {
            if (have[role]) continue;
            // убитые стражники заставы возвращаются не сразу
            String dead = key(s.id) + "|dead";
            if (role < 3 && realm.flags.getOrDefault(dead, -10) + 2 > (int) realm.simDay) continue;
            BlockPos pos = role == 3 ? cell(level, c, rot, size, 8, 12) : role == 4 ? cell(level, c, rot, size, s.kind == MILL || s.kind == WIND ? 5 : s.kind == WMILL ? 3 : 4, 1) : cell(level, c, rot, size, role == 1 ? 8 : 9, role == 1 ? 2 : 0);
            if (role != 3) pos = Squad.free(level, pos);
            else {
                // пол за стойкой: первая клетка с опорой и двумя блоками воздуха
                for (int y = c[1] + 2; y >= c[1] - 2; y--) {
                    BlockPos at = new BlockPos(pos.getX(), y, pos.getZ());
                    if (!level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir() && level.getBlockState(at.above(2)).isAir()) {
                        pos = at.above();
                        break;
                    }
                }
            }
            Soldier e = Squad.spawn(level, pos, k, null, role == 3 ? 1 : 3);
            if (e == null) continue;
            e.duty = Soldier.ROAD;
            e.getPersistentData().putInt(TAG, s.id + 1);
            e.getPersistentData().putInt(ROLE, role);
            e.setOrder(Soldier.STAY);
            e.setPersistenceRequired();
            if (role >= 3) {
                e.garb = Soldier.G_HOST;
                for (EquipmentSlot slot : EquipmentSlot.values()) e.setItemSlot(slot, ItemStack.EMPTY);
                if (role == 4) e.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(s.kind == FARM ? Items.IRON_HOE : s.kind == MILL || s.kind == WMILL || s.kind == WIND ? Items.WHEAT : Items.IRON_AXE));
                e.setCustomName(Component.translatable(role == 3 ? "cld_kingdoms.way.host" : "cld_kingdoms.way.yard." + KIND[s.kind]));
                e.getPersistentData().putInt(YARD, s.kind);
            } else {
                if (role == 2) e.setKind(Soldier.SPEAR);
                e.setCustomName(Component.translatable("cld_kingdoms.way.guard", k.name));
            }
        }
    }

    // паромщик на причале (ответ 115): роль 5, метка номер причала
    private static void ferryman(ServerLevel level, Realm realm, int[] f) {
        if (!dev.cld.kingdoms.world.Chunks.ready(level, f[1] >> 4, f[3] >> 4)) return;
        if (!level.getEntitiesOfClass(Soldier.class, new AABB(f[1] - 32, f[2] - 16, f[3] - 32, f[1] + 32, f[2] + 16, f[3] + 32), e -> e.duty == Soldier.ROAD && e.getPersistentData().getInt(TAG) == f[0]).isEmpty()) return;
        Site near = nearest(realm, f[1], f[3]);
        Kingdom k = near == null ? null : realm.kingdomOf(near);
        if (k == null) return;
        Soldier e = Squad.spawn(level, new BlockPos(f[1], f[2], f[3]), k, null, 1);
        if (e == null) return;
        e.duty = Soldier.ROAD;
        e.garb = Soldier.G_HOST;
        e.getPersistentData().putInt(TAG, f[0]);
        e.getPersistentData().putInt(ROLE, 5);
        e.setOrder(Soldier.STAY);
        e.setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) e.setItemSlot(slot, ItemStack.EMPTY);
        e.setCustomName(Component.translatable("cld_kingdoms.way.ferryman"));
    }

    // переправа за плату: игрок встаёт на причал другого берега
    private static boolean ferry(ServerPlayer p, Soldier e, Realm realm) {
        int id = e.getPersistentData().getInt(TAG);
        int price = Cfg.FERRY_PRICE.get();
        for (int[] f : dev.cld.kingdoms.world.Roads.ferries(realm)) {
            if (f[0] != id) continue;
            if (dev.cld.kingdoms.law.Law.emeralds(p) < price) {
                p.sendSystemMessage(Component.translatable("cld_kingdoms.way.ferry_hi", price).withStyle(ChatFormatting.YELLOW));
                return true;
            }
            ServerLevel level = p.serverLevel();
            level.getChunk(f[4] >> 4, f[5] >> 4);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, f[4], f[5]);
            dev.cld.kingdoms.law.Law.take(p, price);
            p.teleportTo(f[4] + 0.5, y + 1, f[5] + 0.5);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.way.ferry_done").withStyle(ChatFormatting.GREEN));
            return true;
        }
        return false;
    }

    public static void onDeath(ServerLevel level, Soldier e) {
        Realm realm = Realm.get(level.getServer());
        int id = e.getPersistentData().getInt(TAG) - 1;
        if (id < 0) return;
        realm.flags.put(key(id) + "|dead", (int) realm.simDay);
        realm.setDirty();
    }

    // разговор: стражник говорит о дороге, хозяин трактира даёт ночлег за изумруды в руке и слух, если присесть
    public static boolean talk(ServerPlayer p, Soldier e) {
        ServerLevel level = p.serverLevel();
        Realm realm = Realm.get(level.getServer());
        int role = e.getPersistentData().getInt(ROLE);
        Site near = nearest(realm, e.getBlockX(), e.getBlockZ());
        Kingdom k = near == null ? null : realm.kingdomOf(near);
        if (near == null || k == null) return false;
        if (role == 5) return ferry(p, e, realm);
        if (role == 3) {
            boolean coin = p.getMainHandItem().is(Items.EMERALD);
            if (!coin) p.sendSystemMessage(Component.translatable("cld_kingdoms.way.host_hi", Cfg.INN_BED.get()).withStyle(ChatFormatting.YELLOW));
            else p.sendSystemMessage(Component.translatable("cld_kingdoms.way.host_say", Inn.talk(p.isShiftKeyDown() ? "inn_rumor" : "inn_bed", level, realm, p, near, k)).withStyle(ChatFormatting.YELLOW));
            return true;
        }
        if (role == 4) {
            // хозяин двора продаёт своё за изумруд из руки
            int kind = e.getPersistentData().getInt(YARD);
            ItemStack hand = p.getMainHandItem();
            if (!hand.is(Items.EMERALD)) {
                p.sendSystemMessage(Component.translatable("cld_kingdoms.way.yard_hi." + KIND[kind], near.name).withStyle(ChatFormatting.YELLOW));
                return true;
            }
            hand.shrink(1);
            Nation n = k.nation;
            ItemStack[] goods = kind == FARM ? new ItemStack[]{new ItemStack(Items.WHEAT, 8), new ItemStack(n == Nation.DESERT ? Items.BEETROOT : n == Nation.NORTH ? Items.POTATO : Items.CARROT, 6)}
                    : kind == MILL || kind == WMILL || kind == WIND ? new ItemStack[]{new ItemStack(Items.BREAD, 6)}
                    : new ItemStack[]{new ItemStack(n == Nation.DESERT ? Items.ACACIA_PLANKS : n == Nation.NORTH ? Items.SPRUCE_PLANKS : Items.OAK_PLANKS, 24)};
            for (ItemStack g : goods) if (!p.getInventory().add(g)) p.drop(g, false);
            p.sendSystemMessage(Component.translatable("cld_kingdoms.way.yard_deal").withStyle(ChatFormatting.GREEN));
            return true;
        }
        // лагерь разбойников рядом: стража предупреждает
        for (Kingdom o : realm.kingdoms) {
            if (o.gone) continue;
            for (int i = 0; i < Cfg.CAMPS_PER_KINGDOM.get(); i++) {
                int[] at = Camps.pos(realm, o, i);
                if (at.length == 0 || Camps.state(realm, o.id * 8 + i) != Camps.BUILT) continue;
                double far = Math.hypot(at[0] - e.getX(), at[1] - e.getZ());
                if (far > 900) continue;
                p.sendSystemMessage(Component.translatable("cld_kingdoms.way.guard_camp", (int) Math.round(far / 10) * 10, dir(at[0] - e.getX(), at[1] - e.getZ())).withStyle(ChatFormatting.YELLOW));
                return true;
            }
        }
        p.sendSystemMessage(Component.translatable("cld_kingdoms.way.guard_calm", near.name, (int) Math.round(near.dist(e.getX(), e.getZ()) / 10) * 10).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    private static Component dir(double dx, double dz) {
        String d = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? "east" : "west") : (dz > 0 ? "south" : "north");
        return Component.translatable("cld_kingdoms.way.dir." + d);
    }

    // для команды проверки: ближайшее место у дороги и что с ним
    public static String report(ServerLevel level, Realm realm, double x, double z) {
        List<Spot> all = spots(realm);
        int[] count = new int[9];
        Spot best = null, wind = null;
        for (Spot s : all) {
            count[s.kind]++;
            if (s.kind == WIND && (wind == null || Math.hypot(s.x - x, s.z - z) < Math.hypot(wind.x - x, wind.z - z))) wind = s;
            if (best == null || Math.hypot(s.x - x, s.z - z) < Math.hypot(best.x - x, best.z - z)) best = s;
        }
        String head = "wayside: stones " + count[STONE] + ", shrines " + count[SHRINE] + ", posts " + count[POST] + ", inns " + count[INN] + ", farms " + count[FARM] + ", mills " + count[MILL] + ", sawmills " + count[SAW] + ", watermills " + count[WMILL] + ", windmills " + count[WIND];
        if (wind != null) head += " (nearest windmill " + wind.x + " " + wind.z + " state " + state(realm, wind.id) + ")";
        if (best == null) return head;
        int st = state(realm, best.id);
        int[] c = pos(realm, best.id);
        String more = st == BUILT ? " built at " + c[0] + " " + c[1] + " " + c[2] + " rot " + realm.flags.getOrDefault(key(best.id) + "|r", 0) + (best.kind == STONE ? " signs " + signs(level, realm, best, c) : best.kind == SHRINE ? "" : " men " + all(level, best, c).size())
                : st == BAD ? " no place" : " planned";
        return head + "; nearest " + KIND[best.kind] + " id " + best.id + " on road at " + best.x + " " + best.z + more;
    }

    // для проверок: молитва у ближайшего построенного святилища без приседания
    public static String prayNow(ServerLevel level, Realm realm, ServerPlayer p) {
        for (Spot s : spots(realm)) {
            if (s.kind != SHRINE || state(realm, s.id) != BUILT) continue;
            int[] c = pos(realm, s.id);
            if (p.distanceToSqr(c[0] + 0.5, c[1] + 1, c[2] + 0.5) > 64) continue;
            boolean had = p.hasEffect(MobEffects.LUCK);
            pray(level, realm, s, p);
            return "wayside: prayed at " + c[0] + " " + c[1] + " " + c[2] + ", luck before " + had + " after " + p.hasEffect(MobEffects.LUCK);
        }
        return "wayside: no built shrine within 8 blocks";
    }

    // для проверок: следующее место нужного вида, ближайшее к точке
    public static String find(Realm realm, double x, double z, int kind) {
        Spot best = null;
        for (Spot s : spots(realm)) if (s.kind == kind && state(realm, s.id) != BAD && (best == null || Math.hypot(s.x - x, s.z - z) < Math.hypot(best.x - x, best.z - z))) best = s;
        return best == null ? "wayside: none" : "wayside: " + KIND[kind] + " id " + best.id + " on road at " + best.x + " " + best.z + " state " + state(realm, best.id);
    }
}
