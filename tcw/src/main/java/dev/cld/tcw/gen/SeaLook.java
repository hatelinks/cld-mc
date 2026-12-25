package dev.cld.tcw.gen;

// вид поверхности островов в море, полярного моря, ледниковых языков и ледяных шапок: общий для фичи блоков, карты и cld_far
public final class SeaLook {
    private SeaLook() {}

    public static final int SEA = Macro.SEA;
    public static final Simplex N = new Simplex(5151), CAP = new Simplex(5152);
    // до какой доли высоты склоны вулкана зелёные, по варианту
    static final double[] GREEN = new double[10];
    static { GREEN[0] = 0.3; GREEN[2] = 0.4; GREEN[3] = 0.45; GREEN[4] = 0.22; GREEN[6] = 0.85; }

    public static boolean green(SeaIsles.Hit hit, double x, double z) {
        return hit.t < GREEN[hit.isle.var] + 0.12 * N.noise(x / 40.0, z / 40.0);
    }

    // снег на вершине стратовулкана
    public static boolean strataSnow(double top, double x, double z) { return top > SEA + 95 + 4 * N.noise(x / 20.0, z / 20.0); }

    // лавовые потоки действующего вулкана: 4 русла от кратера к морю
    public static boolean onFlow(SeaIsles.Hit hit, double x, double z) {
        SeaIsles.Isle is = hit.isle;
        if (is.kind != SeaIsles.VOLCANO || is.var != 5) return false;
        SeaIsles.Cone cn = is.cones[0];
        double dx = x - cn.x, dz = z - cn.z, d = Math.hypot(dx, dz);
        if (d < cn.cr) return false;
        double a = Math.atan2(dz, dx);
        for (int k = 0; k < 4; k++) {
            double ak = is.angle + k * 1.57 + 0.3 * Math.sin(d / 26 + k);
            double da = Math.atan2(Math.sin(a - ak), Math.cos(a - ak));
            if (Math.abs(da) * d < 1.2 + d * 0.01) return true;
        }
        return false;
    }

    // ледяная шапка на холодной горе (гибрид с нашими горами): выше снеговой линии, примерно на половине таких гор
    public static boolean cap(Terrain t, Terrain.Column c, double x, double z, double top) {
        if (c.waterKind != Terrain.WATER_NONE || c.temp > -0.35 || c.sea.isle != null) return false;
        double sl = t.snowLine(x, z, c.temp);
        if (top < sl + 15 + 10 * N.noise(x / 50.0, z / 50.0)) return false;
        return CAP.noise(x / 700.0, z / 700.0) >= -0.2;
    }

    // цвет 0xRRGGBB видимой поверхности особого места или -1. Поправляет c.height под видимый верх (лава, лёд, айсберг)
    // и снимает воду там, где море закрыто льдиной
    // деревья на дальнем рельефе там, где цвет заменён: дно провала без озера, столбы и каньоны
    public static boolean landTrees(Terrain.Column c) {
        Lands.Hit lh = c.land;
        return lh.pit != null ? lh.lake == Integer.MIN_VALUE : lh.kind != Lands.NONE;
    }

    public static int apply(Terrain t, Terrain.Column c, double x, double z, Polar.Ice ice) {
        SeaIsles.Hit hit = c.sea;
        if (hit.isle != null && c.height > SEA - 2) {
            int var = hit.isle.var;
            if (hit.isle.kind == SeaIsles.ICE) {
                double fl = SeaIsles.craterFluid(hit);
                if (!Double.isNaN(fl) && c.height < fl) { c.height = fl; return hit.d > hit.cone.cr * 0.72 ? 0xEEF4F8 : 0x3F76E4; }
                return N.noise(x / 9.0, z / 9.0) > 0 ? 0x74A7F5 : 0x8DB4F0;
            }
            double fl = SeaIsles.craterFluid(hit);
            if (!Double.isNaN(fl) && c.height < fl) {
                c.height = fl;
                return var == 6 ? 0x3F76E4 : var == 7 ? 0x8F3C14 : 0xFF8A1A;
            }
            if (c.height <= SEA + 2) return var == 4 || var == 8 ? 0x2E2B2E : var == 7 ? 0x857D78 : 0xDBCFA3;
            if (hit.crater) return var == 6 ? 0x4E8A2E : 0x2C2629;
            if (onFlow(hit, x, z)) return 0xFF7A10;
            if (green(hit, x, z)) return 0x4E8A2E;
            if (var == 7) return 0x707068;
            if (var == 8) return strataSnow(c.height, x, z) ? 0xF2F6F8 : 0x3C3B40;
            return 0x8A5340;
        }
        if (!Double.isNaN(c.iceTop)) {
            c.height = c.iceTop;
            return 0xE6EEF6;
        }
        if (c.polarVar >= 0 && c.waterKind == Terrain.WATER_OCEAN && !c.islet) {
            t.polar.ice(x, z, c.polarVar, c.temp, ice);
            if (!Double.isNaN(ice.berg)) {
                c.height = Math.floor(ice.berg);
                c.waterKind = Terrain.WATER_NONE;
                return c.polarVar == 4 ? 0xEEF4F8 : 0x74A7F5;
            }
            if (ice.surface != Polar.WATER) {
                c.height = SEA + ice.ridge + (ice.surface == Polar.FLOE_SNOW ? 1 + ice.drift : 0) - 1;
                c.waterKind = Terrain.WATER_NONE;
                return ice.surface == Polar.FLOE_SNOW ? 0xEEF3F8 : ice.ridge > 0 ? 0x86ACEE : 0x9DBDF0;
            }
            return -1;
        }
        if (c.temp < -0.35 && c.height > 200 && cap(t, c, x, z, c.height)) return 0x86ACEE;
        // провальный лес: бирюзовое озеро и тёмная зелень на дне, сакура на столбах, светлый верх каньонов
        Lands.Hit lh = c.land;
        if (lh.pit != null && lh.pd < 1) {
            if (lh.lake != Integer.MIN_VALUE && c.height < lh.lake) { c.height = lh.lake; return 0x3FC7C0; }
            return lh.pit.var == 7 ? 0x55803A : 0x2F6A22;
        }
        if (c.waterKind != Terrain.WATER_NONE) return -1;
        if (lh.kind == Lands.PILLAR && lh.var == 7 && lh.onPillar) return 0xE6A9C9;
        if (lh.kind == Lands.CANYON && lh.var == 8 && c.height > SEA + 55 + 8 * N.noise(x / 200.0, z / 200.0)) return N.noise(x / 6.0, z / 6.0) > 0 ? 0xE6DCC8 : 0xD8C9A6;
        if (lh.kind == Lands.CANYON && lh.var == 7 && c.slope < 0.6) return 0x5E9A35;
        return -1;
    }
}
