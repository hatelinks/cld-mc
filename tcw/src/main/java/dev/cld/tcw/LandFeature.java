package dev.cld.tcw;

import com.mojang.serialization.Codec;
import dev.cld.tcw.gen.Lands;
import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.Simplex;
import dev.cld.tcw.gen.Terrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

// блоки провального леса, мостики между столбами и светлый верх каньонов (до растительности)
public final class LandFeature extends Feature<NoneFeatureConfiguration> {
    private static final Simplex N = new Simplex(8181);
    private static final int SEA = Macro.SEA;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(),
            DIRT = Blocks.DIRT.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(), MOSS = Blocks.MOSS_BLOCK.defaultBlockState(),
            CARPET = Blocks.MOSS_CARPET.defaultBlockState(), AZALEA = Blocks.AZALEA.defaultBlockState(), FAZALEA = Blocks.FLOWERING_AZALEA.defaultBlockState(),
            MOSSY = Blocks.MOSSY_COBBLESTONE.defaultBlockState(), ANDESITE = Blocks.ANDESITE.defaultBlockState(),
            WTC = Blocks.WHITE_TERRACOTTA.defaultBlockState(), SANDSTONE = Blocks.SANDSTONE.defaultBlockState(),
            SMOOTH = Blocks.SMOOTH_SANDSTONE.defaultBlockState(), LGTC = Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState();
    private static final Direction[] SIDES = { Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST };

    public LandFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    static double rnd(long seed, int x, int y, int z) { return Macro.hashD(seed ^ ((long) y * 0x2545F491L), x, z); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        Terrain t = Worlds.terrain(level);
        BlockPos o = ctx.origin();
        long seed = t.seed();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        List<double[]> bridges = bridges(t, o);
        for (int j = 0; j < 16; j++)
            for (int i = 0; i < 16; i++) {
                int x = o.getX() + i, z = o.getZ() + j;
                Terrain.Column c = Worlds.column(t, x, z);
                Lands.Hit lh = c.land;
                if (lh.pit == null && lh.kind == Lands.NONE && bridges.isEmpty()) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (lh.pit != null) pit(level, t, lh, x, z, top, seed, p);
                else if (lh.kind == Lands.CANYON) canyon(level, lh.var, x, z, top, p);
                for (double[] b : bridges) bridge(level, b, x, z, seed, p);
            }
        return true;
    }

    private static boolean solid(BlockState s) { return !s.isAir() && s.getFluidState().isEmpty() && !s.is(BlockTags.LEAVES) && !s.is(Blocks.VINE); }

    private static void set(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int y, int z, BlockState s) {
        p.set(x, y, z);
        level.setBlock(p, s, 2);
    }

