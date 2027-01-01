package dev.cld.kingdoms.quest;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.KingdomsMod;
import dev.cld.kingdoms.Words;
import dev.cld.kingdoms.city.Landmark;
import dev.cld.kingdoms.city.Stamp;
import dev.cld.kingdoms.squad.Soldier;
import dev.cld.kingdoms.squad.Squad;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Realm;
import dev.cld.kingdoms.world.Site;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

// лагеря разбойников у земель держав (ответы 38 и 92 анкеты механик): выбить или возглавить
public final class Camps {
    public static final int PLAN = 0, BUILT = 1, CLEARED = 2, LED = 3, BAD = 4;
    private static final int W = 21, D = 21;
    private static final String TAG = "cld_kcamp", CHIEF = "cld_kchief";
    private static final Map<Integer, int[]> SPOTS = new HashMap<>();

    private Camps() {}

    public static void clear() { SPOTS.clear(); }

    private static int id(Kingdom k, int i) { return k.id * 8 + i; }

    private static String key(int id) { return "camp|" + id; }

    private static String lead(java.util.UUID p, int id) { return p + ":camp|" + id; }

    public static int state(Realm realm, int id) { return realm.flags.getOrDefault(key(id), PLAN); }

    // место лагеря считается по сиду державы: в стороне от столицы, не на земле поселений
    public static int[] spot(Realm realm, Kingdom k, int i) {
        return SPOTS.computeIfAbsent(id(k, i), n -> {
            Site cap = realm.site(k.capital);
            if (cap == null) return new int[0];
            Random rnd = new Random(k.seed * 131 + i * 7919L);
            for (int t = 0; t < 24; t++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                int dist = Cfg.CAMP_MIN.get() + rnd.nextInt(Math.max(1, Cfg.CAMP_MAX.get() - Cfg.CAMP_MIN.get()));
                int x = cap.x + (int) Math.round(Math.cos(a) * dist), z = cap.z + (int) Math.round(Math.sin(a) * dist);
                boolean ok = realm.monumentAt(x, z, 80) == null;
                for (Site s : realm.sites) if (s.dist(x, z) < s.land() + 140) ok = false;
                if (ok) return new int[]{x, z};
            }
            return new int[0];
        });
    }

    // где лагерь стоит на самом деле: при постройке его сдвигают на ровное сухое место рядом
    public static int[] pos(Realm realm, Kingdom k, int i) {
        int[] at = spot(realm, k, i);
        String key = key(id(k, i));
        if (at.length == 0 || !realm.flags.containsKey(key + "|x")) return at;
        return new int[]{realm.flags.get(key + "|x"), realm.flags.get(key + "|z")};
    }

    public static void tick(MinecraftServer server, Realm realm) {
        if (!Cfg.CAMPS.get() || server.getTickCount() % 100 != 7) return;
        ServerLevel level = server.overworld();
        int day = (int) (level.getDayTime() / 24000L);
        for (Kingdom k : realm.kingdoms) {
            for (int i = 0; i < Cfg.CAMPS_PER_KINGDOM.get(); i++) {
                int[] at = pos(realm, k, i);
                if (at.length == 0) continue;
                int id = id(k, i), st = state(realm, id);
                if (st == BAD) continue;
                // выбитый лагерь через время занимает новая шайка
                if (st == CLEARED && day - realm.flags.getOrDefault(key(id) + "|day", day) >= Cfg.CAMP_RESPAWN.get()) {
                    realm.flags.put(key(id), BUILT);
                    realm.setDirty();
                    st = BUILT;
                }
                for (ServerPlayer p : level.players()) {
                    if (p.isSpectator()) continue;
                    double d2 = p.distanceToSqr(at[0] + 0.5, p.getY(), at[1] + 0.5);
                    if (d2 > 96 * 96 || !dev.cld.kingdoms.world.Chunks.ready(level, at[0] >> 4, at[1] >> 4)) continue;
                    if (st == PLAN) st = build(level, realm, k, id, at, p);
                    if (st == BUILT && d2 < 56 * 56) gang(level, k, id, at, p);
                    if (st == LED && d2 < 24 * 24 && realm.flags.getOrDefault(lead(p.getUUID(), id), 0) > 0) share(level, realm, k, id, at, p, day);
                    break;
                }
            }
        }
    }

    // годится ли площадка: чанки загружены, сухо с запасом вокруг, перепад земли не больше spread
    private static int fit(ServerLevel level, int cx, int cz, int spread) { return fit(level, cx, cz, spread, W, D); }

