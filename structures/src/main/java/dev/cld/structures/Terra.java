package dev.cld.structures;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.slf4j.Logger;

// Земля вокруг наземных структур. Считается в шуме рельефа, как ванильная подсыпка (Beardifier),
// поэтому на холме и в кратере потом сами появляются трава, земля и растения.
// Под частью структуры холм: сплошная земля под полом и склон, расходящийся вниз (по нему можно залезть).
// Вокруг части, ушедшей в землю, кратер: земля выше пола срезается склоном от стен до рельефа (не меньше crater_margin).
public final class Terra {
    private Terra() {}

    static boolean enabled = true;
    static int hillDepth = 24;
    static double hillSlope = 1.0;
    static int craterMargin = 8;
    static double craterSlope = 1.0;
    static int maxFloat = 20;
    static int maxBury = 24;
    static Set<String> ignored = Set.of();
    static List<String> dryTemplates = List.of("minecolonies:ships/");
    static boolean reliefCheck = true;
    static int maxRelief = 24;

    // сила, с которой холм и кратер перебивают рельеф
    private static final double FORCE = 64.0;
    private static final int FAR = 29_000_000;

    static void defaults(Properties p) {
        p.setProperty("terrain", "true");
        p.setProperty("hill_depth", "24");
        p.setProperty("hill_slope", "1.0");
        p.setProperty("crater_margin", "8");
        p.setProperty("crater_slope", "1.0");
        p.setProperty("max_float", "20");
        p.setProperty("max_bury", "24");
        p.setProperty("terrain_ignored", "");
        p.setProperty("dry_templates", "minecolonies:ships/");
        p.setProperty("relief_check", "true");
        p.setProperty("max_relief", "24");
    }

    static void configure(Properties p) {
        enabled = Boolean.parseBoolean(p.getProperty("terrain").trim());
        hillDepth = Math.max(0, Integer.parseInt(p.getProperty("hill_depth").trim()));
        hillSlope = Math.max(0.0, Double.parseDouble(p.getProperty("hill_slope").trim()));
        craterMargin = Math.max(0, Integer.parseInt(p.getProperty("crater_margin").trim()));
        craterSlope = Math.max(0.1, Double.parseDouble(p.getProperty("crater_slope").trim()));
        maxFloat = Integer.parseInt(p.getProperty("max_float").trim());
        maxBury = Integer.parseInt(p.getProperty("max_bury").trim());
        Set<String> ign = new HashSet<>();
        for (String s : p.getProperty("terrain_ignored").split(",")) if (!s.isBlank()) ign.add(s.trim());
        ignored = Set.copyOf(ign);
        List<String> dry = new ArrayList<>();
        for (String s : p.getProperty("dry_templates").split(",")) if (!s.isBlank()) dry.add(s.trim());
        dryTemplates = List.copyOf(dry);
        reliefCheck = Boolean.parseBoolean(p.getProperty("relief_check").trim());
        maxRelief = Math.max(4, Integer.parseInt(p.getProperty("max_relief").trim()));
    }

    // как далеко от части структуры может меняться земля
    public static int reach() {
        return (int) Math.ceil(Math.max(hillDepth * hillSlope + 3, Math.max(craterMargin, maxRelief / craterSlope + 2) + 3));
    }

    // наземная структура любого мода, которую можно подравнивать; нарочно закопанные (bury, encapsulate)
    // и разрушенные порталы (бывают нарочно в воздухе или наполовину в земле) не трогаем
    public static boolean eligible(Structure s) {
        if (!enabled || s.step() != GenerationStep.Decoration.SURFACE_STRUCTURES) return false;
        if (s.type() == StructureType.RUINED_PORTAL) return false;
        TerrainAdjustment t = s.terrainAdaptation();
        return t != TerrainAdjustment.BURY && t != TerrainAdjustment.ENCAPSULATE;
    }

    // шаблоны, чьи блоки не надо пропитывать водой (иначе вода из ступенек и заборов заливает трюм корабля)
    public static boolean dry(StructurePoolElement e) {
        if (dryTemplates.isEmpty()) return false;
        String s = e.toString();
        for (String t : dryTemplates) if (s.contains(t)) return true;
        return false;
    }

    private record Ctx(ChunkGenerator gen, RandomState random, ChunkAccess height, StructureManager sm) {}

    private static final ThreadLocal<Ctx> CTX = new ThreadLocal<>();

    public static void begin(ChunkGenerator gen, RandomState random, ChunkAccess chunk, StructureManager sm) {
        CTX.set(new Ctx(gen, random, chunk, sm));
    }

