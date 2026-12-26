import dev.cld.tcw.gen.*;
import java.util.stream.IntStream;

// Проверка рек по модели рельефа, без игры: RiverCheck <seed> <x0> <z0> <размер>
// Считает столбцы реки, где вода стоит стеной: выше сухого соседа, выше воды соседа, слишком глубоко над дном.
public class RiverCheck {
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        int x0 = Integer.parseInt(a[1]), z0 = Integer.parseInt(a[2]), n = Integer.parseInt(a[3]);
        Terrain t = new Terrain(seed);
        float[] h = new float[n * n], w = new float[n * n];
        byte[] k = new byte[n * n];
        boolean[] br = new boolean[n * n];
        t.column(x0, z0, new Terrain.Column());
        IntStream.range(0, n).parallel().forEach(j -> {
            Terrain.Column c = new Terrain.Column();
            for (int i = 0; i < n; i++) {
                t.column(x0 + i, z0 + j, c);
                int id = j * n + i;
                h[id] = (float) Math.floor(c.height);
                w[id] = (float) Math.floor(c.water);
                k[id] = (byte) c.waterKind;
                br[id] = c.brook;
            }
        });
        long river = 0, brook = 0, deep = 0, maxDeep = 0;
        long[] dry = new long[4], step = new long[4];
        int[] lim = { 1, 3, 9, 20 };
        int worstDry = 0, wx = 0, wz = 0, worstStep = 0, sx = 0, sz = 0;
        for (int j = 1; j < n - 1; j++)
            for (int i = 1; i < n - 1; i++) {
                int id = j * n + i;
                if (br[id]) brook++;
                if (k[id] != Terrain.WATER_RIVER) continue;
                river++;
                int d = (int) (w[id] - h[id]);
                if (d > 12) deep++;
                maxDeep = Math.max(maxDeep, d);
                int gd = 0, gs = 0;
                for (int q = 0; q < 4; q++) {
                    int nb = id + (q == 0 ? 1 : q == 1 ? -1 : q == 2 ? n : -n);
                    if (k[nb] == Terrain.WATER_NONE) gd = Math.max(gd, (int) (w[id] - h[nb]));
                    else gs = Math.max(gs, (int) (w[id] - w[nb]));
                }
                for (int q = 0; q < 4; q++) {
                    if (gd >= lim[q]) dry[q]++;
                    if (gs >= lim[q] + 1) step[q]++;
                }
                if (gd > worstDry) { worstDry = gd; wx = x0 + i; wz = z0 + j; }
                if (gs > worstStep) { worstStep = gs; sx = x0 + i; sz = z0 + j; }
            }
        System.out.printf("река и ручьи %d столбцов, из них ручьи %d%n", river, brook);
        System.out.printf("вода выше сухого соседа: на 1+ %d, на 3+ %d, на 9+ %d, на 20+ %d (худшее %d у %d %d)%n", dry[0], dry[1], dry[2], dry[3], worstDry, wx, wz);
        System.out.printf("ступень воды к соседу: 2+ %d, 4+ %d, 10+ %d, 21+ %d (худшее %d у %d %d)%n", step[0], step[1], step[2], step[3], worstStep, sx, sz);
        System.out.printf("глубина больше 12: %d (самая большая %d)%n", deep, maxDeep);
    }
}
