import dev.cld.tcw.gen.*;

// Водяные стены по модели вместе с озёрами, без игры: WallCheck <seed> <x0> <z0> <размер>
// Вода рек из столбца, вода озёр как её нальёт WaterFeature (Terrain.lakeLevels по чанкам).
// Считает столбцы, где вода выше сухого соседа или его воды на 3, 9 и 20 блоков. RiverCheck озёра не видит.
public class WallCheck {
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        int x0 = Integer.parseInt(a[1]) & ~15, z0 = Integer.parseInt(a[2]) & ~15, n = (Integer.parseInt(a[3]) + 15) & ~15;
        Terrain t = new Terrain(seed);
        double[] wl = new double[n * n], g = new double[n * n];
        int[] lk = new int[256];
        Terrain.Column c = new Terrain.Column();
        int rivers = 0, lakes = 0;
        for (int cz = 0; cz < n; cz += 16)
            for (int cx = 0; cx < n; cx += 16) {
                boolean hl = t.lakeLevels(x0 + cx, z0 + cz, lk);
                for (int j = 0; j < 16; j++)
                    for (int i = 0; i < 16; i++) {
                        t.column(x0 + cx + i, z0 + cz + j, c);
                        int id = (cz + j) * n + cx + i;
                        g[id] = Math.floor(c.height);
                        wl[id] = Double.NaN;
                        if (c.waterKind == Terrain.WATER_RIVER) { wl[id] = Math.floor(c.water); rivers++; }
                        else if (hl && lk[j * 16 + i] != Integer.MIN_VALUE) { wl[id] = lk[j * 16 + i]; lakes++; }
                        else if (c.waterKind == Terrain.WATER_OCEAN) wl[id] = Macro.SEA;
                    }
            }
        int w3 = 0, w9 = 0, w20 = 0, worst = 0, wx = 0, wz = 0;
        for (int z = 1; z < n - 1; z++)
            for (int x = 1; x < n - 1; x++) {
                int id = z * n + x;
                if (Double.isNaN(wl[id]) || wl[id] <= Macro.SEA) continue;
                int m = 0;
                for (int d = 0; d < 4; d++) {
                    int j = id + (d == 0 ? 1 : d == 1 ? -1 : d == 2 ? n : -n);
                    double nl = Double.isNaN(wl[j]) ? g[j] : Math.max(g[j], wl[j]);
                    m = Math.max(m, (int) (wl[id] - nl));
                }
                if (m >= 3) w3++;
                if (m >= 9) w9++;
                if (m >= 20) w20++;
                if (m > worst) { worst = m; wx = x0 + x; wz = z0 + z; }
            }
        System.out.printf("реки %d столбцов, озёра %d%n", rivers, lakes);
        System.out.printf("вода выше соседа: на 3+ %d, на 9+ %d, на 20+ %d (худшее %d у %d %d)%n", w3, w9, w20, worst, wx, wz);
    }
}