    // одна часть структуры: прямоугольник, высота пола, до какой глубины холм и до какой высоты срезать
    // crater = false: только холм снизу (части не из пазлов, у них пол по нижней грани рамки и может быть подвал)
    // craterR: докуда от стен срезается земля выше пола (стенка кратера идёт склоном до самого рельефа)
    public record Part(int minX, int maxX, int minZ, int maxZ, int floor, int yLo, int yHi, boolean crater, double craterR) {
        boolean near(ChunkPos c, int r) {
            return maxX >= c.getMinBlockX() - r && minX <= c.getMaxBlockX() + r
                    && maxZ >= c.getMinBlockZ() - r && minZ <= c.getMaxBlockZ() + r;
        }
    }

    private static final Part[] NONE = new Part[0];
    private static final Map<StructureStart, java.util.concurrent.CompletableFuture<Part[]>> PLANS = new WeakHashMap<>();

    // Части для чанка считаются в ванильном forStructuresInChunk, а сама плотность добавляется в Beardifier.compute.
    // Свой объект подсыпки не создаём: Integrated API, YUNG API и Lithostitched на выходе forStructuresInChunk
    // собирают новый Beardifier из списков старого, и подмена (как в 1.1.0) терялась для всех структур в чанке.
    // Списки они копируют, поэтому пустышки уходят дальше вместе с ними, а части цепляются к итоговому объекту
    // в createNoiseChunk, когда все моды уже отработали.
    private static final ThreadLocal<Part[]> PENDING = new ThreadLocal<>();

    // вызывается вместо списка частей при создании ванильного Beardifier
    public static ObjectListIterator<Beardifier.Rigid> prepare(ObjectListIterator<Beardifier.Rigid> vanilla) {
        PENDING.remove();
        Ctx c = CTX.get();
        if (!enabled || c == null) return vanilla;
        Part[] near = nearParts(c, c.sm, c.height.getPos());
        if (near.length == 0) return vanilla;
        PENDING.set(near);
        ObjectArrayList<Beardifier.Rigid> rigids = new ObjectArrayList<>();
        while (vanilla.hasNext()) rigids.add(vanilla.next());
        // пустышки далеко в стороне ничего не меняют, но tcw по ним считает диапазон высот подсыпки:
        // вне его он сразу отдаёт 0 и не заполняет чанк выше, иначе холм и кратер срезались бы
        for (Part p : near) {
            rigids.add(new Beardifier.Rigid(new BoundingBox(FAR, p.yLo + 13, FAR, FAR, p.yLo + 13, FAR), TerrainAdjustment.BEARD_THIN, 0));
            rigids.add(new Beardifier.Rigid(new BoundingBox(FAR, p.yHi - 13, FAR, FAR, p.yHi - 13, FAR), TerrainAdjustment.BEARD_THIN, 0));
        }
        return rigids.iterator();
    }

    // части, посчитанные для этого чанка; дальше их хранит сам Beardifier
    public static Part[] take() {
        Part[] p = PENDING.get();
        PENDING.remove();
        CTX.remove();
        return p;
    }

    private static Part[] nearParts(Ctx c, StructureManager sm, ChunkPos pos) {
        List<StructureStart> starts = sm.startsForStructure(pos, Terra::eligible);
        if (starts.isEmpty()) return NONE;
        Registry<Structure> reg = sm.registryAccess().registryOrThrow(Registries.STRUCTURE);
        int r = reach();
        List<Part> near = new ArrayList<>();
        for (StructureStart start : starts) {
            if (!ignored.isEmpty()) {
                ResourceLocation id = reg.getKey(start.getStructure());
                if (id != null && ignored.contains(id.toString())) continue;
            }
            for (Part p : plan(start, c)) if (p.near(pos, r)) near.add(p);
        }
        return near.toArray(NONE);
    }

    // План считает один поток и хранит для остальных: раньше каждый поток генерации строил план сам
    // (замер 31.12 на Маке: 41% сэмплов). Пока план не готов, другие не ждут, а считают сами: ожидание
    // держало потоки генерации по 30 с, когда считающий стоял за расчётом рек. Земля под частями в кэше ground.
    private static Part[] plan(StructureStart start, Ctx c) {
        java.util.concurrent.CompletableFuture<Part[]> f, mine = null;
        synchronized (PLANS) {
            f = PLANS.get(start);
            if (f == null) PLANS.put(start, f = mine = new java.util.concurrent.CompletableFuture<>());
        }
        if (mine != null) {
            try { mine.complete(build(start, c)); }
            catch (Throwable e) {
                synchronized (PLANS) { PLANS.remove(start); }
                mine.completeExceptionally(e);
                throw e;
            }
            return f.join();
        }
        if (!f.isDone()) return build(start, c);
        return f.join();
    }

    // -Dcld.terraDebug=true печатает в лог каждую часть структуры и землю под ней
    private static final boolean DEBUG = Boolean.getBoolean("cld.terraDebug");
    private static final Logger LOG = LogUtils.getLogger();

