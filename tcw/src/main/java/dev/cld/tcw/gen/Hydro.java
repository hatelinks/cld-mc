package dev.cld.tcw.gen;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Сток воды по одному континенту: заполнение впадин от океана (priority flood), накопление стока,
 * русла рек и озёра. Каждая река по построению спускается к океану.
 */
public final class Hydro {
    public static final int G = 40, A_MIN = 50, B = 128;
    // ручьи: сток меньше реки, но больше A_BROOK. Идут по настоящему склону без долины, ступенями
    public static final int A_BROOK = Integer.getInteger("tcw.brook", 4);
    static final float EPS = 0.002f, BREACH = 45;

    public final int ci, cj, nx, nz;
    public final double ox, oz;
    final float[] h, filled, acc;
    final int[] recv;
    final byte[] kind; // 0 суша, 1 океан, 2 чужая ячейка, 3 озеро

    // отрезки рек
    int segN;
    float[] sax, saz, sbx, sbz, sba, sbb, sw, sdep, sR, sAcc;
    // уклон дна реки выше начала отрезка (блоков на блок): по нему дно долины продолжается за верхний конец
    float[] sUp;
    // доля отрезка в конце, где приток уже идёт на уровне большой реки (она шире притока)
    float[] sFlat;
    boolean[] sBrook;
    // верхний отрезок ручья: в его начале родник
    boolean[] sHead;
    // индекс отрезков по корзинам B×B
    final int bnx, bnz;
    int[][] buckets;

    // Свой пул для расчёта рек: в общем пуле ForkJoin он занимал все ядра Мака (замер 31.12, планировщик королевств
    // в новом мире грузил 9 из 10 ядер). Потоков половина ядер, низкий приоритет. -Dtcw.hydroThreads=N
    static final int THREADS = Math.max(1, Integer.getInteger("tcw.hydroThreads", Math.max(2, Runtime.getRuntime().availableProcessors() / 2)));
    private static final java.util.concurrent.ForkJoinPool POOL = new java.util.concurrent.ForkJoinPool(THREADS, p -> {
        java.util.concurrent.ForkJoinWorkerThread t = java.util.concurrent.ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
        t.setName("tcw-hydro-" + t.getPoolIndex());
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    }, null, false);

    // Свой пул только для фоновых потоков, генерация чанков считает реки в общем пуле как раньше:
    // в замере 31.12 генерация стояла 30 с в очереди за планом королевств
    static void par(int n, java.util.function.IntConsumer f) {
        if (!Terrain.background() || Thread.currentThread() instanceof java.util.concurrent.ForkJoinWorkerThread w && w.getPool() == POOL) {
            IntStream.range(0, n).parallel().forEach(f);
            return;
        }
        POOL.submit(() -> IntStream.range(0, n).parallel().forEach(f)).join();
    }

