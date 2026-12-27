package dev.cld.far.gen;

import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.MapRender;
import dev.cld.tcw.gen.Polar;
import dev.cld.tcw.gen.SeaLook;
import dev.cld.tcw.gen.Terrain;
import java.util.function.BooleanSupplier;

// Пост-режимы: тайл из столбцов, как в Distant Horizons. Тайл это N на N столбцов по cell блоков (1, 2, 4...),
// у столбца плоский верх и бока к более низким соседям. Одинаковые грани склеиваются в большие прямоугольники.
// Рядом деревья стоят отдельно (ствол и крона), дальше лес это поднятые столбцы цвета листвы.
public final class ColumnTile {
    public static final int N = 64;
    // столько блоков сторона ячейки, в которой может стоять одно дерево
    static final int GRID = 4;
    // виды деревьев (Palette.tree, старший байт)
    public static final int OAK = 0, BIRCH = 1, SPRUCE = 2, JUNGLE = 3, ACACIA = 4, DARK_OAK = 5, CHERRY = 6, SWAMP = 7;
    static final int[] TRUNK = { 0x665130, 0xD8D6CE, 0x3A2510, 0x55431A, 0x676056, 0x3C2E1A, 0x36212B, 0x544329 };
    // доля яркости листвы от цвета биома, как у крон старых режимов

    private ColumnTile() {}

    // Настройки вида. treeCell: до какого размера столбца деревья стоят отдельно (0, нигде, 1 или 2).
    // canopy: дальше лес рисуется поднятыми столбцами. merge: склейка граней.
    // hang: висящее в воздухе из посещённых чанков рисуется отдельно от земли. sideShade: затенение боков (1, как у блоков в игре).
    public record Opts(boolean clearWater, boolean blockSides, boolean mesaBands, boolean ice, int treeCell, boolean canopy, double treeDensity,
            boolean merge, boolean hang, double sideShade) {
        public static final Opts DEFAULT = new Opts(true, true, true, true, 2, true, 1, true, true, 1);

        // яркость граней: запад и восток, север и юг, низ
        double we() { return 1 - 0.4 * sideShade; }
        double ns() { return 1 - 0.2 * sideShade; }
        double down() { return 1 - 0.5 * sideShade; }
    }

    // Столбцы тайла с полем в один столбец вокруг: всё, что дорого считать. Сетка из них собирается быстро.
    public static final class Cols implements Cached {
        public final double x0, z0;
        public final int cell, n, m;
        // верх земли или дна, уровень воды (Short.MIN_VALUE, сухо)
        public final short[] h, w;
        // цвет земли, оттенок воды, дерево биома (вид в старшем байте и цвет листвы, 0, деревьев нет)
        public final int[] ground, wcol, tree;
        // стиль рельефа, флаги (1 вода замерзает), густота леса в сотых, порода скалы на боку (RockLook.code, 0, не скала)
        public final byte[] st, fl, dens, rk;
        // мир TC Islands: низ острова, NaN над пустотой. В обычном мире null
        public final float[] low;

        Cols(double x0, double z0, int cell, int n, boolean isles) {
            this.x0 = x0; this.z0 = z0; this.cell = cell; this.n = n; this.m = n + 2;
            int k = m * m;
            h = new short[k]; w = new short[k];
            ground = new int[k]; wcol = new int[k]; tree = new int[k];
            st = new byte[k]; fl = new byte[k]; dens = new byte[k]; rk = new byte[k];
            low = isles ? new float[k] : null;
        }

        @Override
        public long bytes() { return (long) m * m * (20 + (low != null ? 4 : 0)) + 64; }

        @Override
        public void write(java.io.DataOutputStream out) throws java.io.IOException {
            out.writeDouble(x0); out.writeDouble(z0); out.writeInt(cell); out.writeInt(n); out.writeBoolean(low != null);
            for (short v : h) out.writeShort(v);
            for (short v : w) out.writeShort(v);
            for (int v : ground) out.writeInt(v);
            for (int v : wcol) out.writeInt(v);
            for (int v : tree) out.writeInt(v);
            out.write(st); out.write(fl); out.write(dens); out.write(rk);
            if (low != null) for (float v : low) out.writeFloat(v);
        }

        public static Cols read(java.io.DataInputStream in) throws java.io.IOException {
            double x0 = in.readDouble(), z0 = in.readDouble();
            int cell = in.readInt(), n = in.readInt();
            if (n <= 0 || n > 1024 || cell <= 0) throw new java.io.IOException("bad tile");
            Cols s = new Cols(x0, z0, cell, n, in.readBoolean());
            for (int i = 0; i < s.h.length; i++) s.h[i] = in.readShort();
            for (int i = 0; i < s.w.length; i++) s.w[i] = in.readShort();
            for (int i = 0; i < s.ground.length; i++) s.ground[i] = in.readInt();
            for (int i = 0; i < s.wcol.length; i++) s.wcol[i] = in.readInt();
            for (int i = 0; i < s.tree.length; i++) s.tree[i] = in.readInt();
            in.readFully(s.st); in.readFully(s.fl); in.readFully(s.dens); in.readFully(s.rk);
            if (s.low != null) for (int i = 0; i < s.low.length; i++) s.low[i] = in.readFloat();
            return s;
        }
    }