    private static Part[] build(StructureStart start, Ctx c) {
        List<StructurePiece> pieces = start.getPieces();
        if (DEBUG) LOG.info("TERRA start {} at {} pieces {}", start.getStructure(), start.getChunkPos(), pieces.size());
        List<Part> out = new ArrayList<>();
        for (StructurePiece piece : pieces) {
            if (!solid(piece)) continue;
            // у частей пазлов высота пола известна, у прочих (одиночные шаблоны, свои типы частей модов) берём низ рамки
            boolean jigsaw = piece instanceof PoolElementStructurePiece;
            BoundingBox b = piece.getBoundingBox();
            int floor = b.minY() + (jigsaw ? ((PoolElementStructurePiece) piece).getGroundLevelDelta() : 0);
            int cx = (b.minX() + b.maxX()) >> 1, cz = (b.minZ() + b.maxZ()) >> 1;
            int x0 = Math.min(b.minX() + 1, cx), x1 = Math.max(b.maxX() - 1, cx);
            int z0 = Math.min(b.minZ() + 1, cz), z1 = Math.max(b.maxZ() - 1, cz);
            int[][] pts = {{cx, cz}, {x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}};
            int minG = Integer.MAX_VALUE, maxG = Integer.MIN_VALUE;
            boolean wet = false, voidBelow = false;
            for (int i = 0; i < pts.length; i++) {
                int[] g = ground(c.gen, c.random, c.height, pts[i][0], pts[i][1]);
                if (i == 0 && g[1] >= 2) wet = true;
                if (g[0] <= c.height.getMinBuildHeight()) voidBelow = true;
                minG = Math.min(minG, g[0]);
                maxG = Math.max(maxG, g[0]);
            }
            // в воде (корабли, затонувшее) не трогаем, иначе под кораблём вырастет остров
            // над пустотой (край острова TC Islands) тоже: холм висел бы в воздухе
            if (DEBUG) LOG.info("TERRA piece {} {} floor {} ground {}..{} wet {} void {}", jigsaw ? ((PoolElementStructurePiece) piece).getElement() : piece.getType(), b, floor, minG, maxG, wet, voidBelow);
            if (wet || voidBelow) continue;
            // нарочно в небе (дирижабли) или глубоко под землёй
            if (floor - maxG > maxFloat || minG - b.maxY() > maxBury) continue;
            if (onOtherPiece(piece, b, pieces, minG) || cellar(piece, b, pieces, minG)) continue;
            int hill = Math.max(3, Math.min(hillDepth, floor - minG + 3));
            // кратер шире, чем глубже часть в склоне: стенка поднимается склоном до рельефа, а не обрывом в crater_margin
            double craterR = Math.min(reach() - 2, Math.max(craterMargin, (maxG - floor) / craterSlope + 4));
            int top = jigsaw ? Math.max(maxG, floor) + (int) Math.ceil(craterR * craterSlope) + 6 : floor;
            out.add(new Part(b.minX(), b.maxX(), b.minZ(), b.maxZ(), floor, floor - hill, top, jigsaw, craterR));
            if (DEBUG) LOG.info("TERRA part {} ground {}..{} wet {}", out.get(out.size() - 1), minG, maxG, wet);
        }
        return out.toArray(NONE);
    }

    // заметное перекрытие сверху: хотя бы четверть площади меньшего из двух прямоугольников
    private static boolean overlapXZ(BoundingBox a, BoundingBox b) {
        int w = Math.min(a.maxX(), b.maxX()) - Math.max(a.minX(), b.minX()) + 1;
        int h = Math.min(a.maxZ(), b.maxZ()) - Math.max(a.minZ(), b.minZ()) + 1;
        if (w <= 0 || h <= 0) return false;
        long sa = (long) a.getXSpan() * a.getZSpan(), sb = (long) b.getXSpan() * b.getZSpan();
        return (long) w * h * 4 >= Math.min(sa, sb);
    }

    // часть, которая ставится целиком: жёсткая часть пазла или любая часть не из пазлов (дорожки по рельефу не считаем)
    // совсем мелкие части (метки жителей и животных в деревнях, 1 блок) не в счёт
    static boolean solid(StructurePiece p) {
        BoundingBox b = p.getBoundingBox();
        if (b.getXSpan() < 2 || b.getZSpan() < 2) return false;
        if (p instanceof PoolElementStructurePiece pe) return pe.getElement().getProjection() == StructureTemplatePool.Projection.RIGID;
        return true;
    }

