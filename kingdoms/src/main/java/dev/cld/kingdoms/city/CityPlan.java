package dev.cld.kingdoms.city;

import dev.cld.kingdoms.Cfg;
import dev.cld.kingdoms.world.Kingdom;
import dev.cld.kingdoms.world.Site;
import dev.cld.kingdoms.world.SiteType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

// Раскладка поселения: стены, ворота, улицы и участки под постройки. Считается из сида поселения, в мир не пишется.
// Координаты местные: x на восток, z на юг, ноль в центре площади.
public final class CityPlan {
    // шаг улиц с востока на запад и поперечных
    static final int S = 60, C = 96;
    static final int ROW_DEPTH = 27;
    static final int MAX_DEPTH = 46;

    public static final int NONE = 0, ROAD = 1, PLAZA = 2, WALL = 3, TOWER = 4, GATE = 5, LOT = 6, FIELD = 7, PIER = 8, INNER_WALL = 9, INNER_GATE = 10, PATH = 11;

    public record Want(String hut, int level, String zone) {}

    // высота и вода по модели рельефа в мировых координатах
    public interface Ground {
        int h(int x, int z);

        boolean wet(int x, int z);
    }

    public static volatile Ground ground;
    // участки этой ступени роста выбираются по рельефу
    private boolean flatOnly;

    // ровно ли под прямоугольником с запасом в два блока: перепад до 10 и без воды
    private boolean level(int x0, int z0, int w, int d) {
        Ground g = ground;
        if (g == null) return true;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int i = 0; i <= 4; i++) {
            for (int j = 0; j <= 4; j++) {
                int x = site.x + x0 - 2 + (w + 3) * i / 4, z = site.z + z0 - 2 + (d + 3) * j / 4;
                if (g.wet(x, z)) return false;
                int h = g.h(x, z);
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        }
        return hi - lo <= 10;
    }

    public static final class Lot {
        public Packs.Bp bp;
        // уровень, до которого постройка вырастет
        public int level;
        // поворот по часовой, четверти
        public int rot;
        // местный угол с меньшими x и z, ширина по x, глубина по z
        public int x0, z0, w, d;
        // сторона входа после поворота: 0 юг, 1 запад, 2 север, 3 восток
        public int front;
        public String zone;

        public boolean hit(int lx, int lz, int margin) {
            return lx >= x0 - margin && lx < x0 + w + margin && lz >= z0 - margin && lz < z0 + d + margin;
        }

        public int cx() { return x0 + w / 2; }

        public int cz() { return z0 + d / 2; }
    }

    public record Field(int x0, int z0, int w, int d) {
        public boolean hit(int lx, int lz) { return lx >= x0 && lx < x0 + w && lz >= z0 && lz < z0 + d; }
    }

    public final Site site;
    public final Kingdom kingdom;
    public final int wall;
    // центр стены по z (у замка дворец стоит посередине стен, а площадь перед ним)
    public final int wcz;
    public final int inner, icz;
    // контур внешней стены и внутренней (кольцо или прямоугольник цитадели)
    public final Shape shape, innerShape;
    // у цитадели вместо ворот проём в южной стене
    private final boolean citadel;
    public final int plaza;
    public final int extent;
    // радиус земли: самая дальняя постройка, стена или поле и запас 16 блоков
    public final int land;
    // то же в мерке формы: контур земли на карте повторяет форму города
    public final double landGauge;
    public final int population;
    // участок замка короля или null
    public final Lot castle;
    public final List<Lot> lots = new ArrayList<>();
    public final List<Field> fields = new ArrayList<>();
    // ворота: местные x, z и ось 0 проезд вдоль z, 1 вдоль x
    public final List<int[]> gates = new ArrayList<>();
    public final List<int[]> innerGates = new ArrayList<>();
    public final List<double[]> towers = new ArrayList<>();
    public final List<Want> missing = new ArrayList<>();
    // пристань: сторона 1-4 или 0
    public final int port;

    private final Random rnd;

    public CityPlan(Site site, Kingdom kingdom, Packs.Index idx) {
        this(site, kingdom, idx, null);
    }

    // radii: радиусы вершин для контура по рельефу или null
    public CityPlan(Site site, Kingdom kingdom, Packs.Index idx, double[] radii) {
        this(site, kingdom, idx, radii, site.grow);
    }

    // сколько участков было до роста и сколько жителей он добавил
    public int baseLots, extraPop;
    // ступень роста, по которой посчитана раскладка
    public int grow;
    // до какого радиуса можно ставить посад: при росте шире
    private int bound;

