package dev.cld.far.client;

import dev.cld.far.gen.Seen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

// Снимок чанка для пост-режимов: по столбцу земля, её цвет и вода, отдельно то, что висит над землёй.
// Раньше брался только самый верхний блок, и под воздушным шаром или кораблём до земли тянулся столб.
final class SeenCapture {
    // на такую глубину под верхним блоком ищется воздух: глубже считается землёй
    private static final int[] PROBE = { 1, 2, 4, 8, 16, 32, 64, 128, 256 };
    // на таких расстояниях от чанка смотрится высота земли вокруг
    private static final int[] AROUND = { 16, 48, 96, 160 };
    // дно воды ищется на такую глубину: водяные стены tcw бывают выше 48 блоков, и дно на 48 давало дыру под стеной
    private static final int DEEP = 256;

    // только поток игры
    private static final BlockPos.MutableBlockPos TINT = new BlockPos.MutableBlockPos();

    private SeenCapture() {}

    static Seen.Chunk capture(ClientLevel level, LevelChunk chunk, boolean textures) {
        Seen.Chunk out = new Seen.Chunk();
        int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ(), minY = level.getMinBuildHeight();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Biome biome = null;
        boolean any = false;
        long[] hang = null;
        int hn = 0;
        // самая низкая земля в чанке и вокруг: висит только то, что кончается выше неё. Потолок пещеры под ровной
        // землёй ниже, он остаётся землёй, иначе каждая пещера у поверхности считалась бы навесом
        int floor = Integer.MAX_VALUE;
        for (int k = 0; k < 256; k += 5) floor = Math.min(floor, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, k & 15, k >> 4));
        for (int d : AROUND) {
            floor = Math.min(floor, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx + 8 - d, bz + 8) - 1);
            floor = Math.min(floor, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx + 8 + d, bz + 8) - 1);
            floor = Math.min(floor, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx + 8, bz + 8 - d) - 1);
            floor = Math.min(floor, level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx + 8, bz + 8 + d) - 1);
        }
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int k = z << 4 | x;
                out.w[k] = Seen.DRY;
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (top < minY) continue;
                p.set(bx + x, top, bz + z);
                BlockState st = chunk.getBlockState(p);
                if (empty(st)) continue;
                // биом раз на 4 блока: цвет травы и листвы меняется плавно
                if (biome == null || (x & 3) == 0) biome = level.getBiome(p).value();
                // сверху вниз: всё, под чем есть воздух, висит и уходит в куски; первое без воздуха под ним это земля
                boolean ground = true;
                int layers = 0;
                for (int guard = 0; guard < 24; guard++) {
                    int low;
                    if (st.getFluidState().isEmpty()) low = bottom(chunk, p, top, minY, st, floor);
                    else {
                        // пруд на летающем острове: висит, если под его дном воздух. Раньше вода сразу
                        // считалась землёй, и от пруда до земли шёл столб цвета дна (песок, земля)
                        int bed = top;
                        while (bed > minY && top - bed < DEEP && !chunk.getBlockState(p.setY(bed)).getFluidState().isEmpty()) bed--;
                        BlockState b = chunk.getBlockState(p.setY(bed));
                        // под водой сразу воздух: струя падает с острова, висит сама вода
                        if (!b.getFluidState().isEmpty()) low = Integer.MIN_VALUE;
                        else if (empty(b)) low = bed + 1 > floor ? bed + 1 : Integer.MIN_VALUE;
                        else low = bottom(chunk, p, bed, minY, b, floor);
                    }
                    if (low == Integer.MIN_VALUE) break;
                    if (layers < Seen.LAYERS) {
                        if (hang == null) hang = new long[64];
                        else if (hn == hang.length) hang = java.util.Arrays.copyOf(hang, hn * 2);
                        p.setY(top);
                        hang[hn++] = Seen.span(k, top + 1, low, color(level, p, st, biome, textures));
                        layers++;
                    }
                    int next = solidBelow(chunk, p, low - 1, minY);
                    if (next == Integer.MIN_VALUE) {
                        ground = false;
                        break;
                    }
                    top = next;
                    st = chunk.getBlockState(p.setY(top));
                }
                any = true;
                if (!ground) {
                    out.c[k] = Seen.HAVE | Seen.NOGROUND;
                    continue;
                }
                p.setY(top);
                if (st.getFluidState().is(FluidTags.WATER)) {
                    out.w[k] = (short) (top + 1);
                    // вниз до дна
                    int y = top;
                    while (y > minY && top - y < DEEP && !st.getFluidState().isEmpty()) {
                        p.setY(--y);
                        st = chunk.getBlockState(p);
                    }
                    top = y;
                }
                MapColor mc = st.getMapColor(level, p);
                // у травы и снега бока рисуются землёй и камнем, у остального цветом верха
                int flags = mc == MapColor.GRASS || mc == MapColor.SNOW ? Seen.HAVE : Seen.HAVE | Seen.PLAIN;
                out.y[k] = (short) (top + 1);
                out.c[k] = flags | color(level, p, st, biome, textures) & 0xFFFFFF;
            }
        if (hn > 0) out.hang = java.util.Arrays.copyOf(hang, hn);
        return any ? out : null;
    }

    // Пусто: воздух, трава, цветы и прочее, сквозь что проходят.
    private static boolean empty(BlockState st) {
        return !st.blocksMotion() && st.getFluidState().isEmpty();
    }

    // Нижний блок куска, который начинается в top и под которым пусто; MIN_VALUE, под блоком земля.
    // Листва кончается там, где под ней ствол: крона отдельно, ствол отдельно.
    private static int bottom(LevelChunk chunk, BlockPos.MutableBlockPos p, int top, int minY, BlockState st, int floor) {
        if (st.getBlock() instanceof LeavesBlock) {
            int y = top;
            while (y > minY && top - y < 48 && chunk.getBlockState(p.setY(y - 1)).getBlock() instanceof LeavesBlock) y--;
            return y > minY ? y : Integer.MIN_VALUE;
        }
        int prev = 0;
        for (int d : PROBE) {
            if (top - d < minY) return Integer.MIN_VALUE;
            if (empty(chunk.getBlockState(p.setY(top - d)))) {
                int y = top - prev;
                while (!empty(chunk.getBlockState(p.setY(y - 1)))) y--;
                return y > floor ? y : Integer.MIN_VALUE;
            }
            prev = d;
        }
        return Integer.MIN_VALUE;
    }

    // Первый непустой блок от y вниз; MIN_VALUE, до дна мира пусто. Пустые секции пропускаются целиком.
    private static int solidBelow(LevelChunk chunk, BlockPos.MutableBlockPos p, int y, int minY) {
        while (y >= minY) {
            LevelChunkSection sec = chunk.getSection(chunk.getSectionIndex(y));
            if (sec.hasOnlyAir()) {
                y = (y & ~15) - 1;
                continue;
            }
            BlockState st = sec.getBlockState(p.getX() & 15, y & 15, p.getZ() & 15);
            if (!empty(st)) return y;
            y--;
        }
        return Integer.MIN_VALUE;
    }

    private static int color(ClientLevel level, BlockPos p, BlockState st, Biome biome, boolean textures) {
        if (textures) {
            // оттенок биома раз на 4 блока: он меняется плавно, а считать его на каждый блок дорого
            TINT.set((p.getX() & ~3) + 1, p.getY(), (p.getZ() & ~3) + 1);
            return BlockLook.top(st, level, TINT, true);
        }
        MapColor mc = st.getMapColor(level, p);
        if (mc == MapColor.GRASS) return BlockLook.scale(biome.getGrassColor(p.getX(), p.getZ()), 0.78);
        if (st.getBlock() instanceof LeavesBlock && mc == MapColor.PLANT) {
            int leaf = st.is(Blocks.SPRUCE_LEAVES) ? FoliageColor.getEvergreenColor() : st.is(Blocks.BIRCH_LEAVES) ? FoliageColor.getBirchColor() : biome.getFoliageColor();
            return BlockLook.scale(leaf, 0.62);
        }
        return BlockLook.top(st, level, p, false);
    }
}
