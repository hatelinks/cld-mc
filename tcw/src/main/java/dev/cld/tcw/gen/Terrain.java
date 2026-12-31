package dev.cld.tcw.gen;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Итоговая высота поверхности: крупный рельеф + эрозия + скалы + долины рек, и где стоит вода. */
public final class Terrain {
    public static final int WATER_NONE = 0, WATER_OCEAN = 1, WATER_RIVER = 2, WATER_LAKE = 3;

    /** Насколько дно у берега может быть ниже, чем крупный рельеф под озером. */
    static final double LAKE_SLACK = 8, LEVEE = 10, SPRING = 3.2;
    static final int CACHE = Integer.getInteger("tcw.hydroCache", 6);
    public final Macro macro;
    public final Caves caves;
    public final Rocks rocks;
    public final Islands islands;
    // только для мира End Sea (opt.endSea()), иначе null
    public final Archipelago arch;
    // острова Края (свой Край в обоих типах мира)
    public final EndLands end;
    // острова в открытом океане и полярное море
    public final SeaIsles sea;
    public final Polar polar;
    // провальный лес, лес столбов, каньоны
    public final Lands lands;
    final long seed;
    final Simplex fine, rough, meanderA, meanderB, snowN, glacN;
    // мелкие извилины ручьёв поверх общих извилин рек
    final Simplex wigA, wigB;
    static final double WIG = 5, WIG_S = 28;
    private final Map<Long, CompletableFuture<Hydro>> hydros = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CompletableFuture<Hydro>> e) { return size() > cacheSize; }
    };

    public final Options opt;
    /** Сколько континентов держать в памяти: при маленьких континентах их в поле зрения больше. */
    private final int cacheSize;

    public Terrain(long seed) { this(seed, Options.DEFAULT); }

    public Terrain(long seed, Options opt) {
        this.seed = seed;
        this.opt = opt;
        cacheSize = Math.max(CACHE, (int) Math.ceil(CACHE * Math.pow(14000 / opt.cs(), 2)));
        macro = new Macro(seed, opt);
        long s = seed * 0xD1B54A32D192ED03L;
        fine = new Simplex(s + 1); rough = new Simplex(s + 2); meanderA = new Simplex(s + 3); meanderB = new Simplex(s + 4);
        wigA = new Simplex(s + 9301); wigB = new Simplex(s + 9302);
        snowN = new Simplex(s + 5);
        glacN = new Simplex(s + 6);
        caves = new Caves(this);
        rocks = new Rocks(this);
        islands = new Islands(this);
        arch = opt.endSea() ? new Archipelago(seed) : null;
        end = new EndLands(seed);
        sea = new SeaIsles(macro, seed);
        polar = new Polar(seed);
        lands = new Lands(seed, this);
        tarns = opt.endSea() ? null : new Tarns(this);
    }

    public long seed() { return seed; }

    // End Sea: низ острова в столбце или +бесконечность, если тут пустота
    public double isleBottom(Column c, double x, double z) {
        double b = c.isle;
        if (Double.isNaN(b)) {
            double e = arch.edge(x, z, c.height);
            // острова в океане и полярные островки висят целиком, без маски архипелага
            if ((c.sea.isle != null || c.islet) && c.height > Macro.SEA + 3) e = Math.max(e, (c.height - Macro.SEA - 3) * 0.01);
            c.isle = b = e > 0 ? arch.bottom(x, z, c.height, e) : Double.POSITIVE_INFINITY;
        }
        return b;
    }

    // Фоновые потоки (низкий приоритет: план королевств, cld_far) кладут реки в свой кэш и не выталкивают
    // материки, нужные генерации чанков (замер 31.12: план королевств перебирал материки, кэш на 6 мест
    // пустел, а генерация ждала пересчёта рек по 30 с)
    private final Map<Long, CompletableFuture<Hydro>> side = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CompletableFuture<Hydro>> e) { return size() > cacheSize; }
    };

    static boolean background() { return Thread.currentThread().getPriority() < Thread.NORM_PRIORITY; }

    public Hydro hydro(int ci, int cj) {
        if (!macro.landCell(ci, cj)) return null;
        long key = ((long) ci << 32) ^ (cj & 0xffffffffL);
        CompletableFuture<Hydro> f, mine = null;
        boolean bg = background();
        synchronized (hydros) {
            f = hydros.get(key);
            if (f == null) {
                synchronized (side) {
                    f = bg ? side.get(key) : side.remove(key);
                    if (f == null) {
                        f = mine = new CompletableFuture<>();
                        if (bg) side.put(key, f);
                    }
                }
                if (!bg) hydros.put(key, f);
            }
        }
        if (mine != null) {
            try {
                Hydro hy = new Hydro(macro, ci, cj);
                hy.brooks(this);
                mine.complete(hy);
            }
            catch (Throwable t) { mine.completeExceptionally(t); throw t; }
        }
        return f.join();
    }

    public static final class Column {
        public double height, macroHeight, water, temp, humid, mountain, coast, riverDist, slope;
        // расстояние от края русла ближайшей реки (внутри русла меньше нуля) и уровень воды в ней
        public double riverGap, riverLevel;
        public int waterKind;
        // вода в столбце от ручья (waterKind тогда WATER_RIVER)
        public boolean brook;
        // родник в истоке ручья: 1 чаша с водой, 2 её край
        public int spring;
        // высота, выше которой столбец выше всех соседей (тонкий пик), считается лениво
        public double peakBase = Double.NaN;
        // End Sea: низ острова в этом столбце, +бесконечность над пустотой, NaN пока не считали
        public double isle = Double.NaN;
        public final double[] style = new double[Macro.STYLES.length];
        // остров в море (вулкан или ледяная гора), точка на нём
        public final SeaIsles.Hit sea = new SeaIsles.Hit();
        // ледниковый язык: верх льда над руслом или NaN
        public double iceTop = Double.NaN;
        // полярное море: вариант района или -1, скалистый островок
        public int polarVar = -1;
        public boolean islet;
        // провал, лес столбов или каньон в точке
        public final Lands.Hit land = new Lands.Hit();
        final Macro.Sample s, sx, sz;

        public Column() { s = new Macro.Sample(); sx = new Macro.Sample(); sz = new Macro.Sample(); }

        private Column(Column o) { s = sx = sz = null; copyFrom(o); }

        // лёгкая копия только с результатом, без рабочих образцов: для общего кэша, в column() её не передавать
        public static Column snapshot(Column o) { return new Column(o); }

        // копия всех полей результата (без рабочих образцов s, sx, sz), для общего кэша столбцов
        public void copyFrom(Column o) {
            height = o.height; macroHeight = o.macroHeight; water = o.water; temp = o.temp; humid = o.humid;
            mountain = o.mountain; coast = o.coast; riverDist = o.riverDist; slope = o.slope;
            riverGap = o.riverGap; riverLevel = o.riverLevel; waterKind = o.waterKind; brook = o.brook; spring = o.spring;
            peakBase = o.peakBase; isle = o.isle; iceTop = o.iceTop; polarVar = o.polarVar; islet = o.islet;
            System.arraycopy(o.style, 0, style, 0, style.length);
            sea.isle = o.sea.isle; sea.cone = o.sea.cone; sea.d = o.sea.d; sea.t = o.sea.t; sea.crater = o.sea.crater;
            land.kind = o.land.kind; land.var = o.land.var; land.pit = o.land.pit; land.pd = o.land.pd; land.rim = o.land.rim;
            land.lake = o.land.lake; land.onPillar = o.land.onPillar;
        }

        public Macro.Style dominant() {
            int b = 0;
            for (int i = 1; i < style.length; i++) if (style[i] > style[b]) b = i;
            return Macro.STYLES[b];
        }
    }

    // кэш макро-образцов на поток. Столбец берёт образцы в (x, z), (x + 6, z) и (x, z + 6),
    // а соседние столбцы (их считают для каждого блока) переиспользуют те же точки, так что образец
    // считается примерно один раз вместо трёх. Только для целых координат, значения те же
    private static final int MSIZE = 4096;

    private static final class MCache {
        final long[] keys = new long[MSIZE];
        final Terrain[] owners = new Terrain[MSIZE];
        final Macro.Sample[] v = new Macro.Sample[MSIZE];
    }

    private static final ThreadLocal<MCache> MC = ThreadLocal.withInitial(MCache::new);

    private Macro.Sample sampleC(MCache mc, double x, double z, Macro.Sample out) {
        if (mc == null) return macro.sample(x, z, out);
        long key = ((long) x << 32) ^ ((long) z & 0xffffffffL);
        long h = key * 0x9E3779B97F4A7C15L;
        int slot = (int) (h >>> 52) & (MSIZE - 1);
        Macro.Sample m = mc.v[slot];
        if (m == null) mc.v[slot] = m = new Macro.Sample();
        else if (mc.keys[slot] == key && mc.owners[slot] == this) {
            copy(m, out);
            return out;
        }
        macro.sample(x, z, m);
        mc.keys[slot] = key;
        mc.owners[slot] = this;
        copy(m, out);
        return out;
    }

    private static void copy(Macro.Sample a, Macro.Sample b) {
        b.height = a.height;
        b.coast = a.coast;
        b.mountain = a.mountain;
        b.temp = a.temp;
        b.humid = a.humid;
        System.arraycopy(a.style, 0, b.style, 0, a.style.length);
        b.cont.ci = a.cont.ci;
        b.cont.cj = a.cont.cj;
        b.cont.landCell = a.cont.landCell;
        b.cont.coast = a.cont.coast;
        b.cont.qx = a.cont.qx;
        b.cont.qz = a.cont.qz;
    }

    // горные озёра по настоящему рельефу (Tarns), в мире TC Islands их нет
    private final Tarns tarns;

    public Column column(double x, double z, Column c) {
        column(x, z, c, null);
        if (tarns != null && c.waterKind == WATER_NONE) {
            double l = tarns.level(x, z, null);
            if (!Double.isNaN(l) && c.height < l - 0.3) {
                c.water = l;
                c.waterKind = WATER_LAKE;
            }
        }
        return c;
    }

    // готовая земля без горных озёр, по ней Tarns ищет впадины
    public void ground(double x, double z, Column c) { column(x, z, c, null); }

    // глубина озера рядом с точкой: озеро сети рек или горное
    private double lakeDepthAt(Hydro hy, double x, double z) {
        double d = hy == null ? 0 : hy.lakeDepth(x, z);
        if (tarns != null) {
            double[] t = new double[1];
            if (!Double.isNaN(tarns.level(x, z, t))) d = Math.max(d, t[0]);
        }
        return d;
    }

    // земля с уже прорезанными реками для расчёта ручьёв: точка русла (sx, sz) в координатах сети рек,
    // сама река в игре сдвинута изгибами, поэтому берём то место, куда эта точка попадает
    double ground(Hydro hy, double sx, double sz, Column c) {
        double x = sx, z = sz;
        for (int i = 0; i < 6; i++) {
            double nx = sx - 16 * meanderA.noise(x / 120, z / 120) - WIG * wigA.noise(x / WIG_S, z / WIG_S), nz = sz - 16 * meanderB.noise(x / 120, z / 120) - WIG * wigB.noise(x / WIG_S, z / WIG_S);
            x = nx;
            z = nz;
        }
        return column(x, z, c, hy).height;
    }

    // only задан, пока сеть рек континента ещё строится: тогда берётся она, а столбец считается только до рек
    private Column column(double x, double z, Column c, Hydro only) {
        c.peakBase = Double.NaN;
        c.isle = Double.NaN;
        MCache mc = x == Math.rint(x) && z == Math.rint(z) ? MC.get() : null;
        Macro.Sample s = sampleC(mc, x, z, c.s);
        double h0 = s.height;
        double gx = (sampleC(mc, x + 6, z, c.sx).height - h0) / 6, gz = (sampleC(mc, x, z + 6, c.sz).height - h0) / 6;
        double slope = Math.sqrt(gx * gx + gz * gz);
        c.macroHeight = h0;
        c.temp = s.temp;
        c.humid = s.humid;
        c.mountain = s.mountain;
        c.coast = s.coast;
        c.slope = slope;
        System.arraycopy(s.style, 0, c.style, 0, s.style.length);
        double[] w = s.style;
        int MESA = Macro.Style.MESA.ordinal(), KARST = Macro.Style.KARST.ordinal(), DOLO = Macro.Style.DOLOMITE.ordinal(),
                GRAN = Macro.Style.GRANITE.ordinal(), PATA = Macro.Style.PATAGONIA.ordinal();

        // эрозия: борозды вдоль склона (фильтр Клея Джона)
        double h = h0;
        double land = Macro.ss(-20, 60, s.coast);
        if (slope > 0.02) {
            double dx = gz / slope, dz = -gx / slope;
            double sum = 0, a = 1, f = 1.0 / 55, hdx = 0, hdz = 0, norm = 0;
            for (int o = 0; o < 4; o++) {
                double ddx = dx + hdz * 0.6, ddz = dz - hdx * 0.6, len = Math.max(1e-6, Math.sqrt(ddx * ddx + ddz * ddz));
                double[] e = gully(x * f, z * f, ddx / len, ddz / len);
                sum += e[0] * a;
                hdx += e[1] * a;
                hdz += e[2] * a;
                norm += a;
                a *= 0.45;
                f *= 2;
            }
            double strength = Macro.ss(0.04, 0.7, slope) * (10 + 0.11 * Math.max(0, h0 - Macro.SEA))
                    * (1 - 0.6 * w[GRAN] - 0.5 * w[MESA] + 0.3 * w[PATA] - 0.55 * w[Macro.Style.VOLCANIC.ordinal()]);
            h += strength * (sum / norm - 0.25) * land;
        }
        // шероховатость
        h += Macro.fbm(rough, x / 46, z / 46, 3) * (1.5 + 9 * s.mountain + 6 * Math.min(1, slope)) * land;
        h += Macro.fbm(fine, x / 170, z / 170, 2) * 4 * land;

        // карстовые столбы и доломитовые шпили
        Lands.Hit lh = c.land;
        lh.clear();
        if (w[KARST] > 0.05 && s.coast > 80) {
            lh.var = lands.pillarVar(x, z);
            if (w[KARST] > 0.4) lh.kind = Lands.PILLAR;
            h = lands.pillars(x, z, h, w[KARST] * Macro.ss(80, 400, s.coast), lh);
        }
        // каньоны: варианты районами внутри мезы
        double cwide = 0;
        if (w[MESA] > 0.05) {
            double[] reg = lands.region(x, z, 20);
            int cv = Lands.CANY[(int) reg[0] % Lands.CANY.length];
            double kf = w[MESA] * Macro.ss(0, 150, reg[1]);
            // каньон только на суше: стиль мезы заходит и в океан у берега
            if (w[MESA] > 0.4 && s.coast > 60 && lh.kind == Lands.NONE) { lh.kind = Lands.CANYON; lh.var = cv; }
            switch (cv) {
                case 2 -> h = Math.max(h, pillars(x, z, h, 16, 0.55, 1.6, 3.2, 8, 26, kf, 0xB2L));
                case 4 -> { h += 35 * kf; cwide = 1.3 * kf; }
                case 6 -> {
                    double plain = Macro.SEA + 14 + 5 * Macro.fbm(fine, x / 300, z / 300, 2);
                    if (plain < h) h += (plain - h) * 0.92 * kf;
                    h = lands.buttes(x, z, h, kf);
                }
                default -> { }
            }
        }
        if (w[DOLO] > 0.05 && s.mountain > 0.25) h = Math.max(h, pillars(x, z, h, 70, 0.12, 7, 14, 30, 90, w[DOLO] * Macro.ss(0.25, 0.6, s.mountain), 0xA2L));
        if (w[PATA] > 0.05 && s.mountain > 0.4) h = Math.max(h, pillars(x, z, h, 90, 0.07, 6, 10, 40, 120, w[PATA] * Macro.ss(0.4, 0.8, s.mountain), 0xA3L));

        // реки и озёра
        c.water = Double.NaN;
        c.waterKind = WATER_NONE;
        c.riverDist = Double.POSITIVE_INFINITY;
        c.riverGap = Double.POSITIVE_INFINITY;
        c.riverLevel = Double.NaN;
        Hydro hy = only != null ? only : s.cont.landCell ? hydro(s.cont.ci, s.cont.cj) : null;
        double hPre = h, bed = Double.NaN;
        c.spring = 0;
        c.iceTop = Double.NaN;
        c.polarVar = -1;
        c.islet = false;
        c.brook = false;
        if (hy != null) {
            int[] bk = hy.bucket(x, z);
            if (bk != null) {
                double mx = x + 16 * meanderA.noise(x / 120, z / 120), mz = z + 16 * meanderB.noise(x / 120, z / 120);
                double cold = Macro.ss(-0.2, -0.5, s.temp) * Macro.ss(0.1, 0.4, s.mountain + 0.3 * Macro.ss(1500, 300, s.coast));
                double canyon = w[MESA] * Macro.ss(0.4, 0.8, w[MESA]);
                double ck = 0.45 + cwide;
                double hmin = h, lev = Double.NEGATIVE_INFINITY, hRiver = h;
                hPre = h;
                boolean brookWater = false;
                double wx = Double.NaN, wz = 0;
                for (int si : bk) {
                    boolean br = hy.sBrook[si];
                    double ax = hy.sax[si], az = hy.saz[si], ex = hy.sbx[si] - ax, ez = hy.sbz[si] - az;
                    double l2 = ex * ex + ez * ez;
                    double qx = mx, qz = mz;
                    if (br) {
                        if (Double.isNaN(wx)) { wx = mx + WIG * wigA.noise(x / WIG_S, z / WIG_S); wz = mz + WIG * wigB.noise(x / WIG_S, z / WIG_S); }
                        qx = wx;
                        qz = wz;
                    }
                    double t0 = l2 > 0 ? ((qx - ax) * ex + (qz - az) * ez) / l2 : 0, t = Macro.clamp(t0, 0, 1);
                    double px = ax + ex * t - qx, pz = az + ez * t - qz, d = Math.sqrt(px * px + pz * pz);
                    if (d >= hy.sR[si]) continue;
                    double b = bedAt(hy, si, t0, l2);
                    double wch = hy.sw[si], relief = h - b, dep = hy.sdep[si];
                    // исток ручья: у верхнего конца русло расходится в круглую чашу родника
                    if (hy.sHead[si]) {
                        double along = t0 * Math.sqrt(l2);
                        if (along < 6) {
                            double k = Macro.ss(6, 1, along);
                            wch += (SPRING - wch) * k;
                            dep += 0.7 * k;
                            if (along < 3 && d <= SPRING + 2.5) c.spring = d <= wch ? 1 : 2;
                        }
                    }
                    if (d > wch) lev = Math.max(lev, b + 0.3 - 0.5 * Math.max(0, d - wch - 2));
                    if (!br && d - wch < c.riverGap) { c.riverGap = d - wch; c.riverLevel = b - 0.5; }
                    double hc;
                    if (d <= wch) {
                        hc = b - dep * (1 - (d / wch) * (d / wch));
                        if (!br && d < c.riverDist) c.riverDist = d;
                        // где русла перекрываются (слияние, водопад), вода нижнего: иначе верхняя висит над его руслом
                        if (hc < b - 0.6 && (c.waterKind != WATER_RIVER || b - 0.5 < c.water)) {
                            c.water = b - 0.5;
                            c.waterKind = WATER_RIVER;
                            brookWater = br;
                        }
                    } else {
                        if (relief <= 0) continue;
                        if (d >= valleyReach(relief, wch, hy.sR[si], cold, canyon, ck)) continue;
                        hc = valley(h, b, d, wch, hy.sR[si], cold, canyon, ck);
                    }
                    if (hc < hmin) { hmin = hc; if (!br) bed = b; }
                    if (!br && hc < hRiver) hRiver = hc;
                }
                // ручей выше земли (между точками, по которым считалось его дно, оказалась яма): тут его нет
                if (brookWater && c.waterKind == WATER_RIVER && hRiver < c.water - Hydro.BROOK_FILL - 1.5) {
                    c.waterKind = WATER_NONE;
                    c.water = Double.NaN;
                    hmin = hRiver;
                    lev = Double.NEGATIVE_INFINITY;
                }
                h = hmin;
                // берег не ниже воды: где земля у самого русла ниже уровня реки (мелкие борозды склона, край чужой долины),
                // она поднимается до воды и дальше полого спускается. Иначе вода стоит выше берега стенкой
                if (c.waterKind != WATER_RIVER && lev > h && lev - h < LEVEE) h = lev;
                // ручей это маленькая река со своим дном (Hydro.brooks): узкое русло в 3-4 блока, уклон только вниз.
                // Биом реки ему не ставится
                if (c.waterKind == WATER_RIVER && brookWater) {
                    c.brook = true;
                    c.riverDist = Math.min(c.riverDist, 0);
                }
                // земля здесь уже ниже воды (низины между столбами): река висела бы в воздухе, её нет,
                // вода стекает сюда с края русла водопадом
                if (c.waterKind == WATER_RIVER && hPre < c.water - (brookWater ? Hydro.BROOK_FILL + 1.5 : LEVEE)) { c.waterKind = WATER_NONE; c.water = Double.NaN; c.brook = false; }
            }
            if (only != null) {
                c.height = h;
                return c;
            }
            double ll = hy.lakeLevel(x, z);
            // глубже самого озера — это соседняя долина, а не дно озера: воды там нет
            if (!Double.isNaN(ll) && h < ll - 0.3 && ll - h <= hy.lakeDepth(x, z) + LAKE_SLACK && (c.waterKind == WATER_NONE || ll > c.water)) {
                c.water = Math.floor(ll);
                c.waterKind = WATER_LAKE;
            }
        }
        // ледниковый язык вместо реки в холодных краях у моря
        double gk = Double.isNaN(bed) || c.waterKind == WATER_LAKE ? 0 : glacierK(x, z, s.coast);
        if (gk > 0) {
            // к краю ледника лёд сходит на нет: язык кончается низким носом, из-под которого выходит река,
            // а не обрывается стенкой поперёк русла
            double top = Math.min(hPre - 1, bed - 1 + (13 + 14 * Macro.ss(800, 5000, s.coast)) * gk);
            if (top > h + 0.5) {
                c.iceTop = Math.floor(top);
                c.riverGap = Double.POSITIVE_INFINITY;
                if (c.waterKind == WATER_RIVER) { c.waterKind = WATER_NONE; c.water = Double.NaN; c.brook = false; }
            }
        }
        // провалы в тёплых влажных низинах и в карсте
        if (s.coast > 250 && c.waterKind == WATER_NONE) h = lands.applyPit(x, z, h, lh);
        if (s.coast < -150) h = sea.apply(x, z, h, c.sea);
        else c.sea.clear();
        if (c.sea.isle == null && s.temp < Polar.COLD && h < Macro.SEA - 0.3 && c.waterKind == WATER_NONE) {
            double[] reg = polar.region(x, z);
            c.polarVar = (int) reg[0];
            double il = polar.islet(x, z, reg);
            if (!Double.isNaN(il) && il > h) { h = il; c.islet = true; }
        }
        // бирюзовая вода между столбами: реки там уходят в залитую низину
        if (lh.var == 2 && lh.kind == Lands.PILLAR && h < Macro.SEA - 0.3 && c.waterKind == WATER_RIVER) { c.waterKind = WATER_NONE; c.water = Double.NaN; }
        if (h < Macro.SEA - 0.3 && c.waterKind == WATER_NONE) {
            c.water = Macro.SEA;
            c.waterKind = WATER_OCEAN;
        }
        c.height = Math.min(h, Macro.MAX_Y - 4 - 6 * Macro.ss(Macro.MAX_Y - 60, Macro.MAX_Y + 40, h));
        c.height = Math.max(c.height, Macro.MIN_Y + 8);
        return c;
    }

    private final ThreadLocal<Macro.Cont> contTmp = ThreadLocal.withInitial(Macro.Cont::new);

    /**
     * Вода рек и озёр в столбце без расчёта рельефа (для фичи воды): out = {уровень воды, дно русла}.
     * Возвращает вид воды; дно русла NaN для озёр.
     */
    public int water(double x, double z, double[] out) { return water(x, z, out, true); }

    // без горных озёр: для мест провалов (Lands), иначе поиск провала и поиск озера ждали бы друг друга
    int water(double x, double z, double[] out, boolean withTarns) {
        out[0] = out[1] = Double.NaN;
        Macro.Cont c = macro.cont(x, z, contTmp.get());
        if (!c.landCell) return WATER_NONE;
        Hydro hy = hydro(c.ci, c.cj);
        int kind = WATER_NONE;
        int[] bk = hy.bucket(x, z);
        if (bk != null) {
            double mx = x + 16 * meanderA.noise(x / 120, z / 120), mz = z + 16 * meanderB.noise(x / 120, z / 120);
            for (int si : bk) {
                if (hy.sBrook[si]) continue; // ручьи берутся из столбца рельефа
                double ax = hy.sax[si], az = hy.saz[si], ex = hy.sbx[si] - ax, ez = hy.sbz[si] - az;
                double l2 = ex * ex + ez * ez;
                double t0 = l2 > 0 ? ((mx - ax) * ex + (mz - az) * ez) / l2 : 0, t = Macro.clamp(t0, 0, 1);
                double px = ax + ex * t - mx, pz = az + ez * t - mz, d = Math.sqrt(px * px + pz * pz);
                double wch = hy.sw[si];
                if (d > wch) continue;
                double b = bedAt(hy, si, t0, l2);
                double bottom = b - hy.sdep[si] * (1 - (d / wch) * (d / wch));
                if (kind != WATER_RIVER || b - 0.5 < out[0]) {
                    out[0] = b - 0.5;
                    out[1] = bottom;
                    kind = WATER_RIVER;
                }
            }
        }
        if (kind == WATER_RIVER && glacier(x, z, c.coast)) { kind = WATER_NONE; out[0] = out[1] = Double.NaN; }
        double ll = hy.lakeLevel(x, z);
        if (!Double.isNaN(ll) && (kind == WATER_NONE || ll > out[0] && ll - out[0] <= hy.lakeDepth(x, z) + LAKE_SLACK)) {
            out[0] = Math.floor(ll);
            out[1] = Double.NaN;
            kind = WATER_LAKE;
        }
        if (kind == WATER_NONE && withTarns && tarns != null) {
            double tl = tarns.level(x, z, null);
            if (!Double.isNaN(tl)) {
                out[0] = tl;
                out[1] = Double.NaN;
                kind = WATER_LAKE;
            }
        }
        return kind;
    }

    /**
     * Уровни озёр для чанка 16×16 с учётом перелива: вода в столбце не выше той высоты, через которую она ушла бы
     * к суше или реке (заливка от краёв окна вокруг чанка). Без этого на краю озера над склоном встаёт стена воды.
     * out[j*16+i] = уровень воды или Integer.MIN_VALUE. Возвращает false, если озёр в чанке нет.
     */
    private Hydro hydroAt(double x, double z) {
        Macro.Cont c = macro.cont(x, z, contTmp.get());
        return hydro(c.ci, c.cj);
    }

    public boolean lakeLevels(int x0, int z0, int[] out) {
        java.util.Arrays.fill(out, Integer.MIN_VALUE);
        double[] w = new double[2];
        boolean any = false;
        for (int j = 0; j < 16 && !any; j++)
            for (int i = 0; i < 16 && !any; i++) any = water(x0 + i, z0 + j, w) == WATER_LAKE;
        if (!any) return false;
        final int m = 24, n = 16 + 2 * m;
        float[] cap = new float[n * n], ground = new float[n * n], level = new float[n * n];
        boolean[] done = new boolean[n * n];
        Column col = new Column();
        Hydro.Heap q = new Hydro.Heap(n * n * 4);
        for (int j = 0; j < n; j++)
            for (int i = 0; i < n; i++) {
                int id = j * n + i, x = x0 - m + i, z = z0 - m + j;
                int kind = water(x, z, w);
                double wl = w[0];
                float g = (float) Math.floor(column(x, z, col).height);
                ground[id] = g;
                boolean lake = kind == WATER_LAKE && wl > g && wl - g <= lakeDepthAt(hydroAt(x, z), x, z) + LAKE_SLACK;
                if (!lake) {
                    level[id] = kind == WATER_RIVER ? Math.max(g, (float) Math.floor(wl)) : g;
                    done[id] = true;
                    q.push(id, level[id]);
                } else {
                    cap[id] = (float) wl;
                    if (i == 0 || j == 0 || i == n - 1 || j == n - 1) {
                        level[id] = cap[id];
                        done[id] = true;
                        q.push(id, level[id]);
                    }
                }
            }
        while (q.size > 0) {
            int c = q.pop();
            int ci = c % n, cj = c / n;
            for (int d = 0; d < 4; d++) {
                int i = ci + (d == 0 ? 1 : d == 1 ? -1 : 0), j = cj + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (i < 0 || j < 0 || i >= n || j >= n) continue;
                int id = j * n + i;
                if (done[id]) continue;
                done[id] = true;
                level[id] = Math.min(cap[id], Math.max(ground[id], level[c]));
                q.push(id, level[id]);
            }
        }
        any = false;
        for (int j = 0; j < 16; j++)
            for (int i = 0; i < 16; i++) {
                int id = (j + m) * n + i + m;
                if (cap[id] != 0 && level[id] > ground[id]) {
                    out[j * 16 + i] = (int) level[id];
                    any = true;
                }
            }
        return any;
    }

    // Биом стоячей воды (море, заливы, залитые низины, озёра), номер в WATER_BIOMES или -1, если столбец не такой.
    // Ванильная таблица делила воду на полосы по температуре через каждые 0.35, и граница холодного и обычного
    // океана резала заливы. При смешивании биомов 0 каждая граница видна сеткой квадратов другого цвета воды,
    // поэтому граница цвета воды у нас одна: тёплый океан там, где на суше пустыни, саванны и джунгли.
    // Холоднее -0.45 полярное море (Polar), cold_ocean только там, где его нет. Озёра всегда река.
    public static final String[] WATER_BIOMES = { "river", "frozen_river", "ocean", "deep_ocean", "cold_ocean", "deep_cold_ocean", "warm_ocean" };
    public static final double WATER_WARM = 0.55;

    public static int waterBiome(Column c) {
        if (c.waterKind == WATER_LAKE) return c.temp < Polar.COLD ? 1 : 0;
        if (c.waterKind != WATER_OCEAN) return -1;
        boolean deep = c.height < 25;
        double t = c.temp;
        if (t < Polar.COLD) return deep ? 5 : 4;
        if (t < WATER_WARM) return deep ? 3 : 2;
        // у тёплого океана нет глубокого варианта с тем же цветом воды, поэтому один биом на любую глубину
        return 6;
    }

    // река и её берег для биомов: SHORE_RIVER в русле и у самой воды, SHORE_BEACH на низком берегу рядом, иначе SHORE_NONE.
    // Только реки на суше, озёра и море не трогаем
    public static final int SHORE_NONE = 0, SHORE_RIVER = 1, SHORE_BEACH = 2;

    public static int shore(Column c) {
        if (c.waterKind == WATER_OCEAN || c.waterKind == WATER_LAKE || !Double.isNaN(c.iceTop)) return SHORE_NONE;
        // ручей узкий, биом реки ему не ставим, как и Streams Reflowing по умолчанию
        if (c.waterKind == WATER_RIVER) return c.brook ? SHORE_NONE : SHORE_RIVER;
        double g = c.riverGap, up = c.height - c.riverLevel;
        if (!(g < 7) || up > 3) return SHORE_NONE;
        return g < 2 && up < 1.5 ? SHORE_RIVER : SHORE_BEACH;
    }

    public static final int P_CONTINENTS = 0, P_EROSION = 1, P_RIDGES = 2, P_TEMPERATURE = 3, P_VEGETATION = 4, P_DEPTH = 5;

    /** Параметры климата для ванильного выбора биомов, согласованные с нашим рельефом. */
    public double climate(Column c, int p, double x, double y, double z) {
        double h = c.height, elev = h - Macro.SEA;
        double[] w = c.style;
        switch (p) {
            case P_CONTINENTS: {
                if (c.waterKind == WATER_OCEAN) return h < 25 ? -0.7 : -0.32;
                if (elev < 5 && c.coast < 120) return -0.15;
                return -0.1 + 0.95 * Macro.ss(0, 4500, c.coast);
            }
            case P_EROSION: {
                if (c.waterKind == WATER_OCEAN) return 0.2;
                double rel = 0.55 * Macro.ss(25, 420, elev) + 0.45 * Math.max(c.mountain, Macro.ss(0.3, 1.2, c.slope));
                // болота (эрозия > 0.55) только в сырых низинах у воды
                if (rel < 0.05 && elev < 10 && c.humid > 0.15 && c.riverDist < 60) return 0.6;
                return 0.4 - 1.35 * rel;
            }
            case P_RIDGES: {
                if (c.waterKind == WATER_RIVER || c.waterKind == WATER_LAKE || c.riverDist < 5) return 0;
                double v = elev > 330 && c.mountain > 0.35 ? 0.66 : elev > 160 ? 0.48 : elev > 55 ? 0.33 : 0.16;
                return snowN.noise(x / 700 + 100, z / 700) > 0 ? v : -v;
            }
            case P_TEMPERATURE:
                return c.temp;
            case P_VEGETATION:
                return c.humid;
            default:
                return (h - y) / 128.0;
        }
    }

    // обрыв дна на одном отрезке выше этого остаётся водопадом (сток из озера), остальное ровный уклон
    static final double FALL = 12;

    // дно реки вдоль отрезка: t0 доля пути от начала (меньше нуля за верхним концом), l2 квадрат длины.
    // Уклон ровный. За верхним концом дно поднимается дальше с уклоном реки выше, иначе круглый торец долины
    // подрезал берега верхнего отрезка и вода там стояла выше берега
    static double bedAt(Hydro hy, int si, double t0, double l2) {
        double ba = hy.sba[si], bb = hy.sbb[si], t = Macro.clamp(t0, 0, 1);
        if (ba - bb > Math.max(FALL, (hy.sBrook[si] ? 0.65 : 0.3) * Math.sqrt(l2))) return t < 0.7 ? ba : t > 0.78 ? bb : ba + (bb - ba) * Macro.ss(0.7, 0.78, t);
        double b = ba + (bb - ba) * Math.min(1, t / (1 - hy.sFlat[si]));
        if (t0 < 0) b += hy.sUp[si] * Math.min(48, -t0 * Math.sqrt(l2));
        return b;
    }

    // докуда от середины реки доходит склон её долины
    static double valleyReach(double relief, double wch, double sR, double cold, double canyon, double ck) {
        double k = 2.3 * (1 - cold - canyon) + 1.3 * cold + ck * canyon;
        return Math.min(sR, wch + Math.max(5, relief * k) + 12 * cold);
    }

    // высота склона долины на расстоянии d от середины реки: h земля до реки, b дно русла, wch полуширина русла.
    // Обычная долина клином, в холоде корытом, в мезе ступенями. Одна формула для рельефа и для сети рек (Hydro.settle)
    static double valley(double h, double b, double d, double wch, double sR, double cold, double canyon, double ck) {
        double relief = h - b;
        if (relief <= 0) return h;
        double reff = valleyReach(relief, wch, sR, cold, canyon, ck);
        if (d >= reff) return h;
        if (d <= wch) return b;
        double tt = (d - wch) / (reff - wch);
        double pv = Math.pow(tt, 0.9) * (0.4 + 0.6 * tt * (3 - 2 * tt));
        double pu = Math.pow(tt, 1.8);
        double pc = canyonProfile(tt, relief);
        return b + relief * (pv * (1 - cold - canyon) + pu * cold + pc * canyon);
    }

    static double canyonProfile(double t, double relief) {
        double steps = Math.max(1, relief / 22), q = t * steps, f = Math.floor(q);
        return Math.min(1, (f + Macro.ss(0.15, 0.4, q - f)) / steps);
    }

    /** Борозда-волна вдоль направления (Clay John, «eroded terrain noise»): {значение, d/dx, d/dz}. */
    double[] gully(double px, double pz, double dirx, double dirz) {
        double ix = Math.floor(px), iz = Math.floor(pz), fx = px - ix, fz = pz - iz;
        double va = 0, vb = 0, vc = 0, wt = 0, tau = Math.PI * 2;
        for (int i = -2; i <= 1; i++)
            for (int j = -2; j <= 1; j++) {
                long cx = (long) ix - i, cz = (long) iz - j;
                double hx = (Macro.hashD(seed, cx, cz) - 0.5), hz = (Macro.hashD(seed ^ 0x5bd1e995L, cx, cz) - 0.5);
                double ppx = fx + i - hx, ppz = fz + j - hz;
                double d = ppx * ppx + ppz * ppz, w = Math.exp(-d * 2);
                wt += w;
                double mag = ppx * dirx + ppz * dirz;
                va += Math.cos(mag * tau) * w;
                double sn = -Math.sin(mag * tau) * w;
                vb += sn * dirx;
                vc += sn * dirz;
            }
        return new double[] { va / wt, vb / wt, vc / wt };
    }

    /** Отдельно стоящие каменные столбы: max(h, h + высота столба). */
    double pillars(double x, double z, double h, double cell, double prob, double r0, double r1, double h0, double h1, double weight, long salt) {
        int gi = (int) Math.floor(x / cell), gj = (int) Math.floor(z / cell);
        double best = h;
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                if (Macro.hashD(seed ^ salt, i, j) > prob * weight) continue;
                double cx = (i + 0.2 + 0.6 * Macro.hashD(seed ^ salt ^ 1, i, j)) * cell;
                double cz = (j + 0.2 + 0.6 * Macro.hashD(seed ^ salt ^ 2, i, j)) * cell;
                double r = r0 + (r1 - r0) * Macro.hashD(seed ^ salt ^ 3, i, j);
                double d = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz));
                if (d >= r) continue;
                double ph = (h0 + (h1 - h0) * Macro.hashD(seed ^ salt ^ 4, i, j)) * Math.min(1, weight * 1.5);
                double top = h + ph * (1 - 0.25 * (d / r) * (d / r)) * Macro.ss(r, r - 2.5, d);
                best = Math.max(best, top);
            }
        return best;
    }

    // ледниковые языки: реки в холодных краях недалеко от моря, примерно в половине таких мест
    public boolean glacier(double x, double z, double coast) { return glacierK(x, z, coast) > 0; }

    // сила ледника в точке от 0 до 1: к краю района, к теплу и к морю плавно падает до нуля
    public double glacierK(double x, double z, double coast) {
        if (coast > 7000 || coast < -60) return 0;
        double n = glacN.noise(x / 2600, z / 2600);
        if (n < -0.1) return 0;
        double tm = macro.temperature(x, z);
        if (tm >= Polar.COLD) return 0;
        return Math.min(Math.min(Macro.ss(-0.1, 0.0, n), Macro.ss(Polar.COLD, Polar.COLD - 0.05, tm)), Math.min(Macro.ss(7000, 6600, coast), Macro.ss(-60, 60, coast)));
    }

    /** Снеговая линия по температуре. */
    public double snowLine(double x, double z, double temp) {
        return 330 + opt.snowOffset() + 240 * temp + 18 * snowN.noise(x / 300, z / 300);
    }
}
