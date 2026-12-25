package dev.cld.erosion;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

import java.util.IdentityHashMap;
import java.util.Map;

// Проверки перед тем, как вода что-то поменяет: защита колоний и воды tcw, тег immune, лимит на тик.
final class Guard {
    private Guard() {}

    private static Boolean colonies, tcw;
    // на каждое измерение: номер тика и сколько блоков уже поменяли
    private static final Map<ServerLevel, long[]> used = new IdentityHashMap<>();

    private static boolean hasColonies() {
        if (colonies == null) colonies = ModList.get().isLoaded("minecolonies");
        return colonies;
    }

    private static boolean hasTcw() {
        if (tcw == null) tcw = ModList.get().isLoaded("tcw");
        return tcw;
    }

    // можно ли вообще работать в этой точке (дешёвые проверки, до чтения соседей)
    static boolean area(ServerLevel level, BlockPos pos, Settings c) {
        int y = pos.getY();
        if (y < c.minY || y > c.maxY) return false;
        if (!c.dims.contains(level.dimension())) return false;
        if (left(level, c) <= 0) return false;
        // поиск пути воды заглядывает до 16 блоков в сторону: соседние чанки должны быть загружены, иначе getBlockState их грузит
        int x = pos.getX(), z = pos.getZ();
        return level.hasChunksAt(x - 16, z - 16, x + 16, z + 16);
    }

    private static long[] slot(ServerLevel level) {
        long[] s = used.get(level);
        if (s == null) { s = new long[]{Long.MIN_VALUE, 0}; used.put(level, s); }
        long t = level.getGameTime();
        if (s[0] != t) { s[0] = t; s[1] = 0; }
        return s;
    }

    private static long left(ServerLevel level, Settings c) {
        return c.budget - slot(level)[1];
    }

    // можно ли поменять блок target, который размывает вода из water
    static boolean change(ServerLevel level, BlockPos water, BlockPos target, Settings c) {
        if (left(level, c) <= 0) return false;
        BlockState s = level.getBlockState(target);
        if (s.is(Erodables.IMMUNE)) return false;
        if (c.tcw && hasTcw()) {
            if (TcwWater.natural(level, water.getX(), water.getZ(), c.tcwMargin)) { Stats.tcw++; return false; }
            if ((target.getX() != water.getX() || target.getZ() != water.getZ())
                    && TcwWater.natural(level, target.getX(), target.getZ(), c.tcwMargin)) { Stats.tcw++; return false; }
        }
        if (c.colonies && hasColonies() && Colonies.inColony(level, target)) { Stats.colony++; return false; }
        slot(level)[1]++;
        Stats.changes++;
        return true;
    }

    static void clear() {
        used.clear();
        if (hasTcw()) TcwWater.clear();
    }
}