    // Столбцы тайла от (x0, z0) по cell блоков; null, если отменено.
    public static Cols sample(Terrain t, TileMesh.Palette palette, double x0, double z0, int cell, BooleanSupplier cancelled) {
        Cols s = new Cols(x0, z0, cell, N, t.arch != null);
        int m = s.m;
        Terrain.Column c = new Terrain.Column();
        Polar.Ice iceTmp = new Polar.Ice();
        // крупный столбец берётся по своей середине
        double mid = cell > 1 ? cell * 0.5 : 0;
        // скалы как в игре: стиль столбца и сдвиг слоёв (cand), ближе к снегу скала начинается с меньшего уклона (high)
        byte[] cand = new byte[m * m];
        boolean[] high = new boolean[m * m], snowy = new boolean[m * m];
        Macro.Sample ms = new Macro.Sample();
        long seed = t.seed();
        int lastCx = Integer.MIN_VALUE, lastCz = 0;
        double snow = 0;
        for (int j = 0; j < m; j++) {
            if (cancelled.getAsBoolean()) return null;
            for (int i = 0; i < m; i++) {
                int id = j * m + i;
                double x = x0 + (i - 1) * cell + mid, z = z0 + (j - 1) * cell + mid;
                t.column(x, z, c);
                int ov = SeaLook.apply(t, c, x, z, iceTmp);
                TileMesh.dropBrook(c, cell);
                if (s.low != null) {
                    double e = t.arch.edge(x, z, c.height);
                    s.low[id] = e > 0 ? (float) Math.floor(t.arch.bottom(x, z, c.height, e)) : Float.NaN;
                }
                boolean wet = c.waterKind != Terrain.WATER_NONE && c.water > c.height;
                s.h[id] = (short) Math.ceil(c.height);
                s.w[id] = wet ? (short) Math.floor(c.water) : Short.MIN_VALUE;
                s.st[id] = (byte) c.dominant().ordinal();
                if (wet) {
                    int tint = palette.water(t, c, x, z);
                    s.wcol[id] = tint >= 0 ? tint : TileMesh.WATER;
                    if (palette.frozen(t, c, x, z)) s.fl[id] |= 1;
                    continue;
                }
                double dens = 0;
                if (c.slope < 0.9 && (ov < 0 || c.sea.isle != null && SeaLook.green(c.sea, x, z) || SeaLook.landTrees(c))) dens = palette.trees(t, c, x, z);
                if (dens > 0) {
                    s.dens[id] = (byte) Math.min(255, Math.round(dens * 100));
                    s.tree[id] = palette.tree(t, c, x, z);
                }
                // под отдельными деревьями трава, а не цвет листвы
                int g = ov >= 0 ? ov : dens > 0 ? palette.floor(t, c, x, z) : palette.surface(t, c, x, z);
                if (g < 0) {
                    s.ground[id] = TileMesh.pack(MapRender.color(t, x, z, c.height, c.water, c.waterKind, c.temp, c.humid, c.mountain, c.dominant().ordinal(), c.slope));
                } else {
                    // снег выше снеговой линии; камень на склонах ставится ниже по настоящему уклону, как в игре
                    snowy[id] = c.height > t.snowLine(x, z, c.temp) && c.slope < 1.1;
                    s.ground[id] = snowy[id] ? 0xF5F8FC : g;
                }
                if (ov >= 0 || s.h[id] - 1 < 62) continue;
                // веса стилей и снеговая линия берутся в середине чанка, как в RockFeature
                long bx = (long) Math.floor(x), bz = (long) Math.floor(z);
                int ccx = (int) (bx >> 4), ccz = (int) (bz >> 4);
                if (ccx != lastCx || ccz != lastCz) {
                    t.macro.sample(ccx * 16 + 8, ccz * 16 + 8, ms);
                    snow = t.snowLine(ccx * 16 + 8, ccz * 16 + 8, ms.temp);
                    lastCx = ccx;
                    lastCz = ccz;
                }
                cand[id] = (byte) RockLook.code(RockLook.pick(ms.style, seed, bx, bz), RockLook.wobble(bx, bz));
                high[id] = s.h[id] - 1 > snow - 60;
            }
        }
        rocks(s, palette, seed, cand, high, snowy);
        blendWater(s);
        return s;
    }

    // Скалы и осыпи по уклону к соседям, как RockFeature в tcw: перепад 3 блока и больше (у снега 2) это голая порода
    // слоями по высоте, под уступом в 4 блока местами гравий и булыжник. У крупных столбцов перепад на блок.
    private static void rocks(Cols s, TileMesh.Palette palette, long seed, byte[] cand, boolean[] high, boolean[] snowy) {
        int m = s.m, b = s.cell;
        for (int j = 0; j < m; j++)
            for (int i = 0; i < m; i++) {
                int id = j * m + i;
                if (cand[id] == 0) continue;
                int h = s.h[id], lo = h, hi = h;
                if (i > 0) { lo = Math.min(lo, s.h[id - 1]); hi = Math.max(hi, s.h[id - 1]); }
                if (i < m - 1) { lo = Math.min(lo, s.h[id + 1]); hi = Math.max(hi, s.h[id + 1]); }
                if (j > 0) { lo = Math.min(lo, s.h[id - m]); hi = Math.max(hi, s.h[id - m]); }
                if (j < m - 1) { lo = Math.min(lo, s.h[id + m]); hi = Math.max(hi, s.h[id + m]); }
                int slope = Math.max(h - lo, hi - h);
                if (slope >= (high[id] ? 2 : 3) * b * STEEP[Math.min(STEEP.length - 1, Integer.numberOfTrailingZeros(b))]) {
                    s.rk[id] = cand[id];
                    int style = RockLook.codeStyle(cand[id]), wob = RockLook.codeWob(cand[id]);
                    if (!snowy[id]) s.ground[id] = palette.rock(style, RockLook.index(seed, style, RockLook.band(h - 1, wob)));
                } else if (!snowy[id] && slope >= b && hi >= h + 4 * b) {
                    long bx = (long) Math.floor(s.x0) + (long) (i - 1) * b, bz = (long) Math.floor(s.z0) + (long) (j - 1) * b;
                    int sc = RockLook.scree(bx, bz);
                    if (sc != 0) s.ground[id] = palette.block(sc == 2 ? "cobblestone" : "gravel");
                }
            }
    }

