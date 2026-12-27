package dev.cld.tcw.gen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

// Горные озёра по настоящему рельефу (с 0.11.10). Озёра сети рек ищутся по крупному рельефу, и в горах
// у них не было настоящего берега (стены воды, убраны в 0.11.9). Здесь земля берётся уже готовая, с долинами рек,
// стилями гор и всем остальным, на сетке STEP блоков в окне вокруг клетки CELL. Заливка от краёв окна даёт
// для каждой точки высоту, через которую вода ушла бы наружу; где она выше земли, там впадина, и вода в ней
// стоит ровно до самого низкого края. Озеро принимается, если его самая глубокая точка в своей клетке,
// оно не касается края окна, рек, моря, ледников, провалов и леса столбов.
final class Tarns {
    static final int CELL = 256, STEP = 4, MARGIN = 96;
    static final int N = (CELL + 2 * MARGIN) / STEP + 1;
    // мельче этого озеро не ставится, и не меньше AREA точек сетки
    static final double MIN_DEPTH = 3, MIN_H = Macro.SEA + 6;
    static final int AREA = 6, MAX_AREA = 3000;

    static final class Cell {
        // уровень воды в точке сетки окна или NaN, и глубина над землёй
        final float[] level, depth;
        final int x0, z0;
        final boolean any;
        Cell(int x0, int z0, float[] level, float[] depth, boolean any) { this.x0 = x0; this.z0 = z0; this.level = level; this.depth = depth; this.any = any; }
    }