    public Hydro(Macro m, int ci, int cj) {
        this.ci = ci;
        this.cj = cj;
        double half = m.cs * 1.05 + 1700;
        ox = Math.floor((m.cellCenterX(ci, cj) - half) / G) * G;
        oz = Math.floor((m.cellCenterZ(ci, cj) - half) / G) * G;
        nx = (int) (2 * half / G) + 2;
        nz = nx;
        int n = nx * nz;
        h = new float[n];
        filled = new float[n];
        acc = new float[n];
        recv = new int[n];
        kind = new byte[n];
        float[] rain = new float[n], mnt = new float[n], tmp = new float[n], cst = new float[n];

        par(nz, k -> {
            Macro.Sample s = new Macro.Sample();
            for (int i = 0; i < nx; i++) {
                int id = k * nx + i;
                m.sample(ox + i * G, oz + k * G, s);
                h[id] = (float) s.height;
                mnt[id] = (float) s.mountain;
                tmp[id] = (float) s.temp;
                cst[id] = (float) s.coast;
                if (s.cont.ci != ci || s.cont.cj != cj) kind[id] = 2;
                else if (s.height < Macro.SEA) kind[id] = 1;
                rain[id] = (float) (0.3 + 0.7 * (s.humid + 1) / 2 + 0.3 * Macro.ss(250, 500, s.height));
            }
        });

        // priority flood
        Arrays.fill(recv, -1);
        boolean[] done = new boolean[n];
        int[] order = new int[n];
        int on = 0;
        Heap q = new Heap(n);
        for (int id = 0; id < n; id++) {
            if (kind[id] == 2) { done[id] = true; continue; }
            if (kind[id] == 1) {
                done[id] = true;
                filled[id] = Macro.SEA;
                order[on++] = id;
                q.push(id, Macro.SEA);
            }
        }
        while (q.size > 0) {
            int c = q.pop();
            int ci0 = c % nx, ck0 = c / nx;
            for (int dk = -1; dk <= 1; dk++)
                for (int di = -1; di <= 1; di++) {
                    if (di == 0 && dk == 0) continue;
                    int i = ci0 + di, k = ck0 + dk;
                    if (i < 0 || k < 0 || i >= nx || k >= nz) continue;
                    int id = k * nx + i;
                    if (done[id]) continue;
                    done[id] = true;
                    recv[id] = c;
                    float need = filled[c] + EPS - h[id];
                    if (need > 0 && need <= BREACH) {
                        // прорезаем выход из впадины вместо озера
                        filled[id] = h[id];
                        int cur = id, p = c;
                        while (p >= 0 && kind[p] != 1 && filled[p] > filled[cur] - EPS) {
                            filled[p] = filled[cur] - EPS;
                            cur = p;
                            p = recv[p];
                        }
                    } else {
                        filled[id] = Math.max(h[id], filled[c] + EPS);
                        if (filled[id] - h[id] > 1.5f) kind[id] = 3;
                    }
                    order[on++] = id;
                    q.push(id, filled[id]);
                }
        }
        // накопление стока: от истоков к устьям
        for (int id = 0; id < n; id++) acc[id] = kind[id] == 0 || kind[id] == 3 ? rain[id] : 0;
        for (int o = on - 1; o >= 0; o--) {
            int id = order[o];
            if (recv[id] >= 0) acc[recv[id]] += acc[id];
        }
        // углубление русел, монотонно вниз по течению
        float[] bed = new float[n];
        for (int o = 0; o < on; o++) {
            int id = order[o];
            if (kind[id] == 1) { bed[id] = Math.min(Macro.SEA - 2, h[id]); continue; }
            float a = acc[id];
            double cold = Macro.ss(-0.15, -0.55, tmp[id]);
            double deep = 1.5 + Math.min(4, 0.2 * Math.sqrt(a)) + mnt[id] * Math.min(22, 0.8 * Math.sqrt(a)) * (1 + 0.5 * cold);
            deep += 60 * cold * Macro.ss(0.15, 0.5, mnt[id]) * Macro.ss(1400, 150, cst[id]);
            float b = kind[id] == 3 ? filled[id] : (float) (filled[id] - deep);
            int r = recv[id];
            bed[id] = r >= 0 ? Math.max(b, bed[r] + EPS) : b;
        }
        settle(m, bed, mnt, tmp, cst, order, on);
        bedTmp = bed;
        orderTmp = order;
        onTmp = on;
        bnx = (int) Math.ceil((double) nx * G / B) + 1;
        bnz = bnx;
        // сначала только реки: по ним Terrain считает землю для ручьёв, потом brooks() добавляет ручьи
        build(null);
    }

    private float[] subTmp;
    private int[] qTmp;
    private boolean[] headTmp;
    private int[] orderTmp;
    private int onTmp;

    // ручей живой, если по нему вода может течь только вниз до реки, озера или моря
    private static final double BROOK_SLOPE = 1.0, BROOK_CUT = 20, BROOK_DEEP = 7;
    // в мелкой ямке на пути ручей не кончается: берег поднимается до воды, но не выше чем на столько блоков
    static final double BROOK_FILL = 3;
    // сколько точек земли берётся вдоль отрезка ручья
    private static final int NS = 8;