    // Оттенок воды плавно переходит между биомами, как в игре (смешивание биомов 5 на 5 блоков): без этого река
    // на стыке биомов делилась на куски разного цвета с резкой границей по блоку.
    private static void blendWater(Cols s) {
        int m = s.m, r = s.cell == 1 ? 2 : s.cell == 2 ? 1 : 0;
        if (r == 0) return;
        int[] src = s.wcol.clone();
        for (int j = 0; j < m; j++)
            for (int i = 0; i < m; i++) {
                int id = j * m + i, c0 = src[id];
                if (c0 == 0) continue;
                boolean same = true;
                int rr = 0, gg = 0, bb = 0, cnt = 0;
                for (int dj = -r; dj <= r; dj++)
                    for (int di = -r; di <= r; di++) {
                        int a = i + di, b = j + dj;
                        if (a < 0 || b < 0 || a >= m || b >= m) continue;
                        int c = src[b * m + a];
                        if (c == 0) continue;
                        same &= c == c0;
                        rr += (c >> 16) & 255; gg += (c >> 8) & 255; bb += c & 255;
                        cnt++;
                    }
                if (!same) s.wcol[id] = Math.max(1, (rr / cnt) << 16 | (gg / cnt) << 8 | bb / cnt);
            }
    }

    // Во сколько раз меньше перепад на блок у крупных столбцов (1, 2, 4...) считается скалой: середина крупного
    // столбца сглаживает уступы, без поправки вдали скал меньше, чем вблизи. Подобрано по доле скал на горе мезы.
    static final double[] STEEP = { 1, 0.8, 0.82, 0.76, 0.57, 0.48, 0.4, 0.35 };

    private static long mix(long x, long z, long salt) {
        long k = x * 0x632BE59BD9B4E019L ^ z * 0x9E3779B97F4A7C15L ^ salt * 0xD1B54A32D192ED03L;
        k ^= k >>> 31;
        k *= 0xBF58476D1CE4E5B9L;
        k ^= k >>> 29;
        return k;
    }

    // от 0 до 1 из битов хеша
    private static double unit(long k, int shift) { return ((k >>> shift) & 0xFFFF) / 65536.0; }

    public static TileMesh mesh(Cols s, Opts o) { return mesh(s, o, null); }

