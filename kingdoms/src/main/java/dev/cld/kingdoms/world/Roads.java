package dev.cld.kingdoms.world;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.city.CityBuilder;
import dev.cld.kingdoms.city.CityPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Дороги между поселениями. Маршруты лежат в плане мира (Realm.roads), а камень кладётся по чанку,
// когда тот загружен: незагруженный мир дороги не трогают и ничего ради них не грузят.
public final class Roads {
    private Roads() {}

    // чанк и отрезки дорог в нём: по четыре числа x1, z1, x2, z2 и номер дороги
    private static final Map<Long, List<int[]>> INDEX = new HashMap<>();
    private static final ArrayDeque<Long> QUEUE = new ArrayDeque<>();
    private static ServerLevel indexed;

    public static void clear() {
        INDEX.clear();
        QUEUE.clear();
        PATHS.clear();
        SPANS.clear();
        FERRIES = null;
        indexed = null;
    }

    public static void reindex(ServerLevel level, Realm realm) {
        INDEX.clear();
        QUEUE.clear();
        PATHS.clear();
        SPANS.clear();
        indexed = level;
        int half = Cfg.HIGHWAY_WIDTH.get() / 2 + 2;
        for (int r = 0; r < realm.roads.size(); r++) {
            int[] p = realm.roads.get(r);
            int off = 0;
            for (int i = 0; i + 3 < p.length; i += 2) {
                int[] seg = {p[i], p[i + 1], p[i + 2], p[i + 3], r, off};
                off += steps(seg);
                int x0 = (Math.min(seg[0], seg[2]) - half) >> 4, x1 = (Math.max(seg[0], seg[2]) + half) >> 4;
                int z0 = (Math.min(seg[1], seg[3]) - half) >> 4, z1 = (Math.max(seg[1], seg[3]) + half) >> 4;
                for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) INDEX.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> new ArrayList<>()).add(seg);
            }
        }
        // уже загруженные чанки события загрузки не дадут: у игроков рядом смотрим сами
        for (var player : level.players()) {
            ChunkPos c = player.chunkPosition();
            for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) onLoad(level, realm, c.x + dx, c.z + dz);
        }
    }

    public static void onLoad(ServerLevel level, Realm realm, int cx, int cz) {
        if (indexed != level || INDEX.isEmpty()) return;
        long key = ChunkPos.asLong(cx, cz);
        if (INDEX.containsKey(key) && !realm.roadDone.contains(key)) QUEUE.add(key);
    }

    public static void tick(ServerLevel level, Realm realm) {
        if (indexed != level) {
            if (realm.roads.isEmpty()) return;
            reindex(level, realm);
        }
        long start = System.nanoTime();
        int n = QUEUE.size();
        while (n-- > 0 && System.nanoTime() - start < 2_000_000L) {
            long key = QUEUE.poll();
            if (realm.roadDone.contains(key)) continue;
            int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            // чанк уже выгрузился: дорога ляжет, когда он загрузится снова
            if (chunk == null) continue;
            pave(level, realm, cx, cz, INDEX.get(key));
            realm.roadDone.add(key);
            realm.setDirty();
        }
    }

    // есть ли дорога державы ближе r блоков от точки
    public static boolean near(int x, int z, int r) {
        for (int cx = (x - r) >> 4; cx <= (x + r) >> 4; cx++) {
            for (int cz = (z - r) >> 4; cz <= (z + r) >> 4; cz++) {
                List<int[]> segs = INDEX.get(ChunkPos.asLong(cx, cz));
                if (segs == null) continue;
                for (int[] s : segs) if (dist(x, z, s) <= r) return true;
            }
        }
        return false;
    }

    // ближайший отрезок дороги не дальше r блоков: x1, z1, x2, z2 и номер дороги
    // отрезок рядом с точкой на той дороге, чей конец ближе всего к цели
    public static int[] segToward(Realm realm, int x, int z, int r, Site goal) {
        int[] best = null;
        double bd = Double.MAX_VALUE;
        for (int cx = (x - r) >> 4; cx <= (x + r) >> 4; cx++) {
            for (int cz = (z - r) >> 4; cz <= (z + r) >> 4; cz++) {
                List<int[]> segs = INDEX.get(ChunkPos.asLong(cx, cz));
                if (segs == null) continue;
                for (int[] s : segs) {
                    if (dist(x, z, s) > r || s[4] >= realm.roads.size()) continue;
                    int[] poly = realm.roads.get(s[4]);
                    int last = poly.length - 2;
                    double d = Math.min(goal.dist(poly[0], poly[1]), goal.dist(poly[last], poly[last + 1]));
                    if (d < bd) {
                        bd = d;
                        best = s;
                    }
                }
            }
        }
        return best;
    }

    public static int[] segNear(int x, int z, int r) {
        int[] best = null;
        double bd = r + 1;
        for (int cx = (x - r) >> 4; cx <= (x + r) >> 4; cx++) {
            for (int cz = (z - r) >> 4; cz <= (z + r) >> 4; cz++) {
                List<int[]> segs = INDEX.get(ChunkPos.asLong(cx, cz));
                if (segs == null) continue;
                for (int[] s : segs) {
                    double d = dist(x, z, s);
                    if (d < bd) {
                        bd = d;
                        best = s;
                    }
                }
            }
        }
        return best;
    }

    private static double dist(int x, int z, int[] s) {
        double dx = s[2] - s[0], dz = s[3] - s[1];
        double len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : ((x - s[0]) * dx + (z - s[1]) * dz) / len;
        t = Math.max(0, Math.min(1, t));
        return Math.hypot(x - s[0] - dx * t, z - s[1] - dz * t);
    }

    private static void pave(ServerLevel level, Realm realm, int cx, int cz, List<int[]> segs) {
        double half = Cfg.HIGHWAY_WIDTH.get() / 2.0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = (cx << 4) + dx, z = (cz << 4) + dz;
                // у моста полоса шире дороги на блок с каждой стороны: там перила
                int[] hit = null;
                double near = half + 1;
                for (int[] s : segs) {
                    double d = dist(x, z, s);
                    if (d <= near) {
                        hit = s;
                        near = d;
                    }
                }
                if (hit == null) continue;
                // в поселении свои улицы: дорога доходит до его земли и там встречает улицу от ворот
                Site here = realm.at(x, z);
                if (here != null) {
                    CityPlan plan = CityBuilder.planIfReady(here.id);
                    if (plan != null ? plan.kind(x - here.x, z - here.z) != CityPlan.NONE : here.dist(x, z) < here.estLand()) continue;
                }
                Kingdom k = realm.kingdom(realm.roadKingdom.get(hit[4]));
                column(level, realm, p, x, z, k == null ? Nation.MIDLAND : k.nation, hit, near, half);
            }
        }
    }

    private static boolean plant(BlockState st) {
        return st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.canBeReplaced() || st.is(BlockTags.FLOWERS) || st.is(BlockTags.SAPLINGS)
                || st.is(Blocks.BAMBOO) || st.is(Blocks.VINE) || st.is(Blocks.CACTUS) || st.is(Blocks.SUGAR_CANE) || st.is(Blocks.SNOW)
                || st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.BROWN_MUSHROOM_BLOCK);
    }

    private static void column(ServerLevel level, Realm realm, BlockPos.MutableBlockPos p, int x, int z, Nation nation, int[] seg, double lat, double half) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        // над дорогой может висеть небесный остров: землю ищем от рельефа
        int relief = Heights.fast(level, x, z);
        if (relief != Integer.MIN_VALUE && y > relief + 24) y = relief + 24;
        // стволы тоже считаются опорой: спускаемся до настоящей земли или воды
        BlockState top = level.getBlockState(p.set(x, y, z));
        while (y > level.getMinBuildHeight() + 2 && top.getFluidState().isEmpty() && (top.isAir() || plant(top))) {
            y--;
            top = level.getBlockState(p.set(x, y, z));
        }
        boolean edge = lat > half;
        // старый настил вровень с водой (до 0.43.4): под мостом возвращаем воду
        if (top.getFluidState().isEmpty() && Cfg.BRIDGES.get() && level.getFluidState(p.set(x, y - 1, z)).is(net.minecraft.tags.FluidTags.WATER)
                && top.is(nation.plank)) {
            int[] old = span(level, realm, seg[4], seg[5] + at(x, z, seg));
            int n = old == null ? 0 : old[1] - old[0] + 1;
            if (n >= 5 && n <= Cfg.BRIDGE_MAX.get()) {
                level.setBlock(p.set(x, y, z), Blocks.WATER.defaultBlockState(), 34);
                top = Blocks.WATER.defaultBlockState();
            }
        }
        // лёд замёрзшей реки для моста та же вода
        boolean ice = top.is(BlockTags.ICE);
        if (!top.getFluidState().isEmpty() || ice) {
            // лаву не трогаем
            if (!ice && !top.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) return;
            int idx = seg[5] + at(x, z, seg);
            int[] span = Cfg.BRIDGES.get() ? span(level, realm, seg[4], idx) : null;
            int n = span == null ? 0 : span[1] - span[0] + 1;
            if (ice && (n < 5 || n > Cfg.BRIDGE_MAX.get())) {
                // лёд вне моста остаётся дорогой по льду
                if (!edge && n < 5) level.setBlock(p.set(x, y, z), stone(nation, x, z).defaultBlockState(), 34);
                return;
            }
            if (n >= 5 && n <= Cfg.BRIDGE_MAX.get()) {
                bridge(level, p, x, y, z, nation, seg, idx - span[0] + 1, n, edge, lat, half);
                return;
            }
            if (n > Cfg.BRIDGE_MAX.get()) {
                ferry(level, realm, p, x, y, z, nation, seg[4], idx, span, edge, lat);
                return;
            }
            // ручей и вода, которой нет в модели: настил вровень с поверхностью
            if (edge) return;
            level.setBlock(p.set(x, y, z), nation.plank.defaultBlockState(), 34);
        } else {
            if (edge) return;
            // гравий без опоры упал бы: на настиле моста и над пустотой кладём кладку
            Block road = stone(nation, x, z);
            if (road == Blocks.GRAVEL && !level.getBlockState(p.set(x, y - 1, z)).blocksMotion()) road = nation.brick;
            level.setBlock(p.set(x, y, z), road.defaultBlockState(), 34);
        }
        // над дорогой убираем только растительность: скалу не прорубаем
        for (int i = 1; i <= 12; i++) {
            BlockState st = level.getBlockState(p.set(x, y + i, z));
            if (st.isAir()) continue;
            if (!plant(st) || !st.getFluidState().isEmpty()) break;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 34);
        }
    }

    // дорога по блоку: x и z каждой точки пути, считаются один раз
    private static final Map<Integer, int[][]> PATHS = new HashMap<>();
    // переправы: дорога и точка пути, ответ первая и последняя мокрая точка или пусто
    private static final Map<Long, int[]> SPANS = new HashMap<>();
    private static final int[] DRY = new int[0];
    // паромные причалы: номер, x, y, z и x, z другого берега
    private static List<int[]> FERRIES;

    private static int steps(int[] s) { return Math.max(1, (int) Math.round(Math.hypot(s[2] - s[0], s[3] - s[1]))); }

    // номер точки отрезка, ближайшей к столбцу
    private static int at(int x, int z, int[] s) {
        double dx = s[2] - s[0], dz = s[3] - s[1], len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : ((x - s[0]) * dx + (z - s[1]) * dz) / len;
        return (int) Math.round(Math.max(0, Math.min(1, t)) * steps(s));
    }

    private static int[][] path(Realm realm, int r) {
        return PATHS.computeIfAbsent(r, k -> {
            int[] p = realm.roads.get(r);
            int total = 1;
            for (int i = 0; i + 3 < p.length; i += 2) total += steps(new int[]{p[i], p[i + 1], p[i + 2], p[i + 3]});
            int[] xs = new int[total], zs = new int[total];
            int n = 0;
            for (int i = 0; i + 3 < p.length; i += 2) {
                int st = steps(new int[]{p[i], p[i + 1], p[i + 2], p[i + 3]});
                for (int j = 0; j < st; j++) {
                    xs[n] = (int) Math.round(p[i] + (p[i + 2] - p[i]) * (double) j / st);
                    zs[n++] = (int) Math.round(p[i + 1] + (p[i + 3] - p[i + 1]) * (double) j / st);
                }
            }
            xs[n] = p[p.length - 2];
            zs[n] = p[p.length - 1];
            return new int[][]{xs, zs};
        });
    }

    // переправа вокруг точки пути по модели рельефа: первая и последняя мокрая точка, null если точка сухая или мир не tcw
    private static int[] span(ServerLevel level, Realm realm, int r, int idx) {
        long key = (long) r << 32 | idx;
        int[] have = SPANS.get(key);
        if (have != null) return have == DRY ? null : have;
        int[][] p = path(realm, r);
        idx = Math.max(0, Math.min(p[0].length - 1, idx));
        if (Heights.wet(level, p[0][idx], p[1][idx]) != 1) {
            SPANS.put(key, DRY);
            return null;
        }
        int from = idx, to = idx, cap = Cfg.BRIDGE_MAX.get() + 200;
        while (from > 0 && idx - from < cap && Heights.wet(level, p[0][from - 1], p[1][from - 1]) == 1) from--;
        while (to < p[0].length - 1 && to - idx < cap && Heights.wet(level, p[0][to + 1], p[1][to + 1]) == 1) to++;
        int[] out = {from, to};
        for (int i = from; i <= to; i++) SPANS.put((long) r << 32 | i, out);
        return out;
    }

    // Каменный мост по проекту скилла (buildings/town/build.py bridge): настил на два блока выше воды, быки через шесть блоков,
    // под настилом у быков перевёрнутые ступени аркой, по краям перила с фонарями. i номер точки от берега, n длина переправы.
    private static void bridge(ServerLevel level, BlockPos.MutableBlockPos p, int x, int y, int z, Nation nation, int[] seg, int i, int n, boolean edge, double lat, double half) {
        int bank = Math.min(i, n - i + 1);
        int deck = y + Math.min(2, bank);
        boolean pier = i % 6 == 0 && bank >= 3;
        if (edge) {
            // перила стоят на карнизе из кладки
            // карниз вперемешку из кладки, основания и резного камня, как в образце
            int v = Math.floorMod(x * 7 + z * 13, 10);
            Block cap = nation == Nation.DESERT ? Blocks.CHISELED_SANDSTONE : nation.cap;
            level.setBlock(p.set(x, deck, z), (v < 5 ? nation.brick : v < 8 ? nation.base : cap).defaultBlockState(), 34);
            level.setBlock(p.set(x, deck + 1, z), wall(nation).defaultBlockState(), 2);
            if (i % 6 == 3) level.setBlock(p.set(x, deck + 2, z), Blocks.LANTERN.defaultBlockState(), 2);
            if (pier) pillar(level, p, x, deck - 1, y, z, nation);
            return;
        }
        // гравий в настиле упал бы в воду
        Block top = stone(nation, x, z);
        level.setBlock(p.set(x, deck, z), (top == Blocks.GRAVEL ? nation.brick : top).defaultBlockState(), 34);
        if (pier) {
            pillar(level, p, x, deck - 1, y, z, nation);
            return;
        }
        // арка: ступени под настилом смотрят спинкой на ближний бык
        int m = i % 6;
        if ((m == 1 || m == 5) && bank >= 3 && deck - 1 > y) {
            int dx = seg[2] - seg[0], dz = seg[3] - seg[1];
            net.minecraft.core.Direction along = Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.WEST) : (dz >= 0 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.NORTH);
            BlockState st = stair(nation).defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP)
                    .setValue(net.minecraft.world.level.block.StairBlock.FACING, m == 1 ? along.getOpposite() : along);
            level.setBlock(p.set(x, deck - 1, z), st, 2);
        }
    }

    // бык: над водой кладка, в воде основание потемнее
    private static void pillar(ServerLevel level, BlockPos.MutableBlockPos p, int x, int top, int water, int z, Nation nation) {
        for (int yy = top; yy > top - 40 && yy > level.getMinBuildHeight(); yy--) {
            BlockState st = level.getBlockState(p.set(x, yy, z));
            if (!st.getFluidState().isEmpty() || st.isAir() || st.canBeReplaced()) level.setBlock(p, (yy > water ? nation.brick : nation.base).defaultBlockState(), 34);
            else break;
        }
    }

    private static Block wall(Nation nation) {
        return nation == Nation.NORTH ? Blocks.COBBLED_DEEPSLATE_WALL : nation == Nation.DESERT ? Blocks.SANDSTONE_WALL : Blocks.STONE_BRICK_WALL;
    }

    private static Block stair(Nation nation) {
        return nation == Nation.NORTH ? Blocks.DEEPSLATE_BRICK_STAIRS : nation == Nation.DESERT ? Blocks.SANDSTONE_STAIRS : Blocks.STONE_BRICK_STAIRS;
    }

    // Широкая вода: моста нет, у каждого берега причал из досок на пять блоков, между причалами возит паромщик
    private static void ferry(ServerLevel level, Realm realm, BlockPos.MutableBlockPos p, int x, int y, int z, Nation nation, int r, int idx, int[] span, boolean edge, double lat) {
        int i = idx - span[0] + 1, n = span[1] - span[0] + 1, bank = Math.min(i, n - i + 1);
        if (bank > 5) return;
        if (edge) {
            if (bank != 5) return;
            level.setBlock(p.set(x, y, z), nation.log.defaultBlockState(), 34);
            level.setBlock(p.set(x, y + 1, z), nation.log.defaultBlockState(), 34);
            level.setBlock(p.set(x, y + 2, z), Blocks.LANTERN.defaultBlockState(), 2);
            return;
        }
        level.setBlock(p.set(x, y, z), nation.plank.defaultBlockState(), 34);
        if (bank != 3 || lat > 0.71) return;
        // середина причала: запоминаем его и точку причала на другом берегу
        boolean first = i <= 5;
        int[][] path = path(realm, r);
        int other = first ? span[1] - 2 : span[0] + 2;
        String key = "ferry|" + r + "|" + (first ? span[0] : span[1]);
        if (realm.flags.containsKey(key + "|x")) return;
        realm.flags.put(key + "|x", x);
        realm.flags.put(key + "|y", y + 1);
        realm.flags.put(key + "|z", z);
        realm.flags.put(key + "|ox", path[0][other]);
        realm.flags.put(key + "|oz", path[1][other]);
        realm.setDirty();
        FERRIES = null;
    }

    // для проверок: уложить дорогу заново в чанках вокруг точки
    public static int repave(ServerLevel level, Realm realm, int x, int z, int chunks) {
        int n = 0;
        for (int cx = (x >> 4) - chunks; cx <= (x >> 4) + chunks; cx++) for (int cz = (z >> 4) - chunks; cz <= (z >> 4) + chunks; cz++) {
            long key = ChunkPos.asLong(cx, cz);
            if (!INDEX.containsKey(key)) continue;
            realm.roadDone.remove(key);
            QUEUE.add(key);
            n++;
        }
        return n;
    }

    // причалы паромов: номер, x, y, z, x и z другого берега
    public static List<int[]> ferries(Realm realm) {
        if (FERRIES != null) return FERRIES;
        List<int[]> out = new ArrayList<>();
        for (String k : realm.flags.keySet()) {
            if (!k.startsWith("ferry|") || !k.endsWith("|x")) continue;
            String base = k.substring(0, k.length() - 2);
            out.add(new int[]{base.hashCode() & 0x3FFFFFFF | 1 << 30, realm.flags.get(k), realm.flags.getOrDefault(base + "|y", 64), realm.flags.getOrDefault(base + "|z", 0),
                    realm.flags.getOrDefault(base + "|ox", 0), realm.flags.getOrDefault(base + "|oz", 0)});
        }
        FERRIES = out;
        return out;
    }

    // для проверок: ближайшая к точке переправа дороги длиной от min до max блоков, ответ x, z середины и длина
    public static int[] findSpan(ServerLevel level, Realm realm, double x, double z, int min, int max, int reach) {
        int[] best = null;
        double bd = reach;
        for (int r = 0; r < realm.roads.size(); r++) {
            int[][] p = path(realm, r);
            for (int i = 0; i < p[0].length; i += 4) {
                double d = Math.hypot(p[0][i] - x, p[1][i] - z);
                if (d >= bd) continue;
                int[] s = span(level, realm, r, i);
                if (s == null) continue;
                int n = s[1] - s[0] + 1, mid = (s[0] + s[1]) / 2;
                if (n < min || n > max) continue;
                bd = d;
                best = new int[]{p[0][mid], p[1][mid], n, p[0][s[0]], p[1][s[0]]};
            }
        }
        return best;
    }

    private static Block stone(Nation nation, int x, int z) {
        long h = x * 73428767L ^ z * 912931L;
        h ^= h >>> 13;
        int v = (int) Math.floorMod(h * 0x5DEECE66DL >>> 16, 10);
        return switch (nation) {
            case NORTH -> v < 5 ? Blocks.COBBLESTONE : v < 8 ? Blocks.GRAVEL : Blocks.COBBLED_DEEPSLATE;
            case DESERT -> v < 6 ? Blocks.SMOOTH_SANDSTONE : v < 9 ? Blocks.CUT_SANDSTONE : Blocks.SANDSTONE;
            default -> v < 5 ? Blocks.COBBLESTONE : v < 8 ? Blocks.STONE_BRICKS : v < 9 ? Blocks.GRAVEL : Blocks.ANDESITE;
        };
    }
}
