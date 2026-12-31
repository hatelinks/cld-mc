package dev.cld.tcw.gen;

import java.util.concurrent.ConcurrentHashMap;

// биомы по видео, выпуск 2 (0.10.0): провальный лес (провалы в тёплых влажных низинах), лес столбов (вместо карста)
// и каньоны (гибрид с мезой). Варианты по номерам анкеты с нуля
public final class Lands {
    public static final int NONE = 0, SUNKEN = 1, PILLAR = 2, CANYON = 3;
    // провальный лес: 0 как в видео, 1 цепочка провалов, 3 столб-остров, 4 горлышко, 7 пышный, 8 много водопадов
    public static final int[] SUNK = { 0, 1, 3, 4, 7, 8 };
    // лес столбов: 1 как было в tcw, 2 из бирюзовой воды, 4 с мостиками, 7 сакуровый, 8 с бамбуком
    public static final int[] PILL = { 1, 2, 4, 7, 8 };
    // каньоны: 0 как в видео, 2 поле худу, 4 большой каньон, 6 долина монументов, 7 зелёный, 8 светлый верх
    public static final int[] CANY = { 0, 2, 4, 6, 7, 8 };
    public static final int PIT_CELL = 1100, REGION = 1500, PCELL = 28;
    static final double PIT_CHANCE = 0.7;
    static final int SEA = Macro.SEA;

    public static final class Pit {
        public int var;
        public double x, z, r, angle;
        public int floor;
        public long seed;
        // цепочка (вариант 1): ещё два провала {x, z, r}
        public double[][] sat;
        // водопады: углы на стене главного провала
        public double[] falls = new double[0];
        // озеро на дне {x, z, r}, для варианта 3 кольцо вокруг столба
        public double lx, lz, lr;
    }

    public static final class Hit {
        public int kind, var = -1;
        public Pit pit;
        // pd: расстояние до провала в долях радиуса (меньше 1 внутри), rim: высота до провала
        public double pd = 9, rim;
        // уровень воды озера в провале или MIN_VALUE
        public int lake = Integer.MIN_VALUE;
        // на столбе (верх выше земли вокруг)
        public boolean onPillar;
        public void clear() { kind = NONE; var = -1; pit = null; pd = 9; rim = 0; lake = Integer.MIN_VALUE; onPillar = false; }
    }

    private static final Pit EMPTY = new Pit();
    private final long seed;
    private final Terrain t;
    private final Simplex wob, warp, floorN;
    private final ConcurrentHashMap<Long, Pit> pits = new ConcurrentHashMap<>();

    Lands(long seed, Terrain t) {
        this.seed = seed ^ 0x1A2D5L;
        this.t = t;
        wob = new Simplex(this.seed + 1);
        warp = new Simplex(this.seed + 2);
        floorN = new Simplex(this.seed + 3);
    }

    double hd(long a, long b, int k) { return Macro.hashD(seed + k * 0x51EDL, a, b); }

