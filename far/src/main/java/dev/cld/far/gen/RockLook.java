package dev.cld.far.gen;

import dev.cld.tcw.gen.Macro;
import dev.cld.tcw.gen.Simplex;

// Породы на крутых склонах, как их ставит tcw (RockFeature и Palette): стиль столбца случайно по весам стилей,
// порода по слою в 4 блока по высоте. Копия логики tcw, менять вместе с ней.
public final class RockLook {
    private static final Simplex WOBBLE = new Simplex(7171);
    // блоки пород по стилям в том же порядке, что Palette.ROCK в tcw
    public static final String[][] BLOCKS = {
        { "stone", "stone", "andesite", "stone", "tuff", "cobblestone" },
        { "stone", "diorite", "stone", "andesite", "smooth_basalt" },
        { "calcite", "diorite", "calcite", "stone", "smooth_sandstone" },
        { "stone", "diorite", "calcite", "stone", "andesite" },
        { "basalt", "blackstone", "tuff", "smooth_basalt", "deepslate" },
        { "terracotta", "orange_terracotta", "red_terracotta", "yellow_terracotta", "white_terracotta", "brown_terracotta", "light_gray_terracotta" },
        { "stone", "andesite", "tuff", "stone" },
        { "stone", "andesite", "calcite", "stone", "tuff" },
    };
    // ширина таблицы слоёв и сдвиг: слои от -64 до 191 хватает на высоты от -256 до 767
    public static final int BANDS = 256, SHIFT = 64;
    // сколько значений сдвига слоёв (от -6 до 6)
    static final int WOBS = 13;

    private RockLook() {}

    // Средний цвет текстуры блока породы, если игра его не дала.
    public static int color(String block) {
        return switch (block) {
            case "andesite" -> 0x888889;
            case "tuff" -> 0x6C6D67;
            case "cobblestone" -> 0x807F80;
            case "gravel" -> 0x847F7E;
            case "diorite" -> 0xBDBCBD;
            case "smooth_basalt" -> 0x48484E;
            case "calcite" -> 0xDFE0DC;
            case "smooth_sandstone" -> 0xE0D6AA;
            case "basalt" -> 0x49494E;
            case "blackstone" -> 0x2A2429;
            case "deepslate" -> 0x505052;
            case "terracotta" -> 0x985E44;
            case "orange_terracotta" -> 0xA25426;
            case "red_terracotta" -> 0x8F3D2F;
            case "yellow_terracotta" -> 0xBA8523;
            case "white_terracotta" -> 0xD2B2A1;
            case "brown_terracotta" -> 0x4D3324;
            case "light_gray_terracotta" -> 0x876B62;
            default -> 0x7E7E7E;
        };
    }

    // Стиль столбца по весам, как Palette.pick.
    public static int pick(double[] weights, long seed, long x, long z) {
        double r = Macro.hashD(seed, x, z), acc = 0;
        for (int i = 0; i < weights.length; i++) {
            acc += weights[i];
            if (r <= acc) return i;
        }
        return 0;
    }

    // Сдвиг слоёв в столбце, целый: высота блока целая, дробная часть сдвига на слой не влияет.
    public static int wobble(double x, double z) {
        return (int) Math.max(-6, Math.min(6, Math.floor(6 * WOBBLE.noise(x / 40.0, z / 40.0))));
    }

    // Осыпь под уступом: 0 нет, 1 гравий, 2 булыжник, как в RockFeature.
    public static int scree(long x, long z) {
        double n = WOBBLE.noise(x / 9.0 + 50, z / 9.0);
        return n > 0.5 ? 2 : n > 0.15 ? 1 : 0;
    }

    public static int band(int y, int wob) { return Math.floorDiv(y + wob, 4); }

    // Номер породы в слое, как Palette.rock.
    public static int index(long seed, int style, int band) {
        int n = BLOCKS[style].length;
        double r = Macro.hashD(seed ^ (style * 977L), band, style);
        int idx = r < 0.45 ? 0 : 1 + (int) ((r - 0.45) / 0.55 * (n - 1));
        return Math.min(idx, n - 1);
    }

    // Код породы для бока столбца: стиль и сдвиг слоёв, от 1 до 104. Уходит в альфу вершины, слои красит шейдер.
    public static int code(int style, int wob) { return 1 + style * WOBS + wob + 6; }
    public static int codeStyle(int code) { return (code - 1) / WOBS; }
    public static int codeWob(int code) { return (code - 1) % WOBS - 6; }

    // Таблица цветов для шейдера: строка на стиль, столбец на слой (слой + SHIFT). colors: цвет породы [стиль][номер].
    public static int[] table(long seed, int[][] colors) {
        int[] out = new int[BANDS * BLOCKS.length];
        for (int st = 0; st < BLOCKS.length; st++)
            for (int b = 0; b < BANDS; b++) out[st * BANDS + b] = colors[st][index(seed, st, b - SHIFT)];
        return out;
    }

    // Цвета пород по умолчанию (без игры).
    public static int[][] defaults() {
        int[][] c = new int[BLOCKS.length][];
        for (int st = 0; st < c.length; st++) {
            c[st] = new int[BLOCKS[st].length];
            for (int i = 0; i < c[st].length; i++) c[st][i] = color(BLOCKS[st][i]);
        }
        return c;
    }
}