    // Сетка тайла из столбцов. seen: посещённые чанки, их столбцы рисуются как были в игре (null, только расчёт).
    public static TileMesh mesh(Cols s, Opts o, Seen seen) {
        int n = s.n, m = s.m, b = s.cell;
        // копии: посещённые столбцы меняют высоту, воду и дно острова
        short[] hh = s.h, ww = s.w;
        float[] lowv = s.low;
        boolean[] real = null;
        int[] rc = null;
        // висящее над землёй: до Seen.LAYERS кусков на столбец (верх, низ, цвет), hn сколько их
        float[] ht = null, hb = null;
        int[] hc = null;
        byte[] hn = null;
        if (seen != null) {
            long bx0 = (long) Math.floor(s.x0) - b + (b > 1 ? b / 2 : 0), bz0 = (long) Math.floor(s.z0) - b + (b > 1 ? b / 2 : 0);
            int lcx = Integer.MIN_VALUE, lcz = 0;
            Seen.Chunk ch = null;
            for (int j = 0; j < m; j++)
                for (int i = 0; i < m; i++) {
                    long bx = bx0 + (long) i * b, bz = bz0 + (long) j * b;
                    int cx = (int) (bx >> 4), cz = (int) (bz >> 4);
                    if (cx != lcx || cz != lcz) {
                        ch = seen.chunk(cx, cz);
                        lcx = cx;
                        lcz = cz;
                    }
                    if (ch == null) continue;
                    int k = (int) (bz & 15) << 4 | (int) (bx & 15);
                    if ((ch.c[k] & Seen.HAVE) == 0) continue;
                    int id = j * m + i;
                    int gy = ch.y[k], gc = ch.c[k];
                    boolean ground = (gc & Seen.NOGROUND) == 0;
                    for (int at = ch.first(k); at >= 0 && at < ch.hang.length && Seen.spanCol(ch.hang[at]) == k; at++) {
                        long sp = ch.hang[at];
                        if (!o.hang()) {
                            // без висящего: низкая крона сливается с землёй столбцом, как раньше, высокое не рисуется
                            if (ground && Seen.spanBottom(sp) - gy <= 8 && Seen.spanTop(sp) > gy) {
                                gy = Seen.spanTop(sp);
                                gc = Seen.HAVE | Seen.PLAIN | Seen.spanRgb(sp);
                            }
                            continue;
                        }
                        if (hn == null) {
                            hn = new byte[m * m];
                            ht = new float[Seen.LAYERS * m * m];
                            hb = new float[Seen.LAYERS * m * m];
                            hc = new int[Seen.LAYERS * m * m];
                        }
                        if (hn[id] >= Seen.LAYERS) break;
                        int at2 = hn[id]++ * m * m + id;
                        ht[at2] = Seen.spanTop(sp);
                        hb[at2] = Seen.spanBottom(sp);
                        hc[at2] = Seen.spanRgb(sp);
                    }
                    if (!ground) continue;
                    if (real == null) {
                        real = new boolean[m * m];
                        rc = new int[m * m];
                        hh = s.h.clone();
                        ww = s.w.clone();
                        if (lowv != null) lowv = lowv.clone();
                    }
                    real[id] = true;
                    rc[id] = gc;
                    // земля не тронута: бока остаются расчётными (трава и земля, слои скалы)
                    if (gy == s.h[id] && ch.w[k] == s.w[id] && (gc & Seen.PLAIN) != 0 && s.rk[id] != 0) rc[id] |= KEEP;
                    hh[id] = (short) gy;
                    ww[id] = ch.w[k];
                    // постройка над пустотой: тонкая плита
                    if (lowv != null && Float.isNaN(lowv[id])) lowv[id] = gy - 1;
                }
        }
        float[] ty = new float[m * m];
        int[] tc = new int[m * m], rock = new int[m * m];
        // порода на боку столбца (RockLook.code): слои красит шейдер
        byte[] rk = real == null ? s.rk : new byte[m * m];
        byte[] kd = new byte[m * m];
        // 0 суша, 1 вода, 2 лёд, 3 лес столбцом
        byte[] what = new byte[m * m];
        boolean[] gone = new boolean[m * m];
        boolean single = o.treeCell() >= b;
        int q5 = o.merge() ? 0xF8F8F8 : 0xFFFFFF;
        long cx0 = Math.floorDiv((long) Math.floor(s.x0), b) - 1, cz0 = Math.floorDiv((long) Math.floor(s.z0), b) - 1;
        TileMesh.Quads water = o.clearWater() ? new TileMesh.Quads() : null;
        for (int j = 0; j < m; j++)
            for (int i = 0; i < m; i++) {
                int id = j * m + i;
                gone[id] = lowv != null && Float.isNaN(lowv[id]);
                boolean seenCol = real != null && real[id];
                rock[id] = TileMesh.pack(TileMesh.rock(Macro.STYLES[s.st[id]]));
                boolean wet = ww[id] != Short.MIN_VALUE;
                if (wet && !seenCol && o.ice() && (s.fl[id] & 1) != 0) {
                    ty[id] = ww[id];
                    tc[id] = TileMesh.ICE & q5;
                    what[id] = 2;
                    continue;
                }
                if (wet) {
                    double depth = Math.max(1, ww[id] - hh[id]);
                    double[] bed = TileMesh.seabed(depth);
                    int tint = s.wcol[id] != 0 ? s.wcol[id] : TileMesh.WATER;
                    what[id] = 1;
                    if (o.clearWater()) {
                        ty[id] = hh[id];
                        tc[id] = TileMesh.pack(bed) & q5;
                    } else {
                        ty[id] = ww[id] - 0.1f;
                        tc[id] = TileMesh.pack(TileMesh.waterOver(bed, tint, depth)) & q5;
                    }
                    continue;
                }
                if (seenCol) {
                    // как было в игре: без расчётных деревьев и леса
                    ty[id] = hh[id];
                    tc[id] = rc[id] & q5;
                    kd[id] = (byte) (!o.blockSides() || (rc[id] & Seen.PLAIN) != 0 ? TileMesh.PLAIN : TileMesh.kind(rc[id] & 0xFFFFFF, s.st[id], false));
                    if ((rc[id] & KEEP) != 0) rk[id] = s.rk[id];
                    what[id] = 4;
                    continue;
                }
                if (real != null) rk[id] = s.rk[id];
                ty[id] = hh[id];
                tc[id] = s.ground[id] & q5;
                kd[id] = (byte) (o.blockSides() ? TileMesh.kind(s.ground[id], s.st[id], o.mesaBands()) : TileMesh.PLAIN);
                // лес вдали: столбец поднимается на высоту дерева и красится листвой
                if (o.canopy() && !single && s.tree[id] != 0) {
                    double dens = (s.dens[id] & 255) / 100.0;
                    long k = mix(cx0 + i, cz0 + j, b);
                    double cover = Math.min(1, dens * o.treeDensity() * 0.8 * b * b / (GRID * GRID));
                    if (unit(k, 0) < cover) {
                        ty[id] += (float) Math.round((4 + 5 * unit(k, 16)) * Math.min(1.3, dens));
                        tc[id] = TileMesh.scale(s.tree[id] & 0xFFFFFF, 0.9 + 0.2 * unit(k, 32)) & q5;
                        kd[id] = TileMesh.PLAIN;
                        what[id] = 3;
                    }
                }
            }
        TileMesh.Quads q = new TileMesh.Quads();
        tops(q, n, m, b, ty, tc, gone, o.merge());
        if (water != null) waterSides(water, s, o, hh, ww, ty, what, gone, waterTops(water, s, hh, ww, what, gone, o.merge()));
        sides(q, s, o, ty, tc, kd, rock, rk, gone);
        if (lowv != null) under(q, s, o, lowv, ty, gone);
        if (single && o.treeDensity() > 0) trees(q, s, o, ty, what, gone);
        if (hn != null) hanging(q, s, o, ty, gone, ht, hb, hc, hn, q5);
        return new TileMesh(s.x0, s.z0, b, q, water);
    }

    // Верхние грани: соседние столбцы одной высоты и цвета сливаются в прямоугольник.
    private static void tops(TileMesh.Quads q, int n, int m, int b, float[] ty, int[] tc, boolean[] gone, boolean merge) {
        tops(q, n, m, b, ty, tc, gone, merge, false);
    }

    // flip: грань смотрит вниз (низ висящего куска).
    private static void tops(TileMesh.Quads q, int n, int m, int b, float[] ty, int[] tc, boolean[] gone, boolean merge, boolean flip) {
        boolean[] used = new boolean[m * m];
        for (int j = 1; j <= n; j++)
            for (int i = 1; i <= n; i++) {
                int id = j * m + i;
                if (used[id] || gone[id]) continue;
                float y = ty[id];
                int c = tc[id], w = 1, d = 1;
                if (merge) {
                    while (i + w <= n && !used[id + w] && !gone[id + w] && ty[id + w] == y && tc[id + w] == c) w++;
                    grow:
                    while (j + d <= n) {
                        for (int k = 0; k < w; k++) {
                            int e = id + d * m + k;
                            if (used[e] || gone[e] || ty[e] != y || tc[e] != c) break grow;
                        }
                        d++;
                    }
                }
                for (int dj = 0; dj < d; dj++)
                    for (int di = 0; di < w; di++) used[id + dj * m + di] = true;
                float x = (i - 1) * b, z = (j - 1) * b;
                int ct = 0xFF000000 | c;
                if (flip) {
                    q.vertex(x + w * b, y, z, ct);
                    q.vertex(x + w * b, y, z + d * b, ct);
                    q.vertex(x, y, z + d * b, ct);
                    q.vertex(x, y, z, ct);
                    continue;
                }
                q.vertex(x, y, z, ct);
                q.vertex(x, y, z + d * b, ct);
                q.vertex(x + w * b, y, z + d * b, ct);
                q.vertex(x + w * b, y, z, ct);
            }
    }