    private final Terrain t;
    private final Map<Long, CompletableFuture<Cell>> cells = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CompletableFuture<Cell>> e) { return size() > 256; }
    };

    Tarns(Terrain t) { this.t = t; }

    // уровень горного озера в точке или NaN; out[1] глубина озера рядом (для проверки в lakeLevels)
    double level(double x, double z, double[] depth) {
        int ci = (int) Math.floor(x / CELL), cj = (int) Math.floor(z / CELL);
        double best = Double.NaN, dep = 0;
        // окно клетки шире самой клетки на MARGIN, поэтому озеро соседней клетки может сюда заходить
        for (int dj = -1; dj <= 1; dj++)
            for (int di = -1; di <= 1; di++) {
                int i = ci + di, j = cj + dj;
                double lx = x - (i * CELL - MARGIN), lz = z - (j * CELL - MARGIN);
                if (lx < 0 || lz < 0 || lx > (N - 1) * STEP || lz > (N - 1) * STEP) continue;
                Cell c = cell(i, j);
                if (!c.any) continue;
                // берём точки сетки вокруг: берег между точками тоже в озере, иначе на нём осталась бы сухая яма
                int gi = (int) Math.floor(lx / STEP), gj = (int) Math.floor(lz / STEP);
                for (int b = 0; b <= 1; b++)
                    for (int a = 0; a <= 1; a++) {
                        int u = Math.min(N - 1, gi + a), v = Math.min(N - 1, gj + b);
                        float l = c.level[v * N + u];
                        if (Float.isNaN(l)) continue;
                        if (!(l <= best)) best = l;
                        dep = Math.max(dep, c.depth[v * N + u]);
                    }
            }
        if (depth != null) depth[0] = dep;
        return best;
    }

    private Cell cell(int ci, int cj) {
        long key = ((long) ci << 32) ^ (cj & 0xffffffffL);
        CompletableFuture<Cell> f, mine = null;
        synchronized (cells) {
            f = cells.get(key);
            if (f == null) cells.put(key, f = mine = new CompletableFuture<>());
        }
        if (mine != null) {
            try { mine.complete(build(ci, cj)); }
            catch (Throwable e) { mine.completeExceptionally(e); throw e; }
        }
        return f.join();
    }

    private Cell build(int ci, int cj) {
        int x0 = ci * CELL - MARGIN, z0 = cj * CELL - MARGIN, n = N * N;
        float[] g = new float[n];
        boolean[] bad = new boolean[n];
        Terrain.Column c = new Terrain.Column();
        float hi = Float.NEGATIVE_INFINITY;
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                int id = j * N + i;
                t.ground(x0 + i * STEP, z0 + j * STEP, c);
                g[id] = (float) c.height;
                hi = Math.max(hi, g[id]);
                bad[id] = c.waterKind != Terrain.WATER_NONE || c.brook || !Double.isNaN(c.iceTop) || c.coast < 150
                        || c.land.pd < 1.6 || c.land.kind == Lands.PILLAR || c.sea.isle != null || c.islet || c.height < MIN_H
                        || c.riverGap < 6;
            }
        float[] level = new float[n], depth = new float[n];
        java.util.Arrays.fill(level, Float.NaN);
        if (hi < MIN_H + MIN_DEPTH) return new Cell(x0, z0, level, depth, false);
        // заливка от краёв окна: spill[id] самая низкая высота, через которую вода из точки уйдёт за край
        float[] spill = new float[n];
        boolean[] done = new boolean[n];
        Hydro.Heap q = new Hydro.Heap(n * 4);
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                if (i != 0 && j != 0 && i != N - 1 && j != N - 1) continue;
                int id = j * N + i;
                spill[id] = g[id];
                done[id] = true;
                q.push(id, spill[id]);
            }
        while (q.size > 0) {
            int cur = q.pop();
            int ci0 = cur % N, cj0 = cur / N;
            for (int d = 0; d < 8; d++) {
                int i = ci0 + (d == 0 || d == 4 || d == 6 ? 1 : d == 1 || d == 5 || d == 7 ? -1 : 0);
                int j = cj0 + (d == 2 || d == 4 || d == 5 ? 1 : d == 3 || d == 6 || d == 7 ? -1 : 0);
                if (i < 0 || j < 0 || i >= N || j >= N) continue;
                int id = j * N + i;
                if (done[id]) continue;
                done[id] = true;
                spill[id] = Math.max(g[id], spill[cur]);
                q.push(id, spill[id]);
            }
        }
        // впадины связными кусками
        int[] comp = new int[n];
        java.util.Arrays.fill(comp, -1);
        int[] stack = new int[n];
        boolean any = false;
        ArrayList<Integer> members = new ArrayList<>();
        int lo = MARGIN / STEP, hiI = (MARGIN + CELL) / STEP;
        for (int s = 0; s < n; s++) {
            if (comp[s] >= 0 || spill[s] - g[s] < 0.5f) continue;
            members.clear();
            int sp = 0;
            stack[sp++] = s;
            comp[s] = s;
            boolean edge = false, rejected = false;
            int deep = s;
            while (sp > 0) {
                int cur = stack[--sp];
                members.add(cur);
                int i0 = cur % N, j0 = cur / N;
                if (i0 == 0 || j0 == 0 || i0 == N - 1 || j0 == N - 1) edge = true;
                if (bad[cur]) rejected = true;
                if (spill[cur] - g[cur] > spill[deep] - g[deep]) deep = cur;
                for (int d = 0; d < 8; d++) {
                    int i = i0 + (d == 0 || d == 4 || d == 6 ? 1 : d == 1 || d == 5 || d == 7 ? -1 : 0);
                    int j = j0 + (d == 2 || d == 4 || d == 5 ? 1 : d == 3 || d == 6 || d == 7 ? -1 : 0);
                    if (i < 0 || j < 0 || i >= N || j >= N) continue;
                    int id = j * N + i;
                    if (comp[id] >= 0 || spill[id] - g[id] < 0.5f) continue;
                    comp[id] = s;
                    stack[sp++] = id;
                }
            }
            int di = deep % N, dj = deep / N;
            boolean mine = di >= lo && di < hiI && dj >= lo && dj < hiI;
            float lvl = (float) Math.floor(spill[deep]);
            if (edge || rejected || !mine || members.size() < AREA || members.size() > MAX_AREA || lvl - g[deep] < MIN_DEPTH) continue;
            // берег: точки сетки вокруг озера тоже получают уровень, чтобы вода дошла до берега между точками
            float dep = lvl - g[deep];
            for (int id : members) { level[id] = lvl; depth[id] = dep; }
            any = true;
        }
        return new Cell(x0, z0, level, depth, any);
    }
}
