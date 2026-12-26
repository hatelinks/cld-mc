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
    }

    // высота верхнего блока земли в местных координатах
    public double at(int lx, int lz) {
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
