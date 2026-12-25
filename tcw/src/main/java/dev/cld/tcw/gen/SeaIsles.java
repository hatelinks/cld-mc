package dev.cld.tcw.gen;

import java.util.concurrent.ConcurrentHashMap;

// острова в открытом океане: вулканы в тёплом море, ледяные горы в холодном. Одна клетка сетки CELL, не больше одного острова
public final class SeaIsles {
    public static final int CELL = 1800;
    public static final int NONE = 0, VOLCANO = 1, ICE = 2;
    // варианты по номерам анкеты (с нуля): 0 как в видео, 2 архипелаг, 3 кальдера, 4 чёрные пляжи, 5 действующий, 6 спящий, 7 пепельный, 8 стратовулкан
    public static final int[] VOLC = { 0, 2, 3, 4, 5, 6, 7, 8 };
    // ледяные горы: 0 как в видео, 4 ледяной вулкан, 5 с ходами, 9 хребет
    public static final int[] ICEV = { 0, 4, 5, 9 };
    public static final int SEA = Macro.SEA;
    // доля клеток с островом (выбор владельца: средне)
    static final double CHANCE = 0.5;

    public static final class Cone {
        public final double x, z, h, r, cr, cdep;
        Cone(double x, double z, double h, double r, double cr, double cdep) { this.x = x; this.z = z; this.h = h; this.r = r; this.cr = cr; this.cdep = cdep; }
        // высота края кратера
        public double rim() { return cr <= 0 ? h : SEA - 3 + (h - SEA + 3) * Math.pow(1 - cr / r, 1.35); }
    }

    public static final class Isle {
        public int kind, var, i, j;
        public double x, z, ext, angle;
        public long seed;
        public Cone[] cones = new Cone[0];
        // кальдера: радиус кольца, высота, полуширина; хребет: полудлина, полуширина, высота
        public double ringR, ringH, ringW, len, wid, ridgeH;
        public double[][] peaks = new double[0][];
    }

    // точка острова для фич и биома
    public static final class Hit {
        public Isle isle;
        public Cone cone;
        // d: расстояние до центра ближайшего конуса, t: доля высоты над морем 0..1
        public double d, t;
        public boolean crater;
        public void clear() { isle = null; cone = null; d = t = 0; crater = false; }
    }

    private final Macro macro;
    private final long seed;
    private final Simplex jag, jag2;
    private final ConcurrentHashMap<Long, Isle> cache = new ConcurrentHashMap<>();
    private static final Isle EMPTY = new Isle();

    public SeaIsles(Macro macro, long seed) {
        this.macro = macro;
        this.seed = seed ^ 0x5EA15L;
        jag = new Simplex(this.seed + 1);
        jag2 = new Simplex(this.seed + 2);
    }

    double h(long a, long b, int k) { return Macro.hashD(seed + k * 0x9E37L, a, b); }

    public Isle cell(int i, int j) {
        long key = Macro.cellKey(i, j);
        Isle is = cache.get(key);
        if (is == null) {
            if (cache.size() > 4096) cache.clear();
            is = make(i, j);
            cache.put(key, is);
        }
        return is == EMPTY ? null : is;
    }

