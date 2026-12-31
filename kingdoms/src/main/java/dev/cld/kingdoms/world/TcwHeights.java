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

    // столбец без горных озёр: с ними каждая далёкая точка стоит доли секунды. В tcw до 0.11.11 такого нет
    private boolean old;

    private void ground(int x, int z, Terrain.Column col) {
        if (!old) {
            try {
                terrain.ground(x, z, col);
                return;
            } catch (NoSuchMethodError e) {
                old = true;
            }
        }
        terrain.column(x, z, col);
    }

    // null, если мир не наш
    static TcwHeights of(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return null;
        if (!Worlds.overworldType(level.registryAccess()).map(Worlds::isTcw).orElse(false)) return null;
        Terrain t = Worlds.terrain(level);
        return t == null ? null : new TcwHeights(t);
    }

    // Свой генератор для плана нового мира. Общий помнит реки только шести материков, а план ходит по десятку
    // и больше: реки считались заново по кругу (три четверти времени плана) и вытесняли материк игрока.
    // Копия живёт, пока жив план, потом память уходит.
    static TcwHeights plan(ServerLevel level) {
        TcwHeights shared = of(level);
        if (shared == null) return null;
        try {
            Terrain copy = new Terrain(shared.terrain.seed(), shared.terrain.opt);
            java.lang.reflect.Field f = Terrain.class.getDeclaredField("cacheSize");
            f.setAccessible(true);
            f.setInt(copy, Math.max(f.getInt(copy), 12));
            return new TcwHeights(copy);
        } catch (Throwable e) {
            dev.cld.kingdoms.KingdomsMod.LOG.info("План считается на общем генераторе tcw: {}", e.toString());
            return shared;
        }
    }

    // место не для стройки: каменные столбы, провалы и каньоны tcw, русло реки или ручья, озеро
    boolean bad(int x, int z) {
        Terrain.Column col = cols.get();
        ground(x, z, col);
        if (col.land.kind != 0) return true;
        // край острова и пустота за ним не для стройки (ответ 16)
        if (voidSea && terrain.arch.edge(x, z, col.height) <= EDGE) return true;
        return col.waterKind == Terrain.WATER_RIVER || col.waterKind == Terrain.WATER_LAKE;
    }

    // столб, провал или каньон: их края уже шага грубой проверки, поэтому отдельный плотный проход
    boolean rough(int x, int z) {
        Terrain.Column col = cols.get();
        ground(x, z, col);
        return col.land.kind != 0;
    }

    // вода в столбце по модели: море, река, ручей или озеро сети рек
    boolean wet(int x, int z) {
        Terrain.Column col = cols.get();
        ground(x, z, col);
        return col.waterKind != Terrain.WATER_NONE;
    }

    // первый свободный блок над землёй или дном, как OCEAN_FLOOR_WG у ванили
    int height(int x, int z) {
        Terrain.Column col = cols.get();
        ground(x, z, col);
        return (int) Math.floor(col.height) + 1;
    }

    // горное озеро в точке. Клетка озёр tcw дорогая (доли секунды), звать только для места, прошедшего остальные проверки
    boolean tarn(int x, int z) {
        Terrain.Column col = cols.get();
        terrain.column(x, z, col);
        return col.waterKind == Terrain.WATER_LAKE;
    }

    // климат точки для ванильного выбора биома и вода в ней, всё по столбцу без горных озёр.
    // out: температура, влажность, материк, эрозия, глубина, хребты. Ответ false значит вода
    boolean climate(int x, int y, int z, float[] out) {
        Terrain.Column col = cols.get();
        ground(x, z, col);
        if (col.waterKind != Terrain.WATER_NONE) return false;
        out[0] = (float) terrain.climate(col, Terrain.P_TEMPERATURE, x, y, z);
        out[1] = (float) terrain.climate(col, Terrain.P_VEGETATION, x, y, z);
        out[2] = (float) terrain.climate(col, Terrain.P_CONTINENTS, x, y, z);
        out[3] = (float) terrain.climate(col, Terrain.P_EROSION, x, y, z);
        out[4] = (float) terrain.climate(col, Terrain.P_DEPTH, x, y, z);
        out[5] = (float) terrain.climate(col, Terrain.P_RIDGES, x, y, z);
        return true;
    }

    private final ThreadLocal<dev.cld.tcw.gen.Macro.Sample> samples = ThreadLocal.withInitial(dev.cld.tcw.gen.Macro.Sample::new);

    // климат точки по крупному рельефу, без рек: реки материка tcw строит секунды и держит в памяти только несколько.
    // Годится для первого отбора мест, точный климат потом берётся у столбца. Числа как в Terrain.climate
    boolean climateRough(int x, int y, int z, float[] out) {
        dev.cld.tcw.gen.Macro.Sample s = terrain.macro.sample(x, z, samples.get());
        double elev = s.height - dev.cld.tcw.gen.Macro.SEA;
        if (elev < 1 || s.coast < 0) return false;
        if (voidSea && terrain.arch.edge(x, z, s.height) <= 0.02) return false;
        out[0] = (float) s.temp;
        out[1] = (float) s.humid;
        out[2] = (float) (elev < 5 && s.coast < 120 ? -0.15 : -0.1 + 0.95 * dev.cld.tcw.gen.Macro.ss(0, 4500, s.coast));
        out[3] = (float) (0.4 - 1.35 * (0.55 * dev.cld.tcw.gen.Macro.ss(25, 420, elev) + 0.45 * s.mountain));
        out[4] = (float) ((s.height - y) / 128.0);
        out[5] = elev > 330 && s.mountain > 0.35 ? 0.66f : elev > 160 ? 0.48f : elev > 55 ? 0.33f : 0.16f;
        return true;
    }

    // высота для плана: за краем острова земли нет, для плана это как глубокая вода
    int planHeight(int x, int z) {
        Terrain.Column col = cols.get();
        ground(x, z, col);
        if (voidSea && terrain.arch.edge(x, z, col.height) <= 0.02) return -4096;
        return (int) Math.floor(col.height) + 1;
    }
}