    // grow: ступень роста (посад новой столицы), 0 обычное поселение. Участки роста идут в конец списка
    public CityPlan(Site site, Kingdom kingdom, Packs.Index idx, double[] radii, int grow) {
        this.grow = grow;
        this.site = site;
        this.bound = site.radius;
        this.kingdom = kingdom;
        this.rnd = new Random(site.seed);
        double scale = Cfg.SCALE.get();
        SiteType t = site.type;
        boolean walled = t != SiteType.VILLAGE && Cfg.WALLS.get();
        int core = (int) Math.round(site.radius * t.core * scale);
        this.population = population(t, scale);
        this.plaza = t == SiteType.CAPITAL ? 12 : t == SiteType.CITY ? 9 : t == SiteType.CASTLE ? 5 : 6;
        this.port = site.port;

        List<Want> wants = wants(t, scale, idx);
        Want hall = wants.remove(0);
        Packs.Bp hallBp = pickHall(idx, hall, t);

        // дворец: к северу от площади, входом на юг
        Lot palace = null;
        int palaceDepth = 0;
        if (hallBp != null) {
            palace = orient(hallBp, hall.level, 0, "palace");
            palace.x0 = -palace.w / 2;
            palace.z0 = -plaza - 2 - palace.d;
            palaceDepth = palace.d;
            lots.add(palace);
        } else {
            missing.add(hall);
        }
        // замок короля: к северу от площади воротами на юг, ратуша тогда стоит левее на главной улице.
        // Со стороны воды замок не ставим.
        Lot castle = null;
        if (palace != null && t == SiteType.CAPITAL && site.rev >= 1 && site.port != 3 && Cfg.ROYAL_CASTLE.get() && Castle.has(kingdom.nation)) {
            castle = new Lot();
            castle.level = 1;
            castle.rot = 2;
            castle.w = Castle.W;
            castle.d = Castle.D;
            castle.front = 0;
            castle.zone = "castle";
            castle.x0 = -castle.w / 2;
            castle.z0 = -plaza - 2 - castle.d;
            palace.x0 = castle.x0 - 6 - palace.w;
            palace.z0 = -3 - palace.d;
            lots.add(castle);
        }
        this.castle = castle;
        this.wcz = t == SiteType.CASTLE ? -(plaza + 2 + palaceDepth / 2) : 0;
        int kind = site.shape < 0 ? Shape.CIRCLE : site.shape;
        this.shape = Shape.of(kind, site.seed, site.form, t, site.port, radii);
        int need = t == SiteType.CASTLE ? Math.max(core, palaceDepth / 2 + plaza + 22) : core;
        if (castle != null) {
            // городская стена обходит замок с запасом при любой форме города
            for (int i = 0; i <= 8; i++) {
                double cx = castle.x0 + castle.w * i / 8.0, cz = castle.z0 - 2;
                double f = Math.max(0.5, shape.f(Math.atan2(cz, cx)));
                need = Math.max(need, (int) Math.ceil((Math.hypot(cx, cz) + 14) / f));
            }
            for (int i = 0; i <= 4; i++) {
                double cz = castle.z0 + castle.d * i / 4.0;
                double f = Math.max(0.5, shape.f(Math.atan2(cz, castle.x0)));
                need = Math.max(need, (int) Math.ceil((Math.hypot(castle.x0 - 2, cz) + 14) / f));
            }
            need = Math.min(need, site.radius - 30);
        }
        // у замка свои стены: второе кольцо и цитадель вокруг него не нужны
        boolean twoRings = castle == null && walled && palace != null && t == SiteType.CAPITAL && (kind == Shape.LEGACY || kind == Shape.DOUBLE);
        boolean box = castle == null && walled && palace != null && (kind == Shape.CITADEL || (kind == Shape.DOUBLE && t == SiteType.CASTLE));
        Shape in = Shape.of(Shape.CIRCLE, 0, t, 0, null);
        int inR = 0, inZ = 0;
        if (twoRings) {
            // оба кольца стен и площадь с одним центром, дворец целиком внутри малого кольца
            inR = Math.max((int) (need * 0.42), (int) Math.ceil(Math.hypot(plaza + 2 + palaceDepth, palace.w / 2.0)) + 8);
        } else if (box) {
            // цитадель: своя прямоугольная стена вокруг дворца, южная сторона идёт по краю площади
            double south = -plaza - 0.5, north = palace.z0 - 5;
            double a = palace.w / 2.0 + 5, b = (south - north) / 2;
            inZ = (int) Math.round((south + north) / 2);
            inR = (int) Math.ceil(Math.max(a, b));
            in = Shape.box(a / inR, b / inR);
            if (t == SiteType.CASTLE) need = Math.max(need, (int) Math.ceil(Math.hypot(a, b + Math.abs(inZ - wcz))) + 18);
        }
        this.inner = inR;
        this.icz = inZ;
        this.innerShape = in;
        this.citadel = box;
        this.wall = walled ? need : 0;
        int reach = walled ? wall : core;

        if (walled) {
            // ворота там, где главные улицы выходят к стене; со стороны воды ворот нет
            double[] dirs = {Math.PI / 2, -Math.PI / 2, 0, Math.PI};
            for (int i = 0; i < (t == SiteType.CASTLE ? 1 : 4); i++) {
                if (shape.openDir(dirs[i])) continue;
                double f = wall * shape.f(dirs[i]);
                int gx = (int) Math.round(Math.cos(dirs[i]) * f), gz = wcz + (int) Math.round(Math.sin(dirs[i]) * f);
                gates.add(new int[]{gx, gz, i < 2 ? 0 : 1});
            }
            if (twoRings) {
                innerGates.add(new int[]{0, icz + inner, 0});
                innerGates.add(new int[]{0, icz - inner, 0});
                innerGates.add(new int[]{inner, 0, 1});
                innerGates.add(new int[]{-inner, 0, 1});
            }
            // башни на углах, а на длинных и округлых участках примерно через 30 блоков
            List<double[]> spots = new ArrayList<>();
            for (double[] c : shape.corners) spots.add(new double[]{c[0] * wall, wcz + c[1] * wall});
            for (double[] c : shape.horns()) spots.add(new double[]{c[0] * wall, wcz + c[1] * wall});
            int n = Math.max(4, (int) Math.round(2 * Math.PI * wall * (1 + shape.max) / 2 / 30.0 / 4)) * 4;
            for (int i = 0; i < n; i++) {
                double a = (i + 0.5) * 2 * Math.PI / n;
                if (shape.openDir(a)) continue;
                double f = wall * shape.f(a);
                spots.add(new double[]{Math.cos(a) * f, wcz + Math.sin(a) * f});
            }
            for (double[] s : spots) {
                boolean ok = true;
                for (int[] g : gates) if (Math.hypot(s[0] - g[0], s[1] - g[1]) < 11) ok = false;
                for (double[] o : towers) if (Math.hypot(s[0] - o[0], s[1] - o[1]) < 14) ok = false;
                if (ok) towers.add(s);
            }
        }

        // ряды участков вдоль улиц запад-восток, от центра наружу
        List<int[]> rows = new ArrayList<>();
        int kMax = (int) (reach * shape.max) / S + 1, jMax = (int) (reach * shape.max) / C + 1;
        for (int k = -kMax; k <= kMax; k++) {
            for (int side = -1; side <= 1; side += 2) {
                for (int j = -jMax; j < jMax; j++) {
                    rows.add(new int[]{k, side, j});
                }
            }
        }
        int[] cursor = new int[rows.size()];
        rows.sort(Comparator.comparingDouble(r -> rowDist(r)));

        // сначала то, что должно стоять ближе к центру
        List<Want> inside = new ArrayList<>(), outside = new ArrayList<>();
        for (Want w : wants) (w.zone.equals("out") ? outside : inside).add(w);
        String[] order = {"noble", "market", "guard", "craft", "home"};
        List<Want> sorted = new ArrayList<>();
        for (String z : order) for (Want w : inside) if (w.zone.equals(z)) sorted.add(w);
        // здания по проектам скилла: храм и арена в столице, храм в городе, часовня в замке и деревне.
        // Встают первыми в своей части города, только в поселениях, которые ещё не начинали строить.
        if (site.rev >= 2 && Cfg.LANDMARKS.get() && t != SiteType.RUIN) {
            boolean big = t == SiteType.CAPITAL || t == SiteType.CITY;
            sorted.add(0, new Want(Landmark.PREFIX + (big ? "temple" : "chapel"), 1, big ? "noble" : "home"));
            if (t == SiteType.CAPITAL && Cfg.ARENA.get()) {
                int at = 0;
                while (at < sorted.size() && !sorted.get(at).zone.equals("guard")) at++;
                sorted.add(at, new Want(Landmark.PREFIX + "arena", 1, "guard"));
            }
            // сокровищница державы под охраной, рядом со стражей (ответ 61 анкеты механик)
            if (t == SiteType.CAPITAL && site.rev >= 3 && Cfg.TREASURY.get()) {
                int at = 0;
                while (at < sorted.size() && !sorted.get(at).zone.equals("guard")) at++;
                sorted.add(at, new Want(Landmark.PREFIX + "treasury", 1, "guard"));
            }
            // постоялый двор у рынка в городах и столицах (ответ 110 анкеты механик)
            if (big && site.rev >= 4 && Cfg.INN.get()) {
                int at = 0;
                while (at < sorted.size() && !sorted.get(at).zone.equals("market")) at++;
                sorted.add(at, new Want(Landmark.PREFIX + "tavern", 1, "market"));
            }
        }

        int variant = rnd.nextInt(1000);
        for (int pass = 0; pass < 2; pass++) {
            for (int wi = 0; wi < sorted.size(); wi++) {
                Want w = sorted.get(wi);
                if (w == null) continue;
                Packs.Bp bp = w.hut.startsWith(Landmark.PREFIX) ? Landmark.bp(w.hut) : idx.find(w.hut, w.level, variant + wi);
                if (bp == null) {
                    if (pass == 0) missing.add(w);
                    sorted.set(wi, null);
                    continue;
                }
                boolean placed = false;
                for (int ri = 0; ri < rows.size() && !placed; ri++) {
                    int[] row = rows.get(ri);
                    if (pass == 0 && !likes(w.zone, row, reach)) continue;
                    placed = placeInRow(bp, w, row, cursor, ri, reach);
                }
                if (placed) sorted.set(wi, null);
            }
        }
        // вдоль улиц дома стоят в один ряд, а за ними пустыри: добираем жилыми домами вразброс, в ряд и во второй линии
        int extra = !walled ? 0 : t == SiteType.CAPITAL ? 26 : t == SiteType.CITY ? 10 : 0;
        int filledFrom = lots.size();
        if (extra > 0) {
            List<Integer> spread = new ArrayList<>();
            for (int ri = 0; ri < rows.size(); ri++) spread.add(ri);
            java.util.Collections.shuffle(spread, rnd);
            for (int i = 0; i < extra; i++) {
                Want w = new Want("blockhutcitizen", 1 + i % 3, "home");
                Packs.Bp bp = idx.find(w.hut, w.level, variant + 100 + i);
                if (bp == null) break;
                for (int n = 0; n < spread.size(); n++) {
                    // каждый следующий дом начинает со следующего ряда списка
                    int ri = spread.get((i * 7 + n) % spread.size());
                    if (!likes("home", rows.get(ri), reach)) continue;
                    if (placeInRow(bp, w, rows.get(ri), cursor, ri, reach) || placeBehind(bp, w, rows.get(ri), reach)) break;
                }
            }
        }
        int filledCount = lots.size() - filledFrom;
        // кому не хватило места внутри стен, селится в посаде за стеной
        for (Want w : sorted) if (w != null) outside.add(w);
        // погост за стеной (ответ 113 анкеты механик)
        if (site.rev >= 5 && Cfg.GRAVES.get() && Cfg.LANDMARKS.get() && t != SiteType.RUIN) outside.add(0, new Want(Landmark.PREFIX + "graveyard", 1, "out"));
        // портовый склад с краном встаёт первым со стороны воды, рядом с пристанью
        if (port > 0 && site.rev >= 2 && Cfg.LANDMARKS.get() && Cfg.PORTS.get() && t != SiteType.RUIN) outside.add(0, new Want(Landmark.PREFIX + "harbor", 1, "out"));

        // за стенами: фермы, пастухи, лесорубы, рыбак, кладбище, посад. В деревне стен нет, дворы стоят сразу за домами
        int ring = walled ? reach + 16 : Math.max(plaza + 18, reach - 14);
        int lapStep = walled ? 34 : 16;
        double a0 = rnd.nextDouble() * Math.PI * 2;
        int slots = Math.max(8, (int) (2 * Math.PI * (ring + 14) / 34));
        int slot = 0;
        for (int wi = 0; wi < outside.size(); wi++) {
            Want w = outside.get(wi);
            Packs.Bp bp = w.hut.startsWith(Landmark.PREFIX) ? Landmark.bp(w.hut) : idx.find(w.hut, w.level, variant + wi);
            if (bp == null) {
                missing.add(w);
                continue;
            }
            boolean placed = false;
            for (int tries = 0; tries < slots * 3 && !placed; tries++, slot++) {
                int lap = slot / slots;
                double a = a0 + (slot % slots) * 2 * Math.PI / slots + lap * 0.09;
                // рыбак встаёт со стороны воды
                if ((w.hut.equals("blockhutfisherman") || w.hut.equals(Landmark.PREFIX + "harbor")) && port > 0 && tries < slots) {
                    double want = port == 1 ? Math.PI / 2 : port == 2 ? Math.PI : port == 3 ? -Math.PI / 2 : 0;
                    a = want + (tries - 1) * 0.35;
                }
                placed = placeOutside(bp, w, a, ring + lap * lapStep);
            }
            if (!placed) missing.add(w);
        }
        // добавочные дома идут в конец списка: номера прежних участков в уже начатых городах не сдвигаются
        List<Lot> filled = new ArrayList<>(lots.subList(filledFrom, filledFrom + filledCount));
        lots.removeAll(filled);
        lots.addAll(filled);
        this.baseLots = lots.size();
        // рост: новые дома, мастерские и дворы за прежним посадом, каждая ступень дальше от стен
        if (grow > 0 && t != SiteType.RUIN && t != SiteType.CAPITAL) {
            java.util.Set<String> have = new java.util.HashSet<>();
            for (Want w : wants) have.add(w.hut);
            bound = site.radius + site.room;
            int n = 0;
            for (int g = 1; g <= grow; g++) {
                flatOnly = site.growFlat > 0 && g >= site.growFlat;
                for (Want w : growth(t, g, have)) {
                    n++;
                    Packs.Bp bp = w.hut.startsWith(Landmark.PREFIX) ? Landmark.bp(w.hut) : idx.find(w.hut, w.level, variant + 300 + n);
                    if (bp == null) continue;
                    boolean placed = false;
                    int from = slot;
                    for (int tries = 0; tries < slots * (flatOnly ? 8 : 4) && !placed; tries++, slot++) {
                        int lap = slot / slots;
                        double a = a0 + (slot % slots) * 2 * Math.PI / slots + lap * 0.09;
                        placed = placeOutside(bp, w, a, ring + lap * lapStep);
                    }
                    if (!placed) {
                        // место не нашлось: следующая постройка ищет с того же круга, а не с дальнего
                        if (flatOnly) slot = from + 1;
                        continue;
                    }
                    if (w.hut.equals("blockhutcitizen")) extraPop += w.level;
                    if (w.hut.equals("blockhuttavern")) extraPop += 4;
                }
            }
        }
        int ext = Math.max((int) (reach * shape.max) + 40, Cfg.HIGHWAYS.get() ? site.estLand() + 6 : 0);
        for (Lot l : lots) {
            ext = Math.max(ext, Math.max(Math.abs(l.x0), Math.abs(l.x0 + l.w)) + 4);
            ext = Math.max(ext, Math.max(Math.abs(l.z0), Math.abs(l.z0 + l.d)) + 4);
        }
        for (Field f : fields) {
            ext = Math.max(ext, Math.max(Math.abs(f.x0), Math.abs(f.x0 + f.w)) + 2);
            ext = Math.max(ext, Math.max(Math.abs(f.z0), Math.abs(f.z0 + f.d)) + 2);
        }
        this.extent = Math.min(ext, site.radius + site.room - 2);
        double lg = reach + 12;
        for (Lot l : lots) for (int i = 0; i < 4; i++) lg = Math.max(lg, shape.gauge((i & 1) == 0 ? l.x0 : l.x0 + l.w, ((i & 2) == 0 ? l.z0 : l.z0 + l.d) - wcz));
        for (Field f : fields) for (int i = 0; i < 4; i++) lg = Math.max(lg, shape.gauge((i & 1) == 0 ? f.x0 : f.x0 + f.w, ((i & 2) == 0 ? f.z0 : f.z0 + f.d) - wcz));
        this.landGauge = lg + 16;
        double far = reach * shape.max + Math.abs(wcz) + 12;
        for (Lot l : lots) far = Math.max(far, Math.hypot(Math.max(Math.abs(l.x0), Math.abs(l.x0 + l.w)), Math.max(Math.abs(l.z0), Math.abs(l.z0 + l.d))));
        for (Field f : fields) far = Math.max(far, Math.hypot(Math.max(Math.abs(f.x0), Math.abs(f.x0 + f.w)), Math.max(Math.abs(f.z0), Math.abs(f.z0 + f.d))));
        this.land = Math.min(site.radius + site.room, (int) Math.ceil(far) + 16);
        if (t != SiteType.RUIN) layPaths();
    }

