package dev.cld.kingdoms.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

// Высота земли по генератору. В мире tcw берётся из его рельефа: ванильный расчёт столбца там слишком долгий для тика сервера.
public final class Heights {
    private Heights() {}

    private static ServerLevel cachedLevel;
    private static Object tcw;
    private static final boolean HAS_TCW = net.neoforged.fml.ModList.get().isLoaded("tcw");

    public static int base(ServerLevel level, int x, int z) {
        if (HAS_TCW) {
            if (cachedLevel != level) {
                cachedLevel = level;
                tcw = TcwHeights.of(level);
            }
            if (tcw != null) return ((TcwHeights) tcw).height(x, z);
        }
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
    }

    // высота рельефа, если её можно узнать быстро (мир tcw), иначе MIN_VALUE
    public static int fast(ServerLevel level, int x, int z) {
        if (!HAS_TCW) return Integer.MIN_VALUE;
        if (cachedLevel != level) {
            cachedLevel = level;
            tcw = TcwHeights.of(level);
        }
        return tcw == null ? Integer.MIN_VALUE : ((TcwHeights) tcw).height(x, z);
    }

    public static void clear() {
        cachedLevel = null;
        tcw = null;
    }
}
