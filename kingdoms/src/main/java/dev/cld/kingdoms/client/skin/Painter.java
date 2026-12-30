package dev.cld.kingdoms.client.skin;

import java.util.Random;

// Рисует скин жителя из слоёв: кожа, лицо, волосы, одежда, детали. Лист 128x64, слева обычный скин игрока со вторым слоем.
// Без классов Minecraft: лист превью можно собрать и вне игры (tools/SkinSheet).
public final class Painter {
    public static final int W = 128, H = 64;
    public static final int LEATHER = 0x68462A, DARK = 0x342820, IRON = 0x969AA0, GOLD = 0xE8BE40, FUR = 0x967654, LINEN = 0xE2DCCC, GREY = 0xBCBCB8;
    static final int[][] SKIN = {
            {0xF0CEB4, 0xE8C0A2, 0xF6D6C0, 0xE0B496},
            {0xECC4A4, 0xDAAC88, 0xC69670, 0xAA7A56, 0xF0D0B4},
            {0xC49264, 0xAA764C, 0x8E603C, 0x704A2E}};
    static final int[][] HAIR = {
            {0xE2C476, 0xC45C24, 0xD69646, 0xECDCA0, 0x966438},
            {0x603E22, 0x34261C, 0x966838, 0xCEAA64, 0x7C3C1E},
            {0x1E1816, 0x30221A, 0x422C1E}};

    public final int[] px = new int[W * H];
    private final Random r;
    private final int aw;

    public Painter(long seed, boolean slim) {
        r = new Random(seed);
        aw = slim ? 3 : 4;
    }

