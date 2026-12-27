package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Nation;
import dev.cld.kingdoms.world.SiteType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Форма поселения: контур стены как многоугольник вокруг центра, в долях радиуса.
// Любая точка контура видна из центра, поэтому граница задаётся расстоянием по лучу.
public final class Shape {
    public static final int CIRCLE = 0, OVAL = 1, SQUARE = 2, STAR = 3, POLY = 4, RHOMB = 5, HORSESHOE = 6, CRESCENT = 7,
            TERRAIN = 8, DOUBLE = 9, CITADEL = 10, MAZE = 11;
    // круг с внутренним кольцом у столицы: города, начатые до 0.4.0
    public static final int LEGACY = 12;
    public static final String[] KEYS = {"circle", "oval", "square", "star", "poly", "rhomb", "horseshoe", "crescent", "terrain", "double", "citadel", "maze", "legacy"};

    public final int kind;
    // вершины против часовой стрелки по углу, null у круга
    private final double[] vx, vz, ang;
    // сторона i (от вершины i к следующей) открыта к воде: стены на ней нет
    private final boolean[] open;
    // вершины, где стоит угловая башня
    public final List<double[]> corners = new ArrayList<>();
    public final double max;

    private Shape(int kind, List<double[]> pts, List<Boolean> openEdges, boolean cornerTowers) {
        this.kind = kind;
        if (pts == null) {
            vx = vz = ang = null;
            open = null;
            max = 1;
            return;
        }
        int n = pts.size();
        // стороны помечены по исходному порядку вершин, он уже идёт по углу: находим только начало
        int first = 0;
        double low = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double a = angle(pts.get(i)[0], pts.get(i)[1]);
            if (a < low) {
                low = a;
                first = i;
            }
        }
        vx = new double[n];
        vz = new double[n];
        ang = new double[n];
        open = new boolean[n];
        double m = 0;
        for (int i = 0; i < n; i++) {
            int j = (first + i) % n;
            vx[i] = pts.get(j)[0];
            vz[i] = pts.get(j)[1];
            ang[i] = angle(vx[i], vz[i]);
            open[i] = openEdges != null && openEdges.get(j);
            m = Math.max(m, Math.hypot(vx[i], vz[i]));
        }
        max = m;
        if (cornerTowers) for (int i = 0; i < n; i++) corners.add(new double[]{vx[i], vz[i]});
    }

    private static double angle(double x, double z) {
        double a = Math.atan2(z, x);
        return a < 0 ? a + Math.PI * 2 : a;
    }

    private int sector(double a) {
        int n = ang.length;
        for (int i = 0; i < n - 1; i++) if (a >= ang[i] && a < ang[i + 1]) return i;
        return n - 1;
    }

    // расстояние до границы по лучу под углом a, в долях радиуса
    public double f(double a) {
        if (vx == null) return 1;
        a = a % (Math.PI * 2);
        if (a < 0) a += Math.PI * 2;
        int i = sector(a), j = (i + 1) % vx.length;
        double ex = vx[j] - vx[i], ez = vz[j] - vz[i];
        double dx = Math.cos(a), dz = Math.sin(a);
        double den = dx * ez - dz * ex;
        if (Math.abs(den) < 1e-9) return Math.hypot(vx[i], vz[i]);
        return (vx[i] * ez - vz[i] * ex) / den;
    }

    // радиус круга, на границе которого лежала бы точка: внутри контура меньше 1 радиуса стены
    public double gauge(double x, double z) {
        if (vx == null) return Math.hypot(x, z);
        double r = Math.hypot(x, z);
        if (r < 1e-6) return 0;
        return r / f(angle(x, z));
    }

    // расстояние в блоках до стены радиуса R: внутри отрицательное
    public double off(double x, double z, double R) {
        if (vx == null) return Math.hypot(x, z) - R;
        int i = sector(angle(x, z)), j = (i + 1) % vx.length;
        double ex = vx[j] - vx[i], ez = vz[j] - vz[i];
        double len = Math.hypot(ex, ez);
        // нормаль наружу: контур идёт против часовой стрелки
        double nx = ez / len, nz = -ex / len;
        return (x - vx[i] * R) * nx + (z - vz[i] * R) * nz;
    }

    public boolean openAt(double x, double z) {
        return open != null && open[sector(angle(x, z))];
    }

    public boolean openDir(double a) {
        if (open == null) return false;
        a = a % (Math.PI * 2);
        if (a < 0) a += Math.PI * 2;
        return open[sector(a)];
    }

    public boolean hasOpen() {
        if (open == null) return false;
        for (boolean b : open) if (b) return true;
        return false;
    }

    // концы открытой стороны: там стоят башни-маяки
    public List<double[]> horns() {
        List<double[]> out = new ArrayList<>();
        if (open == null) return out;
        int n = open.length;
        for (int i = 0; i < n; i++) {
            int prev = (i + n - 1) % n;
            if (open[i] != open[prev]) out.add(new double[]{vx[i], vz[i]});
        }
        return out;
    }

    // контур для карты и проверок: точки в блоках вокруг центра
    public List<double[]> outline(double R, int steps) {
        List<double[]> out = new ArrayList<>();
        if (vx == null) {
            for (int i = 0; i < steps; i++) {
                double a = i * 2 * Math.PI / steps;
                out.add(new double[]{Math.cos(a) * R, Math.sin(a) * R});
            }
        } else {
            for (int i = 0; i < vx.length; i++) out.add(new double[]{vx[i] * R, vz[i] * R});
        }
        return out;
    }

    private static double[] rot(double x, double z, int quarter) {
        // четверть оборота: 0 открытая сторона на юг (+z), 1 на запад, 2 на север, 3 на восток
        return switch (quarter & 3) {
            case 1 -> new double[]{-z, x};
            case 2 -> new double[]{-x, -z};
            case 3 -> new double[]{z, -x};
            default -> new double[]{x, z};
        };
    }

    // side: сторона воды как у порта (1 юг, 2 запад, 3 север, 4 восток), 0 если воды нет.
    // radii: готовые радиусы 16 вершин для контура по рельефу или null
    public static Shape of(int kind, long seed, SiteType type, int side, double[] radii) {
        Random rnd = new Random(seed ^ 0x5A17E);
        List<double[]> p = new ArrayList<>();
        List<Boolean> open = null;
        boolean towers = true;
        switch (kind) {
            case OVAL -> {
                boolean wide = rnd.nextBoolean();
                double a = wide ? 1.22 : 0.84, b = wide ? 0.84 : 1.22;
                for (int i = 0; i < 48; i++) {
                    double t = i * 2 * Math.PI / 48;
                    p.add(new double[]{Math.cos(t) * a, Math.sin(t) * b});
                }
                towers = false;
            }
            case SQUARE -> {
                p.add(new double[]{1, 1});
                p.add(new double[]{-1, 1});
                p.add(new double[]{-1, -1});
                p.add(new double[]{1, -1});
            }
            case STAR -> {
                // восемь бастионов по диагоналям, ворота в углублениях между ними
                for (int i = 0; i < 16; i++) {
                    double t = i * Math.PI / 8;
                    double r = (i & 1) == 1 ? 1.22 : 0.9;
                    p.add(new double[]{Math.cos(t) * r, Math.sin(t) * r});
                }
            }
            case POLY, MAZE -> {
                int n = type == SiteType.CASTLE ? 6 : 8;
                double r = 1 / Math.cos(Math.PI / n);
                // ворота на осях приходятся на середины сторон
                double shift = n == 8 ? Math.PI / 8 : 0;
                for (int i = 0; i < n; i++) {
                    double t = shift + i * 2 * Math.PI / n;
                    p.add(new double[]{Math.cos(t) * r, Math.sin(t) * r});
                }
            }
            case RHOMB -> {
                p.add(new double[]{1.25, 0});
                p.add(new double[]{0, 1.25});
                p.add(new double[]{-1.25, 0});
                p.add(new double[]{0, -1.25});
            }
            case HORSESHOE -> {
                // полукруг от воды и прямые бока до самого берега
                open = new ArrayList<>();
                int q = Math.max(0, side - 1);
                double[] a = rot(1, 1.0, q), b = rot(-1, 1.0, q);
                List<double[]> raw = new ArrayList<>();
                List<Boolean> rawOpen = new ArrayList<>();
                raw.add(a);
                rawOpen.add(true);
                raw.add(b);
                rawOpen.add(false);
                for (int i = 0; i <= 24; i++) {
                    double t = Math.PI + i * Math.PI / 24;
                    raw.add(rot(Math.cos(t), Math.sin(t), q));
                    rawOpen.add(false);
                }
                p = raw;
                open = rawOpen;
                towers = false;
            }
            case CRESCENT -> {
                // круг с бухтой: вырез другим кругом со стороны воды
                open = new ArrayList<>();
                int q = Math.max(0, side - 1);
                double d = 1.02, rho = 0.62, big = 1.05;
                int n = 72;
                double[] rr = new double[n];
                boolean[] bay = new boolean[n];
                for (int i = 0; i < n; i++) {
                    double t = i * 2 * Math.PI / n;
                    double phi = t - Math.PI / 2;
                    double s = d * Math.sin(phi);
                    rr[i] = big;
                    if (Math.cos(phi) > 0 && Math.abs(s) < rho) {
                        double near = d * Math.cos(phi) - Math.sqrt(rho * rho - s * s);
                        if (near < big) {
                            rr[i] = near;
                            bay[i] = true;
                        }
                    }
                }
                for (int i = 0; i < n; i++) {
                    double t = i * 2 * Math.PI / n;
                    p.add(rot(Math.cos(t) * rr[i], Math.sin(t) * rr[i], q));
                    // край бухты тоже без стены: иначе от рога к воде шла бы стена поперёк набережной
                    open.add(bay[i] || bay[(i + 1) % n]);
                }
                towers = false;
            }
            case TERRAIN -> {
                int n = 16;
                double[] r = new double[n];
                for (int i = 0; i < n; i++) r[i] = radii != null ? radii[i] : 0.82 + rnd.nextDouble() * 0.36;
                // соседние вершины не должны давать острых зубцов
                for (int pass = 0; pass < 2; pass++) {
                    double[] s = r.clone();
                    for (int i = 0; i < n; i++) r[i] = (s[(i + n - 1) % n] + s[i] * 2 + s[(i + 1) % n]) / 4;
                }
                for (int i = 0; i < n; i++) {
                    double t = (i + 0.5) * 2 * Math.PI / n;
                    p.add(new double[]{Math.cos(t) * r[i], Math.sin(t) * r[i]});
                }
            }
            default -> {
                return new Shape(kind, null, null, false);
            }
        }
        return new Shape(kind, p, open, towers);
    }

    // прямоугольная стена цитадели вокруг дворца: полуширина и полуглубина в долях большей из них
    public static Shape box(double a, double b) {
        List<double[]> p = new ArrayList<>();
        p.add(new double[]{a, b});
        p.add(new double[]{-a, b});
        p.add(new double[]{-a, -b});
        p.add(new double[]{a, -b});
        return new Shape(SQUARE, p, null, true);
    }

    // какие формы владелец разрешил народу и виду поселения (анкета answers/05_formy_gorodov.md)
    private static boolean allowed(int kind, Nation n, SiteType t) {
        boolean N = n == Nation.NORTH, M = n == Nation.MIDLAND, D = n == Nation.DESERT;
        boolean cap = t == SiteType.CAPITAL, city = t == SiteType.CITY || t == SiteType.RUIN, castle = t == SiteType.CASTLE, vil = t == SiteType.VILLAGE;
        return switch (kind) {
            case CIRCLE -> city || castle;
            case OVAL -> D && (city || vil);
            case STAR -> D && (cap || castle);
            case POLY -> cap || city || castle;
            case RHOMB -> N && (city || castle || vil);
            case HORSESHOE, CRESCENT -> cap || city;
            case TERRAIN -> (N || D) && (city || castle || vil);
            case DOUBLE, CITADEL -> (N || M) && (cap || castle);
            case MAZE -> D && (cap || city);
            default -> false;
        };
    }

    // Выбор по месту: у воды подкова или полумесяц, на холме цитадель, на равнине одна из остальных.
    public static int pick(Nation n, SiteType t, long seed, boolean water, boolean hill) {
        Random rnd = new Random(seed ^ 0xF0124A);
        List<Integer> pool = new ArrayList<>();
        if (water) for (int k : new int[]{HORSESHOE, CRESCENT}) if (allowed(k, n, t)) pool.add(k);
        if (pool.isEmpty() && hill && allowed(CITADEL, n, t)) pool.add(CITADEL);
        if (pool.isEmpty()) {
            for (int k : new int[]{CIRCLE, OVAL, STAR, POLY, RHOMB, TERRAIN, DOUBLE, MAZE}) if (allowed(k, n, t)) pool.add(k);
        }
        return pool.isEmpty() ? CIRCLE : pool.get(rnd.nextInt(pool.size()));
    }
}
