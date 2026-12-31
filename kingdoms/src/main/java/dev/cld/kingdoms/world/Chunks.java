package dev.cld.kingdoms.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

// Загружен ли чанк на самом деле. Ванильные hasChunk и isLoaded отвечают по билету чанка:
// чанк с билетом, но ещё не готовый, считается загруженным, и первое же чтение блока ждёт его в потоке сервера.
public final class Chunks {
    private Chunks() {}

    public static boolean ready(Level level, int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz) != null;
    }

    public static boolean at(Level level, BlockPos p) {
        return !level.isOutsideBuildHeight(p) && ready(level, p.getX() >> 4, p.getZ() >> 4);
    }
}