    private static int fit(ServerLevel level, int cx, int cz, int spread, int W, int D) { return fit(level, cx, cz, spread, W, D, 10); }

    // ring: на сколько блоков вокруг участка не должно быть чужой кладки и дороги
    // почему место не подошло: чанк, дорога, перепад, вода, кладка, чужая земля
    private static final int[] WHY = new int[6];
    private static net.minecraft.world.level.block.Block ODD;

    private static int no(int why) {
        WHY[why]++;
        return Integer.MIN_VALUE;
    }

    private static int fit(ServerLevel level, int cx, int cz, int spread, int W, int D, int ring) {
        int x0 = cx - W / 2, z0 = cz - D / 2, pad = 5;
        for (int x = (x0 - pad) >> 4; x <= (x0 + W + pad) >> 4; x++) for (int z = (z0 - pad) >> 4; z <= (z0 + D + pad) >> 4; z++) if (!dev.cld.kingdoms.world.Chunks.ready(level, x, z)) return no(0);
        // на дороге державы не строим
        if (dev.cld.kingdoms.world.Roads.near(cx, cz, Math.max(W, D) / 2 + (ring < 10 ? 4 : 6))) return no(1);
        // быстрый отсев по углам, чтобы не мерить каждый склон целиком
        int q = Stamp.ground(level, cx, cz);
        for (int[] c : new int[][]{{x0, z0}, {x0 + W - 1, z0}, {x0, z0 + D - 1}, {x0 + W - 1, z0 + D - 1}}) if (Math.abs(Stamp.ground(level, c[0], c[1]) - q) > spread) return no(2);
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int x = x0 - pad; x < x0 + W + pad; x += 3) {
            for (int z = z0 - pad; z < z0 + D + pad; z += 3) {
                int y = Stamp.ground(level, x, z);
                // ручей или берег рядом с частоколом тоже не годится
                if (!level.getFluidState(new BlockPos(x, y, z)).isEmpty() || !level.getFluidState(new BlockPos(x, y + 1, z)).isEmpty() || !level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) return no(3);
                // лёд это замёрзшая вода: лагерь на море не ставим
                if (level.getBlockState(new BlockPos(x, y, z)).is(net.minecraft.tags.BlockTags.ICE) || level.getBlockState(new BlockPos(x, y - 1, z)).is(net.minecraft.tags.BlockTags.ICE)) return no(3);
                if (x < x0 || z < z0 || x >= x0 + W || z >= z0 + D) continue;
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
            }
        }
        if (hi - lo > spread) return no(2);
        // чужая постройка, лагерь или дорога рядом: ищем другое место
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0 - ring; x < x0 + W + ring; x += 2) {
            for (int z = z0 - ring; z < z0 + D + ring; z += 2) {
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (!wild(level.getBlockState(m.set(x, y, z)))) { ODD = level.getBlockState(m).getBlock(); return no(4); }
            }
        }
        return (lo + hi + 1) / 2;
    }

    // блок дикой земли или дерева, не кладка и не дорожка
    private static boolean wild(BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.tags.BlockTags.SAND) || s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
            || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.SNOW) || s.is(net.minecraft.tags.BlockTags.ICE)
            || s.is(net.minecraft.tags.BlockTags.TERRACOTTA) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.CALCITE) || s.is(Blocks.SANDSTONE)
            || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.OBSIDIAN)
            || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MAGMA_BLOCK);
    }

    // Ровное сухое место у точки и шаблон на нём, для чужих лагерей (осадный). Ответ: x, y, z середины, пустой массив если чанки ещё не загружены, null если места нет.
    public static int[] place(ServerLevel level, Realm realm, int ax, int az, String kind, dev.cld.kingdoms.world.Nation nation, int w, int d) {
        return place(level, realm, ax, az, kind, nation, w, d, null);
    }

    // avoid: x, z и радиус места, куда ставить нельзя (чужой лагерь рядом)
    public static int[] place(ServerLevel level, Realm realm, int ax, int az, String kind, dev.cld.kingdoms.world.Nation nation, int w, int d, int[] avoid) {
        return place(level, realm, ax, az, kind, nation, w, d, avoid, 0, 64);
    }

    // rot поворот шаблона (w и d уже после поворота), reach как далеко от точки искать место
    public static int[] place(ServerLevel level, Realm realm, int ax, int az, String kind, dev.cld.kingdoms.world.Nation nation, int w, int d, int[] avoid, int rot, int reach) {
        int gy = Integer.MIN_VALUE, bx = ax, bz = az;
        boolean loaded = true;
        java.util.Arrays.fill(WHY, 0);
        search:
        for (int spread = 2; spread <= 5; spread += 3) for (int r = 0; r <= reach; r += reach < 64 ? 4 : 8) {
            for (int dx = -r; dx <= r; dx += reach < 64 ? 4 : 8) {
                for (int dz = -r; dz <= r; dz += reach < 64 ? 4 : 8) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    if (!dev.cld.kingdoms.world.Chunks.ready(level, (ax + dx) >> 4, (az + dz) >> 4)) {
                        loaded = false;
                        continue;
                    }
                    if (realm.at(ax + dx, az + dz) != null) {
                        WHY[5]++;
                        continue;
                    }
                    if (avoid != null && Math.max(Math.abs(ax + dx - avoid[0]), Math.abs(az + dz - avoid[1])) < avoid[2]) continue;
                    gy = fit(level, ax + dx, az + dz, spread, w, d, reach < 64 ? 2 : 10);
                    if (gy != Integer.MIN_VALUE) {
                        bx = ax + dx;
                        bz = az + dz;
                        break search;
                    }
                }
            }
        }
        if (gy == Integer.MIN_VALUE) {
            if (loaded) dev.cld.kingdoms.KingdomsMod.LOG.info("Места для {} у {} {} нет: чанк {}, дорога {}, перепад {}, вода {}, кладка {} ({}), чужая земля {}", kind, ax, az, WHY[0], WHY[1], WHY[2], WHY[3], WHY[4], ODD, WHY[5]);
            return loaded ? null : new int[0];
        }
        int x0 = bx - w / 2, z0 = bz - d / 2;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        // деревья сводим на 9 блоков вокруг: ближе они упираются в шатры, а срезанная крона висит кусками
        for (int x = x0 - 9; x < x0 + w + 9; x++) {
            for (int z = z0 - 9; z < z0 + d + 9; z++) {
                boolean in = x >= x0 && x < x0 + w && z >= z0 && z < z0 + d;
                for (int y = in ? gy + 1 : gy - 6; y < gy + 36; y++) {
                    BlockState s = level.getBlockState(m.set(x, y, z));
                    if (s.isAir()) continue;
                    if (in || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES)) level.setBlock(m, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
        }
        // соседние кроны без ствола осыпаются ещё пару минут: саженцы и палки у лагеря не нужны
        dev.cld.kingdoms.city.Litter.spot(level, bx, bz, Math.max(w, d) / 2 + 20, 3600);
        if (!Landmark.put(level, nation, kind, x0, gy, z0, w, d, rot, x0, x0 + w - 1)) return null;
        // в снегах пятно травы у шатров не оставляем
        Stamp.blend(level, x0, z0, x0 + w - 1, z0 + d - 1, 4, true);
        return new int[]{bx, gy, bz};
    }

    private static int build(ServerLevel level, Realm realm, Kingdom k, int id, int[] at, ServerPlayer p) {
        // ищем ровное сухое место по кругам от расчётной точки
        int gy = Integer.MIN_VALUE, bx = at[0], bz = at[1];
        boolean loaded = true;
        // сначала ищем совсем ровное место, потом согласны на пологий склон
        search:
        for (int spread = 2; spread <= 5; spread += 3) for (int r = 0; r <= 96; r += 8) {
            for (int dx = -r; dx <= r; dx += 8) {
                for (int dz = -r; dz <= r; dz += 8) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    if (!dev.cld.kingdoms.world.Chunks.ready(level, (at[0] + dx) >> 4, (at[1] + dz) >> 4)) {
                        loaded = false;
                        continue;
                    }
                    if (realm.at(at[0] + dx, at[1] + dz) != null) continue;
                    gy = fit(level, at[0] + dx, at[1] + dz, spread);
                    if (gy != Integer.MIN_VALUE) {
                        bx = at[0] + dx;
                        bz = at[1] + dz;
                        break search;
                    }
                }
            }
        }
        if (gy == Integer.MIN_VALUE) {
            // пока не все чанки вокруг загружены, ждём; иначе место не годится: вода или склоны
            if (!loaded) return PLAN;
            realm.flags.put(key(id), BAD);
            realm.setDirty();
            return BAD;
        }
        at[0] = bx;
        at[1] = bz;
        realm.flags.put(key(id) + "|x", bx);
        realm.flags.put(key(id) + "|z", bz);
        int x0 = at[0] - W / 2, z0 = at[1] - D / 2;
        // деревья и кусты на участке убираем, склон над площадкой срезаем
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + W; x++) {
            for (int z = z0; z < z0 + D; z++) {
                for (int y = gy + 1; y < gy + 28; y++) {
                    BlockState s = level.getBlockState(m.set(x, y, z));
                    if (!s.isAir()) level.setBlock(m, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
        }
        // деревья вплотную к частоколу снаружи тоже сводим
        for (int x = x0 - 4; x < x0 + W + 4; x++) {
            for (int z = z0 - 4; z < z0 + D + 4; z++) {
                if (x >= x0 && x < x0 + W && z >= z0 && z < z0 + D) continue;
                for (int y = gy - 6; y < gy + 28; y++) {
                    BlockState s = level.getBlockState(m.set(x, y, z));
                    if (s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES)) level.setBlock(m, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
        }
        dev.cld.kingdoms.city.Litter.spot(level, at[0], at[1], Math.max(W, D) / 2 + 16, 3600);
        if (!Landmark.put(level, k.nation, "camp", x0, gy, z0, W, D, 0, x0, x0 + W - 1)) {
            KingdomsMod.LOG.error("Лагерь разбойников: шаблон camp не найден");
            realm.flags.put(key(id), BAD);
            return BAD;
        }
        realm.flags.put(key(id), BUILT);
        realm.flags.put(key(id) + "|y", gy);
        realm.setDirty();
        KingdomsMod.LOG.info("Лагерь разбойников {} поставлен у {} {} {}", id, at[0], gy, at[1]);
        p.sendSystemMessage(Component.translatable("cld_kingdoms.camp.near").withStyle(ChatFormatting.RED));
        return BUILT;
    }

    // шайка у костра: атаман и люди, если никого живого нет
    private static void gang(ServerLevel level, Kingdom k, int id, int[] at, ServerPlayer p) {
        var box = new net.minecraft.world.phys.AABB(at[0] - 40, -64, at[1] - 40, at[0] + 40, 640, at[1] + 40);
        var old = level.getEntitiesOfClass(Mob.class, box, e -> e.getPersistentData().getInt(TAG) == id + 1);
        for (Mob e : old) if (e.getPersistentData().getBoolean(CHIEF)) return;
        // от прошлой шайки остались люди без атамана: новая приходит целиком
        for (Mob e : old) e.discard();
        Realm realm = Realm.get(level.getServer());
        int gy = realm.flags.getOrDefault(key(id) + "|y", Stamp.ground(level, at[0], at[1]));
        Random rnd = new Random(id * 31L + level.getDayTime() / 24000L);
        for (int i = 0; i < 1 + Cfg.CAMP_GANG.get(); i++) {
            BlockPos pos = new BlockPos(at[0] - 3 + rnd.nextInt(7), gy + 1, at[1] - 4 + rnd.nextInt(4));
            Mob mob = dev.cld.kingdoms.squad.Squad.outlaw(level, pos, k == null ? dev.cld.kingdoms.squad.Squad.nationAt(level, at[0], at[1]) : k.nation, i == 0, false, i);
            if (mob == null) continue;
            mob.setPersistenceRequired();
            mob.getPersistentData().putInt(TAG, id + 1);
            // шайка держится у костра, а не бродит по округе
            mob.restrictTo(new BlockPos(at[0], gy + 1, at[1]), 8);
            if (i == 0) {
                mob.getPersistentData().putBoolean(CHIEF, true);
                mob.setCustomName(Component.translatable("cld_kingdoms.camp.chief"));
                var hp = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                if (hp != null) hp.setBaseValue(hp.getBaseValue() * 2);
                mob.setHealth(mob.getMaxHealth());
            }
        }
    }

    // атаман убит: лагерь выбит, а человек с дурной славой может встать во главе шайки
    public static boolean onDeath(LivingDeathEvent e) {
        var data = e.getEntity().getPersistentData();
        if (!data.contains(TAG) || !(e.getEntity().level() instanceof ServerLevel level)) return false;
        if (!data.getBoolean(CHIEF) || !(e.getSource().getEntity() instanceof ServerPlayer p)) return true;
        int id = data.getInt(TAG) - 1;
        Realm realm = Realm.get(level.getServer());
        Kingdom k = realm.kingdom(id / 8);
        if (k == null) return true;
        int day = (int) (level.getDayTime() / 24000L);
        realm.flags.put(key(id) + "|day", day);
        if (realm.honor(p.getUUID()) <= Cfg.CAMP_LEAD_HONOR.get()) {
            realm.flags.put(key(id), LED);
            realm.flags.put(lead(p.getUUID(), id), 1);
            // первая доля на другой день, а не в миг победы
            realm.flags.put(lead(p.getUUID(), id) + "|day", day);
            // остальные признают нового атамана и расходятся по палаткам
            for (Mob m : level.getEntitiesOfClass(Mob.class, e.getEntity().getBoundingBox().inflate(48), o -> o.getPersistentData().getInt(TAG) == id + 1)) if (m != e.getEntity()) m.discard();
            p.sendSystemMessage(Component.translatable("cld_kingdoms.camp.led").withStyle(ChatFormatting.GOLD));
        } else {
            realm.flags.put(key(id), CLEARED);
            int rep = Cfg.CAMP_REP.get();
            for (Site s : realm.sites) if (s.kingdom == k.id && s.dist(e.getEntity().getX(), e.getEntity().getZ()) < 2000) realm.addRep(p.getUUID(), s.id, rep);
            realm.addHonor(p.getUUID(), 3);
            // добыча сразу в руки: на земле ничего не оставляем
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, 12 + level.random.nextInt(13)));
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.IRON_INGOT, 4 + level.random.nextInt(6)));
            p.sendSystemMessage(Component.translatable("cld_kingdoms.camp.cleared", k.name, rep).withStyle(ChatFormatting.GREEN));
        }
        realm.setDirty();
        Quests.sync(p);
        return true;
    }

    // атаману раз в день доля с дороги, раз в неделю люди в шайку
    private static void share(ServerLevel level, Realm realm, Kingdom k, int id, int[] at, ServerPlayer p, int day) {
        String got = lead(p.getUUID(), id) + "|day", men = lead(p.getUUID(), id) + "|men";
        if (realm.flags.getOrDefault(got, -1) == day) return;
        int days = Math.max(1, Math.min(7, day - realm.flags.getOrDefault(got, day - 1)));
        realm.flags.put(got, day);
        int pay = days * Cfg.CAMP_INCOME.get();
        for (int left = pay; left > 0; left -= 64) p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, Math.min(64, left)));
        realm.addHonor(p.getUUID(), -1);
        MutableComponent msg = Component.translatable("cld_kingdoms.camp.share", Words.emeralds(pay));
        if (Cfg.SQUADS.get() && day - realm.flags.getOrDefault(men, -100) >= 7) {
            realm.flags.put(men, day);
            int made = 0;
            for (int i = 0; i < Cfg.CAMP_GANG.get(); i++) {
                Soldier s = Squad.spawn(level, Squad.free(level, p.blockPosition()), k, p.getUUID(), 2);
                if (s == null) continue;
                s.merc = true;
                s.setCustomName(Component.translatable("cld_kingdoms.camp.man"));
                realm.flags.merge(Squad.key(p.getUUID()), 1, Integer::sum);
                made++;
            }
            if (made > 0) msg.append(" ").append(Component.translatable("cld_kingdoms.camp.men", made));
        }
        realm.setDirty();
        p.sendSystemMessage(msg.withStyle(ChatFormatting.YELLOW));
        Quests.sync(p);
    }

    // слух о ближайшем лагере для разговора о вестях
    public static MutableComponent rumor(Realm realm, Site site) {
        if (!Cfg.CAMPS.get()) return null;
        Kingdom k = realm.kingdomOf(site);
        if (k == null) return null;
        int[] best = null;
        for (int i = 0; i < Cfg.CAMPS_PER_KINGDOM.get(); i++) {
            int[] at = pos(realm, k, i);
            int st = state(realm, id(k, i));
            if (at.length == 0 || st == BAD || st == CLEARED || st == LED) continue;
            if (best == null || site.dist(at[0], at[1]) < site.dist(best[0], best[1])) best = at;
        }
        return best == null ? null : Component.translatable("cld_kingdoms.camp.rumor", best[0], best[1]);
    }

    // для проверок: список лагерей
    public static MutableComponent list(Realm realm) {
        MutableComponent out = Component.literal("");
        for (Kingdom k : realm.kingdoms) {
            for (int i = 0; i < Cfg.CAMPS_PER_KINGDOM.get(); i++) {
                int[] at = pos(realm, k, i);
                if (at.length > 0) out.append(k.name + " " + at[0] + " " + at[1] + " state " + state(realm, id(k, i)) + "\n");
            }
        }
        return out;
    }
}