    // дорожки: у каждого дома обход вокруг (где у схемы вход, мы не знаем) и выход к ближайшей улице.
    // Улицы сходятся к площади, за стену дорожка может попасть только через ворота.
    private final java.util.HashSet<Long> paths = new java.util.HashSet<>();

    private static long pk(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    private boolean walkable(int lx, int lz) {
        int k = base(lx, lz);
        if (k == NONE || k == ROAD || k == PLAZA) return true;
        return (k == GATE || k == INNER_GATE) && road(lx, lz);
    }

    // чьи клетки дорожек: по номеру участка, и сколько участков держат клетку
    private final List<List<Long>> lotPaths = new ArrayList<>();

    private void lay(int lot, int x, int z) {
        long k = pk(x, z);
        paths.add(k);
        lotPaths.get(lot).add(k);
    }

    // дорожки только этого участка, местные x и z парами
    public int[] ownPaths(int lot) {
        if (lot < 0 || lot >= lotPaths.size()) return new int[0];
        java.util.LinkedHashSet<Long> own = new java.util.LinkedHashSet<>();
        for (long k : lotPaths.get(lot)) {
            int n = 0;
            for (int i = 0; i < lotPaths.size(); i++) if (i != lot && lotPaths.get(i).contains(k)) { n++; break; }
            if (n == 0) own.add(k);
        }
        int[] out = new int[own.size() * 2];
        int i = 0;
        for (long k : own) {
            out[i++] = (int) (k >> 32);
            out[i++] = (int) k;
        }
        return out;
    }

    // участок бросили: его дорожек в плане больше нет
    public void dropPaths(int lot) {
        int[] own = ownPaths(lot);
        for (int i = 0; i < own.length; i += 2) paths.remove(pk(own[i], own[i + 1]));
        if (lot >= 0 && lot < lotPaths.size()) lotPaths.get(lot).clear();
    }

    private void layPaths() {
        for (int li = 0; li < lots.size(); li++) {
            lotPaths.add(new ArrayList<>());
            if (site.skip.contains(li)) continue;
            Lot l = lots.get(li);
            for (int x = l.x0 - 1; x <= l.x0 + l.w; x++) {
                for (int z = l.z0 - 1; z <= l.z0 + l.d; z++) {
                    boolean ring = x == l.x0 - 1 || z == l.z0 - 1 || x == l.x0 + l.w || z == l.z0 + l.d;
                    if (ring && base(x, z) == NONE) lay(li, x, z);
                }
            }
        }
        // волна от всех улиц и площади по клеткам 2 на 2
        int r = extent / 2 + 1, n = r * 2 + 1;
        int[] dist = new int[n * n];
        java.util.Arrays.fill(dist, -1);
        boolean[] ok = new boolean[n * n];
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int lx = (i - r) * 2, lz = (j - r) * 2;
                ok[i * n + j] = walkable(lx, lz) && walkable(lx + 1, lz + 1) && walkable(lx + 1, lz) && walkable(lx, lz + 1);
                int k = base(lx, lz);
                if (ok[i * n + j] && (k == ROAD || k == PLAZA)) {
                    dist[i * n + j] = 0;
                    queue.add(i * n + j);
                }
            }
        }
        int[] di = {1, -1, 0, 0}, dj = {0, 0, 1, -1};
        while (!queue.isEmpty()) {
            int c = queue.poll(), i = c / n, j = c % n;
            for (int d = 0; d < 4; d++) {
                int a = i + di[d], b = j + dj[d];
                if (a < 0 || b < 0 || a >= n || b >= n || !ok[a * n + b] || dist[a * n + b] >= 0) continue;
                dist[a * n + b] = dist[c] + 1;
                queue.add(a * n + b);
            }
        }
        for (int li = 0; li < lots.size(); li++) {
            if (site.skip.contains(li)) continue;
            Lot l = lots.get(li);
            // от обхода дома к улице идём с той клетки, откуда ближе всего
            int best = -1;
            for (int x = l.x0 - 2; x <= l.x0 + l.w + 1; x += 2) {
                for (int z = l.z0 - 2; z <= l.z0 + l.d + 1; z += 2) {
                    boolean ring = x <= l.x0 - 1 || z <= l.z0 - 1 || x >= l.x0 + l.w || z >= l.z0 + l.d;
                    if (!ring) continue;
                    int i = Math.floorDiv(x, 2) + r, j = Math.floorDiv(z, 2) + r;
                    if (i < 0 || j < 0 || i >= n || j >= n || dist[i * n + j] < 0) continue;
                    if (best < 0 || dist[i * n + j] < dist[best]) best = i * n + j;
                }
            }
            int c = best;
            while (c >= 0 && dist[c] > 0) {
                int i = c / n, j = c % n;
                int lx = (i - r) * 2, lz = (j - r) * 2;
                lay(li, lx, lz);
                lay(li, lx + 1, lz);
                lay(li, lx, lz + 1);
                lay(li, lx + 1, lz + 1);
                int next = -1;
                for (int d = 0; d < 4; d++) {
                    int a = i + di[d], b = j + dj[d];
                    if (a < 0 || b < 0 || a >= n || b >= n || dist[a * n + b] < 0) continue;
                    if (dist[a * n + b] < dist[c] && (next < 0 || dist[a * n + b] < dist[next])) next = a * n + b;
                }
                c = next;
            }
        }
    }

    public int kind(int lx, int lz) {
        int k = base(lx, lz);
        return k == NONE && paths.contains(pk(lx, lz)) ? PATH : k;
    }

    private double rowDist(int[] row) {
        double z = row[0] * S + row[1] * (3 + ROW_DEPTH / 2.0);
        double x = row[2] * C + C / 2.0;
        return Math.hypot(x, z - wcz * 0.5);
    }

    private boolean likes(String zone, int[] row, int reach) {
        double z = row[0] * S + row[1] * 14.0;
        double x = row[2] * C + C / 2.0;
        double r = rad((int) x, (int) z);
        boolean inInner = inner > 0 && innerOff(x, z) < 0;
        switch (zone) {
            case "noble": return inner > 0 ? inInner : r < reach * 0.55;
            case "market": return r < reach * 0.7 && (inner == 0 || !inInner) && z <= S;
            case "craft": return x > 0 && (inner == 0 || !inInner);
            case "guard": return r > reach * 0.5;
            default: return inner == 0 || !inInner;
        }
    }

    private Lot orient(Packs.Bp bp, int level, int front, String zone) {
        Lot l = new Lot();
        l.bp = bp;
        l.level = level;
        l.rot = Math.floorMod(front - bp.front(), 4);
        l.front = front;
        l.w = (l.rot & 1) == 0 ? bp.sx() : bp.sz();
        l.d = (l.rot & 1) == 0 ? bp.sz() : bp.sx();
        l.zone = zone;
        return l;
    }

    private boolean placeInRow(Packs.Bp bp, Want w, int[] row, int[] cursor, int ri, int reach) {
        int k = row[0], side = row[1], j = row[2];
        // северный ряд смотрит на юг, южный на север
        int front = side < 0 ? 0 : 2;
        Lot l = orient(bp, w.level, front, w.zone);
        if (l.d > ROW_DEPTH) {
            // слишком глубокая постройка встаёт боком
            Lot side2 = orient(bp, w.level, front + 1, w.zone);
            if (side2.d < l.d) l = side2;
            // большие здания высоких уровней глубже ряда: они занимают часть соседнего ряда, наложения ловит fits
            if (l.d > MAX_DEPTH) return false;
        }
        int segLo = j * C + (j == 0 ? 4 : 3), segHi = (j + 1) * C - (j == -1 ? 4 : 3);
        int half = k == 0 ? 2 : 1;
        int zs = k * S;
        l.z0 = side < 0 ? zs - half - 1 - l.d : zs + half + 2;
        // участки идут от центра наружу
        boolean outward = j >= 0;
        // место в ряду занимает только поставленное здание: неудачная примерка большого дома ряд не съедает
        int used = cursor[ri];
        for (int tries = 0; tries < 40; tries++) {
            l.x0 = outward ? segLo + used : segHi - used - l.w;
            if (l.x0 < segLo || l.x0 + l.w > segHi) return false;
            if (fits(l, reach)) {
                if (tries == 0) cursor[ri] = used + l.w + 2;
                lots.add(l);
                return true;
            }
            used += 4;
        }
        return false;
    }

    // вторая линия: дом в глубине квартала, за домами у улицы
    private boolean placeBehind(Packs.Bp bp, Want w, int[] row, int reach) {
        int k = row[0], side = row[1], j = row[2];
        Lot l = orient(bp, w.level, side < 0 ? 0 : 2, w.zone);
        if (l.d > 14) return false;
        int segLo = j * C + (j == 0 ? 4 : 3), segHi = (j + 1) * C - (j == -1 ? 4 : 3);
        int zs = k * S;
        l.z0 = side < 0 ? zs - 2 - ROW_DEPTH : zs + 2 + ROW_DEPTH - l.d;
        int start = rnd.nextInt(5) * 4;
        for (int used = start; used < C; used += 4) {
            l.x0 = j >= 0 ? segLo + used : segHi - used - l.w;
            if (l.x0 < segLo || l.x0 + l.w > segHi) return false;
            if (fits(l, reach)) {
                lots.add(l);
                return true;
            }
        }
        return false;
    }

    private boolean fits(Lot l, int reach) {
        int[][] corners = {{l.x0, l.z0}, {l.x0 + l.w, l.z0}, {l.x0, l.z0 + l.d}, {l.x0 + l.w, l.z0 + l.d}};
        int in = 0;
        for (int[] c : corners) {
            if (shape.off(c[0], c[1] - wcz, reach) > -(wall > 0 ? 7 : 0)) return false;
            if (inner > 0) {
                double o = innerOff(c[0], c[1]);
                if (Math.abs(o) < 6) return false;
                if (o < 0) in++;
            }
        }
        if (inner > 0 && in != 0 && in != 4) return false;
        // площадь и дворец
        if (l.hit(0, 0, plaza + 1) || overlap(l.x0, l.z0, l.w, l.d, -plaza - 1, -plaza - 1, plaza * 2 + 2, plaza * 2 + 2)) return false;
        for (Lot o : lots) if (overlap(l.x0, l.z0, l.w, l.d, o.x0 - 2, o.z0 - 2, o.w + 4, o.d + 4)) return false;
        // главные улицы
        if (overlap(l.x0, l.z0, l.w, l.d, -3, -10000, 6, 20000)) return false;
        return true;
    }

    private static boolean overlap(int ax, int az, int aw, int ad, int bx, int bz, int bw, int bd) {
        return ax < bx + bw && ax + aw > bx && az < bz + bd && az + ad > bz;
    }

    private boolean placeOutside(Packs.Bp bp, Want w, double a, int ring) {
        double cos = Math.cos(a), sin = Math.sin(a);
        // вход смотрит на город
        int front = Math.abs(cos) > Math.abs(sin) ? (cos > 0 ? 1 : 3) : (sin > 0 ? 2 : 0);
        Lot l = orient(bp, w.level, front, w.zone);
        // со стороны воды посада нет
        if (shape.openDir(a)) return false;
        double r = ring * shape.f(a) + Math.max(l.w, l.d) / 2.0 + 2;
        int cx = (int) Math.round(cos * r), cz = wcz + (int) Math.round(sin * r);
        l.x0 = cx - l.w / 2;
        l.z0 = cz - l.d / 2;
        // не на дорогах от ворот
        if (overlap(l.x0, l.z0, l.w, l.d, -7, -10000, 14, 20000) || overlap(l.x0, l.z0, l.w, l.d, -10000, -7, 20000, 14)) return false;
        if (Math.hypot(Math.abs(cx) + l.w / 2.0, Math.abs(cz) + l.d / 2.0) > bound - 8) return false;
        for (Lot o : lots) if (overlap(l.x0, l.z0, l.w, l.d, o.x0 - 3, o.z0 - 3, o.w + 6, o.d + 6)) return false;
        for (Field f : fields) if (overlap(l.x0, l.z0, l.w, l.d, f.x0 - 2, f.z0 - 2, f.w + 4, f.d + 4)) return false;
        if (flatOnly && !level(l.x0, l.z0, l.w, l.d)) return false;
        Field field = null;
        if (w.hut.equals("blockhutfarmer") && Cfg.FIELDS.get()) {
            // поле дальше от города, сразу за фермой
            int fw = 11, fd = 11;
            int fx = cx + (int) Math.round(cos * (Math.max(l.w, l.d) / 2.0 + 9)) - fw / 2;
            int fz = cz + (int) Math.round(sin * (Math.max(l.w, l.d) / 2.0 + 9)) - fd / 2;
            if (overlap(fx, fz, fw, fd, l.x0 - 1, l.z0 - 1, l.w + 2, l.d + 2)) {
                fx += (int) Math.round(cos * 6);
                fz += (int) Math.round(sin * 6);
            }
            for (Lot o : lots) if (overlap(fx, fz, fw, fd, o.x0 - 2, o.z0 - 2, o.w + 4, o.d + 4)) return false;
            for (Field f : fields) if (overlap(fx, fz, fw, fd, f.x0 - 2, f.z0 - 2, f.w + 4, f.d + 4)) return false;
            if (flatOnly && !level(fx, fz, fw, fd)) return false;
            field = new Field(fx, fz, fw, fd);
        }
        lots.add(l);
        if (field != null) fields.add(field);
        return true;
    }

    private int population(SiteType t, double scale) {
        int lo, hi;
        switch (t) {
            case CAPITAL -> { lo = Cfg.POP_CAPITAL_MIN.get(); hi = Cfg.POP_CAPITAL_MAX.get(); }
            case CITY -> { lo = Cfg.POP_CITY_MIN.get(); hi = Cfg.POP_CITY_MAX.get(); }
            case CASTLE -> { lo = Cfg.POP_CASTLE_MIN.get(); hi = Cfg.POP_CASTLE_MAX.get(); }
            default -> { lo = Cfg.POP_VILLAGE_MIN.get(); hi = Cfg.POP_VILLAGE_MAX.get(); }
        }
        hi = Math.max(lo, hi);
        int pop = lo + rnd.nextInt(hi - lo + 1);
        return Math.max(4, (int) Math.round(pop * scale));
    }

    private Packs.Bp pickHall(Packs.Index idx, Want hall, SiteType t) {
        // у замка ратуша-крепость, если в наборе есть такой вариант
        Packs.Bp first = null;
        for (int v = 0; v < 4; v++) {
            Packs.Bp b = idx.find(hall.hut, hall.level, v);
            if (b == null) break;
            if (first == null) first = b;
            boolean castle = t == SiteType.CASTLE || t == SiteType.CAPITAL;
            if (b.alt() == castle) return b;
        }
        return first;
    }

    // что добавляет ступень роста: жильё всегда, остальное только то, чего в поселении ещё нет
    private List<Want> growth(SiteType t, int g, java.util.Set<String> have) {
        List<Want> l = new ArrayList<>();
        String[][] once = {
                {"tavern", "warehouse", "baker", "cook", "deliveryman"},
                {"library", "school", "sawmill", "stonemason", "smeltery"},
                {"hospital", "fletcher", "glassblower", "archery", "graveyard"}};
        String[] herd = {"shepherd", "cowboy", "chickenherder"};
        int at = Math.min(g, once.length) - 1;
        add(l, "citizen", 3, Math.min(2 + g, 4), "out");
        for (String h : once[at]) {
            if (have.add("blockhut" + h)) add(l, h, 1, 2, "out");
        }
        // у замка и деревни был только малый храм: новой столице ставим большой
        if (g == 2 && t != SiteType.CITY && site.rev >= 2 && Cfg.LANDMARKS.get()) l.add(new Want(Landmark.PREFIX + "temple", 1, "out"));
        add(l, "guardtower", 1, 3, "out");
        add(l, "citizen", 3, Math.min(1 + g, 3), "out");
        add(l, "farmer", 1, 2, "out");
        add(l, herd[(g - 1) % herd.length], 1, 2, "out");
        return l;
    }

    private static void add(List<Want> l, String hut, int n, int level, String zone) {
        for (int i = 0; i < n; i++) l.add(new Want("blockhut" + hut, level, zone));
    }

    // что строим: первая запись ратуша. Жилья столько, чтобы хватило на всех жителей.
    private List<Want> wants(SiteType t, double scale, Packs.Index idx) {
        List<Want> l = new ArrayList<>();
        switch (t) {
            case CAPITAL -> {
                add(l, "townhall", 1, 5, "palace");
                add(l, "university", 1, 4, "noble");
                add(l, "library", 1, 4, "noble");
                add(l, "school", 1, 3, "noble");
                add(l, "hospital", 1, 4, "noble");
                add(l, "enchanter", 1, 3, "noble");
                add(l, "alchemist", 1, 3, "noble");
                add(l, "citizen", 3, 5, "noble");
                add(l, "tavern", 1, 3, "market");
                add(l, "warehouse", 1, 5, "market");
                add(l, "deliveryman", 3, 4, "market");
                add(l, "cook", 1, 4, "market");
                add(l, "baker", 1, 3, "market");
                add(l, "kitchen", 1, 3, "market");
                add(l, "guardtower", 6, 4, "guard");
                add(l, "barracks", 1, 3, "guard");
                add(l, "archery", 1, 3, "guard");
                add(l, "combatacademy", 1, 3, "guard");
                add(l, "builder", 2, 5, "craft");
                add(l, "blacksmith", 1, 4, "craft");
                add(l, "sawmill", 1, 4, "craft");
                add(l, "stonemason", 1, 4, "craft");
                add(l, "smeltery", 1, 4, "craft");
                add(l, "glassblower", 1, 3, "craft");
                add(l, "fletcher", 1, 3, "craft");
                add(l, "mechanic", 1, 3, "craft");
                add(l, "dyer", 1, 2, "craft");
                add(l, "crusher", 1, 3, "craft");
                add(l, "sifter", 1, 3, "craft");
                add(l, "stonesmeltery", 1, 3, "craft");
                add(l, "concretemixer", 1, 2, "craft");
                add(l, "farmer", 3, 4, "out");
                add(l, "fisherman", 1, 3, "out");
                add(l, "lumberjack", 2, 4, "out");
                add(l, "miner", 1, 4, "out");
                add(l, "shepherd", 1, 3, "out");
                add(l, "cowboy", 1, 3, "out");
                add(l, "chickenherder", 1, 3, "out");
                add(l, "swineherder", 1, 3, "out");
                add(l, "composter", 1, 3, "out");
                add(l, "florist", 1, 2, "out");
                add(l, "plantation", 1, 3, "out");
                add(l, "beekeeper", 1, 2, "out");
                add(l, "graveyard", 1, 3, "out");
                add(l, "mysticalsite", 1, 3, "out");
            }
            case CITY -> {
                add(l, "townhall", 1, 4, "palace");
                add(l, "library", 1, 3, "noble");
                add(l, "school", 1, 2, "noble");
                add(l, "hospital", 1, 3, "noble");
                add(l, "tavern", 1, 2, "market");
                add(l, "warehouse", 1, 4, "market");
                add(l, "deliveryman", 2, 3, "market");
                add(l, "cook", 1, 3, "market");
                add(l, "baker", 1, 2, "market");
                add(l, "guardtower", 4, 3, "guard");
                add(l, "archery", 1, 2, "guard");
                add(l, "builder", 1, 4, "craft");
                add(l, "blacksmith", 1, 3, "craft");
                add(l, "sawmill", 1, 3, "craft");
                add(l, "stonemason", 1, 3, "craft");
                add(l, "smeltery", 1, 3, "craft");
                add(l, "fletcher", 1, 2, "craft");
                add(l, "glassblower", 1, 2, "craft");
                add(l, "farmer", 2, 3, "out");
                add(l, "fisherman", 1, 2, "out");
                add(l, "lumberjack", 1, 3, "out");
                add(l, "miner", 1, 3, "out");
                add(l, "shepherd", 1, 2, "out");
                add(l, "cowboy", 1, 2, "out");
                add(l, "chickenherder", 1, 2, "out");
                add(l, "composter", 1, 2, "out");
                add(l, "graveyard", 1, 2, "out");
            }
            case CASTLE -> {
                add(l, "townhall", 1, 3, "palace");
                add(l, "guardtower", 4, 4, "guard");
                add(l, "barracks", 1, 2, "guard");
                add(l, "combatacademy", 1, 2, "guard");
                add(l, "cook", 1, 2, "market");
                add(l, "blacksmith", 1, 2, "craft");
                add(l, "builder", 1, 2, "craft");
                add(l, "farmer", 1, 2, "out");
                add(l, "lumberjack", 1, 2, "out");
            }
            default -> {
                add(l, "townhall", 1, 1, "palace");
                add(l, "builder", 1, 1, "craft");
                add(l, "farmer", 2, 2, "out");
                add(l, "lumberjack", 1, 1, "out");
                String[] herd = {"shepherd", "cowboy", "chickenherder", "swineherder"};
                add(l, herd[rnd.nextInt(herd.length)], 1, 1, "out");
            }
        }
        // при меньшем размере убираем часть построек с конца списков, ратуша остаётся
        if (scale < 0.99) {
            List<Want> kept = new ArrayList<>();
            Random r = new Random(site.seed ^ 77);
            for (int i = 0; i < l.size(); i++) {
                Want w = l.get(i);
                boolean must = i == 0 || w.hut.equals("blockhutbuilder") || w.hut.equals("blockhutfarmer") || w.hut.equals("blockhutcook") || w.hut.equals("blockhutwarehouse");
                if (must || r.nextDouble() < scale) kept.add(w);
            }
            l = kept;
        }
        // жильё: в доме уровня N живёт N жителей
        int homeLevel = t == SiteType.CAPITAL ? 5 : t == SiteType.CITY ? 4 : t == SiteType.CASTLE ? 3 : 2;
        int beds = 0;
        for (Want w : l) if (w.hut.equals("blockhutcitizen")) beds += w.level;
        // в таверне живут ещё четверо
        for (Want w : l) if (w.hut.equals("blockhuttavern")) beds += 4;
        while (beds < population) {
            l.add(new Want("blockhutcitizen", homeLevel, "home"));
            beds += homeLevel;
        }
        return l;
    }

    // что стоит в местной точке: дорога, стена, участок
    private int base(int lx, int lz) {
        if (wall > 0) {
            for (int[] g : gates) {
                if (Math.abs(lx - g[0]) <= 6 && Math.abs(lz - g[1]) <= 6) return GATE;
            }
            for (double[] t : towers) {
                double d = Math.hypot(lx - t[0], lz - t[1]);
                if (d <= 4.6) return TOWER;
            }
            if (Math.abs(wallOff(lx, lz)) <= 1.6 && !shape.openAt(lx, lz - wcz)) return WALL;
        }
        if (inner > 0) {
            for (int[] g : innerGates) {
                if (Math.abs(lx - g[0]) <= 5 && Math.abs(lz - g[1]) <= 5) return INNER_GATE;
            }
            // в южной стене цитадели проём к площади
            boolean doorway = citadel && Math.abs(lx) <= 3 && lz > icz;
            if (Math.abs(innerOff(lx, lz)) <= 1.1 && !doorway) return INNER_WALL;
        }
        for (Lot l : lots) if (l.hit(lx, lz, 0)) return LOT;
        if (Math.abs(lx) <= plaza && Math.abs(lz) <= plaza) return PLAZA;
        for (Field f : fields) if (f.hit(lx, lz)) return FIELD;
        return road(lx, lz) ? ROAD : NONE;
    }

    private boolean road(int lx, int lz) {
        int reach = wall > 0 ? wall : (int) Math.round(site.radius * site.type.core * Cfg.SCALE.get());
        double r = rad(lx, lz);
        int out = wall > 0 ? 44 : 14;
        // улицы от ворот идут до края земли поселения: там их встречает дорога из другого поселения
        int edge = Cfg.HIGHWAYS.get() ? Math.min(site.radius, (int) Math.round(site.radius * site.type.core * Cfg.SCALE.get()) + 60) + 4 : 0;
        int south = (int) (reach * shape.f(Math.PI / 2)), north = (int) (reach * shape.f(-Math.PI / 2));
        int east = (int) (reach * shape.f(0)), west = (int) (reach * shape.f(Math.PI));
        // проспект север-юг: на юг от площади за ворота, на север за дворцом
        if (Math.abs(lx) <= 2) {
            Lot palace = castle != null ? castle : lots.isEmpty() ? null : lots.get(0);
            int northEnd = palace != null && ("palace".equals(palace.zone) || palace == castle) ? palace.z0 - 3 : -plaza;
            if (lz > 0 && lz <= Math.max(wcz + south + out, edge)) return true;
            if (site.type != SiteType.CASTLE && lz < northEnd && lz >= Math.min(wcz - north - out, -edge)) return true;
        }
        if (site.type == SiteType.CASTLE) {
            // во дворе замка только улица перед дворцом
            return Math.abs(lz) <= 2 && r < reach - 4;
        }
        // главная улица запад-восток
        if (Math.abs(lz) <= 2 && lx <= Math.max(east + out, edge) && lx >= Math.min(-west - out, -edge)) return true;
        if (r > reach - 6) return false;
        if (shape.kind == Shape.MAZE) return lane(lx, lz);
        int kz = Math.floorMod(lz + S / 2, S) - S / 2;
        if (Math.abs(kz) <= 1) return true;
        int jx = Math.floorMod(lx + C / 2, C) - C / 2;
        return Math.abs(jx) <= 1;
    }

    private int mix(int a, int b, int salt) {
        long h = site.seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (int) (h & 0x7fffffff);
    }

    // лабиринт: узкие переулки в два блока, каждый отрезок сдвинут вбок, часть отрезков обрывается тупиком
    private boolean lane(int lx, int lz) {
        int seg = 20;
        int row = Math.floorDiv(lz + S / 2, S), cx = Math.floorDiv(lx, seg);
        int shift = mix(row, cx, 1) % 9 - 4;
        int kz = Math.floorMod(lz + S / 2, S) - S / 2 - shift;
        if ((kz == 0 || kz == 1) && mix(row, cx, 2) % 5 != 0) return true;
        // стык соседних отрезков, чтобы переулок не рвался на сдвиге
        if (Math.floorMod(lx, seg) <= 1) {
            int prev = mix(row, cx - 1, 1) % 9 - 4;
            int z0 = Math.floorMod(lz + S / 2, S) - S / 2;
            if (z0 >= Math.min(shift, prev) && z0 <= Math.max(shift, prev) + 1 && mix(row, cx, 2) % 5 != 0 && mix(row, cx - 1, 2) % 5 != 0) return true;
        }
        int col = Math.floorDiv(lx + C / 2, C), cz = Math.floorDiv(lz, seg);
        int shiftX = mix(col, cz, 3) % 9 - 4;
        int jx = Math.floorMod(lx + C / 2, C) - C / 2 - shiftX;
        if ((jx == 0 || jx == 1) && mix(col, cz, 4) % 4 != 0) return true;
        if (Math.floorMod(lz, seg) <= 1) {
            int prev = mix(col, cz - 1, 3) % 9 - 4;
            int x0 = Math.floorMod(lx + C / 2, C) - C / 2;
            return x0 >= Math.min(shiftX, prev) && x0 <= Math.max(shiftX, prev) + 1 && mix(col, cz, 4) % 4 != 0 && mix(col, cz - 1, 4) % 4 != 0;
        }
        return false;
    }

    // радиус круга, на границе которого лежала бы точка: по нему считается, внутри стены она или снаружи
    public double rad(int lx, int lz) { return shape.gauge(lx, lz - wcz); }

    // расстояние в блоках до внешней и внутренней стены, внутри отрицательное
    public double wallOff(double lx, double lz) { return shape.off(lx, lz - wcz, wall > 0 ? wall : Math.round(site.radius * site.type.core * Cfg.SCALE.get())); }

    public double innerOff(double lx, double lz) { return innerShape.off(lx, lz - icz, inner); }

    // контур земли поселения в мире: пары x, z
    public int[] outline() {
        List<double[]> pts = shape.outline(landGauge, 48);
        int[] out = new int[pts.size() * 2];
        for (int i = 0; i < pts.size(); i++) {
            out[i * 2] = site.x + (int) Math.round(pts.get(i)[0]);
            out[i * 2 + 1] = site.z + wcz + (int) Math.round(pts.get(i)[1]);
        }
        return out;
    }

    public int toLocalX(int wx) { return wx - site.x; }

    public int toLocalZ(int wz) { return wz - site.z; }
}
