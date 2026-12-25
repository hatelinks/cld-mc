package dev.cld.structures;

import com.mojang.logging.LogUtils;
import dev.cld.structures.mixin.BeardifierAccessor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import java.util.ArrayList;
import java.util.Collections;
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
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.slf4j.Logger;

// Земля вокруг наземных структур. Считается в шуме рельефа, как ванильная подсыпка (Beardifier),
// поэтому на холме и в кратере потом сами появляются трава, земля и растения.
// Под частью структуры холм: сплошная земля под полом и склон, расходящийся вниз (по нему можно залезть).
// Вокруг части, ушедшей в землю, кратер: земля выше пола срезается в пределах crater_margin блоков от стен.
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
    }

    // как далеко от части структуры может меняться земля
    public static int reach() {
        return (int) Math.ceil(Math.max(hillDepth * hillSlope + 3, craterMargin + 3));
    }

    // наземная структура, которую можно подравнивать; нарочно закопанные (bury, encapsulate) не трогаем
    public static boolean eligible(Structure s) {
        if (!enabled || s.step() != GenerationStep.Decoration.SURFACE_STRUCTURES) return false;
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

    private record Ctx(ChunkGenerator gen, RandomState random, LevelHeightAccessor height) {}

    private static final ThreadLocal<Ctx> CTX = new ThreadLocal<>();

    public static void begin(ChunkGenerator gen, RandomState random, LevelHeightAccessor height) {
        CTX.set(new Ctx(gen, random, height));
    }

    // одна часть структуры: прямоугольник, высота пола, до какой глубины холм и до какой высоты срезать
    record Part(int minX, int maxX, int minZ, int maxZ, int floor, int yLo, int yHi) {
        boolean near(ChunkPos c, int r) {
            return maxX >= c.getMinBlockX() - r && minX <= c.getMaxBlockX() + r
                    && maxZ >= c.getMinBlockZ() - r && minZ <= c.getMaxBlockZ() + r;
        }
    }

    private static final Part[] NONE = new Part[0];
    private static final Map<StructureStart, Part[]> PLANS = Collections.synchronizedMap(new WeakHashMap<>());

    public static Beardifier wrap(Beardifier vanilla, StructureManager sm, ChunkPos pos) {
        Ctx c = CTX.get();
        CTX.remove();
        if (!enabled || c == null) return vanilla;
        List<StructureStart> starts = sm.startsForStructure(pos, Terra::eligible);
        if (starts.isEmpty()) return vanilla;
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
        if (near.isEmpty()) return vanilla;

        BeardifierAccessor acc = (BeardifierAccessor) vanilla;
        ObjectArrayList<Beardifier.Rigid> rigids = new ObjectArrayList<>();
        ObjectListIterator<Beardifier.Rigid> ri = acc.cld$pieces();
        while (ri.hasNext()) rigids.add(ri.next());
        ri.back(Integer.MAX_VALUE);
        ObjectArrayList<JigsawJunction> junctions = new ObjectArrayList<>();
        ObjectListIterator<JigsawJunction> ji = acc.cld$junctions();
        while (ji.hasNext()) junctions.add(ji.next());
        ji.back(Integer.MAX_VALUE);
        // пустышка далеко в стороне ничего не меняет, но поднимает верх диапазона подсыпки до пола:
        // tcw по нему решает, докуда заполнять чанк, иначе верх холма срезался бы
        for (Part p : near)
            rigids.add(new Beardifier.Rigid(new BoundingBox(FAR, p.floor - 13, FAR, FAR, p.floor - 13, FAR),
                    TerrainAdjustment.BEARD_THIN, 0));
        return new TerraBeardifier(rigids.iterator(), junctions.iterator(), near.toArray(NONE));
    }

    private static Part[] plan(StructureStart start, Ctx c) {
        Part[] p = PLANS.get(start);
        if (p != null) return p;
        p = build(start, c);
        PLANS.putIfAbsent(start, p);
        return p;
    }

    // -Dcld.terraDebug=true печатает в лог каждую часть структуры и землю под ней
    private static final boolean DEBUG = Boolean.getBoolean("cld.terraDebug");
    private static final Logger LOG = LogUtils.getLogger();

    private static Part[] build(StructureStart start, Ctx c) {
        List<StructurePiece> pieces = start.getPieces();
        if (DEBUG) LOG.info("TERRA start {} at {} pieces {}", start.getStructure(), start.getChunkPos(), pieces.size());
        List<Part> out = new ArrayList<>();
        for (StructurePiece piece : pieces) {
            if (!(piece instanceof PoolElementStructurePiece pe)) continue;
            if (pe.getElement().getProjection() != StructureTemplatePool.Projection.RIGID) continue;
            BoundingBox b = pe.getBoundingBox();
            int floor = b.minY() + pe.getGroundLevelDelta();
            int cx = (b.minX() + b.maxX()) >> 1, cz = (b.minZ() + b.maxZ()) >> 1;
            int x0 = Math.min(b.minX() + 1, cx), x1 = Math.max(b.maxX() - 1, cx);
            int z0 = Math.min(b.minZ() + 1, cz), z1 = Math.max(b.maxZ() - 1, cz);
            int[][] pts = {{cx, cz}, {x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}};
            int minG = Integer.MAX_VALUE, maxG = Integer.MIN_VALUE;
            boolean wet = false, voidBelow = false;
            for (int i = 0; i < pts.length; i++) {
                int[] g = ground(c, pts[i][0], pts[i][1]);
                if (i == 0 && g[1] >= 2) wet = true;
                if (g[0] <= c.height.getMinBuildHeight()) voidBelow = true;
                minG = Math.min(minG, g[0]);
                maxG = Math.max(maxG, g[0]);
            }
            // в воде (корабли, затонувшее) не трогаем, иначе под кораблём вырастет остров
            // над пустотой (край острова TC Islands) тоже: холм висел бы в воздухе
            if (DEBUG) LOG.info("TERRA piece {} {} floor {} ground {}..{} wet {} void {}", pe.getElement(), b, floor, minG, maxG, wet, voidBelow);
            if (wet || voidBelow) continue;
            // нарочно в небе (дирижабли) или глубоко под землёй
            if (floor - maxG > maxFloat || minG - b.maxY() > maxBury) continue;
            if (onOtherPiece(pe, b, pieces, minG) || cellar(pe, b, pieces, minG)) continue;
            int hill = Math.max(3, Math.min(hillDepth, floor - minG + 3));
            int top = Math.max(maxG, floor) + (int) Math.ceil(craterMargin * craterSlope) + 6;
            out.add(new Part(b.minX(), b.maxX(), b.minZ(), b.maxZ(), floor, floor - hill, top));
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

    private static boolean rigid(StructurePiece p) {
        return p instanceof PoolElementStructurePiece pe && pe.getElement().getProjection() == StructureTemplatePool.Projection.RIGID;
    }

    // стоит на другой части той же структуры, которая выше земли: опора уже есть
    private static boolean onOtherPiece(StructurePiece self, BoundingBox b, List<StructurePiece> pieces, int ground) {
        for (StructurePiece o : pieces) {
            if (o == self || !rigid(o)) continue;
            BoundingBox ob = o.getBoundingBox();
            if (ob.minY() < b.minY() && ob.maxY() >= b.minY() - 2 && ob.maxY() >= ground && overlapXZ(b, ob)) return true;
        }
        return false;
    }

    // подвал: целиком под землёй, а над ним другая часть структуры
    private static boolean cellar(StructurePiece self, BoundingBox b, List<StructurePiece> pieces, int ground) {
        if (b.maxY() >= ground - 1) return false;
        for (StructurePiece o : pieces) {
            if (o == self || !rigid(o)) continue;
            BoundingBox ob = o.getBoundingBox();
            if (ob.minY() >= b.maxY() - 1 && overlapXZ(b, ob)) return true;
        }
        return false;
    }

    // {первый свободный блок над твёрдой землёй, глубина воды над ней} по шуму генератора
    private static int[] ground(Ctx c, int x, int z) {
        NoiseColumn col = c.gen.getBaseColumn(x, z, c.height, c.random);
        int water = 0;
        for (int y = c.height.getMaxBuildHeight() - 1; y >= c.height.getMinBuildHeight(); y--) {
            BlockState s = col.getBlock(y);
            if (s.isAir()) continue;
            if (s.blocksMotion()) return new int[] {y + 1, water};
            if (!s.getFluidState().isEmpty()) water++;
        }
        return new int[] {c.height.getMinBuildHeight(), water};
    }

    // плотность от холмов и кратеров в точке: +FORCE земля, -FORCE воздух, 0 без изменений
    static double density(Part[] parts, int x, int y, int z) {
        boolean air = false;
        double jit = Double.NaN;
        for (Part p : parts) {
            if (y < p.yLo || y > p.yHi) continue;
            int dx = Math.max(0, Math.max(p.minX - x, x - p.maxX));
            int dz = Math.max(0, Math.max(p.minZ - z, z - p.maxZ));
            if (dx == 0 && dz == 0) {
                if (y < p.floor) return FORCE;
                air = true;
                continue;
            }
            if (Double.isNaN(jit)) jit = jitter(x, z);
            double d = Math.sqrt(dx * dx + dz * dz);
            if (y < p.floor) {
                // склон: на каждый блок вниз шире на hill_slope, верхнее кольцо в блок шириной
                double rad = Math.max(0.5, (p.floor - y - 1) * hillSlope + 1.0 + jit);
                if (d <= rad) return FORCE;
            } else if (d <= craterMargin + jit) {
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
