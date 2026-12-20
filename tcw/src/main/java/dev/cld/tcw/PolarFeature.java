package dev.cld.tcw;

import com.mojang.serialization.Codec;
import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.Polar;
import dev.cld.tcw.gen.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// полярное море: льдины с трещинами, айсберги, торосы, сугробы. После ванильного замерзания воды
public final class PolarFeature extends Feature<NoneFeatureConfiguration> {
    private static final int SEA = Macro.SEA;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(),
            SNOW = Blocks.SNOW_BLOCK.defaultBlockState(), POWDER = Blocks.POWDER_SNOW.defaultBlockState(), PACKED = Blocks.PACKED_ICE.defaultBlockState(),
            BLUE = Blocks.BLUE_ICE.defaultBlockState();

    public PolarFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        Terrain t = Worlds.terrain(level);
        BlockPos o = ctx.origin();
        long seed = t.seed();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Polar.Ice ice = new Polar.Ice();
        for (int j = 0; j < 16; j++)
            for (int i = 0; i < 16; i++) {
                int x = o.getX() + i, z = o.getZ() + j;
                Terrain.Column c = Worlds.column(t, x, z);
                if (c.polarVar < 0 || c.waterKind != Terrain.WATER_OCEAN || c.islet) continue;
                BlockState surf = level.getBlockState(p.set(x, SEA - 1, z));
                if (!surf.is(Blocks.WATER) && !surf.is(Blocks.ICE)) continue;
                t.polar.ice(x, z, c.polarVar, c.temp, ice);
                int floor = (int) Math.floor(c.height);
                if (!Double.isNaN(ice.berg)) {
                    int topb = (int) ice.berg;
                    for (int y = Math.max(floor + 1, SEA - 9); y <= topb; y++)
                        set(level, p, x, y, z, y == topb && c.polarVar == 4 ? SNOW : SeaFeature.ice(seed, x, y, z));
                    continue;
                }
                BlockState above = level.getBlockState(p.set(x, SEA, z));
                if (ice.surface == Polar.WATER) {
                    set(level, p, x, SEA - 1, z, WATER);
                    if (above.is(Blocks.SNOW)) set(level, p, x, SEA, z, AIR);
                    continue;
                }
                if (floor < SEA - 2) set(level, p, x, SEA - 2, z, PACKED);
                set(level, p, x, SEA - 1, z, PACKED);
                int y = SEA;
                if (ice.ridge > 0) {
                    for (int k = 0; k < ice.ridge; k++, y++)
                        set(level, p, x, y, z, Macro.hashD(seed ^ 0x7051L, x * 31L + y, z) < 0.4 ? BLUE : PACKED);
                }
                if (ice.surface == Polar.FLOE_SNOW) {
                    for (int k = 0; k <= ice.drift; k++, y++) set(level, p, x, y, z, ice.powder && k == ice.drift ? POWDER : SNOW);
                }
            }
        return true;
    }

    private static void set(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int y, int z, BlockState s) {
        p.set(x, y, z);
        BlockState b = level.getBlockState(p);
        if (b.isAir() || b.is(Blocks.WATER) || b.is(Blocks.ICE) || b.is(Blocks.SNOW) || b.is(Blocks.PACKED_ICE) || b.is(Blocks.BLUE_ICE) || b.is(Blocks.SNOW_BLOCK) || s.isAir())
            level.setBlock(p, s, 2);
    }
}
