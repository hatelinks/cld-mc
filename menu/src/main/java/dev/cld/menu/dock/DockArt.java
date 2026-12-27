package dev.cld.menu.dock;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

// Картинки для иконки в Dock без AWT: тёмная плашка, уроборос как на экране загрузки, буквы TC.
// Копия этого файла лежит в earlywindow (пакет dev.cld.earlywindow), менять обе.
public final class DockArt {
    // те же цвета, что у экрана загрузки и логотипа меню
    static final int BG_TOP = 0x1D1D1D, BG_BOTTOM = 0x0E0E0E, RIM = 0x173D26;
    static final int EMERALD = 0x3FBF6A;
    static final int[] DEPTH = {0x173D26, 0x1C4A2E, 0x215736, 0x27653F};
    static final int OUTLINE = 0x0B0F0C, FACE = 0xECE7DA;

    private DockArt() {}

    // Плашка как у иконок macOS: скруглённый квадрат 824 из 1024, вокруг прозрачно.
    public static int[] plate(int n) {
        int[] px = new int[n * n];
        float k = n / 1024f;
        float lo = 100 * k, hi = 924 * k, rad = 185 * k, rim = Math.max(1f, 10 * k);
        for (int y = 0; y < n; y++) {
            float t = (y - lo) / (hi - lo);
            int bg = mix(BG_TOP, BG_BOTTOM, Math.max(0, Math.min(1, t)));
            for (int x = 0; x < n; x++) {
                float d = roundRect(x + 0.5f, y + 0.5f, lo, hi, rad);
                float cover = Math.max(0, Math.min(1, 0.5f - d));
                if (cover <= 0) continue;
                // тонкий тёмно-зелёный ободок по краю плашки
                float inner = Math.max(0, Math.min(1, -d - rim + 0.5f));
                int c = mix(RIM, bg, inner);
                px[y * n + x] = argb(c, cover);
            }
        }
        return px;
    }

