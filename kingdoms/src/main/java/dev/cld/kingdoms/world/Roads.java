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
        indexed = null;
    }

    public static void reindex(ServerLevel level, Realm realm) {
        INDEX.clear();
        QUEUE.clear();
        indexed = level;
        int half = Cfg.HIGHWAY_WIDTH.get() / 2 + 2;
        for (int r = 0; r < realm.roads.size(); r++) {
            int[] p = realm.roads.get(r);
            for (int i = 0; i + 3 < p.length; i += 2) {
                int[] seg = {p[i], p[i + 1], p[i + 2], p[i + 3], r};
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
                int[] hit = null;
                for (int[] s : segs) {
                    if (dist(x, z, s) <= half) {
                        hit = s;
                        break;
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
                column(level, p, x, z, k == null ? Nation.MIDLAND : k.nation);
            }
        }
    }

    private static boolean plant(BlockState st) {
        return st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.canBeReplaced() || st.is(BlockTags.FLOWERS) || st.is(BlockTags.SAPLINGS)
                || st.is(Blocks.BAMBOO) || st.is(Blocks.VINE) || st.is(Blocks.CACTUS) || st.is(Blocks.SUGAR_CANE) || st.is(Blocks.SNOW)
                || st.is(Blocks.MUSHROOM_STEM) || st.is(Blocks.RED_MUSHROOM_BLOCK) || st.is(Blocks.BROWN_MUSHROOM_BLOCK);
    }

    private static void column(ServerLevel level, BlockPos.MutableBlockPos p, int x, int z, Nation nation) {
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
        if (!top.getFluidState().isEmpty()) {
            // лаву не трогаем, через воду кладём настил вровень с поверхностью
            if (!top.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) return;
            level.setBlock(p.set(x, y, z), nation.plank.defaultBlockState(), 34);
        } else {
            level.setBlock(p.set(x, y, z), stone(nation, x, z).defaultBlockState(), 34);
        }
        // над дорогой убираем только растительность: скалу не прорубаем
        for (int i = 1; i <= 12; i++) {
            BlockState st = level.getBlockState(p.set(x, y + i, z));
            if (st.isAir()) continue;
            if (!plant(st) || !st.getFluidState().isEmpty()) break;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 34);
        }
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