    // Висящее в воздухе: у каждого куска верх, низ и бока там, где их не закрывает сосед. Земля под ним рисуется как обычно.
    private static void hanging(TileMesh.Quads q, Cols s, Opts o, float[] ty, boolean[] gone, float[] ht, float[] hb, int[] hc, byte[] hn, int q5) {
        int n = s.n, m = s.m, b = s.cell, mm = m * m;
        boolean[] none = new boolean[mm];
        int[] col = new int[mm];
        float[] y = new float[mm];
        for (int l = 0; l < Seen.LAYERS; l++) {
            boolean any = false;
            for (int id = 0; id < mm; id++) {
                none[id] = hn[id] <= l;
                any |= !none[id];
                col[id] = hc[l * mm + id] & q5;
            }
            if (!any) break;
            System.arraycopy(ht, l * mm, y, 0, mm);
            tops(q, n, m, b, y, col, none, o.merge(), false);
            System.arraycopy(hb, l * mm, y, 0, mm);
            for (int id = 0; id < mm; id++) col[id] = TileMesh.shadeRgb(col[id], o.down()) & 0xFFFFFF;
            tops(q, n, m, b, y, col, none, o.merge(), true);
        }
        Run run = new Run(q, o.merge());
        // видимые части бока: от куска отнимается земля соседа и его висящие куски
        float[] lo = new float[8], hi = new float[8];
        for (int dir = 0; dir < 4; dir++) {
            int step = dir == 0 ? -1 : dir == 1 ? 1 : dir == 2 ? -m : m;
            double shade = dir < 2 ? o.we() : o.ns();
            for (int a = 1; a <= n; a++) {
                run.reset();
                for (int r = 1; r <= n; r++) {
                    int i = dir < 2 ? a : r, j = dir < 2 ? r : a, id = j * m + i, nb = id + step;
                    float x = (i - 1) * b, z = (j - 1) * b;
                    if (dir == 0) run.next(x, z, x, z + b);
                    else if (dir == 1) run.next(x + b, z, x + b, z + b);
                    else if (dir == 2) run.next(x, z, x + b, z);
                    else run.next(x, z + b, x + b, z + b);
                    for (int l = 0; l < hn[id]; l++) {
                        int cnt = 1;
                        lo[0] = hb[l * mm + id];
                        hi[0] = ht[l * mm + id];
                        if (!gone[nb]) cnt = cut(lo, hi, cnt, Float.NEGATIVE_INFINITY, ty[nb]);
                        for (int k = 0; k < hn[nb]; k++) cnt = cut(lo, hi, cnt, hb[k * mm + nb], ht[k * mm + nb]);
                        int c = TileMesh.shadeRgb(hc[l * mm + id] & q5, shade);
                        for (int k = 0; k < cnt; k++) run.seg(lo[k], hi[k], c);
                    }
                }
            }
        }
    }

    // Отнять от отрезков отрезок от a до b; возвращает, сколько их осталось (не больше 8).
    private static int cut(float[] lo, float[] hi, int cnt, float a, float b) {
        int out = cnt;
        for (int k = 0; k < cnt; k++) {
            if (b <= lo[k] || a >= hi[k]) continue;
            float l = lo[k], h = hi[k];
            if (a > l && b < h) {
                // середина закрыта: остаются низ и верх
                hi[k] = a;
                if (out < lo.length) {
                    lo[out] = b;
                    hi[out++] = h;
                }
            } else if (a > l) hi[k] = a;
            else if (b < h) lo[k] = b;
            else hi[k] = l;
        }
        // пустые отрезки убираются
        int w = 0;
        for (int k = 0; k < out; k++)
            if (hi[k] > lo[k]) {
                lo[w] = lo[k];
                hi[w++] = hi[k];
            }
        return w;
    }

    // Прозрачная вода отдельным слоем над дном. Возвращает цвет воды по столбцам (0, не вода).
    private static int[] waterTops(TileMesh.Quads q, Cols s, short[] hh, short[] ww, byte[] what, boolean[] gone, boolean merge) {
        int n = s.n, m = s.m, b = s.cell;
        int[] col = new int[m * m];
        for (int id = 0; id < m * m; id++) {
            if (what[id] != 1 || gone[id]) continue;
            double depth = Math.max(1, ww[id] - hh[id]);
            int a = (int) (255 * Math.min(0.92, 0.5 + depth / 16));
            double dark = 1 - 0.45 * Macro.ss(4, 40, depth);
            int tint = s.wcol[id] != 0 ? s.wcol[id] : TileMesh.WATER;
            int rgb = MapRender.rgb(((tint >> 16) & 255) * dark, ((tint >> 8) & 255) * dark, (tint & 255) * dark);
            col[id] = (a & 0xF8) << 24 | rgb & 0xF8F8F8;
        }
        boolean[] used = new boolean[m * m];
        for (int j = 1; j <= n; j++)
            for (int i = 1; i <= n; i++) {
                int id = j * m + i;
                if (used[id] || col[id] == 0) continue;
                int c = col[id], w = 1, d = 1;
                short lv = ww[id];
                if (merge) {
                    while (i + w <= n && !used[id + w] && col[id + w] == c && ww[id + w] == lv) w++;
                    grow:
                    while (j + d <= n) {
                        for (int k = 0; k < w; k++) {
                            int e = id + d * m + k;
                            if (used[e] || col[e] != c || ww[e] != lv) break grow;
                        }
                        d++;
                    }
                }
                for (int dj = 0; dj < d; dj++)
                    for (int di = 0; di < w; di++) used[id + dj * m + di] = true;
                float x = (i - 1) * b, z = (j - 1) * b, y = lv - 0.1f;
                q.vertex(x, y, z, c);
                q.vertex(x, y, z + d * b, c);
                q.vertex(x + w * b, y, z + d * b, c);
                q.vertex(x + w * b, y, z, c);
            }
        return col;
    }