    // Ручьи. Раньше уровень ручья шёл по настоящей земле вдоль линии стока по крупному рельефу, и на буграх
    // вода то поднималась, то опускалась и выливалась из русла. Теперь у ручья своё дно, как у реки:
    // от устья вверх, у каждого узла дно чуть ниже земли (уже с долинами рек), не ниже дна ниже по течению
    // и не круче BROOK_SLOPE. Где для этого пришлось бы резать глубже BROOK_CUT или течь в гору, ручей кончается:
    // там его исток, родник.
    void brooks(Terrain t) {
        int n = nx * nz;
        float[] bed = bedTmp;
        boolean[] alive = new boolean[n];
        // узлы ручьёв по порядку от устья
        int cnt = 0;
        int[] list = new int[onTmp];
        for (int o = 0; o < onTmp; o++) {
            int id = orderTmp[o];
            if (kind[id] == 0 && recv[id] >= 0 && acc[id] < A_MIN && acc[id] >= A_BROOK) list[cnt++] = id;
        }
        // земля в начале отрезка и в трёх точках по пути, все сразу в несколько потоков
        float[] g = new float[cnt * NS];
        final int total = cnt;
        par((total + 255) / 256, part -> {
            Terrain.Column c = new Terrain.Column();
            for (int q = part * 256; q < Math.min(total, part * 256 + 256); q++) {
                int id = list[q], r = recv[id];
                double ax = px(id), az = pz(id), bx = px(r), bz = pz(r);
                double len = Math.sqrt((bx - ax) * (bx - ax) + (bz - az) * (bz - az));
                double fl = kind[r] == 0 ? flat(acc[id], acc[r], len) / Math.max(8, len) : 0;
                for (int e = 0; e < NS; e++) {
                    double tt = (double) e / NS * (1 - fl);
                    g[q * NS + e] = (float) t.ground(this, ax + (bx - ax) * tt, az + (bz - az) * tt, c);
                }
            }
        });
        boolean[] hasUp = new boolean[n];
        // сначала от истоков вниз: какое дно хотелось бы узлу. Чуть ниже земли, а если выше по течению земля
        // ниже (ровное место с буграми), то ещё глубже, но не больше BROOK_DEEP, чтобы верхним было куда течь
        float[] want = new float[n];
        Arrays.fill(want, Float.POSITIVE_INFINITY);
        for (int q = cnt - 1; q >= 0; q--) {
            int id = list[q], r = recv[id];
            double g0 = g[q * NS];
            // самая низкая земля на пути этого узла: дно ниже по течению должно быть ещё ниже
            double shore = kind[r] == 1 ? Macro.SEA + 0.5 : kind[r] == 3 ? bed[r] + 0.5 : Double.NEGATIVE_INFINITY;
            double low = Double.POSITIVE_INFINITY;
            for (int e = 0; e < NS; e++) {
                if (e > 0 && g[q * NS + e] < shore) break;
                low = Math.min(low, g[q * NS + e] - 0.5 + BROOK_FILL);
            }
            double w = Math.max(Math.min(g0 - 1.5, want[id]), g0 - BROOK_DEEP);
            want[id] = (float) w;
            double dx = px(id) - px(r), dz = pz(id) - pz(r), len = Math.max(8, Math.sqrt(dx * dx + dz * dz));
            want[r] = (float) Math.min(want[r], Math.min(w, low - 0.5) - 0.03 * len);
        }
        float[] sub = new float[cnt * NS];
        int[] qOf = new int[n];
        Arrays.fill(qOf, -1);
        for (int q = 0; q < cnt; q++) {
            int id = list[q], r = recv[id];
            boolean to = kind[r] == 1 || kind[r] == 3 || (kind[r] == 0 && (acc[r] >= A_MIN ? recv[r] >= 0 : alive[r]));
            if (!to) continue;
            double dx = px(id) - px(r), dz = pz(id) - pz(r), len = Math.max(8, Math.sqrt(dx * dx + dz * dz));
            double fl = kind[r] == 0 ? flat(acc[id], acc[r], len) : 0;
            double br = kind[r] == 1 ? Math.min(Macro.SEA - 3, bed[r]) : bed[r];
            double piece = Math.max(1, (len - fl) / NS);
            // у моря и озера ручей дошёл до воды: дальше под ним уже дно водоёма, там дно ручья ровное
            double shore = kind[r] == 1 ? Macro.SEA + 0.5 : kind[r] == 3 ? br + 0.5 : Double.NEGATIVE_INFINITY;
            int ne = NS;
            for (int e = 1; e < NS; e++) if (g[q * NS + e] < shore) { ne = e; break; }
            // дно по кускам от нижнего конца вверх: чуть ниже земли, не ниже куска под ним
            boolean ok = true;
            double lo = br;
            // выше ямки дно не выше её берега: иначе в ямке ручей оборвётся
            double[] cap = new double[NS];
            for (int e = 0; e < ne; e++) cap[e] = Math.min(e > 0 ? cap[e - 1] - EPS : Double.POSITIVE_INFINITY, g[q * NS + e] - 0.5 + BROOK_FILL);
            for (int e = NS - 1; e >= 0 && ok; e--) {
                double b = lo;
                if (e < ne) {
                    double ge = g[q * NS + e];
                    double top = Math.min(cap[e], lo + BROOK_SLOPE * piece);
                    double pref = Math.min(ge - 1.5, Math.max(want[id], ge - BROOK_DEEP));
                    b = Math.min(top, Math.max(pref, lo + 0.03 * piece));
                    if (b < lo + EPS || ge - b > BROOK_CUT) ok = false;
                }
                sub[q * NS + e] = (float) b;
                lo = b;
            }
            if (!ok) continue;
            bed[id] = sub[q * NS];
            alive[id] = true;
            qOf[id] = q;
            hasUp[r] = true;
        }
        subTmp = sub;
        qTmp = qOf;
        headTmp = hasUp;
        segN = 0;
        build(alive);
        subTmp = null;
        qTmp = null;
        headTmp = null;
        bedTmp = null;
        orderTmp = null;
    }

    private boolean segment(int id, boolean[] alive) {
        if (!isRiver(id)) return false;
        return acc[id] >= A_MIN || kind[id] != 0 || alive != null && alive[id];
    }

