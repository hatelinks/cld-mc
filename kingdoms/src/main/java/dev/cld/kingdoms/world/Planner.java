package dev.cld.kingdoms.world;

import dev.cld.kingdoms.Cfg;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

// Составляет план королевств по генератору мира, без загрузки чанков: спрашивает у генератора высоту и биом в точке.
// Работает в своём потоке, результат отдаёт списками, в мир их кладёт Realms на потоке сервера.
public final class Planner {
    public final List<Kingdom> kingdoms = new ArrayList<>();
    public final List<Site> sites = new ArrayList<>();
    public int heightCalls, biomeCalls;

    private final ServerLevel level;
    private final ChunkGenerator gen;
    private final RandomState rs;
    private final BiomeSource biomes;
    private final int sea;
    private final int minY;
    private final Random rnd;
    private final int spawnX, spawnZ;
    private final Map<Long, Integer> heights = new HashMap<>();
    // нация по точке и ответы tcw о негодных местах: вместе с высотами уходят на диск, если расчёт прервали
    private final Map<Long, Byte> nations = new HashMap<>();
    private final Map<Long, Byte> spots = new HashMap<>();

    private boolean bad(int x, int z) { return spot(x, z, 1); }

    private boolean rough(int x, int z) { return spot(x, z, 4); }

    // бит known и бит ответа на каждый вид проверки
    private boolean spot(int x, int z, int bit) {
        long key = ((long) x << 32) ^ (z & 0xffffffffL);
        Byte v = spots.get(key);
        int f = v == null ? 0 : v;
        if ((f & bit) == 0) {
            if (stale()) throw new java.util.concurrent.CancellationException();
            boolean r = bit == 1 ? tcw.bad(x, z) : tcw.rough(x, z);
            f |= bit | (r ? bit << 1 : 0);
            spots.put(key, (byte) f);
        }
        return (f & (bit << 1)) != 0;
    }

