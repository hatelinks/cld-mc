package dev.cld.tcw;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.cld.tcw.gen.Caves;
import dev.cld.tcw.gen.Rocks;
import dev.cld.tcw.gen.Hydro;
import dev.cld.tcw.gen.Islands;
import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.Terrain;
import dev.cld.tcw.gen.SeaIsles;
import dev.cld.tcw.gen.Polar;
import dev.cld.tcw.gen.Lands;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.function.BiPredicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /locate tcw <что>: поиск мест по модели рельефа (без генерации чанков).
 * Работает только в Верхнем мире TelipailoCraft.
 */
public final class LocateCommand {
    private static final int RADIUS = 30000;

    private LocateCommand() {}

    static void register(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        LiteralArgumentBuilder<CommandSourceStack> tcw = Commands.literal("tcw");
        for (Macro.Style st : Macro.STYLES) {
            String name = switch (st) {
                case ALPINE -> "alpine";
                case PATAGONIA -> "needles";
                case DOLOMITE -> "dolomites";
                case GRANITE -> "granite";
                case VOLCANIC -> "volcanic_range";
                case MESA -> "canyons";
                case PLATEAU -> "plateau";
                case KARST -> "karst";
            };
            tcw.then(Commands.literal(name).executes(c -> style(c.getSource(), st)));
        }
        tcw.then(Commands.literal("peak").executes(c -> peak(c.getSource())));
        tcw.then(Commands.literal("volcano").executes(c -> volcano(c.getSource())));
        tcw.then(Commands.literal("glacier").executes(c -> grid(c.getSource(), "ледник", (t, s) ->
                s.temp < -0.2 && s.mountain > 0.25 && s.height > 0 && s.height > t.snowLine(0, 0, s.temp) + 40)));
        tcw.then(Commands.literal("fjord").executes(c -> grid(c.getSource(), "фьорд", (t, s) ->
                s.temp < -0.25 && s.mountain > 0.3 && s.coast > -150 && s.coast < 250)));
        tcw.then(Commands.literal("ocean").executes(c -> grid(c.getSource(), "открытый океан", (t, s) -> s.coast < -1500)));
        tcw.then(Commands.literal("river").executes(c -> river(c.getSource(), false)));
        tcw.then(Commands.literal("waterfall").executes(c -> river(c.getSource(), true)));
        tcw.then(Commands.literal("lake").executes(c -> lake(c.getSource())));
        tcw.then(Commands.literal("cave_hall").executes(c -> hall(c.getSource())));
        tcw.then(Commands.literal("cenote").executes(c -> cenote(c.getSource())));
        tcw.then(Commands.literal("arch").executes(c -> arch(c.getSource())));
        tcw.then(Commands.literal("underground_river").executes(c -> {
            CommandSourceStack s = c.getSource();
            return columns(s, "подземная река", s.getPosition().x, s.getPosition().z, 8, 6000,
                    (t, x, z) -> t.caves.nearGallery(x, z), (t, col, x, z) -> t.caves.riverLevel(x, z, col));
        }));
        tcw.then(Commands.literal("sky_island").executes(c -> skyIsland(c.getSource())));
        tcw.then(Commands.literal("ice_cave").executes(c -> iceCave(c.getSource())));
        tcw.then(Commands.literal("volcanic_island").executes(c -> seaIsle(c.getSource(), SeaIsles.VOLCANO)));
        tcw.then(Commands.literal("ice_mountain").executes(c -> seaIsle(c.getSource(), SeaIsles.ICE)));
        tcw.then(Commands.literal("polar_sea").executes(c -> grid(c.getSource(), "полярное море", (t, s) -> s.temp < Polar.COLD && s.coast < -300)));
        tcw.then(Commands.literal("glacier_tongue").executes(c -> tongue(c.getSource())));
        // биомы выпуска 2, по желанию с номером варианта из анкеты
        tcw.then(Commands.literal("sunken_forest").executes(c -> sunken(c.getSource(), -1))
                .then(Commands.argument("variant", IntegerArgumentType.integer(1, 10)).executes(c -> sunken(c.getSource(), IntegerArgumentType.getInteger(c, "variant") - 1))));
        tcw.then(Commands.literal("pillar_forest").executes(c -> region(c.getSource(), false, -1))
                .then(Commands.argument("variant", IntegerArgumentType.integer(1, 10)).executes(c -> region(c.getSource(), false, IntegerArgumentType.getInteger(c, "variant") - 1))));
        tcw.then(Commands.literal("canyon").executes(c -> region(c.getSource(), true, -1))
                .then(Commands.argument("variant", IntegerArgumentType.integer(1, 10)).executes(c -> region(c.getSource(), true, IntegerArgumentType.getInteger(c, "variant") - 1))));
        d.register(Commands.literal("locate").requires(s -> s.hasPermission(2)).then(tcw));
    }