    public static int shade(int c, double k) {
        int R = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * k)), G = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * k)), B = (int) Math.max(0, Math.min(255, (c & 255) * k));
        return R << 16 | G << 8 | B;
    }

    public static int mix(int a, int b, double t) {
        int R = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), G = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), B = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return R << 16 | G << 8 | B;
    }

    public void dot(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < W && y < H) px[y * W + x] = 0xFF000000 | c;
    }

    public void clear(int x, int y, int w, int h) {
        for (int j = y; j < y + h; j++) for (int i = x; i < x + w; i++) if (i >= 0 && j >= 0 && i < W && j < H) px[j * W + i] = 0;
    }

    // прямоугольник с лёгким шумом, как на ванильных скинах
    public void fill(int x, int y, int w, int h, int c, double noise) {
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) dot(x + i, y + j, shade(c, 1 + (r.nextDouble() * 2 - 1) * noise));
    }

    public void fill(int x, int y, int w, int h, int c) { fill(x, y, w, h, c, 0.06); }

    // грани коробки по раскладке Minecraft: 0 верх, 1 низ, 2 правая, 3 перед, 4 левая, 5 зад; в ответе x, y, w, h
    public static int[] face(int u, int v, int w, int h, int d, int side) {
        return switch (side) {
            case 0 -> new int[]{u + d, v, w, d};
            case 1 -> new int[]{u + d + w, v, w, d};
            case 2 -> new int[]{u, v + d, d, h};
            case 3 -> new int[]{u + d, v + d, w, h};
            case 4 -> new int[]{u + d + w, v + d, d, h};
            default -> new int[]{u + d + w + d, v + d, w, h};
        };
    }

    public static final int HEAD = 0, BODY = 1, RARM = 2, LARM = 3, RLEG = 4, LLEG = 5;
    public static final int TOP = 0, BOTTOM = 1, RIGHT = 2, FRONT = 3, LEFT = 4, BACK = 5;
    private static final int[] SIDES = {FRONT, BACK, LEFT, RIGHT};

    int[] part(int part, boolean layer, int side) {
        int[][] base = {{0, 0, 8, 8, 8}, {16, 16, 8, 12, 4}, {40, 16, aw, 12, 4}, {32, 48, aw, 12, 4}, {0, 16, 4, 12, 4}, {16, 48, 4, 12, 4}};
        int[][] over = {{32, 0, 8, 8, 8}, {16, 32, 8, 12, 4}, {40, 32, aw, 12, 4}, {48, 48, aw, 12, 4}, {0, 32, 4, 12, 4}, {0, 48, 4, 12, 4}};
        int[] b = (layer ? over : base)[part];
        return face(b[0], b[1], b[2], b[3], b[4], side);
    }

    // полоса по сторонам части, строки y0..y1 включительно
    void band(int part, int y0, int y1, int c, boolean layer, double noise, int... sides) {
        for (int s : sides.length == 0 ? SIDES : sides) {
            int[] f = part(part, layer, s);
            fill(f[0], f[1] + y0, f[2], y1 - y0 + 1, c, noise);
        }
    }

    void band(int part, int y0, int y1, int c) { band(part, y0, y1, c, false, 0.06); }

    void cap(int part, int c, boolean layer, int... which) {
        for (int s : which.length == 0 ? new int[]{TOP} : which) {
            int[] f = part(part, layer, s);
            fill(f[0], f[1], f[2], f[3], c);
        }
    }

    void at(int part, int side, int i, int j, int c, boolean layer) {
        int[] f = part(part, layer, side);
        if (i >= 0 && j >= 0 && i < f[2] && j < f[3]) dot(f[0] + i, f[1] + j, c);
    }

    void at(int part, int side, int i, int j, int c) { at(part, side, i, j, c, false); }

    void body(int skin) {
        for (int n = 0; n < 6; n++) {
            band(n, 0, n == HEAD ? 7 : 11, skin);
            cap(n, skin, false, TOP, BOTTOM);
        }
    }

    void face(Look k) {
        int dark = shade(k.skin, 0.82);
        for (int i : new int[]{1, 2, 5, 6}) at(HEAD, FRONT, i, 3, shade(k.hair, 0.7));
        at(HEAD, FRONT, 1, 4, 0xF4F4F4);
        at(HEAD, FRONT, 6, 4, 0xF4F4F4);
        at(HEAD, FRONT, 2, 4, k.eye);
        at(HEAD, FRONT, 5, 4, k.eye);
        at(HEAD, FRONT, 3, 5, dark);
        at(HEAD, FRONT, 4, 5, dark);
        int mouth = k.lips != 0 ? k.lips : shade(k.skin, 0.7);
        at(HEAD, FRONT, 3, 6, mouth);
        at(HEAD, FRONT, 4, 6, mouth);
        if (k.female) {
            // ресницы, тени и румянец вместо другой формы головы
            int sh = k.shadow != 0 ? k.shadow : shade(k.hair, 0.5);
            at(HEAD, FRONT, 1, 3, sh);
            at(HEAD, FRONT, 6, 3, sh);
            int lid = k.shadow != 0 ? k.shadow : shade(k.skin, 0.9);
            at(HEAD, FRONT, 2, 3, lid);
            at(HEAD, FRONT, 5, 3, lid);
            at(HEAD, FRONT, 1, 5, mix(k.skin, 0xE67878, 0.35));
            at(HEAD, FRONT, 6, 5, mix(k.skin, 0xE67878, 0.35));
        }
        if (k.old) {
            at(HEAD, FRONT, 2, 5, dark);
            at(HEAD, FRONT, 5, 5, dark);
            at(HEAD, FRONT, 3, 2, dark);
            at(HEAD, FRONT, 4, 2, dark);
        }
        if (k.soot) for (int n = 0; n < 7; n++) at(HEAD, FRONT, r.nextInt(8), 2 + r.nextInt(6), mix(k.skin, 0x282828, 0.45));
        if (k.scar) for (int j = 2; j <= 5; j++) at(HEAD, FRONT, j < 4 ? 5 : 6, j, mix(k.skin, 0xAA463C, 0.55));
    }

    // причёски: 0 коротко, 1 ёжик, 2 длинные, 3 каре, 4 косы, 5 пучок, 6 лысина с венчиком
    void hair(int c, int style) {
        if (style == 6) {
            band(HEAD, 2, 4, c, false, 0.06, LEFT, RIGHT, BACK);
            return;
        }
        cap(HEAD, c, false);
        int rows = new int[]{2, 1, 7, 5, 7, 3}[style];
        band(HEAD, 0, rows, c, false, 0.06, BACK);
        for (int side : new int[]{LEFT, RIGHT}) {
            int[] f = part(HEAD, false, side);
            fill(f[0], f[1], f[2], Math.min(rows, 4) + 1, c);
            // длинные волосы закрывают заднюю половину боков
            if (rows > 4) fill(side == RIGHT ? f[0] : f[0] + 4, f[1] + 5, 4, rows - 4, c);
        }
        band(HEAD, 0, style == 1 ? 0 : 1, c, false, 0.06, FRONT);
        if (style == 2 || style == 3 || style == 4) {
            for (int j = 2; j <= Math.min(rows, 6); j++) {
                at(HEAD, FRONT, 0, j, c);
                at(HEAD, FRONT, 7, j, c);
            }
        }
        if (style == 4) {
            // коса по спине на втором слое
            for (int j = 0; j < 8; j++) {
                int q = shade(c, j % 2 == 1 ? 0.85 : 1.05);
                at(BODY, BACK, 3, j, q, true);
                at(BODY, BACK, 4, j, q, true);
            }
            at(BODY, BACK, 3, 8, 0x962828, true);
            at(BODY, BACK, 4, 8, 0x962828, true);
        }
        if (style == 5) band(HEAD, 1, 3, shade(c, 0.9), true, 0.06, BACK);
    }

    // бороды: 0 нет, 1 щетина, 2 усы, 3 борода, 4 борода с косой
    void beard(int c, int skin, int style) {
        if (style == 0) return;
        if (style == 1) {
            for (int i = 1; i < 7; i++) at(HEAD, FRONT, i, 7, mix(c, skin, 0.5));
            return;
        }
        if (style == 2) {
            for (int i : new int[]{2, 5}) {
                at(HEAD, FRONT, i, 5, c);
                at(HEAD, FRONT, i, 6, c);
            }
            return;
        }
        for (int i = 0; i < 8; i++) at(HEAD, FRONT, i, 7, c);
        for (int i : new int[]{0, 1, 2, 5, 6, 7}) at(HEAD, FRONT, i, 6, c);
        at(HEAD, FRONT, 0, 5, c);
        at(HEAD, FRONT, 7, 5, c);
        for (int side : new int[]{LEFT, RIGHT}) {
            int[] f = part(HEAD, false, side);
            fill(f[0] + (side == LEFT ? 0 : 5), f[1] + 5, 3, 3, c);
        }
        if (style == 4) {
            for (int j = 0; j < 4; j++) {
                int q = shade(c, j % 2 == 1 ? 0.85 : 1.05);
                at(BODY, FRONT, 3, j, q, true);
                at(BODY, FRONT, 4, j, q, true);
            }
            at(BODY, FRONT, 3, 4, IRON, true);
            at(BODY, FRONT, 4, 4, IRON, true);
        }
    }

    void tunic(Look k) {
        int c = k.cloth;
        band(BODY, 0, 11, c);
        cap(BODY, c, false);
        for (int n : new int[]{RARM, LARM}) {
            band(n, 0, k.sleeve, c);
            cap(n, c, false);
            band(n, k.sleeve, k.sleeve, shade(c, 0.8));
        }
        if (k.neck) {
            at(BODY, FRONT, 3, 0, k.skin);
            at(BODY, FRONT, 4, 0, k.skin);
            at(BODY, FRONT, 3, 1, k.skin);
        }
        if (k.trim != 0) band(BODY, 11, 11, k.trim);
        if (k.belt != 0) {
            band(BODY, 8, 8, k.belt);
            at(BODY, FRONT, 3, 8, k.trim == GOLD ? GOLD : IRON);
        }
        // тень под руками, чтобы фигура читалась издалека
        for (int j = 2; j < 11; j++) {
            if (j == 8 && k.belt != 0) continue;
            at(BODY, FRONT, 0, j, shade(c, 0.88));
            at(BODY, FRONT, 7, j, shade(c, 0.88));
        }
    }

    void trousers(int c, int boots, int cuff) {
        for (int n : new int[]{RLEG, LLEG}) {
            band(n, 0, 8, c);
            band(n, 9, 11, boots);
            cap(n, boots, false, BOTTOM);
            if (cuff != 0) band(n, 8, 8, cuff, false, 0.12);
        }
    }

    // юбка рисуется на ногах: коробки платья у женской модели в наших скинах прозрачные
    void skirt(int c, int hem, int shoes) {
        for (int n : new int[]{RLEG, LLEG}) {
            band(n, 0, 9, c);
            band(n, 10, 11, shoes);
            cap(n, shoes, false, BOTTOM);
            if (hem != 0) band(n, 9, 9, hem);
        }
        for (int j = 0; j < 10; j += 3) {
            at(RLEG, FRONT, 3, j, shade(c, 0.85));
            at(LLEG, FRONT, 0, j + 1, shade(c, 0.85));
        }
    }

    void apron(int c, int legs) {
        for (int j = 3; j < 12; j++) for (int i = 1; i < 7; i++) at(BODY, FRONT, i, j, shade(c, 1 + (r.nextDouble() - 0.5) * 0.1));
        for (int j = 0; j < 3; j++) {
            at(BODY, FRONT, 1, j, shade(c, 0.9));
            at(BODY, FRONT, 6, j, shade(c, 0.9));
        }
        for (int n : new int[]{RLEG, LLEG}) for (int j = 0; j < legs; j++) for (int i = 0; i < 4; i++) at(n, FRONT, i, j, shade(c, 1 + (r.nextDouble() - 0.5) * 0.1));
    }

    void furCollar(int c) {
        band(BODY, 0, 1, c, true, 0.16);
        cap(BODY, c, true);
        for (int n : new int[]{RARM, LARM}) {
            band(n, 0, 1, c, true, 0.16);
            cap(n, c, true);
        }
    }

    void cloak(int c, int clasp) {
        band(BODY, 0, 11, c, true, 0.06, BACK);
        band(BODY, 0, 11, shade(c, 0.9), true, 0.06, LEFT, RIGHT);
        for (int j = 0; j < 4; j++) {
            at(BODY, FRONT, 0, j, c, true);
            at(BODY, FRONT, 7, j, c, true);
        }
        at(BODY, FRONT, 1, 1, clasp, true);
    }

    // накидка стражи в цветах герба поверх кольчуги
    void tabard(int a, int b, boolean cross) {
        for (int j = 0; j < 12; j++) {
            for (int i = 1; i < 7; i++) {
                at(BODY, FRONT, i, j, i < 4 ? a : b);
                at(BODY, BACK, i, j, i < 4 ? a : b);
            }
        }
        band(BODY, 8, 8, LEATHER);
        if (cross) {
            for (int j = 2; j < 7; j++) {
                at(BODY, FRONT, 3, j, 0xECECE6);
                at(BODY, FRONT, 4, j, 0xECECE6);
            }
            for (int i = 2; i < 6; i++) at(BODY, FRONT, i, 3, 0xECECE6);
        } else {
            for (int[] q : new int[][]{{3, 2}, {4, 2}, {2, 3}, {5, 3}, {2, 4}, {5, 4}, {3, 5}, {4, 5}}) at(BODY, FRONT, q[0], q[1], GOLD);
        }
    }

    void patches(int c, int n) {
        for (int q = 0; q < n; q++) {
            int part = new int[]{BODY, RLEG, LLEG}[r.nextInt(3)];
            int i = r.nextInt(3), j = 2 + r.nextInt(5);
            int col = shade(c, r.nextBoolean() ? 0.75 : 1.2);
            for (int di = 0; di < 2; di++) for (int dj = 0; dj < 2; dj++) at(part, FRONT, i + di, j + dj, col);
        }
    }

    void mail() {
        for (int n : new int[]{RARM, LARM}) {
            band(n, 0, 9, IRON, false, 0.14);
            cap(n, IRON, false);
        }
        band(BODY, 0, 11, IRON, false, 0.14);
    }

    // повязки раненого: на лбу с пятном крови и на левой руке
    void bandage() {
        band(HEAD, 1, 2, LINEN, true, 0.06);
        at(HEAD, FRONT, 5, 1, 0xA02828, true);
        at(HEAD, FRONT, 5, 2, 0xB43C3C, true);
        band(LARM, 3, 5, LINEN);
        at(LARM, FRONT, 1, 4, 0xA02828);
    }

    void strap(int c) {
        for (int j = 0; j < 8; j++) {
            at(BODY, FRONT, j, j, c);
            at(BODY, BACK, 7 - j, j, c);
        }
        for (int i = 5; i < 8; i++) for (int j = 9; j < 11; j++) at(BODY, FRONT, i, j, shade(c, 1.2), true);
    }

    void stripes(int a, int b) {
        for (int j = 0; j < 12; j++) {
            band(BODY, j, j, j % 2 == 1 ? a : b);
            if (j < 8) for (int n : new int[]{RARM, LARM}) band(n, j, j, j % 2 == 1 ? a : b);
        }
    }

    private void coif(int c) {
        cap(HEAD, c, true);
        band(HEAD, 0, 7, c, true, 0.06, BACK);
        band(HEAD, 0, 6, c, true, 0.06, LEFT, RIGHT);
        band(HEAD, 0, 0, c, true, 0.06, FRONT);
        for (int j = 1; j < 7; j++) {
            at(HEAD, FRONT, 0, j, c, true);
            at(HEAD, FRONT, 7, j, c, true);
        }
    }

    // головные уборы на втором слое головы
    void headwear(String kind, int c, int c2) {
        switch (kind) {
            case "fur_hat" -> {
                cap(HEAD, c, true);
                band(HEAD, 0, 2, c, true, 0.18);
            }
            case "straw" -> {
                cap(HEAD, c, true);
                band(HEAD, 0, 1, c, true, 0.12);
                band(HEAD, 2, 2, shade(c, 0.8), true, 0.06);
            }
            case "coif" -> coif(c);
            case "scarf" -> {
                coif(c);
                band(HEAD, 1, 1, c2 != 0 ? c2 : shade(c, 0.8), true, 0.06);
                band(HEAD, 7, 7, c, true, 0.06, FRONT);
            }
            case "turban" -> {
                cap(HEAD, c, true);
                band(HEAD, 0, 2, c, true, 0.06);
                for (int i = 0; i < 8; i += 2) {
                    at(HEAD, FRONT, i, 1, shade(c, 0.82), true);
                    at(HEAD, BACK, i, 1, shade(c, 0.82), true);
                }
                at(HEAD, FRONT, 4, 1, c2 != 0 ? c2 : GOLD, true);
                band(HEAD, 3, 7, c, true, 0.06, BACK);
            }
            case "keffiyeh" -> {
                coif(c);
                band(HEAD, 1, 1, c2 != 0 ? c2 : DARK, true, 0.06);
            }
            case "helmet" -> {
                cap(HEAD, c, true);
                band(HEAD, 0, 3, c, true, 0.06);
                band(HEAD, 3, 3, shade(c, 0.75), true, 0.06);
                at(HEAD, FRONT, 3, 4, c, true);
                at(HEAD, FRONT, 3, 5, c, true);
                band(HEAD, 4, 7, shade(c, 0.9), true, 0.06, BACK);
            }
            case "hood" -> {
                coif(c);
                band(HEAD, 0, 1, c, true, 0.06, FRONT);
            }
            case "mask" -> band(HEAD, 5, 7, c, true, 0.06, FRONT, LEFT, RIGHT);
            case "crown" -> {
                band(HEAD, 0, 1, c, true, 0.06);
                int[] f = part(HEAD, true, FRONT);
                for (int i : new int[]{0, 2, 5, 7}) px[f[1] * W + f[0] + i] = 0;
                at(HEAD, FRONT, 3, 1, c2 != 0 ? c2 : 0xBE2832, true);
                at(HEAD, FRONT, 4, 1, c2 != 0 ? c2 : 0xBE2832, true);
            }
            case "circlet" -> {
                band(HEAD, 1, 1, c, true, 0.06);
                at(HEAD, FRONT, 3, 1, c2 != 0 ? c2 : 0x3C78C8, true);
                at(HEAD, FRONT, 4, 1, c2 != 0 ? c2 : 0x3C78C8, true);
            }
            default -> { }
        }
    }

    // весь скин по описанию
    public static Painter paint(Look k, long seed) {
        Painter s = new Painter(seed, k.female);
        s.body(k.skin);
        s.face(k);
        s.hair(k.hair, k.hairstyle);
        if (!k.female) s.beard(shade(k.hair, 0.92), k.skin, k.beard);
        if (k.mail) s.mail();
        else if (k.stripes != 0) s.stripes(k.cloth, k.stripes);
        else s.tunic(k);
        if (k.female && !k.pants) s.skirt(k.legs, k.hem, k.boots);
        else s.trousers(k.legs, k.boots, k.cuff);
        if (k.tabA != 0) s.tabard(k.tabA, k.tabB, k.cross);
        if (k.apron != 0) s.apron(k.apron, 4);
        if (k.patches) s.patches(k.cloth, 3);
        if (k.strap) s.strap(LEATHER);
        if (k.fur != 0) s.furCollar(k.fur);
        if (k.cloak != 0) s.cloak(k.cloak, k.trim == GOLD ? GOLD : IRON);
        if (k.bandage) s.bandage();
        if (k.hat != null) s.headwear(k.hat, k.hatC, k.hatC2);
        if (k.hat2 != null) s.headwear(k.hat2, k.hat2C, k.hat2C2);
        return s;
    }
}