    // отрезки рек и ручьёв и их индекс по корзинам
    private void build(boolean[] alive) {
        int n = nx * nz;
        float[] bed = bedTmp;
        int cnt = 0;
        for (int id = 0; id < n; id++) if (segment(id, alive)) cnt += alive != null && alive[id] ? NS + 1 : 1;
        sax = new float[cnt]; saz = new float[cnt]; sbx = new float[cnt]; sbz = new float[cnt];
        sba = new float[cnt]; sbb = new float[cnt]; sw = new float[cnt]; sdep = new float[cnt]; sR = new float[cnt]; sAcc = new float[cnt];
        sBrook = new boolean[cnt];
        sHead = new boolean[cnt];
        sUp = new float[cnt];
        sFlat = new float[cnt];
        float[] up = new float[n];
        for (int id = 0; id < n; id++) {
            int r = recv[id];
            if (r < 0 || !segment(id, alive)) continue;
            double dx = px(id) - px(r), dz = pz(id) - pz(r), len = Math.max(8, Math.sqrt(dx * dx + dz * dz));
            up[r] = Math.max(up[r], (float) ((bed[id] - bed[r]) / len));
        }
        int[] bc = new int[bnx * bnz];
        int[][] tmpB = new int[bnx * bnz][];
        for (int id = 0; id < n; id++) {
            if (!segment(id, alive)) continue;
            int r = recv[id];
            if (alive != null && alive[id]) {
                brook(id, tmpB, bc);
                continue;
            }
            int s = segN++;
            sax[s] = (float) px(id); saz[s] = (float) pz(id);
            sbx[s] = (float) px(r); sbz[s] = (float) pz(r);
            sba[s] = bed[id];
            sbb[s] = kind[r] == 1 ? Math.min(Macro.SEA - 3, bed[r]) : bed[r];
            float a = acc[id];
            sAcc[s] = a;
            sUp[s] = Math.min(up[id], 1);
            if (kind[r] == 0) {
                double ex = sbx[s] - sax[s], ez = sbz[s] - saz[s];
                sFlat[s] = (float) (flat(a, acc[r], Math.sqrt(ex * ex + ez * ez)) / Math.max(8, Math.sqrt(ex * ex + ez * ez)));
            }
            sw[s] = (float) width(a);
            sdep[s] = (float) Math.min(9, 1.2 + 0.18 * Math.sqrt(a));
            sR[s] = valleyR(id, s);
            put(s, tmpB, bc);
        }
        int[][] nb = new int[bnx * bnz][];
        for (int b = 0; b < tmpB.length; b++) if (tmpB[b] != null) nb[b] = Arrays.copyOf(tmpB[b], bc[b]);
        buckets = nb;
    }

    // ручей: NS коротких отрезков, у каждого своё дно (Hydro.brooks), и ровный кусок у слияния
    private void brook(int id, int[][] tmpB, int[] bc) {
        int r = recv[id], q = qTmp[id];
        float[] bed = bedTmp;
        double ax = px(id), az = pz(id), bx = px(r), bz = pz(r);
        double len = Math.max(8, Math.sqrt((bx - ax) * (bx - ax) + (bz - az) * (bz - az)));
        double fl = kind[r] == 0 ? flat(acc[id], acc[r], len) / len : 0;
        float br = kind[r] == 1 ? Math.min(Macro.SEA - 3, bed[r]) : bed[r];
        float a = acc[id], w = (float) (1.2 + 0.12 * Math.sqrt(a));
        for (int e = 0; e <= NS; e++) {
            if (e == NS && fl <= 0) break;
            double t0 = (double) e / NS * (1 - fl), t1 = e == NS ? 1 : (double) (e + 1) / NS * (1 - fl);
            int s = segN++;
            sax[s] = (float) (ax + (bx - ax) * t0); saz[s] = (float) (az + (bz - az) * t0);
            sbx[s] = (float) (ax + (bx - ax) * t1); sbz[s] = (float) (az + (bz - az) * t1);
            sba[s] = e == NS ? br : subTmp[q * NS + e];
            sbb[s] = e >= NS - 1 ? br : subTmp[q * NS + e + 1];
            sAcc[s] = a;
            sBrook[s] = true;
            sHead[s] = e == 0 && !headTmp[id];
            // узкий и мелкий, долина только в несколько блоков
            sw[s] = w;
            sdep[s] = 1.7f;
            sR[s] = w + 8;
            if (e > 0) sUp[s] = (float) Math.min(1, (sba[s - 1] - sbb[s - 1]) / Math.max(1, len * (1 - fl) / NS));
            // последний отрезок до моря тянем дальше: узел моря по крупному рельефу бывает ещё на пляже
            if (kind[r] == 1 && e == NS - 1) { sbx[s] += (float) ((bx - ax) / len * 30); sbz[s] += (float) ((bz - az) / len * 30); }
            put(s, tmpB, bc);
        }
    }

    private void put(int s, int[][] tmpB, int[] bc) {
        int b0 = (int) Math.floor((Math.min(sax[s], sbx[s]) - sR[s] - ox) / B), b1 = (int) Math.floor((Math.max(sax[s], sbx[s]) + sR[s] - ox) / B);
        int c0 = (int) Math.floor((Math.min(saz[s], sbz[s]) - sR[s] - oz) / B), c1 = (int) Math.floor((Math.max(saz[s], sbz[s]) + sR[s] - oz) / B);
        for (int bk = Math.max(0, c0); bk <= Math.min(bnz - 1, c1); bk++)
            for (int bi = Math.max(0, b0); bi <= Math.min(bnx - 1, b1); bi++) {
                int bid = bk * bnx + bi;
                int[] arr = tmpB[bid];
                if (arr == null) tmpB[bid] = arr = new int[8];
                else if (bc[bid] == arr.length) tmpB[bid] = arr = Arrays.copyOf(arr, arr.length * 2);
                arr[bc[bid]++] = s;
            }
    }