    private static Terrain terrain(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        boolean ok = level.dimension() == Level.OVERWORLD
                && level.dimensionTypeRegistration().unwrapKey().map(ResourceKey::location).map(Worlds::isTcw).orElse(false);
        if (!ok) {
            src.sendFailure(Component.literal("Этот поиск работает только в Верхнем мире TelipailoCraft"));
            return null;
        }
        return Worlds.terrain(level);
    }

    /** Поиск по кольцам от игрока с шагом step: ближайшая точка, где выполняется условие. */
    private static double[] rings(Terrain t, double x0, double z0, int step, int radius, BiPredicate<Terrain, Macro.Sample> ok) {
        Macro.Sample s = new Macro.Sample();
        for (int r = 0; r <= radius; r += step) {
            double best = Double.MAX_VALUE;
            double[] hit = null;
            int n = Math.max(1, r / step);
            for (int i = -n; i <= n; i++)
                for (int j = -n; j <= n; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != n) continue;
                    double x = x0 + i * step, z = z0 + j * step;
                    t.macro.sample(x, z, s);
                    if (!ok.test(t, s)) continue;
                    double d = (x - x0) * (x - x0) + (z - z0) * (z - z0);
                    if (d < best) { best = d; hit = new double[] { x, z }; }
                }
            if (hit != null) return hit;
        }
        return null;
    }

    private static int grid(CommandSourceStack src, String what, BiPredicate<Terrain, Macro.Sample> ok) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        double[] hit = rings(t, x0, z0, 96, RADIUS, (tt, s) -> {
            if (ok == null) return false;
            return ok.test(tt, s);
        });
        return report(src, t, what, hit, Double.NaN);
    }

    private static int style(CommandSourceStack src, Macro.Style st) {
        boolean flat = st == Macro.Style.MESA || st == Macro.Style.PLATEAU || st == Macro.Style.KARST;
        return grid(src, "горы: " + st.name().toLowerCase(), (t, s) -> s.style[st.ordinal()] > 0.75
                && (flat ? s.coast > 600 && s.height > 100 : s.mountain > 0.55));
    }

    private static int peak(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        // ближайший массив выше 520, затем самая высокая точка вокруг него
        double[] hit = rings(t, x0, z0, 64, RADIUS, (tt, s) -> s.height > 520);
        if (hit == null) return report(src, t, "пик", null, Double.NaN);
        Terrain.Column c = new Terrain.Column();
        double bx = hit[0], bz = hit[1], bh = -1e9;
        for (int i = -24; i <= 24; i++)
            for (int j = -24; j <= 24; j++) {
                t.ground(hit[0] + i * 12, hit[1] + j * 12, c);
                if (c.height > bh) { bh = c.height; bx = hit[0] + i * 12; bz = hit[1] + j * 12; }
            }
        return report(src, t, "пик", new double[] { bx, bz }, Double.NaN);
    }

    private static int volcano(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        Macro.Sample s = new Macro.Sample();
        int gi0 = (int) Math.floor(x0 / Macro.CONE_CELL), gj0 = (int) Math.floor(z0 / Macro.CONE_CELL);
        int maxR = RADIUS / (int) Macro.CONE_CELL;
        for (int r = 0; r <= maxR; r++) {
            double best = Double.MAX_VALUE;
            double[] hit = null;
            for (int i = gi0 - r; i <= gi0 + r; i++)
                for (int j = gj0 - r; j <= gj0 + r; j++) {
                    if (Math.max(Math.abs(i - gi0), Math.abs(j - gj0)) != r) continue;
                    double[] cr = t.macro.cone(i, j);
                    if (cr == null) continue;
                    t.macro.sample(cr[0], cr[1], s);
                    if (s.style[Macro.Style.VOLCANIC.ordinal()] < 0.3 || s.coast < 0) continue;
                    double d = (cr[0] - x0) * (cr[0] - x0) + (cr[1] - z0) * (cr[1] - z0);
                    if (d < best) { best = d; hit = new double[] { cr[0], cr[1] }; }
                }
            if (hit != null) return report(src, t, "вулкан (кратер)", hit, Double.NaN);
        }
        return report(src, t, "вулкан", null, Double.NaN);
    }

    private static Hydro hydroAt(Terrain t, double x, double z) {
        Macro.Cont c = t.macro.cont(x, z, new Macro.Cont());
        return t.hydro(c.ci, c.cj);
    }

    private static int river(CommandSourceStack src, boolean waterfall) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        double[] hit = null;
        Macro.Cont c = t.macro.cont(x0, z0, new Macro.Cont());
        for (int r = 0; r <= 1 && hit == null; r++)
            for (int i = c.ci - r; i <= c.ci + r; i++)
                for (int j = c.cj - r; j <= c.cj + r; j++) {
                    Hydro h = t.hydro(i, j);
                    if (h == null) continue;
                    double[] f = h.nearestSegment(x0, z0, waterfall ? h::step : h::big, waterfall);
                    if (f != null && (hit == null || dist(f, x0, z0) < dist(hit, x0, z0))) hit = f;
                }
        return report(src, t, waterfall ? "водопад" : "большая река", hit, hit == null ? Double.NaN : hit[2]);
    }

    private static int lake(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        double[] hit = null;
        Macro.Cont c = t.macro.cont(x0, z0, new Macro.Cont());
        for (int r = 0; r <= 1 && hit == null; r++)
            for (int i = c.ci - r; i <= c.ci + r; i++)
                for (int j = c.cj - r; j <= c.cj + r; j++) {
                    Hydro h = t.hydro(i, j);
                    if (h == null) continue;
                    double[] f = h.nearestLake(x0, z0);
                    if (f != null && (hit == null || dist(f, x0, z0) < dist(hit, x0, z0))) hit = f;
                }
        return report(src, t, "озеро", hit, hit == null ? Double.NaN : hit[2]);
    }

    private static int hall(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int gi0 = (int) Math.floor(x0 / Caves.HALL_CELL), gj0 = (int) Math.floor(z0 / Caves.HALL_CELL);
        for (int r = 0; r <= RADIUS / (int) Caves.HALL_CELL; r++) {
            Caves.Hall best = null;
            for (int i = gi0 - r; i <= gi0 + r; i++)
                for (int j = gj0 - r; j <= gj0 + r; j++) {
                    if (Math.max(Math.abs(i - gi0), Math.abs(j - gj0)) != r) continue;
                    Caves.Hall h = t.caves.hall(i, j);
                    if (h != null && (best == null || Math.hypot(h.x - x0, h.z - z0) < Math.hypot(best.x - x0, best.z - z0))) best = h;
                }
            if (best != null) {
                String what = "гигантский зал" + (best.fluid == Caves.LAVA ? " с лавой" : best.fluid == Caves.WATER ? " с озером" : "");
                return report(src, t, what, new double[] { best.x, best.z }, best.fluid != Caves.NONE ? best.level + 1 : best.floor() + 2);
            }
        }
        return report(src, t, "гигантский зал", null, Double.NaN);
    }

    private static int cenote(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int gi0 = (int) Math.floor(x0 / Caves.SINK_CELL), gj0 = (int) Math.floor(z0 / Caves.SINK_CELL);
        for (int r = 0; r <= RADIUS / (int) Caves.SINK_CELL; r++) {
            Caves.Sink best = null;
            for (int i = gi0 - r; i <= gi0 + r; i++)
                for (int j = gj0 - r; j <= gj0 + r; j++) {
                    if (Math.max(Math.abs(i - gi0), Math.abs(j - gj0)) != r) continue;
                    Caves.Sink s = t.caves.sink(i, j);
                    if (s != null && (best == null || Math.hypot(s.x - x0, s.z - z0) < Math.hypot(best.x - x0, best.z - z0))) best = s;
                }
            if (best != null) return report(src, t, "карстовый провал (сенот)", new double[] { best.x + best.r + 2, best.z }, Double.NaN);
        }
        return report(src, t, "карстовый провал", null, Double.NaN);
    }

    private static int arch(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        Rocks.Columns cols = (x, z) -> Worlds.column(t, x, z);
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int gi0 = (int) Math.floor(x0 / Rocks.ARCH_CELL), gj0 = (int) Math.floor(z0 / Rocks.ARCH_CELL);
        for (int r = 0; r <= RADIUS / (int) Rocks.ARCH_CELL; r++) {
            Rocks.Arch best = null;
            for (int i = gi0 - r; i <= gi0 + r; i++)
                for (int j = gj0 - r; j <= gj0 + r; j++) {
                    if (Math.max(Math.abs(i - gi0), Math.abs(j - gj0)) != r) continue;
                    Rocks.Arch a = t.rocks.arch(i, j, cols);
                    if (a != null && (best == null || Math.hypot(a.x - x0, a.z - z0) < Math.hypot(best.x - x0, best.z - z0))) best = a;
                }
            if (best != null) return report(src, t, "каменная арка", new double[] { best.x, best.z }, Double.NaN);
        }
        return report(src, t, "каменная арка", null, Double.NaN);
    }

    interface ColumnProbe { double at(Terrain t, Terrain.Column c, double x, double z); }
    interface Prefilter { boolean ok(Terrain t, double x, double z); }

    /** Ледник поблизости по крупной модели, затем ледяной ход возле него. */
    private static int iceCave(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        double[] g = rings(t, x0, z0, 96, RADIUS, (tt, s) ->
                s.temp < -0.25 && s.mountain > 0.3 && s.height > tt.snowLine(0, 0, s.temp) + 40);
        if (g == null) return report(src, t, "ледяная пещера", null, Double.NaN);
        return columns(src, "ледяная пещера", g[0], g[1], 8, 700, null, (tt, col, x, z) -> tt.caves.iceLevel(x, z, col));
    }

    /**
     * Поиск по столбцам рельефа кольцами вокруг (cx, cz). Столбец считается только там, где прошёл быстрый фильтр;
     * число столбцов ограничено, чтобы сервер не подвисал.
     */
    private static int columns(CommandSourceStack src, String what, double cx, double cz, int step, int radius, Prefilter pre, ColumnProbe probe) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        Terrain.Column c = new Terrain.Column();
        int budget = 20000;
        for (int r = 0; r <= radius; r += step) {
            int n = Math.max(1, r / step);
            for (int i = -n; i <= n; i++)
                for (int j = -n; j <= n; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != n) continue;
                    double x = cx + i * step, z = cz + j * step;
                    if (pre != null && !pre.ok(t, x, z)) continue;
                    if (--budget < 0) return report(src, t, what, null, Double.NaN);
                    // поиск идёт по тысячам точек, горные озёра тут не нужны, а их клетки дорогие
                    t.ground(x, z, c);
                    double y = probe.at(t, c, x, z);
                    if (!Double.isNaN(y)) return report(src, t, what, new double[] { x, z }, y + 1);
                }
        }
        return report(src, t, what, null, Double.NaN);
    }

    private static double dist(double[] p, double x, double z) {
        return Math.hypot(p[0] - x, p[1] - z);
    }

    // ближайший большой небесный остров: клетки по кольцам вокруг игрока
    private static int skyIsland(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int ci = Math.floorDiv((int) Math.floor(x0), Islands.CELL), cj = Math.floorDiv((int) Math.floor(z0), Islands.CELL);
        Islands.Island best = null;
        double bd = Double.MAX_VALUE;
        int maxR = RADIUS / Islands.CELL;
        for (int r = 0; r <= maxR; r++) {
            // остров в кольце r не ближе (r - 1) клеток, дальше искать незачем
            if (best != null && (r - 1) * (double) Islands.CELL > Math.sqrt(bd)) break;
            for (int i = -r; i <= r; i++)
                for (int j = -r; j <= r; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
                    Islands.Island[] c = t.islands.cell(ci + i, cj + j);
                    if (c.length == 0) continue;
                    double d = (c[0].x - x0) * (c[0].x - x0) + (c[0].z - z0) * (c[0].z - z0);
                    if (d < bd) { bd = d; best = c[0]; }
                }
        }
        return report(src, t, "небесный остров", best == null ? null : new double[] { best.x + 0.5, best.z + 0.5 },
                best == null ? Double.NaN : best.top + 3);
    }

    // ледниковый язык: по кольцам ищем холодный берег, где они бывают, потом столбцы рядом
    private static int tongue(CommandSourceStack src) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        Macro.Sample s = new Macro.Sample();
        Terrain.Column c = new Terrain.Column();
        int budget = 60000;
        for (int r = 0; r <= RADIUS; r += 200) {
            int n = Math.max(1, r / 200);
            for (int i = -n; i <= n; i++)
                for (int j = -n; j <= n; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != n) continue;
                    double x = x0 + i * 200, z = z0 + j * 200;
                    t.macro.sample(x, z, s);
                    if (s.temp > Polar.COLD || s.coast < 300 || s.coast > 5000 || !t.glacier(x, z, s.coast)) continue;
                    for (int a = -100; a < 100; a += 8)
                        for (int b = -100; b < 100; b += 8) {
                            if (--budget < 0) return report(src, t, "ледниковый язык", null, Double.NaN);
                            t.ground(x + a, z + b, c);
                            if (c.iceTop > c.height + 3) return report(src, t, "ледниковый язык", new double[] { x + a, z + b }, c.iceTop + 1);
                        }
                }
        }
        return report(src, t, "ледниковый язык", null, Double.NaN);
    }

    static String sunkenName(int v) {
        return "провальный лес (" + switch (v) { case 1 -> "цепочка провалов"; case 3 -> "столб-остров"; case 4 -> "горлышко"; case 7 -> "пышный"; case 8 -> "много водопадов"; default -> "как в видео"; } + ")";
    }

    static String landName(boolean canyon, int v) {
        if (canyon) return "каньон (" + switch (v) { case 2 -> "поле худу"; case 4 -> "большой каньон"; case 6 -> "долина монументов"; case 7 -> "зелёный"; case 8 -> "светлый верх"; default -> "как в видео"; } + ")";
        return "лес столбов (" + switch (v) { case 2 -> "бирюзовая вода"; case 4 -> "с мостиками"; case 7 -> "сакуровый"; case 8 -> "с бамбуком"; default -> "как было"; } + ")";
    }

    // ближайший провал (нужного варианта): клетки по кольцам
    private static int sunken(CommandSourceStack src, int var) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int ci = Math.floorDiv((int) Math.floor(x0), Lands.PIT_CELL), cj = Math.floorDiv((int) Math.floor(z0), Lands.PIT_CELL);
        Lands.Pit best = null;
        double bd = Double.MAX_VALUE;
        int maxR = RADIUS / Lands.PIT_CELL;
        for (int r = 0; r <= maxR; r++) {
            if (best != null && (r - 1) * (double) Lands.PIT_CELL > Math.sqrt(bd)) break;
            for (int i = -r; i <= r; i++)
                for (int j = -r; j <= r; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
                    Lands.Pit p = t.lands.pit(ci + i, cj + j);
                    if (p == null || (var >= 0 && p.var != var)) continue;
                    double d = (p.x - x0) * (p.x - x0) + (p.z - z0) * (p.z - z0);
                    if (d < bd) { bd = d; best = p; }
                }
        }
        if (best == null) return report(src, t, var >= 0 ? sunkenName(var) : "провальный лес", null, Double.NaN);
        // точка на краю провала, чтобы видеть его сверху
        double a = best.angle + 2, rr = best.r * 1.12;
        return report(src, t, sunkenName(best.var), new double[] { best.x + rr * Math.cos(a), best.z + rr * Math.sin(a) }, Double.NaN);
    }

    // лес столбов или каньон (нужного варианта): кольца по макро-рельефу
    private static int region(CommandSourceStack src, boolean canyon, int var) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int st = (canyon ? Macro.Style.MESA : Macro.Style.KARST).ordinal();
        Macro.Sample s = new Macro.Sample();
        for (int r = 0; r <= RADIUS; r += 96) {
            double best = Double.MAX_VALUE;
            double[] hit = null;
            int n = Math.max(1, r / 96);
            for (int i = -n; i <= n; i++)
                for (int j = -n; j <= n; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != n) continue;
                    double x = x0 + i * 96, z = z0 + j * 96;
                    t.macro.sample(x, z, s);
                    if (s.style[st] < 0.6 || s.coast < 400) continue;
                    int v = canyon ? t.lands.canyonVar(x, z) : t.lands.pillarVar(x, z);
                    if (var >= 0 && v != var) continue;
                    double d = (x - x0) * (x - x0) + (z - z0) * (z - z0);
                    if (d < best) { best = d; hit = new double[] { x, z, v }; }
                }
            if (hit != null) return report(src, t, landName(canyon, (int) hit[2]), hit, Double.NaN);
        }
        return report(src, t, var >= 0 ? landName(canyon, var) : canyon ? "каньон" : "лес столбов", null, Double.NaN);
    }

    static String isleName(SeaIsles.Isle is) {
        if (is.kind == SeaIsles.ICE) return "ледяная гора (" + switch (is.var) { case 4 -> "ледяной вулкан"; case 5 -> "с ходами"; case 9 -> "хребет"; default -> "как в видео"; } + ")";
        return "вулканический остров (" + switch (is.var) { case 2 -> "архипелаг"; case 3 -> "кальдера"; case 4 -> "чёрные пляжи"; case 5 -> "действующий";
            case 6 -> "спящий"; case 7 -> "пепельный"; case 8 -> "стратовулкан"; default -> "как в видео"; } + ")";
    }

    // ближайший остров в море нужного вида: клетки по кольцам вокруг игрока
    private static int seaIsle(CommandSourceStack src, int kind) {
        Terrain t = terrain(src);
        if (t == null) return 0;
        double x0 = src.getPosition().x, z0 = src.getPosition().z;
        int ci = Math.floorDiv((int) Math.floor(x0), SeaIsles.CELL), cj = Math.floorDiv((int) Math.floor(z0), SeaIsles.CELL);
        SeaIsles.Isle best = null;
        double bd = Double.MAX_VALUE;
        int maxR = RADIUS / SeaIsles.CELL;
        for (int r = 0; r <= maxR; r++) {
            if (best != null && (r - 1) * (double) SeaIsles.CELL > Math.sqrt(bd)) break;
            for (int i = -r; i <= r; i++)
                for (int j = -r; j <= r; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
                    SeaIsles.Isle is = t.sea.cell(ci + i, cj + j);
                    if (is == null || is.kind != kind) continue;
                    double d = (is.x - x0) * (is.x - x0) + (is.z - z0) * (is.z - z0);
                    if (d < bd) { bd = d; best = is; }
                }
        }
        if (best == null) return report(src, t, kind == SeaIsles.ICE ? "ледяная гора" : "вулканический остров", null, Double.NaN);
        // точка на склоне у моря, чтобы не попасть в лаву кратера
        double r0 = best.cones.length > 0 ? best.cones[0].r * 0.6 : 40;
        if (best.kind == SeaIsles.ICE && best.var == 9) r0 = 10;
        double ax = best.x + r0 * Math.cos(best.angle + 1), az = best.z + r0 * Math.sin(best.angle + 1);
        return report(src, t, isleName(best), new double[] { ax, az }, Double.NaN);
    }

    private static int report(CommandSourceStack src, Terrain t, String what, double[] hit, double y) {
        if (hit == null) {
            src.sendFailure(Component.literal("Не найдено поблизости: " + what));
            return 0;
        }
        int x = (int) Math.floor(hit[0]), z = (int) Math.floor(hit[1]);
        int h = (int) Math.ceil(Double.isNaN(y) ? t.column(x, z, new Terrain.Column()).height : y) + 2;
        int dist = (int) Math.round(Math.hypot(x - src.getPosition().x, z - src.getPosition().z));
        Component coords = ComponentUtils.wrapInSquareBrackets(Component.translatable("chat.coordinates", x, h, z))
                .withStyle(s -> s.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + x + " " + h + " " + z))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.coordinates.tooltip"))));
        src.sendSuccess(() -> Component.literal(what + ": ").append(coords).append(" (" + dist + " блоков)"), false);
        return dist;
    }
}
