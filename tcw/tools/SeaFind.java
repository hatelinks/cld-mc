import dev.cld.tcw.gen.*;

// острова в море и полярные районы вокруг точки: java -cp /tmp/tcw SeaFind <seed> <cx> <cz> <радиус>
public class SeaFind {
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        double cx = Double.parseDouble(a[1]), cz = Double.parseDouble(a[2]), r = Double.parseDouble(a[3]);
        Terrain t = new Terrain(seed);
        int n = 0;
        for (int i = (int) Math.floor((cx - r) / SeaIsles.CELL); i <= (cx + r) / SeaIsles.CELL; i++)
            for (int j = (int) Math.floor((cz - r) / SeaIsles.CELL); j <= (cz + r) / SeaIsles.CELL; j++) {
                SeaIsles.Isle is = t.sea.cell(i, j);
                if (is == null) continue;
                n++;
                Terrain.Column c = t.column(is.x, is.z, new Terrain.Column());
                System.out.printf("%s var %d at %d %d ext %d top %.0f%n", is.kind == SeaIsles.VOLCANO ? "volcano" : "ice", is.var, (int) is.x, (int) is.z, (int) is.ext, c.height);
            }
        System.out.println("isles: " + n);
    }
}