    // Бока воды там, где сосед ниже её уровня (суша или вода пониже). Без них вода выше соседей висела
    // в воздухе плоскостью: так рисовались водяные стены рек и озёр tcw и водопады.
    private static void waterSides(TileMesh.Quads q, Cols s, Opts o, short[] hh, short[] ww, float[] ty, byte[] what, boolean[] gone, int[] col) {
        int n = s.n, m = s.m, b = s.cell;
        Run run = new Run(q, o.merge());
        for (int dir = 0; dir < 4; dir++) {
            int step = dir == 0 ? -1 : dir == 1 ? 1 : dir == 2 ? -m : m;
            double shade = dir < 2 ? o.we() : o.ns();
            for (int a = 1; a <= n; a++) {
                run.reset();
                for (int r = 1; r <= n; r++) {
                    int i = dir < 2 ? a : r, j = dir < 2 ? r : a, id = j * m + i, nb = id + step;
                    float x = (i - 1) * b, z = (j - 1) * b;
                    if (dir == 0) run.next(x, z, x, z + b);
                    else if (dir == 1) run.next(x + b, z, x + b, z + b);
                    else if (dir == 2) run.next(x, z, x + b, z);
                    else run.next(x, z + b, x + b, z + b);
                    if (col[id] == 0) continue;
                    float hi = ww[id] - 0.1f;
                    float lo = gone[nb] ? hh[id] : what[nb] == 1 ? ww[nb] - 0.1f : ty[nb];
                    // снимки до 1.5.3 искали дно не глубже 48 блоков: у такой воды дно неизвестно, бок идёт до соседа
                    if (ww[id] - hh[id] < 48) lo = Math.max(lo, hh[id]);
                    if (lo >= hi) continue;
                    int c = col[id];
                    run.seg(lo, hi, c & 0xFF000000 | TileMesh.shadeRgb(c & 0xFFFFFF, shade) & 0xF8F8F8);
                }
            }
        }
    }

    // Куски боков одного ряда: одинаковые куски соседних столбцов продолжают один квад.
    private static final class Run {
        final TileMesh.Quads q;
        final boolean merge;
        float[] plo = new float[8], phi = new float[8], clo = new float[8], chi = new float[8];
        int[] pcol = new int[8], pq = new int[8], ccol = new int[8], cq = new int[8];
        int pn, cn;
        // грань идёт от (ax, az) до (bx, bz)
        float ax, az, bx, bz;

        Run(TileMesh.Quads q, boolean merge) { this.q = q; this.merge = merge; }

        void reset() { pn = cn = 0; }

        void next(float ax, float az, float bx, float bz) {
            float[] t = plo; plo = clo; clo = t;
            t = phi; phi = chi; chi = t;
            int[] u = pcol; pcol = ccol; ccol = u;
            u = pq; pq = cq; cq = u;
            pn = cn;
            cn = 0;
            this.ax = ax; this.az = az; this.bx = bx; this.bz = bz;
        }

        void seg(float lo, float hi, int col) {
            int at = -1;
            if (merge) for (int k = 0; k < pn; k++) if (plo[k] == lo && phi[k] == hi && pcol[k] == col) { at = pq[k]; break; }
            if (at >= 0) {
                q.moveXZ(at + 2, bx, bz);
                q.moveXZ(at + 3, bx, bz);
            } else {
                at = q.count();
                q.vertex(ax, hi, az, col);
                q.vertex(ax, lo, az, col);
                q.vertex(bx, lo, bz, col);
                q.vertex(bx, hi, bz, col);
            }
            if (cn == clo.length) {
                clo = java.util.Arrays.copyOf(clo, cn * 2); chi = java.util.Arrays.copyOf(chi, cn * 2);
                ccol = java.util.Arrays.copyOf(ccol, cn * 2); cq = java.util.Arrays.copyOf(cq, cn * 2);
                plo = java.util.Arrays.copyOf(plo, cn * 2); phi = java.util.Arrays.copyOf(phi, cn * 2);
                pcol = java.util.Arrays.copyOf(pcol, cn * 2); pq = java.util.Arrays.copyOf(pq, cn * 2);
            }
            clo[cn] = lo; chi[cn] = hi; ccol[cn] = col; cq[cn++] = at;
        }