    // ---------------- провалы
    private static void pit(WorldGenLevel level, Terrain t, Lands.Hit lh, int x, int z, int top, long seed, BlockPos.MutableBlockPos p) {
        Lands.Pit pit = lh.pit;
        double pd = lh.pd;
        int rimTop = (int) Math.floor(lh.rim), lake = lh.lake, v = pit.var;
        if (pd < 1) {
            // озеро или ручей на дне
            if (lake != Integer.MIN_VALUE && top < lake)
                for (int y = top + 1; y <= lake; y++) {
                    p.set(x, y, z);
                    if (level.getBlockState(p).isAir()) level.setBlock(p, WATER, 2);
                }
            // пышный: мох, азалии
            if (v == 7 && lake == Integer.MIN_VALUE && top <= pit.floor + 3) {
                p.set(x, top, z);
                BlockState s = level.getBlockState(p);
                if (s.is(Blocks.GRASS_BLOCK) || s.is(BlockTags.DIRT)) {
                    level.setBlock(p, MOSS, 2);
                    double r = rnd(seed, x, 7, z);
                    p.set(x, top + 1, z);
                    if (level.getBlockState(p).isAir())
                        if (r < 0.25) level.setBlock(p, CARPET, 2);
                        else if (r < 0.29) level.setBlock(p, AZALEA, 2);
                        else if (r < 0.32) level.setBlock(p, FAZALEA, 2);
                }
            }
            // горлышко: края нависают над провалом на 14 блоков вниз
            if (v == 4 && pd > 0.62)
                for (int y = rimTop - 14; y <= rimTop; y++) {
                    if (pd <= 0.62 + 0.38 * (rimTop - y) / 14.0) continue;
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isAir()) continue;
                    level.setBlock(p, y == rimTop ? GRASS : y >= rimTop - 2 ? DIRT : N.noise(x / 5.0 + y / 7.0, z / 5.0) > 0.3 ? MOSSY : STONE, 2);
                }
            // лианы по стенам
            if (pd > 0.8 && rnd(seed, x, 3, z) < 0.55) {
                int len = 6 + (int) (rnd(seed, x, 4, z) * Math.max(4, rimTop - top - 4));
                for (int y = rimTop - 1; y > Math.max(top, rimTop - 1 - len); y--) {
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isAir()) continue;
                    for (Direction d : SIDES) {
                        BlockPos q = p.relative(d);
                        if (solid(level.getBlockState(q))) {
                            level.setBlock(p, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d), true), 2);
                            break;
                        }
                    }
                }
            }
            return;
        }
        // стены: мох на голом камне
        if (pd < 1.12) {
            for (int y = pit.floor; y < top - 1; y++) {
                p.set(x, y, z);
                BlockState s = level.getBlockState(p);
                if (!RockFeature.natural(s)) continue;
                boolean open = false;
                for (Direction d : SIDES) if (level.getBlockState(p.relative(d)).isAir()) { open = true; break; }
                if (open && N.noise(x / 4.0 + y / 6.0, z / 4.0) > (v == 7 ? -0.15 : 0.1)) level.setBlock(p, MOSS, 2);
            }
        }
        // водопады: желоб от края, вода стекает в провал
        for (double a : pit.falls) {
            double ca = Math.cos(a), sa = Math.sin(a), dx = x - pit.x, dz = z - pit.z;
            double along = dx * ca + dz * sa, perp = -dx * sa + dz * ca;
            double re = t.lands.edge(pit, pit.x, pit.z, pit.r, pit.x + ca, pit.z + sa, 0);
            if (Math.abs(perp) > 1.5 || along < re - 2 || along > re + 7) continue;
            p.set(x, top, z);
            if (!level.getBlockState(p).getFluidState().isEmpty()) continue;
            level.setBlock(p, WATER, 2);
            level.scheduleTick(p, Fluids.WATER, 0);
        }
    }

    // ---------------- мостики между столбами (вариант 4)
    private static List<double[]> bridges(Terrain t, BlockPos o) {
        List<double[]> out = new ArrayList<>();
        int i0 = Math.floorDiv(o.getX() - 60, Lands.PCELL), i1 = Math.floorDiv(o.getX() + 76, Lands.PCELL);
        int j0 = Math.floorDiv(o.getZ() - 60, Lands.PCELL), j1 = Math.floorDiv(o.getZ() + 76, Lands.PCELL);
        for (int i = i0; i <= i1; i++)
            for (int j = j0; j <= j1; j++) {
                double[] a = t.lands.pillarAt(i, j);
                if (a == null || (int) a[4] != 4) continue;
                for (int k = 0; k < 2; k++) {
                    double[] b = t.lands.pillarAt(i + (k == 0 ? 1 : 0), j + (k == 1 ? 1 : 0));
                    if (b == null || (int) b[4] != 4) continue;
                    double d = Math.hypot(a[0] - b[0], a[1] - b[1]);
                    if (d > 46 || d < a[2] + b[2] + 4) continue;
                    if (Macro.hashD(t.seed() ^ 0xB71DL, i * 2 + k, j) > 0.6) continue;
                    double ta = Worlds.column(t, (int) a[0], (int) a[1]).height, tb = Worlds.column(t, (int) b[0], (int) b[1]).height;
                    double y = Math.min(ta, tb) - 8 - 10 * Macro.hashD(t.seed() ^ 0xB72DL, i * 2 + k, j);
                    out.add(new double[] { a[0], a[1], b[0], b[1], y });
                }
            }
        return out;
    }

    private static void bridge(WorldGenLevel level, double[] b, int x, int z, long seed, BlockPos.MutableBlockPos p) {
        double ex = b[2] - b[0], ez = b[3] - b[1], l2 = ex * ex + ez * ez;
        double tt = Math.max(0, Math.min(1, ((x - b[0]) * ex + (z - b[1]) * ez) / l2));
        double d = Math.hypot(b[0] + ex * tt - x, b[1] + ez * tt - z);
        double w = 2.2 + 0.6 * N.noise(x / 5.0, z / 5.0);
        if (d > w) return;
        // арка: в середине выше, снизу тоньше к краям
        int y = (int) Math.floor(b[4] + 3 * Math.sin(Math.PI * tt));
        int th = 2 + (int) (2 * (1 - d / w));
        for (int k = 0; k <= th; k++) {
            p.set(x, y - k, z);
            if (!level.getBlockState(p).isAir()) continue;
            level.setBlock(p, k == 0 ? GRASS : k == 1 ? DIRT : rnd(seed, x, y - k, z) < 0.3 ? ANDESITE : rnd(seed, x, y - k + 1, z) < 0.3 ? MOSSY : STONE, 2);
        }
    }

    // ---------------- каньоны
    private static boolean rocky(BlockState s) {
        return s.is(BlockTags.TERRACOTTA) || s.is(Blocks.RED_SAND) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.COARSE_DIRT);
    }

    private static void canyon(WorldGenLevel level, int v, int x, int z, int top, BlockPos.MutableBlockPos p) {
        if (top < SEA + 10) return;
        if (v == 8) {
            // светлый верх: белые и песчаные слои
            int ly = SEA + 55 + (int) (8 * dev.cld.tcw.gen.SeaLook.N.noise(x / 200.0, z / 200.0));
            for (int y = top; y >= Math.max(ly, top - 60); y--) {
                p.set(x, y, z);
                BlockState s = level.getBlockState(p);
                if (!rocky(s)) continue;
                BlockState nb = s.is(Blocks.RED_SAND) ? SAND : switch (Math.floorMod(y / 3, 4)) { case 0 -> WTC; case 1 -> SANDSTONE; case 2 -> LGTC; default -> SMOOTH; };
                level.setBlock(p, nb, 2);
            }
        } else if (v == 0) {
            // как в видео: трава на ровных верхах
            int hmax = top, hmin = top;
            for (Direction d : SIDES) {
                int hh = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x + d.getStepX(), z + d.getStepZ()) - 1;
                hmax = Math.max(hmax, hh); hmin = Math.min(hmin, hh);
            }
            if (hmax - hmin > 1 || N.noise(x / 14.0, z / 14.0) < -0.05) return;
            p.set(x, top, z);
            if (!rocky(level.getBlockState(p))) return;
            level.setBlock(p, GRASS, 2);
            p.set(x, top - 1, z);
            if (rocky(level.getBlockState(p))) level.setBlock(p, DIRT, 2);
        }
    }
}
