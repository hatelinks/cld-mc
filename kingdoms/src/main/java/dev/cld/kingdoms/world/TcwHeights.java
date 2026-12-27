package dev.cld.kingdoms.world;

import dev.cld.tcw.Worlds;
import dev.cld.tcw.gen.Terrain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

// Высота рельефа в мире TelipailoCraft прямо из его генератора: это в сотни раз быстрее,
// чем считать столбец шума на всю высоту мира. Отдельный класс, чтобы без tcw он не загружался.
final class TcwHeights {
    private final Terrain terrain;
    // свой столбец у каждого потока: профиль земли считается в фоне
    private final ThreadLocal<Terrain.Column> cols = ThreadLocal.withInitial(Terrain.Column::new);

    // мир TC Islands: вокруг островов пустота, а не море
    final boolean voidSea;
    // насколько глубоко в острове должна быть точка, чтобы там строить
    private static final double EDGE = 0.08;

    private TcwHeights(Terrain terrain) {
        this.terrain = terrain;
        this.voidSea = terrain.opt.endSea() && terrain.arch != null;
    }

    // null, если мир не наш
    static TcwHeights of(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return null;
        if (!Worlds.overworldType(level.registryAccess()).map(Worlds::isTcw).orElse(false)) return null;
        Terrain t = Worlds.terrain(level);
        return t == null ? null : new TcwHeights(t);
    }

    // место не для стройки: каменные столбы, провалы и каньоны tcw, русло реки или ручья, озеро
    boolean bad(int x, int z) {
        Terrain.Column col = cols.get();
        terrain.column(x, z, col);
        if (col.land.kind != 0) return true;
        // край острова и пустота за ним не для стройки (ответ 16)
        if (voidSea && terrain.arch.edge(x, z, col.height) <= EDGE) return true;
        return col.waterKind == Terrain.WATER_RIVER || col.waterKind == Terrain.WATER_LAKE;
    }

    // столб, провал или каньон: их края уже шага грубой проверки, поэтому отдельный плотный проход
    boolean rough(int x, int z) {
        Terrain.Column col = cols.get();
        terrain.column(x, z, col);
        return col.land.kind != 0;
    }

    // первый свободный блок над землёй или дном, как OCEAN_FLOOR_WG у ванили
    int height(int x, int z) {
        Terrain.Column col = cols.get();
        terrain.column(x, z, col);
        return (int) Math.floor(col.height) + 1;
    }

    // высота для плана: за краем острова земли нет, для плана это как глубокая вода
    int planHeight(int x, int z) {
        Terrain.Column col = cols.get();
        terrain.column(x, z, col);
        if (voidSea && terrain.arch.edge(x, z, col.height) <= 0.02) return -4096;
        return (int) Math.floor(col.height) + 1;
    }
}