    private float[] bedTmp;

    // самый крутой уклон дна реки: у малых рек пороги, большие текут полого
    static double maxSlope(double a) { return 0.22 - 0.12 * Macro.ss(A_MIN, 1200, a); }

    static double width(double a) { return Math.min(40, 1.5 + 0.55 * Math.sqrt(a)); }

    // сколько блоков в конце отрезка приток идёт уже по руслу реки, в которую впадает: там его дно на её уровне
    static double flat(double a, double ar, double len) { return Math.min(0.6 * len, Math.max(0, width(ar) - width(a))); }

    // Согласование русел между собой. Раньше каждая река знала только своё дно: приток шёл по краю глубокой долины
    // соседней реки на десятки блоков выше её склона, и вода стояла стеной. Теперь дно реки
    // 1) не круче maxSlope: где склон круче, русло врезается в гору глубже, а не падает уступом;
    // 2) не выше склона долины любой реки рядом;
    //    и не выше земли между узлами сетки (берег моря, уступ посреди отрезка);
    // 3) не ниже дна ниже по течению (оно тогда тоже опускается), но не ниже озера или моря, куда река впадает.
    private void settle(Macro m, float[] bed, float[] mnt, float[] tmp, float[] cst, int[] order, int on) {
        for (int pass = 0; pass < 4; pass++) {
            settleRivers(m, bed, mnt, tmp, cst, order, on);
            if (!lowerLakes(bed, mnt, tmp, cst, order, on)) break;
        }
    }

    // Озеро не выше склона чужой долины. Озёра ищутся по крупному рельефу, а долины больших рек потом режут землю
    // на десятки блоков ниже, в том числе берег и дно озера. Тогда у озера нет берега: вода стояла стеной до 90 блоков,
    // а реки через озеро шли ровно на его уровне и висели над долиной (27.12, мир владельца у 1178 1203 и 950 1000).
    // Уровень всего озера опускается до самого низкого склона чужой долины на его узлах, мелкие узлы становятся сушей.
    // Сток самого озера не в счёт: он и так ниже уровня, это выход воды.
    private boolean lowerLakes(float[] bed, float[] mnt, float[] tmp, float[] cst, int[] order, int on) {
        int n = nx * nz;
        int[] exit = new int[n];
        Arrays.fill(exit, -1);
        int lakes = 0;
        for (int o = 0; o < on; o++) {
            int id = order[o], r = recv[id];
            if (kind[id] != 3 || r < 0) continue;
            exit[id] = kind[r] == 3 ? exit[r] : r;
            lakes++;
        }
        if (lakes == 0) return false;
        boolean[] riv = new boolean[n];
        for (int id = 0; id < n; id++) riv[id] = kind[id] == 0 && recv[id] >= 0 && acc[id] >= A_MIN;
        int[] list = new int[lakes];
        int cnt = 0;
        for (int id = 0; id < n; id++) if (exit[id] >= 0) list[cnt++] = id;
        float[] cap = new float[n];
        final int total = cnt;
        final int rad = 12, chainLen = 24;
        par(total, q -> {
            int id = list[q];
            // сток этого озера: первые узлы вниз по течению от выхода
            int[] chain = new int[chainLen];
            int cl = 0;
            for (int c = exit[id]; c >= 0 && cl < chainLen && kind[c] != 1; c = recv[c]) chain[cl++] = c;
            double x0 = px(id), z0 = pz(id);
            int i0 = id % nx, k0 = id / nx;
            double cold = Macro.ss(-0.2, -0.5, tmp[id]) * Macro.ss(0.1, 0.4, mnt[id] + 0.3 * Macro.ss(1500, 300, cst[id]));
            float best = bed[id];
            for (int dk = -rad; dk <= rad; dk++)
                for (int di = -rad; di <= rad; di++) {
                    int i = i0 + di, k = k0 + dk;
                    if (i < 0 || k < 0 || i >= nx || k >= nz) continue;
                    int j = k * nx + i;
                    if (!riv[j]) continue;
                    int rj = recv[j];
                    if (bed[j] >= best - 0.5f && bed[rj] >= best - 0.5f) continue;
                    boolean own = false;
                    for (int c = 0; c < cl && !own; c++) own = chain[c] == j;
                    if (own) continue;
                    double ax = px(j), az = pz(j), ex = px(rj) - ax, ez = pz(rj) - az, l2 = ex * ex + ez * ez;
                    double t = l2 > 0 ? Macro.clamp(((x0 - ax) * ex + (z0 - az) * ez) / l2, 0, 1) : 0;
                    double qx = ax + ex * t - x0, qz = az + ez * t - z0;
                    // вода озера доходит до половины шага сетки от узла
                    double d = Math.max(0, Math.sqrt(qx * qx + qz * qz) - G * 0.5);
                    double b = bed[j] + (bed[rj] - bed[j]) * t;
                    if (b >= best - 0.5) continue;
                    double wj = width(acc[j]);
                    double sr = Math.min(480, wj + 30 + 1.9 * Math.max(0, maxAround(j) + 40 - bed[j]));
                    if (d >= sr) continue;
                    double top = d <= wj ? b : Math.min(Terrain.valley(h[id], b, d, wj, sr, cold, 0, 0.45), Terrain.valley(h[id], b, d, wj, sr, cold, 1 - cold, 0.45));
                    if (top - 0.5 < best) best = (float) (top - 0.5);
                }
            cap[id] = best;
        });
        // уровень озера один на всё озеро (узлы с общим выходом)
        java.util.HashMap<Integer, Float> lvl = new java.util.HashMap<>();
        for (int q = 0; q < cnt; q++) {
            int id = list[q];
            lvl.merge(exit[id], cap[id], Math::min);
        }
        boolean changed = false;
        for (int q = 0; q < cnt; q++) {
            int id = list[q];
            float l = lvl.get(exit[id]);
            if (l >= filled[id] - 0.3f) continue;
            changed = true;
            filled[id] = l;
            if (l - h[id] > 1.5f) bed[id] = l;
            else {
                kind[id] = 0;
                bed[id] = Math.min(l, h[id] - 1.5f);
            }
        }
        return changed;
    }

