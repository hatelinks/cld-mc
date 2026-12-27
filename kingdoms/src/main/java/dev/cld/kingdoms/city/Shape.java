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
        this(kind, pts, openEdges, cornerTowers, null);
    }

    // cornerAt: у каких вершин стоит угловая башня, null значит у всех или ни у одной
    private Shape(int kind, List<double[]> pts, List<Boolean> openEdges, boolean cornerTowers, List<Boolean> cornerAt) {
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
        for (int i = 0; i < n; i++) {
            boolean c = cornerAt != null ? cornerAt.get((first + i) % n) : cornerTowers;
            if (c) corners.add(new double[]{vx[i], vz[i]});
        }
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
        return of(kind, seed, 0, type, side, radii);
    }

    // form: 0 старые общие контуры, от 1 свой контур у каждого поселения
    public static Shape of(int kind, long seed, int form, SiteType type, int side, double[] radii) {
        if (form > 0 && kind != LEGACY) return unique(kind, seed, form, type, side, radii);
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

    // Свой контур поселения. Вид формы тот же, а размеры, число сторон, поворот и выступы берутся из сида.
    private static Shape unique(int kind, long seed, int form, SiteType type, int side, double[] radii) {
        Random rnd = new Random((seed * 31 + form) * 0x9E3779B97F4A7C15L ^ 0x5A17E);
        List<double[]> p = new ArrayList<>();
        List<Boolean> open = null, corner = null;
        boolean towers = true;
        int q = Math.max(0, side - 1);
        boolean castle = type == SiteType.CASTLE;
        switch (kind) {
            case OVAL -> {
                // вытянутый овал под любым углом, от мягкого до почти прямоугольного
                double a = 1.1 + rnd.nextDouble() * 0.28, b = 1.02 / a - rnd.nextDouble() * 0.04;
                double e = 2 + rnd.nextDouble() * 2, th = rnd.nextDouble() * Math.PI * 2;
                // один конец шире другого, как у яйца
                double egg = rnd.nextDouble() * 0.12;
                for (int i = 0; i < 48; i++) {
                    double t = i * 2 * Math.PI / 48, u = t - th;
                    double r = (1 + egg * Math.cos(u)) / Math.pow(Math.pow(Math.abs(Math.cos(u) / a), e) + Math.pow(Math.abs(Math.sin(u) / b), e), 1 / e);
                    p.add(new double[]{Math.cos(t) * r, Math.sin(t) * r});
                }
                towers = false;
            }
            case SQUARE -> {
                double a = 0.85 + rnd.nextDouble() * 0.25, b = 0.85 + rnd.nextDouble() * 0.25;
                double[][] c = {{a, b}, {-a, b}, {-a, -b}, {a, -b}};
                for (int i = 0; i < 4; i++) {
                    double cut = rnd.nextInt(3) == 0 ? 0 : 0.14 + rnd.nextDouble() * 0.16;
                    if (cut == 0) {
                        p.add(c[i]);
                        continue;
                    }
                    // срезанный угол: две вершины по ходу обхода
                    double sx = Math.signum(c[i][0]), sz = Math.signum(c[i][1]);
                    double[] onX = {c[i][0], c[i][1] - sz * cut}, onZ = {c[i][0] - sx * cut, c[i][1]};
                    boolean xFirst = sx * sz > 0;
                    p.add(xFirst ? onX : onZ);
                    p.add(xFirst ? onZ : onX);
                }
            }
            case STAR -> {
                // бастионы разной длины, между ними углубления на осях улиц
                int n = castle ? (rnd.nextBoolean() ? 4 : 8) : (rnd.nextBoolean() ? 8 : 12);
                boolean blunt = rnd.nextBoolean();
                for (int i = 0; i < n; i++) {
                    double t0 = i * 2 * Math.PI / n, t1 = (i + 0.5) * 2 * Math.PI / n, w = Math.PI / n * 0.3;
                    double in = 0.84 + rnd.nextDouble() * 0.1, tip = (n == 4 ? 1.2 : 1.1) + rnd.nextDouble() * 0.2;
                    p.add(new double[]{Math.cos(t0) * in, Math.sin(t0) * in});
                    if (blunt) {
                        p.add(new double[]{Math.cos(t1 - w) * tip, Math.sin(t1 - w) * tip});
                        p.add(new double[]{Math.cos(t1 + w) * tip, Math.sin(t1 + w) * tip});
                    } else {
                        p.add(new double[]{Math.cos(t1) * tip, Math.sin(t1) * tip});
                    }
                }
            }
            case POLY, MAZE -> {
                // неправильный многоугольник: стороны и углы у каждого свои
                int n = castle ? 5 + rnd.nextInt(3) : 6 + rnd.nextInt(6);
                double r0 = 1 / Math.cos(Math.PI / n), shift = rnd.nextDouble() * 2 * Math.PI / n;
                for (int i = 0; i < n; i++) {
                    double t = shift + (i + (rnd.nextDouble() - 0.5) * 0.3) * 2 * Math.PI / n;
                    double r = r0 * (0.9 + rnd.nextDouble() * 0.2);
                    p.add(new double[]{Math.cos(t) * r, Math.sin(t) * r});
                }
            }
            case RHOMB -> {
                // ромб разной вытянутости, иногда с плечами между вершинами
                double a = 1.08 + rnd.nextDouble() * 0.3, b = 1.0 + rnd.nextDouble() * 0.2;
                if (rnd.nextBoolean()) {
                    double s = a;
                    a = b;
                    b = s;
                }
                double[][] tips = {{a, 0}, {0, b}, {-a, 0}, {0, -b}};
                for (int i = 0; i < 4; i++) {
                    p.add(tips[i]);
                    if (rnd.nextInt(3) == 0) {
                        double[] nx = tips[(i + 1) % 4];
                        double k = 1.12 + rnd.nextDouble() * 0.14;
                        p.add(new double[]{(tips[i][0] + nx[0]) / 2 * k, (tips[i][1] + nx[1]) / 2 * k});
                    }
                }
            }
            case HORSESHOE -> {
                // бока разной длины, тыл дугой или ломаной
                double len = 0.8 + rnd.nextDouble() * 0.45, deep = 0.85 + rnd.nextDouble() * 0.35;
                int seg = rnd.nextBoolean() ? 24 : 3 + rnd.nextInt(4);
                open = new ArrayList<>();
                corner = new ArrayList<>();
                p.add(rot(1, len, q));
                open.add(true);
                corner.add(false);
                p.add(rot(-1, len, q));
                open.add(false);
                corner.add(false);
                for (int i = 0; i <= seg; i++) {
                    double t = Math.PI + i * Math.PI / seg;
                    double k = seg < 24 && i > 0 && i < seg ? 0.94 + rnd.nextDouble() * 0.14 : 1;
                    p.add(rot(Math.cos(t) * k, Math.sin(t) * deep * k, q));
                    open.add(false);
                    corner.add(seg < 24);
                }
            }
            case CRESCENT -> {
                // бухта своей ширины и глубины, сдвинута вбок, берег со стороны суши волной
                open = new ArrayList<>();
                double d = 0.95 + rnd.nextDouble() * 0.15, rho = Math.min(d - 0.4, 0.5 + rnd.nextDouble() * 0.22), big = 1.0 + rnd.nextDouble() * 0.1;
                double off = (rnd.nextDouble() - 0.5) * 0.5, amp = 0.03 + rnd.nextDouble() * 0.05, ph = rnd.nextDouble() * 6.28;
                int lobes = 3 + rnd.nextInt(4), n = 72;
                double[] rr = new double[n];
                boolean[] bay = new boolean[n];
                for (int i = 0; i < n; i++) {
                    double t = i * 2 * Math.PI / n;
                    double phi = t - Math.PI / 2 - off;
                    double s = d * Math.sin(phi);
                    rr[i] = big * (1 + amp * Math.cos(lobes * t + ph));
                    if (Math.cos(phi) > 0 && Math.abs(s) < rho) {
                        double near = d * Math.cos(phi) - Math.sqrt(rho * rho - s * s);
                        if (near < rr[i]) {
                            rr[i] = near;
                            bay[i] = true;
                        }
                    }
                }
                for (int i = 0; i < n; i++) {
                    double t = i * 2 * Math.PI / n;
                    p.add(rot(Math.cos(t) * rr[i], Math.sin(t) * rr[i], q));
                    open.add(bay[i] || bay[(i + 1) % n]);
                }
                towers = false;
            }
            case TERRAIN -> {
                int n = 16;
                double[] r = new double[n];
                for (int i = 0; i < n; i++) r[i] = (radii != null ? radii[i] : 0.82 + rnd.nextDouble() * 0.36) + (rnd.nextDouble() - 0.5) * 0.2;
                double[] s = r.clone();
                for (int i = 0; i < n; i++) r[i] = (s[(i + n - 1) % n] + s[i] * 2 + s[(i + 1) % n]) / 4;
                // часть вершин пропадает: где стена шла по дуге, получается длинная прямая сторона
                boolean[] keep = new boolean[n];
                int left = 0;
                for (int i = 0; i < n; i++) {
                    keep[i] = rnd.nextInt(5) < 3;
                    if (keep[i]) left++;
                }
                for (int i = 0; i < n && left < 7; i += 2) {
                    if (!keep[i]) {
                        keep[i] = true;
                        left++;
                    }
                }
                for (int i = 0; i < n; i++) {
                    if (!keep[i] && keep[(i + 1) % n] && keep[(i + n - 1) % n]) continue;
                    double t = (i + 0.5) * 2 * Math.PI / n;
                    p.add(new double[]{Math.cos(t) * r[i], Math.sin(t) * r[i]});
                }
            }
            default -> {
                // круг, двойное кольцо, цитадель: внешняя стена округлая, но у каждого своя
                int v = rnd.nextInt(6);
                double[] r = new double[48];
                if (v == 0) {
                    // волнистый круг
                    int k1 = 2 + rnd.nextInt(3), k2 = 4 + rnd.nextInt(4);
                    double a1 = 0.06 + rnd.nextDouble() * 0.08, a2 = 0.03 + rnd.nextDouble() * 0.04, p1 = rnd.nextDouble() * 6.28, p2 = rnd.nextDouble() * 6.28;
                    for (int i = 0; i < 48; i++) {
                        double t = i * 2 * Math.PI / 48;
                        r[i] = 1 + a1 * Math.cos(k1 * t + p1) + a2 * Math.cos(k2 * t + p2);
                    }
                } else if (v == 1) {
                    // многогранник со своими сторонами
                    int n = (castle ? 5 : 6) + rnd.nextInt(9);
                    double shift = rnd.nextDouble() * 2 * Math.PI / n;
                    for (int i = 0; i < n; i++) {
                        double t = shift + (i + (rnd.nextDouble() - 0.5) * 0.3) * 2 * Math.PI / n;
                        double rr = (n < 8 ? 1.1 : 1.03) * (0.88 + rnd.nextDouble() * 0.24);
                        p.add(new double[]{Math.cos(t) * rr, Math.sin(t) * rr});
                    }
                    r = null;
                } else if (v == 2) {
                    // круг с несколькими округлыми выступами разной величины
                    int m = 2 + rnd.nextInt(5);
                    double ph = rnd.nextDouble() * 6.28;
                    double[] h = new double[m];
                    for (int i = 0; i < m; i++) h[i] = 0.08 + rnd.nextDouble() * 0.24;
                    for (int i = 0; i < 48; i++) {
                        double t = i * 2 * Math.PI / 48;
                        double u = (t - ph) * m / (2 * Math.PI);
                        int lobe = Math.floorMod((int) Math.floor(u + 0.5), m);
                        double c = Math.cos((u - Math.floor(u + 0.5)) * 2 * Math.PI);
                        r[i] = 0.95 + h[lobe] * Math.pow(Math.max(0, c), 3);
                    }
                } else if (v == 3) {
                    // скруглённый прямоугольник под своим углом
                    double a = 0.95 + rnd.nextDouble() * 0.3, b = 0.8 + rnd.nextDouble() * 0.25, e = 2.6 + rnd.nextDouble() * 3, th = rnd.nextDouble() * Math.PI;
                    for (int i = 0; i < 48; i++) {
                        double u = i * 2 * Math.PI / 48 - th;
                        r[i] = 1 / Math.pow(Math.pow(Math.abs(Math.cos(u) / a), e) + Math.pow(Math.abs(Math.sin(u) / b), e), 1 / e);
                    }
                } else if (v == 4) {
                    // круг со срезанными прямыми сторонами: одна, две или три хорды
                    int cuts = 1 + rnd.nextInt(3);
                    double[] dir = new double[cuts], at = new double[cuts];
                    double d0 = rnd.nextDouble() * 6.28;
                    for (int c = 0; c < cuts; c++) {
                        dir[c] = d0 + c * (1.6 + rnd.nextDouble() * 1.0);
                        at[c] = 0.62 + rnd.nextDouble() * 0.26;
                    }
                    double big = 1.04 + cuts * 0.04;
                    for (int i = 0; i < 48; i++) {
                        double t = i * 2 * Math.PI / 48;
                        r[i] = big;
                        for (int c = 0; c < cuts; c++) {
                            double cs = Math.cos(t - dir[c]);
                            if (cs > 0.05) r[i] = Math.min(r[i], at[c] / cs);
                        }
                    }
                } else {
                    // капля: один конец широкий, другой узкий, с лёгкой волной
                    double g = 0.12 + rnd.nextDouble() * 0.14, th = rnd.nextDouble() * 6.28, w = rnd.nextDouble() * 0.06, ph = rnd.nextDouble() * 6.28;
                    int k = 3 + rnd.nextInt(3);
                    for (int i = 0; i < 48; i++) {
                        double t = i * 2 * Math.PI / 48;
                        r[i] = 1 + g * Math.cos(t - th) + g * 0.5 * Math.cos(2 * (t - th)) + w * Math.cos(k * t + ph);
                    }
                }
                if (r != null) {
                    for (int i = 0; i < 48; i++) {
                        double t = i * 2 * Math.PI / 48;
                        p.add(new double[]{Math.cos(t) * r[i], Math.sin(t) * r[i]});
                    }
                    towers = false;
                }
            }
        }
        if (towers && open == null) p = gateFlats(p);
        return new Shape(kind, p, open, towers, corner);
    }

    // Ворота стоят на осях улиц. Если на ось попал угол стены, угол срезается в короткую прямую сторону под ворота.
    private static List<double[]> gateFlats(List<double[]> pts) {
        double d = 0.1;
        List<double[]> p = pts;
        for (int k = 0; k < 4; k++) {
            double axis = k * Math.PI / 2;
            boolean hit = false;
            for (double[] v : p) if (Math.abs(turn(angle(v[0], v[1]) - axis)) < d) hit = true;
            if (!hit) continue;
            Shape cur = new Shape(POLY, p, null, false);
            List<double[]> next = new ArrayList<>();
            for (double[] v : p) if (Math.abs(turn(angle(v[0], v[1]) - axis)) >= d) next.add(v);
            for (double a : new double[]{axis - d, axis + d}) {
                double f = cur.f(a);
                next.add(new double[]{Math.cos(a) * f, Math.sin(a) * f});
            }
            next.sort((u, w) -> Double.compare(angle(u[0], u[1]), angle(w[0], w[1])));
            p = next;
        }
        return p;
    }

    private static double turn(double a) {
        a = a % (Math.PI * 2);
        if (a > Math.PI) a -= Math.PI * 2;
        if (a < -Math.PI) a += Math.PI * 2;
        return a;
    }

    public static final int SIG = 36;
    // контуры считаются разными, если хотя бы по одному лучу расходятся на столько долей радиуса
    public static final double APART = 0.1;

    // подпись контура: расстояние до стены по 36 лучам, в сотых долях радиуса
    public byte[] sig() {
        byte[] out = new byte[SIG];
        for (int i = 0; i < SIG; i++) out[i] = (byte) Math.max(0, Math.min(127, Math.round(f(i * 2 * Math.PI / SIG) * 70)));
        return out;
    }

    // насколько два контура непохожи: наибольшая разница по лучам при лучшем повороте и отражении, в долях радиуса
    public static double differ(byte[] a, byte[] b) {
        double best = Double.MAX_VALUE;
        for (int mirror = 0; mirror < 2; mirror++) {
            for (int sh = 0; sh < SIG; sh++) {
                int worst = 0;
                for (int i = 0; i < SIG && worst < best * 70 + 1; i++) {
                    int j = Math.floorMod(mirror == 0 ? i + sh : sh - i, SIG);
                    worst = Math.max(worst, Math.abs(a[i] - b[j]));
                }
                best = Math.min(best, worst / 70.0);
            }
        }
        return best;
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