    // посчитанное прерванным расчётом: следующий заход в мир не начинает с нуля
    public void save(java.nio.file.Path file, long seed) {
        java.nio.file.Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(
                new java.io.BufferedOutputStream(java.nio.file.Files.newOutputStream(tmp))))) {
            out.writeInt(1);
            out.writeLong(seed);
            out.writeInt(heights.size());
            for (Map.Entry<Long, Integer> e : heights.entrySet()) { out.writeLong(e.getKey()); out.writeShort(e.getValue()); }
            out.writeInt(nations.size());
            for (Map.Entry<Long, Byte> e : nations.entrySet()) { out.writeLong(e.getKey()); out.writeByte(e.getValue()); }
            out.writeInt(spots.size());
            for (Map.Entry<Long, Byte> e : spots.entrySet()) { out.writeLong(e.getKey()); out.writeByte(e.getValue()); }
        } catch (Exception e) {
            dev.cld.kingdoms.KingdomsMod.LOG.warn("Черновик плана не сохранён: {}", e.toString());
            return;
        }
        try {
            java.nio.file.Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            dev.cld.kingdoms.KingdomsMod.LOG.info("Черновик плана сохранён: высот {}, биомов {}, мест {}", heights.size(), nations.size(), spots.size());
        } catch (Exception e) {
            dev.cld.kingdoms.KingdomsMod.LOG.warn("Черновик плана не сохранён: {}", e.toString());
        }
    }

    public void load(java.nio.file.Path file, long seed) {
        if (!java.nio.file.Files.exists(file)) return;
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.util.zip.GZIPInputStream(
                new java.io.BufferedInputStream(java.nio.file.Files.newInputStream(file))))) {
            if (in.readInt() != 1 || in.readLong() != seed) return;
            int n = in.readInt();
            for (int i = 0; i < n; i++) heights.put(in.readLong(), (int) in.readShort());
            n = in.readInt();
            for (int i = 0; i < n; i++) nations.put(in.readLong(), in.readByte());
            n = in.readInt();
            for (int i = 0; i < n; i++) spots.put(in.readLong(), in.readByte());
            dev.cld.kingdoms.KingdomsMod.LOG.info("Черновик плана прочитан: высот {}, биомов {}, мест {}", heights.size(), nations.size(), spots.size());
        } catch (Exception e) {
            // файл оборван на выходе из игры: считаем заново
            heights.clear();
            nations.clear();
            spots.clear();
        }
    }

    // снимок настроек: конфиг читаем один раз на потоке сервера
    private final int kMin, kMax, nCities, nCastles, vMin, vMax, cdMin, cdMax, sdMin, sdMax, vdMin, vdMax, gap, search;
    private final int rCapital, rCity, rCastle, rVillage;
    private final double ruinChance, scale;
    private final boolean ports, monumentsOn;
    private final double monumentRuins, monumentCaves;
    private final boolean[] nationOn = new boolean[3];

    private record Cand(int x, int z, Nation nation) {}

    public Planner(ServerLevel level, long seed) {
        this.level = level;
        this.gen = level.getChunkSource().getGenerator();
        this.rs = level.getChunkSource().randomState();
        this.biomes = gen.getBiomeSource();
        this.sea = gen.getSeaLevel();
        this.minY = level.getMinBuildHeight();
        this.rnd = new Random(seed ^ 0x6B696E67646F6DL);
        this.spawnX = level.getSharedSpawnPos().getX();
        this.spawnZ = level.getSharedSpawnPos().getZ();
        initTcw(level);
        kMin = Cfg.KINGDOMS_MIN.get();
        kMax = Math.max(kMin, Cfg.KINGDOMS_MAX.get());
        nCities = Cfg.CITIES.get();
        nCastles = Cfg.CASTLES.get();
        vMin = Cfg.VILLAGES_MIN.get();
        vMax = Math.max(vMin, Cfg.VILLAGES_MAX.get());
        cdMin = Cfg.CITY_DIST_MIN.get();
        cdMax = Math.max(cdMin + 100, Cfg.CITY_DIST_MAX.get());
        sdMin = Cfg.SPAWN_DIST_MIN.get();
        sdMax = Math.max(sdMin + 100, Cfg.SPAWN_DIST_MAX.get());
        vdMin = Cfg.VILLAGE_DIST_MIN.get();
        vdMax = Math.max(vdMin + 50, Cfg.VILLAGE_DIST_MAX.get());
        gap = Cfg.CAPITAL_GAP.get();
        search = Cfg.SEARCH_RADIUS.get();
        rCapital = Cfg.R_CAPITAL.get();
        rCity = Cfg.R_CITY.get();
        rCastle = Cfg.R_CASTLE.get();
        rVillage = Cfg.R_VILLAGE.get();
        ruinChance = Cfg.RUIN_CHANCE.get();
        scale = Cfg.SCALE.get();
        ports = Cfg.PORTS.get();
        monumentsOn = Cfg.MONUMENTS.get();
        monumentRuins = Cfg.MONUMENT_RUINS.get();
        monumentCaves = Cfg.MONUMENT_CAVES.get();
        nationOn[Nation.NORTH.ordinal()] = Cfg.NATION_NORTH.get();
        nationOn[Nation.MIDLAND.ordinal()] = Cfg.NATION_MIDLAND.get();
        nationOn[Nation.DESERT.ordinal()] = Cfg.NATION_DESERT.get();
    }

    public int spawnX() { return spawnX; }

    public int spawnZ() { return spawnZ; }

    // в мире tcw высоты берём у его генератора, иначе план считается десятки минут
    private TcwHeights tcw;

    private void initTcw(ServerLevel sl) {
        if (!net.neoforged.fml.ModList.get().isLoaded("tcw")) return;
        try {
            tcw = TcwHeights.plan(sl);
        } catch (Throwable e) {
            tcw = null;
        }
    }

    // сервер останавливается: расчёт плана бросаем, в следующий заход в мир он начнётся заново
    public static volatile boolean cancel;
    // номер расчёта: старый поток, который застал выход из мира внутри долгого вызова tcw, не должен считать дальше рядом с новым
    private static final java.util.concurrent.atomic.AtomicInteger RUNS = new java.util.concurrent.atomic.AtomicInteger();
    private final int run = RUNS.incrementAndGet();

    private boolean stale() { return cancel || run != RUNS.get(); }

    private int height(int x, int z) {
        if (stale()) throw new java.util.concurrent.CancellationException();
        long key = ((long) (x >> 2) << 32) ^ ((z >> 2) & 0xffffffffL);
        Integer h = heights.get(key);
        if (h != null) return h;
        heightCalls++;
        int v = tcw != null ? tcw.planHeight(x, z) : gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
        heights.put(key, v);
        return v;
    }

    private boolean land(int x, int z) {
        int h = height(x, z);
        return h > sea + 1 && h > minY + 8;
    }

    // нация по биому в точке или null, если тут вода
    private final float[] clim = new float[6];

    private Nation nationAt(int x, int z, int y) {
        long nk = ((long) ((x >> 2) & 0x3ffffff) << 38) | ((long) ((z >> 2) & 0x3ffffff) << 12) | ((y >> 2) & 0xfff);
        Byte known = nations.get(nk);
        if (known != null) return known < 0 ? null : Nation.values()[known];
        Nation got = nationNew(x, z, y);
        nations.put(nk, (byte) (got == null ? -1 : got.ordinal()));
        return got;
    }

    // биом точки для проверок климата: тем же дешёвым путём, что и народ, без клетки горных озёр tcw
    private Holder<Biome> biomeAt(int x, int z, int y) {
        if (tcw != null && tcw.climate(x, y, z, clim)) {
            return biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, new net.minecraft.world.level.biome.Climate.Sampler(
                    DensityFunctions.constant(clim[0]), DensityFunctions.constant(clim[1]), DensityFunctions.constant(clim[2]),
                    DensityFunctions.constant(clim[3]), DensityFunctions.constant(clim[4]), DensityFunctions.constant(clim[5]),
                    rs.sampler().spawnTarget()));
        }
        return biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, rs.sampler());
    }

    private Nation nationNew(int x, int z, int y) {
        if (stale()) throw new java.util.concurrent.CancellationException();
        biomeCalls++;
        Holder<Biome> b;
        if (tcw != null) {
            // в мире tcw обычный запрос биома считает клетку горных озёр (доли секунды на каждую далёкую точку,
            // план шёл десятки минут). Климат берём у столбца без озёр и отдаём ванильному выбору готовыми числами
            if (!tcw.climate(x, y, z, clim)) return null;
            b = biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, new net.minecraft.world.level.biome.Climate.Sampler(
                    DensityFunctions.constant(clim[0]), DensityFunctions.constant(clim[1]), DensityFunctions.constant(clim[2]),
                    DensityFunctions.constant(clim[3]), DensityFunctions.constant(clim[4]), DensityFunctions.constant(clim[5]),
                    rs.sampler().spawnTarget()));
        } else {
            b = biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, rs.sampler());
        }
        return nationOf(b);
    }

    // народ точки без рек материка: только для первого отбора мест, перед основанием державы народ сверяется точно
    private Nation nationRough(int x, int z, int y) {
        if (tcw == null) return nationAt(x, z, y);
        if (stale()) throw new java.util.concurrent.CancellationException();
        if (!tcw.climateRough(x, y, z, clim)) return null;
        return nationOf(biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, new net.minecraft.world.level.biome.Climate.Sampler(
                DensityFunctions.constant(clim[0]), DensityFunctions.constant(clim[1]), DensityFunctions.constant(clim[2]),
                DensityFunctions.constant(clim[3]), DensityFunctions.constant(clim[4]), DensityFunctions.constant(clim[5]),
                rs.sampler().spawnTarget())));
    }

    private static Nation nationOf(Holder<Biome> b) {
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN) || b.is(BiomeTags.IS_RIVER)) return null;
        // в сборке у бесплодных земель температура тайги (0.25, меняет чужой мод): жаркие биомы узнаём по тегам
        if (b.is(BiomeTags.IS_BADLANDS)) return Nation.DESERT;
        if (b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_JUNGLE)) return Nation.MIDLAND;
        Biome biome = b.value();
        return Nation.byTemperature(biome.getBaseTemperature(), !biome.hasPrecipitation());
    }

    private int coreRadius(SiteType t) {
        int r = t == SiteType.CAPITAL ? rCapital : t == SiteType.CITY || t == SiteType.RUIN ? rCity : t == SiteType.CASTLE ? rCastle : rVillage;
        return (int) Math.round(r * t.core * scale);
    }

    private int territory(SiteType t) {
        return t == SiteType.CAPITAL ? rCapital : t == SiteType.CITY ? rCity : t == SiteType.CASTLE ? rCastle : t == SiteType.RUIN ? rCity / 2 : rVillage;
    }

    // перепад высот на площадке или -1, если место не годится (вода, обрыв)
    private int relief(int x, int z, SiteType t) {
        int core = coreRadius(t);
        if (!land(x, z)) return -1;
        int h0 = height(x, z);
        int lo = h0, hi = h0;
        int water = 0;
        for (int ring = 1; ring <= 2; ring++) {
            int r = core * ring / 2;
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8 + ring * 0.39;
                int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
                int h = height(px, pz);
                if (h <= sea + 1) {
                    water++;
                    // внутри стен воды быть не должно, у стены немного можно (порт)
                    if (ring == 1) return -1;
                    continue;
                }
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        }
        int maxWater = t == SiteType.CAPITAL || t == SiteType.CITY ? 3 : 1;
        if (water > maxWater) return -1;
        // залив или озеро внутри стен: смотрим площадку сеткой, вода годится только у самого края
        int grid = Math.max(8, core / 5);
        for (int dx = -core; dx <= core; dx += grid) {
            for (int dz = -core; dz <= core; dz += grid) {
                if (dx * dx + dz * dz > core * core * 0.8) continue;
                if (height(x + dx, z + dz) <= sea + 1) return -1;
            }
        }
        // на крутом склоне дома встают уступами над улицей, поэтому городу нужна пологая земля
        int limit = t == SiteType.CASTLE ? 46 : t == SiteType.VILLAGE ? 10 : t == SiteType.RUIN ? 24 : 14;
        if (hi - lo > limit) return -1;
        if (tcw != null) {
            // в мире tcw смотрим площадку плотнее: ручьи и каменные столбы уже, чем шаг проверки высот
            int step = core > 60 ? 12 : 8;
            for (int dx = -core; dx <= core; dx += step) {
                for (int dz = -core; dz <= core; dz += step) {
                    if (dx * dx + dz * dz > core * core) continue;
                    if (bad(x + dx, z + dz)) return -1;
                }
            }
            // ручей уже шага сетки, но чтобы попасть внутрь, он пересекает кольцо: два кольца с шагом в два блока
            // стена и дома за ней выходят за ядро, поэтому третье кольцо снаружи
            for (int ring = 1; ring <= 3; ring++) {
                int r = ring == 3 ? core + 34 : (core + 8) * ring / 2;
                int n = (int) (Math.PI * r);
                for (int i = 0; i < n; i++) {
                    double a = Math.PI * 2 * i / n;
                    if (bad(x + (int) Math.round(Math.cos(a) * r), z + (int) Math.round(Math.sin(a) * r))) return -1;
                }
            }
            // место прошло грубую сетку: теперь плотно и с запасом за краем застройки, чтобы у домов не было шпиля или воронки
            int wide = core + 28;
            for (int dx = -wide; dx <= wide; dx += 5) {
                for (int dz = -wide; dz <= wide; dz += 5) {
                    if (dx * dx + dz * dz > wide * wide) continue;
                    if (rough(x + dx, z + dz)) return -1;
                }
            }
        }
        return hi - lo;
    }

    // насколько центр выше окрестности: замки любят холмы
    private int prominence(int x, int z, int r) {
        int h0 = height(x, z);
        int sum = 0;
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6;
            sum += height(x + (int) (Math.cos(a) * r), z + (int) (Math.sin(a) * r));
        }
        return h0 - sum / 6;
    }

    private boolean clear(int x, int z, double min) {
        for (Site s : sites) if (s.dist(x, z) < min) return false;
        return true;
    }

    // границы территорий не пересекаются
    private boolean noOverlap(int x, int z, int radius) {
        for (Site s : sites) if (s.dist(x, z) < s.radius + radius + 32) return false;
        return true;
    }

    private double spawnDist(int x, int z) {
        double dx = x - spawnX, dz = z - spawnZ;
        return Math.sqrt(dx * dx + dz * dz);
    }

    // двигает точку в пределах 160 блоков туда, где ровнее
    private int[] settle(int x, int z, SiteType t) {
        int best = relief(x, z, t);
        int bx = x, bz = z;
        for (int i = 0; i < 16 && (best < 0 || best > 6); i++) {
            int px = x + rnd.nextInt(321) - 160, pz = z + rnd.nextInt(321) - 160;
            int r = relief(px, pz, t);
            if (r >= 0 && (best < 0 || r < best)) {
                best = r;
                bx = px;
                bz = pz;
            }
        }
        return best < 0 ? null : new int[]{bx, bz};
    }

    private Site add(Kingdom k, SiteType t, int x, int z, int parent) {
        Site s = new Site();
        s.id = sites.size();
        s.rev = 5;
        s.kingdom = k.id;
        s.type = t;
        s.x = x;
        s.z = z;
        s.y = height(x, z);
        s.radius = territory(t);
        s.seed = rnd.nextLong();
        s.parent = parent;
        s.name = Names.place(k.nation, s.seed);
        for (int tries = 0; tries < 40 && nameTaken(s.name); tries++) s.name = Names.place(k.nation, s.seed + tries + 1);
        // в TC Islands вокруг пустота: портов и пристаней там нет
        if (ports && !(tcw != null && tcw.voidSea) && (t == SiteType.CAPITAL || t == SiteType.CITY)) {
            s.port = portSide(x, z, coreRadius(t));
            if (s.port == 0) {
                // берег не дальше 150 блоков: двигаем город к воде, там он станет портом (ответ анкеты о формах)
                int[] q = toShore(k, x, z, t);
                if (q != null) {
                    s.x = q[0];
                    s.z = q[1];
                    s.y = height(q[0], q[1]);
                    s.port = q[2];
                }
            }
        }
        sites.add(s);
        return s;
    }

    private boolean nameTaken(String name) {
        for (Site s : sites) if (s.name.equals(name)) return true;
        // город не должен зваться как чужая держава
        for (Kingdom k : kingdoms) if (k.name.endsWith(" " + name)) return true;
        return false;
    }

    // сторона, где сразу за стеной вода: 1 юг (+z), 2 запад (-x), 3 север (-z), 4 восток (+x)
    private int[] toShore(Kingdom k, int x, int z, SiteType t) {
        int core = coreRadius(t);
        int[][] d = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            for (int r = core + 72; r <= core + 12 + 150; r += 12) {
                if (height(x + d[i][0] * r, z + d[i][1] * r) >= sea) continue;
                int shift = r - core - 14;
                int nx = x + d[i][0] * shift, nz = z + d[i][1] * shift;
                if (!land(nx, nz) || relief(nx, nz, t) < 0 || !noOverlap(nx, nz, territory(t))) break;
                if (!climateAround(k.nation, nx, nz, t, false)) break;
                if (!foreignFar(k, nx, nz)) break;
                return new int[]{nx, nz, i + 1};
            }
        }
        return null;
    }

    private int portSide(int x, int z, int core) {
        int[][] d = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 3; k++) {
                int r = core + 12 + k * 24;
                if (height(x + d[i][0] * r, z + d[i][1] * r) < sea) return i + 1;
            }
        }
        return 0;
    }

    // место сетки с народом по биому, null если вода или народ выключен
    private Cand cand(List<int[]> grid, Cand[] cands, boolean[] known, int i) {
        if (!known[i]) {
            known[i] = true;
            int[] q = grid.get(i);
            Nation n = nationRough(q[0], q[1], sea + 16);
            if (n != null && nationOn[n.ordinal()]) cands[i] = new Cand(q[0], q[1], n);
        }
        return cands[i];
    }

    public void run() {
        // сетка точек, от ближних к дальним. Народ точки узнаём, только когда до неё дошла очередь, и по крупному
        // рельефу: точный биом в мире tcw строит реки всего материка, а план перебирал так материки всей карты
        List<int[]> grid = new ArrayList<>();
        int step = 320;
        for (int gx = -search; gx <= search; gx += step) {
            for (int gz = -search; gz <= search; gz += step) {
                int x = spawnX + gx + rnd.nextInt(step / 2) - step / 4;
                int z = spawnZ + gz + rnd.nextInt(step / 2) - step / 4;
                double d = spawnDist(x, z);
                if (d > search || d < sdMin + 100) continue;
                grid.add(new int[]{x, z});
            }
        }
        grid.sort(Comparator.comparingDouble(q -> spawnDist(q[0], q[1])));
        Cand[] cands = new Cand[grid.size()];
        boolean[] known = new boolean[grid.size()];

        Map<Nation, Integer> target = new EnumMap<>(Nation.class);
        Map<Nation, Integer> count = new EnumMap<>(Nation.class);
        for (Nation n : Nation.values()) {
            target.put(n, nationOn[n.ordinal()] ? kMin + rnd.nextInt(kMax - kMin + 1) : 0);
            count.put(n, 0);
        }

        // первое королевство: его столица в 1-2 тысячах блоков от точки появления
        List<Cand> close = new ArrayList<>();
        for (Nation n : Nation.values()) {
            if (target.get(n) <= 0) continue;
            for (int i = 0; i < grid.size() && spawnDist(grid.get(i)[0], grid.get(i)[1]) <= sdMax - 100; i++) {
                Cand c = cand(grid, cands, known, i);
                if (c != null && c.nation == n) close.add(c);
            }
        }
        Collections.shuffle(close, rnd);
        for (Cand c : close) {
            if (nationAt(c.x, c.z, sea + 16) != c.nation) continue;
            if (foundKingdom(c)) {
                count.merge(c.nation, 1, Integer::sum);
                break;
            }
        }

        List<Nation> order = new ArrayList<>(List.of(Nation.values()));
        Map<Nation, Integer> next = new EnumMap<>(Nation.class);
        // запасные круги: в мире tcw много мест отсеивается из-за рек и столбов
        for (int round = 0; round < kMax * 4; round++) {
            Collections.shuffle(order, rnd);
            for (Nation n : order) {
                if (count.get(n) >= target.get(n)) continue;
                int tries = 0;
                // каждый круг продолжает с того места, где кончил прошлый, а не пробует те же точки
                int i = next.getOrDefault(n, 0);
                for (; i < grid.size(); i++) {
                    Cand c = cand(grid, cands, known, i);
                    if (c == null || c.nation != n) continue;
                    if (!capitalsFar(c.x, c.z)) continue;
                    if (++tries > 60) break;
                    // точный народ с реками материка: только у места, которое и правда пробуем
                    if (nationAt(c.x, c.z, sea + 16) != c.nation) continue;
                    if (foundKingdom(c)) {
                        count.merge(n, 1, Integer::sum);
                        i++;
                        break;
                    }
                }
                next.put(n, i);
            }
        }
        if (Cfg.HIGHWAYS.get()) roads();
        if (monumentsOn) monuments();
    }

    public final List<Monument> monuments = new ArrayList<>();

    // памятники для мира, где план составлен до 0.25.0
    public void monumentsFor(List<Kingdom> ks, List<Site> ss) {
        kingdoms.addAll(ks);
        sites.addAll(ss);
        monuments();
    }

    // Каждому королевству по одному памятнику каждого вида его народа в 300-1500 блоках от столицы
    // и отдельно руины одного из них подальше. Нужна ровная суша в своём климате, вне земель поселений.
    private void monuments() {
        for (Kingdom k : kingdoms) {
            Site cap = null;
            for (Site s : sites) if (s.id == k.capital) cap = s;
            if (cap == null) continue;
            List<Monument.Kind> own = new ArrayList<>();
            for (Monument.Kind kind : Monument.KINDS) if (kind.nation() == k.nation) own.add(kind);
            if (own.isEmpty()) continue;
            for (Monument.Kind kind : own) monument(k, cap, kind, false, 300, 1500);
            if (rnd.nextDouble() < monumentRuins) monument(k, cap, own.get(rnd.nextInt(own.size())), true, 500, 2200);
            // редкая пещера: тот же памятник в своде под землёй, с ловушками
            List<Monument.Kind> deep = new ArrayList<>();
            for (Monument.Kind kind : own) if (Monument.cave(kind.key()) != null) deep.add(kind);
            if (!deep.isEmpty() && rnd.nextDouble() < monumentCaves) {
                Monument.Kind kind = deep.get(rnd.nextInt(deep.size()));
                Monument.Cave c = Monument.cave(kind.key());
                int before = monuments.size();
                monument(k, cap, new Monument.Kind(kind.key(), kind.nation(), c.w(), c.h(), c.d(), c.surface()), false, 500, 2200);
                if (monuments.size() > before) monuments.get(before).cave = true;
            }
        }
    }

    private void monument(Kingdom k, Site cap, Monument.Kind kind, boolean ruin, int dMin, int dMax) {
        int[] best = null;
        int bestRelief = Integer.MAX_VALUE;
        // сначала ищем почти ровное место, для больших зданий потом согласны на перепад побольше
        for (int i = 0; i < 480 && bestRelief > 5 && !cancel; i++) {
            if (i == 240 && best != null) break;
            double a = rnd.nextDouble() * Math.PI * 2, d = dMin + rnd.nextDouble() * (dMax - dMin);
            int x = cap.x + (int) Math.round(Math.cos(a) * d), z = cap.z + (int) Math.round(Math.sin(a) * d);
            int r = monumentRelief(k, kind, x, z, i < 240 ? 12 : 20);
            if (r >= 0 && r < bestRelief) {
                bestRelief = r;
                best = new int[]{x, z};
            }
        }
        if (best == null) return;
        Monument m = new Monument();
        m.id = monuments.size();
        m.kind = kind.key();
        m.kingdom = k.id;
        m.ruin = ruin;
        m.x = best[0];
        m.z = best[1];
        monuments.add(m);
    }

    // перепад высот на участке памятника или -1, если место не годится
    private int monumentRelief(Kingdom k, Monument.Kind kind, int x, int z, int max) {
        int hw = kind.w() / 2 + 10, hd = kind.d() / 2 + 10;
        int r = (int) Math.hypot(hw, hd);
        if (!land(x, z)) return -1;
        for (Site s : sites) if (s.dist(x, z) < s.radius + r + 32) return -1;
        for (Monument m : monuments) if (m.dist(x, z) < r + Math.hypot(m.kind().w(), m.kind().d()) / 2 + 96) return -1;
        if (!climateFits(k.nation, x, z, false)) return -1;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -hw; dx <= hw; dx += 8) {
            for (int dz = -hd; dz <= hd; dz += 8) {
                int h = height(x + dx, z + dz);
                if (h <= sea + 1) return -1;
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
                if (hi - lo > max) return -1;
            }
        }
        if (tcw != null) {
            for (int dx = -hw - 12; dx <= hw + 12; dx += 5) {
                for (int dz = -hd - 12; dz <= hd + 12; dz += 5) {
                    if (bad(x + dx, z + dz) || rough(x + dx, z + dz)) return -1;
                }
            }
        }
        // по углам климат хотя бы не чужой
        for (int i = 0; i < 4; i++) {
            int px = x + ((i & 1) == 0 ? -hw : hw), pz = z + ((i & 2) == 0 ? -hd : hd);
            if (!climateFits(k.nation, px, pz, false)) return -1;
        }
        return hi - lo;
    }

    // дороги: ломаные из пар x, z и номер державы каждой
    public final List<int[]> roads = new ArrayList<>();
    public final List<Integer> roadKingdom = new ArrayList<>();
    public int roadFails;
    // чем кончился последний неудачный поиск: -1 пути нет вовсе, 1 кончился запас шагов
    private int lastSteps;
    private static final int RC = 32;

    // точка на оси у края земли поселения, обращённая к цели: туда выходит улица от ворот
    private int[] roadEnd(Site s, int tx, int tz) {
        int e = s.estLand();
        if (s.type == SiteType.CASTLE) return new int[]{s.x, s.z + e};
        int dx = tx - s.x, dz = tz - s.z;
        if (Math.abs(dx) > Math.abs(dz)) return new int[]{s.x + (dx > 0 ? e : -e), s.z};
        return new int[]{s.x, s.z + (dz > 0 ? e : -e)};
    }

    // дороги для мира, где план составлен до 0.5.0
    public void roadsFor(List<Kingdom> ks, List<Site> ss) {
        kingdoms.addAll(ks);
        sites.addAll(ss);
        roads();
    }

    // Мощёные дороги внутри державы: столица с городами, город с замками и деревнями.
    private void roads() {
        for (Site s : sites) {
            if (s.type == SiteType.RUIN) continue;
            Site to = null;
            if (s.type == SiteType.CITY) to = sites.get(kingdoms.get(s.kingdom).capital);
            else if (s.parent >= 0) to = sites.get(s.parent);
            if (to == null || to == s) continue;
            int[] a = roadEnd(s, to.x, to.z), b = roadEnd(to, s.x, s.z);
            int[] path = route(a[0], a[1], b[0], b[1], s, to);
            if (path == null) {
                dev.cld.kingdoms.KingdomsMod.LOG.info("Нет дороги: {} {} до {}, {} блоков, шагов поиска {}", s.type.key, s.name, to.name, (int) s.dist(to.x, to.z), lastSteps);
                roadFails++;
                continue;
            }
            roads.add(path);
            roadKingdom.add(s.kingdom);
        }
    }

    private boolean nearOther(int x, int z, Site a, Site b) {
        for (Site s : sites) {
            if (s == a || s == b) continue;
            if (s.dist(x, z) < s.land() + 24) return true;
        }
        return false;
    }

    // Поиск пути по сетке 32 блока: дорога обходит кручи и воду, через узкую воду идёт мостом.
    private int[] route(int ax, int az, int bx, int bz, Site from, Site to) {
        int sx = Math.floorDiv(ax, RC), sz = Math.floorDiv(az, RC), gx = Math.floorDiv(bx, RC), gz = Math.floorDiv(bz, RC);
        Map<Long, Double> cost = new HashMap<>();
        Map<Long, Long> prev = new HashMap<>();
        java.util.PriorityQueue<double[]> open = new java.util.PriorityQueue<>(Comparator.comparingDouble(n -> n[0]));
        long start = key(sx, sz), goal = key(gx, gz);
        cost.put(start, 0.0);
        open.add(new double[]{4 * Math.hypot(gx - sx, gz - sz), sx, sz, 0});
        int limit = 6000 + (int) (Math.hypot(gx - sx, gz - sz) * 80);
        boolean found = false;
        while (!open.isEmpty() && limit-- > 0) {
            double[] n = open.poll();
            int cx = (int) n[1], cz = (int) n[2];
            long k = key(cx, cz);
            if (n[3] > cost.get(k) + 1e-6) continue;
            if (k == goal) {
                found = true;
                break;
            }
            int h0 = height(cx * RC + RC / 2, cz * RC + RC / 2);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    int nx = cx + dx, nz = cz + dz;
                    int wx = nx * RC + RC / 2, wz = nz * RC + RC / 2;
                    long nk = key(nx, nz);
                    // у самого начала и конца чужую землю не проверяем: деревни одного города стоят тесно, и поиск не мог сделать ни шага
                    boolean ends = Math.max(Math.abs(nx - sx), Math.abs(nz - sz)) <= 3 || Math.max(Math.abs(nx - gx), Math.abs(nz - gz)) <= 3;
                    if (nk != goal && !ends && nearOther(wx, wz, from, to)) continue;
                    int h = height(wx, wz);
                    double d = dx != 0 && dz != 0 ? 1.4142 : 1;
                    int dh = Math.abs(h - h0);
                    // крутой подъём дорога берёт неохотно, но в горах иначе не пройти вовсе
                    // потолок цены низкий: иначе поиск сначала обходил всю равнину вокруг и тратил запас шагов, не дойдя до хребта
                    double c = d * (1 + Math.min(dh * dh / 24.0, 8));
                    // через реку дорога идёт мостом, через море и глубокое озеро не идёт
                    if (h < sea - 6) continue;
                    if (h < sea) c += d * 14;
                    double total = n[3] + c;
                    Double old = cost.get(nk);
                    if (old != null && old <= total) continue;
                    cost.put(nk, total);
                    prev.put(nk, k);
                    // оценка с запасом: поиск идёт к цели, а не расползается по всей округе
                    open.add(new double[]{total + 4 * Math.hypot(gx - nx, gz - nz), nx, nz, total});
                }
            }
        }
        lastSteps = found ? 0 : (open.isEmpty() ? -1 : 1);
        if (!found) return null;
        List<int[]> cells = new ArrayList<>();
        long k = goal;
        while (true) {
            cells.add(new int[]{(int) (k >> 32), (int) k});
            if (k == start) break;
            k = prev.get(k);
        }
        Collections.reverse(cells);
        // концы точно в точках выхода улиц, середина по центрам клеток, углы срезаны
        List<double[]> pts = new ArrayList<>();
        pts.add(new double[]{ax, az});
        for (int i = 1; i < cells.size() - 1; i++) pts.add(new double[]{cells.get(i)[0] * RC + RC / 2.0, cells.get(i)[1] * RC + RC / 2.0});
        pts.add(new double[]{bx, bz});
        List<double[]> smooth = new ArrayList<>();
        smooth.add(pts.get(0));
        for (int i = 0; i < pts.size() - 1; i++) {
            double[] p = pts.get(i), q = pts.get(i + 1);
            smooth.add(new double[]{p[0] * 0.75 + q[0] * 0.25, p[1] * 0.75 + q[1] * 0.25});
            smooth.add(new double[]{p[0] * 0.25 + q[0] * 0.75, p[1] * 0.25 + q[1] * 0.75});
        }
        smooth.add(pts.get(pts.size() - 1));
        int[] out = new int[smooth.size() * 2];
        for (int i = 0; i < smooth.size(); i++) {
            out[i * 2] = (int) Math.round(smooth.get(i)[0]);
            out[i * 2 + 1] = (int) Math.round(smooth.get(i)[1]);
        }
        return out;
    }

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    private boolean capitalsFar(int x, int z) {
        for (Kingdom k : kingdoms) {
            Site cap = sites.get(k.capital);
            if (cap.dist(x, z) < gap) return false;
        }
        return true;
    }

    private boolean foundKingdom(Cand c) {
        if (!capitalsFar(c.x, c.z)) return false;
        int[] p = settle(c.x, c.z, SiteType.CAPITAL);
        if (p == null || spawnDist(p[0], p[1]) < sdMin + coreRadius(SiteType.CAPITAL)) return false;
        if (!noOverlap(p[0], p[1], rCapital)) return false;
        if (!climateAround(c.nation, p[0], p[1], SiteType.CAPITAL, true)) return false;
        Kingdom k = new Kingdom();
        k.id = kingdoms.size();
        k.nation = c.nation;
        k.seed = rnd.nextLong();
        k.pack = c.nation.packs[Math.floorMod((int) (k.seed >>> 8), c.nation.packs.length)];
        k.name = Names.kingdom(c.nation, k.seed);
        for (int tries = 0; tries < 40 && kingdomNameTaken(k.name); tries++) k.name = Names.kingdom(c.nation, k.seed + tries + 1);
        int mark = sites.size();
        kingdoms.add(k);
        Site cap = add(k, SiteType.CAPITAL, p[0], p[1], -1);
        k.capital = cap.id;
        villages(k, cap);

        List<Site> towns = new ArrayList<>();
        towns.add(cap);
        for (int i = 0; i < nCities; i++) {
            Site city = null;
            for (int t = 0; t < 260 && city == null; t++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double d = cdMin + rnd.nextDouble() * (cdMax - cdMin);
                int x = cap.x + (int) (Math.cos(a) * d), z = cap.z + (int) (Math.sin(a) * d);
                if (spawnDist(x, z) < sdMin + 200 || !townsFar(x, z) || !foreignFar(k, x, z)) continue;
                if (!land(x, z)) continue;
                // первые попытки только в своём климате, потом в соседнем, в чужом никогда
                if (!climateFits(k, x, z, t < 110)) continue;
                int[] q = settle(x, z, SiteType.CITY);
                if (q == null || !noOverlap(q[0], q[1], rCity)) continue;
                // площадку могли сдвинуть в поисках ровной земли: климат проверяем там, где город встанет
                if (!climateAround(k.nation, q[0], q[1], SiteType.CITY, false)) continue;
                city = add(k, SiteType.CITY, q[0], q[1], -1);
            }
            if (city != null) {
                towns.add(city);
                villages(k, city);
            }
        }

        // столица без единого города это не королевство: место неудачное, ищем другое
        if (nCities > 0 && towns.size() < 2) {
            while (sites.size() > mark) sites.remove(sites.size() - 1);
            kingdoms.remove(kingdoms.size() - 1);
            return false;
        }

        for (int i = 0; i < nCastles; i++) {
            Site from = towns.get(rnd.nextInt(towns.size()));
            int bx = 0, bz = 0, best = Integer.MIN_VALUE;
            for (int t = 0; t < 90 && (t < 40 || best == Integer.MIN_VALUE); t++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double d = from.radius + rCastle + 300 + rnd.nextDouble() * 1400;
                int x = from.x + (int) (Math.cos(a) * d), z = from.z + (int) (Math.sin(a) * d);
                if (spawnDist(x, z) < sdMin || !noOverlap(x, z, rCastle + 100) || !foreignFar(k, x, z)) continue;
                if (!land(x, z) || !climateAround(k.nation, x, z, SiteType.CASTLE, t < 40)) continue;
                if (relief(x, z, SiteType.CASTLE) < 0) continue;
                int pr = prominence(x, z, coreRadius(SiteType.CASTLE) * 3);
                if (pr > best) {
                    best = pr;
                    bx = x;
                    bz = z;
                }
            }
            if (best > Integer.MIN_VALUE) add(k, SiteType.CASTLE, bx, bz, from.id);
        }

        if (rnd.nextDouble() < ruinChance) {
            for (int t = 0; t < 40; t++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double d = 1500 + rnd.nextDouble() * 2000;
                int x = cap.x + (int) (Math.cos(a) * d), z = cap.z + (int) (Math.sin(a) * d);
                if (spawnDist(x, z) < sdMin || !noOverlap(x, z, rCity / 2 + 60)) continue;
                if (relief(x, z, SiteType.RUIN) < 0) continue;
                // руины того же народа стоят в его климате
                if (t < 30 && !climateFits(k.nation, x, z, false)) continue;
                add(k, SiteType.RUIN, x, z, -1);
                break;
            }
        }
        return true;
    }

    private boolean kingdomNameTaken(String name) {
        for (Kingdom k : kingdoms) if (k.name.equals(name)) return true;
        for (Site s : sites) if (name.endsWith(" " + s.name)) return true;
        return false;
    }

    // до других городов и столиц не ближе нижней границы расстояния
    private boolean townsFar(int x, int z) {
        for (Site s : sites) {
            if ((s.type == SiteType.CAPITAL || s.type == SiteType.CITY) && s.dist(x, z) < cdMin) return false;
        }
        return true;
    }

    // чужие столицы не ближе половины разрыва между столицами
    private boolean foreignFar(Kingdom k, int x, int z) {
        for (Kingdom o : kingdoms) {
            if (o == k) continue;
            if (sites.get(o.capital).dist(x, z) < gap * 0.5) return false;
        }
        return true;
    }

    // Пустынная деревня в джунглях или северная в пустыне выглядит чужой. Строго: только климат своей нации.
    // Нестрого: годится и соседний климат (срединный), но не противоположный.
    private boolean climateFits(Kingdom k, int x, int z, boolean strict) {
        return climateFits(k.nation, x, z, strict);
    }

    // Климат всей площадки, а не одной точки: в центре как просили, а по краям хотя бы не чужой.
    // Пустынный замок, у которого половина двора в тайге, выглядит так же чужим, как целиком в тайге.
    private boolean climateAround(Nation nation, int x, int z, SiteType t, boolean strict) {
        if (!climateFits(nation, x, z, strict)) return false;
        int r = (int) (coreRadius(t) * 0.8);
        for (int i = 0; i < 4; i++) {
            int px = x + (i == 0 ? r : i == 1 ? -r : 0), pz = z + (i == 2 ? r : i == 3 ? -r : 0);
            Nation here = nationAt(px, pz, height(px, pz));
            // вода у края годится (порт), чужой климат нет
            if (here != null && !climateFits(nation, px, pz, false)) return false;
        }
        return true;
    }

    private boolean climateFits(Nation nation, int x, int z, boolean strict) {
        Nation here = nationAt(x, z, height(x, z));
        if (here == null) return false;
        if (here == nation) return true;
        if (strict) return false;
        // срединным годится всё, кроме пустыни и вечного снега
        if (nation == Nation.MIDLAND) {
            Holder<Biome> b = biomeAt(x, z, height(x, z));
            float temp = b.value().getBaseTemperature();
            return temp > 0.05f && here != Nation.DESERT;
        }
        if (here != Nation.MIDLAND) return false;
        if (nation == Nation.NORTH) {
            // северянам годится прохладный лес, но не тёплая равнина
            Holder<Biome> b = biomeAt(x, z, height(x, z));
            // тайга и ельники, но не тёмный лес и не березняк: там нет ни снега, ни хвои
            return b.value().getBaseTemperature() <= 0.4f && !b.is(BiomeTags.IS_SAVANNA) && !b.is(BiomeTags.IS_JUNGLE);
        }
        // пустынным годится открытая тёплая земля, но не лес и не джунгли
        if (nation == Nation.DESERT) {
            Holder<Biome> b = biomeAt(x, z, height(x, z));
            // равнина для песчаника тоже чужая: только сухая жаркая земля (саванна, бесплодные земли)
            return (b.value().getBaseTemperature() >= 1.5f || b.is(BiomeTags.IS_SAVANNA)) && !b.is(BiomeTags.IS_JUNGLE) && !b.is(BiomeTags.IS_FOREST);
        }
        return true;
    }

    private void villages(Kingdom k, Site town) {
        int n = vMin + rnd.nextInt(vMax - vMin + 1);
        // деревня это своя маленькая колония, поэтому стоит за границей территории города
        double lo = Math.max(vdMin, town.radius + rVillage + 40);
        double hi = Math.max(vdMax, lo + 300);
        for (int i = 0; i < n; i++) {
            // если рядом нет ровного места, ищем дальше, чтобы город не остался без деревень
            for (int t = 0; t < 150; t++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double far = hi + (t / 30) * 250;
                double d = lo + rnd.nextDouble() * (far - lo);
                int x = town.x + (int) (Math.cos(a) * d), z = town.z + (int) (Math.sin(a) * d);
                if (spawnDist(x, z) < sdMin || !noOverlap(x, z, rVillage)) continue;
                if (!land(x, z) || !climateAround(k.nation, x, z, SiteType.VILLAGE, t < 60)) continue;
                if (relief(x, z, SiteType.VILLAGE) < 0) continue;
                add(k, SiteType.VILLAGE, x, z, town.id);
                break;
            }
        }
    }
}