        // Бок от lo до hi, как TileMesh.sideFaces: у травы полоска травы и земля ниже, у снега камень, у мезы слои.
        // code: порода скалы (RockLook.code) или 0. У скалы цвет вершины это только яркость грани, а код уходит в альфу:
        // слои по высоте красит шейдер из таблицы пород, поэтому бок любой высоты остаётся одним квадом.
        void side(float lo, float hi, int top, int kind, int rock, double shade, float strip, int code) {
            if (code != 0) {
                int grey = (int) Math.round(255 * shade);
                int col = (255 - code) << 24 | grey << 16 | grey << 8 | grey;
                float st = kind == TileMesh.SNOW ? Math.min(hi - lo, strip) : 0;
                if (st > 0) seg(hi - st, hi, TileMesh.shadeRgb(top, shade));
                if (hi - st > lo) seg(lo, hi - st, col);
                return;
            }
            if (kind == TileMesh.PLAIN || kind == TileMesh.MESA && hi - lo < 3) {
                seg(lo, hi, TileMesh.shadeRgb(top, shade));
                return;
            }
            if (kind == TileMesh.MESA) {
                float bh = 4;
                while ((hi - lo) / bh > 24) bh *= 2;
                float y = hi;
                while (y > lo) {
                    float y2 = Math.max(lo, (float) (Math.ceil(y / bh) - 1) * bh);
                    if (y2 >= y) y2 = Math.max(lo, y - bh);
                    seg(y2, y, TileMesh.shadeRgb(TileMesh.band(y2 + 0.5), shade));
                    y = y2;
                }
                return;
            }
            float st = Math.min(hi - lo, strip);
            seg(hi - st, hi, TileMesh.shadeRgb(top, shade));
            if (hi - st > lo) seg(lo, hi - st, TileMesh.shadeRgb(kind == TileMesh.GRASS ? TileMesh.DIRT : rock, shade));
        }
    }

    // Бока столбцов к более низким соседям. На краю тайла бок всегда уходит вниз хотя бы на столбец:
    // у соседнего тайла столбцы могут быть другого размера, без запаса между тайлами видно небо.
    private static void sides(TileMesh.Quads q, Cols s, Opts o, float[] ty, int[] tc, byte[] kd, int[] rock, byte[] rk, boolean[] gone) {
        int n = s.n, m = s.m, b = s.cell;
        float strip = 0.2f * b;
        Run run = new Run(q, o.merge());
        // dir: 0 запад, 1 восток (ряд идёт по z), 2 север, 3 юг (ряд идёт по x)
        for (int dir = 0; dir < 4; dir++) {
            int step = dir == 0 ? -1 : dir == 1 ? 1 : dir == 2 ? -m : m;
            double shade = dir < 2 ? o.we() : o.ns();
            for (int a = 1; a <= n; a++) {
                run.reset();
                for (int r = 1; r <= n; r++) {
                    int i = dir < 2 ? a : r, j = dir < 2 ? r : a, id = j * m + i, nb = id + step;
                    float x = (i - 1) * b, z = (j - 1) * b;
                    if (dir == 0) run.next(x, z, x, z + b);
                    else if (dir == 1) run.next(x + b, z, x + b, z + b);
                    else if (dir == 2) run.next(x, z, x + b, z);
                    else run.next(x, z + b, x + b, z + b);
                    if (gone[id]) continue;
                    float top = ty[id];
                    // у края острова верхний слой до 4 блоков, ниже камень до дна (рисует under)
                    float low = gone[nb] ? top - 4 : ty[nb];
                    boolean edge = dir == 0 ? i == 1 : dir == 1 ? i == n : dir == 2 ? j == 1 : j == n;
                    if (edge && !gone[nb]) low = Math.min(low, top - b);
                    // вдали полоска травы на боку не видна, а квадов от неё вдвое больше
                    int kind = b >= 4 && kd[id] != TileMesh.MESA ? TileMesh.PLAIN : kd[id];
                    // вдали заснеженный склон остаётся белым: полоска снега на боку там не видна
                    int code = b >= 4 && kd[id] == TileMesh.SNOW ? 0 : rk[id];
                    if (low < top) run.side(low, top, tc[id], kind, rock[id], shade, strip, code);
                }
            }
        }
    }

    static final int ISLE_ROCK = 0x6F6A64;
    // пометка в цвете посещённого столбца: бока расчётные
    private static final int KEEP = 0x40000000;

    // Мир TC Islands: дно острова и каменные бока к пустоте.
    private static void under(TileMesh.Quads q, Cols s, Opts o, float[] low, float[] ty, boolean[] gone) {
        int n = s.n, m = s.m, b = s.cell;
        int bottom = TileMesh.shadeRgb(ISLE_ROCK, o.down());
        for (int j = 1; j <= n; j++)
            for (int i = 1; i <= n; i++) {
                int id = j * m + i;
                if (gone[id]) continue;
                float x = (i - 1) * b, z = (j - 1) * b, y = ty[id], lo = Math.min(low[id], y - 3);
                q.vertex(x + b, lo, z, bottom);
                q.vertex(x + b, lo, z + b, bottom);
                q.vertex(x, lo, z + b, bottom);
                q.vertex(x, lo, z, bottom);
                int[] nb = { id - 1, id + 1, id - m, id + m };
                for (int d = 0; d < 4; d++) {
                    int a = nb[d];
                    float to = gone[a] ? Math.min(y, y - 4) : Math.min(y, Math.min(ty[a], low[a]));
                    if (to <= lo) continue;
                    int sc = TileMesh.shadeRgb(ISLE_ROCK, d < 2 ? o.we() : o.ns());
                    if (d == 0) quad(q, x, z, x, z + b, lo, to, sc);
                    else if (d == 1) quad(q, x + b, z, x + b, z + b, lo, to, sc);
                    else if (d == 2) quad(q, x, z, x + b, z, lo, to, sc);
                    else quad(q, x, z + b, x + b, z + b, lo, to, sc);
                }
            }
    }

    private static void quad(TileMesh.Quads q, float ax, float az, float bx, float bz, float lo, float hi, int c) {
        q.vertex(ax, hi, az, c);
        q.vertex(ax, lo, az, c);
        q.vertex(bx, lo, bz, c);
        q.vertex(bx, hi, bz, c);
    }