    private static float roundRect(float x, float y, float lo, float hi, float r) {
        float cx = (lo + hi) / 2, h = (hi - lo) / 2 - r;
        float dx = Math.abs(x - cx) - h, dy = Math.abs(y - cx) - h;
        float ox = Math.max(dx, 0), oy = Math.max(dy, 0);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(dx, dy), 0) - r;
    }

    // Кадр вращающегося уробороса, rot в радианах. Сетка та же, что в CldWindow.ouroboros.
    public static int[] ouroboros(int n, double rot) {
        int[] px = plate(n);
        float r = 32, w = 10;
        double len = Math.PI * 1.82;
        double ha = rot + len + 0.16;
        float hx = (float) Math.cos(ha) * r, hy = (float) Math.sin(ha) * r;
        float tx = (float) -Math.sin(ha), ty = (float) Math.cos(ha);
        float nx = (float) Math.cos(ha), ny = (float) Math.sin(ha);
        float hl = w * 1.15f, hw = w * 0.85f;
        int half = (int) Math.ceil((r + w * 1.6f) / 2) + 1;
        int size = half * 2 + 1;
        boolean[] in = new boolean[size * size];
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++)
                in[j * size + i] = inside((i - half) * 2, (j - half) * 2, r, w, rot, len, hx, hy, tx, ty, nx, ny, hl, hw);
        // клетка в целых пикселях, змея около 68% ширины иконки
        int cell = Math.max(1, Math.round(n * 0.68f / size));
        int ox = n / 2 - half * cell - cell / 2, oy = n / 2 - half * cell - cell / 2;
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                if (!in[j * size + i]) continue;
                boolean edge = i == 0 || j == 0 || i == size - 1 || j == size - 1
                        || !in[j * size + i - 1] || !in[j * size + i + 1] || !in[(j - 1) * size + i] || !in[(j + 1) * size + i];
                // контур яркий, внутри тело тусклое, чтобы змею было видно в маленьком Dock
                int c = edge ? EMERALD : mix(EMERALD, BG_BOTTOM, 0.55f);
                fill(px, n, ox + i * cell, oy + j * cell, cell, cell, c);
            }
        }
        float ex = hx + tx * hl * 0.2f + nx * hw * 0.3f, ey = hy + ty * hl * 0.2f + ny * hw * 0.3f;
        int ei = Math.round(ex / 2) + half, ej = Math.round(ey / 2) + half;
        fill(px, n, ox + ei * cell, oy + ej * cell, cell, cell, EMERALD);
        return px;
    }

    static boolean inside(float x, float y, float r, float w, double rot, double len,
                          float hx, float hy, float tx, float ty, float nx, float ny, float hl, float hw) {
        float dx = x - hx, dy = y - hy;
        float u = dx * tx + dy * ty, v = dx * nx + dy * ny;
        if ((u * u) / (hl * hl) + (v * v) / (hw * hw) <= 1f) return true;
        double a = Math.atan2(y, x) - rot;
        a = ((a % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2);
        if (a > len) return false;
        double f = a / len;
        double ww = w * (0.3 + 0.7 * f);
        double d = Math.sqrt(x * x + y * y);
        return Math.abs(d - r) <= ww / 2;
    }

    // Жирные буквы TC в пиксельной сетке: светлое лицо, изумрудные бока вниз вправо, тёмная обводка.
    private static final String[] T = {"######", "######", "..##..", "..##..", "..##..", "..##..", "..##..", "..##.."};
    private static final String[] C = {".#####", "######", "##....", "##....", "##....", "##....", "######", ".#####"};

    public static int[] logo(int n) {
        int[] px = plate(n);
        int gw = 13, gh = 8;
        boolean[] g = new boolean[gw * gh];
        for (int y = 0; y < gh; y++)
            for (int x = 0; x < 6; x++) {
                g[y * gw + x] = T[y].charAt(x) == '#';
                g[y * gw + 7 + x] = C[y].charAt(x) == '#';
            }
        float cell = n * 0.044f;
        float depth = cell * 0.9f, line = Math.max(1f, cell * 0.16f);
        float w = gw * cell, h = gh * cell;
        float x0 = (n - w - depth) / 2f, y0 = (n - h - depth) / 2f - n * 0.03f;
        int steps = Math.max(8, Math.round(depth));
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if ((px[y * n + x] >>> 24) == 0) continue;
                float fx = x + 0.5f - x0, fy = y + 0.5f - y0;
                int c = -1;
                if (hit(g, gw, gh, fx, fy, cell)) c = FACE;
                else if (near(g, gw, gh, fx, fy, cell, line)) c = OUTLINE;
                else {
                    // бока: ближний к лицу слой светлее, дальний темнее, четыре полосы как у логотипа меню
                    for (int i = 1; i <= steps && c < 0; i++) {
                        float s = depth * i / steps;
                        if (hit(g, gw, gh, fx - s, fy - s, cell)) c = DEPTH[Math.min(3, 3 - (i - 1) * 4 / steps)];
                    }
                    if (c < 0 && near(g, gw, gh, fx - depth, fy - depth, cell, line)) c = OUTLINE;
                }
                if (c >= 0) px[y * n + x] = 0xFF000000 | c;
            }
        }
        // полоска изумруда под буквами, как полоски на экране загрузки
        int bw = Math.round(w * 0.56f), bh = Math.max(1, Math.round(cell * 0.5f));
        int bx = Math.round(x0 + (w + depth - bw) / 2f), by = Math.round(y0 + h + depth + cell * 1.1f);
        fill(px, n, bx, by, bw, bh, EMERALD);
        return px;
    }

    private static boolean hit(boolean[] g, int gw, int gh, float fx, float fy, float cell) {
        if (fx < 0 || fy < 0) return false;
        int i = (int) (fx / cell), j = (int) (fy / cell);
        return i < gw && j < gh && g[j * gw + i];
    }

    private static boolean near(boolean[] g, int gw, int gh, float fx, float fy, float cell, float r) {
        return hit(g, gw, gh, fx - r, fy, cell) || hit(g, gw, gh, fx + r, fy, cell)
                || hit(g, gw, gh, fx, fy - r, cell) || hit(g, gw, gh, fx, fy + r, cell)
                || hit(g, gw, gh, fx - r, fy - r, cell) || hit(g, gw, gh, fx + r, fy + r, cell)
                || hit(g, gw, gh, fx - r, fy + r, cell) || hit(g, gw, gh, fx + r, fy - r, cell);
    }

    private static void fill(int[] px, int n, int x, int y, int w, int h, int rgb) {
        for (int j = Math.max(0, y); j < Math.min(n, y + h); j++)
            for (int i = Math.max(0, x); i < Math.min(n, x + w); i++)
                px[j * n + i] = 0xFF000000 | rgb;
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int argb(int rgb, float a) {
        return (Math.round(a * 255) << 24) | rgb;
    }

    // PNG без сжатия картинок AWT: строки RGBA через Deflater.
    public static byte[] png(int[] px, int n) {
        byte[] raw = new byte[n * (n * 4 + 1)];
        int p = 0;
        for (int y = 0; y < n; y++) {
            raw[p++] = 0;
            for (int x = 0; x < n; x++) {
                int c = px[y * n + x];
                raw[p++] = (byte) (c >> 16);
                raw[p++] = (byte) (c >> 8);
                raw[p++] = (byte) c;
                raw[p++] = (byte) (c >>> 24);
            }
        }
        Deflater def = new Deflater(6);
        def.setInput(raw);
        def.finish();
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        while (!def.finished()) z.write(buf, 0, def.deflate(buf));
        def.end();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10});
        chunk(out, "IHDR", ByteBuffer.allocate(13).putInt(n).putInt(n).put((byte) 8).put((byte) 6).put((byte) 0).put((byte) 0).put((byte) 0).array());
        chunk(out, "IDAT", z.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] t = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(t);
        out.writeBytes(data);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
