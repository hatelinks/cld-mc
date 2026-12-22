package dev.cld.tcw;

import com.mojang.serialization.Codec;
import dev.cld.tcw.gen.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/** Реки и озёра выше уровня моря: прорезает русло с точностью до блока и наливает воду. */
public final class WaterFeature extends Feature<NoneFeatureConfiguration> {
    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState(),
            STONE = Blocks.STONE.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState();

    public WaterFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        Terrain t = Worlds.terrain(level);
        BlockPos o = ctx.origin();
        double[] w = new double[2], w2 = new double[2];
        Surface sf = new Surface(level, o, Heightmap.Types.OCEAN_FLOOR_WG);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean any = false;
        int[] lakes = new int[256];
        boolean hasLakes = t.lakeLevels(o.getX(), o.getZ(), lakes);
        for (int j = 0; j < 16; j++)
            for (int i = 0; i < 16; i++) {
                int x = o.getX() + i, z = o.getZ() + j;
                int kind = river(t, x, z, w);
                if (kind == Terrain.WATER_NONE) continue;
                int wl = (int) Math.floor(w[0]);
                if (wl < 62) continue;
                int top = Surface.height(level, t.islands, Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (kind == Terrain.WATER_RIVER) {
                    int bottom = Math.min((int) Math.floor(w[1]), top);
                    if (top - wl > 8) continue; // под навесом или в столбе: не трогаем
                    // край русла, где дно не ниже уровня воды, остаётся берегом. Раньше тут клали один слой воды
                    // поверх земли, и у реки стояли одиночные блоки воды, стекающие в неё
                    if (bottom >= wl) continue;
                    // вода не должна стоять стенкой над соседом. Низкий берег (до 8 блоков) поднимаем до воды,
                    // а у уступа русла и обрыва оставляем один верхний слой на каменном пороге: вода сама стекает вниз
                    boolean lip = false;
                    for (int d = 0; d < 4; d++) {
                        int dx = d == 0 ? 1 : d == 1 ? -1 : 0, dz = d == 2 ? 1 : d == 3 ? -1 : 0;
                        int nk = river(t, x + dx, z + dz, w2);
                        int ntop = sf.at(i + dx, j + dz) - 1;
                        if (nk == Terrain.WATER_RIVER) {
                            int nb = Math.min((int) Math.floor(w2[1]), ntop), nl = (int) Math.floor(w2[0]);
                            if (nb < nl) {
                                if (nl <= wl - 2) lip = true;
                                continue;
                            }
                        }
                        if (nk == Terrain.WATER_LAKE) {
                            if ((int) Math.floor(w2[0]) <= wl - 2) lip = true;
                        } else if (ntop < wl && !level.getFluidState(p.set(x + dx, ntop + 1, z + dz)).is(FluidTags.WATER)) {
                            // сухой сосед ниже воды (если над ним уже вода, например море у устья, его не трогаем)
                            if (wl - ntop <= 8) bank(level, p, x + dx, z + dz, ntop, wl);
                            else lip = true;
                        }
                    }
                    int floor = lip ? Math.max(bottom, wl - 1) : bottom;
                    // под руслом пустота (пещера, ущелье между столбами): заделываем камнем до дна русла,
                    // иначе встаёт столб воды выше 30 блоков
                    int bedY = (int) Math.floor(w[1]);
                    if (top < bedY - 2) floor = Math.max(floor, Math.min(bedY, wl - 1));
                    int carveTop = Math.max(top, wl);
                    for (int y = carveTop; y > bottom; y--) {
                        p.set(x, y, z);
                        BlockState s = level.getBlockState(p);
                        boolean soft = s.isAir() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.getFluidState().isSource();
                        if (y <= floor) {
                            if (soft) level.setBlock(p, STONE, 2);
                            continue;
                        }
                        if (soft) {
                            if (y <= wl && !s.getFluidState().isSource()) level.setBlock(p, WATER, 2);
                            continue;
                        }
                        level.setBlock(p, y <= wl ? WATER : AIR, 2);
                    }
                    p.set(x, floor, z);
                    BlockState bed = level.getBlockState(p);
                    // под дном пещера или навес: без пола вода висит над пустотой и стекает вниз струёй
                    if (bed.isAir()) level.setBlock(p, STONE, 2);
                    else if (bed.is(BlockTags.DIRT) || bed.is(Blocks.GRASS_BLOCK)) level.setBlock(p, (x * 31 + z * 17 & 3) == 0 ? Blocks.SAND.defaultBlockState() : Blocks.GRAVEL.defaultBlockState(), 2);
                    for (int y = floor + 1; y <= wl; y++) {
                        p.set(x, y, z);
                        if (!level.getBlockState(p).is(Blocks.WATER)) level.setBlock(p, WATER, 2);
                    }
                    p.set(x, wl, z);
                    level.scheduleTick(p, Fluids.WATER, 0);
                    any = true;
                } else if (hasLakes && lakes[j * 16 + i] != Integer.MIN_VALUE && top < (wl = Math.min(wl, lakes[j * 16 + i]))) {
                    for (int y = top + 1; y <= wl; y++) {
                        p.set(x, y, z);
                        BlockState s = level.getBlockState(p);
                        if (s.isAir() || s.canBeReplaced()) level.setBlock(p, WATER, 2);
                    }
                    any = true;
                }
            }
        return any;
    }

    // вода в столбце, но река только там, где её оставил и сам рельеф (над низиной между столбами её нет)
    private static int river(Terrain t, int x, int z, double[] out) {
        int k = t.water(x, z, out);
        Terrain.Column c = Worlds.column(t, x, z);
        if (k == Terrain.WATER_RIVER && c.waterKind != Terrain.WATER_RIVER && out[1] >= c.height + 2) return Terrain.WATER_NONE;
        // ручей есть только в столбце рельефа: он идёт по настоящему склону
        if (k == Terrain.WATER_NONE && c.brook) {
            out[0] = c.water;
            out[1] = c.height;
            return Terrain.WATER_RIVER;
        }
        return k;
    }

    // поднимает низкий берег рядом с рекой до уровня воды: внизу земля, сверху тот же блок, что был сверху
    private static void bank(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, int to) {
        p.set(x, top, z);
        BlockState old = level.getBlockState(p);
        boolean keep = old.is(BlockTags.DIRT) || old.is(BlockTags.SAND) || old.is(Blocks.GRAVEL) || old.is(BlockTags.BASE_STONE_OVERWORLD)
                || old.is(Blocks.SNOW_BLOCK) || old.is(BlockTags.TERRACOTTA);
        BlockState cap = keep ? old : DIRT;
        if (old.is(Blocks.GRASS_BLOCK) || old.is(Blocks.PODZOL) || old.is(Blocks.MYCELIUM)) level.setBlock(p, DIRT, 2);
        for (int y = top + 1; y <= to; y++) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.canBeReplaced()) continue;
            level.setBlock(p, y == to ? cap : old.is(BlockTags.BASE_STONE_OVERWORLD) || old.is(BlockTags.SAND) ? old : DIRT, 2);
        }
    }
}
