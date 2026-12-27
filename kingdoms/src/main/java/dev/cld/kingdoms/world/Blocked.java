package dev.cld.kingdoms.world;

import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;

// Снимок территорий для генератора: в них структуры других модов не ставятся. Читается из потоков генерации.
public final class Blocked {
    private Blocked() {}

    private static volatile ChunkGeneratorStructureState state;
    private static volatile int[] data = new int[0];

    public static void set(ChunkGeneratorStructureState overworld, Realm realm) {
        int[] d = new int[realm.sites.size() * 3];
        int i = 0;
        for (Site s : realm.sites) {
            d[i++] = s.x;
            d[i++] = s.z;
            d[i++] = s.radius;
        }
        data = d;
        state = overworld;
    }

    public static void clear() {
        state = null;
        data = new int[0];
    }

    public static boolean blocked(ChunkGeneratorStructureState st, int chunkX, int chunkZ) {
        if (st == null || st != state) return false;
        int[] d = data;
        int x = (chunkX << 4) + 8, z = (chunkZ << 4) + 8;
        for (int i = 0; i < d.length; i += 3) {
            long dx = x - d[i], dz = z - d[i + 1];
            long r = d[i + 2] + 24;
            if (dx * dx + dz * dz <= r * r) return true;
        }
        return false;
    }
}
