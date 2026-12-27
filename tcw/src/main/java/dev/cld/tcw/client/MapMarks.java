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

    static List<Mark> all() {
        List<Mark> out = new ArrayList<>();
        for (List<Mark> l : BY.values()) out.addAll(l);
        return out;
    }
}
