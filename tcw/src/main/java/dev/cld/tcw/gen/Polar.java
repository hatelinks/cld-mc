package dev.cld.tcw.gen;

// полярное море: холодный океан (температура ниже -0.45) покрыт льдинами. Районы REGION, в каждом свой вариант
public final class Polar {
    public static final double COLD = -0.45;
    public static final int REGION = 1400;
    // варианты по номерам анкеты (с нуля): 0 как в видео, 2 припай, 3 дрейф, 4 столовые айсберги, 6 торосы, 7 островки, 9 сугробы
    public static final int[] VARS = { 0, 2, 3, 4, 6, 7, 9 };
    public static final int SEA = Macro.SEA;
    // что в столбце над водой
    public static final int WATER = 0, FLOE = 1, FLOE_SNOW = 2;

    private final long seed;
    private final Simplex isl, holes, drift;

    public Polar(long seed) {
        this.seed = seed ^ 0x9014L;
        isl = new Simplex(this.seed + 1);
        holes = new Simplex(this.seed + 2);
        drift = new Simplex(this.seed + 3);
    }

    double hd(long a, long b, int k) { return Macro.hashD(seed + k * 0x51EDL, a, b); }

    // вариант района и расстояние до края района: {вариант, до края}
    public double[] region(double x, double z) {
        double qx = x + 120 * drift.noise(x / 500, z / 500), qz = z + 120 * drift.noise(x / 500 + 9, z / 500);
        int gi = (int) Math.floor(qx / REGION), gj = (int) Math.floor(qz / REGION);
        double d1 = 1e18, d2 = 1e18;
        int bi = 0, bj = 0;
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                double px = (i + 0.15 + 0.7 * hd(i, j, 1)) * REGION, pz = (j + 0.15 + 0.7 * hd(i, j, 2)) * REGION;
                double d = Math.hypot(qx - px, qz - pz);
                if (d < d1) { d2 = d1; d1 = d; bi = i; bj = j; } else if (d < d2) d2 = d;
            }
        return new double[] { VARS[(int) (hd(bi, bj, 3) * VARS.length)], (d2 - d1) / 2 };
    }

    // скалистые островки (вариант 7): высота над дном или NaN
    public double islet(double x, double z, double[] reg) {
        if ((int) reg[0] != 7) return Double.NaN;
        double n = Macro.fbm(isl, x / 120, z / 120, 3);
        if (n < 0.42) return Double.NaN;
        double k = Macro.ss(0, 160, reg[1]);
        if (k <= 0) return Double.NaN;
        return SEA + 1 + 15 * Macro.ss(0.42, 0.8, n) * k + 2.5 * isl.noise(x / 9, z / 9);
    }

    // клетка льдин: {до ближайшей точки, до второй, i, j}
    private static void cells(double x, double z, double cs, long seed, double[] out) {
        int gi = (int) Math.floor(x / cs), gj = (int) Math.floor(z / cs);
        double d1 = 1e18, d2 = 1e18;
        int bi = 0, bj = 0, bi2 = 0, bj2 = 0;
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                double px = (i + Macro.hashD(seed, i, j)) * cs, pz = (j + Macro.hashD(seed ^ 0x77L, i, j)) * cs;
                double d = Math.hypot(x - px, z - pz);
                if (d < d1) { d2 = d1; bi2 = bi; bj2 = bj; d1 = d; bi = i; bj = j; }
                else if (d < d2) { d2 = d; bi2 = i; bj2 = j; }
            }
        out[0] = d1; out[1] = d2; out[2] = bi; out[3] = bj; out[4] = bi2; out[5] = bj2;
    }

    // лёд в столбце: тип поверхности, толщина гряды торосов, сугроба
    public static final class Ice {
        public int surface;
        // торосы и сугробы: сколько блоков над водой (без айсбергов)
        public int ridge, drift;
        public boolean powder;
        // айсберг: верх (абсолютный) или NaN, плоский ли
        public double berg = Double.NaN;
    }

    public Ice ice(double x, double z, int var, double temp, Ice o) {
        o.surface = WATER; o.ridge = 0; o.drift = 0; o.powder = false; o.berg = Double.NaN;
        double[] c = new double[6];
        double cs = var == 2 ? 34 : var == 3 ? 9 : 14, crack = var == 2 ? 0.8 : var == 3 ? 3.0 : 1.2;
        // дрожание трещин
        double wx = x + 2.5 * drift.noise(x / 11, z / 11), wz = z + 2.5 * drift.noise(x / 11 + 40, z / 11);
        cells(wx, wz, cs, seed ^ var, c);
        boolean floe = c[1] - c[0] > crack;
        double keep = (var == 3 ? 0.45 : 0.92) * (0.3 + 0.7 * Macro.ss(COLD, COLD - 0.13, temp));
        if (Macro.hashD(seed ^ 0xF10EL, (long) c[2], (long) c[3]) > keep) floe = false;
        if (var == 2 && Macro.fbm(holes, x / 45, z / 45, 2) > 0.5) floe = false;
        if (floe) o.surface = Macro.hashD(seed ^ 0x5A0L, (long) c[2], (long) c[3]) < 0.75 ? FLOE_SNOW : FLOE;
        if (var == 6 && c[1] - c[0] < 3.4) {
            long a = (long) c[2] * 73856093L ^ (long) c[3] * 19349663L, b = (long) c[4] * 73856093L ^ (long) c[5] * 19349663L;
            if (Macro.hashD(seed ^ 0x70L, Math.min(a, b), Math.max(a, b)) < 0.3) {
                o.ridge = 1 + (int) (4 * Macro.hashD(seed ^ 0x71L, Math.floorDiv((long) x, 2), Math.floorDiv((long) z, 2)) * (1 - (c[1] - c[0]) / 3.4));
                o.surface = FLOE;
            }
        }
        if (var == 9 && o.surface == FLOE_SNOW) {
            double n = drift.noise(x / 14, z / 14);
            o.drift = n > 0.55 ? 2 : n > 0.15 ? 1 : 0;
            o.powder = drift.noise(x / 6 + 70, z / 6) > 0.55;
        }
        berg(x, z, var, o);
        return o;
    }

    // айсберги: острые из синего льда или столовые
    private void berg(double x, double z, int var, Ice o) {
        double cell = var == 0 ? 110 : var == 4 ? 140 : 150, prob = var == 0 ? 0.4 : var == 4 ? 0.3 : 0.15;
        int gi = (int) Math.floor(x / cell), gj = (int) Math.floor(z / cell);
        for (int i = gi - 1; i <= gi + 1; i++)
            for (int j = gj - 1; j <= gj + 1; j++) {
                if (hd(i, j, 10 + var) > prob) continue;
                double cx = (i + 0.2 + 0.6 * hd(i, j, 11)) * cell, cz = (j + 0.2 + 0.6 * hd(i, j, 12)) * cell;
                double dx = x - cx, dz = z - cz;
                if (var == 4) {
                    double a = hd(i, j, 13) * Math.PI, ca = Math.cos(a), sa = Math.sin(a);
                    double u = dx * ca + dz * sa, w = -dx * sa + dz * ca;
                    double hl = 15 + 20 * hd(i, j, 14), hw = 11 + 14 * hd(i, j, 15);
                    double e = Math.max(Math.abs(u) / hl, Math.abs(w) / hw) + 0.06 * drift.noise(x / 7, z / 7);
                    if (e < 1) {
                        double top = SEA + 10 + 8 * hd(i, j, 16) - (e > 0.93 ? 2 : 0);
                        o.berg = Double.isNaN(o.berg) ? top : Math.max(o.berg, top);
                    }
                } else {
                    double r = 5 + 6 * hd(i, j, 17), hh = 12 + 24 * hd(i, j, 18);
                    if (var != 0) hh *= 0.6;
                    double d = Math.hypot(dx, dz);
                    if (d >= r * 1.2) continue;
                    double n = 1 - Math.abs(isl.noise(x / 4, z / 4));
                    double top = SEA + hh * Math.max(0, 1 - d / r) * (0.75 + 0.25 * n) + (d < r * 1.2 ? 1 : 0);
                    // второй и третий шпиль рядом
                    for (int k = 0; k < 2; k++) {
                        double a = hd(i, j, 20 + k) * Math.PI * 2, ox = cx + r * 0.8 * Math.cos(a), oz = cz + r * 0.8 * Math.sin(a);
                        double d2 = Math.hypot(x - ox, z - oz), r2 = r * 0.55;
                        if (d2 < r2) top = Math.max(top, SEA + hh * 0.55 * (1 - d2 / r2));
                    }
                    if (top > SEA + 0.5) o.berg = Double.isNaN(o.berg) ? top : Math.max(o.berg, top);
                }
            }
    }
}