    // стоит на другой части той же структуры, которая выше земли: опора уже есть
    static boolean onOtherPiece(StructurePiece self, BoundingBox b, List<StructurePiece> pieces, int ground) {
        for (StructurePiece o : pieces) {
            if (o == self || !solid(o)) continue;
            BoundingBox ob = o.getBoundingBox();
            if (ob.minY() < b.minY() && ob.maxY() >= b.minY() - 2 && ob.maxY() >= ground && overlapXZ(b, ob)) return true;
        }
        return false;
    }

    // подвал: целиком под землёй, а над ним другая часть структуры
    static boolean cellar(StructurePiece self, BoundingBox b, List<StructurePiece> pieces, int ground) {
        if (b.maxY() >= ground - 1) return false;
        for (StructurePiece o : pieces) {
            if (o == self || !solid(o)) continue;
            BoundingBox ob = o.getBoundingBox();
            if (ob.minY() >= b.maxY() - 1 && overlapXZ(b, ob)) return true;
        }
        return false;
    }

    // {первый свободный блок над твёрдой землёй, глубина воды над ней} по шуму генератора
    // Кэш земли по точке: ту же точку спрашивают Relief при выборе места и Terra при шуме, соседние части
    // и соседние структуры. Полный столбец шума на 768 блоков дорогой. Запись неизменяемая, без блокировок.
    private record Ground(RandomState random, int x, int z, int minY, int maxY, int[] g) {}
    private static final int GROUND_SLOTS = 8192;
    private static final Ground[] GROUND = new Ground[GROUND_SLOTS];

    static int[] ground(ChunkGenerator gen, RandomState random, LevelHeightAccessor height, int x, int z) {
        int h = x * 0x9E3779B1 + z * 0x7FEB352D;
        int idx = (h ^ (h >>> 15)) & (GROUND_SLOTS - 1);
        Ground e = GROUND[idx];
        int lo = height.getMinBuildHeight(), hi = height.getMaxBuildHeight();
        if (e != null && e.random == random && e.x == x && e.z == z && e.minY == lo && e.maxY == hi) return e.g.clone();
        int[] g = groundNow(gen, random, height, x, z);
        GROUND[idx] = new Ground(random, x, z, lo, hi, g.clone());
        return g;
    }

    private static int[] groundNow(ChunkGenerator gen, RandomState random, LevelHeightAccessor height, int x, int z) {
        NoiseColumn col = gen.getBaseColumn(x, z, height, random);
        int water = 0;
        for (int y = height.getMaxBuildHeight() - 1; y >= height.getMinBuildHeight(); y--) {
            BlockState s = col.getBlock(y);
            if (s.isAir()) continue;
            if (s.blocksMotion()) return new int[] {y + 1, water};
            if (!s.getFluidState().isEmpty()) water++;
        }
        return new int[] {height.getMinBuildHeight(), water};
    }

    // плотность от холмов и кратеров в точке: +FORCE земля, -FORCE воздух, 0 без изменений
    public static double density(Part[] parts, int x, int y, int z) {
        boolean air = false;
        double jit = Double.NaN;
        for (Part p : parts) {
            if (y < p.yLo || y > p.yHi) continue;
            int dx = Math.max(0, Math.max(p.minX - x, x - p.maxX));
            int dz = Math.max(0, Math.max(p.minZ - z, z - p.maxZ));
            if (dx == 0 && dz == 0) {
                if (y < p.floor) return FORCE;
                if (p.crater) air = true;
                continue;
            }
            if (Double.isNaN(jit)) jit = jitter(x, z);
            double d = Math.sqrt(dx * dx + dz * dz);
            if (y < p.floor) {
                // склон: на каждый блок вниз шире на hill_slope, верхнее кольцо в блок шириной
                double rad = Math.max(0.5, (p.floor - y - 1) * hillSlope + 1.0 + jit);
                if (d <= rad) return FORCE;
            } else if (p.crater && d <= p.craterR + jit) {
                // у стен ровная площадка в 2 блока, дальше стенка кратера поднимается
                double rim = Math.max(0.0, d - 2.0) * craterSlope;
                if (y >= p.floor + rim) air = true;
            }
        }
        return air ? -FORCE : 0.0;
    }

    // плавный шум от -1.5 до 1.5 с шагом 6 блоков, чтобы склоны не были идеальными конусами
    private static double jitter(int x, int z) {
        int cx = Math.floorDiv(x, 6), cz = Math.floorDiv(z, 6);
        double fx = (x - cx * 6) / 6.0, fz = (z - cz * 6) / 6.0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(cx, cz), b = hash(cx + 1, cz), c = hash(cx, cz + 1), d = hash(cx + 1, cz + 1);
        double v = a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
        return v * 1.5;
    }

    private static double hash(int x, int z) {
        long n = x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL;
        n = (n ^ (n >>> 31)) * 0xBF58476D1CE4E5B9L;
        n ^= n >>> 29;
        return ((n >>> 11) & 0xFFFF) / 32767.5 - 1.0;
    }
}
