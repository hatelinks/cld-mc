// Лист скинов воинов вне игры: javac -d out src/main/java/dev/cld/kingdoms/client/skin/Look.java .../Painter.java tools/SkinSheet.java; java -cp out SkinSheet sheet.png
import dev.cld.kingdoms.client.skin.*;
import java.awt.image.BufferedImage;
public class SkinSheet {
    static int[] D = {0xE9ECEC, 0xF07613, 0xBD44B3, 0x3AAFD9, 0xF8C627, 0x70B919, 0xED8DAC, 0x3E4447, 0x8E8E86, 0x158991, 0x792AAC, 0x35399D, 0x724728, 0x546D1B, 0xA12722, 0x141519};
    static void blit(BufferedImage o, int[] px, int sx, int sy, int w, int h, int dx, int dy, int S) {
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = px[(sy + y) * Painter.W + sx + x];
            if ((c >>> 24) < 128) continue;
            for (int a = 0; a < S; a++) for (int b = 0; b < S; b++) o.setRGB(dx + x * S + a, dy + y * S + b, c | 0xFF000000);
        }
    }
    public static void main(String[] a) throws Exception {
        // служба, род, вид, наёмник, раненый, профессия
        Object[][] rows = {
            {0, 0, 0, false, false, "knight"}, {0, 1, 0, false, false, "archer"}, {0, 2, 0, false, false, "knight"}, {0, 3, 0, false, false, "healer"}, {0, 4, 0, false, false, "knight"}, {0, 0, 0, true, false, "knight"}, {0, 0, 0, false, true, "knight"},
            {1, 0, 0, false, false, "courier"}, {6, 0, 0, false, false, "fisherman"}, {11, 0, 0, false, false, "noble"}, {11, 0, 4, false, false, "courier"}, {3, 0, 0, false, false, "knight"}, {3, 2, 5, false, false, "knight"}, {8, 0, 0, false, false, "knight"},
            {10, 0, 0, false, false, "citizen"}, {10, 0, 10, false, false, "citizen"}, {9, 0, 0, false, false, "knight"}, {9, 0, 1, false, false, "knight"}, {9, 0, 2, false, false, "knight"}, {9, 0, 3, false, false, "knight"}, {9, 1, 0, false, false, "archer"},
            {12, 0, 0, false, false, "citizen"}, {12, 1, 0, false, false, "citizen"}, {12, 0, 1, false, false, "citizen"}, {13, 0, 0, false, false, "citizen"}, {12, 2, 0, false, false, "citizen"}, {12, 3, 0, false, false, "citizen"}, {13, 1, 0, false, false, "citizen"},
            {0, 0, 6, false, false, "knight"}, {0, 2, 6, false, false, "knight"}, {0, 0, 7, false, false, "knight"}, {0, 2, 7, false, false, "knight"}, {0, 0, 8, false, false, "knight"}, {0, 0, 9, false, false, "knight"}, {0, 2, 9, false, false, "knight"}};
        int S = 6, CW = 16 * S + 12, CH = 32 * S + 12;
        BufferedImage o = new BufferedImage(7 * CW, 3 * 5 * CH, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < o.getHeight(); y++) for (int x = 0; x < o.getWidth(); x++) o.setRGB(x, y, 0x9AB0C0);
        for (int nation = 0; nation < 3; nation++) for (int i = 0; i < rows.length; i++) {
            Object[] r = rows[i];
            int duty = (int) r[0], kind = (int) r[1], garb = (int) r[2];
            int ca = garb >= 6 && garb < 10 ? new int[]{4, 15, 10, 13}[garb - 6] : nation == 0 ? 3 : nation == 1 ? 14 : 1, cb = 0;
            long face = i % 8 + nation * 100L + 50;
            Look k = Look.of(nation, (String) r[5], false, duty == 10 || duty == 12 ? 0 : 2, false, face, D[ca], D[cb]);
            Look.soldier(k, nation, duty, kind, garb, (boolean) r[3], (boolean) r[4], D[ca], D[cb], face);
            int[] px = Painter.paint(k, i * 31 + nation).px;
            int dx = (i % 7) * CW + 6, dy = (nation * 5 + i / 7) * CH + 6;
            for (int layer = 0; layer < 2; layer++) {
                blit(o, px, layer == 0 ? 8 : 40, 8, 8, 8, dx + 4 * S, dy, S);
                blit(o, px, 20, layer == 0 ? 20 : 36, 8, 12, dx + 4 * S, dy + 8 * S, S);
                blit(o, px, 44, layer == 0 ? 20 : 36, 4, 12, dx, dy + 8 * S, S);
                blit(o, px, layer == 0 ? 36 : 52, 52, 4, 12, dx + 12 * S, dy + 8 * S, S);
                blit(o, px, 4, layer == 0 ? 20 : 36, 4, 12, dx + 4 * S, dy + 20 * S, S);
                blit(o, px, layer == 0 ? 20 : 4, 52, 4, 12, dx + 8 * S, dy + 20 * S, S);
            }
        }
        javax.imageio.ImageIO.write(o, "png", new java.io.File(a[0]));
    }
}
