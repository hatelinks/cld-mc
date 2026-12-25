package dev.cld.erosion;

import dev.cld.tcw.Worlds;
import dev.cld.tcw.gen.Terrain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

// Вода, которую сделал генератор TelipailoCraft: реки, ручьи, озёра, море и провалы с водопадами.
// Отдельный класс, чтобы без tcw он не загружался.
final class TcwWater {
    private TcwWater() {}

    private static final int SIZE = 1 << 13;
    // кэш ответа по столбцу: ключ x,z и мир, значение 1 защищено, 2 нет
    private static final long[] keys = new long[SIZE];
    private static final byte[] vals = new byte[SIZE];
    // то же по одному столбцу без соседей
    private static final long[] rawKeys = new long[SIZE];
    private static final byte[] rawVals = new byte[SIZE];
    private static Terrain cachedFor;
    private static int cachedMargin = -1;

    private static boolean warned;
    private static ServerLevel lastLevel;
    private static Terrain lastTerrain;

    // мир tcw: только верхний мир и только если тип мира наш
    private static Terrain terrain(ServerLevel level) {
        if (level == lastLevel) return lastTerrain;
        Terrain t = null;
        try {
            if (level.dimension() == Level.OVERWORLD
                    && Worlds.overworldType(level.registryAccess()).map(Worlds::isTcw).orElse(false)) {
                t = Worlds.terrain(level);
            }
        } catch (Throwable e) {
            t = null;
        }
        lastLevel = level;
        lastTerrain = t;
        return t;
    }

    static void clear() {
        lastLevel = null;
        lastTerrain = null;
        cachedFor = null;
    }

    static boolean natural(ServerLevel level, int x, int z, int margin) {
        Terrain t = terrain(level);
        if (t == null) return false;
        if (t != cachedFor || margin != cachedMargin) {
            java.util.Arrays.fill(vals, (byte) 0);
            java.util.Arrays.fill(rawVals, (byte) 0);
            cachedFor = t;
            cachedMargin = margin;
        }
        long key = key(x, z);
        int slot = slot(key);
        if (vals[slot] != 0 && keys[slot] == key) return vals[slot] == 1;
        int r = raw(t, x, z, margin);
        boolean prot = (r & 1) != 0;
        // у ручья нет поля расстояния до русла, поэтому смотрим соседние столбцы крестом
        for (int d = 1; d <= margin && !prot && r >= 0; d++) {
            prot = (raw(t, x + d, z, margin) & 2) != 0 || (raw(t, x - d, z, margin) & 2) != 0
                    || (raw(t, x, z + d, margin) & 2) != 0 || (raw(t, x, z - d, margin) & 2) != 0;
        }
        if (r < 0) prot = true;
        keys[slot] = key;
        vals[slot] = (byte) (prot ? 1 : 2);
        return prot;
    }

    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    private static int slot(long key) { return (int) ((key * 0x9E3779B97F4A7C15L) >>> 51); }

    // бит 1: в столбце вода генератора или он у русла реки, бит 2: ручей, -1: API tcw не подошёл
    private static int raw(Terrain t, int x, int z, int margin) {
        long key = key(x, z);
        int slot = slot(key);
        if (rawVals[slot] != 0 && rawKeys[slot] == key) return rawVals[slot] - 2;
        int r;
        try {
            Terrain.Column c = Worlds.column(t, x, z);
            r = (c.waterKind != Terrain.WATER_NONE || c.brook || c.riverGap < margin || c.land.pd < 1.3 ? 1 : 0) | (c.brook ? 2 : 0);
        } catch (Throwable e) {
            // другая версия tcw без этих полей: лучше не трогать ничего, чем подкапывать реки
            if (!warned) { warned = true; org.slf4j.LoggerFactory.getLogger("cld_erosion").warn("tcw API не подошёл, размыв в мире tcw выключен", e); }
            return -1;
        }
        rawKeys[slot] = key;
        rawVals[slot] = (byte) (r + 2);
        return r;
    }
}
