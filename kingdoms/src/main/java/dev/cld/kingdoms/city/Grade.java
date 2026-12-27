package dev.cld.kingdoms.city;

import dev.cld.kingdoms.world.Heights;
import net.minecraft.server.level.ServerLevel;

// Общий профиль земли поселения: высоты генератора по сетке, сильно сглаженные.
// По нему ровняется земля внутри стен, идут улицы, стены и ворота, встают дома: без подиумов и канав.
// Считается по генератору, а не по блокам мира, поэтому после перезапуска получается тот же.
public final class Grade {
    private static final int STEP = 8;
    private final int n, half;
    private final float[] h;
    // площадь ровная: на склоне из фонтана вытекала вода
    private final int plaza;
    private final double plazaY;
    // участки: x0, z0, x1, z1 и уровень земли под домом
    private final int[][] lots;
    private final double[] lotY;

    public Grade(ServerLevel level, CityPlan plan) {
        int reach = plan.extent + 24;
        this.half = (reach + STEP - 1) / STEP;
        this.n = half * 2 + 1;
        int sea = level.getSeaLevel();
        float[] a = new float[n * n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int v = Heights.base(level, plan.site.x + (i - half) * STEP, plan.site.z + (j - half) * STEP);
                a[i * n + j] = Math.max(v - 1, sea);
            }
        }
        // три прохода среднего по соседям дают плавный склон без ступеней
        float[] b = new float[n * n];
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    float sum = 0;
                    int cnt = 0;
                    for (int di = -2; di <= 2; di++) {
                        for (int dj = -2; dj <= 2; dj++) {
                            int x = i + di, z = j + dj;
                            if (x < 0 || z < 0 || x >= n || z >= n) continue;
                            sum += a[x * n + z];
                            cnt++;
                        }
                    }
                    b[i * n + j] = sum / cnt;
                }
            }
            float[] t = a;
            a = b;
            b = t;
        }
        this.h = a;
        this.plaza = plan.plaza;
        this.plazaY = Math.round(raw(0, 0));
        this.lots = new int[plan.lots.size()][];
        this.lotY = new double[plan.lots.size()];
        for (int i = 0; i < lots.length; i++) {
            CityPlan.Lot lot = plan.lots.get(i);
            lots[i] = new int[] {lot.x0, lot.z0, lot.x0 + lot.w - 1, lot.z0 + lot.d - 1};
            lotY[i] = Math.round(base(lot.cx(), lot.cz()));
        }
    }

    // уровень земли под домом на участке
    public int lotY(int index) { return (int) lotY[index]; }

    private static final int SKIRT = 9;

    // Высота верхнего блока земли. Под каждым домом земля ровная, вокруг дома она за девять блоков плавно
    // сходит к общему профилю: дом не стоит на тумбе и не врезан в склон, улица у двери на уровне пола.
    public double at(int lx, int lz) {
        double v = base(lx, lz);
        double sum = 0, wsum = 0;
        for (int i = 0; i < lots.length; i++) {
            int[] r = lots[i];
            int d = Math.max(Math.max(r[0] - lx, lx - r[2]), Math.max(r[1] - lz, lz - r[3]));
            if (d >= SKIRT) continue;
            double w = d <= 1 ? 1 : 1 - (d - 1) / (double) (SKIRT - 1);
            // сглаженный вес: без излома на краю пояса
            w = w * w * (3 - 2 * w);
            sum += w * lotY[i];
            wsum += w;
        }
        if (wsum == 0) return v;
        double rest = Math.max(0, 1 - wsum);
        return (sum + rest * v) / (wsum + rest);
    }

    // общий профиль с ровной площадью, без поправки на дома
    private double base(int lx, int lz) {
        double v = raw(lx, lz);
        int d = Math.max(Math.abs(lx), Math.abs(lz)) - plaza - 2;
        if (d <= 0) return plazaY;
        // за краем площади плавно возвращаемся к общему профилю
        if (d < 12) return plazaY + (v - plazaY) * d / 12.0;
        return v;
    }

    private double raw(int lx, int lz) {
        double fx = (double) lx / STEP + half, fz = (double) lz / STEP + half;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        i = Math.max(0, Math.min(n - 2, i));
        j = Math.max(0, Math.min(n - 2, j));
        double tx = Math.max(0, Math.min(1, fx - i)), tz = Math.max(0, Math.min(1, fz - j));
        double a = h[i * n + j] * (1 - tx) + h[(i + 1) * n + j] * tx;
        double b = h[i * n + j + 1] * (1 - tx) + h[(i + 1) * n + j + 1] * tx;
        return a * (1 - tz) + b * tz;
    }

    public int y(int lx, int lz) { return (int) Math.round(at(lx, lz)); }
}
