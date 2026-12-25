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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

// Снимок верха чанка для пост-режимов: по столбцу верхний блок, его цвет и вода. Около 0.1 мс на чанк.
final class SeenCapture {
    private SeenCapture() {}

    static Seen.Chunk capture(ClientLevel level, LevelChunk chunk) {
        Seen.Chunk out = new Seen.Chunk();
        int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ(), minY = level.getMinBuildHeight();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Biome biome = null;
        boolean any = false;
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int k = z << 4 | x;
                out.w[k] = Seen.DRY;
                int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (top < minY) continue;
                p.set(bx + x, top, bz + z);
                BlockState st = chunk.getBlockState(p);
                if (st.isAir()) continue;
                // биом раз на 4 блока: цвет травы и листвы меняется плавно
                if (biome == null || (x & 3) == 0) biome = level.getBiome(p).value();
                if (st.getFluidState().is(FluidTags.WATER)) {
                    out.w[k] = (short) (top + 1);
                    // вниз до дна, глубже 48 блоков дно не различить
                    int y = top;
                    while (y > minY && top - y < 48 && !st.getFluidState().isEmpty()) {
                        p.setY(--y);
                        st = chunk.getBlockState(p);
                    }
                    top = y;
                }
                MapColor mc = st.getMapColor(level, p);
                int rgb, flags = Seen.HAVE | Seen.PLAIN;
                if (mc == MapColor.GRASS) {
                    rgb = scale(biome.getGrassColor(bx + x, bz + z), 0.78);
                    flags = Seen.HAVE;
                } else if (st.getBlock() instanceof LeavesBlock && mc == MapColor.PLANT) {
                    int leaf = st.is(Blocks.SPRUCE_LEAVES) ? FoliageColor.getEvergreenColor() : st.is(Blocks.BIRCH_LEAVES) ? FoliageColor.getBirchColor() : biome.getFoliageColor();
                    rgb = scale(leaf, 0.62);
                } else {
                    if (mc == MapColor.SNOW) flags = Seen.HAVE;
                    // стекло и подобное без цвета на карте: серый
                    rgb = mc == MapColor.NONE ? 0x9A9A9A : scale(mc.col, 0.86);
                }
                out.y[k] = (short) (top + 1);
                out.c[k] = flags | rgb & 0xFFFFFF;
                any = true;
            }
        return any ? out : null;
    }

    private static int scale(int c, double k) {
        return ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }
}