    private float maxAround(int id) {
        float mx = 0;
        int i0 = id % nx, k0 = id / nx;
        for (int dk = -6; dk <= 6; dk++)
            for (int di = -6; di <= 6; di++) {
                int i = i0 + di, k = k0 + dk;
                if (i < 0 || k < 0 || i >= nx || k >= nz) continue;
                mx = Math.max(mx, h[k * nx + i]);
            }
        return mx;
    }

    private void settleRivers(Macro m, float[] bed, float[] mnt, float[] tmp, float[] cst, int[] order, int on) {
        int n = nx * nz;
        boolean[] riv = new boolean[n];
        int cnt = 0;
        for (int id = 0; id < n; id++) if (kind[id] == 0 && recv[id] >= 0 && acc[id] >= A_MIN) { riv[id] = true; cnt++; }
        if (cnt == 0) return;
        int[] list = new int[cnt];
        cnt = 0;
        // нижняя граница: уровень озера или моря ниже по течению
        float[] low = new float[n];
        float[] mxh = new float[n], px = new float[n], pz = new float[n], len = new float[n];
        for (int o = 0; o < on; o++) {
            int id = order[o], r = recv[id];
            low[id] = r < 0 || kind[id] != 0 ? bed[id] : kind[r] != 0 ? bed[r] + EPS : low[r] + EPS;
        }
        for (int id = 0; id < n; id++) {
            if (!riv[id]) continue;
            list[cnt++] = id;
            px[id] = (float) px(id); pz[id] = (float) pz(id);
            int i0 = id % nx, k0 = id / nx;
            float mx = 0;
            for (int dk = -6; dk <= 6; dk++)
                for (int di = -6; di <= 6; di++) {
                    int i = i0 + di, k = k0 + dk;
                    if (i < 0 || k < 0 || i >= nx || k >= nz) continue;
                    mx = Math.max(mx, h[k * nx + i]);
                }
            mxh[id] = mx;
        }
        for (int id : list) {
            int r = recv[id];
            if (!riv[r]) { px[r] = (float) px(r); pz[r] = (float) pz(r); }
        }
        for (int id : list) {
            int r = recv[id];
            double dx = px[id] - px[r], dz = pz[id] - pz[r];
            len[id] = (float) Math.max(8, Math.sqrt(dx * dx + dz * dz));
            if (kind[r] == 0) len[id] -= (float) flat(acc[id], acc[r], len[id]);
        }
        // сток из озера: ниже озера русло не проваливается сразу на всю глубину, а уходит вниз тем же уклоном,
        // пока не дойдёт до своей обычной глубины. Иначе у каждого озера был бы водопад
        boolean[] lifted = new boolean[n];
        for (int o = on - 1; o >= 0; o--) {
            int id = order[o], r = recv[id];
            if (r < 0 || kind[r] != 0 || !(kind[id] == 3 || lifted[id])) continue;
            if (kind[id] == 3 && acc[id] < A_MIN) continue;
            double dx = px(id) - px(r), dz = pz(id) - pz(r);
            float want = (float) (bed[id] - maxSlope(acc[id]) * Math.max(8, Math.sqrt(dx * dx + dz * dz)));
            float v = Math.min(want, filled[r] - 1.5f);
            if (v > bed[r]) { bed[r] = v; lifted[r] = true; }
        }
        for (int o = 0; o < on; o++) {
            int id = order[o], r = recv[id];
            if (r >= 0 && kind[id] == 0 && bed[id] < bed[r] + EPS) bed[id] = bed[r] + EPS;
        }
        // земля по крупному рельефу в трёх точках каждого отрезка
        float[] mid = new float[cnt * 3];
        final int[] lst = list;
        final int total = cnt;
        par(total, q -> {
            int id = lst[q], r = recv[id];
            Macro.Sample sm = new Macro.Sample();
            for (int e = 0; e < 3; e++) {
                double t = 0.25 * (e + 1);
                mid[q * 3 + e] = (float) m.sample(px[id] + (px[r] - px[id]) * t, pz[id] + (pz[r] - pz[id]) * t, sm).height;
            }
        });
        int[] slot = new int[n];
        for (int q = 0; q < cnt; q++) slot[list[q]] = q;
        final int rad = 12;
        float[] next = new float[n];
        for (int it = 0; it < 12; it++) {
            float change = 0;
            // 1) уклон: от устья вверх
            for (int o = 0; o < on; o++) {
                int id = order[o];
                if (!riv[id]) continue;
                float br = bed[recv[id]];
                double top = br + maxSlope(acc[id]) * len[id];
                // прямая дна от узла к узлу не выше земли посередине
                for (int e = 0; e < 3; e++) {
                    double t = 0.25 * (e + 1);
                    top = Math.min(top, (mid[slot[id] * 3 + e] - 2 - br * t) / (1 - t));
                }
                float cap = (float) Math.max(low[id], top);
                if (bed[id] > cap) { change = Math.max(change, bed[id] - cap); bed[id] = cap; }
            }
            // 2) склоны чужих долин
            System.arraycopy(bed, 0, next, 0, n);
            par(cnt, q -> {
                int id = list[q];
                int i0 = id % nx, k0 = id / nx;
                double cold = Macro.ss(-0.2, -0.5, tmp[id]) * Macro.ss(0.1, 0.4, mnt[id] + 0.3 * Macro.ss(1500, 300, cst[id]));
                double wi = width(acc[id]) + 16;
                float best = bed[id];
                for (int dk = -rad; dk <= rad; dk++)
                    for (int di = -rad; di <= rad; di++) {
                        int i = i0 + di, k = k0 + dk;
                        if (i < 0 || k < 0 || i >= nx || k >= nz) continue;
                        int j = k * nx + i;
                        if (!riv[j] || j == id || j == recv[id] || bed[recv[j]] >= best - 0.5f) continue;
                        int rj = recv[j];
                        double ex = px[rj] - px[j], ez = pz[rj] - pz[j], l2 = ex * ex + ez * ez;
                        double t = l2 > 0 ? Macro.clamp(((px[id] - px[j]) * ex + (pz[id] - pz[j]) * ez) / l2, 0, 1) : 0;
                        double qx = px[j] + ex * t - px[id], qz = pz[j] + ez * t - pz[id];
                        double d = Math.max(0, Math.sqrt(qx * qx + qz * qz) - wi);
                        double b = bed[j] + (bed[rj] - bed[j]) * t;
                        if (b >= best - 0.5) continue;
                        double wj = width(acc[j]);
                        double sr = Math.min(480, wj + 30 + 1.9 * Math.max(0, mxh[j] + 40 - bed[j]));
                        if (d >= sr) continue;
                        double top = d <= wj ? b : Math.min(Terrain.valley(h[id], b, d, wj, sr, cold, 0, 0.45), Terrain.valley(h[id], b, d, wj, sr, cold, 1 - cold, 0.45));
                        if (top - 0.5 < best) best = (float) (top - 0.5);
                    }
                next[id] = Math.max(low[id], best);
            });
            for (int id : list) if (next[id] < bed[id]) { change = Math.max(change, bed[id] - next[id]); bed[id] = next[id]; }
            // 3) вниз по течению дно не поднимается
            for (int o = on - 1; o >= 0; o--) {
                int id = order[o], r = recv[id];
                // и ниже озера: если озеро опустили, его сток опускается вместе с ним
                if (r < 0 || kind[r] != 0 || kind[id] == 1 || kind[id] == 2) continue;
                if (bed[r] > bed[id] - EPS) {
                    float v = Math.max(low[r], bed[id] - EPS);
                    if (v < bed[r]) { change = Math.max(change, bed[r] - v); bed[r] = v; }
                }
            }
            if (change < 0.3f) break;
        }
        // после опускания дно выше по течению не ниже дна ниже
        for (int o = 0; o < on; o++) {
            int id = order[o], r = recv[id];
            if (r >= 0 && kind[id] == 0 && bed[id] < bed[r] + EPS) bed[id] = bed[r] + EPS;
        }
    }

