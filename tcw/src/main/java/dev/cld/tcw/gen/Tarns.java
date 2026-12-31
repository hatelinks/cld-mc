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
    static final int CELL = 256, STEP = 8, COARSE = 16, MARGIN = 96, PAD = 32;
    // грубая сетка: впадина хотя бы такой глубины в точке через 16 блоков
    static final double ROUGH_DEPTH = 1.5;
    static final int N = (CELL + 2 * MARGIN) / STEP + 1;
    // мельче этого озеро не ставится, и не меньше AREA точек сетки
    static final double MIN_DEPTH = 3, MIN_H = Macro.SEA + 6;
    static final int AREA = 2, MAX_AREA = 750;

    static final class Cell {
        // уровень воды в точке сетки окна или NaN, и глубина над землёй
        final float[] level, depth;
        final int x0, z0;
        final boolean any;
        Cell(int x0, int z0, float[] level, float[] depth, boolean any) { this.x0 = x0; this.z0 = z0; this.level = level; this.depth = depth; this.any = any; }
    }

    // Сколько клеток и плиток держать. Было 256 и 512: дальний рельеф cld_far видит тысячи клеток, кэш вытеснялся,
    // и одни и те же клетки строились заново (замер 31.12, Tarns больше половины времени потоков cld_far).
    // Клетка без озера почти ничего не весит, с озером около 26 КБ, плитка около 1.3 КБ.
    static final int CELLS = Integer.getInteger("tcw.tarnCells", 4096), TILES = Integer.getInteger("tcw.tarnTiles", 4096);
    private final Terrain t;
    private final Map<Long, CompletableFuture<Cell>> cells = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CompletableFuture<Cell>> e) { return size() > CELLS; }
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

    // Сначала грубая сетка через 16 блоков ищет места, где может быть впадина. Точная сетка считается только
    // в рамке вокруг них: иначе поиск спавна, /locate и дальний рельеф строили бы каждую клетку целиком.
    // Заливка в рамке идёт от краёв рамки, а путь воды к краю окна всё равно проходит через край рамки,
    // поэтому уровень в рамке не выше настоящего: вода не встанет выше берега.
    private Cell build(int ci, int cj) {
        int x0 = ci * CELL - MARGIN, z0 = cj * CELL - MARGIN;
        int[] box = new int[] { Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE };
        int nc = (CELL + 2 * MARGIN) / COARSE + 1, k = COARSE / STEP;
        flood(x0, z0, COARSE, 0, nc - 1, 0, nc - 1, ROUGH_DEPTH, 1, null, null, box);
        if (box[0] > box[2]) return new Cell(x0, z0, null, null, false);
        int pad = PAD / STEP;
        int ia = Math.max(0, box[0] * k - pad), ja = Math.max(0, box[1] * k - pad);
        int ib = Math.min(N - 1, box[2] * k + pad), jb = Math.min(N - 1, box[3] * k + pad);
        float[] level = new float[N * N], depth = new float[N * N];
        java.util.Arrays.fill(level, Float.NaN);
        boolean any = flood(x0, z0, STEP, ia, ib, ja, jb, MIN_DEPTH, AREA, level, depth, null);
        // без озера массивы не храним: в кэше тысячи клеток
        return any ? new Cell(x0, z0, level, depth, true) : new Cell(x0, z0, null, null, false);
    }

    // заливка куска сетки окна [ia..ib]x[ja..jb] с шагом st. С box только собирает рамку подходящих впадин,
    // иначе пишет уровень и глубину озёр в level и depth (индексы точной сетки окна)
    private boolean flood(int x0, int z0, int st, int ia, int ib, int ja, int jb, double minDep, int area,
                          float[] outLevel, float[] outDepth, int[] box) {
        int W = ib - ia + 1, H = jb - ja + 1, n = W * H;
        float[] g = new float[n];
        boolean[] bad = new boolean[n];
        Terrain.Column c = new Terrain.Column();
        float hi = Float.NEGATIVE_INFINITY;
        for (int j = 0; j < H; j++)
            for (int i = 0; i < W; i++) {
                int id = j * W + i;
                if (st == COARSE) {
                    // грубые точки общие у соседних окон, берём из кэша плиток
                    int gx = Math.floorDiv(x0, COARSE) + ia + i, gz = Math.floorDiv(z0, COARSE) + ja + j;
                    Tile tl = tile(Math.floorDiv(gx, 16), Math.floorDiv(gz, 16));
                    int k = Math.floorMod(gz, 16) * 16 + Math.floorMod(gx, 16);
                    g[id] = tl.g[k];
                    bad[id] = tl.bad[k];
                } else {
                    g[id] = sample(x0 + (ia + i) * st, z0 + (ja + j) * st, c);
                    bad[id] = bad(c);
                }
                hi = Math.max(hi, g[id]);
            }
        if (hi < MIN_H + minDep) return false;
        // заливка от краёв: spill[id] самая низкая высота, через которую вода из точки уйдёт за край
        float[] spill = new float[n];
        boolean[] done = new boolean[n];
        Hydro.Heap q = new Hydro.Heap(n * 4);
        for (int j = 0; j < H; j++)
            for (int i = 0; i < W; i++) {
                if (i != 0 && j != 0 && i != W - 1 && j != H - 1) continue;
                int id = j * W + i;
                spill[id] = g[id];
                done[id] = true;
                q.push(id, spill[id]);
            }
        while (q.size > 0) {
            int cur = q.pop();
            int ci0 = cur % W, cj0 = cur / W;
            for (int d = 0; d < 8; d++) {
                int i = ci0 + DI[d], j = cj0 + DJ[d];
                if (i < 0 || j < 0 || i >= W || j >= H) continue;
                int id = j * W + i;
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
                int i0 = cur % W, j0 = cur / W;
                if (i0 == 0 || j0 == 0 || i0 == W - 1 || j0 == H - 1) edge = true;
                if (bad[cur]) rejected = true;
                if (spill[cur] - g[cur] > spill[deep] - g[deep]) deep = cur;
                for (int d = 0; d < 8; d++) {
                    int i = i0 + DI[d], j = j0 + DJ[d];
                    if (i < 0 || j < 0 || i >= W || j >= H) continue;
                    int id = j * W + i;
                    if (comp[id] >= 0 || spill[id] - g[id] < 0.5f) continue;
                    comp[id] = s;
                    stack[sp++] = id;
                }
            }
            float lvl = (float) Math.floor(spill[deep]);
            if (edge || rejected || members.size() < area || members.size() > MAX_AREA * (STEP * STEP) / (st * st) || lvl - g[deep] < minDep) continue;
            if (box != null) {
                // грубая сетка: рамка всех мест-кандидатов, в своей ли клетке озеро, решит точная
                for (int id : members) {
                    int i = ia + id % W, j = ja + id / W;
                    box[0] = Math.min(box[0], i); box[1] = Math.min(box[1], j);
                    box[2] = Math.max(box[2], i); box[3] = Math.max(box[3], j);
                }
                any = true;
                continue;
            }
            int di = ia + deep % W, dj = ja + deep / W;
            if (di < lo || di >= hiI || dj < lo || dj >= hiI) continue;
            // берег: точки сетки вокруг озера тоже получают уровень, чтобы вода дошла до берега между точками
            float dep = lvl - g[deep];
            for (int id : members) {
                int gi = (ja + id / W) * N + ia + id % W;
                outLevel[gi] = lvl;
                outDepth[gi] = dep;
            }
            any = true;
        }
        return any;
    }

    private float sample(int x, int z, Terrain.Column c) {
        t.ground(x, z, c);
        return (float) c.height;
    }

    // тут озеро не ставится: вода, ручей, лёд, берег моря, провал, лес столбов, острова, низина, край долины реки
    private static boolean bad(Terrain.Column c) {
        return c.waterKind != Terrain.WATER_NONE || c.brook || !Double.isNaN(c.iceTop) || c.coast < 150
                || c.land.pd < 1.6 || c.land.kind == Lands.PILLAR || c.sea.isle != null || c.islet || c.height < MIN_H
                || c.riverGap < 6;
    }

    // плитка грубой сетки: 16 x 16 точек через COARSE блоков
    static final class Tile {
        final float[] g = new float[256];
        final boolean[] bad = new boolean[256];
    }

    private final Map<Long, CompletableFuture<Tile>> tiles = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CompletableFuture<Tile>> e) { return size() > TILES; }
    };

    private Tile tile(int ti, int tj) {
        long key = ((long) ti << 32) ^ (tj & 0xffffffffL);
        CompletableFuture<Tile> f, mine = null;
        synchronized (tiles) {
            f = tiles.get(key);
            if (f == null) tiles.put(key, f = mine = new CompletableFuture<>());
        }
        if (mine != null) {
            try {
                Tile tl = new Tile();
                Terrain.Column c = new Terrain.Column();
                for (int j = 0; j < 16; j++)
                    for (int i = 0; i < 16; i++) {
                        tl.g[j * 16 + i] = sample((ti * 16 + i) * COARSE, (tj * 16 + j) * COARSE, c);
                        tl.bad[j * 16 + i] = bad(c);
                    }
                mine.complete(tl);
            } catch (Throwable e) { mine.completeExceptionally(e); throw e; }
        }
        return f.join();
    }

    private static final int[] DI = { 1, -1, 0, 0, 1, -1, 1, -1 }, DJ = { 0, 0, 1, -1, 1, 1, -1, -1 };
}
