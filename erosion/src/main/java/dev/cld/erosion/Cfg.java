package dev.cld.erosion;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

// Настройки мира (serverconfig/cld_erosion-server.toml), на сервере меняет оператор, в игре через экран TC Моды.
public final class Cfg {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue ACTIVITY;
    public static final ModConfigSpec.DoubleValue RESIST;
    public static final ModConfigSpec.IntValue BUDGET;
    public static final ModConfigSpec.IntValue MIN_Y, MAX_Y;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DIMENSIONS;

    public static final ModConfigSpec.BooleanValue EDGE, DIG_DOWN, LOWER_WATER, WALL, BED, MOSS;

    public static final ModConfigSpec.BooleanValue NATURAL, LEAVES, FARMLAND, BUILD, WOOL;

    public static final ModConfigSpec.BooleanValue PROTECT_COLONIES, PROTECT_TCW, PROTECT_TREES;
    public static final ModConfigSpec.IntValue TCW_MARGIN;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ENABLED = b.comment("Включить размыв водой").define("enabled", true);
        ACTIVITY = b.comment("Доля случайных тиков текущей воды, которые что-то проверяют. 1 как в оригинале, 0.5 вдвое реже и вдвое меньше работы")
                .defineInRange("activity", 1.0, 0.0, 1.0);
        RESIST = b.comment("Прочность блоков против воды: 1 как в оригинале, 2 размывает вдвое медленнее, 0.5 вдвое быстрее")
                .defineInRange("resistance", 1.0, 0.1, 20.0);
        BUDGET = b.comment("Сколько блоков вода может поменять за один тик во всём измерении. Защита от лагов при большом потопе")
                .defineInRange("max_changes_per_tick", 24, 1, 1000);
        MIN_Y = b.comment("Ниже этой высоты вода не размывает (пещеры)").defineInRange("min_y", -128, -2048, 2048);
        MAX_Y = b.comment("Выше этой высоты вода не размывает").defineInRange("max_y", 640, -2048, 2048);
        DIMENSIONS = b.comment("Измерения, где работает размыв")
                .defineListAllowEmpty("dimensions", List.of("minecraft:overworld"), () -> "minecraft:overworld", o -> o instanceof String);

        b.push("flow");
        EDGE = b.comment("Поток подмывает блок под собой на краю уступа").define("edge", true);
        DIG_DOWN = b.comment("Конец потока копает вниз и продлевает его").define("dig_down", true);
        LOWER_WATER = b.comment("После подмыва вода над ямой опускается (до 3 блоков), как в оригинале").define("lower_water", true);
        WALL = b.comment("Поток пробивает стенку перед собой, если за ней воздух или вода").define("wall", true);
        BED = b.comment("Дно русла понемногу мельчает: трава в землю, земля в гравий, гравий в песок").define("bed", true);
        MOSS = b.comment("Булыжник и каменный кирпич у воды покрываются мхом (нужен build_blocks)").define("moss", false);
        b.pop();

        b.push("blocks");
        NATURAL = b.comment("Природные блоки: земля, трава, подзол, грязь, гравий, песок, глина").define("natural", true);
        LEAVES = b.comment("Листва у воды").define("leaves", true);
        FARMLAND = b.comment("Грядки").define("farmland", false);
        BUILD = b.comment("Строительные блоки: булыжник, каменный и глиняный кирпич, тропинки. Ломает постройки у воды").define("build_blocks", false);
        WOOL = b.comment("Шерсть").define("wool", false);
        b.pop();

        b.push("protect");
        PROTECT_COLONIES = b.comment("Вода ничего не меняет в колониях MineColonies").define("colonies", true);
        PROTECT_TCW = b.comment("Реки, ручьи, озёра, водопады провалов и берега моря TelipailoCraft не подкапываются и не меняют форму").define("tcw_water", true);
        TCW_MARGIN = b.comment("На сколько блоков от русла реки или ручья TelipailoCraft действует защита").defineInRange("tcw_margin", 4, 0, 32);
        PROTECT_TREES = b.comment("Поток не подмывает блоки под стволами деревьев").define("trees", true);
        b.pop();
        SPEC = b.build();
    }

    private Cfg() {}

    // До загрузки мира значений нет, тогда берём значение по умолчанию.
    public static int i(ModConfigSpec.IntValue v) {
        try { return v.get(); } catch (RuntimeException e) { return v.getDefault(); }
    }

    public static double d(ModConfigSpec.DoubleValue v) {
        try { return v.get(); } catch (RuntimeException e) { return v.getDefault(); }
    }

    public static boolean b(ModConfigSpec.BooleanValue v) {
        try { return v.get(); } catch (RuntimeException e) { return v.getDefault(); }
    }

    public static List<? extends String> list(ModConfigSpec.ConfigValue<List<? extends String>> v) {
        try { return v.get(); } catch (RuntimeException e) { return v.getDefault(); }
    }
}
