package dev.cld.tcw.gen;

/** Настройки мира TelipailoCraft (экран «Настроить»): каждая — 0, 1 или 2, где 1 — как по умолчанию. */
// world: 0 обычный мир, 1 End Sea (архипелаг в пустоте, см. Archipelago)
public record Options(int continents, int mountains, int height, int climate, int snow, int halls, int world) {
    // таблицы значений общие: раньше массив создавался на каждый вызов, а climateMul и heightMul зовутся
    // на каждую точку рельефа (замер 31.12: около 30% всего мусора в куче)
    private static final double[] CS = { 8000, 14000, 20000 };
    private static final double[] RIDGE = { 0.07, 0, -0.08 };
    private static final double[] HEIGHT = { 0.75, 1, 1.15 };
    private static final double[] CLIMATE = { 0.5, 1, 2 };
    private static final double[] SNOW = { -60, 0, 60 };
    private static final double[] HALLS = { 0.3, 0.6, 0.85 };
    public static final Options DEFAULT = new Options(1, 1, 1, 1, 1, 1, 0);

    public Options(int continents, int mountains, int height, int climate, int snow, int halls) {
        this(continents, mountains, height, climate, snow, halls, 0);
    }

    public boolean endSea() { return world == 1; }

    public Options withWorld(int w) { return new Options(continents, mountains, height, climate, snow, halls, w); }

    private static int c(int v) { return Math.max(0, Math.min(2, v)); }

    public Options {
        continents = c(continents); mountains = c(mountains); height = c(height);
        climate = c(climate); snow = c(snow); halls = c(halls); world = Math.max(0, Math.min(1, world));
    }

    /** Размер ячейки континента, блоков. */
    public double cs() { return CS[continents]; }
    /** Сдвиг порогов маски хребтов: плюс — гор меньше. */
    public double ridgeShift() { return RIDGE[mountains]; }
    public double heightMul() { return HEIGHT[height]; }
    /** Множитель размера климатических зон. */
    public double climateMul() { return CLIMATE[climate]; }
    public double snowOffset() { return SNOW[snow]; }
    public double hallChance() { return HALLS[halls]; }
}
