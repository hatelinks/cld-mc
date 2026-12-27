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
    private static final dev.cld.tcw.gen.Simplex BED = new dev.cld.tcw.gen.Simplex(9091);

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
                if (kind == Terrain.WATER_NONE) {
                    Terrain.Column c = Worlds.column(t, x, z);
                    // сухой столбец у самой реки: берег
                    if (c.riverGap < 3.5 && !c.brook) {
                        int btop = Surface.height(level, t.islands, Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                        double up = btop - c.riverLevel;
                        if (up > -2 && up < 3.5) softBank(level, p, x, z, btop, c.temp > -0.2);
                    }
                    // край родника в истоке ручья: валуны вокруг чаши, вода выходит из-под камней
                    if (c.spring == 2) {
                        int btop = Surface.height(level, t.islands, Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                        long hsh = (x * 73428767L ^ z * 912931L) * 0x9E3779B97F4A7C15L >>> 40;
                        int pick = (int) (hsh % 10);
                        if (pick < 6 && level.getBlockState(p.set(x, btop + 1, z)).isAir()) {
                            BlockState rock = pick < 3 ? STONE : pick < 5 ? Blocks.ANDESITE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
                            level.setBlock(p.set(x, btop, z), rock, 2);
                            level.setBlock(p.set(x, btop + 1, z), rock, 2);
                            if (pick == 0) level.setBlock(p.set(x, btop + 2, z), rock, 2);
                        } else if (ground(level.getBlockState(p.set(x, btop, z))) || level.getBlockState(p).is(Blocks.GRASS_BLOCK)) {
                            level.setBlock(p, Blocks.GRAVEL.defaultBlockState(), 2);
                        }
                    }
                    continue;
                }
                boolean warm = Worlds.column(t, x, z).temp > -0.2;
                int wl = (int) Math.floor(w[0]);
                if (wl < 62) continue;
                int top = Surface.height(level, t.islands, Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (kind == Terrain.WATER_RIVER) {
                    int bottom = Math.min((int) Math.floor(w[1]), top);
                    if (top - wl > 8) continue; // под навесом или в столбе: не трогаем
                    // край русла, где дно не ниже уровня воды, остаётся берегом. Раньше тут клали один слой воды
                    // поверх земли, и у реки стояли одиночные блоки воды, стекающие в неё
                    if (bottom >= wl) continue;
                    // вода не должна стоять стенкой над соседом. Берег ниже воды поднимаем до воды,
                    // а у уступа русла (вода соседа ниже на 2-3 блока) оставляем один верхний слой на пороге: вода сама стекает вниз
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
                            // берег всегда поднимается до воды. Глубокая яма рядом (вход в пещеру, овраг) закрывается стенкой,
                            // иначе вода реки лилась бы в неё водопадом на всю глубину
                            bank(level, p, x + dx, z + dz, ntop, wl);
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
                    if (bed.isAir()) { level.setBlock(p, STONE, 2); bed = STONE; }
                    // два верхних слоя дна: гравий, песок, глина, ил. Сыпучее только на твёрдом, над пустотой глина
                    if (ground(bed) || bed.is(Blocks.GRASS_BLOCK)) {
                        BlockState under = level.getBlockState(p.set(x, floor - 1, z));
                        BlockState mat = bedBlock(x, z, warm);
                        boolean solid = !under.isAir() && under.getFluidState().isEmpty();
                        level.setBlock(p.set(x, floor, z), solid ? mat : Blocks.CLAY.defaultBlockState(), 2);
                        if (solid && ground(under)) {
                            BlockState under2 = level.getBlockState(p.set(x, floor - 2, z));
                            if (!under2.isAir() && under2.getFluidState().isEmpty()) level.setBlock(p.set(x, floor - 1, z), mat, 2);
                        }
                    }
                    for (int y = floor + 1; y <= wl; y++) {
                        p.set(x, y, z);
                        if (!level.getBlockState(p).is(Blocks.WATER)) level.setBlock(p, WATER, 2);
                    }
                    p.set(x, wl, z);
                    level.scheduleTick(p, Fluids.WATER, 0);
                    any = true;
                } else if (hasLakes && lakes[j * 16 + i] != Integer.MIN_VALUE && top < (wl = Math.min(wl, lakes[j * 16 + i]))) {
                    // берег озера: сухой сосед ниже воды (там рельеф прорезала пещера или овраг, которых нет в модели)
                    // поднимается до воды, иначе на краю озера стоит стенка воды
                    for (int d = 0; d < 4; d++) {
                        int dx = d == 0 ? 1 : d == 1 ? -1 : 0, dz = d == 2 ? 1 : d == 3 ? -1 : 0;
                        int ni = i + dx, nj = j + dz;
                        boolean wet = ni >= 0 && nj >= 0 && ni < 16 && nj < 16 ? lakes[nj * 16 + ni] != Integer.MIN_VALUE
                                : river(t, x + dx, z + dz, w2) == Terrain.WATER_LAKE;
                        if (wet) continue;
                        int ntop = sf.at(ni, nj) - 1;
                        if (ntop < wl && !level.getFluidState(p.set(x + dx, ntop + 1, z + dz)).is(FluidTags.WATER)) bank(level, p, x + dx, z + dz, ntop, wl);
                    }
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

    // вода в столбце. Река и ручей берутся только из столбца рельефа: там же, где рельеф прорезал русло.
    // Раньше русло считалось второй раз отдельно, и вода вставала там, где рельеф реку уже убрал
    private static int river(Terrain t, int x, int z, double[] out) {
        Terrain.Column c = Worlds.column(t, x, z);
        if (c.waterKind == Terrain.WATER_RIVER) {
            out[0] = c.water;
            out[1] = c.height;
            return Terrain.WATER_RIVER;
        }
        int k = t.water(x, z, out);
        return k == Terrain.WATER_RIVER ? Terrain.WATER_NONE : k;
    }

    // дно реки: гравий, пятнами песок и глина, в тёплых местах ил. Камня на дне нет
    private static BlockState bedBlock(int x, int z, boolean warm) {
        double n = BED.noise(x / 11.0, z / 11.0);
        if (n > 0.7) return Blocks.CLAY.defaultBlockState();
        if (n > 0.1) return Blocks.SAND.defaultBlockState();
        if (n < -0.72 && warm) return Blocks.MUD.defaultBlockState();
        return Blocks.GRAVEL.defaultBlockState();
    }

    private static boolean ground(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL)
                || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CLAY)
                || s.is(Blocks.CALCITE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.BLACKSTONE)
                || s.is(Blocks.COBBLESTONE) || s.is(Blocks.SNOW_BLOCK);
    }

    // берег у самой воды: голый камень меняется на траву с землёй под ней, пятнами гравий и песок
    private static void softBank(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, boolean warm) {
        p.set(x, top, z);
        BlockState s = level.getBlockState(p);
        if (!s.is(BlockTags.BASE_STONE_OVERWORLD) && !s.is(Blocks.CALCITE) && !s.is(Blocks.BASALT) && !s.is(Blocks.SMOOTH_BASALT)
                && !s.is(Blocks.BLACKSTONE) && !s.is(Blocks.COBBLESTONE)) return;
        p.set(x, top + 1, z);
        BlockState above = level.getBlockState(p);
        if (!above.isAir() && !above.canBeReplaced()) return;
        double n = BED.noise(x / 11.0, z / 11.0);
        BlockState cap = n > 0.45 ? Blocks.SAND.defaultBlockState() : n < -0.45 ? Blocks.GRAVEL.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
        level.setBlock(p.set(x, top, z), cap, 2);
        for (int y = top - 1; y >= top - 2; y--) {
            p.set(x, y, z);
            BlockState b = level.getBlockState(p);
            if (!b.is(BlockTags.BASE_STONE_OVERWORLD) && !b.is(Blocks.CALCITE) && !b.is(Blocks.BASALT) && !b.is(Blocks.SMOOTH_BASALT) && !b.is(Blocks.BLACKSTONE)) break;
            level.setBlock(p, DIRT, 2);
        }
    }

    // поднимает низкий берег рядом с рекой до уровня воды: внизу земля, сверху тот же блок, что был сверху
    private static void bank(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, int to) {
        p.set(x, top, z);
        BlockState old = level.getBlockState(p);
        boolean keep = old.is(BlockTags.DIRT) || old.is(BlockTags.SAND) || old.is(Blocks.GRAVEL) || old.is(BlockTags.BASE_STONE_OVERWORLD)
                || old.is(Blocks.SNOW_BLOCK) || old.is(BlockTags.TERRACOTTA);
        boolean deep = to - top > 8;
        BlockState cap = keep && !deep ? old : Blocks.GRASS_BLOCK.defaultBlockState();
        if (old.is(Blocks.GRASS_BLOCK) || old.is(Blocks.PODZOL) || old.is(Blocks.MYCELIUM)) level.setBlock(p, DIRT, 2);
        for (int y = top + 1; y <= to; y++) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.canBeReplaced()) continue;
            level.setBlock(p, y == to ? cap : deep && y < to - 2 ? STONE : old.is(BlockTags.BASE_STONE_OVERWORLD) || old.is(BlockTags.SAND) ? old : DIRT, 2);
        }
    }
}
