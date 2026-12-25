package dev.cld.tcw;

import com.mojang.serialization.Codec;
import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.SeaIsles;
import dev.cld.tcw.gen.SeaLook;
import dev.cld.tcw.gen.Simplex;
import dev.cld.tcw.gen.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// блоки вулканических островов и ледяных гор, ледниковые языки и ледяные шапки холодных гор (до растительности)
public final class SeaFeature extends Feature<NoneFeatureConfiguration> {
    private static final Simplex N = SeaLook.N, CAP = SeaLook.CAP;
    private static final int SEA = Macro.SEA;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), LAVA = Blocks.LAVA.defaultBlockState(),
            MAGMA = Blocks.MAGMA_BLOCK.defaultBlockState(), OBSIDIAN = Blocks.OBSIDIAN.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(),
            DIRT = Blocks.DIRT.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(),
            SNOW = Blocks.SNOW_BLOCK.defaultBlockState(), POWDER = Blocks.POWDER_SNOW.defaultBlockState(), PACKED = Blocks.PACKED_ICE.defaultBlockState(),
            BLUE = Blocks.BLUE_ICE.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState(),
            BASALT = Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

    public SeaFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    static double rnd(long seed, int x, int y, int z) { return Macro.hashD(seed ^ ((long) y * 0x2545F491L), x, z); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        Terrain t = Worlds.terrain(level);
        BlockPos o = ctx.origin();
        long seed = t.seed();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int j = 0; j < 16; j++)
            for (int i = 0; i < 16; i++) {
                int x = o.getX() + i, z = o.getZ() + j;
                Terrain.Column c = Worlds.column(t, x, z);
                SeaIsles.Hit hit = c.sea;
                if (hit.isle == null && Double.isNaN(c.iceTop) && (c.temp > -0.35 || c.height < 200)) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (hit.isle != null) {
                    if (hit.isle.kind == SeaIsles.VOLCANO) volcano(level, t, c, hit, x, z, top, seed, p);
                    else ice(level, t, c, hit, x, z, top, seed, p);
                } else if (!Double.isNaN(c.iceTop)) tongue(level, c, x, z, top, seed, p);
                else cap(level, t, c, x, z, top, seed, p);
            }
        return true;
    }

    // заменяет природные блоки сверху вниз на depth блоков
    private static void paint(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int top, int z, int depth, java.util.function.IntFunction<BlockState> st) {
        for (int y = top; y > top - depth; y--) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty()) continue;
            if (!RockFeature.natural(s) && !s.is(Blocks.GRASS_BLOCK)) continue;
            level.setBlock(p, st.apply(y), 2);
        }
    }

    private static void fill(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int y0, int y1, BlockState s) {
        for (int y = y0; y <= y1; y++) {
            p.set(x, y, z);
            BlockState b = level.getBlockState(p);
            if (b.isAir() || b.is(Blocks.WATER) || b.is(Blocks.SNOW)) level.setBlock(p, s, 2);
        }
    }

    // ---------------- вулканы
    private static BlockState rock(int var, long seed, int x, int y, int z) {
        double n = N.noise(x / 7.0 + y / 9.0, z / 7.0), r = rnd(seed, x, y, z);
        switch (var) {
            case 7 -> { return n > 0.25 ? Blocks.TUFF.defaultBlockState() : n > -0.2 ? (r < 0.5 ? GRAVEL : Blocks.ANDESITE.defaultBlockState()) : Blocks.STONE.defaultBlockState(); }
            case 8 -> { return n > 0.2 ? BASALT : n > -0.25 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState(); }
            default -> {
                if (r < 0.06) return Blocks.GRANITE.defaultBlockState();
                return n > 0.3 ? Blocks.BROWN_TERRACOTTA.defaultBlockState() : n > -0.15 ? Blocks.TERRACOTTA.defaultBlockState()
                        : n > -0.45 ? Blocks.RED_TERRACOTTA.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState();
            }
        }
    }

    private void volcano(WorldGenLevel level, Terrain t, Terrain.Column c, SeaIsles.Hit hit, int x, int z, int top, long seed, BlockPos.MutableBlockPos p) {
        int var = hit.isle.var;
        if (top < SEA - 10) return;
        if (top <= SEA + 2) {
            BlockState b = var == 4 ? null : var == 7 ? GRAVEL : var == 8 ? Blocks.BLACKSTONE.defaultBlockState() : SAND;
            paint(level, p, x, top, z, 4, y -> b != null ? b : rnd(seed, x, y, z) < 0.45 ? Blocks.BLACKSTONE.defaultBlockState()
                    : rnd(seed, x, y + 7, z) < 0.6 ? Blocks.SMOOTH_BASALT.defaultBlockState() : BASALT);
            if (var == 4) columns(level, x, z, top, seed, p);
            if (var == 5) flowEnd(level, t, hit, x, z, top, p);
            return;
        }
        double fl = SeaIsles.craterFluid(hit);
        if (!Double.isNaN(fl) && top < fl) {
            int lv = (int) fl;
            if (var == 6) {
                paint(level, p, x, top, z, 2, y -> rnd(seed, x, y, z) < 0.5 ? CLAY : GRAVEL);
                fill(level, p, x, z, top + 1, lv, WATER);
            } else if (var == 7) {
                paint(level, p, x, top, z, 3, y -> MAGMA);
                fill(level, p, x, z, top + 1, lv - 1, MAGMA);
                fill(level, p, x, z, lv, lv, rnd(seed, x, 0, z) < 0.3 ? LAVA : MAGMA);
            } else {
                paint(level, p, x, top, z, 3, y -> MAGMA);
                fill(level, p, x, z, top + 1, lv, LAVA);
            }
            return;
        }
        if (hit.crater) {
            paint(level, p, x, top, z, 5, y -> var == 6 ? GRASS : var == 7 || var == 8 ? rock(var, seed, x, y, z) : Blocks.BLACKSTONE.defaultBlockState());
            return;
        }
        if (SeaLook.green(hit, x, z)) {
            paint(level, p, x, top, z, 4, y -> y == top ? GRASS : DIRT);
        } else {
            boolean snow = var == 8 && SeaLook.strataSnow(top, x, z);
            paint(level, p, x, top, z, 6, y -> snow && y > top - 2 ? SNOW : rock(var, seed, x, y, z));
        }
        if (SeaLook.onFlow(hit, x, z)) {
            p.set(x, top, z);
            level.setBlock(p, LAVA, 2);
            p.set(x, top - 1, z);
            level.setBlock(p, MAGMA, 2);
        }
    }

    // где поток доходит до моря, застывший обсидиан
    private static void flowEnd(WorldGenLevel level, Terrain t, SeaIsles.Hit hit, int x, int z, int top, BlockPos.MutableBlockPos p) {
        if (!SeaLook.onFlow(hit, x, z)) return;
        for (int y = top; y <= SEA - 1; y++) {
            p.set(x, y, z);
            level.setBlock(p, OBSIDIAN, 2);
        }
    }

    // базальтовые столбы у чёрных пляжей
    private static void columns(WorldGenLevel level, int x, int z, int top, long seed, BlockPos.MutableBlockPos p) {
        int cx = Math.floorDiv(x, 2), cz = Math.floorDiv(z + (Math.floorDiv(x, 2) & 1), 2);
        if (Macro.hashD(seed ^ 0xBA5AL, cx, cz) > 0.45 || top < SEA - 4) return;
        int h = SEA + (int) (8 * Macro.hashD(seed ^ 0xBA5BL, cx, cz)) - 1;
        for (int y = top; y <= h; y++) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (y == top || s.isAir() || s.is(Blocks.WATER)) level.setBlock(p, BASALT, 2);
        }
    }

    // ---------------- ледяные горы
    static BlockState ice(long seed, int x, int y, int z) {
        int fx = Math.floorDiv(x + y / 2, 4), fz = Math.floorDiv(z - y / 3, 4), fy = Math.floorDiv(y, 5);
        return Macro.hashD(seed ^ 0x1CEL ^ fy * 31L, fx, fz) < 0.55 ? BLUE : PACKED;
    }

    private void ice(WorldGenLevel level, Terrain t, Terrain.Column c, SeaIsles.Hit hit, int x, int z, int top, long seed, BlockPos.MutableBlockPos p) {
        if (top < SEA - 6) return;
        for (int y = SEA - 8; y <= top; y++) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty()) continue;
            level.setBlock(p, ice(seed, x, y, z), 2);
        }
        double fl = SeaIsles.craterFluid(hit);
        if (!Double.isNaN(fl) && top < fl) {
            boolean ring = hit.d > hit.cone.cr * 0.72;
            fill(level, p, x, z, top + 1, (int) fl, ring ? POWDER : WATER);
            return;
        }
        double[] tn = t.sea.tunnel(hit.isle, x, z);
        if (tn != null) {
            for (int y = (int) Math.ceil(tn[0]); y <= Math.min(top, (int) Math.floor(tn[1])); y++) {
                p.set(x, y, z);
                level.setBlock(p, AIR, 2);
            }
        }
        // снег на пологих местах
        int sl = 0;
        for (int k = 0; k < 4; k++) {
            Terrain.Column nb = Worlds.column(t, x + (k == 0 ? 1 : k == 1 ? -1 : 0), z + (k == 2 ? 1 : k == 3 ? -1 : 0));
            sl = Math.max(sl, (int) Math.abs(nb.height - c.height));
        }
        if (sl <= 1 && top > SEA + 1 && rnd(seed, x, top, z) < 0.7) {
            p.set(x, top, z);
            if (!level.getBlockState(p).isAir()) level.setBlock(p, SNOW, 2);
        }
    }

    // ледниковый язык: лёд заполняет долину реки до iceTop, сверху снег, местами трещины
    private void tongue(WorldGenLevel level, Terrain.Column c, int x, int z, int top, long seed, BlockPos.MutableBlockPos p) {
        int it = (int) c.iceTop;
        if (it <= top) return;
        boolean crack = Math.abs(N.noise(x / 23.0, z / 23.0)) < 0.045 && CAP.noise(x / 90.0, z / 90.0) > -0.2;
        int end = crack ? Math.max(top, it - 3 - (int) (4 * rnd(seed, x, 1, z))) : it;
        for (int y = top + 1; y <= end; y++) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty() || s.is(Blocks.SNOW)) level.setBlock(p, ice(seed, x, y, z), 2);
        }
        if (!crack && rnd(seed, x, 2, z) < 0.75) {
            p.set(x, end, z);
            level.setBlock(p, SNOW, 2);
        }
    }

    // ледяные шапки на холодных горах выше снеговой линии (гибрид с нашими горами)
    private void cap(WorldGenLevel level, Terrain t, Terrain.Column c, int x, int z, int top, long seed, BlockPos.MutableBlockPos p) {
        if (!SeaLook.cap(t, c, x, z, top)) return;
        double sl = t.snowLine(x, z, c.temp);
        int depth = 3 + (int) (5 * Macro.ss(sl + 15, sl + 90, top));
        paint(level, p, x, top, z, depth, y -> ice(seed, x, y, z));
    }
}
