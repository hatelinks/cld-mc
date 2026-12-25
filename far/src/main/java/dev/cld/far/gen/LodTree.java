package dev.cld.far.gen;

// Выбор тайлов дальнего рельефа: дерево квадрантов вокруг камеры, чем ближе, тем мельче.
// Тайл делится на 4, пока до него ближе split x его размер. Пока не готовы все 4 потомка, рисуется сам тайл,
// поэтому дыр не бывает: сначала считаются грубые уровни, потом мельче.
public final class LodTree {
    public interface Sink {
        boolean ready(long key);
        void draw(long key, int level, int tx, int tz);
        void want(long key, int level, int tx, int tz, double priority);
    }

    private LodTree() {}

    public static long key(int level, int tx, int tz) {
        return ((long) level << 58) | ((tx & 0x1FFFFFFFL) << 29) | (tz & 0x1FFFFFFFL);
    }

    public static int level(long key) { return (int) (key >>> 58); }
    public static int tx(long key) { return (int) (key << 6 >> 35); }
    public static int tz(long key) { return (int) (key << 35 >> 35); }

    // Верхний уровень: самый крупный тайл не меньше половины дальности.
    public static int maxLevel(double tile0, double dist) {
        int l = 0;
        while (tile0 * (1L << l) * 2 < dist && l < 20) l++;
        return l;
    }

    final static class Q {
        final double cx, cz, dist, clip, split, tile0, dy, base;
        final int maxLevel;
        final Sink sink;
        Q(double cx, double cy, double cz, double dist, double clip, double split, double tile0, double base, Sink sink) {
            this.base = base;
            // высоко над землёй мелкая сетка не нужна: деление считается по расстоянию с учётом высоты
            this.dy = Math.max(0, cy - 320);
            this.cx = cx; this.cz = cz; this.dist = dist; this.clip = clip; this.split = split; this.tile0 = tile0; this.sink = sink;
            maxLevel = maxLevel(tile0, dist);
        }
        double size(int l) { return tile0 * (1L << l); }
        double near(int l, int tx, int tz) {
            double s = size(l), x0 = tx * s, z0 = tz * s;
            double dx = Math.max(0, Math.max(x0 - cx, cx - x0 - s)), dz = Math.max(0, Math.max(z0 - cz, cz - z0 - s));
            return Math.sqrt(dx * dx + dz * dz);
        }
        // Тайлы внутри прорисовки игры не пропускаются: там рисуется то, чего игра не нарисовала (чанк ещё не
        // загружен, скала выше прорисовки по высоте), остальное отрезает маска чанков в шейдере.
        boolean skip(int l, int tx, int tz, double d) { return d > dist; }

        // Тайл целиком внутри прорисовки игры.
        boolean inside(int l, int tx, int tz) {
            double s = size(l), x0 = tx * s, z0 = tz * s;
            double fx = Math.max(Math.abs(x0 - cx), Math.abs(x0 + s - cx)), fz = Math.max(Math.abs(z0 - cz), Math.abs(z0 + s - cz));
            return fx * fx + fz * fz < clip * clip;
        }
        // base 2: каждый уровень вдвое дальше прошлого (старые режимы). Другое значение у пост-режимов:
        // меньше 2, детальность падает быстрее, больше, медленнее
        boolean wantsSplit(int l, double d) {
            if (l <= 0) return false;
            double far = base == 2 ? split * size(l) : split * size(1) * Math.pow(base, l - 1);
            return Math.sqrt(d * d + dy * dy) < far;
        }

        boolean covered(int l, int tx, int tz) {
            double d = near(l, tx, tz);
            if (skip(l, tx, tz, d)) return true;
            // готовый тайл закрывает свой квадрат сам, даже если для него уже хочется мельче.
            // Раньше требовались все внуки, и при движении один новый мелкий тайл на миг возвращал весь
            // крупный родитель (мигание и смена качества)
            if (sink.ready(key(l, tx, tz))) return true;
            return wantsSplit(l, d) && covered(l - 1, tx * 2, tz * 2) && covered(l - 1, tx * 2 + 1, tz * 2)
                    && covered(l - 1, tx * 2, tz * 2 + 1) && covered(l - 1, tx * 2 + 1, tz * 2 + 1);
        }

        void visit(int l, int tx, int tz) {
            double d = near(l, tx, tz);
            if (skip(l, tx, tz, d)) return;
            boolean split = wantsSplit(l, d);
            if (split && covered(l - 1, tx * 2, tz * 2) && covered(l - 1, tx * 2 + 1, tz * 2)
                    && covered(l - 1, tx * 2, tz * 2 + 1) && covered(l - 1, tx * 2 + 1, tz * 2 + 1)) {
                for (int k = 0; k < 4; k++) visit(l - 1, tx * 2 + (k & 1), tz * 2 + (k >> 1));
                return;
            }
            long key = key(l, tx, tz);
            if (sink.ready(key)) sink.draw(key, l, tx, tz);
            else sink.want(key, l, tx, tz, priority(l, tx, tz, d));
            if (split) for (int k = 0; k < 4; k++) request(l - 1, tx * 2 + (k & 1), tz * 2 + (k >> 1));
        }

        void request(int l, int tx, int tz) {
            double d = near(l, tx, tz);
            if (skip(l, tx, tz, d)) return;
            long key = key(l, tx, tz);
            if (!sink.ready(key)) sink.want(key, l, tx, tz, priority(l, tx, tz, d));
            if (wantsSplit(l, d)) for (int k = 0; k < 4; k++) request(l - 1, tx * 2 + (k & 1), tz * 2 + (k >> 1));
        }

        // Сначала грубые уровни (быстро закрыть весь горизонт), внутри уровня сначала ближние.
        // Тайлы внутри прорисовки игры в самом конце: там почти всё рисуют чанки.
        double priority(int l, int tx, int tz, double d) { return (maxLevel - l) * 1e7 + d + (inside(l, tx, tz) ? 5e8 : 0); }
    }

    // tile0: сторона тайла нижнего уровня, блоков
    // clip: радиус, внутри которого рисует сама игра (тайлы целиком внутри считаются последними)
    // cy: высота камеры: высоко над землёй тайлы грубее
    public static void select(double cx, double cy, double cz, double dist, double clip, double split, double tile0, Sink sink) {
        select(cx, cy, cz, dist, clip, split, tile0, 2, sink);
    }

    // base: во сколько раз дальше работает каждый следующий уровень
    public static void select(double cx, double cy, double cz, double dist, double clip, double split, double tile0, double base, Sink sink) {
        Q q = new Q(cx, cy, cz, dist, clip, split, tile0, base, sink);
        double s = q.size(q.maxLevel);
        int ax = (int) Math.floor((cx - dist) / s), bx = (int) Math.floor((cx + dist) / s);
        int az = (int) Math.floor((cz - dist) / s), bz = (int) Math.floor((cz + dist) / s);
        for (int tz = az; tz <= bz; tz++)
            for (int tx = ax; tx <= bx; tx++) q.visit(q.maxLevel, tx, tz);
    }
}