    private Isle make(int i, int j) {
        if (h(i, j, 0) > CHANCE) return EMPTY;
        double cx = (i + 0.25 + 0.5 * h(i, j, 1)) * CELL, cz = (j + 0.25 + 0.5 * h(i, j, 2)) * CELL;
        double temp = macro.temperature(cx, cz);
        Isle is = new Isle();
        is.i = i; is.j = j; is.x = cx; is.z = cz;
        is.seed = Macro.hash(seed, i, j);
        is.angle = h(i, j, 3) * Math.PI * 2;
        double r1 = h(i, j, 4), r2 = h(i, j, 5), r3 = h(i, j, 6);
        if (temp > 0.25) {
            is.kind = VOLCANO;
            is.var = VOLC[(int) (h(i, j, 7) * VOLC.length)];
            switch (is.var) {
                case 2 -> {
                    int n = 3 + (int) (r1 * 3);
                    is.cones = new Cone[n];
                    for (int k = 0; k < n; k++) {
                        double a = is.angle + k * 2.4, dd = k == 0 ? 0 : 70 + 150 * h(i, j, 20 + k);
                        double hh = SEA + 16 + 34 * h(i, j, 30 + k);
                        is.cones[k] = cone(cx + dd * Math.cos(a), cz + dd * Math.sin(a), hh, 1.7, hh - SEA > 28 ? 5 + 0.08 * (hh - SEA) : 0, 5);
                    }
                }
                case 3 -> {
                    is.ringR = 85 + 45 * r1; is.ringH = 24 + 22 * r2; is.ringW = 38 + 10 * r3;
                    is.cones = new Cone[] { cone(cx, cz, SEA + 16 + 12 * r3, 1.6, 5, 4) };
                }
                case 8 -> {
                    double hh = SEA + 110 + 50 * r1;
                    is.cones = new Cone[] { cone(cx, cz, hh, 1.9, 9 + 4 * r2, 7) };
                }
                default -> {
                    double hh = SEA + 50 + 40 * r1;
                    is.cones = new Cone[] { cone(cx, cz, hh, 1.65, 10 + 0.15 * (hh - SEA), 8 + 4 * r2) };
                }
            }
        } else if (temp < -0.45) {
            is.kind = ICE;
            is.var = ICEV[(int) (h(i, j, 7) * ICEV.length)];
            switch (is.var) {
                case 4 -> {
                    double hh = SEA + 45 + 30 * r1;
                    is.cones = new Cone[] { cone(cx, cz, hh, 1.6, 16 + 0.12 * (hh - SEA), 10) };
                }
                case 9 -> {
                    is.len = 260 + 160 * r1; is.wid = 55 + 25 * r2; is.ridgeH = 60 + 40 * r3;
                    is.cones = new Cone[] { new Cone(cx, cz, SEA + is.ridgeH, is.len, 0, 0) };
                }
                default -> {
                    double hh = SEA + 70 + 45 * r1;
                    is.cones = new Cone[] { cone(cx, cz, hh, 1.25, 0, 0) };
                    int n = 2 + (int) (r2 * 3);
                    is.peaks = new double[n][];
                    double R = (hh - SEA) * 1.25;
                    for (int k = 0; k < n; k++) {
                        double a = is.angle + k * (Math.PI * 2 / n) + 0.5 * h(i, j, 40 + k), dd = R * (0.45 + 0.4 * h(i, j, 50 + k));
                        double ph = (hh - SEA) * (0.4 + 0.35 * h(i, j, 60 + k));
                        is.peaks[k] = new double[] { cx + dd * Math.cos(a), cz + dd * Math.sin(a), ph, ph * 1.2 };
                    }
                }
            }
        } else return EMPTY;
        double ext = 0;
        for (Cone c : is.cones) ext = Math.max(ext, Math.hypot(c.x - cx, c.z - cz) + c.r);
        if (is.var == 3 && is.kind == VOLCANO) ext = is.ringR + is.ringW;
        if (is.kind == ICE && is.var == 9) ext = is.len;
        for (double[] p : is.peaks) ext = Math.max(ext, Math.hypot(p[0] - cx, p[1] - cz) + p[3]);
        is.ext = ext + 130;
        // остров только в открытом море: берег суши не ближе края подводного склона
        Macro.Cont ct = macro.cont(cx, cz, new Macro.Cont());
        if (ct.coast > -(is.ext + 150)) return EMPTY;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            if (macro.cont(cx + is.ext * Math.cos(a), cz + is.ext * Math.sin(a), ct).coast > -60) return EMPTY;
        }
        return is;
    }

    // конус высотой hh (абсолютная), радиус у моря k * (hh - SEA)
    static Cone cone(double x, double z, double hh, double k, double cr, double cdep) {
        return new Cone(x, z, hh, Math.max(20, k * (hh - SEA)), cr, cdep);
    }

    static double coneShape(Cone c, double d) {
        if (d >= c.r) return SEA - 3 - (d - c.r) * 0.8;
        double v = SEA - 3 + (c.h - SEA + 3) * Math.pow(1 - d / c.r, 1.35);
        if (c.cr > 0 && d < c.cr) {
            double q = d / c.cr;
            v = c.rim() - c.cdep * (1 - q * q);
        }
        return v;
    }

    // высота столбца с островами: h на входе это рельеф океана. Пишет hit, если точка на острове или его склоне
    public double apply(double x, double z, double h, Hit hit) {
        hit.clear();
        int gi = (int) Math.floor(x / CELL), gj = (int) Math.floor(z / CELL);
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                Isle is = cell(i, j);
                if (is == null) continue;
                double dx = x - is.x, dz = z - is.z;
                if (dx * dx + dz * dz > is.ext * is.ext) continue;
                double v = shape(is, x, z, hit);
                if (v > h) {
                    h = v;
                    hit.isle = is;
                }
            }
        if (hit.isle == null) hit.clear();
        return h;
    }

    private double shape(Isle is, double x, double z, Hit hit) {
        double best = Double.NEGATIVE_INFINITY;
        Cone bc = null;
        double bd = 0;
        for (Cone c : is.cones) {
            if (is.kind == ICE && is.var == 9) break;
            double d = Math.hypot(x - c.x, z - c.z);
            double v = coneShape(c, d);
            if (v > best) { best = v; bc = c; bd = d; }
        }
        boolean crater = bc != null && bc.cr > 0 && bd < bc.cr;
        if (is.kind == VOLCANO) {
            if (!crater) best += 2.5 * jag.noise(x / 23, z / 23) * Macro.ss(SEA - 3, SEA + 8, best);
            if (is.var == 3) {
                double d = Math.hypot(x - is.x, z - is.z);
                double ring = 1 - Math.abs(d - is.ringR) / is.ringW;
                double a = Math.atan2(z - is.z, x - is.x) - is.angle;
                a = Math.abs(Math.atan2(Math.sin(a), Math.cos(a)));
                double rv;
                if (ring > 0) rv = SEA - 3 + (is.ringH + 3) * Math.pow(ring, 0.9) + 3 * jag.noise(x / 19, z / 19);
                else rv = d < is.ringR ? SEA - 9 : SEA - 3 - (d - is.ringR - is.ringW) * 0.8;
                // пролив в кольце: лагуна соединена с морем
                rv = Math.min(rv, SEA - 5 + 60 * Macro.ss(0.16, 0.3, a));
                if (d < is.ringR && rv < SEA - 9) rv = SEA - 9;
                if (rv > best) { best = rv; crater = false; bc = null; bd = d; }
            }
        } else {
            if (is.var == 9) {
                double ca = Math.cos(is.angle), sa = Math.sin(is.angle);
                double u = (x - is.x) * ca + (z - is.z) * sa, w = -(x - is.x) * sa + (z - is.z) * ca;
                w += 14 * jag2.noise(u / 160, 3.1);
                double au = Math.abs(u) / is.len, aw = Math.abs(w) / is.wid;
                double along = Math.max(0, 1 - au * au);
                double v = aw < 1 && along > 0 ? SEA - 3 + (is.ridgeH + 3) * Math.pow(1 - aw, 1.05) * Math.pow(along, 0.6) : Double.NEGATIVE_INFINITY;
                double skirt = SEA - 3 - Math.max(0, Math.hypot(Math.max(0, Math.abs(u) - is.len), Math.max(0, Math.abs(w) - is.wid))) * 0.8;
                best = Math.max(v, skirt);
                bd = Math.hypot(x - is.x, z - is.z);
            }
            for (double[] p : is.peaks) {
                double d = Math.hypot(x - p[0], z - p[1]);
                if (d < p[3]) best = Math.max(best, SEA - 3 + (p[2] + 3) * Math.pow(1 - d / p[3], 1.2));
            }
            if (!crater && best > SEA - 3) {
                // рваные грани льда
                double n = 1 - Math.abs(jag.noise(x / 36, z / 36)), n2 = 1 - Math.abs(jag2.noise(x / 13, z / 13));
                best = SEA - 3 + (best - SEA + 3) * (0.74 + 0.2 * n + 0.1 * n2);
            }
        }
        hit.cone = bc;
        hit.d = bd;
        hit.crater = crater;
        double top = is.kind == ICE && is.var == 9 ? SEA + is.ridgeH : bc != null ? bc.h : SEA + is.ringH;
        hit.t = Macro.clamp((best - SEA) / Math.max(1, top - SEA), 0, 1);
        return best;
    }

    // уровень жидкости в кратере (лава или вода) в точке или NaN
    public static double craterFluid(Hit hit) {
        if (!hit.crater || hit.cone == null) return Double.NaN;
        Cone c = hit.cone;
        return Math.floor(c.rim()) - 3;
    }

    // ходы во льду (вариант 5): {низ, верх} хода над точкой или null. Три трубы из центра наружу
    public double[] tunnel(Isle is, double x, double z) {
        if (is.kind != ICE || is.var != 5) return null;
        Cone c = is.cones[0];
        double dx = x - is.x, dz = z - is.z, d = Math.hypot(dx, dz);
        if (d > c.r * 1.05) return null;
        double[] best = null;
        for (int k = 0; k < 3; k++) {
            double a = is.angle + k * 2.1, ax = Math.cos(a), az = Math.sin(a);
            double along = dx * ax + dz * az, side = -dx * az + dz * ax;
            if (along < -6) continue;
            side -= 9 * Math.sin(along / 37 + k);
            double rad = 3.6;
            if (Math.abs(side) >= rad) continue;
            double yc = SEA + 12 + k * 9 + 5 * Math.sin(along / 29 + k * 1.7);
            double hy = Math.sqrt(rad * rad - side * side) * 1.15;
            double[] r = { yc - hy, yc + hy };
            if (best == null || r[0] < best[0]) best = r;
        }
        return best;
    }
}