    // Коробка: верх, четыре бока и низ, если нужен. Свет граней как у блоков в игре.
    private static void box(TileMesh.Quads q, Opts o, float x0, float z0, float x1, float z1, float y0, float y1, int rgb, boolean bottom) {
        int top = 0xFF000000 | rgb, we = TileMesh.shadeRgb(rgb, o.we()), ns = TileMesh.shadeRgb(rgb, o.ns());
        q.vertex(x0, y1, z0, top);
        q.vertex(x0, y1, z1, top);
        q.vertex(x1, y1, z1, top);
        q.vertex(x1, y1, z0, top);
        quad(q, x0, z0, x0, z1, y0, y1, we);
        quad(q, x1, z0, x1, z1, y0, y1, we);
        quad(q, x0, z0, x1, z0, y0, y1, ns);
        quad(q, x0, z1, x1, z1, y0, y1, ns);
        if (bottom) {
            int bt = TileMesh.shadeRgb(rgb, o.down());
            q.vertex(x1, y0, z0, bt);
            q.vertex(x1, y0, z1, bt);
            q.vertex(x0, y0, z1, bt);
            q.vertex(x0, y0, z0, bt);
        }
    }

    // Отдельные деревья. Место дерева берётся из хеша ячейки GRID на GRID блоков по мировым координатам,
    // поэтому на тайлах с блоком 1 и 2 дерево одно и то же. С настоящими деревьями чанков места не совпадают.
    private static void trees(TileMesh.Quads q, Cols s, Opts o, float[] ty, byte[] what, boolean[] gone) {
        int n = s.n, m = s.m, b = s.cell;
        long wx = (long) Math.floor(s.x0), wz = (long) Math.floor(s.z0);
        long ga = Math.floorDiv(wx, GRID), gb = Math.floorDiv(wx + (long) n * b - 1, GRID);
        long gc = Math.floorDiv(wz, GRID), gd = Math.floorDiv(wz + (long) n * b - 1, GRID);
        for (long gz = gc; gz <= gd; gz++)
            for (long gx = ga; gx <= gb; gx++) {
                long k = mix(gx, gz, 7);
                long bx = gx * GRID + (k & 3), bz = gz * GRID + ((k >>> 2) & 3);
                if (bx < wx || bz < wz) continue;
                int i = (int) ((bx - wx) / b) + 1, j = (int) ((bz - wz) / b) + 1;
                if (i > n || j > n) continue;
                int id = j * m + i;
                if (s.tree[id] == 0 || what[id] != 0 || gone[id]) continue;
                double dens = (s.dens[id] & 255) / 100.0;
                if (unit(k, 8) >= Math.min(1, dens * o.treeDensity() * 0.8)) continue;
                int kind = Math.min(SWAMP, s.tree[id] >>> 24);
                int leaf = TileMesh.scale(s.tree[id] & 0xFFFFFF, 0.88 + 0.24 * unit(k, 24));
                float x = b == 1 ? bx - wx : (i - 1) * b, z = b == 1 ? bz - wz : (j - 1) * b;
                tree(q, o, x, ty[id], z, b, kind, leaf, k >>> 40);
            }
    }

    // Одно дерево: ствол и крона из одной или двух коробок. При блоке 2 всё вдвое грубее.
    private static void tree(TileMesh.Quads q, Opts o, float x, float y, float z, int b, int kind, int leaf, long rnd) {
        int r1 = (int) (rnd & 7), r2 = (int) ((rnd >>> 3) & 7);
        // h высота ствола, tw его толщина, ra и rb вылет нижней и верхней коробки кроны, a0 a1 b1 их высоты от конца ствола
        int h, tw = 1, ra = 2, rb = 1, a0 = -2, a1 = 0, b1 = 2;
        switch (kind) {
            case BIRCH -> h = 5 + r1 % 3;
            case SPRUCE -> { h = 6 + r1 % 5; a0 = 2 - h; a1 = -3; b1 = 1; }
            case JUNGLE -> {
                if (r2 == 0) { h = 16 + r1; tw = 2; ra = 3; rb = 2; b1 = 1; }
                else { h = 7 + r1 % 6; b1 = 1; }
            }
            case ACACIA -> { h = 5 + r1 % 3; ra = 3; rb = 2; a0 = 0; a1 = 1; b1 = 2; }
            case DARK_OAK -> { h = 5 + r1 % 2; tw = 2; ra = 3; rb = 2; a1 = 1; b1 = 2; }
            case CHERRY -> { h = 4 + r1 % 2; ra = 3; rb = 2; a0 = -1; a1 = 2; b1 = 3; }
            case SWAMP -> { h = 5 + r1 % 3; ra = 3; rb = 2; }
            default -> h = 4 + r1 % 3;
        }
        float w = Math.max(tw, b);
        int trunk = TRUNK[kind];
        // ствол без верха: его закрывает крона
        float t1 = y + h + a0;
        if (t1 > y) {
            int we = TileMesh.shadeRgb(trunk, o.we()), ns = TileMesh.shadeRgb(trunk, o.ns());
            quad(q, x, z, x, z + w, y, t1, we);
            quad(q, x + w, z, x + w, z + w, y, t1, we);
            quad(q, x, z, x + w, z, y, t1, ns);
            quad(q, x, z + w, x + w, z + w, y, t1, ns);
        }
        if (b > 1) {
            // вдали крона грубее: широкий низ и макушка в один столбец, а не одна высокая коробка
            float r = ra >= 3 ? b : b * 0.5f, mid = Math.max(t1 + 1, y + h + Math.min(a1, b1 - 1));
            box(q, o, x - r, z - r, x + w + r, z + w + r, t1, mid, leaf, true);
            box(q, o, x, z, x + w, z + w, mid, y + h + b1, leaf, false);
            return;
        }
        box(q, o, x - ra, z - ra, x + w + ra, z + w + ra, t1, y + h + a1, leaf, true);
        box(q, o, x - rb, z - rb, x + w + rb, z + w + rb, y + h + a1, y + h + b1, leaf, false);
        // ель: острая макушка
        if (kind == SPRUCE) box(q, o, x, z, x + w, z + w, y + h + b1, y + h + b1 + 1, leaf, false);
    }
}