    // радиус долины реки: чем выше горы вокруг, тем шире
    private float valleyR(int id, int s) {
        float mx = 0;
        int i0 = id % nx, k0 = id / nx;
        for (int dk = -6; dk <= 6; dk++)
            for (int di = -6; di <= 6; di++) {
                int i = i0 + di, k = k0 + dk;
                if (i < 0 || k < 0 || i >= nx || k >= nz) continue;
                mx = Math.max(mx, h[k * nx + i]);
            }
        return (float) Math.min(480, sw[s] + 30 + 1.9 * Math.max(0, mx + 40 - bedTmp[id]));
    }

    private boolean isRiver(int id) {
        int r = recv[id];
        if (r < 0 || kind[id] == 1 || kind[id] == 2) return false;
        // ручей только на суше и только если он куда-то впадает
        if (acc[id] < A_MIN && (acc[id] < A_BROOK || kind[id] != 0)) return false;
        return !(kind[id] == 3 && kind[r] == 3);
    }

    double px(int id) { return ox + (id % nx) * G + (Macro.hashD(ci * 31L + cj, id, 1) - 0.5) * G * 0.7; }
    double pz(int id) { return oz + (id / nx) * G + (Macro.hashD(ci * 31L + cj, id, 2) - 0.5) * G * 0.7; }

