import dev.cld.far.gen.ColumnTile;
import dev.cld.far.gen.LodTree;
import dev.cld.far.gen.TileMesh;
import dev.cld.tcw.gen.Terrain;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

// Проверка пост-режимов вне игры: сколько тайлов, время расчёта, вершины, кадр программным растеризатором.
// java PostBench <seed> <x> <y|+над землёй> <z> <yaw> <дальность> <поблочно до> <спад> <clip> <out.png> [потоки] [деревья 0..2] [склейка 0|1] [острова 0|1]
public class PostBench {
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        double cx = Double.parseDouble(a[1]), cz = Double.parseDouble(a[3]);
        boolean isles = a.length > 13 && a[13].equals("1");
        Terrain t = new Terrain(seed, dev.cld.tcw.gen.Options.DEFAULT.withWorld(isles ? 1 : 0));
        double ground = t.column(cx, cz, new Terrain.Column()).height;
        double cy = a[2].startsWith("+") ? Math.max(ground, 63) + Double.parseDouble(a[2].substring(1)) : Double.parseDouble(a[2]);
        double yaw = Math.toRadians(Double.parseDouble(a[4]));
        double dist = Double.parseDouble(a[5]), radius = Double.parseDouble(a[6]), base = Double.parseDouble(a[7]), clip = Double.parseDouble(a[8]);
        int threads = a.length > 10 ? Integer.parseInt(a[10]) : 1;
        int treeCell = a.length > 11 ? Integer.parseInt(a[11]) : 2;
        boolean merge = a.length <= 12 || !a[12].equals("0");
        double tile0 = ColumnTile.N;
        List<long[]> want = new ArrayList<>();
        LodTree.select(cx, cy, cz, dist, clip, radius / (tile0 * 2), tile0, base, new LodTree.Sink() {
            public boolean ready(long key) { return true; }
            public void draw(long key, int l, int tx, int tz) { want.add(new long[] { l, tx, tz }); }
            public void want(long key, int l, int tx, int tz, double p) {}
        });
        int[] perLevel = new int[24];
        long[] vertsLevel = new long[24], nsLevel = new long[24];
        for (long[] w : want) perLevel[(int) w[0]]++;
        ColumnTile.Opts o = new ColumnTile.Opts(true, true, true, true, treeCell, true, 1, merge, true, 1);
        long t0 = System.nanoTime();
        AtomicLong verts = new AtomicLong(), sampleNs = new AtomicLong(), meshNs = new AtomicLong(), bytes = new AtomicLong();
        TileMesh[] meshes = new TileMesh[want.size()];
        java.util.concurrent.ForkJoinPool pool = new java.util.concurrent.ForkJoinPool(threads);
        pool.submit(() -> IntStream.range(0, want.size()).parallel().forEach(i -> {
            long[] w = want.get(i);
            int cell = 1 << w[0];
            double s = tile0 * cell;
            long a0 = System.nanoTime();
            ColumnTile.Cols c = ColumnTile.sample(t, FarPreview.PREVIEW, w[1] * s, w[2] * s, cell, () -> false);
            long a1 = System.nanoTime();
            meshes[i] = ColumnTile.mesh(c, o);
            long a2 = System.nanoTime();
            sampleNs.addAndGet(a1 - a0);
            meshNs.addAndGet(a2 - a1);
            bytes.addAndGet(c.bytes());
            int v = meshes[i].vertices() + meshes[i].waterVertices();
            verts.addAndGet(v);
            synchronized (vertsLevel) { vertsLevel[(int) w[0]] += v; nsLevel[(int) w[0]] += a2 - a0; }
        })).get();
        double sec = (System.nanoTime() - t0) / 1e9;
        for (int l = 0; l < 24; l++)
            if (perLevel[l] > 0) System.out.printf("  блок %d: тайлов %d, вершин на тайл %d, мс на тайл %.1f%n", 1 << l, perLevel[l], vertsLevel[l] / perLevel[l], nsLevel[l] / 1e6 / perLevel[l]);
        System.out.printf("тайлов %d, %.2f с на %d потоках (расчёт %.1f с, сетка %.1f с), вершин %d (%.0f МБ видеопамяти), столбцы %.0f МБ%n",
                want.size(), sec, threads, sampleNs.get() / 1e9, meshNs.get() / 1e9, verts.get(), verts.get() * 16 / 1e6, bytes.get() / 1e6);
        FarPreview.ROCK = dev.cld.far.gen.RockLook.table(seed, dev.cld.far.gen.RockLook.defaults());
        FarPreview.render(meshes, cx, cy, cz, yaw, dist, clip, new File(a[9]));
    }
}