    // ---------------- районы вариантов (лес столбов и каньоны)
    // {номер варианта в массиве, расстояние до края района}
    public double[] region(double x, double z, int salt) {
        double qx = x + 150 * warp.noise(x / 600, z / 600), qz = z + 150 * warp.noise(x / 600 + 9, z / 600);
        int gi = (int) Math.floor(qx / REGION), gj = (int) Math.floor(qz / REGION);
        double d1 = 1e18, d2 = 1e18;
        int bi = 0, bj = 0;
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                double px = (i + 0.15 + 0.7 * hd(i, j, salt + 1)) * REGION, pz = (j + 0.15 + 0.7 * hd(i, j, salt + 2)) * REGION;
                double d = Math.hypot(qx - px, qz - pz);
                if (d < d1) { d2 = d1; d1 = d; bi = i; bj = j; } else if (d < d2) d2 = d;
            }
        return new double[] { (int) (hd(bi, bj, salt + 3) * 1000), (d2 - d1) / 2 };
    }

    public int pillarVar(double x, double z) { return PILL[(int) region(x, z, 10)[0] % PILL.length]; }
    public int canyonVar(double x, double z) { return CANY[(int) region(x, z, 20)[0] % CANY.length]; }

    // ---------------- лес столбов
    // параметры столбов по варианту: вероятность, радиус от и до, высота от и до
    private static final double[] PP4 = { 0.3, 5, 9, 45, 110 }, PP7 = { 0.32, 4, 8, 40, 100 }, PP2 = { 0.24, 5, 10, 30, 95 }, PP0 = { 0.22, 6, 11, 35, 110 };
    static double[] pillarParams(int v) {
        return switch (v) {
            case 4 -> PP4;
            case 7 -> PP7;
            case 2 -> PP2;
            default -> PP0;
        };
    }

    // Столб клетки без веса карста, кэш прямым отображением: pillars спрашивает 9 клеток на каждую точку,
    // и каждая считала район варианта заново (18 хэшей и 9 hypot). Значения те же, что в pillar.
    private static final class PSlot {
        final int i, j, v;
        final double cx, cz, h30, p0, r, phBase;
        PSlot(int i, int j, int v, double cx, double cz, double h30, double p0, double r, double phBase) {
            this.i = i; this.j = j; this.v = v; this.cx = cx; this.cz = cz; this.h30 = h30; this.p0 = p0; this.r = r; this.phBase = phBase;
        }
    }
    private final PSlot[] pcache = new PSlot[4096];

    private PSlot pslot(int i, int j) {
        int h = (i * 0x9E3779B1 + j * 0x7FEB352D);
        int idx = (h ^ (h >>> 15)) & 4095;
        PSlot e = pcache[idx];
        if (e != null && e.i == i && e.j == j) return e;
        double cx = (i + 0.2 + 0.6 * hd(i, j, 31)) * PCELL, cz = (j + 0.2 + 0.6 * hd(i, j, 32)) * PCELL;
        int v = pillarVar(cx, cz);
        double[] p = pillarParams(v);
        double r = p[1] + (p[2] - p[1]) * hd(i, j, 33);
        double phBase = p[3] + (p[4] - p[3]) * hd(i, j, 34);
        e = new PSlot(i, j, v, cx, cz, hd(i, j, 30), p[0], r, phBase);
        pcache[idx] = e;
        return e;
    }

    // столб клетки (i, j) или null: {x, z, r, высота над землёй, вариант}
    public double[] pillar(int i, int j, double weight) {
        PSlot e = pslot(i, j);
        if (e.h30 > e.p0 * weight) return null;
        double ph = e.phBase * Math.min(1, weight * 1.5);
        return new double[] { e.cx, e.cz, e.r, ph, e.v };
    }

    // столб клетки с весом карста в его середине (для мостиков) или null
    public double[] pillarAt(int i, int j) {
        double cx = (i + 0.2 + 0.6 * hd(i, j, 31)) * PCELL, cz = (j + 0.2 + 0.6 * hd(i, j, 32)) * PCELL;
        Macro.Sample ms = t.macro.sample(cx, cz, new Macro.Sample());
        double w = ms.style[Macro.Style.KARST.ordinal()];
        if (w <= 0.05 || ms.coast <= 80) return null;
        return pillar(i, j, w * Macro.ss(80, 400, ms.coast));
    }

    // верх столбов в точке (или h), плюс затопление низин для варианта 2
    double pillars(double x, double z, double h, double weight, Hit hit) {
        int gi = (int) Math.floor(x / PCELL), gj = (int) Math.floor(z / PCELL);
        double best = h;
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                PSlot e = pslot(i, j);
                if (e.h30 > e.p0 * weight) continue;
                double ph = e.phBase * Math.min(1, weight * 1.5);
                double d = Math.hypot(x - e.cx, z - e.cz), r = e.r;
                if (d >= r) continue;
                double top = h + ph * (1 - 0.25 * (d / r) * (d / r)) * Macro.ss(r, r - 2.5, d);
                best = Math.max(best, top);
            }
        hit.onPillar = best > h + 3;
        if (hit.var == 2 && !hit.onPillar) {
            // бирюзовая вода: низины между столбами уходят под уровень моря, море заливает их само
            double[] reg = region(x, z, 10);
            double k = weight * Macro.ss(SEA + 45, SEA + 12, h) * Macro.ss(0, 150, reg[1]);
            double g = SEA - 4 - 2.5 * floorN.noise(x / 40, z / 40);
            if (k > 0 && g < h) best = h + (g - h) * Math.min(1, k * 1.6);
        }
        return best;
    }

    // ---------------- каньоны
    // плоские останцы долины монументов: верх или h
    double buttes(double x, double z, double h, double weight) {
        final double cell = 240;
        int gi = (int) Math.floor(x / cell), gj = (int) Math.floor(z / cell);
        double best = h;
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                if (hd(i, j, 40) > 0.55 * weight) continue;
                double cx = (i + 0.25 + 0.5 * hd(i, j, 41)) * cell, cz = (j + 0.25 + 0.5 * hd(i, j, 42)) * cell;
                double r = 18 + 34 * hd(i, j, 43), ph = (55 + 70 * hd(i, j, 44)) * Math.min(1, weight * 1.5);
                double a = Math.atan2(z - cz, x - cx);
                double rr = r * (1 + 0.18 * wob.noise(Math.cos(a) * 1.5 + i * 7, Math.sin(a) * 1.5 + j * 7));
                double d = Math.hypot(x - cx, z - cz);
                double top;
                if (d < rr) top = h + ph;
                else if (d < rr * 1.55) top = h + ph * 0.38 * Math.pow((rr * 1.55 - d) / (rr * 0.55), 1.6);
                else continue;
                best = Math.max(best, top);
            }
        return best;
    }

    // ---------------- провалы
    public Pit pit(int i, int j) {
        long key = Macro.cellKey(i, j);
        Pit p = pits.get(key);
        if (p == null) {
            if (pits.size() > 4096) pits.clear();
            p = makePit(i, j);
            pits.put(key, p);
        }
        return p == EMPTY ? null : p;
    }

    // до четырёх попыток найти в клетке место без рек и на ровном
    private Pit makePit(int i, int j) {
        if (hd(i, j, 50) > PIT_CHANCE) return EMPTY;
        for (int k = 0; k < 4; k++) {
            Pit p = tryPit(i, j, k);
            if (p != null) return p;
        }
        return EMPTY;
    }

    private Pit tryPit(int i, int j, int tr) {
        double cx = (i + 0.2 + 0.6 * hd(i, j, 51 + 100 * tr)) * PIT_CELL, cz = (j + 0.2 + 0.6 * hd(i, j, 52 + 100 * tr)) * PIT_CELL;
        Macro.Sample ms = t.macro.sample(cx, cz, new Macro.Sample());
        double kw = ms.style[Macro.Style.KARST.ordinal()], mw = ms.style[Macro.Style.MESA.ordinal()];
        boolean warm = ms.temp > 0.1 && ms.humid > -0.05;
        if (ms.coast < 220 || ms.mountain > 0.12 || mw > 0.3 || !(warm || kw > 0.2)) return null;
        Pit p = new Pit();
        p.x = cx; p.z = cz;
        p.seed = Macro.hash(seed, i, j);
        p.angle = hd(i, j, 53) * Math.PI * 2;
        p.var = SUNK[(int) (hd(i, j, 54) * SUNK.length)];
        p.r = 42 + 28 * hd(i, j, 55);
        double rim = ms.height;
        // ровное место: края провала примерно на одной высоте
        double lo = rim, hi = rim;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            double hh = t.macro.sample(cx + 1.2 * p.r * Math.cos(a), cz + 1.2 * p.r * Math.sin(a), ms).height;
            lo = Math.min(lo, hh); hi = Math.max(hi, hh);
        }
        if (hi - lo > 40) return null;
        p.floor = (int) Math.floor(Math.max(SEA + 3, lo - 36 - 14 * hd(i, j, 56)));
        if (lo - p.floor < 18) return null;
        if (p.var == 1) {
            double a1 = p.angle, a2 = p.angle + 1.6 + 1.2 * hd(i, j, 57);
            double r1 = p.r * (0.55 + 0.15 * hd(i, j, 58)), r2 = p.r * (0.5 + 0.15 * hd(i, j, 59));
            double x1 = cx + 1.75 * p.r * Math.cos(a1), z1 = cz + 1.75 * p.r * Math.sin(a1);
            p.sat = new double[][] { { x1, z1, r1 }, { x1 + 1.9 * r1 * Math.cos(a2), z1 + 1.9 * r1 * Math.sin(a2), r2 } };
        }
        // рядом не должно быть рек и озёр
        double[] out = new double[2];
        java.util.List<double[]> chk = new java.util.ArrayList<>();
        chk.add(new double[] { cx, cz, p.r });
        if (p.sat != null) for (double[] s : p.sat) chk.add(s);
        for (double[] c : chk)
            for (int k = 0; k <= 8; k++) {
                double a = k * Math.PI / 4, rr = k == 8 ? 0 : c[2] * 1.3;
                if (t.water(c[0] + rr * Math.cos(a), c[1] + rr * Math.sin(a), out, false) != Terrain.WATER_NONE) return null;
            }
        switch (p.var) {
            case 0 -> {
                p.falls = new double[] { p.angle };
                p.lx = cx + 0.42 * p.r * Math.cos(p.angle); p.lz = cz + 0.42 * p.r * Math.sin(p.angle); p.lr = 0.3 * p.r;
            }
            case 8 -> {
                int n = 5 + (int) (2 * hd(i, j, 60));
                p.falls = new double[n];
                for (int k = 0; k < n; k++) p.falls[k] = p.angle + k * Math.PI * 2 / n + 0.3 * (hd(i, j, 61 + k) - 0.5);
                p.lx = cx; p.lz = cz; p.lr = 0.48 * p.r;
            }
            case 3 -> { p.lx = cx; p.lz = cz; p.lr = 0.34 * p.r; }
            case 7 -> { p.lx = cx + 0.2 * p.r; p.lz = cz - 0.15 * p.r; p.lr = 0.16 * p.r; }
            default -> p.lr = 0;
        }
        return p;
    }

    // радиус провала с неровным краем в направлении точки
    public double edge(Pit p, double cx, double cz, double r, double x, double z, int k) {
        double a = Math.atan2(z - cz, x - cx);
        return r * (1 + 0.12 * wob.noise(Math.cos(a) * 1.8 + k * 13 + (p.seed & 255), Math.sin(a) * 1.8));
    }

    static double seg(double x, double z, double ax, double az, double bx, double bz) {
        double ex = bx - ax, ez = bz - az, l2 = ex * ex + ez * ez;
        double tt = l2 > 0 ? Math.max(0, Math.min(1, ((x - ax) * ex + (z - az) * ez) / l2)) : 0;
        return Math.hypot(ax + ex * tt - x, az + ez * tt - z);
    }

    // провал в точке: опускает h до дна, заполняет hit
    double applyPit(double x, double z, double h, Hit hit) {
        int gi = (int) Math.floor(x / PIT_CELL), gj = (int) Math.floor(z / PIT_CELL);
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                Pit p = pit(i, j);
                if (p == null) continue;
                double far = Math.hypot(x - p.x, z - p.z);
                if (far > p.r * 5) continue;
                double dn = far / edge(p, p.x, p.z, p.r, x, z, 0);
                boolean stream = false;
                if (p.sat != null) {
                    for (int k = 0; k < 2; k++) {
                        double[] s = p.sat[k];
                        dn = Math.min(dn, Math.hypot(x - s[0], z - s[1]) / edge(p, s[0], s[1], s[2], x, z, k + 1));
                    }
                    double w = 5 + 1.5 * wob.noise(x / 14, z / 14);
                    double g = Math.min(seg(x, z, p.x, p.z, p.sat[0][0], p.sat[0][1]), seg(x, z, p.sat[0][0], p.sat[0][1], p.sat[1][0], p.sat[1][1]));
                    if (g < w) dn = Math.min(dn, 0.6 + 0.4 * g / w);
                    // ручей по дну ущелья из провала в провал
                    stream = g < 2.2;
                }
                if (dn >= 1.25) continue;
                hit.pit = p;
                hit.pd = dn;
                hit.rim = h;
                if (dn >= 1) continue;
                double fl = p.floor + Math.max(0, 2.5 * floorN.noise(x / 18, z / 18));
                // столб-остров в центре (вариант 3)
                double dc = Math.hypot(x - p.x, z - p.z) / p.r;
                if (p.var == 3 && dc < 0.17 * (1 + 0.15 * wob.noise(x / 6, z / 6))) return h;
                if (p.lr > 0) {
                    double dl = Math.hypot(x - p.lx, z - p.lz) / p.lr * (1 + 0.15 * floorN.noise(x / 9, z / 9));
                    if (dl < 1) { fl = p.floor - 1 - 3 * (1 - dl); hit.lake = p.floor; }
                }
                if (stream) { fl = p.floor - 2; hit.lake = p.floor; }
                return Math.min(h, fl);
            }
        return h;
    }
}