    /** Уровень озера рядом с точкой или NaN. */
    public double lakeLevel(double x, double z) {
        double fx = (x - ox) / G, fz = (z - oz) / G;
        int i = (int) Math.floor(fx), k = (int) Math.floor(fz);
        double best = Double.NaN;
        for (int dk = 0; dk <= 1; dk++)
            for (int di = 0; di <= 1; di++) {
                int ii = i + di, kk = k + dk;
                if (ii < 0 || kk < 0 || ii >= nx || kk >= nz) continue;
                int id = kk * nx + ii;
                if (kind[id] == 3 && !(filled[id] <= best)) best = filled[id];
            }
        return best;
    }

    /** Наибольшая глубина озера (уровень минус крупный рельеф) в узлах рядом с точкой или 0. */
    public double lakeDepth(double x, double z) {
        double fx = (x - ox) / G, fz = (z - oz) / G;
        int i = (int) Math.floor(fx), k = (int) Math.floor(fz);
        double best = 0;
        for (int dk = 0; dk <= 1; dk++)
            for (int di = 0; di <= 1; di++) {
                int ii = i + di, kk = k + dk;
                if (ii < 0 || kk < 0 || ii >= nx || kk >= nz) continue;
                int id = kk * nx + ii;
                if (kind[id] == 3) best = Math.max(best, filled[id] - h[id]);
            }
        return best;
    }

    public int[] bucket(double x, double z) {
        int bi = (int) Math.floor((x - ox) / B), bk = (int) Math.floor((z - oz) / B);
        if (bi < 0 || bk < 0 || bi >= bnx || bk >= bnz) return null;
        return buckets[bk * bnx + bi];
    }

    public int segments() { return segN; }

    /** Ближайший отрезок реки, подходящий под условие: {x, z, уровень воды} или null. */
    public double[] nearestSegment(double x, double z, java.util.function.IntPredicate ok, boolean atStep) {
        double best = Double.MAX_VALUE;
        double[] r = null;
        for (int s = 0; s < segN; s++) {
            if (!ok.test(s)) continue;
            double t = atStep ? 0.74 : 0.5;
            double px = sax[s] + (sbx[s] - sax[s]) * t, pz = saz[s] + (sbz[s] - saz[s]) * t;
            double d = (px - x) * (px - x) + (pz - z) * (pz - z);
            if (d < best) { best = d; r = new double[] { px, pz, atStep ? sba[s] : sba[s] + (sbb[s] - sba[s]) * t }; }
        }
        return r;
    }

    public boolean big(int s) { return sAcc[s] > 400; }
    public boolean brook(int s) { return sBrook[s]; }
    // водопад: обрыв дна круче, чем река может идти уклоном (так остаётся только сток из озера с обрыва)
    public boolean step(int s) {
        double ex = sbx[s] - sax[s], ez = sbz[s] - saz[s];
        return !sBrook[s] && sba[s] - sbb[s] > Math.max(Terrain.FALL, 0.3 * Math.sqrt(ex * ex + ez * ez));
    }

    /** Ближайший узел озера: {x, z, уровень} или null. */
    public double[] nearestLake(double x, double z) {
        double best = Double.MAX_VALUE;
        double[] r = null;
        for (int id = 0; id < kind.length; id++) {
            if (kind[id] != 3) continue;
            double px = ox + (id % nx) * G, pz = oz + (id / nx) * G;
            double d = (px - x) * (px - x) + (pz - z) * (pz - z);
            if (d < best) { best = d; r = new double[] { px, pz, filled[id] }; }
        }
        return r;
    }

    /** Минимальная куча по ключу float. */
    static final class Heap {
        final int[] ids;
        final float[] keys;
        int size;
        Heap(int cap) { ids = new int[cap]; keys = new float[cap]; }
        void push(int id, float k) {
            int i = size++;
            while (i > 0) {
                int p = (i - 1) >> 1;
                if (keys[p] <= k) break;
                ids[i] = ids[p]; keys[i] = keys[p]; i = p;
            }
            ids[i] = id; keys[i] = k;
        }
        int pop() {
            int top = ids[0];
            int id = ids[--size];
            float k = keys[size];
            int i = 0;
            while (true) {
                int l = 2 * i + 1;
                if (l >= size) break;
                int c = l + 1 < size && keys[l + 1] < keys[l] ? l + 1 : l;
                if (keys[c] >= k) break;
                ids[i] = ids[c]; keys[i] = keys[c]; i = c;
            }
            ids[i] = id; keys[i] = k;
            return top;
        }
    }
}
