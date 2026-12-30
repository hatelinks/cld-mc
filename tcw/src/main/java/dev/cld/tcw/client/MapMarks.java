package dev.cld.tcw.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Метки других модов на карте мира (например поселения cld_kingdoms). Мод зовёт set со своим именем и списком точек.
public final class MapMarks {
    private MapMarks() {}

    public record Mark(double x, double z, int color, String name) {}

    private static final Map<String, List<Mark>> BY = new ConcurrentHashMap<>();

    // массивами, чтобы другой мод мог звать через рефлексию без зависимости от tcw
    public static void set(String owner, double[] xs, double[] zs, int[] colors, String[] names) {
        List<Mark> l = new ArrayList<>();
        for (int i = 0; i < xs.length; i++) l.add(new Mark(xs[i], zs[i], colors[i], names[i]));
        if (l.isEmpty()) BY.remove(owner);
        else BY.put(owner, l);
    }

    public record Zone(double x, double z, double r, int color) {}

    private static final Map<String, List<Zone>> ZONES = new ConcurrentHashMap<>();

    // земли на карте: точка принадлежит ближайшему кругу, в который попала; у соседей разного цвета рисуется граница
    public static void zones(String owner, double[] xs, double[] zs, double[] rs, int[] colors) {
        List<Zone> l = new ArrayList<>();
        for (int i = 0; i < xs.length; i++) l.add(new Zone(xs[i], zs[i], rs[i], colors[i]));
        if (l.isEmpty()) ZONES.remove(owner);
        else ZONES.put(owner, l);
    }

    static List<Zone> zones() {
        List<Zone> out = new ArrayList<>();
        for (List<Zone> l : ZONES.values()) out.addAll(l);
        return out;
    }

    // цвет земли в точке мира или 0
    static int owner(List<Zone> zones, double x, double z) {
        int c = 0;
        double best = Double.MAX_VALUE;
        for (Zone q : zones) {
            double d = (q.x() - x) * (q.x() - x) + (q.z() - z) * (q.z() - z);
            if (d < q.r() * q.r() && d < best) { best = d; c = q.color(); }
        }
        return c;
    }

    static List<Mark> all() {
        List<Mark> out = new ArrayList<>();
        for (List<Mark> l : BY.values()) out.addAll(l);
        return out;
    }
}
